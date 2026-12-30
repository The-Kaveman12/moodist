#!/usr/bin/env bash
# Runs the on-device tests. Usage: tools/device-tests.sh <apk folder>
set -uo pipefail
APKS=$1
APP=io.github.thekaveman12.moodist
mkdir -p results
adb install -r "$(find "$APKS" -name app-debug.apk)" >/dev/null
adb install -r "$(find "$APKS" -name app-debug-androidTest.apk)" >/dev/null
adb logcat -c
# Written as it happens, so it survives the emulator dying part way through.
adb logcat > results/logcat.txt 2>&1 &
LOGCAT=$!
timeout 1200 adb shell am instrument -w -r $APP.test/androidx.test.runner.AndroidJUnitRunner > results/tests.txt 2>&1
grep -vE '^INSTRUMENTATION_STATUS: (id|class|current|numtests|test|stream)=' results/tests.txt | grep -vE 'STATUS_CODE: (0|1)$' | head -150
grep '^INSTRUMENTATION_STATUS: test=' results/tests.txt | sort -u
echo "tests took ${SECONDS}s"
# The last lines say which test was running if the run stopped early.
grep -E '^INSTRUMENTATION_STATUS: test=' results/tests.txt | tail -1
sleep 2
kill $LOGCAT 2>/dev/null
if ! timeout 30 adb shell true >/dev/null 2>&1; then
  echo "!!! the emulator is gone"
  grep -E 'TestRunner: (started|finished)' results/logcat.txt | tail -6
  grep MoodistTest results/logcat.txt | tail -5
  grep -E ' (E|F) |lowmemorykiller|lmkd|Watchdog|died|codec' results/logcat.txt | tail -80 | cut -c1-220
  exit 1
fi
grep -E 'FATAL EXCEPTION|MoodistTest|ANR in' -A 25 results/logcat.txt | head -120
adb pull /sdcard/Android/data/$APP/files/screenshots results/screenshots >/dev/null 2>&1
for n in help-menu-binaural help-panel-pomodoro; do # TEMPORARY
  python3 -m pip install -q pillow >/dev/null 2>&1 || python3 -m pip install -q --break-system-packages pillow >/dev/null 2>&1
  python3 -c "from PIL import Image;im=Image.open('results/screenshots/$n.png').convert('RGB');im.thumbnail((540,1200));im.save('/tmp/$n.jpg',quality=70)" && echo "IMG $n" && base64 -w 180 /tmp/$n.jpg | sed 's/^/B64 /'
done
grep -q '^OK (' results/tests.txt
