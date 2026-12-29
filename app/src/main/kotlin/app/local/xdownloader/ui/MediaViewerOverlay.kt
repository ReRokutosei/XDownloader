package app.local.xdownloader.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import app.local.xdownloader.R
import app.local.xdownloader.data.DownloadRecord
import app.local.xdownloader.data.MediaPreviewLoader
import app.local.xdownloader.data.Mp4CttsFixer
import app.local.xdownloader.data.SavedMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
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
import kotlin.math.ceil
import kotlin.math.floor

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
    val mediaTypeLabel = stringResource(currentRecord.mediaType.labelRes)
    val subtitleText = if (records.size > 1) {
        "$mediaTypeLabel  ${pagerState.currentPage + 1}/${records.size}"
    } else {
        mediaTypeLabel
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
                        contentDescription = stringResource(R.string.cd_close),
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

private const val TILED_IMAGE_THRESHOLD = 4096
private const val TILED_BASE_MAX_DIM = 2048
private const val MAX_TILE_DIM = 2560
private const val EXTREME_ASPECT_THRESHOLD = 2.5f

private class RegionDecoderHolder(
    private val decoder: BitmapRegionDecoder,
) {
    private val decodeMutex = Mutex()
    private val stateLock = Any()

    @Volatile
    private var disposed = false
    private var recycled = false
    private var activeDecodes = 0

    val width: Int = runCatching { decoder.width }.getOrDefault(0)
    val height: Int = runCatching { decoder.height }.getOrDefault(0)

    suspend fun decodeRegion(rect: Rect, opts: BitmapFactory.Options): Bitmap? {
        if (disposed) return null
        return decodeMutex.withLock {
            val acquired = synchronized(stateLock) {
                if (disposed || recycled || decoder.isRecycled) {
                    false
                } else {
                    activeDecodes++
                    true
                }
            }
            if (!acquired) return@withLock null
            try {
                runCatching { decoder.decodeRegion(rect, opts) }.getOrNull()
            } finally {
                val shouldRecycle = synchronized(stateLock) {
                    activeDecodes--
                    if (disposed && activeDecodes == 0 && !recycled) {
                        recycled = true
                        true
                    } else {
                        false
                    }
                }
                if (shouldRecycle) {
                    runCatching {
                        if (!decoder.isRecycled) decoder.recycle()
                    }
                }
            }
        }
    }

    fun dispose() {
        val shouldRecycle = synchronized(stateLock) {
            disposed = true
            if (activeDecodes == 0 && !recycled) {
                recycled = true
                true
            } else {
                false
            }
        }
        if (shouldRecycle) {
            runCatching {
                if (!decoder.isRecycled) decoder.recycle()
            }
        }
    }
}

private data class DecodedTile(
    val bitmap: Bitmap,
    val srcRect: Rect,
    val sampleSize: Int,
)

private data class TileViewportState(
    val scale: Float,
    val offset: Offset,
    val containerSize: IntSize,
    val rawWidth: Int,
    val rawHeight: Int,
)

private fun readImageBounds(context: Context, uri: Uri): Pair<Int, Int>? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val opened = runCatching {
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        stream.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }
    if (opened.isFailure) return null
    val w = opts.outWidth
    val h = opts.outHeight
    return if (w > 0 && h > 0) w to h else null
}

private fun openRegionDecoder(context: Context, uri: Uri): BitmapRegionDecoder? {
    val resolver = context.contentResolver
    val fromFd = runCatching {
        resolver.openFileDescriptor(uri, "r")?.use { pfd ->
            BitmapRegionDecoder.newInstance(pfd)
        }
    }.getOrNull()
    if (fromFd != null) return fromFd

    return runCatching {
        resolver.openInputStream(uri)?.use { stream ->
            BitmapRegionDecoder.newInstance(stream)
        }
    }.getOrNull()
}

private fun computeFitSize(rawW: Int, rawH: Int, containerSize: IntSize): Size {
    if (rawW <= 0 || rawH <= 0 || containerSize.width <= 0 || containerSize.height <= 0) {
        return Size.Zero
    }
    val imageAspect = rawW.toFloat() / rawH.toFloat()
    val viewAspect = containerSize.width.toFloat() / containerSize.height.toFloat()
    return if (imageAspect > viewAspect) {
        val w = containerSize.width.toFloat()
        Size(w, w / imageAspect)
    } else {
        val h = containerSize.height.toFloat()
        Size(h * imageAspect, h)
    }
}

private fun computeTargetSampleSize(rawPerScreen: Float): Int {
    var sampleSize = 1
    while (sampleSize * 2 <= rawPerScreen) {
        sampleSize *= 2
    }
    return sampleSize
}

