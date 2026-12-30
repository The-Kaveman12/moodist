#!/usr/bin/env bash
APP=io.github.thekaveman12.moodist
for a in app-debug.apk app-debug-androidTest.apk; do adb install -r "$(find "$1" -name $a)" >/dev/null; done
adb logcat -c; adb logcat > logcat.txt 2>&1 &
run() { timeout 400 adb shell am instrument -w -e class "$1" $APP.test/androidx.test.runner.AndroidJUnitRunner > out.txt 2>&1; grep -E '^OK|Tests run|Process crashed|Error in|Error:|Exception:' out.txt | head -6 | cut -c1-300 | tr '\n' ' '; }
alive() { timeout 20 adb shell true >/dev/null 2>&1; }
T=$APP.AppTest
sudo apt-get update -qq >/dev/null 2>&1; sudo apt-get install -qq -y gdb 2>&1 | tail -2; echo 0 | sudo tee /proc/sys/kernel/yama/ptrace_scope >/dev/null
PID=$(pgrep -f 'qemu-system-x86_64' | head -1); echo "ROUND emulator pid $PID $(ps -o comm= -p $PID)"
cat > g.gdb <<'G'
set pagination off
set confirm off
handle all nostop noprint pass
handle SIGSEGV SIGABRT SIGBUS SIGILL SIGFPE SIGTRAP stop print pass
catch syscall exit_group
continue
bt 40
info registers rip
x/6i $rip
echo ALLTHREADS\n
thread apply all bt 6
kill
G
sudo gdb -p "$PID" -batch -x g.gdb > gdb.txt 2>&1 &
sleep 25
for i in 1 2; do echo "ROUND tap-only $i: $(run $T#tappingASoundPlaysItUntilPaused)"; alive || break; done
if alive; then for i in 1; do echo "ROUND several $i: $(run $T#tonesPlayAndStop,$T#typingFastInTheNotepadKeepsEveryLetter,$T#tappingASoundPlaysItUntilPaused,$T#questionMarksExplainFeatures,$T#everyPanelOpens)"; alive || break; done; fi
alive && echo "ALIVE at the end" || { echo "DEAD"; grep -E 'TestRunner: started|step' logcat.txt | tail -4; echo "LAST LINES"; tail -40 logcat.txt | cut -c1-230; }

echo "GDB"; grep -vE '^\[(New|Thread)|^warning|debug symbols|^Reading' gdb.txt | sed -n '/received\|Catchpoint/,$p' | cut -c1-260 | head -150; tail -5 gdb.txt
echo "SMALL"
if alive; then
  adb shell wm size; adb shell wm density
  grep -nE "MoodistTest: step 3" logcat.txt | head -1
  P=$(grep 'MoodistTest: step 3' logcat.txt | head -1 | awk '{print $3}')
  sed -n '/MoodistTest: step 2/,/finished: tapping/p' logcat.txt | grep -E " $P | MediaFocus|AudioFocus|ActivityManager" | head -50 | cut -c1-230
  (run $T#tappingASoundPlaysItUntilPaused >/dev/null) & 
  for i in 1 2 3 4; do sleep 4; adb exec-out screencap -p > s$i.png; done
  python3 -m pip install -q --break-system-packages pillow >/dev/null 2>&1
  for i in 2 3 4; do python3 -c "from PIL import Image;im=Image.open('s$i.png').convert('RGB');im.thumbnail((400,800));im.save('s.jpg',quality=60)" && echo "IMG s$i" && base64 -w 180 s.jpg | sed 's/^/B64 /'; done
fi
