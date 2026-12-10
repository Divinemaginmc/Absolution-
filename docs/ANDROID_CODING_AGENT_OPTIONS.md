# Android coding-agent environments: initial assessment

This is research, not an implementation decision. MAGIN X keeps its existing external Termux integration. The user has declined an embedded Debian/Linux runtime; do not install or embed one on this basis.

## Native Termux

Termux already runs on Android's Linux kernel, with Android's Bionic C library and packages adapted for its environment. It is not equivalent to desktop Ubuntu. Native Termux avoids a PRoot translation layer, but some Linux binaries need a different libc, architecture, shell environment or features that Android restricts. Existing MAGIN X/Termux command execution, process lifetime, output handling and permissions need real-device testing. [Termux execution environment](https://github.com/termux/termux-packages/wiki/Termux-execution-environment)

## Linux userland under PRoot (optional, user-controlled)

A distribution in PRoot can provide more familiar Linux packages and glibc userland on top of Termux and the same Android kernel. It does not become a full VM, grant actual root privileges, bypass Android sandbox/SELinux, or guarantee Docker, systemd, every executable or device access. PRoot can add overhead and compatibility problems, especially for filesystem-heavy workloads. Do not install, integrate or migrate the user's environment without a separate explicit decision. [PRoot-Distro](https://github.com/termux/proot-distro)

## Remote Linux agent

A separate Linux host or service can run an agent and browser tests without needing to run that workload on the phone. It introduces provider costs, network dependency, credential management and privacy concerns. Sandboxing, explicit file scopes, command approvals and a reviewable audit trail are necessary; model choice alone does not create safe agent execution. No remote service is connected by this document.

## Wireless debugging / ADB

Android 11+ supports pairing an ADB client over Wi-Fi via Developer Options. ADB is a device-control/debugging channel, not a Linux runtime or a coding model. Its shell privileges are distinct from root and from an app's sandbox. Pair only with a trusted client and network, keep Android updated, disable debugging when not in use, and forget unused paired clients. Never collect pairing codes in MAGIN X chat or silently pair or run commands. Same-device client feasibility, Android version, app-specific permissions and behavior vary and must be tested rather than assumed. [Android developer ADB guide](https://developer.android.com/tools/adb)

## Evaluation before choosing a stronger agent

Compare candidates against a repeatable website task suite: preserve intent; produce a complete single HTML file; perform safe, scoped edits; run available tests; correctly report what was and wasn't tested; maintain progress on interruptions; and disclose model, usage/cost and data destination. Measure with the same prompts and environment, and include phone constraints. Ask approval for commands, external access, destructive changes and publishing. Never overwrite protected PSYCHOROAST prompt constants or silently alter Termux settings. No model, agent or runtime promises infinite capability.

## Could Termux be bundled inside MAGIN X like LeviLauncher?

Potentially yes, but distinguish three cases: (1) a terminal widget, (2) a small set of bundled command-line tools, and (3) a complete updatable Termux-compatible package environment. The first two are much smaller than the third. Termux's own documentation says a fork with a new application ID needs its own bootstrap and packages built for the new `$PREFIX`; different signing keys and app sandboxes mean it cannot just reuse the existing Termux app's private files or plugins. Relevant components have different licenses; review each component and package before distribution. [Termux repository](https://github.com/termux/termux-app)

MAGIN X currently targets API 36. Android documents that apps targeting API 29+ cannot directly execute arbitrary files from their writable app home. Some fixed binaries can be packaged as native libraries, but a full independently updating package manager has additional execution, package-format, security, distribution-policy and lifecycle challenges. Do not reduce the target SDK, bypass device protections, or claim full package support without testing. [Android target-29 behavior](https://developer.android.com/about/versions/10/behavior-changes-10)

The previously inspected LeviLauncher source imports Minecraft APKs and prepares game-specific native libraries, including `libminecraftpe.so`; that is a specialized host, not demonstrated generic Termux execution. It is a useful architectural reference, not proof that arbitrary apps or Termux can run unchanged inside another app. [LeviLauncher repository](https://github.com/LiteLDev/LeviLaunchroid)

A sensible, opt-in feasibility prototype would first run a single harmless, statically packaged Android-native command, collect output and exit status, and test ARM64 plus lifecycle and Android version behavior. Only later evaluate package distribution, licensing, app size, upgrades and security. Keep the user's existing Termux connection and data independent; no migration or uninstall. Wireless ADB is a separate optional debugging mechanism and does not remove these restrictions. This is a proposal, not implemented or device-tested.
