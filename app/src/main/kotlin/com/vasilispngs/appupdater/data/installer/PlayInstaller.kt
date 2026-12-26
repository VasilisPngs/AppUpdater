package com.vasilispngs.appupdater.data.installer

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.aurora.gplayapi.android.InstalledPatchBase
import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.model.Delivery
import com.aurora.gplayapi.model.PatchFormat
import com.vasilispngs.appupdater.data.api.SharedHttpClient
import com.vasilispngs.appupdater.data.model.ErrorCode
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.FailureException
import com.vasilispngs.appupdater.data.play.PlayCatalog
import com.vasilispngs.appupdater.data.play.playCertificateHash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import okhttp3.Response
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.GZIPInputStream

class PlayInstaller(
    private val context: Context,
    private val catalog: PlayCatalog,
    private val packageInstaller: PackageInstallerManager,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val packageManager = context.packageManager

    suspend fun install(
        packageName: String,
        versionCode: Long,
        preapproved: Int?,
        onSize: (Long) -> Unit,
        onProgress: (Float?) -> Unit
    ): Result<Unit> = withContext(ioDispatcher) {
        val activeCalls = ConcurrentHashMap.newKeySet<Call>()
        val cancelled = AtomicBoolean(false)
        val onCancel = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                cancelled.set(true)
                activeCalls.forEach(Call::cancel)
            }
        }
        try {
            onProgress(null)
            val details = catalog.details(packageName)
            val certificate = packageManager.playCertificateHash(packageName)
            val installed = try {
                InstalledPatchBase.installedApp(context, packageName)
            } catch (_: IOException) {
                null
            }
            val appDelivery = catalog.delivery(packageName, versionCode, details.offerType, certificate, installed)
            if (appDelivery.versionCode in 1 until versionCode) throw FailureException(Failure.NotOffered)
            val app = appDelivery.files.apks()
            val appCookie = appDelivery.downloadCookieHeader()
            val bases = applicationInfo(packageName)?.let { info ->
                app.mapNotNull { apk -> info.fileFor(apk)?.let(apk::patchBase)?.let { apk to it } }.toMap()
            }.orEmpty()
            val libraries = details.dependencies.dependentLibraries
                .mapNotNull { library ->
                    val sameVersion = library.versionCode == details.versionCode
                    val code = if (sameVersion) versionCode else library.versionCode
                    if (library.packageName.isBlank() || code <= 0 || isSharedLibraryInstalled(library.packageName, code)) {
                        null
                    } else {
                        val libraryCertificate = packageManager.playCertificateHash(library.packageName)
                            ?: certificate.takeIf { sameVersion }
                        val delivery = catalog.delivery(library.packageName, code, LIBRARY_OFFER_TYPE, libraryCertificate)
                        delivery.files.apks() to delivery.downloadCookieHeader()
                    }
                }

            val apks = app + libraries.flatMap { it.first }
            onSize(apks.sumOf { it.downloadSize(patched = it in bases) })
            val progress = Progress(apks.sumOf { it.size }.coerceAtLeast(1), onProgress)
            libraries.forEach { (files, cookie) ->
                val _ = packageInstaller.install(sources(files, progress.batch(files.size), activeCalls, cancelled, cookie)).getOrThrow()
            }
            val appBatch = progress.batch(app.size)
            val attempt = packageInstaller.install(sources(app, appBatch, activeCalls, cancelled, appCookie, bases), preapproved, packageName = packageName)
            if (bases.isNotEmpty() && !cancelled.get() && attempt.exceptionOrNull().isPatchFailure()) {
                onSize(apks.sumOf { it.downloadSize(patched = false) })
                val _ = packageInstaller.install(sources(app, appBatch, activeCalls, cancelled, appCookie), packageName = packageName).getOrThrow()
            } else {
                val _ = attempt.getOrThrow()
            }
            Result.success(Unit)
        } catch (exception: CancellationException) {
            preapproved?.let(packageInstaller::abandon)
            throw exception
        } catch (exception: Exception) {
            preapproved?.let(packageInstaller::abandon)
            Result.failure(exception)
        } finally {
            onCancel?.dispose()
            activeCalls.clear()
        }
    }

    private fun sources(
        apks: List<AppFile>,
        batch: Progress.Batch,
        activeCalls: MutableSet<Call>,
        cancelled: AtomicBoolean,
        cookie: String?,
        bases: Map<AppFile, File> = emptyMap()
    ): List<ApkSource> =
        apks.mapIndexed { index, apk ->
            ApkSource(apk.name, apk.size) {
                if (index == 0) batch.reset()
                apk.verified(
                    bases[apk]?.let { apk.downloadPatched(it, activeCalls, cancelled, cookie) } ?: apk.download(activeCalls, cancelled, cookie)
                ) { batch.advance(index, it) }
            }
        }

    private fun AppFile.downloadPatched(base: File, activeCalls: MutableSet<Call>, cancelled: AtomicBoolean, cookie: String?): InputStream? = try {
        val response = fetch(checkNotNull(patch).url, activeCalls, cancelled, cookie, identity = true)
        if (response.isSuccessful) {
            response.body.byteStream().gunzipped()?.rebuild(base)
        } else {
            response.close()
            null
        }
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: Exception) {
        if (cancelled.get()) throw CancellationException()
        null
    }

    private fun AppFile.download(activeCalls: MutableSet<Call>, cancelled: AtomicBoolean, cookie: String?): InputStream {
        if (compressedUrl.isNotEmpty()) {
            try {
                val response = fetch(compressedUrl, activeCalls, cancelled, cookie, identity = true)
                if (response.isSuccessful) {
                    response.body.byteStream().gunzipped()?.let { return it }
                } else {
                    response.close()
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                if (cancelled.get()) throw CancellationException()
            }
        }
        val response = fetch(url, activeCalls, cancelled, cookie)
        if (!response.isSuccessful) {
            response.close()
            throw FailureException(Failure.PlayUnavailable, code = ErrorCode.Http(response.code))
        }
        return response.body.byteStream()
    }

    private fun fetch(
        url: String,
        activeCalls: MutableSet<Call>,
        cancelled: AtomicBoolean,
        cookie: String?,
        identity: Boolean = false
    ): Response {
        if (cancelled.get()) throw CancellationException()
        val call = SharedHttpClient.instance.newCall(
            Request.Builder()
                .url(url)
                .apply {
                    if (identity) header("Accept-Encoding", "identity")
                    if (!cookie.isNullOrEmpty()) header("Cookie", cookie)
                }
                .build()
        )
        activeCalls.add(call)
        if (cancelled.get()) {
            call.cancel()
            throw CancellationException()
        }
        return call.execute()
    }

    private fun applicationInfo(packageName: String): ApplicationInfo? = try {
        packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun ApplicationInfo.fileFor(apk: AppFile): File? = when (apk.type) {
        AppFile.Type.BASE -> File(sourceDir)
        else -> splitNames?.indexOf(apk.name.removeSuffix(APK_SUFFIX))?.let { splitSourceDirs?.getOrNull(it) }?.let(::File)
    }

    private fun isSharedLibraryInstalled(packageName: String, versionCode: Long): Boolean =
        packageManager.getSharedLibraries(PackageManager.PackageInfoFlags.of(0))
            .any { it.name == packageName && it.longVersion == versionCode }

    private companion object {
        const val LIBRARY_OFFER_TYPE = 0
        const val APK_SUFFIX = ".apk"
    }
}

internal class Progress(private val totalBytes: Long, private val onProgress: (Float?) -> Unit) {
    private val batches = mutableListOf<LongArray>()
    private var reportedPercent = -1

    fun batch(count: Int): Batch {
        val slots = LongArray(count)
        batches += slots
        return Batch(slots)
    }

    private fun publish() {
        val writtenBytes = batches.sumOf(LongArray::sum)
        val percent = (writtenBytes * PERCENT / totalBytes).toInt()
        if (percent != reportedPercent) {
            reportedPercent = percent
            onProgress(if (writtenBytes < totalBytes) percent / PERCENT.toFloat() else null)
        }
    }

    inner class Batch(private val slots: LongArray) {
        fun reset() {
            if (slots.any { it != 0L }) {
                slots.fill(0L)
                publish()
            }
        }

        fun advance(index: Int, bytes: Int) {
            slots[index] += bytes
            publish()
        }
    }

    private companion object {
        const val PERCENT = 100
    }
}

internal fun Throwable?.isPatchFailure(): Boolean =
    this is IOException || (this as? FailureException)?.failure == Failure.Unverified

internal fun AppFile.patchBase(installed: File): File? {
    val patch = patch?.takeIf { it.format == PatchFormat.GZIPPED_BSDIFF.value && it.url.isNotEmpty() } ?: return null
    val (algorithm, expected) = if (patch.baseSha256.isNotEmpty()) "SHA-256" to patch.baseSha256 else "SHA-1" to patch.baseSha1
    if (expected.isEmpty()) return null
    val actual = try {
        installed.digest(algorithm)
    } catch (_: IOException) {
        return null
    }
    return installed.takeIf { actual.equals(expected, ignoreCase = true) }
}

private fun File.digest(algorithm: String): String {
    val digest = MessageDigest.getInstance(algorithm)
    DigestInputStream(inputStream(), digest).use { val _ = it.transferTo(OutputStream.nullOutputStream()) }
    return digest.digest().toHexString()
}

internal fun Delivery.downloadCookieHeader(): String? =
    takeIf { type == 0L && downloadAuthCookies.isNotEmpty() }
        ?.downloadAuthCookies
        ?.joinToString("; ") { "${it.name}=${it.value}" }

private fun AppFile.downloadSize(patched: Boolean): Long = when {
    patched -> checkNotNull(patch).maxSize
    compressedUrl.isEmpty() -> size
    else -> compressedSize.takeIf { it > 0L } ?: size
}

internal fun List<AppFile>.apks(): List<AppFile> {
    if (none { it.type == AppFile.Type.BASE && it.url.isNotEmpty() }) throw FailureException(Failure.NotOffered)
    return filter { it.type == AppFile.Type.BASE || it.type == AppFile.Type.SPLIT }
}

internal fun InputStream.gunzipped(): InputStream? {
    val buffered = BufferedInputStream(this, COPY_BUFFER_SIZE)
    return try {
        buffered.mark(GZIP_MAGIC_BYTES)
        val magic = buffered.read() or (buffered.read() shl Byte.SIZE_BITS)
        buffered.reset()
        if (magic == GZIPInputStream.GZIP_MAGIC) {
            GZIPInputStream(buffered, COPY_BUFFER_SIZE)
        } else {
            buffered.close()
            null
        }
    } catch (exception: Throwable) {
        buffered.close()
        throw exception
    }
}

internal fun AppFile.verified(input: InputStream, onBytes: (Int) -> Unit): InputStream {
    val expected = sha256.ifBlank { sha1 }
    if (expected.isBlank()) {
        input.close()
        throw FailureException(Failure.Unverified)
    }
    return VerifiedStream(input, MessageDigest.getInstance(if (sha256.isBlank()) "SHA-1" else "SHA-256"), expected, onBytes)
}

private const val GZIP_MAGIC_BYTES = 2

private class VerifiedStream(
    input: InputStream,
    digest: MessageDigest,
    private val expected: String,
    private val onBytes: (Int) -> Unit
) : DigestInputStream(input, digest) {
    private var verified = false

    override fun read(): Int = super.read().also { byte ->
        if (byte == -1) {
            verify()
        } else {
            onBytes(1)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = super.read(buffer, offset, length).also { count ->
        if (count == -1) {
            verify()
        } else {
            onBytes(count)
        }
    }

    private fun verify() {
        if (verified) return
        verified = true
        if (!messageDigest.digest().toHexString().equals(expected, ignoreCase = true)) {
            throw FailureException(Failure.Unverified)
        }
    }
}
