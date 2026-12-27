<div align="center">

# XDownloader

轻量级 Android X（Twitter）视频、GIF 与图片下载应用，无 Python / yt-dlp 运行时依赖。

<p>
  <img alt="Release" src="https://img.shields.io/github/v/release/ReRokutosei/XDownloader?style=for-the-badge" />
  <img alt="License" src="https://img.shields.io/badge/License-Apache%202.0-238636?style=for-the-badge&logo=apache&logoColor=white" />
  <img alt="Android 13+" src="https://img.shields.io/badge/Android-13%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" />
</p>

<p><strong><a href="README.md">English</a> | 简体中文</strong></p>

</div>

## 主要功能

- **纯 Kotlin 三级提取通道**：支持 `x.com`、`twitter.com`、`fxtwitter.com`、`vxtwitter.com`、`fixupx.com`、`fixvx.com`、`t.co` 短链及纯数字推文 ID，在 GraphQL、Syndication 与 FxTwitter 间自动回退。
- **系统分享直达**：注册 `ACTION_SEND` 接收器（`singleTask`），从分享菜单直接唤起并解析。
- **视频与 GIF 保存**：支持多档清晰度切换、下载前预览、单条或批量保存，并在落盘时自动修复 X 异常 MP4 `ctts` 标记以兼容系统播放器与相册索引。
- **多图无间隙横向拼接**：支持 `PNG` / `JPG` / `WebP` 输出、压缩质量逐格微调、最小/最大高度对齐，以及尺寸上限与可用内存校验。
- **内置全屏查看器**：`HorizontalPager` 滑动切换，超宽拼接图自动启用 `BitmapRegionDecoder` 分片解码；GIF 静音循环，视频带进度条与声音开关。
- **可选内置网页登录**：登录后仅将 `auth_token` 与 `ct0` 保存至应用私有 `SharedPreferences`，用于读取需登录态的帖子（不会上传至任何第三方）。
- **聚合下载记录**：本地最多保留 500 条历史，同一推文的多条媒体自动聚合成横向卡片。

## 界面预览

<div align="center">
  <img src="images/preview.webp" alt="XDownloader 界面" width="32%">
</div>

## 系统要求

- Android 13 及以上（`minSdk = 33`，`targetSdk = 37`，仅 `arm64-v8a`）
- 仅申请 `INTERNET` 权限（通过 `MediaStore` 写入 `Movies/XDownloader` 与 `Pictures/XDownloader`，无需存储权限）

## 构建

需要 Android SDK 37.2 与 JDK 25，依赖从 Maven Central 解析（`top.yukonga.miuix.kmp:*:0.9.5-rc06`）。

开源 CI（`.github/workflows/`）仅构建并发布 `standard` 普通版：

```bash
./gradlew :app:assembleStandardDebug
./gradlew :app:assembleStandardRelease
```

Release 构建启用 R8 代码与资源压缩并保留 `-dontobfuscate`；本地签名配置读取被忽略的 `store.properties`，tag 推送时由 GitHub Actions Secrets 完成签名发布。完整版本变动见 GitHub Releases。

## 免责声明

本工具仅用于个人归档你有权访问与保存的媒体内容，请遵守原作者版权与平台服务条款。登录凭证仅保存在设备本地私有存储中，不会收集或上传。

## 许可证与致谢

- 源代码：**Apache License 2.0**（见 [LICENSE](../LICENSE) 与 [NOTICE](../NOTICE)）。
- 协议解析参考：`XExtractor.kt` 中的 GraphQL query ID 与 Syndication token 计算参考自 [yt-dlp](https://github.com/yt-dlp/yt-dlp)（Unlicense / Public Domain），应用本身不包含 Python 或 yt-dlp 运行时。
- 应用图标（`paw-print_16862741`，**Designed by Magnific**）：**不包含**在 Apache-2.0 许可证范围内，详见 [ASSETS_LICENSE.md](../ASSETS_LICENSE.md)。
