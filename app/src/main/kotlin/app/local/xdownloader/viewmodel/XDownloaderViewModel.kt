package app.local.xdownloader.viewmodel

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.local.xdownloader.data.DownloadRecord
import app.local.xdownloader.data.MediaDownloader
import app.local.xdownloader.data.TweetMediaItem
import app.local.xdownloader.data.TweetResult
import app.local.xdownloader.data.XExtractor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class XDownloaderUiState(
    val urlInput: String = "",
    val isParsing: Boolean = false,
    val errorMessage: String? = null,
    val tweetResult: TweetResult? = null,
    val selectedVariants: Map<Int, Int> = emptyMap(),
    val downloadingProgress: Map<Int, Float> = emptyMap(),
    val cookie: String = "",
    val showCookieDialog: Boolean = false,
    val showWebLogin: Boolean = false,
    val history: List<DownloadRecord> = emptyList(),
    val toastMessage: String? = null,
)

class XDownloaderViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        XDownloaderUiState(
            cookie = MediaDownloader.loadCookie(application),
            history = MediaDownloader.loadHistory(application),
        )
    )
    val uiState: StateFlow<XDownloaderUiState> = _uiState.asStateFlow()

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
            _uiState.update { it.copy(errorMessage = "请先粘贴 X / Twitter 推文链接") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isParsing = true,
                    errorMessage = null,
                    tweetResult = null,
                    selectedVariants = emptyMap(),
                    downloadingProgress = emptyMap(),
                )
            }
            runCatching {
                XExtractor.extract(input, _uiState.value.cookie)
            }.fold(
                onSuccess = { result ->
                    val defaultSelection = result.media.associate { it.index to 0 }
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            tweetResult = result,
                            selectedVariants = defaultSelection,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            errorMessage = err.message ?: "解析失败",
                        )
                    }
                },
            )
        }
    }

    fun selectVariant(mediaIndex: Int, variantIndex: Int) {
        _uiState.update { state ->
            state.copy(selectedVariants = state.selectedVariants + (mediaIndex to variantIndex))
        }
    }

    fun downloadMedia(item: TweetMediaItem) {
        val tweet = _uiState.value.tweetResult ?: return
        val variantIdx = _uiState.value.selectedVariants[item.index] ?: 0
        val variant = item.variants.getOrNull(variantIdx) ?: item.variants.firstOrNull() ?: return
        if (_uiState.value.downloadingProgress.containsKey(item.index)) return

        val safeAuthor = tweet.authorHandle.replace(Regex("[^A-Za-z0-9_]"), "_").ifBlank { "x" }
        val tag = if (item.isGif) "gif" else "vid"
        val fileName = "x_${safeAuthor}_${tweet.tweetId}_${tag}${item.index}.mp4"

        viewModelScope.launch {
            _uiState.update { it.copy(downloadingProgress = it.downloadingProgress + (item.index to 0.01f)) }
            runCatching {
                MediaDownloader.downloadToMediaStore(
                    context = getApplication(),
                    url = variant.url,
                    fileName = fileName,
                    onProgress = { progress ->
                        _uiState.update { state ->
                            state.copy(downloadingProgress = state.downloadingProgress + (item.index to progress))
                        }
                    },
                )
            }.fold(
                onSuccess = { uri ->
                    val record = DownloadRecord(
                        id = "${tweet.tweetId}_${item.index}_${System.currentTimeMillis()}",
                        fileName = fileName,
                        authorHandle = tweet.authorHandle,
                        isGif = item.isGif,
                        contentUri = uri.toString(),
                        timestampMs = System.currentTimeMillis(),
                    )
                    val newHistory = listOf(record) + _uiState.value.history
                    MediaDownloader.saveHistory(getApplication(), newHistory)
                    _uiState.update { state ->
                        state.copy(
                            downloadingProgress = state.downloadingProgress - item.index,
                            history = newHistory,
                            toastMessage = "已保存到 Movies/XDownloader/$fileName",
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            downloadingProgress = state.downloadingProgress - item.index,
                            toastMessage = "下载失败: ${err.message}",
                        )
                    }
                },
            )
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
                toastMessage = "已自动获取并保存 X Cookie",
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
                toastMessage = if (trimmed.isEmpty()) "已清除 Cookie" else "已保存 Cookie",
            )
        }
    }

    fun removeHistory(recordId: String) {
        val updated = _uiState.value.history.filterNot { it.id == recordId }
        MediaDownloader.saveHistory(getApplication(), updated)
        _uiState.update { it.copy(history = updated) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }
}
