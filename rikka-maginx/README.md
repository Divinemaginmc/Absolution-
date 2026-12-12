# MAGIN X Next — experimental Rikka-based foundation

This is a separate experimental app, **not an upgrade or replacement** for the existing `maginx/` app. It is an initial foundation, not the completed redesign. The Instagram connector, current MAGIN X plugins, cloud/account integrations and chat history have **not** been ported. Do not use it with real accounts until security, privacy, licensing and signing reviews are complete.

## Source and preparation

The base is [Divinemaginmc/MaginX](https://github.com/Divinemaginmc/MaginX/tree/f518b50bcc443c346606f48e82e9b49257e37f74) at `f518b50bcc443c346606f48e82e9b49257e37f74`, a RikkaHub-based experiment. The exact compressed source is verified with SHA-256 by `prepare.sh`. We keep the small, reviewable patch here rather than duplicate 66 MB of upstream source, binary libraries, generated profiles and test fixtures in this repository. Reconstruct it in a **new** directory:

```bash
./rikka-maginx/prepare.sh /tmp/maginx-next-source
# Optional: provide a previously downloaded matching archive as the second argument.
```

The patch gives the experiment a separate `com.absolute.maginx.next` application ID (`.debug` is added by the debug build), a new vector launcher, fresh neutral/blue default colors, a smoked-glass-inspired new-chat welcome with draft-safe starters, layered glass-style composer and navigation capsules, spring press feedback, a MAGIN X chat heading and a more legible model label. The original Compose treatment uses layered gradients rather than the reference site’s SDF liquid-morph engine; it adapts to light and dark themes and retains the existing optional blur setting. User-selectable themes remain available. Preview manifest flags disable Firebase analytics and crash collection, but other network integrations remain unaudited. Rikka's update checker is disabled because an upstream APK is not an update for this app. The base retains many Rikka-specific screens, assets, optional Linux/workspace functionality and external integrations; this first patch does **not** claim to remove or audit all of them. The Instagram feature, when ported, must not require Linux or Termux.

The Rikka base has `minSdk=26`, unlike the existing app's 24. App IDs, signatures, storage, Google configuration and data are separate; do not uninstall an existing app or promise migration. The GitHub workflow uses placeholder Firebase configuration solely for internal build testing; it is not a configured Google sign-in or a production identity. A debug APK may be uploaded as an explicitly labeled personal test preview; it is not a release.

## Attribution and release boundary

The experiment's MIT notice is preserved in `licenses/MAGINX-UPSTREAM-MIT.txt`; the [RikkaHub AGPL-3.0 license](https://github.com/rikkahub/rikkahub/blob/ef18caf8184f95c07b00e236a4f2dc374ec1b007/LICENSE) is preserved in `licenses/RIKKAHUB-AGPL-3.0.txt`. An MIT label in the experiment does **not** erase the underlying AGPL requirements. This directory's patch modifies the Rikka-based application. Do not redistribute the personal preview: provenance, full corresponding-source and dependency/asset/license notice review, plus privacy and signing review remain incomplete. The `simple` extension notice and additional origin evidence are documented under `licenses/`. These files alone are not a complete compliance package; see `PHONE_APK_REVIEW.md`. InstaDM adds further obligations if later included; see `docs/INSTADM_LICENSE_REVIEW.md`.

## Build probe

`.github/workflows/rikka-maginx-foundation.yml` reconstructs the pinned source, installs the web UI dependencies needed by Gradle, builds and inspects a debug APK, launches the universal APK and runs the starter-card Android UI test on a network-disabled emulator, then uploads a personal preview if the checks pass. It is a build probe, not a release, security audit or real-device test.
