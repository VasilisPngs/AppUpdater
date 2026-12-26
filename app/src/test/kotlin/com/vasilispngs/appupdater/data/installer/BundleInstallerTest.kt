package com.vasilispngs.appupdater.data.installer

import android.net.Uri
import androidx.core.net.toUri
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.FailureException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class BundleInstallerTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()
    private val installer = BundleInstaller(context, PackageInstallerManager(context))

    @Test
    fun `resolves file URIs directly without copying or marking for deletion`() {
        val source = temp.newFile("app.apkm").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        val (resolved, isTemporary) = installer.resolveArchive(Uri.fromFile(source))

        assertEquals(source.canonicalFile, resolved.canonicalFile)
        assertFalse(isTemporary)
        assertTrue(source.exists())
    }

    @Test
    fun `rejects missing file URIs as BadFile`() {
        val missing = File(temp.root, "missing.apkm")

        val exception = assertThrows(FailureException::class.java) {
            installer.resolveArchive(Uri.fromFile(missing))
        }

        assertEquals(Failure.BadFile, exception.failure)
    }

    @Test
    fun `treats an APK with nested APK assets as a single APK`() {
        val apk = temp.newFile("app.apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(byteArrayOf(1))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("assets/companion.apk"))
            zip.write(byteArrayOf(2))
            zip.closeEntry()
        }

        ZipFile(apk).use { zip ->
            assertTrue(installer.apkEntries(zip).isEmpty())
        }
    }

    @Test
    fun `deletes an installed file inside Downloads and keeps files outside Downloads`() {
        val downloads = temp.newFolder("Download")
        val usb = temp.newFolder("USB")
        val downloaded = File(downloads, "app.apkm").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val removable = File(usb, "app.apkm").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        assertTrue(installer.deleteFromDownloads(Uri.fromFile(downloaded), downloaded, downloaded.name, downloads))
        assertFalse(downloaded.exists())

        assertFalse(installer.deleteFromDownloads(Uri.fromFile(removable), removable, removable.name, downloads))
        assertTrue(removable.exists())
    }

    @Test
    fun `deletes a matching Downloads copy for read-only content URIs only when content matches`() {
        val downloads = temp.newFolder("Download")
        val contentUri = "content://com.android.chrome.FileProvider/downloads/app.apkm".toUri()
        val cached = temp.newFile("bundle_cached.apkm").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }
        val different = File(downloads, "app.apkm").apply { writeBytes(byteArrayOf(9, 9, 9, 9)) }

        assertFalse(installer.deleteFromDownloads(contentUri, cached, "app.apkm", downloads))
        assertTrue(different.exists())

        different.writeBytes(byteArrayOf(5, 6, 7, 8))
        assertTrue(installer.deleteFromDownloads(contentUri, cached, "app.apkm", downloads))
        assertFalse(different.exists())
    }

    @Test
    fun `cleans stale bundle cache files while keeping unrelated cache files`() {
        val stale = File(context.cacheDir, "bundle_orphan").apply { writeBytes(byteArrayOf(1, 2)) }
        val other = File(context.cacheDir, "keep.tmp").apply { writeBytes(byteArrayOf(3, 4)) }
        try {
            runBlocking { installer.cleanStale() }

            assertFalse(stale.exists())
            assertTrue(other.exists())
        } finally {
            stale.delete()
            other.delete()
        }
    }

    @Test
    fun `disambiguates duplicate split basenames across archive directories`() {
        val bundle = temp.newFile("nested.apks")
        ZipOutputStream(bundle.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("a/base.apk"))
            zip.write(byteArrayOf(1, 2))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("b/base.apk"))
            zip.write(byteArrayOf(3, 4, 5))
            zip.closeEntry()
        }

        ZipFile(bundle).use { zip ->
            val sources = installer.sources(zip, bundle, installer.apkEntries(zip))

            assertEquals(listOf("base.apk", "2_base.apk"), sources.map(ApkSource::name))
            assertEquals(listOf(2, 3), sources.map { it.openStream().use { stream -> stream.readBytes().size } })
        }
    }

    @Test
    @Config(qualifiers = "en-rUS-xxhdpi")
    fun `skips macOS metadata entries and handles backslash split paths`() {
        val bundle = temp.newFile("windows_macos.xapk")
        ZipOutputStream(bundle.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("__MACOSX/._base.apk"))
            zip.write(byteArrayOf(0))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("splits\\._split_config.arm64_v8a.apk"))
            zip.write(byteArrayOf(0))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("splits\\base.apk"))
            zip.write(byteArrayOf(1, 2))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("splits\\split_config.xxhdpi.apk"))
            zip.write(byteArrayOf(3, 4))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("splits\\split_config.mdpi.apk"))
            zip.write(byteArrayOf(5, 6))
            zip.closeEntry()
        }

        ZipFile(bundle).use { zip ->
            val entries = installer.apkEntries(zip)
            val sources = installer.sources(zip, bundle, entries)

            assertEquals(3, entries.size)
            assertEquals(listOf("base.apk", "split_config.xxhdpi.apk"), sources.map(ApkSource::name))
        }
    }

    @Test
    fun `rejects a plain ZIP without AndroidManifest or APK entries as BadFile`() {
        val archive = temp.newFile("notes.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("readme.txt"))
            zip.write("hello".toByteArray())
            zip.closeEntry()
        }

        ZipFile(archive).use { zip ->
            val entries = installer.apkEntries(zip)
            val exception = assertThrows(FailureException::class.java) {
                installer.sources(zip, archive, entries)
            }

            assertEquals(Failure.BadFile, exception.failure)
        }
    }
}
