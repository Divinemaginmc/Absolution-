#!/usr/bin/env bash
# Runs after the separate offline launch check on the same network-disabled emulator.
set -euo pipefail
cd "$RUNNER_TEMP/maginx-next"
log="$RUNNER_TEMP/maginx-next-ui.log"
if ! ./gradlew :app:connectedGithubDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=me.rerere.rikkahub.ui.pages.chat.MaginWelcomeTest > "$log" 2>&1; then
    tail -100 "$log"
    section=$(awk '/FAILURE:|What went wrong:/{f=1} f' "$log" | head -c 3000 || true)
    echo "::error title=MAGIN X Next UI test failed::$(printf '%s' "$section" | tr '\n' '|')"
    exit 1
fi
tail -30 "$log"
python3 "$GITHUB_WORKSPACE/rikka-maginx/check_android_test_results.py" app/build/outputs/androidTest-results
