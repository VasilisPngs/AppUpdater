package com.vasilispngs.appupdater.data.installer

import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.model.AppFilePatch
import com.aurora.gplayapi.model.PatchFormat
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.FailureException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

class PlayPatchTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `rebuilds a Google Play file from the installed copy and its patch`() {
        val installed = installed()
        val stream = checkNotNull(ByteArrayInputStream(gzip(patch(NEW, RECORDS))).gunzipped()).rebuild(installed)

        val rebuilt = apk(NEW).verified(stream) {}.use { it.readBytes() }

        assertArrayEquals(NEW, rebuilt)
    }

    @Test
    fun `refuses a patch that is not in Google Play's bsdiff format and closes it`() {
        var closed = false
        val notPatch = object : ByteArrayInputStream(ByteArray(64) { 1 }) {
            override fun close() {
                closed = true
                super.close()
            }
        }

        assertThrows(IOException::class.java) { val _ = notPatch.rebuild(installed()) }
        assertTrue(closed)
    }

    @Test
    fun `refuses a patch that ends early`() {
        val whole = patch(NEW, RECORDS)
        val stream = ByteArrayInputStream(whole.copyOf(whole.size - 10)).rebuild(installed())

        assertThrows(EOFException::class.java) { val _ = stream.use { it.readBytes() } }
    }

    @Test
    fun `uses a patch only on the installed copy Google Play built it from`() {
        val installed = installed()
        val other = folder.newFile().apply { writeBytes(OLD.copyOf().also { it[0] = (it[0] + 1).toByte() }) }
        val apk = patched(AppFilePatch(baseSha1 = OLD.digest("SHA-1"), url = PATCH_URL, format = PatchFormat.GZIPPED_BSDIFF.value))

        assertEquals(installed, apk.patchBase(installed))
        assertNull(apk.patchBase(other))
        assertNull(apk.patchBase(File(folder.root, "missing.apk")))
    }

    @Test
    fun `checks the installed copy against SHA-256 when Google Play sends it`() {
        val installed = installed()
        val other = folder.newFile().apply { writeBytes(OLD.copyOf().also { it[0] = (it[0] + 1).toByte() }) }
        val apk = patched(
            AppFilePatch(
                baseSha1 = OLD.digest("SHA-1"),
                baseSha256 = other.readBytes().digest("SHA-256"),
                url = PATCH_URL,
                format = PatchFormat.GZIPPED_BSDIFF.value
            )
        )

        assertNull(apk.patchBase(installed))
        assertEquals(other, apk.patchBase(other))
    }

    @Test
    fun `downloads the whole file when Google Play sends a patch it cannot apply`() {
        val installed = installed()
        val gdiff = patched(AppFilePatch(baseSha1 = OLD.digest("SHA-1"), url = PATCH_URL, format = PatchFormat.GZIPPED_GDIFF.value))
        val withoutUrl = patched(AppFilePatch(baseSha1 = OLD.digest("SHA-1"), format = PatchFormat.GZIPPED_BSDIFF.value))

        assertNull(gdiff.patchBase(installed))
        assertNull(withoutUrl.patchBase(installed))
        assertNull(apk(NEW).patchBase(installed))
    }

    @Test
    fun `falls back to the whole file only on stream or verification failures`() {
        assertTrue(IOException().isPatchFailure())
        assertTrue(EOFException().isPatchFailure())
        assertTrue(FailureException(Failure.Unverified).isPatchFailure())
        assertFalse(FailureException(Failure.Storage, IOException()).isPatchFailure())
        assertFalse(FailureException(Failure.PlayUnavailable).isPatchFailure())
        assertFalse(FailureException(Failure.Conflict).isPatchFailure())
        assertFalse(Result.success(Unit).exceptionOrNull().isPatchFailure())
    }

    private fun installed(): File = folder.newFile().apply { writeBytes(OLD) }

    private fun apk(content: ByteArray) =
        AppFile(name = "base.apk", url = "https://example.com/base", size = content.size.toLong(), sha256 = content.digest("SHA-256"))

    private fun patched(patch: AppFilePatch) = apk(NEW).copy(patch = patch)

    private class Record(val diff: ByteArray, val extra: ByteArray, val seek: Long)

    private companion object {
        const val PATCH_URL = "https://example.com/patch"
        val OLD = ByteArray(10_000) { (it * 31 % 251).toByte() }
        val NEW: ByteArray
        val RECORDS: List<Record>

        init {
            val raised = ByteArray(5_000) { (OLD[it] + 7).toByte() }
            val extra = ByteArray(100) { 0x55 }
            val kept = OLD.copyOfRange(3_000, 6_000)
            val past = ByteArray(400) { 9 }
            NEW = raised + extra + kept + past
            RECORDS = listOf(
                Record(ByteArray(5_000) { 7 }, extra, -2_000),
                Record(ByteArray(3_000), ByteArray(0), 3_800),
                Record(ByteArray(400) { (9 - (OLD.getOrNull(9_800 + it)?.toInt() ?: 0)).toByte() }, ByteArray(0), 0)
            )
        }

        fun patch(new: ByteArray, records: List<Record>): ByteArray = ByteArrayOutputStream().apply {
            write("ENDSLEY/BSDIFF43".toByteArray(Charsets.US_ASCII))
            write(offset(new.size.toLong()))
            records.forEach { record ->
                write(offset(record.diff.size.toLong()))
                write(offset(record.extra.size.toLong()))
                write(offset(record.seek))
                write(record.diff)
                write(record.extra)
            }
        }.toByteArray()

        fun offset(value: Long): ByteArray =
            ByteBuffer.allocate(Long.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).putLong(if (value < 0) -value or Long.MIN_VALUE else value).array()

        fun gzip(bytes: ByteArray): ByteArray = ByteArrayOutputStream().also { output -> GZIPOutputStream(output).use { it.write(bytes) } }.toByteArray()

        fun ByteArray.digest(algorithm: String): String = MessageDigest.getInstance(algorithm).digest(this).toHexString()
    }
}
