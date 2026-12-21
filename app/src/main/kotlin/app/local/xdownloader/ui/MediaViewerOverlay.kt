package app.local.xdownloader.ui

import android.app.Activity
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import app.local.xdownloader.data.DownloadRecord
import app.local.xdownloader.data.MediaPreviewLoader
import app.local.xdownloader.data.Mp4CttsFixer
import app.local.xdownloader.data.SavedMediaType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.VolumeOff
import top.yukonga.miuix.kmp.icon.symbol.VolumeUp
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

@Composable
fun MediaViewerOverlay(
    records: List<DownloadRecord>,
    initialIndex: Int = 0,
    onDismiss: () -> Unit,
) {
    if (records.isEmpty()) return
    BackHandler(onBack = onDismiss)

    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars ?: false
        val prevLightNav = controller?.isAppearanceLightNavigationBars ?: false
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = prevLightStatus
            controller?.isAppearanceLightNavigationBars = prevLightNav
        }
    }

    val safeInitial = initialIndex.coerceIn(0, records.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { records.size })
    var showChrome by remember { mutableStateOf(true) }
    var currentImageZoomed by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        currentImageZoomed = false
    }

    val currentRecord = records[pagerState.currentPage]
    val subtitleText = if (records.size > 1) {
        "${currentRecord.mediaType.label}  ${pagerState.currentPage + 1}/${records.size}"
    } else {
        currentRecord.mediaType.label
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = records.size > 1 && !currentImageZoomed,
            key = { idx -> records[idx].id },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val rec = records[page]
            val isVideo = rec.mediaType == SavedMediaType.VIDEO || rec.mediaType == SavedMediaType.GIF
            val isGif = rec.mediaType == SavedMediaType.GIF
            val isActive = pagerState.currentPage == page

            if (isVideo) {
                FullscreenVideoPlayer(
                    record = rec,
                    isGif = isGif,
                    isActivePage = isActive,
                    showChrome = showChrome,
                    onToggleChrome = { showChrome = !showChrome },
                )
            } else {
                FullscreenImageViewer(
                    record = rec,
                    isActivePage = isActive,
                    onToggleChrome = { showChrome = !showChrome },
                    onZoomChanged = { zoomed ->
                        if (isActive) {
                            currentImageZoomed = zoomed
                        }
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                        contentDescription = "关闭",
                        tint = Color.White,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "@${currentRecord.authorHandle}",
                        style = MiuixTheme.textStyles.headline2,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitleText,
                        style = MiuixTheme.textStyles.body2,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun FullscreenImageViewer(
    record: DownloadRecord,
    isActivePage: Boolean,
    onToggleChrome: () -> Unit,
    onZoomChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var bitmap by remember(record.contentUri) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(record.contentUri) { mutableStateOf(true) }

    LaunchedEffect(record.contentUri) {
        loading = true
        bitmap = MediaPreviewLoader.loadFullImage(context, record.contentUri)
        loading = false
    }

    var scale by remember(record.contentUri) { mutableFloatStateOf(1f) }
    var offset by remember(record.contentUri) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    LaunchedEffect(scale, isActivePage) {
        if (isActivePage) {
            onZoomChanged(scale > 1.05f)
        }
    }

    fun clampOffset(candidate: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || containerSize.width == 0 || containerSize.height == 0) {
            return Offset.Zero
        }
        val maxX = containerSize.width * (targetScale - 1f) / 2f
        val maxY = containerSize.height * (targetScale - 1f) / 2f
        return Offset(
            x = candidate.x.coerceIn(-maxX, maxX),
            y = candidate.y.coerceIn(-maxY, maxY),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(record.contentUri) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    },
                )
            }
            .pointerInput(record.contentUri) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 6f)
                    val newOffset = if (newScale > 1f) {
                        clampOffset(offset + pan, newScale)
                    } else {
                        Offset.Zero
                    }
                    scale = newScale
                    offset = newOffset
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            loading -> InfiniteProgressIndicator()
            bitmap == null -> Text(
                text = "文件不存在或无法读取",
                style = MiuixTheme.textStyles.body2,
                color = Color.White.copy(alpha = 0.78f),
            )
            else -> Image(
                bitmap = bitmap!!,
                contentDescription = record.fileName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
            )
        }
    }
}

