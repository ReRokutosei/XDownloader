# XDownloader

XDownloader 是面向 Android 的轻量 X 媒体下载应用，采用 Kotlin、Jetpack Compose 与 OkHttp 构建，界面基于本地 Miuix。程序不依赖 Python 或 yt-dlp 运行时，用于解析并保存推文中的视频、GIF 与图片，支持多图无间隙横向拼接。

## 主要功能

- 链接解析：支持 `x.com`、`twitter.com`、`fxtwitter.com`、`vxtwitter.com`、`fixupx.com`、`fixvx.com` 推文链接、`t.co` 短链以及纯数字推文 ID。
- 分享直达：注册 `ACTION_SEND` 文本接收器，可从系统分享菜单直接唤起并解析链接。
- 视频与 GIF：提取多档码率或分辨率地址，支持下载前封面预览、单条或批量保存；落盘时自动修复 X 异常 MP4 `ctts` 标记以兼容系统播放器与相册索引。
- 图片下载与拼接：支持下载前预览、单张保存或批量保存。对于包含两张及以上图片的推文，提供无间隙横向拼接功能，支持 PNG、JPG、WebP 格式输出。JPG 与 WebP 支持滑动或逐格微调压缩质量，图片高度不一致时可按最小高度或最大高度对齐，拼接前校验目标格式尺寸上限与可用内存。
- 内置全屏查看器：图片与超宽拼接图支持双指缩放、拖拽与双击缩放，超大图自动启用分片解码保持清晰；GIF 静音循环播放，视频默认静音播放并提供进度条、暂停与声音开关；同推文多媒体支持左右滑动切换。
- 登录凭证：内置 WebView 登录界面，登录完成后自动提取 `auth_token` 与 `ct0`，用于访问需要登录态的推文。设置弹窗顶部展示本地登录状态指示。
- 下载记录：本地最多保留 500 条下载历史，同一推文的多条新记录自动聚合为横向滑动卡片，显示作者头像与缩略图，支持点击头像跳转原推文、整组删除记录与一键清空全部记录。

## 解析策略

程序内建三级纯 Kotlin 提取通道。按当前是否配置 Cookie 决定请求顺序，前一级失败或未返回媒体时自动回退：

| 状态 | 顺序 |
| :--- | :--- |
| 已配置 Cookie | GraphQL, Syndication, FxTwitter |
| 未配置 Cookie | Syndication, FxTwitter, GraphQL |

未配置 Cookie 时，GraphQL 通道使用临时访客令牌发起请求。

## 环境与约束

| 项目 | 值 |
| :--- | :--- |
| Application ID | `app.local.xdownloader` |
| minSdk / targetSdk / compileSdk | 33 / 37 / 37.2 |
| 支持架构 | `arm64-v8a` |
| 启动模式 | `singleTask` |
| 主题方案 | 黑白灰 Monochrome，自动跟随系统深浅色 |
| 构建 JDK 工具链 | Java 25 |
| 字节码兼容级别 | Java 21 |
| 界面库 | Maven Central `top.yukonga.miuix.kmp:*:0.9.5-rc06` |
| 申请权限 | 仅 `INTERNET` |
| 备份策略 | `android:allowBackup="false"` |

视频与 GIF 通过 `MediaStore.Video.Media` 写入 `Movies/XDownloader`，单图与拼接图通过 `MediaStore.Images.Media` 写入 `Pictures/XDownloader`，无需申请额外存储权限。Cookie、拼接设置与历史记录均保存在应用私有 `SharedPreferences` 中。

## 目录结构

```text
app/src/main/kotlin/app/local/xdownloader/
├── MainActivity.kt
├── data/
│   ├── XExtractor.kt
│   ├── ImageStitcher.kt
│   ├── MediaDownloader.kt
│   ├── MediaPreviewLoader.kt
│   └── Mp4CttsFixer.kt
├── viewmodel/
│   └── XDownloaderViewModel.kt
└── ui/
    ├── XDownloaderApp.kt
    ├── MediaViewerOverlay.kt
    └── XLoginScreen.kt
```

- `MainActivity.kt`：管理 Edge-to-Edge 显示、黑白灰系统主题适配与 `singleTask` 分享意图接收。
- `XExtractor.kt`：负责链接规整、短链跳转与三级媒体信息、封面及作者头像提取。
- `ImageStitcher.kt`：负责尺寸规划、内存与格式校验、逐张解码绘制与编码写入。
- `MediaDownloader.kt`：负责 OkHttp 流式下载、MediaStore 写入以及偏好与 500 条历史持久化。
- `MediaPreviewLoader.kt`：负责本地缩略图、远程预览图与头像内存及磁盘缓存。
- `Mp4CttsFixer.kt`：负责修复 X 动图 MP4 异常 `ctts` 标记并管理旧文件回退缓存。
- `XDownloaderViewModel.kt`：维护界面状态、解析任务、按推文隔离的下载进度、拼接配置、登录状态与异步历史写入。
- `XDownloaderApp.kt`：紧凑顶部栏、统一预览卡片、聚合历史卡片、质量微调与各弹窗。
- `MediaViewerOverlay.kt`：内置全屏 `HorizontalPager` 查看器，支持超大图 `BitmapRegionDecoder` 分片渲染与 `TextureView` 视频播放。
- `XLoginScreen.kt`：内置 WebView 登录与 Cookie 读取逻辑。

