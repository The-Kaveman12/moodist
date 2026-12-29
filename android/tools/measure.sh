#!/usr/bin/env bash
# Measures the release build on a rooted emulator: start-up time, then CPU use and wakeups while playing.
# Usage: tools/measure.sh app-release.apk
set -uo pipefail
mkdir -p results
exec > >(tee results/measurements.txt) 2>&1
APP=io.github.thekaveman12.moodist
APK=$1
SECONDS_MEASURED=${SECONDS_MEASURED:-60}

adb root >/dev/null; sleep 3; adb wait-for-device
adb uninstall $APP >/dev/null 2>&1
adb install -r "$APK" >/dev/null
adb shell pm grant $APP android.permission.POST_NOTIFICATIONS
adb shell cmd package compile -m speed-profile -f $APP >/dev/null
echo "apk_mb $(($(stat -c %s "$APK") / 1000000))"

starts=()
for _ in $(seq 1 12); do
  adb shell am force-stop $APP; sleep 2
  starts+=("$(adb shell am start -W -n $APP/.MainActivity | awk '/TotalTime/ {print $2}' | tr -d '\r')")
done
echo "cold_start_ms_median $(printf '%s\n' "${starts[@]:2}" | sort -n | awk '{a[NR]=$1} END {print a[int((NR+1)/2)]}')"

adb shell dumpsys gfxinfo $APP reset >/dev/null
for _ in 1 2 3; do
  for _ in 1 2 3 4 5; do adb shell input swipe 500 1500 500 500 120; done
  for _ in 1 2 3 4 5; do adb shell input swipe 500 500 500 1500 120; done
done
adb shell dumpsys gfxinfo $APP | grep -E 'Total frames|Janky frames:|50th|90th|95th' | tr -d '\r' | sed 's/^ */scroll /'

usage() { # total cpu ticks, then voluntary context switches over all threads
  local pid=$1
  adb shell "cat /proc/$pid/stat; cat /proc/$pid/task/*/status 2>/dev/null | grep ^voluntary" |
    awk 'NR==1 {sub(/.*\) /, ""); print $12 + $13; next} {s += $2} END {print s}' | tr '\n' ' '
}
threads() {
  adb shell "for t in /proc/$1/task/*; do echo \$(cat \$t/comm) \$(grep ^voluntary \$t/status | cut -f2) \$(cut -d')' -f2 \$t/stat | cut -d' ' -f13,14); done" | tr -d '\r'
}
play() { # selected sounds as json
  adb shell am force-stop $APP
  adb shell "mkdir -p /data/data/$APP/shared_prefs"
  printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map><string name="sounds">%s</string><string name="settings">{&quot;askedForNotifications&quot;:true}</string></map>\n' \
    "$(echo "$1" | sed 's/"/\&quot;/g')" > /tmp/moodist.xml
  adb push /tmp/moodist.xml /data/data/$APP/shared_prefs/moodist.xml >/dev/null 2>&1
  # Every install gets its own security label, and a pushed file needs the current one to be readable.
  adb shell "chcon \$(stat -c %C /data/data/$APP) /data/data/$APP/shared_prefs /data/data/$APP/shared_prefs/moodist.xml"
  adb shell "chown -R \$(stat -c %u:%g /data/data/$APP) /data/data/$APP/shared_prefs"
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell am start -W -n $APP/.MainActivity >/dev/null; sleep 2
  adb shell am start-foreground-service -n $APP/.playback.PlaybackService -a $APP.PLAY >/dev/null
  sleep 3
  if [ "$1" != '{}' ] && ! adb shell "cat /proc/\$(pidof $APP)/task/*/comm" | grep -q moodist-mixer; then
    echo "!!! nothing is playing"
    adb shell "ls -lanZ /data/data/$APP /data/data/$APP/shared_prefs; head -c 600 /data/data/$APP/shared_prefs/moodist.xml"
    adb shell dumpsys audio | grep -iE -A12 'Focus stack|focus commands' | tail -30
    adb shell dumpsys activity services $APP | grep -E 'ServiceRecord|isForeground|startRequested|createTime' | head
    adb logcat -d | grep -iE "moodist|avc: .*$APP|MediaFocus" | tail -40
  fi
}
measure() {
  local name=$1 pid before after
  pid=$(adb shell pidof $APP | tr -d '\r')
  before=($(usage "$pid")); threads "$pid" > /tmp/before
  sleep "$SECONDS_MEASURED"
  after=($(usage "$pid")); threads "$pid" > /tmp/after
  echo "$name cpu_percent $(awk "BEGIN {print (${after[0]} - ${before[0]}) / $SECONDS_MEASURED}")" \
    "thread_switches_per_s $(awk "BEGIN {print (${after[1]} - ${before[1]}) / $SECONDS_MEASURED}")"
  awk 'NR==FNR {w[$1]+=$2; c[$1]+=$3+$4; next} {W[$1]+=$2; C[$1]+=$3+$4} END {for (t in W) if (W[t]-w[t] > 5) print "    " t, "switches", W[t]-w[t], "ticks", C[t]-c[t]}' /tmp/before /tmp/after | sort -k3 -nr | head -8
  adb shell dumpsys meminfo $APP | awk -v n="$name" '/TOTAL PSS/ {print n, "pss_mb", int($3/1000)}'
  # How often the mixer has to wake up: the share of 50 ms windows in which it ran at all.
  adb shell "T=\$(grep -l moodist-mixer /proc/$pid/task/*/comm 2>/dev/null | head -1 | cut -d/ -f5); [ -n \"\$T\" ] && for i in \$(seq 1 400); do cat /proc/$pid/task/\$T/schedstat; usleep 50000; done" |
    tr -d '\r' | awk -v n="$name" 'NR>1 {t++; if ($3 != last) {a++; if (!on) bursts++; on=1} else on=0} {last=$3} END {if (t) print n, "mixer_active_windows_percent", int(100*a/t), "separate_bursts", bursts+0, "in", t, "windows"}'
}

ONE='{"river":{"selected":true}}'
SHORT='{"clock":{"selected":true},"ceiling-fan":{"selected":true}}'
FIVE='{"river":{"selected":true},"light-rain":{"selected":true},"birds":{"selected":true},"cafe":{"selected":true},"clock":{"selected":true,"swelling":true}}'
play "$FIVE"; measure "five_sounds_visible"
adb shell input keyevent KEYCODE_SLEEP; sleep 5; measure "five_sounds_screen_off"
play "$ONE"; adb shell input keyevent KEYCODE_SLEEP; sleep 5; measure "one_sound_screen_off"
play "$SHORT"; adb shell input keyevent KEYCODE_SLEEP; sleep 5; measure "short_loops_screen_off"
play '{}'; adb shell input keyevent KEYCODE_WAKEUP; adb shell am start -n $APP/.MainActivity >/dev/null; sleep 8; measure "idle_visible"
adb shell dumpsys media.audio_flinger | grep -iE "underrun" | head -5
true
