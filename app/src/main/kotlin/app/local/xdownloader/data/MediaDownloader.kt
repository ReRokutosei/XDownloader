package app.local.xdownloader.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

enum class SavedMediaType(val label: String, val defaultMimeType: String) {
    VIDEO("视频", "video/mp4"),
    GIF("GIF", "video/mp4"),
    IMAGE("图片", "image/jpeg"),
    STITCH("拼接图", "image/png"),
}

data class DownloadRecord(
    val id: String,
    val fileName: String,
    val authorHandle: String,
    val mediaType: SavedMediaType,
    val mimeType: String,
    val contentUri: String,
    val timestampMs: Long,
    val tweetId: String = "",
    val authorAvatarUrl: String? = null,
) {
    val resolvedTweetUrl: String
        get() {
            val tid = tweetId.takeIf { it.isNotBlank() }
                ?: id.substringBefore('_').takeIf { it.length >= 10 && it.all(Char::isDigit) }
            val handle = authorHandle.trim().trimStart('@')
            return when {
                tid != null && handle.isNotEmpty() -> "https://x.com/$handle/status/$tid"
                tid != null -> "https://x.com/i/status/$tid"
                handle.isNotEmpty() -> "https://x.com/$handle"
                else -> "https://x.com"
            }
        }
}

object MediaDownloader {

    const val MAX_HISTORY = 500
    private const val PREFS_NAME = "xdownloader_prefs"
    private const val KEY_COOKIE = "x_cookie"
    private const val KEY_HISTORY = "download_history"
    private const val KEY_STITCH_FORMAT = "stitch_format"
    private const val KEY_STITCH_QUALITY = "stitch_quality"

    fun loadCookie(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_COOKIE, "")
            .orEmpty()

    fun saveCookie(context: Context, cookie: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_COOKIE, cookie.trim())
            .apply()
    }

    fun loadStitchFormat(context: Context): StitchOutputFormat {
        val code = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_STITCH_FORMAT, StitchOutputFormat.PNG.code)
        return StitchOutputFormat.fromCode(code)
    }

    fun saveStitchFormat(context: Context, format: StitchOutputFormat) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_STITCH_FORMAT, format.code)
            .apply()
    }

    fun loadStitchQuality(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_STITCH_QUALITY, 95)
            .coerceIn(1, 100)

    fun saveStitchQuality(context: Context, quality: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_STITCH_QUALITY, quality.coerceIn(1, 100))
            .apply()
    }

    fun loadHistory(context: Context): List<DownloadRecord> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_HISTORY, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val typeName = o.optString("mediaType", "")
                    val type = SavedMediaType.entries.firstOrNull { it.name == typeName }
                        ?: if (o.optBoolean("isGif")) SavedMediaType.GIF else SavedMediaType.VIDEO
                    val mime = o.optString("mimeType", "").ifBlank { type.defaultMimeType }
                    add(
                        DownloadRecord(
                            id = o.optString("id"),
                            fileName = o.optString("fileName"),
                            authorHandle = o.optString("authorHandle"),
                            mediaType = type,
                            mimeType = mime,
                            contentUri = o.optString("contentUri"),
                            timestampMs = o.optLong("timestampMs"),
                            tweetId = o.optString("tweetId", ""),
                            authorAvatarUrl = o.optString("authorAvatarUrl", "").takeIf { it.isNotBlank() },
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveHistory(context: Context, list: List<DownloadRecord>) {
        val snapshot = list.take(MAX_HISTORY)
        val arr = JSONArray()
        snapshot.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("fileName", rec.fileName)
                    put("authorHandle", rec.authorHandle)
                    put("mediaType", rec.mediaType.name)
                    put("mimeType", rec.mimeType)
                    put("isGif", rec.mediaType == SavedMediaType.GIF)
                    put("contentUri", rec.contentUri)
                    put("timestampMs", rec.timestampMs)
                    if (rec.tweetId.isNotBlank()) put("tweetId", rec.tweetId)
                    if (!rec.authorAvatarUrl.isNullOrBlank()) put("authorAvatarUrl", rec.authorAvatarUrl)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HISTORY, arr.toString())
            .apply()
    }

    suspend fun downloadToMediaStore(
        context: Context,
        url: String,
        fileName: String,
        onProgress: (Float) -> Unit,
    ): Uri = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/XDownloader")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("无法创建 MediaStore 视频条目")

        try {
            val req = Request.Builder().url(url).build()
            executeCancellable(req) { resp, job ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("下载失败 HTTP ${resp.code}")
                }
                val body = resp.body
                val totalBytes = body.contentLength()
                val out = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("无法打开输出流")

                out.use { outputStream ->
                    body.byteStream().use { inputStream ->
                        copyStreamCancellable(inputStream, outputStream, totalBytes, job, onProgress)
                    }
                }
            }

            runCatching {
                resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                    Mp4CttsFixer.fixInPlace(pfd)
                }
            }

            val done = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
            onProgress(1f)
            uri
        } catch (e: Exception) {
            try {
                resolver.delete(uri, null, null)
            } catch (_: Exception) {
            }
            throw e
        }
    }

    suspend fun downloadImageToMediaStore(
        context: Context,
        url: String,
        fileName: String,
        mimeType: String,
        onProgress: (Float) -> Unit = {},
    ): Uri = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/XDownloader")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("无法创建 MediaStore 图片条目")

        try {
            val req = Request.Builder().url(url).build()
            executeCancellable(req) { resp, job ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("下载失败 HTTP ${resp.code}")
                }
                val body = resp.body
                val totalBytes = body.contentLength()
                val out = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("无法打开输出流")

                out.use { outputStream ->
                    body.byteStream().use { inputStream ->
                        copyStreamCancellable(inputStream, outputStream, totalBytes, job, onProgress)
                    }
                }
            }

            val done = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
            onProgress(1f)
            uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    suspend fun downloadToFile(
        url: String,
        targetFile: File,
        onProgress: (Float) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(url).build()
            executeCancellable(req) { resp, job ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("下载失败 HTTP ${resp.code}")
                }
                val body = resp.body
                val totalBytes = body.contentLength()
                targetFile.outputStream().use { outputStream ->
                    body.byteStream().use { inputStream ->
                        copyStreamCancellable(inputStream, outputStream, totalBytes, job, onProgress)
                    }
                }
            }
            targetFile
        } catch (e: Throwable) {
            runCatching { targetFile.delete() }
            throw e
        }
    }

    private suspend fun <T> executeCancellable(
        request: Request,
        block: (Response, Job?) -> T,
    ): T {
        val call = XExtractor.httpClient.newCall(request)
        val job = currentCoroutineContext()[Job]
        val handle = job?.invokeOnCompletion { cause ->
            if (cause != null) {
                call.cancel()
            }
        }
        return try {
            job?.ensureActive()
            call.execute().use { resp ->
                job?.ensureActive()
                block(resp, job)
            }
        } catch (e: IOException) {
            job?.ensureActive()
            throw e
        } finally {
            handle?.dispose()
        }
    }

    private fun copyStreamCancellable(
        inputStream: InputStream,
        outputStream: OutputStream,
        totalBytes: Long,
        job: Job?,
        onProgress: (Float) -> Unit,
    ) {
        val buffer = ByteArray(16 * 1024)
        var copied = 0L
        while (true) {
            job?.ensureActive()
            val read = inputStream.read(buffer)
            if (read == -1) break
            job?.ensureActive()
            outputStream.write(buffer, 0, read)
            copied += read
            if (totalBytes > 0) {
                onProgress((copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
            }
        }
        outputStream.flush()
    }
}
