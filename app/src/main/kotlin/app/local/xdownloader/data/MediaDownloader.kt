package app.local.xdownloader.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.StringRes
import app.local.xdownloader.R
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

enum class SavedMediaType(@StringRes val labelRes: Int, val defaultMimeType: String) {
    VIDEO(R.string.media_type_video, "video/mp4"),
    GIF(R.string.media_type_gif, "video/mp4"),
    IMAGE(R.string.media_type_image, "image/jpeg"),
    STITCH(R.string.media_type_stitch, "image/png"),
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
    ): Uri = downloadToPendingMediaStore(
        context = context,
        collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        url = url,
        fileName = fileName,
        mimeType = "video/mp4",
        relativePath = "${Environment.DIRECTORY_MOVIES}/XDownloader",
        insertErrorMessage = context.getString(R.string.error_create_mediastore_video),
        onProgress = onProgress,
        postWrite = { resolver, uri ->
            runCatching {
                resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                    Mp4CttsFixer.fixInPlace(pfd)
                }
            }
        },
    )

    suspend fun downloadImageToMediaStore(
        context: Context,
        url: String,
        fileName: String,
        mimeType: String,
        onProgress: (Float) -> Unit = {},
    ): Uri = downloadToPendingMediaStore(
        context = context,
        collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        url = url,
        fileName = fileName,
        mimeType = mimeType,
        relativePath = "${Environment.DIRECTORY_PICTURES}/XDownloader",
        insertErrorMessage = context.getString(R.string.error_create_mediastore_image),
        onProgress = onProgress,
    )

    private suspend fun downloadToPendingMediaStore(
        context: Context,
        collectionUri: Uri,
        url: String,
        fileName: String,
        mimeType: String,
        relativePath: String,
        insertErrorMessage: String,
        onProgress: (Float) -> Unit,
        postWrite: ((ContentResolver, Uri) -> Unit)? = null,
    ): Uri = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = resolver.insert(collectionUri, values)
            ?: throw IllegalStateException(insertErrorMessage)

        try {
            val req = Request.Builder().url(url).build()
            executeCancellable(req) { resp, job ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException(context.getString(R.string.error_download_http, resp.code))
                }
                val body = resp.body
                val totalBytes = body.contentLength()
                val out = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException(context.getString(R.string.error_open_output_stream))

                out.use { outputStream ->
                    body.byteStream().use { inputStream ->
                        copyStreamCancellable(inputStream, outputStream, totalBytes, job, onProgress)
                    }
                }
            }

            postWrite?.invoke(resolver, uri)

            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
            onProgress(1f)
            uri
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    suspend fun downloadToFile(
        context: Context,
        url: String,
        targetFile: File,
        onProgress: (Float) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(url).build()
            executeCancellable(req) { resp, job ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException(context.getString(R.string.error_download_http, resp.code))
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
