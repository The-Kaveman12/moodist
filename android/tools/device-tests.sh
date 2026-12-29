#!/usr/bin/env bash
# Runs the on-device tests, then the measurements. Usage: tools/device-tests.sh <apk folder> <api level>
set -uo pipefail
APKS=$1
API=$2
APP=io.github.thekaveman12.moodist
mkdir -p results
adb install -r "$(find "$APKS" -name app-debug.apk)" >/dev/null
adb install -r "$(find "$APKS" -name app-debug-androidTest.apk)" >/dev/null
adb logcat -c
timeout 1200 adb shell am instrument -w -r $APP.test/androidx.test.runner.AndroidJUnitRunner > results/tests.txt 2>&1
grep -vE '^INSTRUMENTATION_STATUS: (id|class|current|numtests|test|stream)=' results/tests.txt | grep -vE 'STATUS_CODE: (0|1)$' | head -150
grep '^INSTRUMENTATION_STATUS: test=' results/tests.txt | sort -u
echo "tests took ${SECONDS}s"
adb logcat -d > results/logcat.txt
grep -E 'FATAL EXCEPTION|MoodistTest|ANR in' -A 25 results/logcat.txt | head -120
adb pull /sdcard/Android/data/$APP/files/screenshots results/screenshots >/dev/null 2>&1
if [ "$API" -ge 33 ] && grep -q '^INSTRUMENTATION_CODE: -1' results/tests.txt; then
  echo "=== measurements"
  adb shell input keyevent KEYCODE_HOME
  timeout 1200 bash "$(dirname "$0")/measure.sh" "$(find "$APKS" -name app-release.apk)" | tee results/measurements.txt
fi
grep -q '^OK (' results/tests.txt
