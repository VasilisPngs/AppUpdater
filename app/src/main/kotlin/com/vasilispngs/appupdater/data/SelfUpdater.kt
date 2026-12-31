package com.vasilispngs.appupdater.data

import android.content.Context
import com.vasilispngs.appupdater.installer.ApkSource
import com.vasilispngs.appupdater.installer.COPY_BUFFER_SIZE
import com.vasilispngs.appupdater.installer.PackageInstallerManager
import com.vasilispngs.appupdater.updates.SharedHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Headers.Companion.toHeaders
import okhttp3.Request
import okhttp3.Response
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

internal const val UPDATED_MARKER = "self-update"

private class Release(val url: String, val digest: String)

private sealed interface ReleaseCheck {
    data class Found(val release: Release?) : ReleaseCheck
    data object Unchanged : ReleaseCheck
}

class SelfUpdater(
    private val context: Context,
    private val scope: CoroutineScope,
    private val packageInstaller: PackageInstallerManager,
    private val calls: Call.Factory = SharedHttpClient.instance,
    private val now: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val lock = Any()
    private val state = MutableStateFlow<SelfUpdate>(SelfUpdate.Idle)
    private val apk = File(context.cacheDir, APK_NAME)
    private val installed by lazy { File(context.applicationInfo.sourceDir).inputStream().use(::sha256) }
    @Volatile
    private var release: Release? = null
    @Volatile
    private var etag: String? = null
    @Volatile
    private var nextCheckAt = 0L
    @Volatile
    private var cleaned = false
    private var work: Job? = null

    val status: StateFlow<SelfUpdate> = state.asStateFlow()

    fun check() {
        synchronized(lock) {
            if (work?.isActive == true || state.value == SelfUpdate.Downloading || state.value == SelfUpdate.Installing) return
            if (now() < nextCheckAt) return
            work = scope.launch {
                val result = try {
                    checkRelease()
                } catch (_: IOException) {
                    ReleaseCheck.Unchanged
                } catch (_: JSONException) {
                    ReleaseCheck.Unchanged
                }
                if (result is ReleaseCheck.Found) {
                    synchronized(lock) {
                        release = result.release
                        if (state.value != SelfUpdate.Downloading && state.value != SelfUpdate.Installing) {
                            state.value = if (result.release == null) SelfUpdate.Idle else SelfUpdate.Available
                        }
                    }
                }
            }
        }
    }

    fun update() {
        synchronized(lock) {
            if (release == null) return
            if (state.value != SelfUpdate.Available && state.value != SelfUpdate.Failed) return
            val refresh = state.value == SelfUpdate.Failed
            val checking = work
            state.value = SelfUpdate.Downloading
            work = scope.launch {
                checking?.join()
                if (refresh) {
                    val result = try {
                        checkRelease()
                    } catch (_: IOException) {
                        ReleaseCheck.Unchanged
                    } catch (_: JSONException) {
                        ReleaseCheck.Unchanged
                    }
                    if (result is ReleaseCheck.Found) {
                        synchronized(lock) { release = result.release }
                    }
                }
                val newer = release
                if (newer == null) {
                    state.value = SelfUpdate.Idle
                    return@launch
                }
                if (download(newer)) install(newer)
            }
        }
    }

    private suspend fun checkRelease(): ReleaseCheck = withContext(ioDispatcher) {
        if (!cleaned) {
            cleaned = true
            apk.delete()
            if (context.packageManager.packageInstaller.mySessions.isEmpty()) {
                File(context.noBackupFilesDir, UPDATED_MARKER).delete()
            }
        }
        val headers = etag?.let { GITHUB_HEADERS + (IF_NONE_MATCH to it) } ?: GITHUB_HEADERS
        val request = Request.Builder().url(RELEASE_URL).headers(headers.toHeaders()).build()
        executeCancellable(request) { response ->
            when (response.code) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    nextCheckAt = nextCheckUntil(response)
                    ReleaseCheck.Unchanged
                }
                HttpURLConnection.HTTP_OK -> {
                    val assets = JSONObject(response.body.string()).getJSONArray("assets")
                    val asset = (0 until assets.length()).map(assets::getJSONObject).firstOrNull { it.getString("name") == APK_NAME }
                        ?: throw IOException("No $APK_NAME in the release")
                    val digest = if (asset.isNull("digest")) "" else asset.getString("digest")
                    if (!digest.startsWith("sha256:")) throw IOException("Missing digest for $APK_NAME")
                    val downloadUrl = asset.getString("browser_download_url")
                    if (!isHttpsUrl(downloadUrl)) throw IOException("Insecure download URL")
                    val newer = Release(downloadUrl, digest).takeIf { it.digest != installed }
                    response.header(ETAG)?.let { etag = it }
                    nextCheckAt = nextCheckUntil(response)
                    ReleaseCheck.Found(newer)
                }
                else -> {
                    rateLimitUntil(response)?.let { nextCheckAt = it }
                    throw IOException("HTTP ${response.code}")
                }
            }
        }
    }

    private suspend fun download(release: Release): Boolean {
        state.value = SelfUpdate.Downloading
        val downloaded = try {
            withContext(ioDispatcher) {
                fetch(release.url) { response ->
                    response.body.byteStream().use { input ->
                        apk.outputStream().use { output ->
                            sha256(input) { buffer, read -> output.write(buffer, 0, read) }
                        }
                    }
                } == release.digest
            }
        } catch (exception: CancellationException) {
            apk.delete()
            throw exception
        } catch (_: IOException) {
            apk.delete()
            currentCoroutineContext().ensureActive()
            state.value = SelfUpdate.Failed
            return false
        }
        if (!downloaded) {
            apk.delete()
            state.value = SelfUpdate.Failed
        }
        return downloaded
    }

    private suspend fun install(release: Release) {
        state.value = SelfUpdate.Installing
        val marker = File(context.noBackupFilesDir, UPDATED_MARKER)
        val failure = try {
            withContext(ioDispatcher) {
                marker.writeText(release.digest)
                packageInstaller.install(listOf(ApkSource(APK_NAME, apk.length()) { apk.inputStream() }))
            }.exceptionOrNull()
        } catch (exception: CancellationException) {
            marker.delete()
            apk.delete()
            throw exception
        } catch (exception: Exception) {
            exception
        }
        if (failure != null) {
            marker.delete()
            state.value = SelfUpdate.Failed
        }
        apk.delete()
    }

    private fun nextCheckUntil(response: Response): Long =
        rateLimitUntil(response) ?: (now() + response.cacheControl.maxAgeSeconds.coerceAtLeast(0).toLong() * MILLIS_PER_SECOND)

    private fun rateLimitUntil(response: Response): Long? {
        val current = now()
        response.header(RETRY_AFTER)?.trim()?.toLongOrNull()?.takeIf { it > 0 }?.let {
            return current + it * MILLIS_PER_SECOND
        }
        if (response.header(RATE_LIMIT_REMAINING)?.trim() == "0") {
            response.header(RATE_LIMIT_RESET)?.trim()?.toLongOrNull()?.let { reset ->
                return maxOf(current, reset * MILLIS_PER_SECOND)
            }
        }
        return null
    }

    private suspend fun <T> fetch(url: String, read: (Response) -> T): T {
        if (!isHttpsUrl(url)) throw IOException("Insecure download URL")
        val request = Request.Builder().url(url).build()
        return executeCancellable(request) { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            read(response)
        }
    }

    private suspend fun <T> executeCancellable(request: Request, read: (Response) -> T): T {
        currentCoroutineContext().ensureActive()
        val call = calls.newCall(request)
        val onCancel = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) call.cancel()
        }
        return try {
            call.execute().use(read)
        } catch (exception: IOException) {
            currentCoroutineContext().ensureActive()
            throw exception
        } finally {
            onCancel?.dispose()
        }
    }

    private fun isHttpsUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrEmpty()
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
        const val APK_NAME = "AppUpdater.apk"
        const val RELEASE_URL = "https://api.github.com/repos/VasilisPngs/AppUpdater/releases/tags/AppUpdater"
        const val ETAG = "ETag"
        const val IF_NONE_MATCH = "If-None-Match"
        const val RETRY_AFTER = "Retry-After"
        const val RATE_LIMIT_REMAINING = "X-RateLimit-Remaining"
        const val RATE_LIMIT_RESET = "X-RateLimit-Reset"
        val GITHUB_HEADERS = mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2026-03-10")
    }
}

internal fun sha256(input: InputStream, onRead: (ByteArray, Int) -> Unit = { _, _ -> }): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(COPY_BUFFER_SIZE)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        digest.update(buffer, 0, read)
        onRead(buffer, read)
    }
    return "sha256:" + digest.digest().toHexString()
}

internal fun Context.consumeSelfUpdate(): Boolean {
    val marker = File(noBackupFilesDir, UPDATED_MARKER)
    if (!marker.isFile) return false
    val expected = runCatching { marker.readText() }.getOrNull()
    marker.delete()
    if (expected.isNullOrEmpty()) return false
    val installed = runCatching { File(applicationInfo.sourceDir).inputStream().use(::sha256) }.getOrNull()
    return installed == expected
}
