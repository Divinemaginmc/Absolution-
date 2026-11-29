# Absolution

A native YouTube-inspired dark memory vault built with Jetpack Compose, Material 3, Firebase Firestore, Google Sign-In, and Firebase AI Logic, plus an Arcade of curated, WebView-compatible HTML5 games.

## Arcade

The Arcade (`ui/components/ArcadeDialog.kt`, data in `data/ArcadeCatalog.kt`) shows curated HTML5 games
(Famobi + open-source classics). The list is loaded from the Supabase **`games`** table, so you can add
games without rebuilding the APK. The last synced list and a built-in list of 10 games are used
instantly when offline.

### Add a game (no rebuild needed)

Supabase dashboard → **Table Editor → `games`** → **Insert row**:

| column | example | notes |
| --- | --- | --- |
| `title` | `Om Nom Run` | required |
| `category` | `Action` | shown as a filter chip |
| `url` | `https://play.famobi.com/om-nom-run` | required, https |
| `thumbnail_url` | `https://…/teaser.jpg` | or `bundled:thumb_astray` / `bundled:thumb_tower_stack` |
| `description` | short blurb | optional |
| `embed_mode` | `auto` | `auto`/`direct` = load like Chrome (fastest, default), `iframe` = full-screen iframe |
| `sort_order` | `110` | lower numbers appear first |
| `is_active` | `true` | untick to hide a game |

Then tap the refresh button in the Arcade header (or reopen the Arcade).

### Player

By default (`embed_mode = auto`) a game's URL is loaded straight into the WebView, the same way Chrome
opens it, using the WebView's real Chrome version as the user agent, so games start as fast as in Chrome.
Set `embed_mode = iframe` to host a game inside a full-screen `<iframe>` with **no `sandbox` attribute**
(`w-screen h-screen` container, `w-full h-full border-0` iframe); if the site refuses to be framed the player
switches to direct loading automatically.

While a game loads you see a cover card with its thumbnail, a progress bar and percentage, plus a thin
progress bar along the top. The cover disappears as soon as the game draws its first frame. The top-left
buttons are **Exit Game** and **Play Fullscreen in New Tab** (opens the game in the phone's browser).

The Supabase URL and publishable key live in `.env.example` (`SUPABASE_URL`, `SUPABASE_ANON_KEY`).
The table is read-only for the app via Row Level Security; never put the service_role/secret key in the app.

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
