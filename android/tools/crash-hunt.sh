#!/usr/bin/env bash
APP=io.github.thekaveman12.moodist
for a in app-debug.apk app-debug-androidTest.apk; do adb install -r "$(find "$1" -name $a)" >/dev/null; done
adb logcat -c; adb logcat > logcat.txt 2>&1 &
run() { timeout 700 adb shell am instrument -w $1 $APP.test/androidx.test.runner.AndroidJUnitRunner > out.txt 2>&1; grep -E '^OK|Tests run|Process crashed|Error in|Error:|Exception:' out.txt | head -8 | cut -c1-250 | tr '\n' ' '; }
alive() { timeout 20 adb shell true >/dev/null 2>&1; }
adb shell dumpsys SurfaceFlinger | grep -m1 GLES | sed 's/^/ROUND /'
T=$APP.AppTest
for i in 1 2 3 4 5 6; do echo "ROUND tap-only $i: $(run "-e class $T#tappingASoundPlaysItUntilPaused")"; alive || break; done
alive && for i in 1 2; do echo "ROUND everything $i, ${SECONDS}s: $(run "")"; alive || break; done
alive && echo "ALIVE at the end" || echo "DEAD"
