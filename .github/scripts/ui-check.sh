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
    # uiautomator gives up on a screen that is still moving and leaves the last file in place: read none rather than the
    # screen before this one (that once "saw" a notice again which was no longer there).
    local t
    for t in 1 2 3 4 5; do
      adb shell rm -f /sdcard/ui.xml; rm -f /tmp/ui.xml
      adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
      adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
      [ -s /tmp/ui.xml ] && break
      sleep 1
    done
    [ -s /tmp/ui.xml ] || { echo '<hierarchy/>' > /tmp/ui.xml; note "the screen could not be read (still moving)"; }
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

# 1.10.0: the first opening asks Android's question to leave Itqan out of battery saving (the reminders are on by
# default). Its screen is kept for the preview; Back answers it, and the emulator is then told to exempt the app so the
# question stays out of the later screens.
adb shell am start -W -n $PKG/$ACT >/dev/null
asked=""
for i in $(seq 1 10); do
  sleep 2
  dump
  if grep -qi "background\|battery\|الخلفية\|البطارية" /tmp/ui.xml; then asked=$((i * 2)); break; fi
done
shot battery-ask
if [ -n "$asked" ]; then note "battery question shown at first opening (after ${asked} s)"; else note "WRONG: no battery question at first opening"; hijri_bad=1; fi
adb shell input keyevent KEYCODE_BACK
sleep 2
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
# Cold start, three times (the first one also unpacks the app).
for i in 1 2 3; do
  adb shell am force-stop $PKG
  t=$(adb shell am start -W -n $PKG/$ACT | sed -n 's/TotalTime: //p' | tr -d '\r')
  note "cold start $i: ${t} ms"
  sleep 3
done
# A new install opens in Arabic (Android 13+ keeps the choice as the app's own language).
sleep 2
shot ar-first-open
first_lang=$(adb shell cmd locale get-app-locales $PKG 2>/dev/null | tr -d '\r')
case "$first_lang" in
  *"[ar"*) note "first opening in Arabic ($first_lang)";;
  *) note "WRONG: first opening not in Arabic ($first_lang)"; hijri_bad=1;;
esac
# The checks below read English, so switch before the notice is read.
adb shell cmd locale set-app-locales $PKG --locales en || true
sleep 4
# Itqan's tashkeel model needs the Quranic Teacher notice read before it is first used (its licence asks for that):
# the notice shows on the first launch, and "I understand" starts the model's download.
dump
if grep -q 'Quranic Teacher' /tmp/ui.xml; then
  shot en-harakat-notice
  if tap "I understand"; then note "tashkeel model notice shown before first use, accepted"; fi
  # Once read, the notice stays read: it must not come back after the app is closed and opened again.
  adb shell am force-stop $PKG; sleep 1
  adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 4
  dump
  if grep -q 'Quranic Teacher' /tmp/ui.xml; then
    note "WRONG: the tashkeel model notice came back after a restart"; hijri_bad=1; shot en-harakat-notice-again
    grep -o 'text="[^"]*Quranic Teacher[^"]*"' /tmp/ui.xml | head -n 3 | while IFS= read -r l; do note "  on screen: $l"; done
    tap "I understand" || true
  else note "the tashkeel model notice stays read after a restart"; fi
else
  note "WRONG: the tashkeel model notice did not show on the first launch"; hijri_bad=1
fi
# The first launch downloads the Mushaf and the tashkeel model in the background.
sleep 40

walk() { # $1: name prefix; $2..: labels for Home Quran Mushafs Memorize Review Progress Settings Back Mushaf Mistakes Prayer Hadith Adhkar
  local p=$1 home=$2 quran=$3 mushafs=$4 memorize=$5 review=$6 progress=$7 settings=$8 back=$9 mushaf=${10} mistakes=${11} prayer=${12} hadith=${13} adhkar=${14}
  tap "$home"; sleep 1; shot "${p}-home"; swipe 50 80 50 30; sleep 1; shot "${p}-home2"; swipe 50 80 50 30; sleep 1; shot "${p}-home3"
  tap "$quran"; sleep 1; shot "${p}-quran"; swipe 50 80 50 30; sleep 1; shot "${p}-quran2"
  tap "$memorize"; sleep 1; shot "${p}-today"
  if tap "$mistakes"; then shot "${p}-mistakes"; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
  tap "$review"; shot "${p}-review"
  tap "$progress"; shot "${p}-progress"
  tap "$mushafs"
  tap "$prayer"; sleep 1; shot "${p}-prayer"; swipe 50 80 50 30; sleep 1; shot "${p}-prayer2"
  tap "$hadith"; sleep 1; shot "${p}-hadith"
  tap "$adhkar"; sleep 1; shot "${p}-adhkar"; swipe 50 80 50 30; sleep 1; shot "${p}-adhkar2"
  tap "$home"
  if tap "$settings"; then shot "${p}-settings"; swipe 50 80 50 25; sleep 1; shot "${p}-settings2"; swipe 50 80 50 40; sleep 1; shot "${p}-settings3"; swipe 50 80 50 40; sleep 1; shot "${p}-settings4"; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
  if tap "$mushaf"; then sleep 3; shot "${p}-mushaf"; swipe 15 50 85 50; sleep 2; shot "${p}-mushaf-swiped"; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
}

ENGINE_DL="$(sed -n 's/.*name="engine_download">\(.*\)<\/string>.*/\1/p' app/src/main/res/values-en/strings.xml)"
EN=(Home Quran Mushafs Memorize Review Progress Settings Back Mushaf "Mistake history" Prayer Hadith Adhkar)
AR=("الرئيسية" "القرآن" "المصاحف" "الحفظ" "المراجعة" "التقدم" "الإعدادات" "رجوع" "المصحف" "سجل الأخطاء" "الصلاة" "الحديث" "الأذكار")

adb shell cmd locale set-app-locales $PKG --locales en || true
sleep 2
walk en-light "${EN[@]}"

# The Hijri date on Home: the Umm al-Qura date of the device's day (from Java's own Umm al-Qura table), and the next
# day's once the device clock passes midnight while Today stays open.
screen_has() {
  dump
  grep -q "[\" ]${1//\'/.*}\"" /tmp/ui.xml
}
hijri_of() { java .github/scripts/Hijri.java "$1" 2>/dev/null; }
day=$(adb shell date +%F | tr -d '\r')
want=$(hijri_of "$day")
tap Home
if screen_has "$want"; then note "Hijri date on Home for $day: $want (right)"; else note "WRONG Hijri date on Home for $day: expected $want"; grep -o 'text="[^"]*AH"' /tmp/ui.xml | head -n 2 | while IFS= read -r l; do note "  screen: $l"; done; hijri_bad=1; fi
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

