# Absolution

A native YouTube-inspired dark memory vault built with Jetpack Compose, Material 3, Firebase Firestore, Google Sign-In, and Firebase AI Logic, plus an online HTML5 Arcade powered by the [GamePix](https://www.gamepix.com/) JSON feed.

## Arcade

The Arcade (`ui/components/ArcadeDialog.kt`) loads games from the GamePix v2 feed
(`https://feeds.gamepix.com/v2/json?order=quality&page=1&pagination=96&sid=1`, see `data/GamePixFeed.kt`):

- Games are read from `data.items` (`id`, `title`, `description`, `category`, `banner_image`, `image`, `url`).
- Cards use `banner_image` as the thumbnail and fall back to `image`.
- **Load More Games** follows `data.next_url` page by page through the full catalogue.
- Tapping a card opens the game's `url` in a fullscreen iframe player with a top-left **Exit Game** button.

## Building an Installable APK on GitHub

This repository includes `.github/workflows/build-apk.yml`, which automatically runs on every push to `main` (or via **Actions -> Build & Release Absolute Magin APK -> Run workflow**):

1. Decodes `debug.keystore.base64` (or `DEBUG_KEYSTORE_BASE64` secret) into `debug.keystore` so the APK is signed properly.
2. Runs `:app:testDebugUnitTest` and `:app:assembleDebug` using Gradle `9.3.1` and JDK `21`.
3. Aligns to 16KB pages and signs with `apksigner` (v1 + v2 + v3).
4. Publishes the ready-to-install `.apk` directly under **Releases** (avoiding GitHub Actions' `artifact.zip` wrapper).

### How to Install on Android
1. Push this project to your GitHub repository (e.g., `jevibeapexer/Manux`).
2. Wait for the **Build & Release Absolute Magin APK** workflow under the **Actions** tab to finish with a green checkmark.
3. Open your repository's **Releases** page and download `Absolution-build-<N>.apk` directly onto your Android device to install.

> **Note:**
> - If the release step reports a permission error, enable **Settings -> Actions -> General -> Workflow permissions -> Read and write permissions** in your GitHub repository.
> - Because AI Studio omits credential files (`app/google-services.json` and `debug.keystore.base64`) when pushing to GitHub, add `GOOGLE_SERVICES_JSON` (and optionally `DEBUG_KEYSTORE_BASE64`) under **Settings -> Secrets and variables -> Actions** if you want full Google Sign-In, Firestore, and Gemini AI active in the GitHub-built APK.