private fun computeVisibleRawRect(
    rawW: Int,
    rawH: Int,
    viewW: Int,
    viewH: Int,
    dispW: Float,
    dispH: Float,
    offset: Offset,
): Rect? {
    val screenLeft = viewW / 2f + offset.x - dispW / 2f
    val screenTop = viewH / 2f + offset.y - dispH / 2f
    val screenRight = screenLeft + dispW
    val screenBottom = screenTop + dispH

    val visLeft = maxOf(0f, screenLeft)
    val visTop = maxOf(0f, screenTop)
    val visRight = minOf(viewW.toFloat(), screenRight)
    val visBottom = minOf(viewH.toFloat(), screenBottom)
    if (visRight <= visLeft || visBottom <= visTop) return null

    val rawPerScreenX = rawW.toFloat() / dispW
    val rawPerScreenY = rawH.toFloat() / dispH
    val left = floor((visLeft - screenLeft) * rawPerScreenX).toInt().coerceIn(0, rawW - 1)
    val top = floor((visTop - screenTop) * rawPerScreenY).toInt().coerceIn(0, rawH - 1)
    val right = ceil((visRight - screenLeft) * rawPerScreenX).toInt().coerceIn(left + 1, rawW)
    val bottom = ceil((visBottom - screenTop) * rawPerScreenY).toInt().coerceIn(top + 1, rawH)
    return Rect(left, top, right, bottom)
}

private fun expandRectWithMargin(
    visible: Rect,
    rawW: Int,
    rawH: Int,
    marginFraction: Float,
): Rect {
    val padX = (visible.width() * marginFraction).toInt()
    val padY = (visible.height() * marginFraction).toInt()
    val left = (visible.left - padX).coerceIn(0, rawW - 1)
    val top = (visible.top - padY).coerceIn(0, rawH - 1)
    val right = (visible.right + padX).coerceIn(left + 1, rawW)
    val bottom = (visible.bottom + padY).coerceIn(top + 1, rawH)
    return Rect(left, top, right, bottom)
}