# Prayer tab. The place: first from the emulator's location, then Cairo picked from the city list (its exact place and
# time zone), the six times checked against Adhan run here; then adhkar, tasbih, qibla, every reminder turned on, the
# home screen widget, the number of alarms set, and the reminders shown when the clock reaches them.
salah_shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
# Goes back (at most 4 times) until the tab bar shows, without leaving the app.
to_tabs() {
  local i
  for i in 1 2 3 4; do
    dump
    python3 .github/scripts/find_node.py /tmp/ui.xml "$1" >/dev/null && return 0
    adb shell input keyevent KEYCODE_BACK; sleep 1
  done
  # Another app may be in front (the launcher after the widget): open Itqan again before calling it lost.
  adb shell am start -n $PKG/$ACT >/dev/null; sleep 2; dump
  python3 .github/scripts/find_node.py /tmp/ui.xml "$1" >/dev/null && { note "back to the tabs after reopening Itqan"; return 0; }
  shot tabs-lost; grep -o 'text="[^"]\+"' /tmp/ui.xml | head -n 8 | while IFS= read -r l; do note "  screen: $l"; done
  note "WRONG: couldn't get back to the tabs"; salah_bad=1
}
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION || true
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true
tap Home
tap Prayer
salah_shot en-prayer-noplace
if tap "Set place"; then
  salah_shot en-prayer-settings
  if tap "Use my location"; then
    for i in $(seq 1 8); do adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1; sleep 3; has_text 'text="Cairo' && break; done
    if has_text 'text="Cairo'; then note "place from the emulator's location: Cairo"; else note "the emulator's location gave no place within 24 s"; fi
    adb logcat -d -s ItqanLocate:I | grep ItqanLocate | while IFS= read -r l; do note "location, first time: ${l##*: }"; done
    salah_shot en-prayer-located
    # Again, now that the phone knows a recent location: this is the usual case on a real phone.
    adb logcat -c
    if tap "Use my location"; then
      sleep 4
      adb logcat -d -s ItqanLocate:I | grep ItqanLocate | while IFS= read -r l; do note "location, second time: ${l##*: }"; done
    fi
  fi
  if tap "Pick a city"; then
    tap "Search a city in English or Arabic"
    adb shell input text Cairo; sleep 2
    salah_shot en-city-search
    dump
    xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml Cairo 2) && adb shell input tap $xy && sleep 2 || note "WRONG: Cairo not in the city search"
    if has_text '30.0626, 31.2497'; then note "Cairo picked from the list: 30.0626, 31.2497"; else note "WRONG: picking Cairo didn't set its place"; salah_bad=1; fi
  fi
  # 1.9.8: the prayer alert, the counter and the dhikr reminder are on from the start; the other reminders are then
  # turned on too (the notification permission is already granted, so no dialog).
  for label in "Alert at each prayer time" "Prayer counter in notifications" "A dhikr reminder through the day"; do
    st=""
    for i in 1 2 3 4; do
      dump; st=$(python3 .github/scripts/switch_state.py /tmp/ui.xml "$label") && break; st=""
      swipe 50 75 50 45; sleep 1
    done
    if [ "$st" = on ]; then note "on from the start: $label"
    else note "WRONG: not on from the start (${st:-no switch}): $label"; salah_bad=1; fi
  done
  swipe 50 30 50 85; sleep 1; swipe 50 30 50 85; sleep 1
  for label in "Adhkar after the prayer" "Morning and evening adhkar" "Adhkar before sleep"; do
    ok=0
    for i in 1 2 3 4 5 6 7 8; do
      dump
      if xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$label"); then adb shell input tap $xy; sleep 1; ok=1; break; fi
      swipe 50 75 50 45; sleep 1
    done
    [ $ok = 1 ] || { note "WRONG: no switch for $label"; salah_bad=1; }
  done
  # Sunrise in the counter (1.9.8): its chip shows the sunrise alert's three choices; the soft sound is picked.
  sun=""
  for i in 1 2 3 4; do
    dump; sun=$(python3 .github/scripts/find_below.py /tmp/ui.xml "Prayer counter in notifications" "Sunrise") && break; sun=""
    if [ $i -le 2 ]; then swipe 50 45 50 70; else swipe 50 70 50 45; fi; sleep 1
  done
  if [ -n "$sun" ]; then
    adb shell input tap $sun; sleep 1
    if has_text 'Sunrise alert' && has_text 'Soft sound' && has_text 'Vibrate' ; then
      tap 'Soft sound' >/dev/null; salah_shot en-prayer-sunrise; note "sunrise added to the counter, with its alert set to the soft sound"
    else note "WRONG: the sunrise chip did not show the sunrise alert's choices"; salah_bad=1; fi
  else note "WRONG: no Sunrise chip in the prayer counter"; salah_bad=1; fi
  salah_shot en-prayer-settings-on
  # The sound for Fajr: the dialog with every choice.
  # The switches above left the list scrolled down, so look back up first, then down.
  found=0
  for i in 1 2 3 4 5 6 7 8; do
    dump
    if python3 .github/scripts/find_node.py /tmp/ui.xml "Alert sound for each prayer" >/dev/null; then found=1; break; fi
    if [ $i -le 5 ]; then swipe 50 40 50 75; else swipe 50 75 50 40; fi; sleep 1
  done
  if [ $found = 1 ]; then
    xy=""
    for i in 1 2 3; do dump; xy=$(python3 .github/scripts/find_below.py /tmp/ui.xml "Alert sound for each prayer" "Fajr") && break; xy=""; swipe 50 60 50 50; sleep 1; done
    if [ -n "$xy" ]; then
      adb shell input tap $xy; sleep 2; salah_shot en-prayer-sound
      if has_text 'Vibrate only' && has_text 'Add an adhan from a link'; then note "sound choices for Fajr shown"; else note "WRONG: the sound dialog for Fajr is missing choices"; salah_bad=1; fi
      # Fajr is offered the Fajr adhan only; it downloads from our repository and is checked by size and SHA-256.
      if has_text 'Fajr adhan' && ! has_text 'Adhan for the other prayers'; then note "Fajr is offered the Fajr adhan only"; else note "WRONG: the Fajr dialog does not offer just the Fajr adhan"; salah_bad=1; fi
      # 1.9.9 (1.12.0: the new ones): the two adhans are every prayer's sound by default and download by themselves when the app opens, so
      # the dialog shows no Download button for them.
      got=""
      for i in $(seq 1 30); do
        got=$(adb shell run-as $PKG ls files/adhan 2>/dev/null | tr -d '\r' | tr '\n' ' ')
        echo "$got" | grep -q 'fajr-v2.mp3' && echo "$got" | grep -q 'salawat-v2.mp3' && break
        sleep 2
      done
      salah_shot en-prayer-sound-adhan
      if echo "$got" | grep -q 'fajr-v2.mp3' && echo "$got" | grep -q 'salawat-v2.mp3'; then
        note "both adhans downloaded by themselves and passed their check (files: $got)"
      else note "WRONG: the adhans did not download by themselves (files: ${got:-none})"; salah_bad=1; fi
      # 1.12.0: the earlier Fajr adhan (v1) stays a choice and offers its download; the new one (v2) has none.
      n=$(grep -o 'Download (4 MB)' /tmp/ui.xml | wc -l); [ "$n" -le 1 ] || { note "WRONG: $n adhans offer a download"; salah_bad=1; }
      adb shell input keyevent KEYCODE_BACK; sleep 1
    else note "WRONG: no Fajr row under the alert sounds"; salah_bad=1; fi
  else note "WRONG: no alert sound rows"; salah_bad=1; fi
  swipe 50 80 50 20; sleep 1; salah_shot en-prayer-settings-end
  # Exact alarms (Android 14 asks the reader): the card above offers it; here it is allowed, as after a tap on Allow.
  adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow || true
  # The widget: Android asks the launcher to add it.
  if tap "Add to home screen"; then
    sleep 2; salah_shot en-widget-ask
    for b in "Add to home screen" "ADD AUTOMATICALLY" "Add automatically" "Add"; do tap "$b" && break; done
    sleep 2
    # The launcher can come to the front once the widget is placed: bring Itqan back.
    adb shell am start -n $PKG/$ACT >/dev/null; sleep 2
  fi
fi
to_tabs Home
salah_shot en-prayer
cday=$(TZ=Africa/Cairo date +%F)
for i in 1 2 3; do curl -sfL -o /tmp/adhan.jar https://repo1.maven.org/maven2/com/batoulapps/adhan/adhan/1.2.1/adhan-1.2.1.jar && break; sleep 5; done
want_times=$(java -cp /tmp/adhan.jar .github/scripts/PrayerCheck.java 30.0626 31.2497 "$cday" EGYPTIAN SHAFI Africa/Cairo 2>/dev/null)
note "Cairo $cday by Adhan: $want_times"
dump
missing=""
for t in $want_times; do
  shown=$(date -d "$t" +"%-I:%M %p")
  grep -q "text=\"$shown\"\|text=\"$t\"" /tmp/ui.xml || missing="$missing $shown"
done
if [ -z "$want_times" ]; then note "could not work out the reference times (the Adhan library did not download), times not compared"
elif [ -z "$missing" ]; then note "Prayer tab shows all six Cairo times"; else note "WRONG: Prayer tab misses:$missing"; salah_bad=1; fi
tap Adhkar; sleep 1; salah_shot en-adhkar-tab
for tile in Morning Evening "After prayer" Sleep; do
  if tap "$tile"; then sleep 1; salah_shot "en-adhkar-$(echo "$tile" | tr ' A-Z' '-a-z')"; adb shell input keyevent KEYCODE_BACK; sleep 1; else note "WRONG: no $tile adhkar tile"; salah_bad=1; fi
done
if tap Morning; then
  # Count the first dhikr by tapping it, then long-press it for copy and share.
  adb shell input tap $((W / 2)) $((H * 45 / 100)); sleep 1
  salah_shot en-adhkar-counted
  adb shell input swipe $((W / 2)) $((H * 45 / 100)) $((W / 2)) $((H * 45 / 100)) 1000; sleep 2
  salah_shot en-adhkar-hold
  if has_text 'text="Copy"' && has_text 'text="Share"'; then note "holding a dhikr: copy and share offered"; else note "WRONG: holding a dhikr didn't offer copy and share"; salah_bad=1; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
fi
if tap Tasbih; then
  for i in $(seq 1 5); do adb shell input tap $((W / 2)) $((H / 2)); done
  sleep 1; salah_shot en-tasbih
  adb shell input keyevent KEYCODE_BACK; sleep 1
fi

# The tasbih's free counting: a dhikr picked from the list or typed in, each with its own count, every tap kept for the
# statistics; then the backup file and Android's own backup, each taken and brought back.
num_of() { # the text just before the label $1 on screen (a figure sits above its label)
  python3 -c '
import sys, xml.etree.ElementTree as ET
t = [n.get("text") for n in ET.parse("/tmp/ui.xml").getroot().iter("node") if n.get("text")]
l = sys.argv[1]
print(t[t.index(l) - 1] if l in t and t.index(l) > 0 else "")' "$1"
}
count_xy() { dump; python3 .github/scripts/find_node.py /tmp/ui.xml "0"; }
stats_today() { # today's total on the statistics page, opened from the Adhkar tab (only the figure goes to stdout)
  local v
  { to_tabs Home; tap Adhkar; sleep 1; } >&2
  if ! tap "Dhikr statistics" >&2; then echo ""; return; fi
  { tap Day; sleep 1; dump; } >&2
  v=$(num_of Total)
  adb shell input keyevent KEYCODE_BACK >&2; sleep 1
  echo "$v"
}
dhikr_bad=0
if tap Tasbih; then
  tap Free; sleep 1; salah_shot en-tasbih-free
  if tap "Change dhikr"; then
    salah_shot en-tasbih-pick
    if tap "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ"; then
      xy=$(count_xy) && for i in $(seq 1 7); do adb shell input tap $xy; done
      sleep 1; dump
      if grep -q 'text="7"' /tmp/ui.xml && grep -q 'text="Today: 7"' /tmp/ui.xml; then note "tasbih: picked a dhikr from the list and counted 7 on it"; else note "WRONG: the picked dhikr didn't count 7"; dhikr_bad=1; fi
      salah_shot en-tasbih-counted
    else note "WRONG: no Subhan Allah wa bihamdih in the tasbih list"; dhikr_bad=1; fi
  else note "WRONG: no Change dhikr in free counting"; dhikr_bad=1; fi
  if tap "Change dhikr"; then
    for i in 1 2 3; do dump; python3 .github/scripts/find_node.py /tmp/ui.xml "+ Add your own dhikr" >/dev/null && break; swipe 50 80 50 30; sleep 1; done
    if tap "+ Add your own dhikr"; then
      adb shell input text "Ya%sHayyu%sYa%sQayyum"; sleep 1
      salah_shot en-tasbih-add
      tap Save
      xy=$(count_xy) && for i in 1 2 3; do adb shell input tap $xy; done
      sleep 1; dump
      if grep -q 'text="Ya Hayyu Ya Qayyum"' /tmp/ui.xml && grep -q 'text="Today: 3"' /tmp/ui.xml; then note "tasbih: own dhikr typed in, picked and counted"; else note "WRONG: own dhikr not added or not counted"; dhikr_bad=1; fi
      salah_shot en-tasbih-own
    else note "WRONG: no way to type in one's own dhikr"; dhikr_bad=1; fi
  fi
  if tap "Change dhikr"; then
    salah_shot en-tasbih-pick-counts
    if tap "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ"; then
      dump; if grep -q 'text="7"' /tmp/ui.xml; then note "tasbih: each dhikr keeps its own count"; else note "WRONG: the first dhikr lost its count"; dhikr_bad=1; fi
    fi
  fi
  if tap "Dhikr statistics"; then
    sleep 1; salah_shot en-stats-week
    tap Day; sleep 1; salah_shot en-stats-day
    adb shell input keyevent KEYCODE_BACK; sleep 1
  else note "WRONG: no statistics button in the tasbih"; dhikr_bad=1; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
