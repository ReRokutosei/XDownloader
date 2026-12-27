# XDownloader (`app.local.xdownloader`) — AI Agent Guide

## Overview
Lightweight personal Android X (Twitter) video, GIF & image downloader built with Kotlin + Jetpack Compose + OkHttp + Maven Central Miuix (`top.yukonga.miuix.kmp:*`, `0.9.5-rc06`). Zero Python/yt-dlp runtime bloat. Supports optional horizontal 0-gap stitching (`PNG` / `JPG` / `WebP`) for multi-image gallery posts.

- **Package / Application ID**: `app.local.xdownloader`
- **SDK & ABI**: `minSdk = 33`, `targetSdk = 37`, `compileSdk = 37.2`, `abiFilters = ["arm64-v8a"]`
- **Launch Mode**: `MainActivity` uses `singleTask` so `ACTION_SEND` share intents and launcher opens share one task/ViewModel
- **Permissions**: `INTERNET` only (writes directly to `Movies/XDownloader` via `MediaStore.Video.Media` and `Pictures/XDownloader` via `MediaStore.Images.Media`, no storage permission needed)
- **UI**: Miuix (`top.yukonga.miuix.kmp:*:0.9.5-rc06` from Maven Central, hardcoded `ColorSchemeMode.MonetSystem` + `keyColor = Color.Black` + `ThemePaletteStyle.Monochrome` following system dark mode, Edge-to-Edge)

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
# Public CI / open-source build (standard edition only)
./gradlew :app:assembleStandardDebug
./gradlew :app:assembleStandardRelease

# Local-only special edition (never built in CI)
./gradlew :app:assembleSpecialRelease
```

Release builds enable R8 code and resource shrinking with `-dontobfuscate`, reading optional signing config from gitignored `store.properties` (v2/v3 signing). CI workflows (`.github/workflows/verify.yml` and `release.yml`, JDK 25) build **only** the `standard` flavor.

## Licensing & Icons
- Source code: Apache License 2.0 (`LICENSE`, `NOTICE`)
- App icon (`paw-print_16862741`): excluded from Apache-2.0; Magnific Free License (`ASSETS_LICENSE.md`). Attribution stays clickable in the Info dialog without displaying raw URLs.

## Conventions
- Keep `minSdk = 33` / `targetSdk = 37`, `arm64-v8a` ABI filter, and Java 25 Gradle toolchain (`compileOptions` Java 21).
- Use `secondaryVariant` / `onSecondaryVariant` (not `secondaryContainer` / `onSecondaryContainer`) for interactive custom pills and icons.
- Keep `MAX_HISTORY = 500` consistent across `MediaDownloader` and `XDownloaderViewModel`; serialize history off the main thread.
- Flavors live under `dimension = "edition"`: `standard` (empty `INFO_NOTE`, public CI default) and `special` (`INFO_NOTE = "This build is just for my friend"`, local-only).
- Never log or commit user X cookies (`auth_token`, `ct0`), `release.jks`, `store.properties`, or `keystore.properties`.
- If X rotates the GraphQL `TweetResultByRestId` query hash, sync `GRAPHQL_ENDPOINT` and `features` in `XExtractor.kt` from `../yt-dlp/yt_dlp/extractor/twitter.py`.
