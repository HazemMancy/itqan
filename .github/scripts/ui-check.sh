#!/usr/bin/env bash
# Opens every screen of the debug app on the emulator, in Arabic and English, light and dark, portrait and landscape,
# takes a screenshot of each, and measures cold start time, memory and dropped frames. Any crash fails the run.
# Screenshots go to /tmp/shots; the workflow publishes them.
set -u
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots
mkdir -p "$OUT"
: > /tmp/ui.txt
note() { echo "$*"; echo "$*" >> /tmp/ui.txt; }

adb logcat -c || true
adb install -r -g app/build/outputs/apk/debug/*x86_64*.apk 2>/dev/null || adb install -r -g "$(ls app/build/outputs/apk/debug/*.apk | head -n 1)"
adb shell pm grant $PKG android.permission.RECORD_AUDIO || true
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell settings put system accelerometer_rotation 0
# Screen size in pixels, for swipes in proportion to it.
read -r W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -n 1 | tr -d '\r')
W=${W:-1080}; H=${H:-2400}
note "screen: ${W}x${H}"
# Swipes from (x1%,y1%) to (x2%,y2%) of the screen as it is turned now (width and height swap in landscape).
swipe() {
  local w=$W h=$H
  [ "${LAND:-0}" = 1 ] && { w=$H; h=$W; }
  adb shell input swipe $((w*$1/100)) $((h*$2/100)) $((w*$3/100)) $((h*$4/100)) 300
}
rotate() {
  adb shell settings put system user_rotation "$1"
  adb shell cmd window user-rotation lock "$1" >/dev/null 2>&1 || true
}

# Reads the screen into /tmp/ui.xml. A system "isn't responding" dialog (the emulator's launcher stalls on a busy runner)
# would cover the app: another app's is closed, and the screen read again. Itqan's own fails the run.
dump() {
  local i
  for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
    grep -q "t responding" /tmp/ui.xml || return 0
    local w who
    who=$(grep -o "text=\"[^\"]*t responding\"" /tmp/ui.xml | head -n 1)
    if echo "$who" | grep -qi "itqan\|إتقان"; then
      note "WRONG: $who"; hijri_bad=1
      w=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Wait") && adb shell input tap $w || adb shell input keyevent KEYCODE_BACK
    else
      w=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Close app") && adb shell input tap $w || adb shell input keyevent KEYCODE_BACK
      note "closed a system dialog: $who"
    fi
    sleep 2
  done
}

# Taps the first node whose text or content description is $1 (exact). Returns 1 if none is on screen.
tap() {
  dump
  local xy
  xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1") || { note "not found on screen: $1"; return 1; }
  adb shell input tap $xy
  sleep 2
}
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
crashed() { adb logcat -d -b crash | grep -q "$PKG" ; }

# Cold start, three times (the first one also unpacks the app).
for i in 1 2 3; do
  adb shell am force-stop $PKG
  t=$(adb shell am start -W -n $PKG/$ACT | sed -n 's/TotalTime: //p' | tr -d '\r')
  note "cold start $i: ${t} ms"
  sleep 3
done
# The first launch downloads the Mushaf and the tashkeel model in the background.
sleep 40

walk() { # $1: name prefix; $2..: labels for Today Recite Review Progress Settings Back Mushaf Mistakes
  local p=$1 today=$2 recite=$3 review=$4 progress=$5 settings=$6 back=$7 mushaf=$8 mistakes=$9
  tap "$today"; shot "${p}-today"
  tap "$recite"; sleep 2; shot "${p}-recite"
  tap "$review"; shot "${p}-review"
  tap "$progress"; shot "${p}-progress"
  tap "$today"
  if tap "$settings"; then shot "${p}-settings"; swipe 50 80 50 25; sleep 1; shot "${p}-settings2"; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
  if tap "$mushaf"; then sleep 3; shot "${p}-mushaf"; swipe 15 50 85 50; sleep 2; shot "${p}-mushaf-swiped"; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
  if tap "$mistakes"; then shot "${p}-mistakes"; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
}

ENGINE_DL="$(sed -n 's/.*name="engine_download">\(.*\)<\/string>.*/\1/p' app/src/main/res/values-en/strings.xml)"
EN=(Today Recite Review Progress Settings Back Mushaf "Mistake history")
AR=("اليوم" "التلاوة" "المراجعة" "التقدم" "الإعدادات" "رجوع" "المصحف" "سجل الأخطاء")

adb shell cmd locale set-app-locales $PKG --locales en || true
sleep 2
walk en-light "${EN[@]}"

