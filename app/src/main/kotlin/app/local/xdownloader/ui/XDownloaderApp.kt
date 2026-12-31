package app.local.xdownloader.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.local.xdownloader.BuildConfig
import app.local.xdownloader.R
import app.local.xdownloader.data.DownloadRecord
import app.local.xdownloader.data.HeightAlignMode
import app.local.xdownloader.data.ImageStitcher
import app.local.xdownloader.data.MediaPreviewLoader
import app.local.xdownloader.data.SavedMediaType
import app.local.xdownloader.data.StitchOutputFormat
import app.local.xdownloader.data.StitchRotation
import app.local.xdownloader.data.TweetMediaItem
import app.local.xdownloader.viewmodel.XDownloaderViewModel
import app.local.xdownloader.viewmodel.mediaProgressKey
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.FlipRight
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Image as ImageSymbol
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.MoreCircleFill
import top.yukonga.miuix.kmp.icon.symbol.NoOperation
import top.yukonga.miuix.kmp.icon.symbol.Paste
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.RotateLeft
import top.yukonga.miuix.kmp.icon.symbol.Show
import top.yukonga.miuix.kmp.icon.symbol.Video as VideoSymbol
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XDownloaderApp(viewModel: XDownloaderViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        Toast.makeText(context, msg.asString(context), Toast.LENGTH_SHORT).show()
        viewModel.clearToast()
    }

    if (state.showWebLogin) {
        XLoginScreen(
            onClose = { viewModel.closeWebLogin() },
            onCookieCaptured = { viewModel.onWebLoginCaptured(it) },
        )
        return
    }

    var showInfoDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var qualityPickerItem by remember { mutableStateOf<TweetMediaItem?>(null) }
    var viewingMedia by remember { mutableStateOf<Pair<List<DownloadRecord>, Int>?>(null) }
    val historyGroups = remember(state.history) { groupHistory(state.history) }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MiuixTheme.colorScheme.surface)
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Only By Chasing the Wind",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { viewModel.openCookieDialog() }) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.MoreCircleFill),
                        contentDescription = stringResource(R.string.cd_cookie),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = { showInfoDialog = true }) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Info),
                        contentDescription = stringResource(R.string.cd_about),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
                start = 12.dp,
                end = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "input_card") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextField(
                        value = state.urlInput,
                        onValueChange = { viewModel.updateUrl(it) },
                        label = stringResource(R.string.input_tweet_url_label),
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { viewModel.parseCurrentUrl() }),
                        modifier = Modifier.weight(1f),
                        trailingIcon = {
                            if (state.urlInput.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateUrl("") }) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Close),
                                        contentDescription = stringResource(R.string.action_clear),
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                        if (clip.isNotBlank()) {
                                            viewModel.handleIncomingText(clip)
                                        } else {
                                            Toast.makeText(context, context.getString(R.string.toast_clipboard_empty), Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    enabled = !state.isParsing,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Paste),
                                        contentDescription = stringResource(R.string.cd_paste),
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                    )
                                }
                            }
                        },
                    )
                    TextButton(
                        text = stringResource(if (state.isParsing) R.string.action_parsing else R.string.action_parse),
                        onClick = { viewModel.parseCurrentUrl() },
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        enabled = !state.isParsing,
                        insideMargin = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                        modifier = Modifier.fillMaxHeight(),
                    )
                }
            }

            if (state.isParsing) {
                item(key = "parsing") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        InfiniteProgressIndicator()
                    }
                }
            }

            state.errorMessage?.let { err ->
                item(key = "error") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = err.asString(context),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            state.tweetResult?.let { tweet ->
                item(key = "tweet_header") {
                    SmallTitle(text = tweet.sourceApi)
                }

                item(key = "tweet_meta") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "${tweet.authorName} (@${tweet.authorHandle})",
                                style = MiuixTheme.textStyles.headline1,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (tweet.text.isNotBlank()) {
                                Text(
                                    text = tweet.text,
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                if (tweet.media.isNotEmpty()) {
                    item(key = "media_group_${tweet.tweetId}") {
                        val mediaItems = tweet.media
                        val allGif = mediaItems.all { it.isGif }
                        val noneGif = mediaItems.none { it.isGif }
                        val headerTitle = when {
                            mediaItems.size == 1 -> stringResource(if (allGif) R.string.media_type_gif else R.string.media_type_video)
                            allGif -> stringResource(R.string.media_count_gif, mediaItems.size)
                            noneGif -> stringResource(R.string.media_count_video, mediaItems.size)
                            else -> stringResource(R.string.media_count_video_and_gif, mediaItems.size)
                        }
                        val singleDuration = if (mediaItems.size == 1) mediaItems.first().durationSec else null

                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = headerTitle,
                                        style = MiuixTheme.textStyles.headline2,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    singleDuration?.let { d ->
                                        Text(
                                            text = String.format(Locale.US, "%.1fs", d),
                                            style = MiuixTheme.textStyles.body2,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                }

                                if (mediaItems.size == 1) {
                                    val mediaItem = mediaItems.first()
                                    val selectedIdx = state.selectedVariants[mediaItem.index] ?: 0
                                    val progress = state.downloadingProgress[mediaProgressKey(tweet.tweetId, mediaItem.index)]

                                    RemotePreviewTile(
                                        url = mediaItem.thumbnailUrl,
                                        isVideo = true,
                                        isGif = mediaItem.isGif,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp),
                                    )

                                    if (mediaItem.variants.size > 1) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            mediaItem.variants.forEachIndexed { idx, variant ->
                                                val isSelected = idx == selectedIdx
                                                TextButton(
                                                    text = variant.label(context),
                                                    onClick = { viewModel.selectVariant(mediaItem.index, idx) },
                                                    colors = if (isSelected) {
                                                        ButtonDefaults.textButtonColorsPrimary()
                                                    } else {
                                                        ButtonDefaults.textButtonColors()
                                                    },
                                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                )
                                            }
                                        }
                                    }

                                    if (progress != null) {
                                        LinearProgressIndicator(
                                            progress = progress,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }

                                    TextButton(
                                        text = if (progress != null) {
                                            stringResource(R.string.status_downloading_percent, (progress * 100).toInt())
                                        } else if (mediaItem.isGif) {
                                            stringResource(R.string.action_save_gif)
                                        } else {
                                            stringResource(R.string.action_download_video)
                                        },
                                        onClick = { viewModel.downloadMedia(mediaItem) },
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        enabled = progress == null,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    val tweetPrefix = "${tweet.tweetId}_"
                                    val isDownloadingAllThisTweet = state.downloadingAllTweetId == tweet.tweetId
                                    val anyBusy = state.downloadingAllTweetId != null ||
                                        state.downloadingProgress.keys.any { it.startsWith(tweetPrefix) }
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(
                                            items = mediaItems,
                                            key = { "media_tile_${tweet.tweetId}_${it.index}" },
                                        ) { mediaItem ->
                                            val selectedIdx = state.selectedVariants[mediaItem.index] ?: 0
                                            val selectedVariant = mediaItem.variants.getOrNull(selectedIdx)
                                                ?: mediaItem.variants.firstOrNull()
                                            val progress = state.downloadingProgress[mediaProgressKey(tweet.tweetId, mediaItem.index)]
                                            val hasMultipleVariants = mediaItem.variants.size > 1

                                            Column(
                                                modifier = Modifier.width(90.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                RemotePreviewTile(
                                                    url = mediaItem.thumbnailUrl,
                                                    isVideo = true,
                                                    isGif = mediaItem.isGif,
                                                    modifier = Modifier
                                                        .width(90.dp)
                                                        .height(120.dp),
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    if (hasMultipleVariants && selectedVariant != null) {
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .height(28.dp)
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .background(MiuixTheme.colorScheme.secondaryVariant)
                                                                .alpha(if (progress == null) 1f else 0.45f)
                                                                .clickable(enabled = progress == null) {
                                                                    qualityPickerItem = mediaItem
                                                                },
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Text(
                                                                text = selectedVariant.shortLabel(context),
                                                                style = MiuixTheme.textStyles.footnote1,
                                                                color = MiuixTheme.colorScheme.onSecondaryVariant,
                                                                maxLines = 1,
                                                            )
                                                        }
                                                    }
                                                    DownloadIconPill(
                                                        progress = progress,
                                                        enabled = progress == null && state.downloadingAllTweetId == null,
                                                        onClick = { viewModel.downloadMedia(mediaItem) },
                                                        modifier = if (hasMultipleVariants) {
                                                            Modifier
                                                                .width(34.dp)
                                                                .height(28.dp)
                                                        } else {
                                                            Modifier
                                                                .fillMaxWidth()
                                                                .height(28.dp)
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    TextButton(
                                        text = stringResource(if (isDownloadingAllThisTweet) R.string.status_downloading else R.string.action_save_all),
                                        onClick = { viewModel.downloadAllMedia() },
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                        enabled = !anyBusy,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }

                if (tweet.photos.isNotEmpty()) {
                    item(key = "photos_${tweet.tweetId}") {
                        val photos = tweet.photos
                        val isBusy = state.photoTaskProgress != null
                        val progress = state.photoTaskProgress
                        val stitchPlan = state.estimatedStitchPlan
                        val stitchError = if (state.stitchEnabled && stitchPlan != null) {
                            ImageStitcher.validatePlan(context, stitchPlan, state.stitchFormat)
                        } else {
                            null
                        }

                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val titleText = if (photos.size == 1) {
                                        stringResource(R.string.media_type_image)
                                    } else {
                                        stringResource(R.string.media_count_images, photos.size)
                                    }
                                    Text(
                                        text = titleText,
                                        style = MiuixTheme.textStyles.headline2,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    val metaText = when {
                                        photos.size == 1 -> {
                                            val p = photos.first()
                                            if (p.width != null && p.height != null) "${p.width}×${p.height}" else ""
                                        }
                                        state.stitchEnabled && stitchPlan != null -> {
                                            "${stitchPlan.outputWidth}×${stitchPlan.outputHeight}"
                                        }
                                        else -> ""
                                    }
                                    if (metaText.isNotEmpty()) {
                                        Text(
                                            text = metaText,
                                            style = MiuixTheme.textStyles.body2,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                }

                                if (photos.size == 1) {
                                    RemotePreviewTile(
                                        url = photos.first().previewUrl,
                                        isVideo = false,
                                        isGif = false,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp),
                                    )
                                } else {
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(
                                            items = photos,
                                            key = { "photo_tile_${tweet.tweetId}_${it.index}" },
                                        ) { photo ->
                                            val itemProgress = state.photoItemProgress[mediaProgressKey(tweet.tweetId, photo.index)]
                                            Column(
                                                modifier = Modifier.width(90.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                RemotePreviewTile(
                                                    url = photo.previewUrl,
                                                    isVideo = false,
                                                    isGif = false,
                                                    modifier = Modifier
                                                        .width(90.dp)
                                                        .height(120.dp),
                                                )
                                                if (!state.stitchEnabled) {
                                                    DownloadIconPill(
                                                        progress = itemProgress,
                                                        enabled = !isBusy && itemProgress == null,
                                                        onClick = { viewModel.downloadPhotoItem(photo) },
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(28.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (photos.size >= 2) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !isBusy) {
                                                viewModel.setStitchEnabled(!state.stitchEnabled)
                                            },
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.stitch_restore),
                                            style = MiuixTheme.textStyles.body1,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        Switch(
                                            checked = state.stitchEnabled,
                                            onCheckedChange = { viewModel.setStitchEnabled(it) },
                                            enabled = !isBusy,
                                        )
                                    }

                                    AnimatedVisibility(visible = state.stitchEnabled) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            if (stitchPlan?.hasHeightMismatch == true) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.stitch_height_mismatch),
                                                        style = MiuixTheme.textStyles.body2,
                                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    HeightAlignMode.entries.forEach { mode ->
                                                        val selected = state.heightAlignMode == mode
                                                        TextButton(
                                                            text = stringResource(mode.labelRes),
                                                            onClick = { viewModel.selectHeightAlignMode(mode) },
                                                            enabled = !isBusy,
                                                            colors = if (selected) {
                                                                ButtonDefaults.textButtonColorsPrimary()
                                                            } else {
                                                                ButtonDefaults.textButtonColors()
                                                            },
                                                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                        )
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                StitchRotation.entries.forEach { rotation ->
                                                    val selected = state.stitchRotation == rotation
                                                    val symbol = when (rotation) {
                                                        StitchRotation.ROTATE_LEFT_90 -> MiuixIcons.Symbol.RotateLeft
                                                        StitchRotation.NONE -> MiuixIcons.Symbol.NoOperation
                                                        // Upstream FlipRight glyph depicts rotate right 90°.
                                                        StitchRotation.ROTATE_RIGHT_90 -> MiuixIcons.Symbol.FlipRight
                                                    }
                                                    val descRes = when (rotation) {
                                                        StitchRotation.ROTATE_LEFT_90 -> R.string.cd_rotate_left_90
                                                        StitchRotation.NONE -> R.string.cd_rotate_none
                                                        StitchRotation.ROTATE_RIGHT_90 -> R.string.cd_rotate_right_90
                                                    }
                                                    val labelText = when (rotation) {
                                                        StitchRotation.NONE -> null
                                                        StitchRotation.ROTATE_LEFT_90,
                                                        StitchRotation.ROTATE_RIGHT_90,
                                                        -> "90°"
                                                    }
                                                    val btnColors = if (selected) {
                                                        ButtonDefaults.textButtonColorsPrimary()
                                                    } else {
                                                        ButtonDefaults.textButtonColors()
                                                    }
                                                    val contentTint = if (!isBusy) {
                                                        btnColors.textColor
                                                    } else {
                                                        btnColors.disabledTextColor
                                                    }
                                                    Button(
                                                        onClick = { viewModel.selectStitchRotation(rotation) },
                                                        enabled = !isBusy,
                                                        colors = ButtonDefaults.buttonColors(
                                                            color = btnColors.color,
                                                            disabledColor = btnColors.disabledColor,
                                                        ),
                                                        modifier = Modifier.weight(1f),
                                                        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                        ) {
                                                            Icon(
                                                                painter = rememberSymbolPainter(symbol),
                                                                contentDescription = stringResource(descRes),
                                                                tint = contentTint,
                                                                modifier = Modifier.size(16.dp),
                                                            )
                                                            if (labelText != null) {
                                                                Text(
                                                                    text = labelText,
                                                                    color = contentTint,
                                                                    style = MiuixTheme.textStyles.button,
                                                                    maxLines = 1,
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                StitchOutputFormat.entries.forEach { fmt ->
                                                    val selected = state.stitchFormat == fmt
                                                    TextButton(
                                                        text = fmt.label,
                                                        onClick = { viewModel.selectStitchFormat(fmt) },
                                                        enabled = !isBusy,
                                                        colors = if (selected) {
                                                            ButtonDefaults.textButtonColorsPrimary()
                                                        } else {
                                                            ButtonDefaults.textButtonColors()
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                    )
                                                }
                                            }

                                            if (state.stitchFormat.supportsQuality) {
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.stitch_quality),
                                                            style = MiuixTheme.textStyles.body2,
                                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                        )
                                                        Text(
                                                            text = "${state.stitchQuality}%",
                                                            style = MiuixTheme.textStyles.body2,
                                                            color = MiuixTheme.colorScheme.onSurface,
                                                        )
                                                    }
                                                    val haptic = LocalHapticFeedback.current
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Slider(
                                                            value = state.stitchQuality.toFloat(),
                                                            onValueChange = { viewModel.updateStitchQuality(it.roundToInt()) },
                                                            valueRange = 1f..100f,
                                                            enabled = !isBusy,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        QualityStepButton(
                                                            symbol = MiuixIcons.Symbol.ChevronBackward,
                                                            contentDescription = stringResource(R.string.cd_decrease_quality),
                                                            enabled = !isBusy && state.stitchQuality > 1,
                                                            onClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                viewModel.updateStitchQuality(state.stitchQuality - 1)
                                                            },
                                                        )
                                                        QualityStepButton(
                                                            symbol = MiuixIcons.Symbol.ChevronForward,
                                                            contentDescription = stringResource(R.string.cd_increase_quality),
                                                            enabled = !isBusy && state.stitchQuality < 100,
                                                            onClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                viewModel.updateStitchQuality(state.stitchQuality + 1)
                                                            },
                                                        )
                                                    }
                                                }
                                            }

                                            if (stitchError != null) {
                                                Text(
                                                    text = stitchError,
                                                    style = MiuixTheme.textStyles.body2,
                                                    color = MiuixTheme.colorScheme.error,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (progress != null) {
                                    LinearProgressIndicator(
                                        progress = progress,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                val btnText = when {
                                    progress != null -> {
                                        val label = state.photoTaskStatus?.asString(context)
                                            ?: stringResource(R.string.status_processing)
                                        stringResource(R.string.status_with_percent, label, (progress * 100).toInt())
                                    }
                                    photos.size == 1 -> stringResource(R.string.action_save_image)
                                    state.stitchEnabled -> stringResource(R.string.action_stitch_and_save)
                                    else -> stringResource(R.string.action_save_all)
                                }
                                val hasPhotoItemDownloading = state.photoItemProgress.keys.any {
                                    it.startsWith("${tweet.tweetId}_")
                                }
                                TextButton(
                                    text = btnText,
                                    onClick = {
                                        if (photos.size == 1) {
                                            viewModel.downloadSinglePhoto(photos.first())
                                        } else if (state.stitchEnabled) {
                                            viewModel.stitchAndSavePhotos()
                                        } else {
                                            viewModel.downloadAllPhotos()
                                        }
                                    },
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    enabled = !isBusy && stitchError == null && !hasPhotoItemDownloading,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            if (historyGroups.isNotEmpty()) {
                item(key = "history_title") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        SmallTitle(text = stringResource(R.string.history_title, historyGroups.size))
                        IconButton(
                            onClick = { showClearHistoryDialog = true },
                            minWidth = 32.dp,
                            minHeight = 32.dp,
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                contentDescription = stringResource(R.string.action_clear_history),
                                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                items(
                    items = historyGroups,
                    key = { it.key },
                ) { group ->
                    val primary = group.records.first()
                    HistoryCard(
                        group = group,
                        onOpenMedia = { idx -> viewingMedia = group.records to idx },
                        onOpenTweet = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(primary.resolvedTweetUrl)),
                                )
                            }.onFailure {
                                Toast.makeText(context, context.getString(R.string.toast_cannot_open_link), Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDelete = {
                            viewModel.removeHistoryItems(group.records.mapTo(mutableSetOf()) { it.id })
                        },
                    )
                }
            }
        }

        CookieSettingsDialog(
            show = state.showCookieDialog,
            initialCookie = state.cookie,
            onDismiss = { viewModel.dismissCookieDialog() },
            onOpenWebLogin = { viewModel.openWebLogin() },
            onSave = { viewModel.saveCookie(it) },
        )

        InfoDialog(
            show = showInfoDialog,
            onDismiss = { showInfoDialog = false },
        )

        ClearHistoryDialog(
            show = showClearHistoryDialog,
            onDismiss = { showClearHistoryDialog = false },
            onConfirm = {
                showClearHistoryDialog = false
                viewModel.clearAllHistory()
            },
        )

        qualityPickerItem?.let { item ->
            val currentIdx = state.selectedVariants[item.index] ?: 0
            QualityPickerDialog(
                item = item,
                selectedIndex = currentIdx,
                onDismiss = { qualityPickerItem = null },
                onSelect = { idx ->
                    viewModel.selectVariant(item.index, idx)
                    qualityPickerItem = null
                },
            )
        }
    }

        viewingMedia?.let { (records, index) ->
            MediaViewerOverlay(
                records = records,
                initialIndex = index,
                onDismiss = { viewingMedia = null },
            )
        }
    }
}

private data class HistoryGroup(
    val key: String,
    val records: List<DownloadRecord>,
)

private val MEDIA_INDEX_REGEX = Regex("""_(?:img|vid|gif)(\d+)\.""")

private fun groupHistory(history: List<DownloadRecord>): List<HistoryGroup> {
    val buckets = LinkedHashMap<String, MutableList<DownloadRecord>>()
    for (rec in history) {
        val canGroup = rec.mediaType != SavedMediaType.STITCH && rec.tweetId.isNotBlank()
        val key = if (canGroup) "tweet_${rec.tweetId}" else "single_${rec.id}"
        buckets.getOrPut(key) { mutableListOf() }.add(rec)
    }
    return buckets.map { (key, list) ->
        val ordered = if (list.size > 1) {
            list.sortedWith(
                compareBy(
                    { MEDIA_INDEX_REGEX.find(it.fileName)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: Int.MAX_VALUE },
                    { it.timestampMs },
                ),
            )
        } else {
            list
        }
        HistoryGroup(key = key, records = ordered)
    }
}

@Composable
private fun DownloadIconPill(
    progress: Float?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.secondaryVariant)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (progress != null) {
            Text(
                text = "${(progress * 100).toInt()}%",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSecondaryVariant,
                maxLines = 1,
            )
        } else {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Download),
                contentDescription = stringResource(R.string.cd_download),
                tint = MiuixTheme.colorScheme.onSecondaryVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun RemotePreviewTile(
    url: String?,
    isVideo: Boolean,
    isGif: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    var loaded by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        loaded = false
        bitmap = MediaPreviewLoader.loadRemotePreview(url, context = context)
        loaded = true
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (loaded) {
            Icon(
                painter = rememberSymbolPainter(
                    if (isVideo) MiuixIcons.Symbol.VideoSymbol else MiuixIcons.Symbol.ImageSymbol,
                ),
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(26.dp),
            )
        }

        if (isGif) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "GIF",
                    style = MiuixTheme.textStyles.footnote1,
                    color = Color.White,
                )
            }
        } else if (isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Play),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun QualityPickerDialog(
    item: TweetMediaItem,
    selectedIndex: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val context = LocalContext.current
    OverlayDialog(
        show = true,
        title = stringResource(R.string.dialog_select_quality_title),
        summary = if (item.isGif) {
            stringResource(R.string.label_gif_index, item.index)
        } else {
            stringResource(R.string.label_video_index, item.index)
        },
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item.variants.forEachIndexed { idx, variant ->
                TextButton(
                    text = variant.label(context),
                    onClick = { onSelect(idx) },
                    colors = if (idx == selectedIndex) {
                        ButtonDefaults.textButtonColorsPrimary()
                    } else {
                        ButtonDefaults.textButtonColors()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            TextButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ClearHistoryDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    OverlayDialog(
        show = show,
        title = stringResource(R.string.action_clear_history),
        summary = stringResource(R.string.dialog_clear_history_summary),
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = stringResource(R.string.action_clear_confirm),
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun QualityStepButton(
    symbol: VariableSymbol,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(SliderDefaults.MinHeight)
            .clip(CircleShape)
            .background(MiuixTheme.colorScheme.secondaryVariant)
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = rememberSymbolPainter(symbol),
            contentDescription = contentDescription,
            tint = MiuixTheme.colorScheme.onSecondaryVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun HistoryCard(
    group: HistoryGroup,
    onOpenMedia: (Int) -> Unit,
    onOpenTweet: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val primary = group.records.first()
    val avatarCandidate = group.records.firstOrNull { !it.authorAvatarUrl.isNullOrBlank() }?.authorAvatarUrl
    var avatarBitmap by remember(primary.authorHandle, avatarCandidate) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(primary.authorHandle, avatarCandidate) {
        avatarBitmap = MediaPreviewLoader.loadAvatar(context, primary.authorHandle, avatarCandidate)
    }

    val typeLabel = if (group.records.size == 1) {
        stringResource(primary.mediaType.labelRes)
    } else {
        val types = group.records.map { it.mediaType }.toSet()
        if (types.size == 1) {
            stringResource(R.string.history_type_count, stringResource(types.first().labelRes), group.records.size)
        } else {
            stringResource(R.string.history_items_count, group.records.size)
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.secondaryVariant)
                        .clickable(onClick = onOpenTweet),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap!!,
                            contentDescription = "@${primary.authorHandle}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        val initial = primary.authorHandle.trim().trimStart('@').firstOrNull()?.uppercaseChar()?.toString() ?: "X"
                        Text(
                            text = initial,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSecondaryVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "@${primary.authorHandle}",
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = typeLabel,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                    )
                }
                IconButton(
                    onClick = onDelete,
                    minWidth = 32.dp,
                    minHeight = 32.dp,
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                        contentDescription = stringResource(R.string.cd_delete),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (group.records.size == 1) {
                MediaPreviewTile(
                    rec = primary,
                    reqWidth = 720,
                    reqHeight = 360,
                    onClick = { onOpenMedia(0) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                )
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = group.records,
                        key = { _, rec -> rec.id },
                    ) { index, rec ->
                        MediaPreviewTile(
                            rec = rec,
                            reqWidth = 360,
                            reqHeight = 480,
                            onClick = { onOpenMedia(index) },
                            modifier = Modifier
                                .width(90.dp)
                                .height(120.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaPreviewTile(
    rec: DownloadRecord,
    reqWidth: Int,
    reqHeight: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isVideo = rec.mediaType == SavedMediaType.VIDEO || rec.mediaType == SavedMediaType.GIF
    var thumbBitmap by remember(rec.contentUri, reqWidth, reqHeight) { mutableStateOf<ImageBitmap?>(null) }
    var thumbLoaded by remember(rec.contentUri, reqWidth, reqHeight) { mutableStateOf(false) }

    LaunchedEffect(rec.contentUri, isVideo, reqWidth, reqHeight) {
        thumbLoaded = false
        thumbBitmap = MediaPreviewLoader.loadThumbnail(context, rec.contentUri, isVideo, reqWidth, reqHeight)
        thumbLoaded = true
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbBitmap != null) {
            Image(
                bitmap = thumbBitmap!!,
                contentDescription = rec.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (thumbLoaded) {
            Icon(
                painter = rememberSymbolPainter(
                    if (isVideo) MiuixIcons.Symbol.VideoSymbol else MiuixIcons.Symbol.ImageSymbol,
                ),
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(28.dp),
            )
        }

        if (rec.mediaType == SavedMediaType.GIF) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "GIF",
                    style = MiuixTheme.textStyles.footnote1,
                    color = Color.White,
                )
            }
        } else if (rec.mediaType == SavedMediaType.VIDEO) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Play),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun InfoDialog(
    show: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    OverlayDialog(
        show = show,
        title = "XDownloader",
        summary = "v${BuildConfig.VERSION_NAME}",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (BuildConfig.INFO_NOTE.isNotEmpty()) {
                Text(
                    text = BuildConfig.INFO_NOTE,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        onDismiss()
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://www.magnific.com/icon/paw-print_16862741"),
                                ),
                            )
                        }
                    }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "App icon",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = "Designed by Magnific",
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }

            TextButton(
                text = stringResource(R.string.action_ok),
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CookieSettingsDialog(
    show: Boolean,
    initialCookie: String,
    onDismiss: () -> Unit,
    onOpenWebLogin: () -> Unit,
    onSave: (String) -> Unit,
) {
    var draft by remember(show, initialCookie) { mutableStateOf(initialCookie) }
    var cookieVisible by remember(show) { mutableStateOf(false) }

    OverlayDialog(
        show = show,
        title = "X Cookie",
        summary = stringResource(R.string.dialog_cookie_summary),
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val isLoggedIn = initialCookie.isNotEmpty()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isLoggedIn) Color(0xFF34C759) else Color(0xFFFF453A)),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(if (isLoggedIn) R.string.cookie_status_logged_in else R.string.cookie_status_logged_out),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }

            TextButton(
                text = stringResource(R.string.action_web_login),
                onClick = onOpenWebLogin,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
            )

            TextField(
                value = draft,
                onValueChange = { draft = it },
                label = "auth_token=...; ct0=...",
                useLabelAsPlaceholder = true,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                ),
                visualTransformation = if (cookieVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { cookieVisible = !cookieVisible }) {
                        Icon(
                            painter = rememberSymbolPainter(
                                if (cookieVisible) MiuixIcons.Symbol.Hide else MiuixIcons.Symbol.Show,
                            ),
                            contentDescription = stringResource(
                                if (cookieVisible) R.string.cd_hide_cookie else R.string.cd_show_cookie,
                            ),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = stringResource(if (initialCookie.isNotEmpty()) R.string.action_clear else R.string.action_cancel),
                    onClick = {
                        if (initialCookie.isNotEmpty()) {
                            onSave("")
                        } else {
                            onDismiss()
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = stringResource(R.string.action_save),
                    onClick = { onSave(draft) },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