private fun computeDoubleTapZoomScale(
    rawWidth: Int,
    rawHeight: Int,
    containerSize: IntSize,
    maxScale: Float,
): Float {
    val defaultZoom = 2.5f.coerceAtMost(maxScale)
    if (rawWidth <= 0 || rawHeight <= 0 || containerSize.width <= 0 || containerSize.height <= 0) {
        return defaultZoom
    }
    val aspect = rawWidth.toFloat() / rawHeight.toFloat()
    val fit = computeFitSize(rawWidth, rawHeight, containerSize)
    return when {
        aspect >= EXTREME_ASPECT_THRESHOLD && fit.height > 0f ->
            (containerSize.height.toFloat() / fit.height).coerceIn(defaultZoom, maxScale)
        aspect <= 1f / EXTREME_ASPECT_THRESHOLD && fit.width > 0f ->
            (containerSize.width.toFloat() / fit.width).coerceIn(defaultZoom, maxScale)
        else -> defaultZoom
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
    var rawWidth by remember(record.contentUri) { mutableIntStateOf(0) }
    var rawHeight by remember(record.contentUri) { mutableIntStateOf(0) }
    var regionHolder by remember(record.contentUri) { mutableStateOf<RegionDecoderHolder?>(null) }
    var activeTile by remember(record.contentUri) { mutableStateOf<DecodedTile?>(null) }
    var loading by remember(record.contentUri) { mutableStateOf(true) }

    val holderRef = remember(record.contentUri) {
        object {
            @Volatile
            var holder: RegionDecoderHolder? = null

            @Volatile
            var disposed: Boolean = false

            fun attach(next: RegionDecoderHolder) {
                synchronized(this) {
                    if (disposed) {
                        next.dispose()
                    } else {
                        holder = next
                    }
                }
            }

            fun disposeAll() {
                val toDispose = synchronized(this) {
                    disposed = true
                    val h = holder
                    holder = null
                    h
                }
                toDispose?.dispose()
            }
        }
    }

    DisposableEffect(holderRef) {
        onDispose {
            holderRef.disposeAll()
        }
    }

    LaunchedEffect(record.contentUri) {
        loading = true
        activeTile = null
        regionHolder = null
        bitmap = null
        rawWidth = 0
        rawHeight = 0

        val uri = runCatching { Uri.parse(record.contentUri) }.getOrNull()
        if (uri == null) {
            loading = false
            return@LaunchedEffect
        }

        val bounds = withContext(Dispatchers.IO) { readImageBounds(context, uri) }
        if (bounds == null) {
            loading = false
            return@LaunchedEffect
        }

        val (w, h) = bounds
        rawWidth = w
        rawHeight = h

        if (w <= TILED_IMAGE_THRESHOLD && h <= TILED_IMAGE_THRESHOLD) {
            bitmap = MediaPreviewLoader.loadFullImage(context, record.contentUri)
            loading = false
            return@LaunchedEffect
        }

        val base = MediaPreviewLoader.loadFullImage(context, record.contentUri, maxDim = TILED_BASE_MAX_DIM)
        val holder = if (base != null) {
            withContext(Dispatchers.IO) {
                openRegionDecoder(context, uri)?.let { decoder ->
                    val created = RegionDecoderHolder(decoder)
                    if (created.width <= 0 || created.height <= 0) {
                        created.dispose()
                        null
                    } else {
                        holderRef.attach(created)
                        if (holderRef.disposed) null else created
                    }
                }
            }
        } else {
            null
        }

        if (holder != null && base != null) {
            rawWidth = holder.width
            rawHeight = holder.height
            bitmap = base
            regionHolder = holder
        } else {
            bitmap = MediaPreviewLoader.loadFullImage(context, record.contentUri)
        }
        loading = false
    }

    var scale by remember(record.contentUri) { mutableFloatStateOf(1f) }
    var offset by remember(record.contentUri) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val imageAspect = if (rawWidth > 0 && rawHeight > 0) rawWidth.toFloat() / rawHeight.toFloat() else 1f
    val isUltraWideOrTall = imageAspect >= EXTREME_ASPECT_THRESHOLD || imageAspect <= 1f / EXTREME_ASPECT_THRESHOLD
    val maxScale = if (rawWidth > TILED_IMAGE_THRESHOLD || rawHeight > TILED_IMAGE_THRESHOLD || isUltraWideOrTall) {
        12f
    } else {
        6f
    }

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

    LaunchedEffect(regionHolder) {
        val holder = regionHolder ?: return@LaunchedEffect
        snapshotFlow {
            TileViewportState(
                scale = scale,
                offset = offset,
                containerSize = containerSize,
                rawWidth = rawWidth,
                rawHeight = rawHeight,
            )
        }
            .distinctUntilChanged()
            .collectLatest { state ->
                if (state.containerSize.width <= 0 || state.containerSize.height <= 0 ||
                    state.rawWidth <= 0 || state.rawHeight <= 0
                ) {
                    return@collectLatest
                }

                val fit = computeFitSize(state.rawWidth, state.rawHeight, state.containerSize)
                val dispW = fit.width * state.scale
                val dispH = fit.height * state.scale
                if (dispW <= 0f || dispH <= 0f) return@collectLatest

                val rawPerScreen = state.rawWidth.toFloat() / dispW
                val targetSampleSize = computeTargetSampleSize(rawPerScreen)

                val base = bitmap
                val baseSampleSize = if (base != null && base.width > 0) {
                    (state.rawWidth.toFloat() / base.width.toFloat()).coerceAtLeast(1f)
                } else {
                    Float.MAX_VALUE
                }

                if (targetSampleSize >= baseSampleSize) {
                    activeTile = null
                    return@collectLatest
                }

                val visibleRect = computeVisibleRawRect(
                    rawW = state.rawWidth,
                    rawH = state.rawHeight,
                    viewW = state.containerSize.width,
                    viewH = state.containerSize.height,
                    dispW = dispW,
                    dispH = dispH,
                    offset = state.offset,
                ) ?: return@collectLatest

                val paddedRect = expandRectWithMargin(
                    visible = visibleRect,
                    rawW = state.rawWidth,
                    rawH = state.rawHeight,
                    marginFraction = 0.25f,
                )
                var sampleSize = targetSampleSize
                while (sampleSize < 64 &&
                    (paddedRect.width() / sampleSize > MAX_TILE_DIM ||
                        paddedRect.height() / sampleSize > MAX_TILE_DIM)
                ) {
                    sampleSize *= 2
                }
                while (sampleSize > 1 &&
                    (paddedRect.width() < sampleSize || paddedRect.height() < sampleSize)
                ) {
                    sampleSize /= 2
                }

                val existing = activeTile
                if (existing != null &&
                    existing.sampleSize == sampleSize &&
                    existing.srcRect.contains(visibleRect)
                ) {
                    return@collectLatest
                }

                delay(40)

                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = withContext(Dispatchers.IO) {
                    holder.decodeRegion(paddedRect, opts)
                } ?: return@collectLatest

                if (currentCoroutineContext().isActive) {
                    activeTile = DecodedTile(
                        bitmap = decoded,
                        srcRect = paddedRect,
                        sampleSize = sampleSize,
                    )
                }
            }
    }

    fun clampOffset(candidate: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || containerSize.width == 0 || containerSize.height == 0) {
            return Offset.Zero
        }
        val fit = if (rawWidth > 0 && rawHeight > 0) {
            computeFitSize(rawWidth, rawHeight, containerSize)
        } else {
            Size(containerSize.width.toFloat(), containerSize.height.toFloat())
        }
        val maxX = ((fit.width * targetScale - containerSize.width) / 2f).coerceAtLeast(0f)
        val maxY = ((fit.height * targetScale - containerSize.height) / 2f).coerceAtLeast(0f)
        return Offset(
            x = candidate.x.coerceIn(-maxX, maxX),
            y = candidate.y.coerceIn(-maxY, maxY),
        )
    }

    val drawPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
    val baseDestRect = remember { RectF() }
    val tileDestRect = remember { RectF() }
    val baseAndroidBitmap = remember(bitmap) { bitmap?.asAndroidBitmap() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(record.contentUri) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = { tapOffset ->
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val targetScale = computeDoubleTapZoomScale(
                                rawWidth = rawWidth,
                                rawHeight = rawHeight,
                                containerSize = containerSize,
                                maxScale = maxScale,
                            )
                            val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                            val focal = tapOffset - center
                            scale = targetScale
                            offset = clampOffset(focal * (1f - targetScale), targetScale)
                        }
                    },
                )
            }
            .pointerInput(record.contentUri) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, maxScale)
                    val newOffset = if (newScale > 1f) {
                        val scaleChange = newScale / scale
                        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                        val focal = centroid - center
                        val adjusted = (offset - focal) * scaleChange + focal + pan
                        clampOffset(adjusted, newScale)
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
            loading -> InfiniteProgressIndicator(color = Color.White)
            bitmap == null -> Text(
                text = stringResource(R.string.error_file_unreadable),
                style = MiuixTheme.textStyles.body2,
                color = Color.White.copy(alpha = 0.78f),
            )
            regionHolder != null && baseAndroidBitmap != null -> Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { contentDescription = record.fileName },
            ) {
                if (rawWidth <= 0 || rawHeight <= 0 || size.width <= 0f || size.height <= 0f) {
                    return@Canvas
                }
                val fit = computeFitSize(rawWidth, rawHeight, IntSize(size.width.toInt(), size.height.toInt()))
                val dispW = fit.width * scale
                val dispH = fit.height * scale
                val screenLeft = size.width / 2f + offset.x - dispW / 2f
                val screenTop = size.height / 2f + offset.y - dispH / 2f
                baseDestRect.set(screenLeft, screenTop, screenLeft + dispW, screenTop + dispH)

                val tile = activeTile
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    native.drawBitmap(baseAndroidBitmap, null, baseDestRect, drawPaint)
                    if (tile != null && !tile.bitmap.isRecycled) {
                        val tLeft = screenLeft + (tile.srcRect.left.toFloat() / rawWidth) * dispW
                        val tTop = screenTop + (tile.srcRect.top.toFloat() / rawHeight) * dispH
                        val tRight = screenLeft + (tile.srcRect.right.toFloat() / rawWidth) * dispW
                        val tBottom = screenTop + (tile.srcRect.bottom.toFloat() / rawHeight) * dispH
                        tileDestRect.set(tLeft, tTop, tRight, tBottom)
                        native.drawBitmap(tile.bitmap, null, tileDestRect, drawPaint)
                    }
                }
            }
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
            mediaPlayer?.let { mp ->
                runCatching { mp.stop() }
                runCatching { mp.release() }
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
                                                errorText = ctx.getString(R.string.error_cannot_play_media)
                                            }
                                        }
                                    } else {
                                        errorText = ctx.getString(R.string.error_cannot_play_media)
                                    }
                                    true
                                }
                                prepareAsync()
                            }
                            mediaPlayer = player
                        }.onFailure {
                            errorText = ctx.getString(R.string.error_file_unreadable)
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
                            mediaPlayer?.let { mp ->
                                runCatching { mp.stop() }
                                runCatching { mp.release() }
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
            InfiniteProgressIndicator(color = Color.White)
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
                        colors = SliderDefaults.sliderColors(
                            foregroundColor = Color.White,
                            backgroundColor = Color.White.copy(alpha = 0.28f),
                            thumbColor = Color.White,
                        ),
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
                                    contentDescription = stringResource(
                                        if (isPlaying) R.string.cd_pause else R.string.cd_play,
                                    ),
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
                                contentDescription = stringResource(
                                    if (isMuted) R.string.cd_unmute else R.string.cd_mute,
                                ),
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
