#!/usr/bin/env bash
# Runs after the separate offline launch check on the same network-disabled emulator.
set -euo pipefail
cd "$RUNNER_TEMP/maginx-next"
# The runner may use a different debug keystore from the build step. This is
# a disposable CI emulator only: clear the smoke app so Gradle can install
# its own app/test APK pair with matching signatures. Never do this on a phone.
adb uninstall com.absolute.maginx.next.debug
log="$RUNNER_TEMP/maginx-next-ui.log"
if ! ./gradlew :app:connectedGithubDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=me.rerere.rikkahub.ui.pages.chat.MaginWelcomeTest > "$log" 2>&1; then
    tail -100 "$log"
    section=$(awk '/FAILURE:|What went wrong:/{f=1} f' "$log" | head -c 3000 || true)
    echo "::error title=MAGIN X Next UI test failed::$(printf '%s' "$section" | tr '\n' '|')"
    exit 1
fi
tail -30 "$log"
if ! python3 "$GITHUB_WORKSPACE/rikka-maginx/check_android_test_results.py" app/build/outputs/androidTest-results; then
    summary=$(tail -60 "$log" | tr '\n' '|' | tail -c 4500 | sed 's/%/%25/g')
    echo "::error title=Android test Gradle output::$summary"
    exit 1
fi
