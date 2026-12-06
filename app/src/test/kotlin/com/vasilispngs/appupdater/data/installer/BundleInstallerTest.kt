package com.vasilispngs.appupdater.data.installer

import android.net.Uri
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.FailureException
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
import java.io.File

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
}
