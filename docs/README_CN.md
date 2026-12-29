<div align="center">

# XDownloader

轻量级 Android X/Twitter 视频、GIF 和图片下载应用，无需 Python 或 yt-dlp 运行时。

<p>
  <img alt="Release" src="https://img.shields.io/github/v/release/ReRokutosei/XDownloader?style=for-the-badge" />
  <img alt="License" src="https://img.shields.io/badge/License-Apache%202.0-238636?style=for-the-badge&logo=apache&logoColor=white" />
  <img alt="Android 13+" src="https://img.shields.io/badge/Android-13%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" />
</p>

<p><strong><a href="README.md">English</a> | 简体中文</strong></p>

</div>

## 功能

- **纯 Kotlin 三级提取**：支持常见 X 链接、第三方镜像链接、`t.co` 短链和纯数字推文 ID，在 GraphQL、Syndication 和 FxTwitter 之间自动回退。
- **系统分享直达**：支持从系统分享菜单直接唤起并解析推文。
- **视频、GIF 保存**：支持多档清晰度选择、下载前预览、单条或批量保存。
- **多图横向无缝拼接**：支持导出 PNG、JPEG 和 WebP，可调节压缩质量、选择最小或最大高度对齐。
- **可选内置 WebView 登录**：用于读取需要登录态的帖子，登录凭证仅保存在本机应用私有目录。
- **聚合下载记录**：本地最多保留 500 条历史，同一推文的多条媒体自动聚合成横向卡片。

## 界面预览

<div align="center">
  <img src="images/video.webp" alt="视频多分辨率下载" width="32%">
  <img src="images/gif.webp" alt="GIF 下载" width="32%">
  <img src="images/images_stitch.webp" alt="多图拼接下载" width="32%">
</div>

## 系统要求

- Android 13+，仅支持 ARM64 架构。
- 仅申请网络权限，通过系统媒体库直接写入 `Movies/XDownloader` 和 `Pictures/XDownloader`，无需存储权限。

## 从源码构建

构建需要 JDK 25、Android SDK 37.2、Gradle Wrapper。

```bash
./gradlew :app:assembleStandardDebug
./gradlew :app:assembleStandardRelease
```

Release 构建启用 R8 代码和资源压缩并保留 `-dontobfuscate`，本地签名读取未跟踪的 `store.properties`。

## 免责声明

本工具仅用于个人归档你有权访问和保存的媒体内容，请遵守原作者版权和平台服务条款。登录凭证仅保存于本机私有存储。

## 许可证和版权声明

- **源代码**：采用 [Apache License 2.0](../LICENSE) 开源，另见 [NOTICE](../NOTICE)。
- **依赖**：[Miuix](https://github.com/compose-miuix-ui/miuix)、[OkHttp](https://github.com/square/okhttp)、Kotlin 和 AndroidX / Jetpack Compose，均采用 Apache License 2.0。
- **协议参考**：推文 GraphQL 和 Syndication 提取逻辑参考自 [yt-dlp](https://github.com/yt-dlp/yt-dlp)，应用本身不包含 Python 或 yt-dlp 运行时。
- **应用图标**：`paw-print_16862741`，由 Magnific 设计，不包含在 Apache 2.0 许可范围内，详见 [ASSETS_LICENSE.md](../ASSETS_LICENSE.md)。
- **示例截图**：调试演示模式和 README 预览图中的小熊猫图片来自 [Pexels](https://www.pexels.com/@flickr/) 无版权摄影作品，仅存放于调试目录和文档目录。
