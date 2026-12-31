package com.vasilispngs.appupdater.data.installer

import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.os.Looper
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.FailureException
import com.vasilispngs.appupdater.data.model.SelfUpdate
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import okhttp3.Headers.Companion.toHeaders
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowPackageInstaller
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [SilentUpdateTest.Installer::class, SilentUpdateTest.Session::class])
class SilentUpdateTest {
    private val context = RuntimeEnvironment.getApplication()
    private val dispatcher = StandardTestDispatcher()
    private val installer = PackageInstallerManager(context, dispatcher)

    @After
    fun reset() {
        Installer.requested.clear()
        Session.statuses.clear()
        File(context.noBackupFilesDir, UPDATED_MARKER).delete()
    }

    @Test
    fun `asks the user when the system refuses to update without asking`() = runTest(dispatcher) {
        Session.statuses += listOf(status(PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_ABORTED: Permission denied"))
        Session.statuses += listOf(status(PackageInstaller.STATUS_SUCCESS).putExtra(PackageInstaller.EXTRA_PACKAGE_NAME, PACKAGE))

        assertEquals(PACKAGE, install().getOrThrow())
        assertEquals(
            listOf(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED, PackageInstaller.SessionParams.USER_ACTION_REQUIRED),
            Installer.requested
        )
    }

    @Test
    fun `does not ask again after the user cancels`() = runTest(dispatcher) {
        Session.statuses += listOf(
            status(PackageInstaller.STATUS_PENDING_USER_ACTION).putExtra(Intent.EXTRA_INTENT, Intent(CONFIRM)),
            status(PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_ABORTED: User rejected permissions")
        )

        val failure = install().exceptionOrNull() as FailureException

        assertEquals(Failure.NotInstalled, failure.failure)
        assertEquals(listOf(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED), Installer.requested)
    }

    @Test
    fun `fails without deadlocking when pending user action omits confirmation intent`() = runTest(dispatcher) {
        Session.statuses += listOf(status(PackageInstaller.STATUS_PENDING_USER_ACTION))
        Session.statuses += listOf(status(PackageInstaller.STATUS_SUCCESS).putExtra(PackageInstaller.EXTRA_PACKAGE_NAME, PACKAGE))

        assertTrue(install().isFailure)
        assertEquals(PACKAGE, install().getOrThrow())
    }

    @Test
    fun `releases session lock cleanly when launching confirmation fails`() = runTest(dispatcher) {
        Session.statuses += listOf(
            status(PackageInstaller.STATUS_PENDING_USER_ACTION).putExtra(Intent.EXTRA_INTENT, Intent(CONFIRM))
        )
        Session.statuses += listOf(status(PackageInstaller.STATUS_SUCCESS).putExtra(PackageInstaller.EXTRA_PACKAGE_NAME, PACKAGE))

        val apk = ApkSource("base.apk", 3) { "apk".byteInputStream() }
        val first = async { installer.install(listOf(apk), packageName = PACKAGE) }
        while (installer.confirmation.value == null) {
            shadowOf(Looper.getMainLooper()).idle()
            yield()
        }
        val confirm = checkNotNull(installer.confirmation.value)
        installer.confirmationShown(confirm)
        installer.confirmationFailed(confirm)
        while (!first.isCompleted) {
            shadowOf(Looper.getMainLooper()).idle()
            yield()
        }

        assertTrue(first.await().isFailure)
        assertEquals(null, installer.confirmation.value)
        assertEquals(PACKAGE, install().getOrThrow())
    }

    @Test
    fun `confirms a self-update only when the installed APK matches the expected digest`() {
        val source = File(context.cacheDir, "installed.apk").apply { writeText("installed-apk") }
        context.applicationInfo.sourceDir = source.path
        val marker = File(context.noBackupFilesDir, UPDATED_MARKER)

        marker.writeText("sha256:stale")
        assertFalse(context.consumeSelfUpdate())
        assertFalse(marker.exists())

        marker.writeText(source.inputStream().use(::sha256))
        assertTrue(context.consumeSelfUpdate())
        assertFalse(marker.exists())
    }

    @Test
    fun `rechecks with etag after max-age and detects a newer release`() = runTest(dispatcher) {
        val source = File(context.cacheDir, "installed.apk").apply { writeText("installed-apk") }
        context.applicationInfo.sourceDir = source.path
        val installedDigest = source.inputStream().use(::sha256)
        var now = 100_000L
        val seenTags = mutableListOf<String?>()
        val responses = ArrayDeque(
            listOf(
                FakeResponse(
                    code = HttpURLConnection.HTTP_OK,
                    headers = mapOf("ETag" to "\"v1\"", "Cache-Control" to "public, max-age=60, s-maxage=60"),
                    body = releaseBody(installedDigest)
                ),
                FakeResponse(
                    code = HttpURLConnection.HTTP_NOT_MODIFIED,
                    headers = mapOf("ETag" to "W/\"v1\"", "Cache-Control" to "public, max-age=60, s-maxage=60")
                ),
                FakeResponse(
                    code = HttpURLConnection.HTTP_OK,
                    headers = mapOf("ETag" to "\"v2\"", "Cache-Control" to "public, max-age=60, s-maxage=60"),
                    body = releaseBody("sha256:newer")
                )
            )
        )
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                seenTags += request.header("If-None-Match")
                val next = responses.removeFirst()
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(next.code)
                    .message("")
                    .headers(next.headers.toHeaders())
                    .body(next.body.toResponseBody())
                    .build()
            }
            .build()
        val updater = SelfUpdater(context, this, installer, client, { now }, dispatcher)

        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(SelfUpdate.Idle, updater.status.value)
        assertEquals(listOf<String?>(null), seenTags)

        now += 30_000L
        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(1, seenTags.size)

        now += 30_000L
        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(SelfUpdate.Idle, updater.status.value)
        assertEquals(listOf(null, "\"v1\""), seenTags)

        now += 60_000L
        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(SelfUpdate.Available, updater.status.value)
        assertEquals(listOf(null, "\"v1\"", "\"v1\""), seenTags)
    }

    @Test
    fun `keeps available update on network error and respects rate-limit backoff`() = runTest(dispatcher) {
        val source = File(context.cacheDir, "installed.apk").apply { writeText("installed-apk") }
        context.applicationInfo.sourceDir = source.path
        var now = 1_000_000L
        var calls = 0
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                calls++
                val next = when (calls) {
                    1 -> FakeResponse(
                        code = HttpURLConnection.HTTP_OK,
                        headers = mapOf("ETag" to "\"v2\"", "Cache-Control" to "public, max-age=60"),
                        body = releaseBody("sha256:newer")
                    )
                    2 -> throw IOException("offline")
                    3 -> FakeResponse(
                        code = HttpURLConnection.HTTP_FORBIDDEN,
                        headers = mapOf("X-RateLimit-Remaining" to "0", "X-RateLimit-Reset" to "1500")
                    )
                    4 -> FakeResponse(
                        code = HttpURLConnection.HTTP_FORBIDDEN,
                        headers = mapOf("Retry-After" to "120")
                    )
                    else -> FakeResponse(code = HttpURLConnection.HTTP_NOT_MODIFIED)
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(next.code)
                    .message("")
                    .headers(next.headers.toHeaders())
                    .body(next.body.toResponseBody())
                    .build()
            }
            .build()
        val updater = SelfUpdater(context, this, installer, client, { now }, dispatcher)

        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(SelfUpdate.Available, updater.status.value)

        now += 60_000L
        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(SelfUpdate.Available, updater.status.value)
        assertEquals(2, calls)

        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(SelfUpdate.Available, updater.status.value)
        assertEquals(3, calls)

        now = 1_499_000L
        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(3, calls)

        now = 1_500_000L
        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(4, calls)

        now = 1_619_000L
        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(4, calls)

        now = 1_620_000L
        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(5, calls)
        assertEquals(SelfUpdate.Available, updater.status.value)
    }

    @Test
    fun `ignores releases with non-https download URLs`() = runTest(dispatcher) {
        val source = File(context.cacheDir, "installed.apk").apply { writeText("installed-apk") }
        context.applicationInfo.sourceDir = source.path
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(HttpURLConnection.HTTP_OK)
                    .message("")
                    .body(
                        """{"assets":[{"name":"AppUpdater.apk","browser_download_url":"http://example.invalid/AppUpdater.apk","digest":"sha256:newer"}]}"""
                            .toResponseBody()
                    )
                    .build()
            }
            .build()
        val updater = SelfUpdater(context, this, installer, client, { 0L }, dispatcher)

        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(SelfUpdate.Idle, updater.status.value)
    }

    @Test
    fun `refreshes release metadata when retrying after rolling tag update`() = runTest(dispatcher) {
        val source = File(context.cacheDir, "installed.apk").apply { writeText("installed-apk") }
        context.applicationInfo.sourceDir = source.path
        val apkBytes = "updated-apk-v2"
        val updatedDigest = apkBytes.byteInputStream().use(::sha256)
        var metadataCalls = 0
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                val next = if (request.url.encodedPath.endsWith("/AppUpdater.apk")) {
                    FakeResponse(code = HttpURLConnection.HTTP_OK, body = apkBytes)
                } else {
                    metadataCalls++
                    if (metadataCalls == 1) {
                        FakeResponse(
                            code = HttpURLConnection.HTTP_OK,
                            headers = mapOf("ETag" to "\"v1\""),
                            body = releaseBody("sha256:stale")
                        )
                    } else {
                        FakeResponse(
                            code = HttpURLConnection.HTTP_OK,
                            headers = mapOf("ETag" to "\"v2\""),
                            body = releaseBody(updatedDigest)
                        )
                    }
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(next.code)
                    .message("")
                    .headers(next.headers.toHeaders())
                    .body(next.body.toResponseBody())
                    .build()
            }
            .build()
        Session.statuses += listOf(status(PackageInstaller.STATUS_SUCCESS).putExtra(PackageInstaller.EXTRA_PACKAGE_NAME, PACKAGE))
        val updater = SelfUpdater(context, this, installer, client, { 0L }, dispatcher)

        updater.check()
        testScheduler.advanceUntilIdle()
        assertEquals(SelfUpdate.Available, updater.status.value)

        updater.update()
        testScheduler.advanceUntilIdle()
        assertEquals(SelfUpdate.Failed, updater.status.value)

        updater.update()
        testScheduler.advanceUntilIdle()
        shadowOf(Looper.getMainLooper()).idle()
        testScheduler.advanceUntilIdle()

        assertEquals(2, metadataCalls)
        assertEquals(SelfUpdate.Installing, updater.status.value)
    }

    private suspend fun TestScope.install(): Result<String> {
        val apk = ApkSource("base.apk", 3) { "apk".byteInputStream() }
        val result = async { installer.install(listOf(apk), packageName = PACKAGE) }
        while (!result.isCompleted) {
            shadowOf(Looper.getMainLooper()).idle()
            yield()
        }
        return result.await()
    }

    private fun releaseBody(digest: String) =
        """{"assets":[{"name":"AppUpdater.apk","browser_download_url":"https://example.invalid/AppUpdater.apk","digest":"$digest"}]}"""

    private fun status(code: Int, message: String? = null) =
        Intent().putExtra(PackageInstaller.EXTRA_STATUS, code).putExtra(PackageInstaller.EXTRA_STATUS_MESSAGE, message)

    private class FakeResponse(
        val code: Int,
        val headers: Map<String, String> = emptyMap(),
        val body: String = ""
    )

    @Implements(PackageInstaller::class)
    class Installer : ShadowPackageInstaller() {
        @Implementation
        override fun createSession(params: PackageInstaller.SessionParams): Int {
            requested += ReflectionHelpers.getField<Int>(params, "requireUserAction")
            return super.createSession(params)
        }

        companion object {
            val requested = mutableListOf<Int>()
        }
    }

    @Implements(PackageInstaller.Session::class)
    class Session : ShadowPackageInstaller.ShadowSession() {
        @Implementation
        override fun commit(statusReceiver: IntentSender) {
            statuses.removeFirst().forEach { statusReceiver.sendIntent(RuntimeEnvironment.getApplication(), 0, it, null, null) }
        }

        companion object {
            val statuses = ArrayDeque<List<Intent>>()
        }
    }

    private companion object {
        const val PACKAGE = "com.example.app"
        const val CONFIRM = "android.content.pm.action.CONFIRM_INSTALL"
    }
}
