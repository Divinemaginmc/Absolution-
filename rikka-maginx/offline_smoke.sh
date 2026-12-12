#!/usr/bin/env bash
# Executed as a single script by android-emulator-runner. Its `script` input
# runs each line in a separate shell, so state must be kept in this file.
set -euo pipefail
stage=initializing
diagnose() {
    echo "::error title=Offline launch failed::Failed during ${stage}"
    if [[ "$stage" == launch || "$stage" == wait-* || "$stage" == check-process ]]; then
        logs=$(adb logcat -d -t 800 -s AndroidRuntime:E CrashHandler:E RikkaHubApp:E ActivityManager:I ActivityTaskManager:I System.err:W 2>&1 | tail -c 5000 || true)
        printf '::error title=Emulator diagnostics::%s\n' "$(printf '%s' "$logs" | tr '\n' ' ' | sed 's/%/%25/g' | cut -c1-4500)"
    fi
}
trap diagnose EXIT
stage=disable-wifi
adb shell svc wifi disable
stage=disable-data
adb shell svc data disable
stage=locate-apk
apk=$(find "$RUNNER_TEMP/maginx-next/app/build/outputs/apk/github/debug" -name '*universal*.apk' -print -quit)
test -n "$apk"
stage=install
adb install "$apk"
stage=launch
if ! launch=$(adb shell am start -W -n com.absolute.maginx.next.debug/me.rerere.rikkahub.RouteActivity 2>&1); then
    printf '::error title=Activity launch command failed::%s\n' "$(printf '%s' "$launch" | tr '\n' ' ' | cut -c1-1800)"
    exit 1
fi
printf '%s\n' "$launch"
if printf '%s\n' "$launch" | grep -E '(^Error|^Exception|Status: error)'; then
    printf '::error title=Activity did not launch::%s\n' "$(printf '%s' "$launch" | tr '\n' ' ' | cut -c1-1800)"
    exit 1
fi
if printf '%s\n' "$launch" | grep -q 'Status: timeout'; then
    # Android's start -W has a short first-draw timeout. Do not accept a timeout
    # as a pass: wait for UI idleness, then require the SAME living process and
    # the app's activity to be resumed. A crash/restart cannot pass this check.
    stage=wait-initial-process
    before=$(adb shell pidof com.absolute.maginx.next.debug | tr -d '\r')
    test -n "$before"
    stage=wait-ui-idle
    timeout 60 adb shell uiautomator dump /sdcard/maginx-next-window.xml
    stage=wait-ui-package
    adb shell cat /sdcard/maginx-next-window.xml | grep -qF 'package="com.absolute.maginx.next.debug"'
    stage=wait-same-process
    after=$(adb shell pidof com.absolute.maginx.next.debug | tr -d '\r')
    test "$before" = "$after"
    stage=wait-resumed-activity
    adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | grep -F 'com.absolute.maginx.next.debug/'
fi
stage=check-process
adb shell pidof com.absolute.maginx.next.debug
trap - EXIT
