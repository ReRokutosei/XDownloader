package app.local.xdownloader.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.local.xdownloader.demo.DemoModeHook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max

object MediaPreviewLoader {

    private const val MAX_REMOTE_IMAGE_BYTES = 10L * 1024 * 1024

    private val thumbCache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            max(1, value.width * value.height * 4)
    }

    private val avatarCache = object : LruCache<String, ImageBitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            max(1, value.width * value.height * 4)
    }

    private fun safeHandleKey(handle: String): String =
        handle.trim().trimStart('@').lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .ifBlank { "unknown" }

    private fun avatarFile(context: Context, handle: String): File {
        val dir = File(context.filesDir, "avatars")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${safeHandleKey(handle)}.img")
    }

    suspend fun loadThumbnail(
        context: Context,
        contentUri: String,
        isVideo: Boolean,
        reqWidth: Int = 720,
        reqHeight: Int = 360,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        DemoModeHook.loadAssetBitmap(context, contentUri)?.let { return@withContext it }
        val cacheKey = "$contentUri@${reqWidth}x${reqHeight}"
        thumbCache.get(cacheKey)?.let { return@withContext it }

        val uri = runCatching { Uri.parse(contentUri) }.getOrNull() ?: return@withContext null
        val bitmap: Bitmap? = runCatching {
            context.contentResolver.loadThumbnail(uri, Size(reqWidth, reqHeight), null)
        }.getOrNull() ?: if (isVideo) {
            loadVideoFrameFallback(context, uri)
        } else {
            decodeSampledBitmap(context, uri, max(reqWidth, reqHeight))
        }

        bitmap?.asImageBitmap()?.also { thumbCache.put(cacheKey, it) }
    }

    suspend fun loadFullImage(
        context: Context,
        contentUri: String,
        maxDim: Int = 4096,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        DemoModeHook.loadAssetBitmap(context, contentUri)?.let { return@withContext it }
        val uri = runCatching { Uri.parse(contentUri) }.getOrNull() ?: return@withContext null
        decodeSampledBitmap(context, uri, maxDim)?.asImageBitmap()
    }

    suspend fun loadRemotePreview(
        url: String?,
        maxDim: Int = 480,
        context: Context? = null,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        if (context != null) {
            DemoModeHook.loadAssetBitmap(context, url)?.let { return@withContext it }
        }
        val trimmed = url?.trim()?.takeIf { it.startsWith("http") } ?: return@withContext null
        val cacheKey = "remote:$trimmed@$maxDim"
        thumbCache.get(cacheKey)?.let { return@withContext it }

        val bytes = readBoundedBytes(trimmed) ?: return@withContext null
        if (bytes.isEmpty()) return@withContext null

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return@withContext null

        var sampleSize = 1
        while (rawW / sampleSize > maxDim || rawH / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        }.getOrNull() ?: return@withContext null

        bitmap.asImageBitmap().also { thumbCache.put(cacheKey, it) }
    }

    suspend fun loadAvatar(
        context: Context,
        handle: String,
        avatarUrl: String?,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        DemoModeHook.loadAssetBitmap(context, avatarUrl)?.let { return@withContext it }
        val key = safeHandleKey(handle)
        avatarCache.get(key)?.let { return@withContext it }

        val file = avatarFile(context, handle)
        if (file.exists() && file.length() > 0L) {
            val cached = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
            if (cached != null) {
                return@withContext cached.asImageBitmap().also { avatarCache.put(key, it) }
            }
        }

        val url = avatarUrl?.trim()?.takeIf { it.startsWith("http") } ?: return@withContext null
        val bytes = readBoundedBytes(url) ?: return@withContext null

        if (bytes.isEmpty()) return@withContext null
        val decoded = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
            ?: return@withContext null

        val tmp = File(file.parentFile, "${file.name}.${UUID.randomUUID()}.tmp")
        runCatching {
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(file)) {
                file.writeBytes(bytes)
            }
        }
        runCatching {
            if (tmp.exists()) tmp.delete()
        }

        decoded.asImageBitmap().also { avatarCache.put(key, it) }
    }

    private fun readBoundedBytes(
        url: String,
        maxBytes: Long = MAX_REMOTE_IMAGE_BYTES,
    ): ByteArray? = runCatching {
        val req = Request.Builder().url(url).build()
        XExtractor.httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body
            val contentLength = body.contentLength()
            if (contentLength > maxBytes) return@use null
            val initialCap = if (contentLength in 1..maxBytes) contentLength.toInt() else 16 * 1024
            val out = ByteArrayOutputStream(initialCap)
            val buf = ByteArray(8 * 1024)
            var total = 0L
            var exceeded = false
            body.byteStream().use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) {
                        exceeded = true
                        break
                    }
                    out.write(buf, 0, read)
                }
            }
            if (exceeded) null else out.toByteArray()
        }
    }.getOrNull()

    private suspend fun loadVideoFrameFallback(context: Context, uri: Uri): Bitmap? {
        val direct = extractVideoFrame { r -> r.setDataSource(context, uri) }
        if (direct != null) return direct

        val fixedFile = Mp4CttsFixer.ensureFixedCacheCopy(context, uri) ?: return null
        return extractVideoFrame { r -> r.setDataSource(fixedFile.absolutePath) }
    }

    private fun extractVideoFrame(configure: (MediaMetadataRetriever) -> Unit): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            configure(retriever)
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_NEXT_SYNC)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val readResult = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
        }
        if (readResult.isFailure) return null

        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sampleSize = 1
        while (rawW / sampleSize > maxDim || rawH / sampleSize > maxDim) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull()
    }
}
