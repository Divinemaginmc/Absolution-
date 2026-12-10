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
