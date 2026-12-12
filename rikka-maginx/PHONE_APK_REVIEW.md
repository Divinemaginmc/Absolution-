# MAGIN X Next phone APK: readiness review

**Status: not cleared for general distribution.** An explicitly requested debug APK may be built for the project owner's personal testing; do not republish it. This is an engineering inventory, not legal advice. The user requested a separate phone APK; the old MAGIN X is not to be overwritten or uninstalled.

## Established

- The build is based on `Divinemaginmc/MaginX` `f518b50bcc443c346606f48e82e9b49257e37f74`, itself containing RikkaHub code. Its top-level MIT notice does not remove the upstream AGPL obligations. Origin notices retained in `licenses/`.
- The pinned base includes native `libsimple.so` in arm64 and x86_64 form. Both Git blob IDs match RikkaHub commit `2b522f99090755f8d8ffd9a776e91157f7470867`, which states that it used `wangfenjin/simple` v0.6.1 with `SIMPLE_WITH_JIEBA=OFF`. The corresponding upstream license and source reference are retained under `licenses/`; independent reproducibility, any subcomponents, and full notices remain to be checked.
- The upstream used a floating `com.github.rikkahub:sqlite-android:-SNAPSHOT`. The experimental patch pins source commit `80cedc8888df2fe1d22d7f9bf8d9287f621624be`; CI builds with this pin; full resolved-artifact verification remains required. This change does not prove all other dependencies are reproducible or licensed correctly.
- App ID is `com.absolute.maginx.next.debug` for the debug variant, distinct from the old app. Minimum Android version is 8.0 (API 26). CI uses dummy Firebase credentials, not functional Google sign-in.
- Source patch sets manifest flags to deactivate Firebase Analytics collection and disable Crashlytics collection; CI checks these values in the merged temporary APK manifest; runtime behavior still requires review. It does not prove all network or telemetry is disabled. The inherited app refreshes the models.dev catalog on start when network is available and includes numerous other provider, web, workspace and optional integrations that have not been fully reviewed.
- The earlier InstaDM work is **not** in this app. Instagram, current MAGIN X plugins/accounts, and user data migration have not been implemented here.

## Before sharing a phone APK

1. Confirm actual resolved Android and web dependencies, bundled native libraries, transitive notices/license texts and compatibility. Account for prebuilt libraries and assets and make exact corresponding source and build/control scripts available to recipients under applicable terms. A pin alone or the current small notices folder is not a completed source offer.
2. Verify exact APK contents, ABI, package/version, test signature and merged privacy settings; audit permissions, data flows, bundled assets and third-party links. A debug key is not a secure production signing key. Do not request uninstall or replacement of an existing app.
3. Test first launch, navigation and safe handling of secrets on a physical device only after the above review. Never claim live sign-in, Instagram messaging, cloud sync or migration works based on the offline emulator test.

## Latest CI review

[Run 48956896894](https://github.com/Divinemaginmc/Absolution-/actions/runs/48956896894) assembled and inspected a temporary universal debug APK, verified its signature, package, minSdk, version, manifest flags and arm64/x86_64 ELF libraries, then passed offline launch and the verified welcome-starter UI test on an emulator. This is not a physical-device, network or Instagram test. The APK was not uploaded.

The initial automated metadata scan reported roughly 500 Android coordinates, 73 with no license in cached POM metadata, and a web license group labeled Unknown. Its parser included at least one malformed Gradle constraint as a version, so the count is approximate, not a definitive bill of materials. POM license fields and pnpm metadata do not establish which files ship, source availability, license compatibility or complete notices. The parser now handles a common constraint format, but a full manual review remains open. APK ELF ABI checks are not byte-for-byte verification of the native library: Android build tools strip packaged binaries.

### Dependency follow-up

In the pinned web dependency tree, the `Unknown` group reported by pnpm was `khroma@2.1.0` (via streamdown and mermaid). Its npm package has no `license` field but includes an MIT license and copyright notice, retained as `licenses/KHROMA-2.1.0.txt`. This resolves the missing metadata observation for that package only, not whether it is in the shipped bundle or the adequacy of final notices.

[Run 48958412022](https://github.com/Divinemaginmc/Absolution-/actions/runs/48958412022) saved an inventory-only artifact and passed APK assembly and inspection, but **failed the emulator launch** while waiting for the app UI; its cause is not established. The prior [run 48958033349](https://github.com/Divinemaginmc/Absolution-/actions/runs/48958033349) passed the full offline test. The latest run's inventory reported 501 Gradle coordinates and 72 without license data in cached POMs. The report is a preliminary graph including constraints and does not establish actual bundled contents or legal status. No APK was uploaded.
