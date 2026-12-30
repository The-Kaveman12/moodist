#!/usr/bin/env bash
APP=io.github.thekaveman12.moodist
for a in app-debug.apk app-debug-androidTest.apk; do adb install -r "$(find "$1" -name $a)" >/dev/null; done
adb logcat -c; adb logcat > logcat.txt 2>&1 &
run() { timeout 400 adb shell am instrument -w -e class "$1" $APP.test/androidx.test.runner.AndroidJUnitRunner > out.txt 2>&1; grep -E '^OK|Tests run|Process crashed|Error in|Error:|Exception:' out.txt | head -6 | cut -c1-300 | tr '\n' ' '; }
alive() { timeout 20 adb shell true >/dev/null 2>&1; }
T=$APP.AppTest
for i in 1 2 3; do echo "ROUND tap-only $i: $(run $T#tappingASoundPlaysItUntilPaused)"; alive || break; done
if alive; then for i in 1 2 3 4; do echo "ROUND several $i: $(run $T#tonesPlayAndStop,$T#typingFastInTheNotepadKeepsEveryLetter,$T#tappingASoundPlaysItUntilPaused,$T#questionMarksExplainFeatures,$T#everyPanelOpens)"; alive || break; done; fi
alive && echo "ALIVE at the end" || { echo "DEAD"; grep -E 'TestRunner: started|step' logcat.txt | tail -4; echo "LAST LINES"; tail -40 logcat.txt | cut -c1-230; }