fi
T1=$(stats_today)
if [ "${T1:-0}" -ge 15 ] 2>/dev/null; then note "statistics: today's total $T1 (5 after the prayer, 7, 3 and the adhkar page)"; else note "WRONG: statistics total today is '$T1', want at least 15"; dhikr_bad=1; fi

# The backup file, saved through the system's file picker, then brought back after the counts are cleared.
open_backup() { # $1: the button
  to_tabs Home; tap Home
  tap Settings || return 1
  for i in 1 2 3 4 5 6 7 8 9 10; do dump; python3 .github/scripts/find_node.py /tmp/ui.xml "Backup" >/dev/null && break; swipe 50 80 50 30; sleep 1; done
  # The Backup page: Google Drive first, then the backup file.
  tap "Backup" || return 1
  tap "$1"
}
saved=0
if open_backup "Save backup"; then
  sleep 3; salah_shot en-backup-picker
  tap SAVE || tap Save
  # The note shows under the buttons, which can sit at the screen's bottom edge: bring it up first.
  sleep 3; swipe 50 70 50 45; sleep 1; dump
  if grep -q 'text="Backup saved."' /tmp/ui.xml; then note "backup file saved through the file picker"; saved=1; else note "WRONG: the backup file was not saved"; dhikr_bad=1; fi
  salah_shot en-backup-saved
else note "WRONG: no Save backup on the Backup page"; dhikr_bad=1; fi
if [ "$saved" = 1 ]; then
  adb shell am force-stop $PKG
  adb shell run-as $PKG rm -f databases/dhikr.db databases/dhikr.db-journal
  adb shell am start -n $PKG/$ACT >/dev/null; sleep 4
  T0=$(stats_today)
  if [ -z "$T0" ] || [ "$T0" = 0 ]; then note "counts cleared before the restore"; else note "WRONG: counts not cleared ($T0)"; fi
  bname="itqan-backup-$(adb shell date +%F | tr -d '\r').json"
  if open_backup "Restore backup"; then
    sleep 3; salah_shot en-restore-picker
    if tap "$bname"; then
      sleep 2; salah_shot en-restore-confirm
      tap Restore; sleep 3; swipe 50 70 50 45; sleep 1; dump
      if grep -q 'text="Backup restored."' /tmp/ui.xml; then note "backup file restored"; else note "WRONG: the backup file was not restored"; dhikr_bad=1; fi
      T2=$(stats_today)
      if [ "$T2" = "$T1" ]; then note "backup file round trip: today's $T2 adhkar came back"; else note "WRONG: after the restore today shows '$T2', not $T1"; dhikr_bad=1; fi
      to_tabs Home; tap Adhkar; tap Tasbih; tap Free; tap "Change dhikr"; dump
      # Own adhkar come after the transmitted ones, below the screen's edge.
      for i in 1 2 3 4 5; do grep -q 'text="Ya Hayyu Ya Qayyum"' /tmp/ui.xml && break; swipe 50 80 50 40; sleep 1; dump; done
      if grep -q 'text="Ya Hayyu Ya Qayyum"' /tmp/ui.xml; then note "backup file round trip: own dhikr came back"; else note "WRONG: own dhikr didn't come back"; dhikr_bad=1; fi
      adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
    else note "WRONG: $bname not offered by the file picker"; dhikr_bad=1; fi
  else note "WRONG: no Restore backup on the Backup page"; dhikr_bad=1; fi
fi

# Android's own backup (here the emulator's local one, as Google's would be): back up, clear the counts, restore.
adb shell bmgr enable true >/dev/null 2>&1
adb shell bmgr transport com.android.localtransport/.LocalTransport >/dev/null 2>&1
bk=$(adb shell bmgr backupnow $PKG 2>&1 | tr -d '\r')
if echo "$bk" | grep -q "Success"; then
  adb shell am force-stop $PKG
  adb shell run-as $PKG rm -f databases/dhikr.db databases/dhikr.db-journal
  # bmgr restores a backup set by its token (bmgr list sets prints "token : name").
  tok=$(adb shell bmgr list sets 2>/dev/null | tr -d '\r' | awk '$2==":" {print $1; exit}')
  rs=$(adb shell bmgr restore "$tok" $PKG 2>&1 | tr -d '\r' | tail -n 1)
  sleep 3
  adb shell am start -n $PKG/$ACT >/dev/null; sleep 4
  # Android clears the app's data before it restores, and with it the notifications permission, as on a new phone:
  # Itqan asks for it once more (its reminders are on), and the reader allows it.
  perm=$(adb shell dumpsys package $PKG | tr -d '\r' | grep -o "POST_NOTIFICATIONS: granted=[a-z]*" | head -n 1)
  note "notifications permission after Android's restore: ${perm:-not listed}"
  shot en-after-restore; dump
  if grep -q 'text="Allow"' /tmp/ui.xml; then tap Allow; note "Itqan asked again for notifications after the restore (allowed)"
  elif echo "$perm" | grep -q "granted=false"; then note "WRONG: notifications are off after the restore and Itqan didn't ask"; dhikr_bad=1
    adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true; fi
  T3=$(stats_today)
  if [ "$T3" = "$T1" ]; then note "Android backup round trip: today's $T3 adhkar came back ($rs)"; else note "WRONG: after Android's restore today shows '$T3', not $T1 ($rs)"; dhikr_bad=1; fi
else
  note "Android backup could not run on this emulator: $(echo "$bk" | tail -n 2 | tr '\n' ' ')"
fi
to_tabs Home
if [ "$dhikr_bad" = 1 ]; then salah_bad=1; fi
tap Prayer; sleep 1
if tap Qibla; then
  sleep 3; salah_shot en-qibla
  if has_text '136° from north'; then note "qibla for Cairo: 136° from north"; else note "WRONG: qibla bearing for Cairo isn't 136°"; grep -o 'text="[^"]*from north[^"]*"' /tmp/ui.xml | head -n 1 | while IFS= read -r l; do note "  $l"; done; salah_bad=1; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
fi
tap Adhkar; sleep 1
for i in 1 2 3; do swipe 50 80 50 25; sleep 1; done
salah_shot en-prayer-chapters

# The widget drawn at each size, light and dark (a debug-only screen applies the widget's own views).
gallery() {
  adb logcat -c
  adb shell am start -n $PKG/com.hazem.itqan.widget.WidgetGalleryActivity --ez night "$2" >/dev/null; sleep 3
  shot "$1"
  # The ticking countdown keeps the screen from going idle, so the activity reports what it drew in the log.
  n=$(adb logcat -d -s ItqanGallery:I | grep -c 'drew widget' || true)
  if [ "${n:-0}" -ge 3 ]; then note "widget gallery $1: $n sizes drawn"; else note "WRONG: widget gallery $1 drew ${n:-0} of 3 sizes"; salah_bad=1; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
}
gallery en-widget-sizes false
gallery en-widget-sizes-dark true

# The widget on the home screen.
adb shell input keyevent KEYCODE_HOME; sleep 3
salah_shot en-widget-home
# The app's icon among the others (the app drawer), for the preview.
swipe 50 85 50 25; sleep 3
shot en-app-drawer
adb shell input keyevent KEYCODE_HOME; sleep 1
if adb shell dumpsys appwidget | tr -d '\r' | awk '/^Widgets:/{w=1; next} /^[^ ]/{w=0} w' | grep -q "$PKG"; then note "widget added to the home screen"; else note "widget not added (the launcher may not allow it here)"; fi
adb shell am start -n $PKG/$ACT >/dev/null; sleep 2

