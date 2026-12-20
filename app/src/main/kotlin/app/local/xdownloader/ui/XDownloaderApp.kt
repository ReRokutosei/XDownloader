package app.local.xdownloader.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.local.xdownloader.BuildConfig
import app.local.xdownloader.data.HeightAlignMode
import app.local.xdownloader.data.ImageStitcher
import app.local.xdownloader.data.StitchOutputFormat
import app.local.xdownloader.viewmodel.XDownloaderViewModel
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.MoreSettings
import top.yukonga.miuix.kmp.overlay.OverlayDialog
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
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        viewModel.clearToast()
    }

    if (state.showWebLogin) {
        XLoginScreen(
            onClose = { viewModel.closeWebLogin() },
            onCookieCaptured = { viewModel.onWebLoginCaptured(it) },
        )
        return
    }

    val scrollBehavior = MiuixScrollBehavior()
    var showInfoDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "XDownloader",
                subtitle = if (state.cookie.isNotEmpty()) "已登录" else "",
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = { viewModel.openCookieDialog() }) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.MoreSettings),
                            contentDescription = "Cookie",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Info),
                            contentDescription = "关于",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
                start = 12.dp,
                end = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "input_card") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TextField(
                            value = state.urlInput,
                            onValueChange = { viewModel.updateUrl(it) },
                            label = "推文链接",
                            useLabelAsPlaceholder = true,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = if (state.urlInput.isNotEmpty()) {
                                {
                                    IconButton(onClick = { viewModel.updateUrl("") }) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                            contentDescription = "清除",
                                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TextButton(
                                text = "粘贴",
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                    if (clip.isNotBlank()) {
                                        viewModel.handleIncomingText(clip)
                                    } else {
                                        Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                enabled = !state.isParsing,
                            )
                            TextButton(
                                text = if (state.isParsing) "解析中" else "解析",
                                onClick = { viewModel.parseCurrentUrl() },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier.weight(1f),
                                enabled = !state.isParsing,
                            )
                        }
                    }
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
                            text = err,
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

                items(
                    items = tweet.media,
                    key = { "media_${tweet.tweetId}_${it.index}" },
                ) { mediaItem ->
                    val selectedIdx = state.selectedVariants[mediaItem.index] ?: 0
                    val progress = state.downloadingProgress[mediaItem.index]

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val title = buildString {
                                append(if (mediaItem.isGif) "GIF #${mediaItem.index}" else "视频 #${mediaItem.index}")
                                mediaItem.durationSec?.let { d ->
                                    append(String.format(Locale.US, "  %.1fs", d))
                                }
                            }
                            Text(
                                text = title,
                                style = MiuixTheme.textStyles.headline2,
                                color = MiuixTheme.colorScheme.onSurface,
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                mediaItem.variants.forEachIndexed { idx, variant ->
                                    val isSelected = idx == selectedIdx
                                    TextButton(
                                        text = variant.label,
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

                            if (progress != null) {
                                LinearProgressIndicator(
                                    progress = progress,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            TextButton(
                                text = if (progress != null) {
                                    "下载中 ${(progress * 100).toInt()}%"
                                } else if (mediaItem.isGif) {
                                    "保存 GIF"
                                } else {
                                    "下载视频"
                                },
                                onClick = { viewModel.downloadMedia(mediaItem) },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                enabled = progress == null,
                                modifier = Modifier.fillMaxWidth(),
                            )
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
                                    val titleText = if (photos.size == 1) "图片" else "图片 ${photos.size} 张"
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
                                            "${stitchPlan.totalWidth}×${stitchPlan.totalHeight}"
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
                                            text = "拼接还原",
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
                                                        text = "高度不一致",
                                                        style = MiuixTheme.textStyles.body2,
                                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    HeightAlignMode.entries.forEach { mode ->
                                                        val selected = state.heightAlignMode == mode
                                                        TextButton(
                                                            text = mode.label,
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
                                                            text = "质量",
                                                            style = MiuixTheme.textStyles.body2,
                                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                        )
                                                        Text(
                                                            text = "${state.stitchQuality}",
                                                            style = MiuixTheme.textStyles.body2,
                                                            color = MiuixTheme.colorScheme.onSurface,
                                                        )
                                                    }
                                                    Slider(
                                                        value = state.stitchQuality.toFloat(),
                                                        onValueChange = { viewModel.updateStitchQuality(it.roundToInt()) },
                                                        valueRange = 1f..100f,
                                                        enabled = !isBusy,
                                                        modifier = Modifier.fillMaxWidth(),
                                                    )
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
                                        val label = state.photoTaskStatus ?: "处理中"
                                        "$label ${(progress * 100).toInt()}%"
                                    }
                                    photos.size == 1 -> "保存图片"
                                    state.stitchEnabled -> "拼接并保存"
                                    else -> "保存全部"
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
                                    enabled = !isBusy && stitchError == null,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            if (state.history.isNotEmpty()) {
                item(key = "history_title") {
                    SmallTitle(text = "下载记录 (${state.history.size})")
                }

                items(
                    items = state.history,
                    key = { it.id },
                ) { rec ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(Uri.parse(rec.contentUri), rec.mimeType)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching { context.startActivity(intent) }.onFailure {
                                        Toast.makeText(context, "无法打开文件", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Download),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.fileName,
                                    style = MiuixTheme.textStyles.body1,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "@${rec.authorHandle}  ${rec.mediaType.label}",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { viewModel.removeHistory(rec.id) }) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                    contentDescription = "删除",
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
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
                text = "确定",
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

    OverlayDialog(
        show = show,
        title = "X Cookie",
        summary = "用于下载受限推文",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(
                text = "网页登录",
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
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = if (initialCookie.isNotEmpty()) "清除" else "取消",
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
                    text = "保存",
                    onClick = { onSave(draft) },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
