# Absolution Suite

A multi-app Android repository for **Absolution**, a personal memory and entertainment app, **MAGIN X**, an AI agent and pocket Linux workstation, and **MAGIN CUT**, a native video editor in early development.

## The apps

| App | Module | Status | Purpose |
| --- | --- | --- | --- |
| **Absolution** | `:app` | Released | AI-assisted memory vault, media, YouTube picture-in-picture and GamePix arcade. |
| **MAGIN X** | `:maginx` | Released | Multi-provider AI assistant, tools, Termux terminal and wireless ADB phone control. |
| **MAGIN CUT** | `:magincut` | Early foundation; not released | Native Android video editor with clip editing and preview-only animated titles in development. |

**ABSOLUTION Admin** (`:admin`) is a separate owner-console companion, not the third app.

## Absolution

A dark, Neon Anime-themed memory vault built with Jetpack Compose and Material 3. It combines personal memories and AI with video and games:

- **Memory and AI:** Firebase Firestore, Google Sign-In and Firebase AI Logic, with Supabase storage.
- **YouTube mini-player:** drag and resize the floating player, or use Android picture-in-picture outside the app.
- **GamePix arcade:** browse a catalog of 16,000+ HTML5 games with category filters, a cached first page and a full-screen WebView player. Catalog data is loaded from the [GamePix feed](https://feeds.gamepix.com/v2/json?order=quality&page=1&pagination=96&sid=1).

## MAGIN X

An Android AI agent and Termux-based Linux workstation:

- Multi-provider AI chat, personas and tool integrations.
- A graphical PTY terminal with OLED themes, a plugin hub and a Termux bridge.
- Phone automation using Termux and Android wireless debugging.

## MAGIN CUT — in development

MAGIN CUT is a separate native Kotlin/Compose Android app, aiming for a professional multitrack editing experience and eventually AI-assisted editing inspired by [this reel](https://www.instagram.com/reel/DfaKC58sBsb/). The current slice contains Room-backed projects (create, open, rename, delete), SAF video import, selected-clip Media3 preview, undo/redo with per-project snapshots, a pinch-zoomable multitrack timeline (time ruler, video/audio/text tracks, moving playhead, tap-to-seek, deep-linked title editing) with a custom launcher icon, and clip tools: playhead split, one-second trim, delete left/right of the playhead, duplicate, move, delete, speed (0.25x to 4x), volume and mute, 90/180/270 rotation, and five color filters. Text layers cover twelve motion presets (rise, pop, fade, typewriter, slide, bounce, zoom, wave, glitch, roll, tracking), top/center/bottom placement, color, pill or box background, size, outline, letter tracking, and clip-relative start/duration. Preview and export share the same effects pipeline: the single-clip MP4 exporter burns in titles and applies speed, volume, rotation and filters. The debug build, unit tests, and launch and storage checks pass in CI on an API 29 emulator. Media import, playback and titles are not yet verified on physical devices.

**Not yet implemented:** multitrack compositing, full timeline playback, multi-clip timeline export (export renders the selected clip and its source audio), audio mixing, font selection, transitions, editable keyframes and AI editing. An early test APK is available as a prerelease; it is not part of the production release workflow. See the [engineering plan](docs/MAGIN_CUT_PLAN.md) for milestones and limitations.

Build the foundation with `gradle :magincut:testDebugUnitTest :magincut:assembleDebug` using the repository's Android SDK and Gradle setup. Use test media and keep the originals; this is not production-ready software.

## Downloads and builds

Download released APKs from [GitHub Releases](https://github.com/Divinemaginmc/Absolution-/releases) or the [app website](https://absolution-app.vercel.app). See each release for its available APKs and checksums.

[The GitHub Actions workflow](.github/workflows/build-apk.yml) runs on pushes to `main` or `master`, or manually through **Actions → Build & Release Absolute Magin APK → Run workflow**. It uses JDK 21 and Gradle 9.3.1 to test and build the apps, signs and aligns APKs, publishes releases and updates the website catalog. The MAGIN X and Admin build steps are separate and do not block the main Absolution build if they fail.

For Google Sign-In, Firestore and Gemini functionality in a GitHub build, configure the `GOOGLE_SERVICES_JSON` Actions secret when the credential file is not present. Signing depends on the workflow's configured keystore or secrets; check the workflow before changing signing configuration. If release publishing encounters a permissions error, check **Settings → Actions → General → Workflow permissions**.

## More documentation

- [MAGIN X engine](docs/MAGINX_ENGINE.md) · [apps](docs/MAGINX_APPS.md) · [integrations](docs/MAGINX_INTEGRATIONS.md)
- [Website and publishing](site/README.md)
