# License evidence for the experimental Rikka-based build

These are evidence and preserved upstream texts, **not** a complete license or source package for an APK.

- `RIKKAHUB-AGPL-3.0.txt`: RikkaHub AGPL-3.0 text at commit `ef18caf8184f95c07b00e236a4f2dc374ec1b007`. RikkaHub is an upstream of the pinned experiment.
- `MAGINX-UPSTREAM-MIT.txt`: MIT notice from `Divinemaginmc/MaginX` commit `f518b50bcc443c346606f48e82e9b49257e37f74`; it does not replace the terms for the RikkaHub material.
- `SIMPLE-0.6.1.txt`: the unmodified `LICENSE` from [wangfenjin/simple v0.6.1](https://github.com/wangfenjin/simple/tree/ea854b0a727e9f15f4878ad0ae9f1b738a92afe4), which offers MIT or GPL-3.0-or-later. RikkaHub's [binary update commit](https://github.com/rikkahub/rikkahub/commit/2b522f99090755f8d8ffd9a776e91157f7470867) says it built the simple extension from that release with `SIMPLE_WITH_JIEBA=OFF`, NDK 29.0.14206865, Android API 21, Release, static libc++ and a debug-path mapping. The two binary blob IDs match that RikkaHub commit. This is origin evidence, **not** independent proof of a reproducible binary or a complete transitive notice inventory.

The base also contains `terminal/LICENSE` and `material3/material-color-utilities/kotlin/LICENSE`, plus prebuilt native code, assets, JavaScript and Gradle dependencies that require review. The web UI is built from its own dependency graph. Verify actual resolved artifacts, applicable copyright and notice texts, complete corresponding source, and compatibility before sharing an APK. See `../PHONE_APK_REVIEW.md`.
