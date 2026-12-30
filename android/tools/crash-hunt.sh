#!/usr/bin/env bash
APP=io.github.thekaveman12.moodist
for a in app-debug.apk app-debug-androidTest.apk; do adb install -r "$(find "$1" -name $a)" >/dev/null; done
adb logcat -c; adb logcat > logcat.txt 2>&1 &
run() { timeout 400 adb shell am instrument -w -e class "$1" $APP.test/androidx.test.runner.AndroidJUnitRunner > out.txt 2>&1; grep -E '^OK|Tests run|Process crashed|Error in|Error:|Exception:' out.txt | head -6 | cut -c1-300 | tr '\n' ' '; }
alive() { timeout 20 adb shell true >/dev/null 2>&1; }
T=$APP.AppTest
sudo apt-get install -qq -y gdb >/dev/null 2>&1; echo 0 | sudo tee /proc/sys/kernel/yama/ptrace_scope >/dev/null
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
echo "SMALL"; grep -E 'MoodistTest|AudioFocus|moodist|MediaFocus|ANR|WindowManager: .*(focus|Focus)' logcat.txt | grep -vE 'nativeloader|CompatChange|ApplicationLoaders' | head -60 | cut -c1-230
grep -c . out.txt; adb exec-out screencap -p > s.png 2>/dev/null; python3 -c "from PIL import Image;im=Image.open('s.png');print('SCREEN',im.size)"
