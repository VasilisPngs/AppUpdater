package com.vasilispngs.appupdater.installer

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.icu.util.ULocale
import android.os.storage.StorageManager
import androidx.core.graphics.drawable.toBitmap
import com.vasilispngs.appupdater.data.Failure
import com.vasilispngs.appupdater.data.FailureException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface Preapproval {
    data class Approved(val sessionId: Int) : Preapproval
    data object Declined : Preapproval
    data object Skipped : Preapproval
}

class PackageInstallerManager(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val sessionLock = Mutex()
    private val confirmationLock = Any()
    private val pendingConfirmation = MutableStateFlow<Intent?>(null)
    private var confirmationFail: Pair<Intent, () -> Unit>? = null

    val confirmation: StateFlow<Intent?> = pendingConfirmation.asStateFlow()

    fun confirmationShown(intent: Intent) {
        pendingConfirmation.compareAndSet(intent, null)
    }

    fun confirmationFailed(intent: Intent) {
        pendingConfirmation.compareAndSet(intent, null)
        val abort = synchronized(confirmationLock) {
            if (confirmationFail?.first === intent) {
                confirmationFail?.second.also { confirmationFail = null }
            } else {
                null
            }
        }
        abort?.invoke()
    }

    suspend fun <T> withPreapproval(packageName: String, block: suspend (Preapproval) -> T): T {
        var approvedSession: Int? = null
        return try {
            val approval = sessionLock.withLock {
                withContext(ioDispatcher) {
                    if (ownsUpdates(packageName)) {
                        Preapproval.Skipped
                    } else {
                        request(packageName).also {
                            if (it is Preapproval.Approved) approvedSession = it.sessionId
                        }
                    }
                }
            }
            val result = block(approval)
            approvedSession = null
            result
        } catch (exception: Throwable) {
            approvedSession?.let(::abandon)
            throw exception
        }
    }

    suspend fun install(
        sources: List<ApkSource>,
        preapproved: Int? = null,
        requireUserAction: Boolean = false,
        packageName: String? = null
    ): Result<String> = withContext(ioDispatcher) {
        if (sources.isEmpty()) {
            preapproved?.let(::abandon)
            return@withContext Result.failure(FailureException(Failure.BadFile))
        }

        val size = sources.sumOf { it.size.coerceAtLeast(0) }
        val installer = context.packageManager.packageInstaller
        val sessionId = preapproved ?: try {
            installer.createSession(
                sessionParams(requireUserAction).apply {
                    setSize(size)
                    setAppPackageName(packageName)
                }
            )
        } catch (exception: Exception) {
            return@withContext Result.failure(exception.withoutRoom(size, packageName))
        }
        val session = try {
            installer.openSession(sessionId)
        } catch (exception: Exception) {
            abandon(sessionId)
            return@withContext Result.failure(exception)
        }

        val (status, prompted) = try {
            runInterruptible { sources.forEach { session.write(it) } }
            sessionLock.withLock { commit(session, sessionId) }
        } catch (exception: CancellationException) {
            val _ = runCatching { session.close() }
            abandon(sessionId)
            throw exception
        } catch (exception: Exception) {
            val _ = runCatching { session.close() }
            abandon(sessionId)
            coroutineContext.ensureActive()
            return@withContext Result.failure(exception.withoutRoom(size, packageName))
        }
        val refused = status.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE) ==
            PackageInstaller.STATUS_FAILURE_ABORTED && !prompted
        if (refused && !requireUserAction) {
            install(sources, requireUserAction = true, packageName = packageName)
        } else {
            installResult(status)
        }
    }

    fun abandon(sessionId: Int) {
        val _ = runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
    }

    private suspend fun request(packageName: String): Preapproval {
        val details = try {
            preapprovalDetails(packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            return Preapproval.Skipped
        }
        val installer = context.packageManager.packageInstaller
        val sessionId = try {
            installer.createSession(sessionParams().apply { setAppPackageName(packageName) })
        } catch (_: Exception) {
            return Preapproval.Skipped
        }

        val result = CompletableDeferred<Preapproval>()
        val action = "${context.packageName}.PACKAGE_PREAPPROVAL_$sessionId"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                        if (confirm == null) {
                            result.complete(Preapproval.Skipped)
                        } else {
                            synchronized(confirmationLock) {
                                confirmationFail = confirm to { result.complete(Preapproval.Skipped) }
                            }
                            pendingConfirmation.value = confirm
                        }
                    }
                    else -> result.complete(preapproval(intent, sessionId))
                }
            }
        }

        context.registerReceiver(receiver, IntentFilter(action), Context.RECEIVER_NOT_EXPORTED)
        return try {
            installer.openSession(sessionId).use { it.requestUserPreapproval(details, statusReceiver(action, sessionId)) }
            result.await().also { if (it !is Preapproval.Approved) abandon(sessionId) }
        } catch (exception: CancellationException) {
            abandon(sessionId)
            throw exception
        } catch (_: Exception) {
            abandon(sessionId)
            Preapproval.Skipped
        } finally {
            synchronized(confirmationLock) { confirmationFail = null }
            pendingConfirmation.value = null
            val _ = runCatching { context.unregisterReceiver(receiver) }
        }
    }

    private fun PackageInstaller.Session.write(source: ApkSource) {
        source.openStream().use { input ->
            openWrite(source.name, 0, source.size).use { output ->
                input.copyTo(output, COPY_BUFFER_SIZE)
                fsync(output)
            }
        }
    }

    private suspend fun commit(session: PackageInstaller.Session, sessionId: Int): Pair<Intent, Boolean> {
        val result = CompletableDeferred<Intent>()
        var prompted = false
        val action = "${context.packageName}.PACKAGE_INSTALL_$sessionId"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                if (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE) == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    prompted = true
                    val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    if (confirm == null) {
                        abandon(sessionId)
                        result.complete(Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE))
                    } else {
                        synchronized(confirmationLock) {
                            confirmationFail = confirm to {
                                abandon(sessionId)
                                result.complete(Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE))
                            }
                        }
                        pendingConfirmation.value = confirm
                    }
                } else {
                    result.complete(intent)
                }
            }
        }

        context.registerReceiver(receiver, IntentFilter(action), Context.RECEIVER_NOT_EXPORTED)
        return try {
            session.commit(statusReceiver(action, sessionId))
            session.close()
            result.await() to prompted
        } finally {
            synchronized(confirmationLock) { confirmationFail = null }
            pendingConfirmation.value = null
            val _ = runCatching { context.unregisterReceiver(receiver) }
        }
    }

    private fun Exception.withoutRoom(size: Long, packageName: String?): Exception =
        if (this is IOException && !hasRoomFor(size, packageName)) FailureException(Failure.Storage, this) else this

    private fun hasRoomFor(size: Long, packageName: String?): Boolean {
        val volume = try {
            packageName?.let { context.packageManager.getApplicationInfo(it, PackageManager.ApplicationInfoFlags.of(0)).storageUuid }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
        return runCatching {
            context.getSystemService(StorageManager::class.java).getAllocatableBytes(volume ?: StorageManager.UUID_DEFAULT) >= size
        }.getOrDefault(true)
    }

    private fun ownsUpdates(packageName: String): Boolean = try {
        val source = context.packageManager.getInstallSourceInfo(packageName)
        (source.updateOwnerPackageName ?: source.installingPackageName) == context.packageName
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun preapprovalDetails(packageName: String): PackageInstaller.PreapprovalDetails {
        val packageManager = context.packageManager
        val info = packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        val iconSize = context.resources.getDimensionPixelSize(android.R.dimen.app_icon_size)
        return PackageInstaller.PreapprovalDetails.Builder()
            .setPackageName(packageName)
            .setLabel(packageManager.getApplicationLabel(info))
            .setLocale(ULocale.forLocale(context.resources.configuration.locales[0]))
            .setIcon(packageManager.getApplicationIcon(info).toBitmap(iconSize, iconSize))
            .build()
    }

    private fun preapproval(status: Intent, sessionId: Int): Preapproval =
        when (status.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Preapproval.Approved(sessionId)
            PackageInstaller.STATUS_FAILURE_ABORTED -> Preapproval.Declined
            else -> Preapproval.Skipped
        }

    private fun installResult(status: Intent): Result<String> =
        if (status.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE) == PackageInstaller.STATUS_SUCCESS) {
            Result.success(status.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME).orEmpty())
        } else {
            Result.failure(FailureException(installFailure(status)))
        }

    private fun sessionParams(requireUserAction: Boolean = false): PackageInstaller.SessionParams =
        PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setRequireUserAction(
                if (requireUserAction) {
                    PackageInstaller.SessionParams.USER_ACTION_REQUIRED
                } else {
                    PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
                }
            )
        }

    private fun statusReceiver(action: String, sessionId: Int): IntentSender =
        PendingIntent.getBroadcast(
            context,
            sessionId,
            Intent(action).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        ).intentSender

    private fun installFailure(status: Intent): Failure =
        when (status.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_FAILURE_BLOCKED -> Failure.Blocked
            PackageInstaller.STATUS_FAILURE_CONFLICT -> Failure.Conflict
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> missingLibrary(status) ?: Failure.Incompatible
            PackageInstaller.STATUS_FAILURE_INVALID -> Failure.Invalid
            PackageInstaller.STATUS_FAILURE_STORAGE -> Failure.Storage
            else -> Failure.NotInstalled
        }

    private fun missingLibrary(status: Intent): Failure.MissingLibrary? =
        status.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            ?.let { MISSING_LIBRARY_PATTERN.find(it)?.groupValues?.get(1) }
            ?.let(Failure::MissingLibrary)

    private companion object {
        val MISSING_LIBRARY_PATTERN = Regex("shared library ([^\\s;]+)")
    }
}
