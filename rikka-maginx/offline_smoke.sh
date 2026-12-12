#!/usr/bin/env bash
# Executed as a single script by android-emulator-runner. Its `script` input
# runs each line in a separate shell, so state must be kept in this file.
set -euo pipefail
stage=initializing
trap 'echo "::error title=Offline launch failed::Failed during ${stage}"' EXIT
stage=disable-wifi
adb shell svc wifi disable
stage=disable-data
adb shell svc data disable
stage=locate-apk
apk=$(find "$RUNNER_TEMP/maginx-next/app/build/outputs/apk/github/debug" -name '*x86_64*.apk' -print -quit)
test -n "$apk"
stage=install
adb install "$apk"
stage=launch
launch=$(adb shell am start -W -n com.absolute.maginx.next.debug/me.rerere.rikkahub.RouteActivity)
printf '%s\n' "$launch"
if printf '%s\n' "$launch" | grep -E '(^Error|^Exception|Status: (error|timeout))'; then exit 1; fi
stage=check-process
adb shell pidof com.absolute.maginx.next.debug
trap - EXIT
