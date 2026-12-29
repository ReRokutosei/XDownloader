package app.local.xdownloader.data

import android.content.Context
import app.local.xdownloader.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.math.PI

data class VideoVariant(
    val url: String,
    val bitrate: Int,
    val width: Int?,
    val height: Int?,
) {
    fun label(context: Context): String = when {
        width != null && height != null -> "${width}×${height}" + if (bitrate > 0) " (${bitrate / 1000} kbps)" else ""
        bitrate > 0 -> "${bitrate / 1000} kbps"
        else -> context.getString(R.string.quality_default)
    }

    fun shortLabel(context: Context): String = when {
        width != null && height != null -> "${minOf(width, height)}p"
        bitrate > 0 -> "${bitrate / 1000}k"
        else -> context.getString(R.string.quality_default_short)
    }
}

data class TweetMediaItem(
    val index: Int,
    val isGif: Boolean,
    val durationSec: Double?,
    val variants: List<VideoVariant>,
    val thumbnailUrl: String? = null,
)

data class TweetPhotoItem(
    val index: Int,
    val url: String,
    val extension: String,
    val mimeType: String,
    val width: Int?,
    val height: Int?,
) {
    val previewUrl: String
        get() {
            val parsed = url.toHttpUrlOrNull() ?: return url
            return if (parsed.queryParameter("name") != null) {
                parsed.newBuilder().setQueryParameter("name", "small").build().toString()
            } else {
                url
            }
        }
}

data class TweetResult(
    val tweetId: String,
    val authorName: String,
    val authorHandle: String,
    val authorAvatarUrl: String? = null,
    val text: String,
    val sourceApi: String,
    val media: List<TweetMediaItem>,
    val photos: List<TweetPhotoItem> = emptyList(),
) {
    val hasAnyMedia: Boolean get() = media.isNotEmpty() || photos.isNotEmpty()
}

object XExtractor {

    private const val BEARER_TOKEN =
        "AAAAAAAAAAAAAAAAAAAAANRILgAAAAAAnNwIzUejRCOuH5E6I8xnZz4puTs%3D1Zv7ttfk8LF81IUq16cHjhLTvJu4FA33AGWWjCpTnA"
    private const val GRAPHQL_ENDPOINT =
        "https://x.com/i/api/graphql/2ICDjqPd81tulZcYrtpTuQ/TweetResultByRestId"
    private const val GUEST_ACTIVATE_URL = "https://api.x.com/1.1/guest/activate.json"
    private const val SYNDICATION_URL = "https://cdn.syndication.twimg.com/tweet-result"
    private const val FXTWITTER_BASE = "https://api.fxtwitter.com/status/"

    private val TWEET_ID_REGEX = Regex(
        """https?://(?:(?:www|m(?:obile)?)\.)?(?:x|twitter|fxtwitter|vxtwitter|fixupx|fixvx)\.com/[^/\s]+/status(?:es)?/(\d+)""",
        RegexOption.IGNORE_CASE,
    )
    private val SHORT_URL_REGEX = Regex("""https?://t\.co/[A-Za-z0-9]+""", RegexOption.IGNORE_CASE)
    private val DIM_REGEX = Regex("""/(\d+)x(\d+)/""")

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun extract(
        context: Context,
        rawInput: String,
        rawCookie: String?,
    ): TweetResult = withContext(Dispatchers.IO) {
        val tweetId = resolveTweetId(context, rawInput)
            ?: throw IllegalArgumentException(context.getString(R.string.error_invalid_tweet_url))

        val cookie = rawCookie?.trim()?.takeIf { it.isNotEmpty() }
        val errors = mutableListOf<String>()

        val order = if (cookie != null) {
            listOf("GraphQL", "Syndication", "FxTwitter")
        } else {
            listOf("Syndication", "FxTwitter", "GraphQL")
        }

        for (api in order) {
            val res = runCatching {
                when (api) {
                    "GraphQL" -> fetchViaGraphQl(context, tweetId, cookie)
                    "Syndication" -> fetchViaSyndication(tweetId)
                    "FxTwitter" -> fetchViaFxTwitter(context, tweetId)
                    else -> null
                }
            }
            val tweet = res.getOrNull()
            if (tweet != null && tweet.hasAnyMedia) {
                return@withContext tweet
            }
            val err = res.exceptionOrNull()
            if (err != null) {
                errors.add("$api: ${err.message ?: err.javaClass.simpleName}")
            } else {
                errors.add(context.getString(R.string.error_no_media_found, api))
            }
        }

        throw IllegalStateException(
            context.getString(R.string.error_parse_failed_details, errors.joinToString("\n")),
        )
    }

