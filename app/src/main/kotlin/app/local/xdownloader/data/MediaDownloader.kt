package app.local.xdownloader.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class DownloadRecord(
    val id: String,
    val fileName: String,
    val authorHandle: String,
    val isGif: Boolean,
    val contentUri: String,
    val timestampMs: Long,
)

object MediaDownloader {

    private const val PREFS_NAME = "xdownloader_prefs"
    private const val KEY_COOKIE = "x_cookie"
    private const val KEY_HISTORY = "download_history"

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

    fun loadHistory(context: Context): List<DownloadRecord> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_HISTORY, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        DownloadRecord(
                            id = o.optString("id"),
                            fileName = o.optString("fileName"),
                            authorHandle = o.optString("authorHandle"),
                            isGif = o.optBoolean("isGif"),
                            contentUri = o.optString("contentUri"),
                            timestampMs = o.optLong("timestampMs"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveHistory(context: Context, list: List<DownloadRecord>) {
        val arr = JSONArray()
        list.take(50).forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("fileName", rec.fileName)
                    put("authorHandle", rec.authorHandle)
                    put("isGif", rec.isGif)
                    put("contentUri", rec.contentUri)
                    put("timestampMs", rec.timestampMs)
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
            XExtractor.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("下载失败 HTTP ${resp.code}")
                }
                val body = resp.body
                val totalBytes = body.contentLength()
                val out = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("无法打开输出流")

                out.use { outputStream ->
                    body.byteStream().use { inputStream ->
                        val buffer = ByteArray(16 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = inputStream.read(buffer)
                            if (read == -1) break
                            outputStream.write(buffer, 0, read)
                            copied += read
                            if (totalBytes > 0) {
                                onProgress((copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                        outputStream.flush()
                    }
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
}
