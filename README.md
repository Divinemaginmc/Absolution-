# Recall

A calm, AI-powered smart memory, reminder, and auto-organizing task companion built with Jetpack Compose, Material 3, Firebase Firestore, Google Sign-In, and Firebase AI Logic (`gemini-3.8-flash`).

## Building an Installable APK on GitHub

This repository includes `.github/workflows/build-apk.yml`, which automatically runs on every push to `main` (or via **Actions -> Build & Release Recall APK -> Run workflow**):

1. Decodes `debug.keystore.base64` into `debug.keystore` so the APK is signed with the SHA-1/SHA-256 registered in Firebase.
2. Runs `:app:testDebugUnitTest` and `:app:assembleDebug` using Gradle `9.3.1` and JDK `21`.
3. Verifies the APK signature with `apksigner`.
4. Publishes the raw, ready-to-install `.apk` directly under **Releases** (avoiding GitHub Actions' `artifact.zip` wrapper).

### How to Install on Android
1. Push this project to your GitHub repository (e.g., `jevibeapexer/Manux`).
2. Wait for the **Build & Release Recall APK** workflow under the **Actions** tab to finish with a green checkmark.
3. Open your repository's **Releases** page and download `Recall-build-<N>.apk` directly onto your Android device to install.

> **Note:**
> - If the release step reports a permission error, enable **Settings -> Actions -> General -> Workflow permissions -> Read and write permissions** in your GitHub repository.
> - Because AI Studio omits credential files (`app/google-services.json` and `debug.keystore.base64`) when pushing to GitHub, add `GOOGLE_SERVICES_JSON` (and optionally `DEBUG_KEYSTORE_BASE64`) under **Settings -> Secrets and variables -> Actions** if you want full Google Sign-In, Firestore, and Gemini AI active in the GitHub-built APK.
