package com.vasilispngs.appupdater.data.installer

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.vasilispngs.appupdater.data.errorCode
import com.vasilispngs.appupdater.data.model.AppUpdateInfo
import com.vasilispngs.appupdater.data.model.ErrorCode
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.InstallEvent
import com.vasilispngs.appupdater.data.model.InstallState
import com.vasilispngs.appupdater.data.model.PlayInstall
import com.vasilispngs.appupdater.data.model.PlayUpdate
import com.vasilispngs.appupdater.data.model.installEvent
import com.vasilispngs.appupdater.data.play.playUpdateFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class InstallRepository(
    private val context: Context,
    private val scope: CoroutineScope,
    private val bundleInstaller: BundleInstaller,
    private val playInstaller: PlayInstaller,
    private val packageInstaller: PackageInstallerManager
) {
    private val pendingBundles = ConcurrentHashMap.newKeySet<String>()
    private val bundleStates = MutableStateFlow<Map<String, InstallState>>(emptyMap())
    private val playLock = Any()
    private val activePlayRuns = HashMap<String, Long>()
    private var nextPlayRun = 0L
    private val playStates = MutableStateFlow<Map<String, PlayInstall>>(emptyMap())
    private val finished = Channel<InstallEvent>(Channel.BUFFERED)

    val bundles: StateFlow<Map<String, InstallState>> = bundleStates.asStateFlow()
    val play: StateFlow<Map<String, PlayInstall>> = playStates.asStateFlow()
    val results: Flow<InstallEvent> = finished.receiveAsFlow()
    val confirmation: StateFlow<Intent?> = packageInstaller.confirmation

    init {
        scope.launch(Dispatchers.IO) {
            val pending = PlayUpdateService.pendingPackages(context)
            if (pending.isNotEmpty()) {
                synchronized(playLock) {
                    val missing = pending.filterNot { it in playStates.value }
                    if (missing.isNotEmpty()) {
                        playStates.value = playStates.value + missing.associateWith { PlayInstall(null) }
                    }
                }
            }
            bundleInstaller.cleanStale()
        }
    }

    fun installBundle(uri: Uri, isSuggested: (suspend (String, Long) -> Boolean)? = null) {
        val key = uri.toString()
        if (!pendingBundles.add(key)) return

        scope.launch {
            try {
                bundleInstaller.install(uri, isSuggested) { state ->
                    state.installEvent()?.let(::report)
                    bundleStates.update { it + (key to state) }
                }
            } finally {
                pendingBundles.remove(key)
                bundleStates.update { it - key }
            }
        }
    }

    fun updateFromPlay(update: AppUpdateInfo) {
        val target = update.playUpdate ?: return
        val packageName = update.packageName
        val token = synchronized(playLock) {
            if (packageName in playStates.value) return
            val id = ++nextPlayRun
            activePlayRuns[packageName] = id
            playStates.value = playStates.value + (packageName to PlayInstall(null))
            id
        }

        val request = PlayUpdate(packageName, update.appName, target.name, target.code, target.code == update.newVersionCode)
        if (!PlayUpdateService.schedule(context, request)) {
            clearPlayState(packageName, token)
            report(InstallEvent.Failed(Failure.NotInstalled, ErrorCode.Named(SCHEDULE_FAILURE)))
        }
    }

    fun cancelPlayUpdate(packageName: String) {
        synchronized(playLock) {
            activePlayRuns.remove(packageName)
            playStates.value = playStates.value - packageName
        }
        PlayUpdateService.cancel(context, packageName)
    }

    fun cancelAllPlayUpdates() {
        val packages = synchronized(playLock) {
            val current = playStates.value.keys
            activePlayRuns.clear()
            playStates.value = emptyMap()
            current
        }
        packages.forEach { PlayUpdateService.cancel(context, it) }
    }

    internal fun startPlayRun(packageName: String): Long = synchronized(playLock) {
        val token = ++nextPlayRun
        activePlayRuns[packageName] = token
        playStates.value = playStates.value + (packageName to PlayInstall(null))
        token
    }

    internal fun markPlayPending(packageName: String, runToken: Long) {
        synchronized(playLock) {
            if (activePlayRuns[packageName] == runToken) {
                playStates.value = playStates.value + (packageName to PlayInstall(null))
            }
        }
    }

    internal fun clearPlayState(packageName: String, runToken: Long) {
        synchronized(playLock) {
            if (activePlayRuns[packageName] == runToken) {
                activePlayRuns.remove(packageName)
                playStates.value = playStates.value - packageName
            }
        }
    }

    suspend fun runPlayUpdate(
        update: PlayUpdate,
        runToken: Long = startPlayRun(update.packageName),
        isRetrying: () -> Boolean,
        onSize: (Long) -> Unit,
        onProgress: (Float?) -> Unit
    ): InstallEvent? {
        val packageName = update.packageName
        val event = try {
            val approval = packageInstaller.preapprove(packageName)
            if (approval == Preapproval.Declined) {
                null
            } else {
                playInstaller.install(packageName, update.versionCode, (approval as? Preapproval.Approved)?.sessionId, onSize) { progress ->
                    synchronized(playLock) {
                        if (activePlayRuns[packageName] == runToken) {
                            playStates.value = playStates.value + (packageName to PlayInstall(progress))
                        }
                    }
                    onProgress(progress)
                }.fold(
                    onSuccess = {
                        if (update.latest) InstallEvent.Finished(update.appName) else InstallEvent.FinishedFromPlay(update.appName, update.versionName)
                    },
                    onFailure = { InstallEvent.Failed(it.playUpdateFailure(), it.errorCode()) }
                )
            }
        } catch (exception: CancellationException) {
            synchronized(playLock) {
                if (activePlayRuns[packageName] == runToken) {
                    if (isRetrying()) {
                        playStates.value = playStates.value + (packageName to PlayInstall(null))
                    } else {
                        activePlayRuns.remove(packageName)
                        playStates.value = playStates.value - packageName
                    }
                }
            }
            throw exception
        }
        clearPlayState(packageName, runToken)
        event?.let(::report)
        return event
    }

    internal fun report(event: InstallEvent) {
        val _ = finished.trySend(event)
    }

    fun confirmationShown(intent: Intent) = packageInstaller.confirmationShown(intent)

    fun confirmationFailed(intent: Intent) = packageInstaller.confirmationFailed(intent)

    private companion object {
        const val SCHEDULE_FAILURE = "JobScheduler.RESULT_FAILURE"
    }
}
