<div align="center">

# XDownloader

Lightweight Android X (Twitter) video, GIF, and image downloader with zero Python or yt-dlp runtime bloat.

<p>
  <img alt="Release" src="https://img.shields.io/github/v/release/ReRokutosei/XDownloader?style=for-the-badge" />
  <img alt="License" src="https://img.shields.io/badge/License-Apache%202.0-238636?style=for-the-badge&logo=apache&logoColor=white" />
  <img alt="Android 13+" src="https://img.shields.io/badge/Android-13%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" />
</p>

<p><strong>English | <a href="README_CN.md">简体中文</a></strong></p>

</div>

## Features

- **Pure Kotlin 3-Tier Extraction**: Supports `x.com`, `twitter.com`, `fxtwitter.com`, `vxtwitter.com`, `fixupx.com`, `fixvx.com`, `t.co` redirects, and numeric tweet IDs. Falls back automatically across GraphQL, Syndication, and FxTwitter.
- **Share Sheet Integration**: `ACTION_SEND` receiver (`singleTask`) lets you parse links directly from the system share menu.
- **Video & GIF Saving**: Multi-bitrate selection, pre-download thumbnails, single or batch download, and automatic MP4 `ctts` flag repair for smooth playback and gallery indexing.
- **Multi-Image Stitching**: Optional zero-gap horizontal stitching (`PNG`, `JPG`, `WebP`) with quality fine-tuning, min/max height alignment, and dimension/memory validation.
- **Built-In Fullscreen Viewer**: `HorizontalPager` with pinch-to-zoom, `BitmapRegionDecoder` tiling for ultra-wide stitched images, looping muted GIFs, and video playback controls.
- **Optional WebView Login**: Captures `auth_token` and `ct0` strictly into local private `SharedPreferences` for accessing restricted posts (never uploaded anywhere).
- **Grouped Download History**: Keeps up to 500 entries locally, grouping multi-media posts into swipeable cards.

## Screenshots

<div align="center">
  <img src="images/preview.webp" alt="XDownloader UI" width="32%">
</div>

## Requirements

- Android 13+ (`minSdk = 33`, `targetSdk = 37`, `arm64-v8a`)
- `INTERNET` permission only (writes directly to `Movies/XDownloader` and `Pictures/XDownloader` via `MediaStore`; no storage permission required)

## Build

Requires Android SDK 37.2 and JDK 25. Dependencies resolve from Maven Central (`top.yukonga.miuix.kmp:*:0.9.5-rc06`).

```bash
# Public open-source edition (CI default)
./gradlew :app:assembleStandardDebug
./gradlew :app:assembleStandardRelease
```

Release builds enable R8 code and resource shrinking with `-dontobfuscate`. Signing reads optional credentials from a gitignored `store.properties` file (or via GitHub Actions Secrets on tag pushes).

## Disclaimer

This tool is provided for personal archival of content you are authorized to access and save. Please respect creators' copyrights and platform terms of service. Credentials captured via WebView login remain strictly local on your device and are never transmitted to any third party.

## License

- Source code: [Apache License 2.0](../LICENSE) (see also [NOTICE](../NOTICE)).
- Protocol extraction references [yt-dlp](https://github.com/yt-dlp/yt-dlp) (`twitter.py`, Unlicense / Public Domain); no Python or yt-dlp runtime is bundled.
- App icon (`paw-print_16862741`, Designed by Magnific): **excluded** from the Apache-2.0 License; see [ASSETS_LICENSE.md](../ASSETS_LICENSE.md).
