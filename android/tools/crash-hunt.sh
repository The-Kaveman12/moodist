#!/usr/bin/env bash
APP=io.github.thekaveman12.moodist
for a in app-debug.apk app-debug-androidTest.apk; do adb install -r "$(find "$1" -name $a)" >/dev/null; done
adb logcat -c; adb logcat -b all > logcat.txt 2>&1 &
adb shell dumpsys SurfaceFlinger >/dev/null
T=$APP.AppTest
for i in 1 2 3 4 5 6; do
  # Every other round, keep the machine busy.
  if [ $((i % 2)) = 0 ]; then for n in 1 2 3; do timeout 60 sh -c 'while :; do :; done' & done; fi
  timeout 300 adb shell am instrument -w -e class $T#tappingASoundPlaysItUntilPaused $APP.test/androidx.test.runner.AndroidJUnitRunner > out.txt 2>&1
  r=$(grep -E '^OK|Tests run|crashed|Error:' out.txt | head -4 | cut -c1-250 | tr '\n' ' '); echo "ROUND $i: $r"
  if echo "$r" | grep -q crashed; then
    echo "CRASHES"; adb shell dumpsys activity exit-info $APP | head -40; cat out.txt | head -20
    grep -E 'FATAL EXCEPTION|am_crash|am_anr|am_proc_died|am_kill|Fatal signal' logcat.txt | grep -iE "moodist|FATAL" | tail -12 | cut -c1-400
    grep -A40 -E 'FATAL EXCEPTION|\*\*\* \*\*\* \*\*\*' logcat.txt | grep -E 'AndroidRuntime|DEBUG' | head -60 | cut -c1-230
    echo "ENDCRASHES"
  fi
done
