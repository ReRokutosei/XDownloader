<div align="center">

# XDownloader

Lightweight Android X/Twitter video, GIF, and image downloader with no Python or yt-dlp runtime.

<p>
  <img alt="Release" src="https://img.shields.io/github/v/release/ReRokutosei/XDownloader?style=for-the-badge" />
  <img alt="License" src="https://img.shields.io/badge/License-Apache%202.0-238636?style=for-the-badge&logo=apache&logoColor=white" />
  <img alt="Android 13+" src="https://img.shields.io/badge/Android-13%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" />
</p>

<p><strong>English | <a href="README_CN.md">简体中文</a></strong></p>

</div>

## Features

- **Pure Kotlin 3-Tier Extraction**: Handles X links, mirror domains, `t.co` short links, and numeric tweet IDs with automatic fallback across GraphQL, Syndication, and FxTwitter.
- **Share Sheet Integration**: Parse links directly from the Android share menu.
- **Video and GIF Saving**: Multi-bitrate selection, pre-download preview, and single or batch downloads.
- **Seamless Horizontal Image Stitching**: Exports PNG, JPEG, and WebP with adjustable quality and min or max height alignment.
- **Optional WebView Login**: Access restricted posts while keeping login credentials inside local app-private storage.
- **Grouped Download History**: Keeps up to 500 entries locally, grouping multi-media posts into swipeable cards.

## UI Preview

<div align="center">
  <img src="images/video_en.webp" alt="Video multi-resolution download" width="32%">
  <img src="images/gif_en.webp" alt="GIF download" width="32%">
  <img src="images/images_stitch_en.webp" alt="Multi-image stitch download" width="32%">
</div>

## Requirements

- Android 13+, ARM64 only.
- Requires network access only. Files are written directly to `Movies/XDownloader` and `Pictures/XDownloader` through MediaStore without storage permissions.

## Building from Source

Building requires JDK 25, Android SDK 37.2, and Gradle Wrapper.

```bash
./gradlew :app:assembleStandardDebug
./gradlew :app:assembleStandardRelease
```

Release builds enable R8 code and resource shrinking with `-dontobfuscate`, reading optional signing credentials from a gitignored `store.properties`.

## Disclaimer

This tool is intended for personal archival of media you are authorized to access and save. Respect creators' copyrights and platform terms of service. Login credentials remain in local app-private storage.

## License and Attributions

- **Source Code**: Licensed under [Apache License 2.0](../LICENSE). See [NOTICE](../NOTICE).
- **Dependencies**: [Miuix](https://github.com/compose-miuix-ui/miuix), [OkHttp](https://github.com/square/okhttp), Kotlin, and AndroidX / Jetpack Compose, all under Apache License 2.0.
- **Protocol Reference**: GraphQL and Syndication extraction logic references [yt-dlp](https://github.com/yt-dlp/yt-dlp); no Python or yt-dlp runtime is bundled.
- **Application Icon**: `paw-print_16862741`, designed by Magnific, excluded from the Apache 2.0 license. See [ASSETS_LICENSE.md](../ASSETS_LICENSE.md) for details.
- **Sample Screenshots**: Red panda images used in Debug Demo Mode and README previews are royalty-free photos from [Pexels](https://www.pexels.com/@flickr/), kept only under the debug and docs directories.
