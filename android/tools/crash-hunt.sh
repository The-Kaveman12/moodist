#!/usr/bin/env bash
APP=io.github.thekaveman12.moodist
adb logcat -c; adb logcat -b all > logcat.txt 2>&1 &
T=$APP.AppTest
# Right after boot and a fresh install, several times over: that's when the app process died.
for i in 1 2 3 4 5 6 7 8; do
  adb uninstall $APP >/dev/null 2>&1; adb uninstall $APP.test >/dev/null 2>&1
  for a in app-debug.apk app-debug-androidTest.apk; do adb install -r "$(find "$1" -name $a)" >/dev/null; done
  timeout 300 adb shell am instrument -w -e class $T#tappingASoundPlaysItUntilPaused $APP.test/androidx.test.runner.AndroidJUnitRunner > out.txt 2>&1
  echo "ROUND fresh $i: $(grep -E '^OK|Tests run|crashed|Error:' out.txt | head -4 | cut -c1-250 | tr '\n' ' ')"
done
sleep 2
echo "CRASHES"
grep -nE 'FATAL EXCEPTION|Fatal signal|am_crash|am_anr|am_proc_died.*moodist|am_kill.*moodist|Killing .*moodist|ForegroundServiceDid|tombstone' logcat.txt | grep -vE 'force stop|stop io' | head -20 | cut -c1-260
grep -E 'AndroidRuntime|DEBUG  *:|libc  *: Fatal' logcat.txt | head -70 | cut -c1-220
echo "ENDCRASHES"
