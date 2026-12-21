# XDownloader (`app.local.xdownloader`) — AI Agent Guide

## Overview
Lightweight personal Android X (Twitter) video, GIF & image downloader built with Kotlin + Jetpack Compose + OkHttp + local Miuix (`../miuix`). Zero Python/yt-dlp runtime bloat. Supports optional horizontal 0-gap stitching (`PNG` / `JPG` / `WebP`) for multi-image gallery posts.

- **Package / Application ID**: `app.local.xdownloader`
- **SDK & ABI**: `minSdk = 33`, `targetSdk = 37`, `compileSdk = 37.2`, `abiFilters = ["arm64-v8a"]`
- **Launch Mode**: `MainActivity` uses `singleTask` so `ACTION_SEND` share intents and launcher opens share one task/ViewModel
- **Permissions**: `INTERNET` only (writes directly to `Movies/XDownloader` via `MediaStore.Video.Media` and `Pictures/XDownloader` via `MediaStore.Images.Media`, no storage permission needed)
- **UI**: Miuix (`includeBuild("../miuix")` in `settings.gradle.kts`, hardcoded `ColorSchemeMode.MonetSystem` + `keyColor = Color.Black` + `ThemePaletteStyle.Monochrome` following system dark mode, Edge-to-Edge)

## Directory Layout
```text
app/src/main/kotlin/app/local/xdownloader/
├── MainActivity.kt                     # Edge-to-edge host, monochrome system theme, singleTask ACTION_SEND receiver
├── data/
│   ├── XExtractor.kt                   # 3-tier pure-Kotlin extractor (GraphQL / Syndication / FxTwitter) with thumbnails & avatars
│   ├── ImageStitcher.kt                # Sequential decode/draw horizontal 0-gap stitcher with format & memory checks
│   ├── MediaDownloader.kt              # OkHttp streaming download to MediaStore/cache + SharedPreferences prefs/history(500)/cookie
│   ├── MediaPreviewLoader.kt           # Thumbnails, full images, remote previews & avatar disk/memory LruCache
│   └── Mp4CttsFixer.kt                 # Repairs malformed Twitter-vork `ctts` box flags (0x00000001 -> 0x00000000)
├── viewmodel/XDownloaderViewModel.kt   # Parsing, tweetId-scoped download progress, batch download, stitch, cookie & async history state
└── ui/
    ├── XDownloaderApp.kt               # Compact top UI, unified pre-download preview cards, grouped 3:4 history cards & dialogs
    ├── MediaViewerOverlay.kt           # Built-in fullscreen HorizontalPager viewer (BitmapRegionDecoder + TextureView/MediaPlayer)
    └── XLoginScreen.kt                 # Built-in WebView login to x.com with automatic auth_token + ct0 capture
```

## Extraction Architecture (`XExtractor.kt`)
- Supports `x.com`, `twitter.com`, `fxtwitter.com`, `vxtwitter.com`, `fixupx.com`, `fixvx.com`, numeric tweet IDs, and `t.co` redirect resolution.
- When Cookie (`auth_token` + `ct0`) is configured: `X GraphQL -> X Syndication -> FxTwitter`.
- Without Cookie: `X Syndication -> FxTwitter -> X GraphQL (guest token)`.
- GraphQL query ID & Syndication token formula track `../yt-dlp/yt_dlp/extractor/twitter.py`.

## Build & Verification
```bash
./gradlew :app:assembleStandardRelease :app:assembleSpecialRelease
# Outputs:
#   app/build/outputs/apk/standard/release/app-standard-release.apk
#   app/build/outputs/apk/special/release/app-special-release.apk
```

## Conventions
- Keep `minSdk = 33` / `targetSdk = 37`, `arm64-v8a` ABI filter, and Java 25 Gradle toolchain (`compileOptions` Java 21) aligned with `../miuix`.
- Use `secondaryVariant` / `onSecondaryVariant` (not `secondaryContainer` / `onSecondaryContainer`) for interactive custom pills and icons.
- Keep `MAX_HISTORY = 500` consistent across `MediaDownloader` and `XDownloaderViewModel`; serialize history off the main thread.
- Flavors live under `dimension = "edition"`: `standard` (empty `INFO_NOTE`) and `special` (`INFO_NOTE = "This build is just for my friend"`).
- Never log or commit user X cookies (`auth_token`, `ct0`).
- If X rotates the GraphQL `TweetResultByRestId` query hash, sync `GRAPHQL_ENDPOINT` and `features` in `XExtractor.kt` from `../yt-dlp/yt_dlp/extractor/twitter.py`.
