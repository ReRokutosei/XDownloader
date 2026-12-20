# XDownloader

XDownloader 是面向 Android 的轻量 X 媒体下载应用，采用 Kotlin、Jetpack Compose 与 OkHttp 构建，界面基于本地 Miuix。程序不依赖 Python 或 yt-dlp 运行时，用于解析并保存推文中的视频、GIF 与图片，支持多图无间隙横向拼接。

## 主要功能

- 链接解析：支持 `x.com`、`twitter.com`、`fxtwitter.com`、`vxtwitter.com`、`fixupx.com`、`fixvx.com` 推文链接、`t.co` 短链以及纯数字推文 ID。
- 分享直达：注册 `ACTION_SEND` 文本接收器，可从系统分享菜单直接唤起并解析链接。
- 视频与 GIF：提取多档码率或分辨率地址，由用户选择画质后流式写入系统相册。
- 图片下载与拼接：支持保存原始图片。对于包含两张及以上图片的推文，提供无间隙横向拼接功能，支持 PNG、JPG、WebP 格式输出。JPG 与 WebP 支持调节压缩质量，图片高度不一致时可按最小高度或最大高度对齐，拼接前校验目标格式尺寸上限与内存占用。
- 登录凭证：内置 WebView 登录界面，登录完成后自动提取 `auth_token` 与 `ct0`，用于访问需要登录态的推文。
- 下载记录：本地保留最近 50 条下载历史，便于追踪已保存文件。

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
| 构建 JDK 工具链 | Java 25 |
| 字节码兼容级别 | Java 21 |
| 界面库 | 同级目录 `../miuix` |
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
│   └── MediaDownloader.kt
├── viewmodel/
│   └── XDownloaderViewModel.kt
└── ui/
    ├── XDownloaderApp.kt
    └── XLoginScreen.kt
```

- `MainActivity.kt`：管理 Edge-to-Edge 显示、系统主题适配与分享意图接收。
- `XExtractor.kt`：负责链接规整、短链跳转与三级媒体信息提取。
- `ImageStitcher.kt`：负责尺寸规划、安全校验、逐张解码绘制与编码写入。
- `MediaDownloader.kt`：负责 OkHttp 流式下载、MediaStore 写入以及偏好与历史持久化。
- `XDownloaderViewModel.kt`：维护界面状态、解析任务、下载进度、拼接配置与登录状态。
- `XDownloaderApp.kt`：主界面与 Cookie 配置弹窗。
- `XLoginScreen.kt`：内置 WebView 登录与 Cookie 读取逻辑。

## 构建

构建前需保证仓库同级目录存在 `../miuix`，该项目通过 `settings.gradle.kts` 中的 `includeBuild` 引入。

工程通过 `productFlavors` 区分 `standard` 与 `special` 两个版本，区别仅在于关于弹窗中是否显示专属提示文字。

```bash
./gradlew :app:assembleStandardRelease :app:assembleSpecialRelease
```

输出产物路径如下：

- 标准版：`app/build/outputs/apk/standard/release/app-standard-release.apk`
- 特别版：`app/build/outputs/apk/special/release/app-special-release.apk`

两个版本共用相同的 `applicationId`，开启代码混淆与资源压缩，当前默认使用 `debug` 签名配置，支持直接覆盖安装。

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

方式二，先复制帖子链接，再打开 XDownloader，点击输入框下方的粘贴按钮，软件会自动识别内容。

识别完成后，按页面提示选择操作即可：

- 视频和动图：如果提供多种清晰度，先点选想要的清晰度，再点击下载视频或保存 GIF。
- 单张图片：直接点击保存图片。
- 多张图片：默认点击保存全部即可逐张存入相册。如果想把它们横着拼成一张，先打开拼接还原开关，再点击拼接并保存。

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

支持 Android 13 及以上版本的手机。
