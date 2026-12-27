package app.local.xdownloader.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest

/**
 * Repairs malformed `ctts` box headers emitted by Twitter's `Twitter-vork muxer`
 * (writes version=0, flags=1 instead of version=0, flags=0), which causes Android's
 * MPEG4Extractor / MediaStore / MediaPlayer to report zero tracks.
 */
object Mp4CttsFixer {

    private val CONTAINER_BOXES = setOf("moov", "trak", "mdia", "minf", "stbl")

    fun fixInPlace(pfd: ParcelFileDescriptor): Boolean {
        return runCatching {
            RandomAccessFile("/proc/self/fd/${pfd.fd}", "rw").use { raf ->
                fixChannel(raf.channel)
            }
        }.getOrDefault(false)
    }

    fun fixFileInPlace(file: File): Boolean {
        return runCatching {
            RandomAccessFile(file, "rw").use { raf ->
                fixChannel(raf.channel)
            }
        }.getOrDefault(false)
    }

    /**
     * Copies a MediaStore MP4 URI to cache and repairs malformed `ctts` flags if present.
     * Used as a fallback for GIF MP4s downloaded before the download-time fix.
     */
    suspend fun ensureFixedCacheCopy(context: Context, uri: Uri): File? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "fixed_mp4").apply { mkdirs() }
        val key = cacheKeyForUri(uri)
        val cached = File(dir, "$key.mp4")
        if (cached.exists() && cached.length() > 0L) {
            return@withContext cached
        }
        val tmp = File(dir, "$key.tmp")
        return@withContext runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            } ?: return@runCatching null

            val patched = fixFileInPlace(tmp)
            if (!patched) {
                tmp.delete()
                return@runCatching null
            }
            if (!tmp.renameTo(cached)) {
                tmp.copyTo(cached, overwrite = true)
                tmp.delete()
            }
            pruneCache(dir)
            cached
        }.onFailure {
            tmp.delete()
        }.getOrNull()
    }

    private fun cacheKeyForUri(uri: Uri): String {
        runCatching { ContentUris.parseId(uri) }.getOrNull()?.let { return "ms_$it" }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(uri.toString().toByteArray(Charsets.UTF_8))
        return buildString(16) {
            for (i in 0 until 8) {
                val v = digest[i].toInt() and 0xFF
                append(v.toString(16).padStart(2, '0'))
            }
        }
    }

    private fun pruneCache(dir: File, maxFiles: Int = 30) {
        val mp4Files = dir.listFiles { file ->
            file.isFile && file.name.endsWith(".mp4")
        } ?: return
        if (mp4Files.size <= maxFiles) return
        mp4Files.sortedBy { it.lastModified() }
            .take(mp4Files.size - maxFiles)
            .forEach { it.delete() }
    }

    private fun fixChannel(channel: FileChannel): Boolean {
        val fileSize = channel.size()
        if (fileSize < 16L) return false
        return scanContainer(channel, 0L, fileSize, depth = 0)
    }

    private fun scanContainer(channel: FileChannel, start: Long, end: Long, depth: Int): Boolean {
        if (depth > 8) return false
        var pos = start
        var patchedAny = false
        val headerBuf = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN)

        while (pos + 8L <= end) {
            headerBuf.clear()
            headerBuf.limit(8)
            if (readFully(channel, headerBuf, pos) < 8) break
            headerBuf.flip()

            val size32 = headerBuf.int.toLong() and 0xFFFF_FFFFL
            val typeBytes = ByteArray(4)
            headerBuf.get(typeBytes)
            val type = String(typeBytes, Charsets.ISO_8859_1)

            val headerSize: Long
            val boxSize: Long
            when (size32) {
                0L -> {
                    headerSize = 8L
                    boxSize = end - pos
                }
                1L -> {
                    if (pos + 16L > end) break
                    headerBuf.clear()
                    headerBuf.limit(8)
                    if (readFully(channel, headerBuf, pos + 8L) < 8) break
                    headerBuf.flip()
                    boxSize = headerBuf.long
                    headerSize = 16L
                }
                else -> {
                    headerSize = 8L
                    boxSize = size32
                }
            }

            if (boxSize < headerSize || boxSize > end - pos) break
            val contentStart = pos + headerSize
            val contentEnd = pos + boxSize

            if (type in CONTAINER_BOXES) {
                if (scanContainer(channel, contentStart, contentEnd, depth + 1)) {
                    patchedAny = true
                }
            } else if (type == "ctts" && patchCttsBox(channel, contentStart, contentEnd)) {
                patchedAny = true
            }

            pos = contentEnd
        }
        return patchedAny
    }

    private fun patchCttsBox(channel: FileChannel, contentStart: Long, contentEnd: Long): Boolean {
        val contentLen = contentEnd - contentStart
        if (contentLen < 8L) return false

        val metaBuf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
        if (readFully(channel, metaBuf, contentStart) < 8) return false
        metaBuf.flip()

        val verAndFlags = metaBuf.int
        val entryCount = metaBuf.int.toLong() and 0xFFFF_FFFFL

        // Twitter-vork muxer writes version=0, flags=1 (0x00000001) instead of 0x00000000.
        if (verAndFlags != 0x0000_0001) return false
        if (8L + entryCount * 8L != contentLen) return false

        val entryBuf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
        for (i in 0L until entryCount) {
            entryBuf.clear()
            if (readFully(channel, entryBuf, contentStart + 8L + i * 8L) < 8) return false
            entryBuf.flip()
            entryBuf.int // sample_count
            val sampleOffset = entryBuf.int.toLong() and 0xFFFF_FFFFL
            if (sampleOffset >= 0x8000_0000L) {
                return false
            }
        }

        val zero = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(0)
        zero.flip()
        var written = 0
        while (zero.hasRemaining()) {
            val n = channel.write(zero, contentStart + written)
            if (n <= 0) return false
            written += n
        }
        return true
    }

    private fun readFully(channel: FileChannel, buf: ByteBuffer, position: Long): Int {
        var total = 0
        var pos = position
        while (buf.hasRemaining()) {
            val n = channel.read(buf, pos)
            if (n <= 0) break
            total += n
            pos += n
        }
        return total
    }
}
