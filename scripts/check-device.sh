#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
package=me.baumian.stickler.checks
runner=$package.test/androidx.test.runner.AndroidJUnitRunner
if adb shell pm list packages "$package" | grep -q "^package:$package"; then
    echo "The isolated test package is already installed. Use a clean test target." >&2
    exit 1
fi
if [[ "${1:-}" == "--ui" ]]; then
    ./gradlew -PisolatedChecks -PfixtureSender assembleDebug assembleDebugAndroidTest
else
    ./gradlew -PisolatedChecks assembleDebug assembleDebugAndroidTest
fi
adb install -t app/build/outputs/apk/debug/app-debug.apk
trap 'adb uninstall "$package.test" >/dev/null || true; adb uninstall "$package" >/dev/null || true' EXIT
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
run_tests() {
    local results
    results=$(adb shell am instrument -w "$@" "$runner")
    echo "$results"
    grep -Eq '^OK \([1-9][0-9]* tests?\)' <<<"$results"
}
run_tests
run_tests -e class me.baumian.stickler.FoundationTest#restart -e phase seed
adb shell am force-stop "$package"
adb shell run-as "$package" rm -rf cache
run_tests -e class me.baumian.stickler.FoundationTest#restart -e phase verify
