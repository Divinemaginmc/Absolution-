# MAGIN X Next phone APK: readiness review

**Status: not cleared for distribution.** This is an engineering inventory, not legal advice. The user requested a separate phone APK; the old MAGIN X is not to be overwritten or uninstalled.

## Established

- The build is based on `Divinemaginmc/MaginX` `f518b50bcc443c346606f48e82e9b49257e37f74`, itself containing RikkaHub code. Its top-level MIT notice does not remove the upstream AGPL obligations. Origin notices retained in `licenses/`.
- The pinned base includes native `libsimple.so` in arm64 and x86_64 form. Both Git blob IDs match RikkaHub commit `2b522f99090755f8d8ffd9a776e91157f7470867`, which states that it used `wangfenjin/simple` v0.6.1 with `SIMPLE_WITH_JIEBA=OFF`. The corresponding upstream license and source reference are retained under `licenses/`; independent reproducibility, any subcomponents, and full notices remain to be checked.
- The upstream used a floating `com.github.rikkahub:sqlite-android:-SNAPSHOT`. The experimental patch pins source commit `80cedc8888df2fe1d22d7f9bf8d9287f621624be`; a successful new build and resolved-artifact verification are still required. This change does not prove all other dependencies are reproducible or licensed correctly.
- App ID is `com.absolute.maginx.next.debug` for the debug variant, distinct from the old app. Minimum Android version is 8.0 (API 26). CI uses dummy Firebase credentials, not functional Google sign-in.
- Source patch sets manifest flags to deactivate Firebase Analytics collection and disable Crashlytics collection; verify the merged manifest and runtime behavior for the actual APK. It does not prove all network or telemetry is disabled. The inherited app refreshes the models.dev catalog on start when network is available and includes numerous other provider, web, workspace and optional integrations that have not been fully reviewed.
- The earlier InstaDM work is **not** in this app. Instagram, current MAGIN X plugins/accounts, and user data migration have not been implemented here.

## Before sharing a phone APK

1. Confirm actual resolved Android and web dependencies, bundled native libraries, transitive notices/license texts and compatibility. Account for prebuilt libraries and assets and make exact corresponding source and build/control scripts available to recipients under applicable terms. A pin alone or the current small notices folder is not a completed source offer.
2. Verify exact APK contents, ABI, package/version, test signature and merged privacy settings; audit permissions, data flows, bundled assets and third-party links. A debug key is not a secure production signing key. Do not request uninstall or replacement of an existing app.
3. Test first launch, navigation and safe handling of secrets on a physical device only after the above review. Never claim live sign-in, Instagram messaging, cloud sync or migration works based on the offline emulator test.