@Composable
private fun FullscreenVideoPlayer(
    record: DownloadRecord,
    isGif: Boolean,
    isActivePage: Boolean,
    showChrome: Boolean,
    onToggleChrome: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var mediaPlayer by remember(record.contentUri) { mutableStateOf<MediaPlayer?>(null) }
    var activeSurface by remember(record.contentUri) { mutableStateOf<Surface?>(null) }
    var videoWidth by remember(record.contentUri) { mutableIntStateOf(0) }
    var videoHeight by remember(record.contentUri) { mutableIntStateOf(0) }
    var isPrepared by remember(record.contentUri) { mutableStateOf(false) }
    var isPlaying by remember(record.contentUri) { mutableStateOf(false) }
    var isMuted by remember(record.contentUri) { mutableStateOf(true) }
    var durationMs by remember(record.contentUri) { mutableIntStateOf(0) }
    var positionMs by remember(record.contentUri) { mutableIntStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var errorText by remember(record.contentUri) { mutableStateOf<String?>(null) }
    var triedCttsFix by remember(record.contentUri) { mutableStateOf(false) }

    LaunchedEffect(mediaPlayer, isPrepared, isActivePage) {
        val player = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        if (isActivePage) {
            runCatching {
                player.setVolume(if (isMuted) 0f else 1f, if (isMuted) 0f else 1f)
                player.start()
                isPlaying = true
            }
        } else {
            runCatching {
                if (player.isPlaying) {
                    player.pause()
                }
                isPlaying = false
            }
        }
    }

    LaunchedEffect(mediaPlayer, isPrepared, isPlaying, isScrubbing, isActivePage) {
        val player = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared || isGif || !isActivePage) return@LaunchedEffect
        while (isPlaying && !isScrubbing) {
            runCatching {
                positionMs = player.currentPosition.coerceIn(0, durationMs)
            }
            delay(200)
        }
    }

    LaunchedEffect(mediaPlayer, isMuted, isPrepared) {
        val player = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        val vol = if (isMuted) 0f else 1f
        runCatching { player.setVolume(vol, vol) }
    }

    DisposableEffect(record.contentUri) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
            runCatching { activeSurface?.release() }
            mediaPlayer = null
            activeSurface = null
        }
    }

    val aspect = if (videoWidth > 0 && videoHeight > 0) {
        videoWidth.toFloat() / videoHeight.toFloat()
    } else {
        16f / 9f
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(record.contentUri) {
                detectTapGestures(onTap = { onToggleChrome() })
            },
        contentAlignment = Alignment.Center,
    ) {
        val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 1f
        val videoModifier = if (aspect > containerRatio) {
            Modifier
                .width(maxWidth)
                .height(maxWidth / aspect)
        } else {
            Modifier
                .height(maxHeight)
                .width(maxHeight * aspect)
        }

        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    fun startPlayback(surface: Surface, fixedPath: String?) {
                        runCatching {
                            runCatching { mediaPlayer?.release() }
                            val player = MediaPlayer().apply {
                                if (fixedPath != null) {
                                    setDataSource(fixedPath)
                                } else {
                                    setDataSource(ctx, Uri.parse(record.contentUri))
                                }
                                setSurface(surface)
                                isLooping = isGif
                                setVolume(0f, 0f)
                                setOnVideoSizeChangedListener { _, w, h ->
                                    videoWidth = w
                                    videoHeight = h
                                }
                                setOnPreparedListener { mp ->
                                    videoWidth = mp.videoWidth
                                    videoHeight = mp.videoHeight
                                    durationMs = mp.duration.coerceAtLeast(0)
                                    isPrepared = true
                                    errorText = null
                                }
                                setOnCompletionListener { mp ->
                                    if (!isGif) {
                                        isPlaying = false
                                        positionMs = durationMs
                                        runCatching { mp.seekTo(durationMs) }
                                    }
                                }
                                setOnErrorListener { _, _, _ ->
                                    isPlaying = false
                                    if (!triedCttsFix) {
                                        triedCttsFix = true
                                        scope.launch {
                                            val fixed = Mp4CttsFixer.ensureFixedCacheCopy(
                                                ctx,
                                                Uri.parse(record.contentUri),
                                            )
                                            val currentSurface = activeSurface
                                            if (fixed != null && currentSurface != null && currentSurface.isValid) {
                                                startPlayback(currentSurface, fixed.absolutePath)
                                            } else {
                                                errorText = "无法播放该媒体文件"
                                            }
                                        }
                                    } else {
                                        errorText = "无法播放该媒体文件"
                                    }
                                    true
                                }
                                prepareAsync()
                            }
                            mediaPlayer = player
                        }.onFailure {
                            errorText = "文件不存在或无法读取"
                        }
                    }

                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                            runCatching { activeSurface?.release() }
                            val surface = Surface(st)
                            activeSurface = surface
                            startPlayback(surface, fixedPath = null)
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = Unit

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            runCatching {
                                mediaPlayer?.stop()
                                mediaPlayer?.release()
                            }
                            runCatching { activeSurface?.release() }
                            mediaPlayer = null
                            activeSurface = null
                            isPrepared = false
                            isPlaying = false
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = videoModifier,
        )

        if (!isPrepared && errorText == null) {
            InfiniteProgressIndicator()
        }

        errorText?.let { err ->
            Text(
                text = err,
                style = MiuixTheme.textStyles.body2,
                color = Color.White.copy(alpha = 0.78f),
            )
        }

        if (!isGif) {
            AnimatedVisibility(
                visible = showChrome && isPrepared && errorText == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val progressFraction = when {
                        isScrubbing -> scrubFraction
                        durationMs > 0 -> (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    Slider(
                        value = progressFraction,
                        onValueChange = { v ->
                            isScrubbing = true
                            scrubFraction = v
                            positionMs = (v * durationMs).toInt()
                        },
                        onValueChangeFinished = {
                            val target = (scrubFraction * durationMs).toInt().coerceIn(0, durationMs)
                            runCatching { mediaPlayer?.seekTo(target) }
                            positionMs = target
                            isScrubbing = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    val player = mediaPlayer ?: return@IconButton
                                    if (player.isPlaying) {
                                        runCatching { player.pause() }
                                        isPlaying = false
                                    } else {
                                        if (durationMs > 0 && positionMs >= durationMs - 100) {
                                            runCatching { player.seekTo(0) }
                                            positionMs = 0
                                        }
                                        runCatching { player.start() }
                                        isPlaying = true
                                    }
                                },
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(
                                        if (isPlaying) MiuixIcons.Symbol.Pause else MiuixIcons.Symbol.Play,
                                    ),
                                    contentDescription = if (isPlaying) "暂停" else "播放",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                text = "${formatTime(positionMs)} / ${formatTime(durationMs)}",
                                style = MiuixTheme.textStyles.body2,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }

                        IconButton(onClick = { isMuted = !isMuted }) {
                            Icon(
                                painter = rememberSymbolPainter(
                                    if (isMuted) MiuixIcons.Symbol.VolumeOff else MiuixIcons.Symbol.VolumeUp,
                                ),
                                contentDescription = if (isMuted) "取消静音" else "静音",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%d:%02d", min, sec)
}