# Alarms: with every reminder on, Itqan holds exactly one alarm, for the nearest reminder. One alarm can be printed
# twice by dumpsys (in its batch and again as the next wake from idle), so alarms are counted by their Alarm{id}.
salah_alarms() { adb shell dumpsys alarm | python3 -c '
import re, sys
txt = sys.stdin.read()
whens = {}
for block in re.split(r"\n(?=\s*(?:RTC|ELAPSED)\S* #\d+)", txt):
    # Only an alarm of Itqan itself, by its first line and its tag: the last block also holds the stats that follow the
    # list, which name SALAH_ALARM too, under whatever alarm happens to be listed last.
    head = block.lstrip().split("\n", 1)[0]
    tag = re.search(r"tag=\S*", block)
    if "com.hazem.itqan" in head and tag and "com.hazem.itqan.SALAH_ALARM" in tag.group(0):
        m = re.search(r"origWhen (\d+)", block)
        i = re.search(r"Alarm\{(\w+)", block)
        if m: whens[i.group(1) if i else m.group(1)] = int(m.group(1))
print(len(whens), min(whens.values()) if whens else 0)'; }
read -r n_alarms next_ms < <(salah_alarms)
# An alarm ringing this very second is still listed while the next one is already set, so look once more.
if [ "$n_alarms" != 1 ]; then sleep 15; read -r n_alarms next_ms < <(salah_alarms); fi
note "Itqan's alarms with every reminder on: $n_alarms (next at $(TZ=Africa/Cairo date -d @$((next_ms / 1000)) '+%F %H:%M') Cairo)"
if [ "$n_alarms" != 1 ]; then
  note "WRONG: Itqan holds $n_alarms alarms, not one"; salah_bad=1
  adb shell dumpsys alarm | tr -d '\r' | grep -B2 -A3 "SALAH_ALARM" | head -n 40 | while IFS= read -r l; do note "  dumpsys: $l"; done
fi

note "notifications permission before the reminders: $(adb shell dumpsys package $PKG | tr -d '\r' | grep -o "POST_NOTIFICATIONS: granted=[a-z]*" | head -n 1)"
# Reminders: the clock is moved just past the next two alarms, and the notifications are read back.
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
if [ "$(adb shell id -u | tr -d '\r')" = 0 ] && [ "${next_ms:-0}" -gt 0 ]; then
  adb shell settings put global auto_time 0
  for round in 1 2; do
    read -r n_alarms next_ms < <(salah_alarms)
    [ "${next_ms:-0}" -gt 0 ] || break
    adb shell date "$(date -u -d @$((next_ms / 1000 + 20)) +%m%d%H%M%Y.%S)" >/dev/null 2>&1
    # A pop-up (the adhan or the dhikr) shows over the screen for a few seconds.
    sleep 3; salah_shot en-headsup-$round
    sleep 7
    adb shell dumpsys notification --noredact | tr -d '\r' | grep -A40 "pkg=$PKG" | grep -E "android.title=|android.text=|channel=" | sort -u | head -n 12 | while IFS= read -r l; do note "notification $round: $(echo "$l" | sed 's/^ *//')"; done
  done
  # 1.9.8 channels: the counter in the shade with one vibration (importance 3, no pop-up), the adhan and the dhikr as
  # pop-ups (importance 4), and the old silent counter channel gone.
  adb shell dumpsys notification --noredact | tr -d '\r' > /tmp/notif.txt
  chan() { grep -o "mId='$1'[^}]*" /tmp/notif.txt | head -n 1; }
  for c in prayer prayer_counter_v2 dhikr_popup; do note "channel $c: $(chan $c | grep -o "mImportance=[0-9]*\|mVibrationEnabled=[a-z]*\|mSound=[^,]*" | tr '\n' ' ')"; done
  chan prayer_counter_v2 | grep -q "mImportance=3" && chan prayer_counter_v2 | grep -q "mVibrationEnabled=true" || { note "WRONG: the counter channel is not shade-only with vibration"; salah_bad=1; }
  chan dhikr_popup | grep -q "mImportance=4" || { note "WRONG: the dhikr channel does not pop up"; salah_bad=1; }
  chan prayer | grep -q "mImportance=4" || { note "WRONG: the prayer channel does not pop up"; salah_bad=1; }
  if grep -o "mId='prayer_counter'[^}]*" /tmp/notif.txt | grep -qv "mDeleted=true"; then note "WRONG: the old counter channel is still there"; salah_bad=1; fi
  # The counter keeps its own row: Android bundles four or more notifications of an app into one group, and the counter
  # must not be folded into it.
  cg=$(python3 -c '
import re, sys
t = open("/tmp/notif.txt").read()
for b in re.split(r"(?=NotificationRecord\()", t):
    if "channel=prayer_counter_v2" in b.split("\n", 1)[0]:
        print("grouped" if "ranker_group" in b else "own"); break
')
  note "counter row: ${cg:-not found}"
  [ "$cg" = grouped ] && { note "WRONG: the counter was folded into Itqan's notification group"; salah_bad=1; }
  adb shell cmd statusbar expand-notifications; sleep 2
  salah_shot en-notifications
  adb shell cmd statusbar collapse; sleep 1
  # The prayer counter, in Arabic and dark mode as most readers see it: once while it counts down to the adhan (red,
  # minus) and once after the adhan (green, plus). The clock is moved to each next alarm until the counter shows.
  adb shell cmd locale set-app-locales $PKG --locales ar >/dev/null 2>&1 || true
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  counter_on() { adb shell dumpsys notification --noredact | tr -d '\r' | grep -q "channel=prayer_counter"; }
  # Which way it counts, from the debug build's log line at the last refresh.
  counter_phase() { adb logcat -d -s ItqanCounter:I | tr -d '\r' | grep -o "before\|after" | tail -n 1; }
  # Clears the other notifications so the counter is on top, photographs it closed, opens it and photographs it again.
  counter_shots() {
    adb shell cmd statusbar expand-notifications; sleep 3
    tap "Clear all" >/dev/null || true
    adb shell cmd statusbar expand-notifications; sleep 3
    salah_shot ar-dark-counter-$1
    dump
    if xy=$(python3 .github/scripts/find_expand.py /tmp/ui.xml counter_clock); then
      adb shell input tap $xy; sleep 2; salah_shot ar-dark-counter-$1-open
    else note "counter expand button not found"; fi
    adb shell cmd statusbar collapse; sleep 1
  }
  got_before=0; got_after=0; seen_reminder=0
  adb logcat -c
  for step in 1 2 3 4 5 6 7 8; do
    read -r n_alarms next_ms < <(salah_alarms)
    [ "${next_ms:-0}" -gt 0 ] || break
    # Alternate: just past the next alarm, which starts a counter or the adhan, then a bit further on.
    if [ $((step % 2)) = 0 ]; then adb shell date "$(date -u -d @$((next_ms / 1000 + 75)) +%m%d%H%M%Y.%S)" >/dev/null 2>&1
    else adb shell date "$(date -u -d @$((next_ms / 1000 + 20)) +%m%d%H%M%Y.%S)" >/dev/null 2>&1; fi
    sleep 8
    # A reminder may time out again once the clock moves on by hours, so each one is counted when it shows.
    shown=$(adb shell dumpsys notification --noredact | tr -d '\r' | grep -o "channel=[a-z_0-9]*" | sort -u | tr '\n' ' ')
    note "clock at $(TZ=Africa/Cairo date -d @$((next_ms / 1000)) '+%F %H:%M') Cairo and on: ${shown:-nothing shown}"
    echo "$shown" | grep -qE "channel=(prayer|prayer_adhan|prayer_vibrate|prayer_silent|adhkar|dhikr_popup|sunrise_soft) " && seen_reminder=1
    counter_on || continue
    phase=$(counter_phase)
    [ -n "$phase" ] || note "  the counter is on, but its log line is missing"
    [ -n "$phase" ] || continue
    if [ $phase = before ] && [ $got_before = 0 ]; then counter_shots before; got_before=1; note "prayer counter shown (before the adhan)"; fi
    if [ $phase = after ] && [ $got_after = 0 ]; then counter_shots after; got_after=1; note "prayer counter shown (after the adhan)"; fi
    [ $got_before = 1 ] && [ $got_after = 1 ] && break
  done
  [ $got_before = 1 ] || note "the counter before the adhan never showed while the clock moved"
  [ $got_after = 1 ] || note "the counter after the adhan never showed while the clock moved"
  adb shell cmd uimode night no >/dev/null 2>&1 || true
  adb shell cmd locale set-app-locales $PKG --locales "" >/dev/null 2>&1 || true
  if [ $seen_reminder = 1 ]; then note "reminders shown when the clock reached them"; else note "WRONG: no reminder shown when the clock reached the alarm"; salah_bad=1; fi
  read -r n_alarms next_ms < <(salah_alarms)
  note "after the reminders: $n_alarms alarm, next at $(TZ=Africa/Cairo date -d @$((next_ms / 1000)) '+%F %H:%M') Cairo"
  adb shell settings put global auto_time 1
  adb shell date "$(date -u +%m%d%H%M%Y.%S)" >/dev/null 2>&1 || true
  adb unroot >/dev/null 2>&1 || true
  sleep 3; adb wait-for-device
else
  note "reminder check skipped: no root on this emulator"
fi
# From here on the hourly dhikr pop-up could land on a button the check is about to tap (it once did, opening the tasbih
# in place of the Shatibiyya's chapters): pop-ups stay in the shade for the rest of the run.
adb shell settings put global heads_up_notifications_enabled 0 >/dev/null 2>&1 || true
# Wake-ups over the run, for the battery report.
adb shell dumpsys alarm | tr -d '\r' | grep -A3 "u0a[0-9]*:$PKG\|$PKG +" | head -n 8 | while IFS= read -r l; do note "alarm stats: $l"; done
adb shell am start -n $PKG/$ACT >/dev/null; sleep 2
to_tabs Home

# Holding an ayah on the Mushaf page opens its copy and share options, with the ayah's text.
tap Home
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

# Riwayat Mushafs: choose Warsh, let its pack download from our repository, read a page, hold an ayah, then back to Hafs.
tap Home
if tap Mushaf; then
  sleep 3
  if tap Hafs; then
    sleep 1; shot en-riwaya-picker
    if tap "Warsh from Nafi'"; then
      ok=0
      for i in $(seq 1 45); do
        sleep 2; dump
        if python3 .github/scripts/find_node.py /tmp/ui.xml "Go to" >/dev/null; then ok=1; break; fi
      done
      if [ $ok = 1 ]; then
        note "Warsh Mushaf downloaded and open after about $((i * 2)) s"
        sleep 2; shot en-riwaya-warsh
        swipe 15 50 85 50; sleep 2; shot en-riwaya-warsh-next
        read -r W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -n 1 | tr -d '\r')
        adb shell input swipe $((W / 2)) $((H / 2)) $((W / 2)) $((H / 2)) 1000
        sleep 2; shot en-riwaya-hold; dump
        if python3 .github/scripts/find_node.py /tmp/ui.xml Copy >/dev/null; then note "holding a Warsh ayah: copy and share offered"
        else note "WRONG: holding a Warsh ayah didn't offer copy"; hijri_bad=1; fi
        adb shell input keyevent KEYCODE_BACK; sleep 1
        if tap "Go to" && tap "2. Al-Baqarah"; then
          sleep 2; shot en-riwaya-warsh-baqarah; dump
          if python3 .github/scripts/find_node.py /tmp/ui.xml "Tap a coloured word to see the Hafs reading" >/dev/null; then note "Warsh: words read differently from Hafs are coloured (legend shown)"
          else note "WRONG: no colour legend on the Warsh Mushaf"; hijri_bad=1; fi
          # Tap across the page until a coloured word opens its Hafs reading (an ayah tap opens the ayah instead).
          found=0
          for y in 30 36 42 48 54 60 66; do
            for x in 80 68 56 44 32 20; do
              adb shell input tap $((W * x / 100)) $((H * y / 100)); sleep 1; dump
              if python3 .github/scripts/find_node.py /tmp/ui.xml "Read differently from Hafs" >/dev/null; then found=1; break 2; fi
              python3 .github/scripts/find_node.py /tmp/ui.xml Copy >/dev/null && { adb shell input keyevent KEYCODE_BACK; sleep 1; }
            done
          done
          if [ $found = 1 ]; then
            shot en-riwaya-diff; note "Warsh: tapping a coloured word shows the Hafs reading"
            grep -o 'text="[^"]*"' /tmp/ui.xml | head -n 12 | while IFS= read -r l; do note "  $l"; done
            ob=$(grep -o 'text="Open bayt [0-9]*"' /tmp/ui.xml | head -n 1 | sed 's/^text="//; s/"$//')
            if [ -n "$ob" ] && tap "$ob"; then
              sleep 2; shot en-riwaya-bayt; dump
              if python3 .github/scripts/find_node.py /tmp/ui.xml Chapters >/dev/null; then note "Warsh: '$ob' opened the Shatibiyya at that bayt"
              else note "WRONG: '$ob' didn't open the Shatibiyya"; hijri_bad=1; fi
            else note "(this word has no Shatibiyya bayt link)"; fi
            adb shell input keyevent KEYCODE_BACK; sleep 1
          else note "WRONG: no tap on the Warsh page opened a word's Hafs reading"; hijri_bad=1; fi
        fi
        tap Warsh && tap "Qalun from Nafi'" && sleep 20 && shot en-riwaya-qalun
        # A word linked to the Shatibiyya, at a known place: Qalun page 592 (al-Ghashiyah), "لاغية" opens the
        # line after "لا تسمع"; Siraj al-Qari puts both at bayts 1108-1109.
        if tap "Go to"; then
          g=0
          for i in $(seq 1 40); do
            dump
            if xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "88. Al-Ghashiyah"); then adb shell input tap $xy; g=1; break; fi
            swipe 50 70 50 30; sleep 1
          done
          if [ $g = 1 ]; then
            sleep 2; shot en-riwaya-qalun-592
            ob=""
            for y in 58 60 62 64 66 68 70 72 74 76 78 80; do
              for x in 86 14; do
                adb shell input tap $((W * x / 100)) $((H * y / 100)); sleep 1; dump
                ob=$(grep -o 'text="Open bayt [0-9]*"' /tmp/ui.xml | head -n 1 | sed 's/^text="//; s/"$//')
                [ -n "$ob" ] && break 2
                if python3 .github/scripts/find_node.py /tmp/ui.xml "Read differently from Hafs" >/dev/null; then
                  sleep 2; dump; ob=$(grep -o 'text="Open bayt [0-9]*"' /tmp/ui.xml | head -n 1 | sed 's/^text="//; s/"$//')
                  [ -n "$ob" ] && break 2
                fi
                if python3 .github/scripts/find_node.py /tmp/ui.xml Close >/dev/null || python3 .github/scripts/find_node.py /tmp/ui.xml Copy >/dev/null; then
                  adb shell input keyevent KEYCODE_BACK; sleep 1
                fi
              done
            done
            if [ -n "$ob" ]; then
              shot en-riwaya-bayt-dialog; note "Qalun 88: a linked word offers '$ob'"
              grep -o 'text="Imam ash-Shatibi[^"]*"' /tmp/ui.xml | head -n 1 | while IFS= read -r l; do note "  $l"; done
              n=${ob##* }
              tap "$ob"; sleep 2; shot en-riwaya-bayt; dump
              if python3 .github/scripts/find_node.py /tmp/ui.xml Chapters >/dev/null && grep -q "text=\"$n\"" /tmp/ui.xml; then note "Qalun: '$ob' opened the Shatibiyya with bayt $n on screen"
              else note "WRONG: '$ob' didn't open the Shatibiyya at bayt $n"; hijri_bad=1; fi
              adb shell input keyevent KEYCODE_BACK; sleep 1
            else note "WRONG: no word on Qalun page 592 offered a Shatibiyya bayt"; hijri_bad=1; fi
          else note "WRONG: al-Ghashiyah not found in the Go to list"; shot en-riwaya-goto-list; hijri_bad=1; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
        fi
      else
        note "WRONG: the Warsh Mushaf didn't open within 90 s"; shot en-riwaya-not-ready; hijri_bad=1
      fi
      dump
      for b in Warsh Qalun; do python3 .github/scripts/find_node.py /tmp/ui.xml $b >/dev/null && tap $b && break; done
      tap "Hafs from 'Asim"; sleep 2; shot en-riwaya-back-hafs
    fi
  fi
  # The qira'at poems, from the bottom of the riwaya choice: Shatibiyya with its colours, Durra, Tayyiba with a footnote.
  if tap Hafs; then
    sleep 1; swipe 50 70 50 30; sleep 1; swipe 50 70 50 30; sleep 1
    if tap "The qira'at poems: Shatibiyya, Durra, Tayyiba"; then
      sleep 2; shot en-mutun-shatibiyya; dump
      if python3 .github/scripts/find_node.py /tmp/ui.xml "Red: code letters and readers' names" >/dev/null && python3 .github/scripts/find_node.py /tmp/ui.xml Chapters >/dev/null; then
        note "Shatibiyya open with its colour legend and chapters"
        grep -o 'text="[^"]*"' /tmp/ui.xml | head -n 14 | while IFS= read -r l; do note "  $l"; done
      else note "WRONG: the Shatibiyya didn't open with its legend and chapters"; hijri_bad=1; fi
      if tap Chapters; then sleep 1; shot en-mutun-chapters; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
      tap Durra && sleep 2 && shot en-mutun-durra
      if tap Tayyiba; then
        sleep 2; shot en-mutun-taiba
        if tap Bayt; then
          sleep 1; tap "Bayt number (1 to 1015)"; adb shell input text 54; sleep 1
          tap Go; sleep 2; shot en-mutun-taiba-54; dump
          if grep -q 'text="Footnote: ' /tmp/ui.xml; then note "Tayyiba bayt 54 shows the print's footnote"
          else note "WRONG: no footnote under Tayyiba bayt 54"; hijri_bad=1; fi
        fi
      fi
      adb shell input keyevent KEYCODE_BACK; sleep 1
    else
      note "WRONG: no row for the qira'at poems in the riwaya choice"; shot en-mutun-missing; hijri_bad=1
      adb shell input keyevent KEYCODE_BACK; sleep 1
    fi
  fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
fi

# Recitation: start listening for a few seconds (the emulator's microphone sends silence) and stop.
to_tabs Home
tap Home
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

# Hadith: download the books, open a book and a chapter, bookmark, share, similar texts, and search with and without
# tashkeel (the search is opened by a link into the app, since adb can't type Arabic).
hadith_search() { # $1: shot name; $2: query
  adb shell am start --activity-single-top -n $PKG/$ACT --es itqan.open "hadith-search:$(python3 -c 'import sys, urllib.parse; print(urllib.parse.quote(sys.argv[1]))' "$2")" >/dev/null
  sleep 5; shot "$1"; dump
  local r
  r=$(grep -o 'text="\(Results: [^"]*\|Showing the first [^"]*\|No results[^"]*\|النتائج: [^"]*\|يظهر أول [^"]*\|لا توجد نتائج[^"]*\)"' /tmp/ui.xml | head -n 1)
  note "hadith search '$2': ${r:-no result line}"
  [ -n "$r" ] || hadith_bad=1
}
# Taps the first node whose text starts with $1.
tap_prefix() {
  dump
  local xy
  xy=$(python3 - "$1" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
for n in ET.parse("/tmp/ui.xml").getroot().iter("node"):
    if (n.get("text") or "").startswith(sys.argv[1]):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
        if m:
            x1, y1, x2, y2 = map(int, m.groups()); print((x1 + x2) // 2, (y1 + y2) // 2); sys.exit(0)
sys.exit(1)
PY
) || { note "not found on screen: $1…"; return 1; }
  adb shell input tap $xy; sleep 2
}
hadith_bad=0
to_tabs Home
tap Hadith; sleep 1; shot en-hadith-download
if tap "Download the hadith books"; then
  t0=$(date +%s)
  for i in $(seq 1 60); do sleep 3; dump; grep -q 'text="Books"' /tmp/ui.xml && break; done
  if grep -q 'text="Books"' /tmp/ui.xml; then note "hadith books downloaded and ready after about $(( $(date +%s) - t0 )) s"; else note "WRONG: hadith books not ready after 180 s"; shot en-hadith-not-ready; hadith_bad=1; fi
else
  note "WRONG: no hadith download button"; hadith_bad=1
fi
shot en-hadith-home
if tap "Sahih al-Bukhari"; then
  shot en-hadith-book
  if tap Revelation; then
    sleep 1; shot en-hadith-section
    if has_text 'إِنَّمَا الْأَعْمَالُ بِالنِّيَّاتِ'; then note "Bukhari 1 shown with its tashkeel"; else note "WRONG: Bukhari 1 not shown"; hadith_bad=1; fi
    tap Bookmark && note "bookmarked Bukhari 1"
    if tap Share; then sleep 2; shot en-hadith-share; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
    if tap_prefix "Similar texts ("; then
      sleep 1; shot en-hadith-similar
      dump; n=$(grep -c 'text="\(Show in book\|In book\)"' /tmp/ui.xml || true)
      note "similar texts for Bukhari 1: ${n:-0} cards (the database has 5: Abu Dawud 2201, Tirmidhi 1647, Nasai 75, Ibn Majah 4227, Nawawi 1)"
      swipe 50 80 50 25; sleep 1; shot en-hadith-similar2
      adb shell input keyevent KEYCODE_BACK; sleep 1
    else hadith_bad=1; fi
  else hadith_bad=1; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
else hadith_bad=1; fi
if tap Bookmarks; then
  shot en-hadith-bookmarks
  if has_text 'إِنَّمَا الْأَعْمَالُ'; then note "the bookmark is listed"; else note "WRONG: bookmark not listed"; hadith_bad=1; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
fi
shot en-hadith-home-after
# The hadith of the day on Home, now that the books are on the phone.
to_tabs Home; tap Home; sleep 1
for i in 1 2 3; do swipe 50 80 50 30; sleep 1; done
shot en-home-daily; dump
if grep -q 'text="Sahih al-Bukhari, no\. [0-9]*"\|text="Sahih Muslim, no\. [0-9]*"' /tmp/ui.xml; then note "Home: hadith of the day $(grep -o 'text="Sahih [^"]*, no\. [0-9]*"' /tmp/ui.xml | head -n 1)"
else note "WRONG: no hadith of the day on Home after the download"; hadith_bad=1; fi
hadith_search en-hadith-search-plain "الأعمال بالنيات"
hadith_search en-hadith-search-tashkeel "بِالنِّيَّاتِ"
hadith_search en-hadith-search-wrong "بُالنِّيَّاتِ"
hadith_search en-hadith-search-prefix "صلاة الج"
hadith_search en-hadith-search-many "قال"
adb shell input keyevent KEYCODE_BACK; sleep 1

# Musnad Ahmad and al-Darimi (a second download on the hadith home page), the narrators (Taqrib al-Tahdhib) and a
# hadith's chain matched to them.
to_tabs Home
tap Hadith; sleep 1
for i in 1 2 3 4 5; do dump; grep -q 'text="Download both books"' /tmp/ui.xml && break; swipe 50 80 50 25; sleep 1; done
shot en-hadith-more-card
if tap "Download both books"; then
  t0=$(date +%s)
  for i in $(seq 1 60); do sleep 3; dump; grep -q 'text="Download both books"\|text="Downloading\|text="Getting it ready' /tmp/ui.xml || break; done
  for i in 1 2 3 4 5; do dump; grep -q 'text="Musnad Ahmad"' /tmp/ui.xml && break; swipe 50 80 50 25; sleep 1; done
  if grep -q 'text="Musnad Ahmad"' /tmp/ui.xml; then note "Musnad Ahmad and al-Darimi ready after about $(( $(date +%s) - t0 )) s"; else note "WRONG: Musnad Ahmad not listed"; hadith_bad=1; fi
  shot en-hadith-home-more
  if tap "Musnad Ahmad"; then
    shot en-hadith-ahmad
    dump; first=$(grep -o 'text="مسند [^"]*"' /tmp/ui.xml | head -n 1 | sed 's/text="//;s/"$//')
    if [ -n "$first" ] && tap "$first"; then sleep 2; shot en-hadith-ahmad-section; fi
    adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
  else hadith_bad=1; fi
  for i in 1 2 3 4 5; do dump; grep -q 'text="Sunan ad-Darimi"' /tmp/ui.xml && break; swipe 50 80 50 40; sleep 1; done
  if tap "Sunan ad-Darimi"; then shot en-hadith-darimi; adb shell input keyevent KEYCODE_BACK; sleep 1; else hadith_bad=1; fi
else
  note "WRONG: no download button for Musnad Ahmad and al-Darimi"; hadith_bad=1
fi
hadith_search en-hadith-search-ahmad "الأعمال بالنية"
# Results come in the order of the books, so Musnad Ahmad's are further down.
for i in $(seq 1 30); do dump; grep -q 'Musnad Ahmad ·' /tmp/ui.xml && break; swipe 50 85 50 15; sleep 1; done
if grep -q 'Musnad Ahmad ·' /tmp/ui.xml; then note "the search finds Musnad Ahmad"; shot en-hadith-search-ahmad-found; else note "WRONG: the search doesn't show Musnad Ahmad"; hadith_bad=1; fi
adb shell input keyevent KEYCODE_BACK; sleep 1

narrator_search() { # $1: shot name; $2: query
  adb shell am start --activity-single-top -n $PKG/$ACT --es itqan.open "narrator-search:$(python3 -c 'import sys, urllib.parse; print(urllib.parse.quote(sys.argv[1]))' "$2")" >/dev/null
  sleep 4; shot "$1"; dump
  local r
  r=$(grep -o 'text="\(Results: [^"]*\|No entry[^"]*\)"' /tmp/ui.xml | head -n 1)
  note "narrator search '$2': ${r:-no result line}"
}
narrator_search en-narrators-card "حجاج بن منهال"
if tap "Download the narrators"; then
  for i in $(seq 1 40); do sleep 3; dump; grep -q 'text="Download the narrators"\|text="Downloading\|text="Getting it ready' /tmp/ui.xml || break; done
  sleep 2
fi
narrator_search en-narrators-hajjaj "حجاج بن منهال"
grep -q 'text="Results: ' /tmp/ui.xml || { note "WRONG: no narrator found"; hadith_bad=1; }
if tap_prefix "حجاج بن المنهال"; then
  shot en-narrator-hajjaj
  if has_text "Ibn Hajar's verdict"; then note "the narrator page shows Ibn Hajar's verdict"; else note "WRONG: no verdict on the narrator page"; hadith_bad=1; fi
  # 1.9.4: the book symbols are explained from the Taqrib's own introduction.
  for i in 1 2 3 4; do has_text "introduction of Taqrib al-Tahdhib" && break; adb shell input swipe 540 1500 540 700 400; sleep 1; done
  shot en-narrator-hajjaj-symbols
  if has_text "introduction of Taqrib al-Tahdhib"; then note "the narrator card explains the symbols from the Taqrib's introduction"; else note "WRONG: no symbol key on the narrator card"; hadith_bad=1; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
else hadith_bad=1; fi
narrator_search en-narrators-sufyan "سفيان بن عيينة"
narrator_search en-narrators-none "زززز"
# Back to the hadith home page (the tab keeps its own pages).
for i in 1 2 3 4; do dump; grep -q 'text="Bookmarks"' /tmp/ui.xml && break; adb shell input keyevent KEYCODE_BACK; sleep 1; done
swipe 50 25 50 80; sleep 1
# A hadith's own page (1.7.0): the narrators coloured in the text, then its five tabs. The sharh of al-Bukhari (Fath
# al-Bari, 8 MB) downloads from its card; the narrators tab opens a narrator's page with its own tabs, where Tahdhib
# al-Tahdhib and al-Kashif download.
wait_pack() { # waits until a download card's button and progress are gone
  local i
  for i in $(seq 1 60); do sleep 3; dump; grep -q "text=\"$1\"\|text=\"Downloading\|text=\"Getting it ready" /tmp/ui.xml || return 0; done
  note "WRONG: '$1' still downloading after 180 s"; hadith_bad=1
}
if tap "Sahih al-Bukhari" && tap Revelation; then
  if tap "Sharh and takhrij"; then
    sleep 2; shot en-hadith-page
    # 1.7.2: holding the hadith opens it whole with its source to copy or share (as an ayah in the Mushaf).
    dump
    if xy=$(python3 -I - /tmp/ui.xml <<'PY'
import re, sys, xml.etree.ElementTree as ET
for n in ET.parse(sys.argv[1]).getroot().iter("node"):
    if "إِنَّمَا الْأَعْمَالُ" in (n.get("text") or ""):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds", "")))
        print((x1 + x2) // 2, y1 + (y2 - y1) // 3)
        break
else:
    sys.exit(1)
PY
    ); then
      adb shell input swipe $xy $xy 1500; sleep 1; dump; shot en-hadith-hold
      if grep -q 'text="Copy"' /tmp/ui.xml && grep -q 'text="Share"' /tmp/ui.xml && grep -q 'text="Sahih al-Bukhari · ' /tmp/ui.xml; then
        note "holding the hadith opens it with its source to copy or share"
        tap Copy; sleep 1
      else note "WRONG: holding the hadith opens no copy and share"; hadith_bad=1; fi
      crashed && { note "WRONG: crash after selecting the hadith text"; hadith_bad=1; }
    else note "WRONG: the hadith text is not on the page"; hadith_bad=1; fi
    if has_text "Download the commentary"; then
      tap "Download the commentary"; t0=$(date +%s); wait_pack "Download the commentary"
      note "Fath al-Bari ready after about $(( $(date +%s) - t0 )) s"
    fi
    sleep 1; shot en-hadith-sharh
    if has_text "Fath al-Bari"; then note "the sharh tab shows Fath al-Bari"; else note "WRONG: no Fath al-Bari on the sharh tab"; hadith_bad=1; fi
    swipe 50 80 50 25; sleep 1; shot en-hadith-sharh2
    # 1.7.2: the sharh is selected with Android's own text selection (Copy, Select all), not an app pop-up.
    dump
    if xy=$(python3 -I - /tmp/ui.xml <<'PY'
import re, sys, xml.etree.ElementTree as ET
best = None
for n in ET.parse(sys.argv[1]).getroot().iter("node"):
    t = n.get("text") or ""
    b = list(map(int, re.findall(r"\d+", n.get("bounds", "") or "0 0 0 0")))
    if len(t) > 80 and len(b) == 4 and b[3] - b[1] > 60 and (best is None or len(t) > best[0]):
        best = (len(t), b)
if best is None:
    sys.exit(1)
x1, y1, x2, y2 = best[1]
print((x1 + x2) // 2, y1 + (y2 - y1) // 2)
PY
    ); then
      adb shell input swipe $xy $xy 1500; sleep 1; dump; shot en-sharh-select
      # Android's floating Copy / Select all bar is a window of its own that the dump doesn't include: look for it in
      # the window list, and otherwise in the screenshot.
      if grep -q 'text="Select all"\|content-desc="Select all"' /tmp/ui.xml || adb shell dumpsys window windows | grep -qi 'PopupWindow\|FloatingToolbar'; then
        note "holding the sharh selects its text and shows Android's Copy bar"
      else note "holding the sharh: Android's Copy bar is not in the window list; see en-sharh-select"; fi
      tap Sharh || true; sleep 1
      crashed && { note "WRONG: crash after selecting the sharh"; hadith_bad=1; }
    else note "WRONG: no sharh paragraph on screen"; hadith_bad=1; fi
    swipe 50 25 50 80; sleep 1
    if tap Takhrij; then sleep 2; shot en-hadith-takhrij; swipe 50 80 50 30; sleep 1; shot en-hadith-takhrij2; swipe 50 30 50 80; sleep 1; else hadith_bad=1; fi
    if tap Ruling; then sleep 1; shot en-hadith-ruling; else hadith_bad=1; fi
    if tap Notes; then sleep 1; shot en-hadith-notes; else hadith_bad=1; fi
    if tap Narrators; then
      sleep 2; swipe 50 80 50 40; sleep 1; shot en-isnad-pack
      if has_text "Download narrators of the chains"; then
        tap "Download narrators of the chains"; t0=$(date +%s); wait_pack "Download narrators of the chains"
        note "narrators of the chains ready after about $(( $(date +%s) - t0 )) s"
      fi
      sleep 2; swipe 50 40 50 85; sleep 1; shot en-hadith-coloured; swipe 50 80 50 40; sleep 1; shot en-isnad
      # Bukhari 1: all six narrators are settled by Tahdhib al-Kamal, al-Humaydi first and 'Umar last.
      if has_text "عبد الله بن الزبير بن عيسى" && has_text "سفيان بن عيينة" && { swipe 50 80 50 30; sleep 1; shot en-isnad3; has_text "عمر بن الخطاب"; }; then
        note "the chain of Bukhari 1 is settled from Tahdhib al-Kamal"
      else note "WRONG: Bukhari 1's chain is not settled"; hadith_bad=1; fi
      if has_text "Closest entry\|narrators named"; then note "WRONG: a guess is shown in the chain"; hadith_bad=1; fi
      swipe 50 30 50 80; sleep 1
      if tap_prefix "عبد الله بن الزبير بن عيسى"; then
        sleep 2; shot en-narrator-card
        if tap "Scholars' sayings"; then
          sleep 1; shot en-narrator-sayings
          if tap "Download Tahdhib and al-Kashif"; then t0=$(date +%s); wait_pack "Download Tahdhib and al-Kashif"; note "Tahdhib and al-Kashif ready after about $(( $(date +%s) - t0 )) s"; fi
          sleep 1; shot en-narrator-sayings2
          if has_text "al-Kashif" || has_text "Tahdhib al-Tahdhib"; then note "the sayings tab shows al-Kashif or Tahdhib"; else note "WRONG: no Kashif or Tahdhib on the sayings tab"; hadith_bad=1; fi
          swipe 50 80 50 25; sleep 1; shot en-narrator-sayings3
          swipe 50 25 50 85; sleep 1; swipe 50 25 50 85; sleep 1
        else hadith_bad=1; fi
        if tap Sources; then
          sleep 1; shot en-narrator-sources
          for i in 1 2 3; do has_text "Tahdhib al-Kamal (al-Mizzi)" && break; swipe 50 80 50 30; sleep 1; done
          if has_text "Tahdhib al-Kamal (al-Mizzi)"; then note "the sources tab shows al-Mizzi's entry"; shot en-narrator-kamal; else note "WRONG: no al-Mizzi entry on the sources tab"; hadith_bad=1; fi
        else hadith_bad=1; fi
        if has_text "OpenITI\|CC BY"; then note "WRONG: a licence line on the narrator page"; hadith_bad=1; fi
        adb shell input keyevent KEYCODE_BACK; sleep 1
        swipe 50 80 50 30; sleep 1; shot en-isnad2
      else note "WRONG: no narrator row to open in Bukhari 1"; hadith_bad=1; fi
      # 1.7.2: with the narrator links downloaded, each related narration in the takhrij shows where the chains meet.
      for i in 1 2 3; do swipe 50 30 50 85; sleep 1; done
      if tap Takhrij; then
        sleep 2; met=""
        for i in 1 2 3 4 5; do dump; met=$(grep -o 'text="The chains meet at: [^"]*"' /tmp/ui.xml | head -1); [ -n "$met" ] && break; swipe 50 80 50 35; sleep 1; done
        shot en-takhrij-meet
        if [ -n "$met" ]; then note "takhrij meeting point: $met"; else note "WRONG: no meeting point in the takhrij of Bukhari 1"; hadith_bad=1; fi
      else hadith_bad=1; fi
    else hadith_bad=1; fi
  else note "WRONG: no Sharh and takhrij button"; hadith_bad=1; fi
fi
crashed && { note "WRONG: crash on the hadith page"; hadith_bad=1; }
to_tabs Home

# One page for every source and licence (1.7.1): Settings, About, sources and licences.
tap Home
if tap Settings; then
  for i in 1 2 3 4 5 6 7 8; do has_text "About, sources and licences" && break; swipe 50 80 50 25; sleep 1; done
  if tap "About, sources and licences"; then
    sleep 1; shot en-about
    about_src=0; has_text "Sources and licences" && about_src=1
    for i in 1 2 3 4 5 6 7 8 9 10; do has_text "Narrators of the chains" && break; swipe 50 80 50 25; sleep 1; done
    if [ "$about_src" = 1 ] || has_text "Sources and licences" || has_text "Narrators of the chains"; then shot en-about-sources; note "the about page lists the sources"; else note "WRONG: no sources on the about page"; hadith_bad=1; fi
  else note "WRONG: no About, sources and licences in the settings"; hadith_bad=1; fi
  to_tabs Home
fi

# Every download in one place (1.7.2): Settings, Downloads. Each section shows, a small sharh book downloads from its row,
# and the reciters have their own button.
tap Home
if tap Settings; then
  for i in 1 2 3 4 5 6 7 8; do has_text 'text="Open downloads"' && break; swipe 50 80 50 25; sleep 1; done
  if tap "Open downloads"; then
    sleep 3; shot en-downloads; dump
    if grep -q 'text="Download all books and models (\|text="All books and models are on the phone.\|text="Downloading [0-9]* of ' /tmp/ui.xml && grep -q 'text="Quran and recitation"' /tmp/ui.xml; then
      note "the downloads page shows the download-all button and the Quran section"
    else note "WRONG: the downloads page lacks its download-all button or Quran section"; hadith_bad=1; fi
    # 1.9.0.1: "Download all books and models" crashed 1.9.0 (it looked for the removed accurate model). Tap it, see the
    # queue start, then stop it.
    label=$(grep -o 'text="Download all books and models ([^"]*)"' /tmp/ui.xml | head -n 1 | sed 's/^text="//; s/"$//')
    if [ -n "$label" ] && tap "$label"; then
      sleep 3; shot en-downloads-all; dump
      if crashed; then note "WRONG: download all crashed the app"; hadith_bad=1
      elif grep -q 'text="Downloading [0-9]* of [0-9]*' /tmp/ui.xml; then note "download all starts its queue without a crash"
      else note "download all: no queue line after 3 s (see en-downloads-all), and no crash"; fi
      tap Stop || true
      sleep 2
    else note "download all: no button (everything already on the phone)"; fi
    found=0
    for i in 1 2 3 4 5 6 7 8 9 10; do has_text "Download al-Sindi on al-Nasa" && { found=1; break; }; swipe 50 80 50 30; sleep 1; done
    if [ "$found" = 1 ] && tap "Download al-Sindi on al-Nasa'i"; then
      sleep 2; shot en-downloads-row
      done_dl=0
      for i in $(seq 1 30); do dump; grep -q "Delete al-Sindi on al-Nasa" /tmp/ui.xml && { done_dl=1; break; }; sleep 3; done
      if [ "$done_dl" = 1 ]; then note "a sharh book downloads from its row on the downloads page"
      else note "WRONG: the sharh book did not finish downloading from its row"; hadith_bad=1; fi
      shot en-downloads-done
    else note "the sharh row was already on the phone or not found (see en-downloads)"; fi
    for i in 1 2 3 4 5 6 7 8 9 10 11 12; do has_text 'text="Download all reciters"' && break; swipe 50 80 50 25; sleep 1; done
    # A fling can carry the button past between two looks: if so, come back up in short steps.
    for i in 1 2 3 4 5 6 7 8; do has_text 'text="Download all reciters"' && break; swipe 50 30 50 60; sleep 1; done
    shot en-downloads-reciters
    if has_text 'text="Download all reciters"'; then note "the reciters section shows on the downloads page"; else note "WRONG: no reciters on the downloads page"; hadith_bad=1; fi
    # Short swipes so a fling can't carry the heading past between two looks; if the end of the page comes first,
    # look back up.
    for i in $(seq 1 40); do has_text 'text="Whole-surah recitations"' && break; swipe 50 75 50 45; sleep 1; done
    has_text 'text="Whole-surah recitations"' || for i in $(seq 1 40); do has_text 'text="Whole-surah recitations"' && break; swipe 50 45 50 75; sleep 1; done
    shot en-downloads-whole
    if has_text 'text="Whole-surah recitations"'; then note "the whole-surah recitations have their own section on the downloads page"
    else note "WRONG: no whole-surah section on the downloads page"; hadith_bad=1; fi
  else note "WRONG: no Downloads in the settings"; hadith_bad=1; fi
  crashed && { note "WRONG: crash on the downloads page"; hadith_bad=1; }
  to_tabs Home
fi

# Whole-surah recitations (1.8.1): pick one in Settings, then the Mushaf's listen button downloads the page's surah from
# our repository and plays it whole. Then back to an ayah-by-ayah reciter.
tap Home
if tap Settings; then
  for i in 1 2 3 4 5 6 7 8; do has_text 'text="Reciter for listening"' && break; swipe 50 80 50 25; sleep 1; done
  if tap "Reciter for listening"; then
    sleep 1
    for i in $(seq 1 12); do has_text 'text="Whole surahs"' && break; swipe 50 70 50 35; sleep 1; done
    # The section's title can show with its reciters still below the dialog's edge: scroll on until one is in view.
    for i in 1 2 3 4 5 6; do has_text 'text="Abdul Rashid Sufi"' && break; swipe 50 70 50 45; sleep 1; done
    shot en-reciters-whole
    if tap "Abdul Rashid Sufi"; then
      note "a whole-surah recitation chosen in Settings"
      to_tabs Home
      if tap Mushaf; then
        sleep 3
        if tap "Listen to the page"; then
          heard=0
          for i in $(seq 1 60); do
            sleep 2; dump
            if grep -q ', whole surah"' /tmp/ui.xml; then heard=1; break; fi
            [ $i = 3 ] && shot en-whole-loading
          done
          shot en-whole-playing
          if [ $heard = 1 ]; then note "the page's surah downloaded from our repository and plays whole after about $((i * 2)) s"
          else note "WRONG: the whole-surah recitation didn't start within 120 s"; hijri_bad=1; fi
          tap Stop
        fi
        adb shell input keyevent KEYCODE_BACK; sleep 1
      fi
      to_tabs Home
      if tap Settings; then
        for i in 1 2 3 4 5 6 7 8; do has_text 'text="Reciter for listening"' && break; swipe 50 80 50 25; sleep 1; done
        tap "Reciter for listening" && sleep 1 && tap "Mahmoud Khalil Al-Husary"
      fi
    else note "WRONG: no whole-surah recitation in the reciter list"; hijri_bad=1; fi
  fi
  crashed && { note "WRONG: crash with a whole-surah recitation"; hijri_bad=1; }
  to_tabs Home
fi

# Quran search, opened the same way; tapping a result opens its Mushaf page with the ayah marked.
quran_search() { # $1: shot name; $2: query; $3: the result to tap, for example 2:255 (optional)
  adb shell am start --activity-single-top -n $PKG/$ACT --es itqan.open "quran-search:$(python3 -c 'import sys, urllib.parse; print(urllib.parse.quote(sys.argv[1]))' "$2")" >/dev/null
  sleep 5; shot "$1"; dump
  local r
  r=$(grep -o 'text="\(Results: [^"]*\|Showing the first [^"]*\|No results[^"]*\|النتائج: [^"]*\|يظهر أول [^"]*\|لا توجد نتائج[^"]*\)"' /tmp/ui.xml | head -n 1)
  note "quran search '$2': ${r:-no result line}"
  [ -n "$r" ] || hadith_bad=1
  if [ -n "${3:-}" ]; then
    if tap_prefix "$3"; then sleep 2; shot "$1-page"; else note "WRONG: quran search '$2' has no result $3 to tap"; hadith_bad=1; fi
  fi
}
quran_search en-quran-search-kursi "الله لا إله إلا هو الحي القيوم" "2:255"

# Tafsir: the button beside the moon shows the chosen book page by page; a book downloads from its card. Swiping turns
# the pages, Back returns to the Mushaf on the same page, and holding an ayah opens it with its tafsir.
hold() { # $1 $2: where, in percent of the screen as it is turned now
  local w=$W h=$H
  [ "${LAND:-0}" = 1 ] && { w=$H; h=$W; }
  adb shell input swipe $((w*$1/100)) $((h*$2/100)) $((w*$1/100)) $((h*$2/100)) 1200
}
wait_gone() { # $1: a pattern; waits up to 90 s for it to leave the screen
  local i
  for i in $(seq 1 30); do dump; grep -q "$1" /tmp/ui.xml || return 0; sleep 3; done
  return 1
}
tafsir_bad=0
if tap "Tafsir beside the pages"; then
  sleep 2; shot en-tafsir-card
  if tap "I'rab" && tap "Download I'rab"; then
    if wait_gone 'text="\(Download I'"'"'rab\|Downloading[^"]*\|Getting it ready…\|Opening…\)"'; then
      sleep 2; shot en-tafsir-page; dump
      n=$(grep -o 'text="[^"]*, ayahs\? [^"]*"' /tmp/ui.xml | wc -l)
      note "tafsir page: $n ayah headers on screen: $(grep -o 'text="[^"]*, ayahs\? [^"]*"' /tmp/ui.xml | head -n 3 | tr '\n' ' ')"
      [ "$n" -gt 0 ] || { note "WRONG: no tafsir on the page"; tafsir_bad=1; }
      swipe 50 75 50 30; sleep 1; shot en-tafsir-scrolled
      swipe 15 50 85 50; sleep 2; shot en-tafsir-next-page; dump
      note "tafsir next page: $(grep -o 'text="[^"]*, ayahs\? [^"]*"' /tmp/ui.xml | head -n 2 | tr '\n' ' ')"
    else note "WRONG: the i'rab download didn't finish"; tafsir_bad=1; fi
  elif has_text 'text="I'"'"'rab"'; then
    # Download all (tried earlier on the downloads page) may already have put I'rab on the phone: then its page shows
    # at once, with no download button.
    sleep 2; shot en-tafsir-page; dump
    n=$(grep -o 'text="[^"]*, ayahs\? [^"]*"' /tmp/ui.xml | wc -l)
    if [ "$n" -gt 0 ]; then note "I'rab was already on the phone and shows $n ayah headers"
    else note "WRONG: I'rab shows neither a download button nor its text"; tafsir_bad=1; fi
  else note "WRONG: no I'rab tab beside the pages"; tafsir_bad=1; fi
  if tap "Back to the Mushaf pages"; then sleep 2; shot en-tafsir-back-to-mushaf; else note "WRONG: no way back to the Mushaf pages"; tafsir_bad=1; fi
  hold 50 45; sleep 3; shot en-tafsir-hold; dump
  if grep -q "text=\"I'rab al-Quran (Tafsir Center)\"" /tmp/ui.xml; then note "holding an ayah shows its tafsir"
  else note "WRONG: holding an ayah shows no tafsir"; tafsir_bad=1; fi
  if tap "Next ayah"; then sleep 2; shot en-tafsir-hold-next; fi
  if tap "Al-Sa'di"; then sleep 2; shot en-tafsir-hold-saadi; fi
  if tap "Download Al-Sa'di"; then
    if wait_gone 'text="\(Download Al-Sa'"'"'di\|Downloading[^"]*\|Getting it ready…\|Opening…\)"'; then sleep 2; shot en-tafsir-hold-saadi-text
    else note "WRONG: the Sa'di download didn't finish"; tafsir_bad=1; fi
  fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
else note "WRONG: no Tafsir beside the pages"; tafsir_bad=1; fi
adb shell input keyevent KEYCODE_BACK; sleep 1
quran_search en-quran-search-many "يا أيها الذين آمنوا"
quran_search en-quran-search-tashkeel "ٱلصَّلَوٰةَ"
quran_search en-quran-search-hamza "شيء"
quran_search en-quran-search-none "قثقثقث"
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
if [ "$hadith_bad" = 1 ]; then salah_bad=1; fi

adb shell cmd locale set-app-locales $PKG --locales ar || true
sleep 3
gallery ar-widget-sizes false
gallery ar-widget-sizes-dark true
walk ar-light "${AR[@]}"
to_tabs "الرئيسية"
tap "الحديث"; sleep 1; shot ar-hadith-home
if tap "صحيح البخاري"; then shot ar-hadith-book; tap "كتاب بدء الوحي" && { sleep 1; shot ar-hadith-section; adb shell input keyevent KEYCODE_BACK; sleep 1; }; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
hadith_search ar-hadith-search "إنما الأعمال"
adb shell input keyevent KEYCODE_BACK; sleep 1
quran_search ar-quran-search "قل هو الله أحد" "١١٢:١"
# The i'rab of an ayah, held down on its page.
# The whole-Mushaf banner (started by Download all) can push the page down, so a surah's header may sit at 45%: try a
# few heights until the ayah's sheet opens.
for y in 45 30 60 70 25; do hold 50 $y; sleep 3; dump; has_text 'text="الإعراب"' && break; done
shot ar-tafsir-hold
tap "الإعراب"; sleep 2; shot ar-tafsir-irab; dump
if grep -q 'text="إعراب القرآن (مركز تفسير)"' /tmp/ui.xml; then note "holding an ayah shows its i'rab"; else note "WRONG: no i'rab on the held ayah"; tafsir_bad=1; fi
if tap "ابن كثير"; then sleep 2; shot ar-tafsir-ibnkathir-card; fi
if tap "السعدي"; then sleep 3; shot ar-tafsir-saadi; fi
adb shell input keyevent KEYCODE_BACK; sleep 1
if tap "التفسير بجوار الصفحات"; then sleep 3; shot ar-tafsir-page; tap "العودة إلى صفحات المصحف"; sleep 1; else note "WRONG: no Arabic Tafsir beside the pages"; tafsir_bad=1; fi
adb shell input keyevent KEYCODE_BACK; sleep 1
if [ "$tafsir_bad" = 1 ]; then salah_bad=1; fi

# Sample counts for a year, only for the statistics screenshots (the checks above used real taps).
rm -f /tmp/dhikr-seed.db
python3 .github/scripts/dhikr_seed.py /tmp/dhikr-seed.db "$(adb shell date +%F | tr -d '\r')"
adb shell am force-stop $PKG
adb exec-in run-as $PKG sh -c 'cat > databases/dhikr.db' < /tmp/dhikr-seed.db
adb shell run-as $PKG rm -f databases/dhikr.db-journal
adb shell am start -n $PKG/$ACT >/dev/null; sleep 4
note "the Arabic statistics screenshots use a year of sample counts"

adb shell cmd uimode night yes
sleep 3
walk ar-dark "${AR[@]}"
to_tabs "الرئيسية"
tap "الأذكار"; sleep 1; shot ar-dark-adhkar-stats
if tap "إحصاء الأذكار"; then
  sleep 1; shot ar-dark-stats-week; swipe 50 80 50 30; sleep 1; shot ar-dark-stats-week2; swipe 50 30 50 80; sleep 1
  tap "الشهر"; sleep 1; shot ar-dark-stats-month
  tap "السنة"; sleep 1; shot ar-dark-stats-year
  tap "اليوم"; sleep 1; shot ar-dark-stats-day
  dump; if grep -q 'text="الأكثر ذكرًا"' /tmp/ui.xml; then note "Arabic statistics: the adhkar said most are listed"; else note "WRONG: Arabic statistics show no list"; salah_bad=1; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
else note "WRONG: no dhikr statistics card in the Arabic Adhkar tab"; salah_bad=1; fi
if tap "المسبحة"; then
  tap "حر"; sleep 1; shot ar-dark-tasbih-free
  if tap "تغيير الذكر"; then shot ar-dark-tasbih-pick; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
fi
to_tabs "الرئيسية"
if tap "الإعدادات"; then
  for i in 1 2 3 4 5 6 7 8 9 10; do dump; python3 .github/scripts/find_node.py /tmp/ui.xml "النسخ الاحتياطي" >/dev/null && break; swipe 50 80 50 30; sleep 1; done
  if tap "النسخ الاحتياطي"; then shot ar-dark-backup; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
fi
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
# 1.9.9: both tashkeel models are kept on the phone (the chosen one, then the other), so switching needs no download.
models=$(adb shell run-as $PKG ls files/harakat 2>/dev/null | tr -d '\r' | tr '\n' ' ')
if echo "$models" | grep -q 'itqan-student-v3-int8.onnx' && echo "$models" | grep -q 'tajweed-v2-int8.onnx'; then
  note "both tashkeel models are on the phone: $models"
else note "WRONG: both tashkeel models should be on the phone (files: ${models:-none})"; hijri_bad=1; fi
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
if [ "${salah_bad:-0}" = 1 ]; then status=1; fi
ls "$OUT" | wc -l | xargs -I{} echo "{} screenshots"
echo "::notice title=UI check::$(sed 's/%/%25/g' /tmp/ui.txt | awk '{printf "%s%s", (NR>1 ? "%0A" : ""), $0}')"
exit $status
