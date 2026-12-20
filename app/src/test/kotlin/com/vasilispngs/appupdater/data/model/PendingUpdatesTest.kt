package com.vasilispngs.appupdater.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingUpdatesTest {
    @Test
    fun `drops installed Google Play version while keeping a newer APKMirror update`() {
        val update = AppUpdateInfo(
            packageName = "com.example.app",
            appName = "App",
            newVersionName = "2.0",
            newVersionCode = 200L,
            publishedAt = null,
            apkMirrorUrl = "https://www.apkmirror.com/apk/com.example.app/",
            playAvailable = true,
            playUpdate = PlayVersion("1.5", 150L)
        )

        val remaining = listOf(update).pending(listOf(installed(150L)))

        assertEquals(1, remaining.size)
        assertNull(remaining.single().playUpdate)
        assertEquals(update.apkMirrorUrl, remaining.single().apkMirrorUrl)
    }

    @Test
    fun `removes update once installed version catches up`() {
        val update = AppUpdateInfo(
            packageName = "com.example.app",
            appName = "App",
            newVersionName = "2.0",
            newVersionCode = 200L,
            publishedAt = null,
            apkMirrorUrl = null,
            playAvailable = true,
            playUpdate = PlayVersion("2.0", 200L)
        )

        assertTrue(listOf(update).pending(listOf(installed(200L))).isEmpty())
    }

    @Test
    fun `filters ignored and disabled apps without losing cached updates`() {
        val enabled = installed(150L, packageName = "com.example.enabled", isEnabled = true)
        val disabled = installed(150L, packageName = "com.example.disabled", isEnabled = false)
        val raw = listOf(
            update("com.example.enabled", "Enabled", publishedAt = 200L),
            update("com.example.disabled", "Disabled", publishedAt = 100L)
        )

        val hidden = raw.visible(listOf(enabled, disabled), includeDisabled = false, ignored = setOf(enabled.packageName))
        assertTrue(hidden.isEmpty())

        val restored = raw.visible(listOf(enabled, disabled), includeDisabled = true, ignored = emptySet())
        assertEquals(listOf("com.example.enabled", "com.example.disabled"), restored.map(AppUpdateInfo::packageName))
    }

    @Test
    fun `merges incremental scan updates while keeping newest-first order`() {
        val existing = listOf(
            update("com.example.old", "Old", publishedAt = 100L),
            update("com.example.checked", "Checked", publishedAt = 300L)
        )
        val merged = existing.mergeScan(
            checkedPackages = setOf("com.example.checked", "com.example.added"),
            found = listOf(update("com.example.added", "Added", publishedAt = 200L))
        )

        assertEquals(listOf("com.example.added", "com.example.old"), merged.map(AppUpdateInfo::packageName))
    }

    private fun update(packageName: String, appName: String, publishedAt: Long?) = AppUpdateInfo(
        packageName = packageName,
        appName = appName,
        newVersionName = "2.0",
        newVersionCode = 200L,
        publishedAt = publishedAt,
        apkMirrorUrl = null,
        playAvailable = true,
        playUpdate = PlayVersion("2.0", 200L)
    )

    private fun installed(
        versionCode: Long,
        packageName: String = "com.example.app",
        isEnabled: Boolean = true
    ) = InstalledApp(
        packageName = packageName,
        versionName = "1.5",
        versionCode = versionCode,
        minSdk = 26,
        signatureSha1s = emptySet(),
        signatureSha256s = emptySet(),
        historySha1s = emptySet(),
        isEnabled = isEnabled,
        isTelevisionBuild = false
    )
}
