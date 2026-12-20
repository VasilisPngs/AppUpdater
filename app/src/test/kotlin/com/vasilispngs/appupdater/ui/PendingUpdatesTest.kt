package com.vasilispngs.appupdater.ui

import com.vasilispngs.appupdater.data.model.AppUpdateInfo
import com.vasilispngs.appupdater.data.model.InstalledApp
import com.vasilispngs.appupdater.data.model.PlayVersion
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

    private fun installed(versionCode: Long) = InstalledApp(
        packageName = "com.example.app",
        versionName = "1.5",
        versionCode = versionCode,
        minSdk = 26,
        signatureSha1s = emptySet(),
        signatureSha256s = emptySet(),
        historySha1s = emptySet(),
        isEnabled = true,
        isTelevisionBuild = false
    )
}
