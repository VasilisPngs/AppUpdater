package com.vasilispngs.appupdater.data.installer

import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal fun InputStream.rebuild(old: File): InputStream {
    val file = try {
        RandomAccessFile(old, "r")
    } catch (exception: Throwable) {
        close()
        throw exception
    }
    return try {
        PatchedStream(this, file)
    } catch (exception: Throwable) {
        file.use { this@rebuild.close() }
        throw exception
    }
}

private class PatchedStream(private val patch: InputStream, private val old: RandomAccessFile) : InputStream() {
    private val oldSize = old.length()
    private val word = ByteBuffer.allocate(Long.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
    private val oldBytes = ByteArray(COPY_BUFFER_SIZE)
    private val newSize = header()
    private var written = 0L
    private var oldPosition = 0L
    private var diffBytes = 0L
    private var extraBytes = 0L
    private var seek = 0L

    override fun read(): Int {
        val single = ByteArray(1)
        return if (read(single, 0, 1) < 0) -1 else single[0].toInt() and BYTE_MASK
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        while (diffBytes == 0L && extraBytes == 0L) {
            if (written == newSize) return -1
            oldPosition += seek
            diffBytes = offset()
            extraBytes = offset()
            seek = offset()
            if (diffBytes < 0 || extraBytes < 0 || diffBytes > newSize - written || extraBytes > newSize - written - diffBytes) {
                throw IOException()
            }
        }
        val count: Int
        if (diffBytes > 0) {
            count = minOf(diffBytes, length.toLong(), oldBytes.size.toLong()).toInt()
            readFully(buffer, offset, count)
            readOld(count)
            for (index in 0 until count) {
                buffer[offset + index] = (buffer[offset + index] + oldBytes[index]).toByte()
            }
            oldPosition += count
            diffBytes -= count
        } else {
            count = minOf(extraBytes, length.toLong()).toInt()
            readFully(buffer, offset, count)
            extraBytes -= count
        }
        written += count
        return count
    }

    override fun close() {
        old.use { patch.close() }
    }

    private fun header(): Long {
        val magic = ByteArray(MAGIC.size)
        readFully(magic, 0, magic.size)
        if (!magic.contentEquals(MAGIC)) throw IOException()
        return offset().also { if (it < 0) throw IOException() }
    }

    private fun readOld(count: Int) {
        oldBytes.fill(0, 0, count)
        val start = oldPosition.coerceAtLeast(0)
        val end = (oldPosition + count).coerceAtMost(oldSize)
        if (start < end) {
            old.seek(start)
            old.readFully(oldBytes, (start - oldPosition).toInt(), (end - start).toInt())
        }
    }

    private fun offset(): Long {
        readFully(word.array(), 0, Long.SIZE_BYTES)
        val value = word.getLong(0)
        return if (value < 0) -(value and Long.MAX_VALUE) else value
    }

    private fun readFully(buffer: ByteArray, offset: Int, count: Int) {
        if (patch.readNBytes(buffer, offset, count) < count) throw EOFException()
    }

    private companion object {
        val MAGIC = "ENDSLEY/BSDIFF43".toByteArray(Charsets.US_ASCII)
        const val BYTE_MASK = 0xFF
    }
}