## 构建

依赖均从 Maven Central 解析，无需额外的同级 `../miuix` 仓库。

开源 CI（`.github/workflows/`，JDK 25）仅构建并发布 `standard`（普通版）；`special` 仅为本地自留版本，不参与 CI 构建。

```bash
# 标准版（CI 默认）
./gradlew :app:assembleStandardDebug
./gradlew :app:assembleStandardRelease
```

Release 构建启用 R8 代码与资源压缩并保留 `-dontobfuscate`；本地签名配置读取被忽略的 `store.properties`，tag 推送时由 GitHub Actions Secrets 完成签名发布。

## 许可证与致谢

- 源代码：**Apache License 2.0**（见 [LICENSE](../LICENSE) 与 [NOTICE](../NOTICE)）。
- 协议解析参考：`XExtractor.kt` 中的 GraphQL query ID 与 Syndication token 计算参考自 [yt-dlp](https://github.com/yt-dlp/yt-dlp)（Unlicense / Public Domain），应用本身不包含 Python 或 yt-dlp 运行时。
- 应用图标（`paw-print_16862741`，**Designed by Magnific**）：**不包含**在 Apache-2.0 许可证范围内，遵守 Magnific Free License，详见 [ASSETS_LICENSE.md](../ASSETS_LICENSE.md)。

## 界面预览

_待补充。_

## 维护说明

- 若 X 变更 GraphQL 接口查询哈希或参数结构，需同步更新 `XExtractor.kt` 中的 `GRAPHQL_ENDPOINT` 与 `features`。
- 请勿在日志输出、截图或版本控制记录中包含 `auth_token` 与 `ct0`。

## 使用说明

本节面向普通手机用户，介绍软件的日常用法。

### 可以做什么

- 保存 X 帖子里的视频、动图与高清图片。
- 当一条帖子包含多张图片时，可以将它们无缝拼接成一张长图直接保存。

### 怎么使用

方式一，在 X 里看到想保存的帖子时，点帖子下方的分享按钮，在弹出的菜单中选择 XDownloader。软件会自动打开并开始识别内容。

方式二，先复制帖子链接，再打开 XDownloader，点击输入框右侧的粘贴图标，软件会自动识别内容；也可以手动输入或粘贴后点击右侧的解析按钮。

识别完成后，直接可以看到图片、视频和动图的预览画面：

- 单个视频、动图或图片：如果视频有多种清晰度，先选择想要的清晰度，再点击下方的保存或下载按钮。
- 多个视频、动图或图片：可以横向滑动查看每一项，点某一项下面的小下载图标可以单独保存，也可以点底部长条的保存全部按钮一次存完。多档清晰度视频可以点小下载图标旁边的清晰度标签切换。
- 多图拼接：在多图卡片里打开拼接还原开关，再点击拼接并保存。

### 拼接图片怎么选

- 选 PNG 清晰度最高，无压缩损失，但文件体积较大。
- 选 JPG 文件更小，兼容性更好，适合发给别人或省空间。
- 选 WebP 体积也较小，可在下方滑块调节质量。
- 若几张图片本身高度不一样，可以按最小高度或最大高度对齐后再拼。

### 下载的文件在哪里

保存成功后，直接打开手机自带的相册即可看到。视频与动图会存放在 `Movies/XDownloader` 目录，图片和拼接长图会存放在 `Pictures/XDownloader` 目录。也可以在软件首页下方的下载记录里直接点击打开。

### 遇到下载不了怎么办

部分帖子需要登录账号才能读取内容。点击右上角设置图标，选择网页登录并登录自己的 X 账号，完成后再返回重新识别原链接。登录信息仅保存在手机本地，不会上传到其他地方。

### 适用手机系统

支持 Android 13 及以上版本的 64 位手机。

### 版本更新变动

#### 1.0.2

- 顶部界面大幅精简，输入框与解析按钮合为一行，输入框为空时可点右侧图标一键粘贴。
- 自动跟随手机深浅色模式切换，配色改为简洁的黑白灰。
- 下载前即可查看图片、视频和动图预览，多图与多视频改为横向滑动小卡片，支持单张下载、清晰度弹窗选择与一键保存全部。
- 单帖媒体全部下载或拼接完成后，自动收起预览卡片并清空输入框。
- 下载记录增加作者头像与画面预览，同一帖子新保存的多条内容自动合并成一张横向滑动卡片，点击头像可跳回原帖，支持一键清空全部记录，历史上限提升至 500 条。
- 点击下载记录可在软件内全屏查看，图片和超长拼接图放大依然清晰，动图静音循环播放，视频默认静音并带进度条和声音开关，同一帖子的多条内容可左右滑动切换。
- 质量调整滑块右侧新增微调按钮，方便逐格调整数值。
- 设置弹窗顶部新增登录状态圆点提示。
- 修复了部分动图无法预览和无法播放的问题。
- 修复了从 X 分享打开时，后台任务列表出现两个软件窗口的问题。

#### 1.0.1

- 最低支持系统调整为 Android 13。
- 整理了关于弹窗的排版与图标署名跳转。
