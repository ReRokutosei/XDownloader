package app.local.xdownloader.demo

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.local.xdownloader.data.DownloadRecord
import app.local.xdownloader.data.HeightAlignMode
import app.local.xdownloader.data.SavedMediaType
import app.local.xdownloader.data.StitchOutputFormat
import app.local.xdownloader.data.TweetMediaItem
import app.local.xdownloader.data.TweetPhotoItem
import app.local.xdownloader.data.TweetResult
import app.local.xdownloader.data.VideoVariant
import app.local.xdownloader.viewmodel.XDownloaderUiState
import app.local.xdownloader.viewmodel.XDownloaderViewModel
import kotlin.math.max

object DemoModeHook {

    private const val EXTRA_DEMO = "demo"
    private const val EXTRA_DEMO_SCENE = "demo_scene"
    private const val DEMO_SCHEME = "demo://"
    private const val ASSET_DIR = "demo"

    private const val AUTHOR_NAME = "Red Panda Daily"
    private const val AUTHOR_HANDLE = "red_panda_club"
    private const val AVATAR_URI = "${DEMO_SCHEME}demo_avatar.webp"

    private val demoBitmapCache = object : LruCache<String, ImageBitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            max(1, value.width * value.height * 4)
    }

    fun applyDemoState(intent: Intent?, viewModel: XDownloaderViewModel): Boolean {
        if (intent?.getBooleanExtra(EXTRA_DEMO, false) != true) return false
        val scene = intent.getStringExtra(EXTRA_DEMO_SCENE)?.trim()?.lowercase()
        viewModel.applyDemoState(buildSceneState(scene))
        return true
    }

    fun loadAssetBitmap(context: Context, uri: String?): ImageBitmap? {
        val raw = uri?.trim() ?: return null
        if (!raw.startsWith(DEMO_SCHEME)) return null
        val fileName = raw.removePrefix(DEMO_SCHEME)
        if (fileName.isBlank() || fileName.contains("..")) return null

        demoBitmapCache.get(fileName)?.let { return it }
        val bitmap = runCatching {
            context.assets.open("$ASSET_DIR/$fileName").use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull() ?: return null
        return bitmap.asImageBitmap().also { demoBitmapCache.put(fileName, it) }
    }

    private fun buildSceneState(scene: String?): XDownloaderUiState {
        val baseHistory = buildDemoHistory()
        return when (scene) {
            "gif" -> XDownloaderUiState(
                urlInput = "",
                tweetResult = TweetResult(
                    tweetId = "189000000000000202",
                    authorName = AUTHOR_NAME,
                    authorHandle = AUTHOR_HANDLE,
                    authorAvatarUrl = AVATAR_URI,
                    text = "When someone mentions fresh apples.",
                    sourceApi = "Demo",
                    media = listOf(
                        TweetMediaItem(
                            index = 1,
                            isGif = true,
                            durationSec = null,
                            variants = listOf(
                                VideoVariant(
                                    url = "${DEMO_SCHEME}demo_gif.webp",
                                    bitrate = 0,
                                    width = 1080,
                                    height = 715,
                                ),
                            ),
                            thumbnailUrl = "${DEMO_SCHEME}demo_gif.webp",
                        ),
                    ),
                ),
                selectedVariants = mapOf(1 to 0),
                history = baseHistory,
            )

            "images_stitch" -> XDownloaderUiState(
                urlInput = "",
                tweetResult = TweetResult(
                    tweetId = "189000000000000203",
                    authorName = AUTHOR_NAME,
                    authorHandle = AUTHOR_HANDLE,
                    authorAvatarUrl = AVATAR_URI,
                    text = "Four-panel panoramic red panda portrait ready to stitch.",
                    sourceApi = "Demo",
                    media = emptyList(),
                    photos = (1..4).map { idx ->
                        TweetPhotoItem(
                            index = idx,
                            url = "${DEMO_SCHEME}split_0$idx.webp",
                            extension = "webp",
                            mimeType = "image/webp",
                            width = 1112,
                            height = 2946,
                        )
                    },
                ),
                stitchEnabled = true,
                stitchFormat = StitchOutputFormat.JPEG,
                stitchQuality = 95,
                heightAlignMode = HeightAlignMode.MIN,
                history = baseHistory,
            )

            else -> XDownloaderUiState(
                urlInput = "",
                tweetResult = TweetResult(
                    tweetId = "189000000000000201",
                    authorName = AUTHOR_NAME,
                    authorHandle = AUTHOR_HANDLE,
                    authorAvatarUrl = AVATAR_URI,
                    text = "Morning stretch in the bamboo canopy before breakfast.",
                    sourceApi = "Demo",
                    media = listOf(
                        TweetMediaItem(
                            index = 1,
                            isGif = false,
                            durationSec = 14.8,
                            variants = listOf(
                                VideoVariant(
                                    url = "${DEMO_SCHEME}demo_video.webp",
                                    bitrate = 5_200_000,
                                    width = 1920,
                                    height = 1080,
                                ),
                                VideoVariant(
                                    url = "${DEMO_SCHEME}demo_video.webp",
                                    bitrate = 2_176_000,
                                    width = 1280,
                                    height = 720,
                                ),
                                VideoVariant(
                                    url = "${DEMO_SCHEME}demo_video.webp",
                                    bitrate = 832_000,
                                    width = 854,
                                    height = 480,
                                ),
                            ),
                            thumbnailUrl = "${DEMO_SCHEME}demo_video.webp",
                        ),
                    ),
                ),
                selectedVariants = mapOf(1 to 0),
                history = baseHistory,
            )
        }
    }

    /**
     * 5 media records grouped into 3 distinct posts so the fixed post-level
     * history count displays (3) instead of (5).
     */
    private fun buildDemoHistory(): List<DownloadRecord> {
        val now = 1_767_000_000_000L
        return listOf(
            DownloadRecord(
                id = "demo_101_img1",
                fileName = "x_${AUTHOR_HANDLE}_189000000000000101_img1.webp",
                authorHandle = AUTHOR_HANDLE,
                mediaType = SavedMediaType.IMAGE,
                mimeType = "image/webp",
                contentUri = "${DEMO_SCHEME}split_01.webp",
                timestampMs = now,
                tweetId = "189000000000000101",
                authorAvatarUrl = AVATAR_URI,
            ),
            DownloadRecord(
                id = "demo_101_img2",
                fileName = "x_${AUTHOR_HANDLE}_189000000000000101_img2.webp",
                authorHandle = AUTHOR_HANDLE,
                mediaType = SavedMediaType.IMAGE,
                mimeType = "image/webp",
                contentUri = "${DEMO_SCHEME}split_02.webp",
                timestampMs = now + 1,
                tweetId = "189000000000000101",
                authorAvatarUrl = AVATAR_URI,
            ),
            DownloadRecord(
                id = "demo_101_img3",
                fileName = "x_${AUTHOR_HANDLE}_189000000000000101_img3.webp",
                authorHandle = AUTHOR_HANDLE,
                mediaType = SavedMediaType.IMAGE,
                mimeType = "image/webp",
                contentUri = "${DEMO_SCHEME}split_03.webp",
                timestampMs = now + 2,
                tweetId = "189000000000000101",
                authorAvatarUrl = AVATAR_URI,
            ),
            DownloadRecord(
                id = "demo_102_vid1",
                fileName = "x_${AUTHOR_HANDLE}_189000000000000102_vid1.mp4",
                authorHandle = AUTHOR_HANDLE,
                mediaType = SavedMediaType.VIDEO,
                mimeType = "video/mp4",
                contentUri = "${DEMO_SCHEME}demo_video.webp",
                timestampMs = now - 60_000L,
                tweetId = "189000000000000102",
                authorAvatarUrl = AVATAR_URI,
            ),
            DownloadRecord(
                id = "demo_103_gif1",
                fileName = "x_${AUTHOR_HANDLE}_189000000000000103_gif1.mp4",
                authorHandle = AUTHOR_HANDLE,
                mediaType = SavedMediaType.GIF,
                mimeType = "video/mp4",
                contentUri = "${DEMO_SCHEME}demo_gif.webp",
                timestampMs = now - 120_000L,
                tweetId = "189000000000000103",
                authorAvatarUrl = AVATAR_URI,
            ),
        )
    }
}
