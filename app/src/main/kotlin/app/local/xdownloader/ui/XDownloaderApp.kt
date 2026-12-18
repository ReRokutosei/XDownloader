package app.local.xdownloader.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.local.xdownloader.viewmodel.XDownloaderViewModel
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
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
                subtitle = if (state.cookie.isNotEmpty()) "X 视频与 GIF 下载 · 已登录 Cookie" else "X 视频与 GIF 下载",
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = { viewModel.openCookieDialog() }) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.MoreSettings),
                            contentDescription = "Cookie 设置",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Info),
                            contentDescription = "关于与版权",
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
                            label = "粘贴 X / Twitter 推文链接",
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
                                text = "粘贴并解析",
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
                                text = if (state.isParsing) "解析中..." else "解析",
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
                    SmallTitle(text = "解析结果 · ${tweet.sourceApi}")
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
                                    append(String.format(Locale.US, " · %.1fs", d))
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
                                    "保存 GIF (MP4)"
                                } else {
                                    "下载视频到相册"
                                },
                                onClick = { viewModel.downloadMedia(mediaItem) },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                enabled = progress == null,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            if (state.history.isNotEmpty()) {
                item(key = "history_title") {
                    SmallTitle(text = "最近下载 (${state.history.size})")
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
                                        setDataAndType(Uri.parse(rec.contentUri), "video/mp4")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching { context.startActivity(intent) }.onFailure {
                                        Toast.makeText(context, "无法打开文件，可能已被移动或删除", Toast.LENGTH_SHORT).show()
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
                                    text = "@${rec.authorHandle} · ${if (rec.isGif) "GIF" else "视频"} · 点击播放",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { viewModel.removeHistory(rec.id) }) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                    contentDescription = "删除记录",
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

        OverlayDialog(
            show = showInfoDialog,
            title = "XDownloader",
            summary = "App icon: Designed by Magnific\nhttps://www.magnific.com/icon/paw-print_16862741",
            onDismissRequest = { showInfoDialog = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = "magnific.com",
                    onClick = {
                        showInfoDialog = false
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.magnific.com")),
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "OK",
                    onClick = { showInfoDialog = false },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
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
        title = "X Cookie（可选）",
        summary = "用于下载年龄限制或登录可见推文。推荐直接点击下方内置网页登录自动获取，也可手动粘贴 auth_token=...; ct0=...。",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(
                text = "内置网页登录 X（自动获取）",
                onClick = onOpenWebLogin,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
            )

            TextField(
                value = draft,
                onValueChange = { draft = it },
                label = "手动粘贴 auth_token=...; ct0=...",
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