    private fun resolveTweetId(context: Context, rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.all { it.isDigit() } && trimmed.length >= 10) {
            return trimmed
        }
        TWEET_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }

        val rawShortUrl = SHORT_URL_REGEX.find(trimmed)?.value ?: return null
        val shortUrl = if (rawShortUrl.startsWith("http://", ignoreCase = true)) {
            "https://${rawShortUrl.substring(7)}"
        } else {
            rawShortUrl
        }
        val req = Request.Builder().url(shortUrl).head().build()
        return try {
            httpClient.newCall(req).execute().use { resp ->
                val finalUrl = resp.request.url.toString()
                TWEET_ID_REGEX.find(finalUrl)?.groupValues?.getOrNull(1)
            }
        } catch (e: SocketTimeoutException) {
            throw IllegalStateException(context.getString(R.string.error_short_url_timeout), e)
        } catch (e: IOException) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            throw IllegalStateException(context.getString(R.string.error_short_url_failed, detail), e)
        }
    }

    private fun fetchViaGraphQl(context: Context, tweetId: String, cookie: String?): TweetResult {
        val variables = JSONObject().apply {
            put("tweetId", tweetId)
            put("withCommunity", false)
            put("includePromotedContent", false)
            put("withVoice", false)
        }
        val features = JSONObject().apply {
            put("creator_subscriptions_tweet_preview_api_enabled", true)
            put("tweetypie_unmention_optimization_enabled", true)
            put("responsive_web_edit_tweet_api_enabled", true)
            put("graphql_is_translatable_rweb_tweet_is_translatable_enabled", true)
            put("view_counts_everywhere_api_enabled", true)
            put("longform_notetweets_consumption_enabled", true)
            put("responsive_web_twitter_article_tweet_consumption_enabled", false)
            put("tweet_awards_web_tipping_enabled", false)
            put("freedom_of_speech_not_reach_fetch_enabled", true)
            put("standardized_nudges_misinfo", true)
            put("tweet_with_visibility_results_prefer_gql_limited_actions_policy_enabled", true)
            put("longform_notetweets_rich_text_read_enabled", true)
            put("longform_notetweets_inline_media_enabled", true)
            put("responsive_web_graphql_exclude_directive_enabled", true)
            put("verified_phone_label_enabled", false)
            put("responsive_web_media_download_video_enabled", false)
            put("responsive_web_graphql_skip_user_profile_image_extensions_enabled", false)
            put("responsive_web_graphql_timeline_navigation_enabled", true)
            put("responsive_web_enhance_cards_enabled", false)
        }
        val fieldToggles = JSONObject().apply {
            put("withArticleRichContentState", false)
        }

        val url = GRAPHQL_ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("variables", variables.toString())
            .addQueryParameter("features", features.toString())
            .addQueryParameter("fieldToggles", fieldToggles.toString())
            .build()

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $BEARER_TOKEN")
            .header("x-twitter-client-language", "en")
            .header("x-twitter-active-user", "yes")

        if (cookie != null) {
            reqBuilder.header("Cookie", cookie)
            reqBuilder.header("x-twitter-auth-type", "OAuth2Session")
            extractCookieValue(cookie, "ct0")?.let { ct0 ->
                reqBuilder.header("x-csrf-token", ct0)
            }
        } else {
            val guestToken = fetchGuestToken(context)
            reqBuilder.header("x-guest-token", guestToken)
        }

        val bodyStr = httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val text = resp.body.string()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            text
        }

        val root = JSONObject(bodyStr)
        var result = root.optJSONObject("data")
            ?.optJSONObject("tweetResult")
            ?.optJSONObject("result")
            ?: throw IllegalStateException(context.getString(R.string.error_tweet_result_empty))

        if (result.optString("__typename") == "TweetWithVisibilityResults") {
            result = result.optJSONObject("tweet") ?: result
        }
        if (result.optString("__typename") == "TweetUnavailable") {
            val reason = result.optString("reason", "Unavailable")
            throw IllegalStateException(context.getString(R.string.error_tweet_unavailable, reason))
        }

        val legacy = result.optJSONObject("legacy") ?: JSONObject()
        val userResult = result.optJSONObject("core")
            ?.optJSONObject("user_results")
            ?.optJSONObject("result")
        val userLegacy = userResult?.optJSONObject("legacy")
        val authorName = userLegacy?.optString("name").orEmpty().ifBlank { "X User" }
        val authorHandle = userLegacy?.optString("screen_name").orEmpty().ifBlank { "unknown" }
        val rawAvatar = userLegacy?.optString("profile_image_url_https").orEmpty()
            .ifBlank { userResult?.optJSONObject("avatar")?.optString("image_url").orEmpty() }
        val authorAvatarUrl = normalizeAvatarUrl(rawAvatar)
        val text = legacy.optString("full_text", "")

        val mediaList = mutableListOf<TweetMediaItem>()
        val photoList = mutableListOf<TweetPhotoItem>()
        collectMediaFromArray(legacy.optJSONObject("extended_entities")?.optJSONArray("media"), mediaList, photoList)
        if (mediaList.isEmpty() && photoList.isEmpty()) {
            val quotedLegacy = result.optJSONObject("quoted_status_result")
                ?.optJSONObject("result")
                ?.let { q -> if (q.optString("__typename") == "TweetWithVisibilityResults") q.optJSONObject("tweet") else q }
                ?.optJSONObject("legacy")
            collectMediaFromArray(quotedLegacy?.optJSONObject("extended_entities")?.optJSONArray("media"), mediaList, photoList)
        }

        return TweetResult(
            tweetId = tweetId,
            authorName = authorName,
            authorHandle = authorHandle,
            authorAvatarUrl = authorAvatarUrl,
            text = text,
            sourceApi = "X GraphQL",
            media = mediaList,
            photos = photoList,
        )
    }

    private fun fetchGuestToken(context: Context): String {
        val req = Request.Builder()
            .url(GUEST_ACTIVATE_URL)
            .post("".toRequestBody("application/json".toMediaType()))
            .header("Authorization", "Bearer $BEARER_TOKEN")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Guest token HTTP ${resp.code}")
            val json = JSONObject(resp.body.string())
            return json.optString("guest_token").takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException(context.getString(R.string.error_guest_token_empty))
        }
    }

    private fun fetchViaSyndication(tweetId: String): TweetResult {
        val token = generateSyndicationToken(tweetId)
        val url = SYNDICATION_URL.toHttpUrl().newBuilder()
            .addQueryParameter("id", tweetId)
            .addQueryParameter("token", token)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Googlebot")
            .build()

        val bodyStr = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            resp.body.string()
        }
        val json = JSONObject(bodyStr)
        val user = json.optJSONObject("user")
        val authorName = user?.optString("name").orEmpty().ifBlank { "X User" }
        val authorHandle = user?.optString("screen_name").orEmpty().ifBlank { "unknown" }
        val authorAvatarUrl = normalizeAvatarUrl(user?.optString("profile_image_url_https").orEmpty())
        val text = json.optString("text", "")

        val mediaList = mutableListOf<TweetMediaItem>()
        val photoList = mutableListOf<TweetPhotoItem>()
        collectMediaFromArray(json.optJSONArray("mediaDetails"), mediaList, photoList)
        if (mediaList.isEmpty() && photoList.isEmpty()) {
            collectMediaFromArray(json.optJSONObject("quoted_tweet")?.optJSONArray("mediaDetails"), mediaList, photoList)
        }

        return TweetResult(
            tweetId = tweetId,
            authorName = authorName,
            authorHandle = authorHandle,
            authorAvatarUrl = authorAvatarUrl,
            text = text,
            sourceApi = "X Syndication",
            media = mediaList,
            photos = photoList,
        )
    }

    private fun fetchViaFxTwitter(context: Context, tweetId: String): TweetResult {
        val req = Request.Builder()
            .url("$FXTWITTER_BASE$tweetId")
            .header("User-Agent", "XDownloader/1.0")
            .build()
        val bodyStr = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            resp.body.string()
        }
        val root = JSONObject(bodyStr)
        val tweet = root.optJSONObject("tweet")
            ?: throw IllegalStateException(context.getString(R.string.error_tweet_field_missing))
        val author = tweet.optJSONObject("author")
        val authorName = author?.optString("name").orEmpty().ifBlank { "X User" }
        val authorHandle = author?.optString("screen_name").orEmpty().ifBlank { "unknown" }
        val authorAvatarUrl = normalizeAvatarUrl(author?.optString("avatar_url").orEmpty())
        val text = tweet.optString("text", "")

        val mediaList = mutableListOf<TweetMediaItem>()
        val photoList = mutableListOf<TweetPhotoItem>()
        fun collectFxMedia(mediaObj: JSONObject?) {
            val videos = mediaObj?.optJSONArray("videos")
            if (videos != null) {
                for (i in 0 until videos.length()) {
                    val v = videos.optJSONObject(i) ?: continue
                    val type = v.optString("type", "video")
                    val isGif = type.equals("gif", ignoreCase = true) || type.equals("animated_gif", ignoreCase = true)
                    val duration = if (v.has("duration")) v.optDouble("duration") else null
                    val variants = mutableListOf<VideoVariant>()
                    val varArr = v.optJSONArray("variants")
                    if (varArr != null) {
                        for (j in 0 until varArr.length()) {
                            val item = varArr.optJSONObject(j) ?: continue
                            val ct = item.optString("content_type", "")
                            val u = item.optString("url", "")
                            if (u.isNotEmpty() && (ct.contains("mp4", ignoreCase = true) || u.contains(".mp4"))) {
                                val dims = parseDimensions(u)
                                variants.add(
                                    VideoVariant(
                                        url = u,
                                        bitrate = item.optInt("bitrate", 0),
                                        width = dims?.first,
                                        height = dims?.second,
                                    )
                                )
                            }
                        }
                    }
                    if (variants.isEmpty()) {
                        val directUrl = v.optString("url", "")
                        if (directUrl.isNotEmpty()) {
                            val w = v.optInt("width", 0).takeIf { it > 0 }
                            val h = v.optInt("height", 0).takeIf { it > 0 }
                            variants.add(VideoVariant(url = directUrl, bitrate = 0, width = w, height = h))
                        }
                    }
                    if (variants.isNotEmpty()) {
                        val sorted = variants.distinctBy { it.url }.sortedByDescending { it.bitrate }
                        val thumb = v.optString("thumbnail_url", "")
                            .ifBlank { v.optString("thumbnail", "") }
                            .takeIf { it.isNotBlank() }
                        mediaList.add(
                            TweetMediaItem(
                                index = mediaList.size + 1,
                                isGif = isGif,
                                durationSec = duration,
                                variants = sorted,
                                thumbnailUrl = thumb,
                            )
                        )
                    }
                }
            }

            val photos = mediaObj?.optJSONArray("photos")
            if (photos != null) {
                for (i in 0 until photos.length()) {
                    val p = photos.optJSONObject(i) ?: continue
                    val rawUrl = p.optString("url", "")
                    if (rawUrl.isEmpty()) continue
                    val w = p.optInt("width", 0).takeIf { it > 0 }
                    val h = p.optInt("height", 0).takeIf { it > 0 }
                    photoList.add(buildPhotoItem(photoList.size + 1, rawUrl, w, h))
                }
            }
        }

        collectFxMedia(tweet.optJSONObject("media"))
        if (mediaList.isEmpty() && photoList.isEmpty()) {
            collectFxMedia(tweet.optJSONObject("quote")?.optJSONObject("media"))
        }

        return TweetResult(
            tweetId = tweetId,
            authorName = authorName,
            authorHandle = authorHandle,
            authorAvatarUrl = authorAvatarUrl,
            text = text,
            sourceApi = "FxTwitter",
            media = mediaList,
            photos = photoList,
        )
    }

    private fun collectMediaFromArray(
        arr: JSONArray?,
        mediaOut: MutableList<TweetMediaItem>,
        photoOut: MutableList<TweetPhotoItem>,
    ) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val type = item.optString("type", "")

            if (type == "photo") {
                val rawUrl = item.optString("media_url_https", "")
                    .ifBlank { item.optString("media_url", "") }
                if (rawUrl.isNotEmpty()) {
                    val orig = item.optJSONObject("original_info")
                    val large = item.optJSONObject("sizes")?.optJSONObject("large")
                    val w = orig?.optInt("width", 0)?.takeIf { it > 0 }
                        ?: large?.optInt("w", 0)?.takeIf { it > 0 }
                    val h = orig?.optInt("height", 0)?.takeIf { it > 0 }
                        ?: large?.optInt("h", 0)?.takeIf { it > 0 }
                    photoOut.add(buildPhotoItem(photoOut.size + 1, rawUrl, w, h))
                }
                continue
            }

            if (type != "video" && type != "animated_gif") continue

            val videoInfo = item.optJSONObject("video_info") ?: continue
            val durationMs = videoInfo.optLong("duration_millis", -1L)
            val durationSec = if (durationMs > 0) durationMs / 1000.0 else null
            val variantsArr = videoInfo.optJSONArray("variants") ?: continue

            val variants = mutableListOf<VideoVariant>()
            for (j in 0 until variantsArr.length()) {
                val v = variantsArr.optJSONObject(j) ?: continue
                val contentType = v.optString("content_type", "")
                val url = v.optString("url", "")
                if (url.isNotEmpty() && contentType.equals("video/mp4", ignoreCase = true)) {
                    val dims = parseDimensions(url)
                    variants.add(
                        VideoVariant(
                            url = url,
                            bitrate = v.optInt("bitrate", 0),
                            width = dims?.first,
                            height = dims?.second,
                        )
                    )
                }
            }

            if (variants.isNotEmpty()) {
                val sorted = variants.distinctBy { it.url }.sortedByDescending { it.bitrate }
                val thumb = item.optString("media_url_https", "")
                    .ifBlank { item.optString("media_url", "") }
                    .takeIf { it.isNotBlank() }
                mediaOut.add(
                    TweetMediaItem(
                        index = mediaOut.size + 1,
                        isGif = type == "animated_gif",
                        durationSec = durationSec,
                        variants = sorted,
                        thumbnailUrl = thumb,
                    )
                )
            }
        }
    }

    private fun buildPhotoItem(index: Int, rawUrl: String, width: Int?, height: Int?): TweetPhotoItem {
        val parsed = rawUrl.toHttpUrlOrNull()
        val rawFormat = parsed?.queryParameter("format")?.lowercase()
            ?: parsed?.pathSegments?.lastOrNull()?.substringAfterLast('.', "")?.lowercase()
                ?.takeIf { it.isNotEmpty() && it != parsed.pathSegments.lastOrNull()?.lowercase() }
            ?: "jpg"
        val ext = when (rawFormat) {
            "jpeg" -> "jpg"
            "png", "webp", "gif", "jpg" -> rawFormat
            else -> "jpg"
        }
        val mime = when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            else -> "image/jpeg"
        }
        val origUrl = parsed?.newBuilder()
            ?.setQueryParameter("name", "orig")
            ?.build()
            ?.toString()
            ?: rawUrl

        return TweetPhotoItem(
            index = index,
            url = origUrl,
            extension = ext,
            mimeType = mime,
            width = width,
            height = height,
        )
    }

    private fun normalizeAvatarUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return trimmed.replace("_normal.", "_bigger.")
    }

    private fun parseDimensions(url: String): Pair<Int, Int>? {
        val m = DIM_REGEX.find(url) ?: return null
        val w = m.groupValues[1].toIntOrNull() ?: return null
        val h = m.groupValues[2].toIntOrNull() ?: return null
        return w to h
    }

    fun extractCookieValue(cookieHeader: String, name: String): String? {
        return cookieHeader.split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun generateSyndicationToken(twid: String): String {
        val value = (twid.toDouble() / 1e15) * PI
        val intPart = value.toLong()
        var frac = value - intPart.toDouble()
        val sb = StringBuilder()
        sb.append(intPart.toString(36))
        repeat(12) {
            frac *= 36.0
            val digit = frac.toInt().coerceIn(0, 35)
            sb.append(digit.toString(36))
            frac -= digit.toDouble()
        }
        return sb.toString().replace("0", "").replace(".", "")
    }
}