# The Hijri date on Today: the Umm al-Qura date of the device's day (from Java's own Umm al-Qura table), and the next
# day's once the device clock passes midnight while Today stays open.
screen_has() {
  dump
  grep -q "[\" ]${1//\'/.*}\"" /tmp/ui.xml
}
hijri_of() { java .github/scripts/Hijri.java "$1" 2>/dev/null; }
day=$(adb shell date +%F | tr -d '\r')
want=$(hijri_of "$day")
tap Today
if screen_has "$want"; then note "Hijri date on Today for $day: $want (right)"; else note "WRONG Hijri date on Today for $day: expected $want"; grep -o 'text="[^"]*AH"' /tmp/ui.xml | head -n 2 | while IFS= read -r l; do note "  screen: $l"; done; hijri_bad=1; fi
shot en-today-hijri
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
if [ "$(adb shell id -u | tr -d '\r')" = 0 ]; then
  adb shell settings put global auto_time 0
  adb shell svc power stayon true
  adb shell date "$(date -d "$day" +%m%d)2359$(date -d "$day" +%Y).45" >/dev/null 2>&1
  next=$(date -d "$day + 1 day" +%F)
  want=$(hijri_of "$next")
  sleep 20
  if screen_has "$want"; then note "Hijri date after midnight ($next): $want (moved on by itself)"; else note "WRONG: Hijri date did not move on at midnight, expected $want"; grep -o 'text="[^"]*AH"' /tmp/ui.xml | head -n 2 | while IFS= read -r l; do note "  screen: $l"; done; hijri_bad=1; fi
  shot en-today-after-midnight
  adb shell settings put global auto_time 1
  adb shell date "$(date -u +%m%d%H%M%Y.%S)" >/dev/null 2>&1 || true
  adb unroot >/dev/null 2>&1 || true
  sleep 3; adb wait-for-device
else
  note "midnight check skipped: no root on this emulator"
fi

# Holding an ayah on the Mushaf page opens its copy and share options, with the ayah's text.
tap Today
if tap Mushaf; then
  sleep 3
  read -r W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -n 1 | tr -d '\r')
  adb shell input swipe $((W / 2)) $((H / 2)) $((W / 2)) $((H / 2)) 1000
  sleep 2
  shot en-ayah-hold
  dump
  if python3 .github/scripts/find_node.py /tmp/ui.xml Copy >/dev/null && python3 .github/scripts/find_node.py /tmp/ui.xml Share >/dev/null; then
    note "holding an ayah: copy and share offered"
    grep -o 'text="[^"]*﴾"' /tmp/ui.xml | head -n 1 | while IFS= read -r l; do note "  $l"; done
  else
    note "WRONG: holding an ayah on the Mushaf page didn't offer copy and share"; hijri_bad=1
  fi
  adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
fi

# Recitation: start listening for a few seconds (the emulator's microphone sends silence) and stop.
tap Recite
# The recognition model downloads on the first visit to Recite, after a tap.
if tap "$ENGINE_DL"; then
  for i in $(seq 1 60); do
    sleep 5
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
    python3 .github/scripts/find_node.py /tmp/ui.xml "Start listening" >/dev/null && break
  done
  note "recognition model ready after about $((i * 5)) s"
fi
shot en-recite-ready
if tap "Start listening"; then sleep 6; shot en-recite-listening; tap "Stop listening"; sleep 2; shot en-recite-stopped; fi

adb shell cmd locale set-app-locales $PKG --locales ar || true
sleep 3
walk ar-light "${AR[@]}"

adb shell cmd uimode night yes
sleep 3
walk ar-dark "${AR[@]}"
adb shell cmd uimode night no

rotate 1
LAND=1
sleep 3
walk ar-landscape "${AR[@]}"
rotate 0
LAND=0
sleep 2

# Memory and frames after the walk.
pss=$(adb shell dumpsys meminfo $PKG | sed -n 's/^ *TOTAL PSS: *\([0-9]*\).*/\1/p; s/^ *TOTAL *\([0-9]*\) .*/\1/p' | head -n 1 | tr -d '\r')
note "memory after the walk: ${pss} KB PSS"
adb shell dumpsys gfxinfo $PKG | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|99th percentile" | tr -d '\r' | while IFS= read -r l; do note "frames: $l"; done

if crashed; then
  note "CRASH:"
  adb logcat -d -b crash | tail -n 40 | while IFS= read -r l; do note "$l"; done
  status=1
else
  note "no crash"
  status=0
fi
anr=$(adb logcat -d | grep -cE "ANR in $PKG|FATAL EXCEPTION.*$PKG" || true)
if [ "${anr:-0}" != "0" ]; then note "ANR or fatal exception lines: $anr"; adb logcat -d | grep -E "ANR in $PKG" | head -n 5 | while IFS= read -r l; do note "$l"; done; status=1; fi
if [ "${hijri_bad:-0}" = 1 ]; then status=1; fi
ls "$OUT" | wc -l | xargs -I{} echo "{} screenshots"
echo "::notice title=UI check::$(sed 's/%/%25/g' /tmp/ui.txt | awk '{printf "%s%s", (NR>1 ? "%0A" : ""), $0}')"
exit $status
