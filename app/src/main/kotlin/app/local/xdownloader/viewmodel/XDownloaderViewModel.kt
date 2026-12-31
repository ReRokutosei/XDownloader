package app.local.xdownloader.viewmodel

import android.app.Application
import android.content.Context
import android.webkit.CookieManager
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.local.xdownloader.R
import app.local.xdownloader.data.DownloadRecord
import app.local.xdownloader.data.HeightAlignMode
import app.local.xdownloader.data.ImageDim
import app.local.xdownloader.data.ImageStitcher
import app.local.xdownloader.data.MediaDownloader
import app.local.xdownloader.data.SavedMediaType
import app.local.xdownloader.data.StitchOutputFormat
import app.local.xdownloader.data.StitchPlan
import app.local.xdownloader.data.StitchRotation
import app.local.xdownloader.data.TweetMediaItem
import app.local.xdownloader.data.TweetPhotoItem
import app.local.xdownloader.data.TweetResult
import app.local.xdownloader.data.XExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

sealed interface UiText {
    data class StringResource(
        @StringRes val resId: Int,
        val args: List<Any> = emptyList(),
    ) : UiText

    data class DynamicString(val value: String) : UiText

    fun asString(context: Context): String = when (this) {
        is StringResource -> if (args.isEmpty()) {
            context.getString(resId)
        } else {
            context.getString(resId, *args.toTypedArray())
        }
        is DynamicString -> value
    }
}

fun mediaProgressKey(tweetId: String, index: Int): String = "${tweetId}_$index"

data class XDownloaderUiState(
    val urlInput: String = "",
    val isParsing: Boolean = false,
    val errorMessage: UiText? = null,
    val tweetResult: TweetResult? = null,
    val selectedVariants: Map<Int, Int> = emptyMap(),
    val downloadingProgress: Map<String, Float> = emptyMap(),
    val downloadingAllTweetId: String? = null,
    val stitchEnabled: Boolean = false,
    val stitchFormat: StitchOutputFormat = StitchOutputFormat.PNG,
    val stitchQuality: Int = 95,
    val stitchRotation: StitchRotation = StitchRotation.NONE,
    val heightAlignMode: HeightAlignMode = HeightAlignMode.MIN,
    val photoTaskProgress: Float? = null,
    val photoTaskStatus: UiText? = null,
    val photoItemProgress: Map<String, Float> = emptyMap(),
    val cookie: String = "",
    val showCookieDialog: Boolean = false,
    val showWebLogin: Boolean = false,
    val history: List<DownloadRecord> = emptyList(),
    val toastMessage: UiText? = null,
) {
    val estimatedStitchPlan: StitchPlan?
        get() {
            val photos = tweetResult?.photos ?: return null
            if (photos.size < 2) return null
            val dims = photos.map { p ->
                val w = p.width ?: return null
                val h = p.height ?: return null
                if (w <= 0 || h <= 0) return null
                ImageDim(w, h)
            }
            return ImageStitcher.plan(dims, heightAlignMode, stitchRotation)
        }
}

class XDownloaderViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        XDownloaderUiState(
            stitchFormat = MediaDownloader.loadStitchFormat(application),
            stitchQuality = MediaDownloader.loadStitchQuality(application),
            cookie = MediaDownloader.loadCookie(application),
            history = MediaDownloader.loadHistory(application),
        )
    )
    val uiState: StateFlow<XDownloaderUiState> = _uiState.asStateFlow()
    private val historyWriteMutex = Mutex()
    private var parseJob: Job? = null
    private var isDemoMode: Boolean = false

    fun applyDemoState(demoState: XDownloaderUiState) {
        parseJob?.cancel()
        parseJob = null
        isDemoMode = true
        _uiState.value = demoState
    }

    private fun persistHistory() {
        if (isDemoMode) return
        viewModelScope.launch(Dispatchers.IO) {
            historyWriteMutex.withLock {
                MediaDownloader.saveHistory(getApplication(), _uiState.value.history)
            }
        }
    }

    fun updateUrl(input: String) {
        _uiState.update { it.copy(urlInput = input, errorMessage = null) }
    }

    fun handleIncomingText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { it.copy(urlInput = trimmed, errorMessage = null) }
        parseCurrentUrl()
    }

    fun parseCurrentUrl() {
        val input = _uiState.value.urlInput.trim()
        if (input.isEmpty()) {
            _uiState.update { it.copy(errorMessage = UiText.StringResource(R.string.error_paste_tweet_url)) }
            return
        }
        parseJob?.cancel()
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val self = coroutineContext[Job]
            _uiState.update {
                it.copy(
                    isParsing = true,
                    errorMessage = null,
                    tweetResult = null,
                    selectedVariants = emptyMap(),
                    stitchEnabled = false,
                    stitchRotation = StitchRotation.NONE,
                    heightAlignMode = HeightAlignMode.MIN,
                    photoTaskProgress = null,
                    photoTaskStatus = null,
                )
            }
            try {
                val result = XExtractor.extract(getApplication(), input, _uiState.value.cookie)
                if (parseJob !== self) return@launch
                val defaultSelection = result.media.associate { it.index to 0 }
                _uiState.update {
                    it.copy(
                        isParsing = false,
                        tweetResult = result,
                        selectedVariants = defaultSelection,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                if (parseJob !== self) return@launch
                _uiState.update {
                    it.copy(
                        isParsing = false,
                        errorMessage = err.message?.takeIf { m -> m.isNotBlank() }?.let(UiText::DynamicString)
                            ?: UiText.StringResource(R.string.error_parse_failed),
                    )
                }
            } finally {
                if (parseJob === self) {
                    parseJob = null
                }
            }
        }
        parseJob = job
        job.start()
    }

    private fun dismissIfCurrentTweet(
        state: XDownloaderUiState,
        tweetId: String,
        shouldDismiss: Boolean,
    ): XDownloaderUiState {
        if (!shouldDismiss || state.tweetResult?.tweetId != tweetId) return state
        return state.copy(
            tweetResult = null,
            urlInput = "",
            selectedVariants = emptyMap(),
            stitchEnabled = false,
            stitchRotation = StitchRotation.NONE,
            heightAlignMode = HeightAlignMode.MIN,
        )
    }

    fun selectVariant(mediaIndex: Int, variantIndex: Int) {
        _uiState.update { state ->
            state.copy(selectedVariants = state.selectedVariants + (mediaIndex to variantIndex))
        }
    }

    fun downloadMedia(item: TweetMediaItem) {
        val tweet = _uiState.value.tweetResult ?: return
        val progressKey = mediaProgressKey(tweet.tweetId, item.index)
        val variantIdx = _uiState.value.selectedVariants[item.index] ?: 0
        val variant = item.variants.getOrNull(variantIdx) ?: item.variants.firstOrNull() ?: return
        if (_uiState.value.downloadingProgress.containsKey(progressKey)) return

        val safeAuthor = tweet.authorHandle.replace(Regex("[^A-Za-z0-9_]"), "_").ifBlank { "x" }
        val tag = if (item.isGif) "gif" else "vid"
        val fileName = "x_${safeAuthor}_${tweet.tweetId}_${tag}${item.index}.mp4"

        viewModelScope.launch {
            _uiState.update { it.copy(downloadingProgress = it.downloadingProgress + (progressKey to 0.01f)) }
            runCatching {
                MediaDownloader.downloadToMediaStore(
                    context = getApplication(),
                    url = variant.url,
                    fileName = fileName,
                    onProgress = { progress ->
                        _uiState.update { state ->
                            state.copy(downloadingProgress = state.downloadingProgress + (progressKey to progress))
                        }
                    },
                )
            }.fold(
                onSuccess = { uri ->
                    val savedType = if (item.isGif) SavedMediaType.GIF else SavedMediaType.VIDEO
                    val record = DownloadRecord(
                        id = "${tweet.tweetId}_${item.index}_${System.currentTimeMillis()}",
                        fileName = fileName,
                        authorHandle = tweet.authorHandle,
                        mediaType = savedType,
                        mimeType = "video/mp4",
                        contentUri = uri.toString(),
                        timestampMs = System.currentTimeMillis(),
                        tweetId = tweet.tweetId,
                        authorAvatarUrl = tweet.authorAvatarUrl,
                    )
                    val shouldDismiss = tweet.media.size == 1 && tweet.photos.isEmpty()
                    _uiState.update { state ->
                        val newHistory = (listOf(record) + state.history).take(MediaDownloader.MAX_HISTORY)
                        dismissIfCurrentTweet(
                            state.copy(
                                downloadingProgress = state.downloadingProgress - progressKey,
                                history = newHistory,
                                toastMessage = UiText.StringResource(R.string.toast_saved_video_path, listOf(fileName)),
                            ),
                            tweetId = tweet.tweetId,
                            shouldDismiss = shouldDismiss,
                        )
                    }
                    persistHistory()
                },
                onFailure = { err ->
                    val detail = err.message?.takeIf { it.isNotBlank() }
                        ?: getApplication<Application>().getString(R.string.error_unknown)
                    _uiState.update { state ->
                        state.copy(
                            downloadingProgress = state.downloadingProgress - progressKey,
                            toastMessage = UiText.StringResource(R.string.toast_download_failed, listOf(detail)),
                        )
                    }
                },
            )
        }
    }

    fun downloadAllMedia() {
        val state = _uiState.value
        val tweet = state.tweetResult ?: return
        val items = tweet.media
        val tweetPrefix = "${tweet.tweetId}_"
        val hasTweetDownload = state.downloadingProgress.keys.any { it.startsWith(tweetPrefix) }
        if (items.isEmpty() || state.downloadingAllTweetId != null || hasTweetDownload) return
        if (items.size == 1) {
            downloadMedia(items.first())
            return
        }

        val safeAuthor = tweet.authorHandle.replace(Regex("[^A-Za-z0-9_]"), "_").ifBlank { "x" }
        val targetTweetId = tweet.tweetId
        val selectionSnapshot = state.selectedVariants
        viewModelScope.launch {
            _uiState.update { it.copy(downloadingAllTweetId = targetTweetId) }
            val newRecords = mutableListOf<DownloadRecord>()
            var lastError: String? = null
            for (item in items) {
                val progressKey = mediaProgressKey(targetTweetId, item.index)
                val variantIdx = selectionSnapshot[item.index] ?: 0
                val variant = item.variants.getOrNull(variantIdx) ?: item.variants.firstOrNull() ?: continue
                val tag = if (item.isGif) "gif" else "vid"
                val fileName = "x_${safeAuthor}_${targetTweetId}_${tag}${item.index}.mp4"
                _uiState.update { st ->
                    st.copy(downloadingProgress = st.downloadingProgress + (progressKey to 0.01f))
                }
                val res = runCatching {
                    MediaDownloader.downloadToMediaStore(
                        context = getApplication(),
                        url = variant.url,
                        fileName = fileName,
                        onProgress = { progress ->
                            _uiState.update { st ->
                                st.copy(downloadingProgress = st.downloadingProgress + (progressKey to progress))
                            }
                        },
                    )
                }
                _uiState.update { st ->
                    st.copy(downloadingProgress = st.downloadingProgress - progressKey)
                }
                val uri = res.getOrNull()
                if (uri != null) {
                    val savedType = if (item.isGif) SavedMediaType.GIF else SavedMediaType.VIDEO
                    newRecords.add(
                        DownloadRecord(
                            id = "${targetTweetId}_${item.index}_${System.currentTimeMillis()}",
                            fileName = fileName,
                            authorHandle = tweet.authorHandle,
                            mediaType = savedType,
                            mimeType = "video/mp4",
                            contentUri = uri.toString(),
                            timestampMs = System.currentTimeMillis(),
                            tweetId = targetTweetId,
                            authorAvatarUrl = tweet.authorAvatarUrl,
                        )
                    )
                } else {
                    lastError = res.exceptionOrNull()?.message
                }
            }

            val msg = when {
                newRecords.size == items.size -> UiText.StringResource(R.string.toast_saved_media_count, listOf(items.size))
                newRecords.isNotEmpty() -> UiText.StringResource(R.string.toast_saved_media_partial, listOf(newRecords.size, items.size))
                else -> {
                    val detail = lastError?.takeIf { it.isNotBlank() }
                        ?: getApplication<Application>().getString(R.string.error_unknown)
                    UiText.StringResource(R.string.toast_download_failed, listOf(detail))
                }
            }
            val shouldDismiss = newRecords.size == items.size && tweet.photos.isEmpty()
            _uiState.update { st ->
                val mergedHistory = if (newRecords.isNotEmpty()) {
                    (newRecords.reversed() + st.history).take(MediaDownloader.MAX_HISTORY)
                } else {
                    st.history
                }
                dismissIfCurrentTweet(
                    st.copy(
                        downloadingAllTweetId = null,
                        history = mergedHistory,
                        toastMessage = msg,
                    ),
                    tweetId = targetTweetId,
                    shouldDismiss = shouldDismiss,
                )
            }
            if (newRecords.isNotEmpty()) {
                persistHistory()
            }
        }
    }

    fun downloadPhotoItem(photo: TweetPhotoItem) {
        val state = _uiState.value
        val tweet = state.tweetResult ?: return
        val progressKey = mediaProgressKey(tweet.tweetId, photo.index)
        if (state.photoTaskProgress != null || state.photoItemProgress.containsKey(progressKey)) return
        val safeAuthor = tweet.authorHandle.replace(Regex("[^A-Za-z0-9_]"), "_").ifBlank { "x" }
        val fileName = "x_${safeAuthor}_${tweet.tweetId}_img${photo.index}.${photo.extension}"

        viewModelScope.launch {
            _uiState.update { st ->
                st.copy(photoItemProgress = st.photoItemProgress + (progressKey to 0.01f))
            }
            runCatching {
                MediaDownloader.downloadImageToMediaStore(
                    context = getApplication(),
                    url = photo.url,
                    fileName = fileName,
                    mimeType = photo.mimeType,
                    onProgress = { p ->
                        _uiState.update { st ->
                            st.copy(photoItemProgress = st.photoItemProgress + (progressKey to p))
                        }
                    },
                )
            }.fold(
                onSuccess = { uri ->
                    val record = DownloadRecord(
                        id = "${tweet.tweetId}_img${photo.index}_${System.currentTimeMillis()}",
                        fileName = fileName,
                        authorHandle = tweet.authorHandle,
                        mediaType = SavedMediaType.IMAGE,
                        mimeType = photo.mimeType,
                        contentUri = uri.toString(),
                        timestampMs = System.currentTimeMillis(),
                        tweetId = tweet.tweetId,
                        authorAvatarUrl = tweet.authorAvatarUrl,
                    )
                    _uiState.update { st ->
                        val newHistory = (listOf(record) + st.history).take(MediaDownloader.MAX_HISTORY)
                        st.copy(
                            photoItemProgress = st.photoItemProgress - progressKey,
                            history = newHistory,
                            toastMessage = UiText.StringResource(R.string.toast_saved_file, listOf(fileName)),
                        )
                    }
                    persistHistory()
                },
                onFailure = { err ->
                    val detail = err.message?.takeIf { it.isNotBlank() }
                        ?: getApplication<Application>().getString(R.string.error_unknown)
                    _uiState.update { st ->
                        st.copy(
                            photoItemProgress = st.photoItemProgress - progressKey,
                            toastMessage = UiText.StringResource(R.string.toast_download_failed, listOf(detail)),
                        )
                    }
                },
            )
        }
    }

    fun setStitchEnabled(enabled: Boolean) {
        _uiState.update { it.copy(stitchEnabled = enabled) }
    }

    fun selectStitchFormat(format: StitchOutputFormat) {
        MediaDownloader.saveStitchFormat(getApplication(), format)
        _uiState.update { it.copy(stitchFormat = format) }
    }

    fun updateStitchQuality(quality: Int) {
        val clamped = quality.coerceIn(1, 100)
        MediaDownloader.saveStitchQuality(getApplication(), clamped)
        _uiState.update { it.copy(stitchQuality = clamped) }
    }

    fun selectHeightAlignMode(mode: HeightAlignMode) {
        _uiState.update { it.copy(heightAlignMode = mode) }
    }

    fun selectStitchRotation(rotation: StitchRotation) {
        _uiState.update { it.copy(stitchRotation = rotation) }
    }

    fun validateCurrentStitchPlan(): String? {
        val plan = _uiState.value.estimatedStitchPlan ?: return null
        return ImageStitcher.validatePlan(getApplication(), plan, _uiState.value.stitchFormat)
    }

    fun downloadSinglePhoto(photo: TweetPhotoItem) {
        val tweet = _uiState.value.tweetResult ?: return
        if (_uiState.value.photoTaskProgress != null) return
        val safeAuthor = tweet.authorHandle.replace(Regex("[^A-Za-z0-9_]"), "_").ifBlank { "x" }
        val fileName = "x_${safeAuthor}_${tweet.tweetId}_img${photo.index}.${photo.extension}"

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    photoTaskProgress = 0.01f,
                    photoTaskStatus = UiText.StringResource(R.string.status_downloading),
                )
            }
            runCatching {
                MediaDownloader.downloadImageToMediaStore(
                    context = getApplication(),
                    url = photo.url,
                    fileName = fileName,
                    mimeType = photo.mimeType,
                    onProgress = { p ->
                        _uiState.update { it.copy(photoTaskProgress = p) }
                    },
                )
            }.fold(
                onSuccess = { uri ->
                    val record = DownloadRecord(
                        id = "${tweet.tweetId}_img${photo.index}_${System.currentTimeMillis()}",
                        fileName = fileName,
                        authorHandle = tweet.authorHandle,
                        mediaType = SavedMediaType.IMAGE,
                        mimeType = photo.mimeType,
                        contentUri = uri.toString(),
                        timestampMs = System.currentTimeMillis(),
                        tweetId = tweet.tweetId,
                        authorAvatarUrl = tweet.authorAvatarUrl,
                    )
                    val shouldDismiss = tweet.photos.size == 1 && tweet.media.isEmpty()
                    _uiState.update {
                        val newHistory = (listOf(record) + it.history).take(MediaDownloader.MAX_HISTORY)
                        dismissIfCurrentTweet(
                            it.copy(
                                photoTaskProgress = null,
                                photoTaskStatus = null,
                                history = newHistory,
                                toastMessage = UiText.StringResource(R.string.toast_saved_file, listOf(fileName)),
                            ),
                            tweetId = tweet.tweetId,
                            shouldDismiss = shouldDismiss,
                        )
                    }
                    persistHistory()
                },
                onFailure = { err ->
                    val detail = err.message?.takeIf { it.isNotBlank() }
                        ?: getApplication<Application>().getString(R.string.error_unknown)
                    _uiState.update {
                        it.copy(
                            photoTaskProgress = null,
                            photoTaskStatus = null,
                            toastMessage = UiText.StringResource(R.string.toast_download_failed, listOf(detail)),
                        )
                    }
                },
            )
        }
    }

    fun downloadAllPhotos() {
        val tweet = _uiState.value.tweetResult ?: return
        val photos = tweet.photos
        if (photos.isEmpty() || _uiState.value.photoTaskProgress != null) return
        if (photos.size == 1) {
            downloadSinglePhoto(photos.first())
            return
        }
        val safeAuthor = tweet.authorHandle.replace(Regex("[^A-Za-z0-9_]"), "_").ifBlank { "x" }

        viewModelScope.launch {
            val total = photos.size
            val newRecords = mutableListOf<DownloadRecord>()
            var lastError: String? = null
            _uiState.update {
                it.copy(
                    photoTaskProgress = 0.01f,
                    photoTaskStatus = UiText.StringResource(R.string.status_downloading_progress, listOf(1, total)),
                )
            }

            for ((i, photo) in photos.withIndex()) {
                val fileName = "x_${safeAuthor}_${tweet.tweetId}_img${photo.index}.${photo.extension}"
                _uiState.update {
                    it.copy(
                        photoTaskStatus = UiText.StringResource(R.string.status_downloading_progress, listOf(i + 1, total)),
                        photoTaskProgress = i.toFloat() / total.toFloat(),
                    )
                }
                val res = runCatching {
                    MediaDownloader.downloadImageToMediaStore(
                        context = getApplication(),
                        url = photo.url,
                        fileName = fileName,
                        mimeType = photo.mimeType,
                        onProgress = { itemP ->
                            val overall = (i.toFloat() + itemP) / total.toFloat()
                            _uiState.update { it.copy(photoTaskProgress = overall.coerceIn(0f, 1f)) }
                        },
                    )
                }
                val uri = res.getOrNull()
                if (uri != null) {
                    newRecords.add(
                        DownloadRecord(
                            id = "${tweet.tweetId}_img${photo.index}_${System.currentTimeMillis()}_$i",
                            fileName = fileName,
                            authorHandle = tweet.authorHandle,
                            mediaType = SavedMediaType.IMAGE,
                            mimeType = photo.mimeType,
                            contentUri = uri.toString(),
                            timestampMs = System.currentTimeMillis(),
                            tweetId = tweet.tweetId,
                            authorAvatarUrl = tweet.authorAvatarUrl,
                        )
                    )
                } else {
                    lastError = res.exceptionOrNull()?.message
                }
            }

            val msg = when {
                newRecords.size == total -> UiText.StringResource(R.string.toast_saved_photos_count, listOf(total))
                newRecords.isNotEmpty() -> UiText.StringResource(R.string.toast_saved_photos_partial, listOf(newRecords.size, total))
                else -> {
                    val detail = lastError?.takeIf { it.isNotBlank() }
                        ?: getApplication<Application>().getString(R.string.error_unknown)
                    UiText.StringResource(R.string.toast_download_failed, listOf(detail))
                }
            }
            val shouldDismiss = newRecords.size == total && tweet.media.isEmpty()
            _uiState.update {
                val mergedHistory = if (newRecords.isNotEmpty()) {
                    (newRecords.reversed() + it.history).take(MediaDownloader.MAX_HISTORY)
                } else {
                    it.history
                }
                dismissIfCurrentTweet(
                    it.copy(
                        photoTaskProgress = null,
                        photoTaskStatus = null,
                        history = mergedHistory,
                        toastMessage = msg,
                    ),
                    tweetId = tweet.tweetId,
                    shouldDismiss = shouldDismiss,
                )
            }
            if (newRecords.isNotEmpty()) {
                persistHistory()
            }
        }
    }

    fun stitchAndSavePhotos() {
        val state = _uiState.value
        val tweet = state.tweetResult ?: return
        val photos = tweet.photos
        if (photos.size < 2 || state.photoTaskProgress != null) return

        validateCurrentStitchPlan()?.let { reason ->
            _uiState.update { it.copy(toastMessage = UiText.DynamicString(reason)) }
            return
        }

        val format = state.stitchFormat
        val quality = state.stitchQuality
        val alignMode = state.heightAlignMode
        val rotation = state.stitchRotation
        val safeAuthor = tweet.authorHandle.replace(Regex("[^A-Za-z0-9_]"), "_").ifBlank { "x" }
        val fileName = "x_${safeAuthor}_${tweet.tweetId}_stitch.${format.extension}"

        viewModelScope.launch {
            val app = getApplication<Application>()
            val tmpDir = File(app.cacheDir, "stitch_tmp_${System.currentTimeMillis()}")
            try {
                if (!tmpDir.mkdirs() && !tmpDir.isDirectory) {
                    throw IllegalStateException(app.getString(R.string.error_create_cache_dir))
                }
                val total = photos.size
                val files = mutableListOf<File>()
                _uiState.update {
                    it.copy(
                        photoTaskProgress = 0.01f,
                        photoTaskStatus = UiText.StringResource(R.string.status_downloading_progress, listOf(1, total)),
                    )
                }

                for ((i, photo) in photos.withIndex()) {
                    _uiState.update {
                        it.copy(
                            photoTaskStatus = UiText.StringResource(R.string.status_downloading_progress, listOf(i + 1, total)),
                            photoTaskProgress = (i.toFloat() / total.toFloat()) * 0.7f,
                        )
                    }
                    val target = File(tmpDir, "part_${i + 1}.${photo.extension}")
                    MediaDownloader.downloadToFile(
                        context = app,
                        url = photo.url,
                        targetFile = target,
                        onProgress = { itemP ->
                            val overall = ((i.toFloat() + itemP) / total.toFloat()) * 0.7f
                            _uiState.update { it.copy(photoTaskProgress = overall.coerceIn(0f, 0.7f)) }
                        },
                    )
                    files.add(target)
                }

                val uri = ImageStitcher.stitchToMediaStore(
                    context = app,
                    files = files,
                    format = format,
                    quality = quality,
                    alignMode = alignMode,
                    rotation = rotation,
                    fileName = fileName,
                    onStatus = { status ->
                        _uiState.update { it.copy(photoTaskStatus = UiText.DynamicString(status)) }
                    },
                    onProgress = { p ->
                        val overall = 0.7f + p * 0.3f
                        _uiState.update { it.copy(photoTaskProgress = overall.coerceIn(0.7f, 1f)) }
                    },
                )

                val record = DownloadRecord(
                    id = "${tweet.tweetId}_stitch_${System.currentTimeMillis()}",
                    fileName = fileName,
                    authorHandle = tweet.authorHandle,
                    mediaType = SavedMediaType.STITCH,
                    mimeType = format.mimeType,
                    contentUri = uri.toString(),
                    timestampMs = System.currentTimeMillis(),
                    tweetId = tweet.tweetId,
                    authorAvatarUrl = tweet.authorAvatarUrl,
                )
                val shouldDismiss = tweet.media.isEmpty()
                _uiState.update {
                    val newHistory = (listOf(record) + it.history).take(MediaDownloader.MAX_HISTORY)
                    dismissIfCurrentTweet(
                        it.copy(
                            photoTaskProgress = null,
                            photoTaskStatus = null,
                            history = newHistory,
                            toastMessage = UiText.StringResource(R.string.toast_saved_file, listOf(fileName)),
                        ),
                        tweetId = tweet.tweetId,
                        shouldDismiss = shouldDismiss,
                    )
                }
                persistHistory()
            } catch (err: OutOfMemoryError) {
                _uiState.update {
                    it.copy(
                        photoTaskProgress = null,
                        photoTaskStatus = null,
                        toastMessage = UiText.StringResource(R.string.toast_oom_stitch),
                    )
                }
            } catch (err: Exception) {
                val detail = err.message?.takeIf { it.isNotBlank() }
                    ?: app.getString(R.string.error_unknown)
                _uiState.update {
                    it.copy(
                        photoTaskProgress = null,
                        photoTaskStatus = null,
                        toastMessage = UiText.StringResource(R.string.toast_stitch_failed, listOf(detail)),
                    )
                }
            } finally {
                runCatching { tmpDir.deleteRecursively() }
            }
        }
    }

    fun openCookieDialog() {
        _uiState.update { it.copy(showCookieDialog = true) }
    }

    fun dismissCookieDialog() {
        _uiState.update { it.copy(showCookieDialog = false) }
    }

    fun openWebLogin() {
        _uiState.update { it.copy(showCookieDialog = false, showWebLogin = true) }
    }

    fun closeWebLogin() {
        _uiState.update { it.copy(showWebLogin = false) }
    }

    fun onWebLoginCaptured(cookie: String) {
        MediaDownloader.saveCookie(getApplication(), cookie)
        _uiState.update {
            it.copy(
                cookie = cookie,
                showWebLogin = false,
                toastMessage = UiText.StringResource(R.string.toast_cookie_captured),
            )
        }
    }

    fun saveCookie(cookie: String) {
        val trimmed = cookie.trim()
        MediaDownloader.saveCookie(getApplication(), trimmed)
        if (trimmed.isEmpty()) {
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
            }
        }
        _uiState.update {
            it.copy(
                cookie = trimmed,
                showCookieDialog = false,
                toastMessage = UiText.StringResource(
                    if (trimmed.isEmpty()) R.string.toast_cookie_cleared else R.string.toast_cookie_saved,
                ),
            )
        }
    }

    fun removeHistoryItems(recordIds: Set<String>) {
        if (recordIds.isEmpty()) return
        _uiState.update { state ->
            state.copy(history = state.history.filterNot { it.id in recordIds })
        }
        persistHistory()
    }

    fun clearAllHistory() {
        _uiState.update { it.copy(history = emptyList()) }
        persistHistory()
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }
}
