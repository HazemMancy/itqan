#!/usr/bin/env bash
# A short look at chosen screens on the emulator, for one question at a time (the full walk is ui-check.sh).
# Now: free recitation on the Mushaf page, and two facing pages, at true landscape and tablet sizes (the screen size
# is set with "wm size", so the app gets a real landscape or tablet configuration): the Hafs Mushaf, the Qalun Mushaf,
# Hide mode, and free recitation drawn from a made-up take by a debug screen.
set -u
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots
mkdir -p "$OUT"
: > /tmp/ui.txt
note() { echo "$*"; echo "$*" >> /tmp/ui.txt; }
adb logcat -c || true
adb install -r -g app/build/outputs/apk/debug/*x86_64*.apk 2>/dev/null || adb install -r -g "$(ls app/build/outputs/apk/debug/*.apk | head -n 1)"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell pm grant $PKG android.permission.RECORD_AUDIO || true
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
adb shell settings put system accelerometer_rotation 0
W=1080; H=2400
size() { read -r W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -n 1 | tr -d '\r'); W=${W:-1080}; H=${H:-2400}; }
swipe() { adb shell input swipe $((W*$1/100)) $((H*$2/100)) $((W*$3/100)) $((H*$4/100)) 300; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
tap() {
  dump
  if grep -q "t responding" /tmp/ui.xml; then local c; c=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Close app") && adb shell input tap $c; sleep 2; dump; fi
  local xy; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1") || { note "not found: $1"; return 1; }
  adb shell input tap $xy; sleep 2
}
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
clear_dialogs() {
  local i
  for i in 1 2 3 4 5 6; do
    dump
    grep -q "t responding" /tmp/ui.xml && { tap "Close app" || adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    grep -q 'text="I understand"' /tmp/ui.xml && { tap "I understand"; continue; }
    grep -q 'text="فهمت"' /tmp/ui.xml && { tap "فهمت"; continue; }
    grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && { adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    break
  done
}
open_app() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 5; clear_dialogs; }

# First opening: the battery question and the tashkeel notice, in English, then the Mushaf's layout is read.
# (A new install opens in Arabic whatever is set before, so English is set after it.)
open_app
sleep 20
adb shell cmd locale set-app-locales $PKG --locales en || true
open_app
note "language: $(adb shell cmd locale get-app-locales $PKG | tr -d '\r')"
# The city picker: the place from the emulator's location (Cairo, so Egypt is the reader's country), then the list
# with nothing typed, a governorate's name typed, and the list in Arabic.
tap Home; tap Prayer
if tap "Set place"; then
  if tap "Use my location"; then
    for i in $(seq 1 8); do adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1; sleep 3; has_text 'text="Cairo' && break; done
  fi
  if tap "Pick a city"; then
    sleep 3; shot cities-en; swipe 50 80 50 25; sleep 1; shot cities-en2
    tap "Search a city in English or Arabic"; adb shell input text "New%sValley"; sleep 2; shot cities-new-valley
    adb shell input keyevent KEYCODE_BACK; sleep 1
  else note "WRONG: no Pick a city"; fi
fi
adb shell cmd locale set-app-locales $PKG --locales ar || true
open_app
tap "الرئيسية"; tap "الصلاة"
for i in 1 2 3 4 5; do has_text 'text="إعدادات الصلاة"' && break; swipe 50 80 50 35; sleep 1; done
tap "إعدادات الصلاة"; sleep 2
if tap "اختر مدينة"; then sleep 3; shot cities-ar; swipe 50 80 50 25; sleep 1; shot cities-ar2; swipe 50 80 50 25; sleep 1; shot cities-ar3; fi
adb shell cmd locale set-app-locales $PKG --locales en || true
open_app

# The Qalun Mushaf is downloaded once, at the phone size.
tap Home; tap Mushaf; sleep 3
if tap Hafs && tap "Qalun from Nafi'"; then
  for i in $(seq 1 30); do sleep 3; dump; grep -q 'text="Download the Mushaf"\|Downloading' /tmp/ui.xml || break; done
  sleep 3; shot phone-qalun
else note "WRONG: could not open the Qalun Mushaf"; shot phone-qalun-fail; fi

look() { # $1 name, then the wm size and density
  local n=$1
  adb shell wm size "$2"; adb shell wm density "$3"; sleep 4; size
  note "$n: screen ${W}x${H} at density $3 ($(adb shell wm size | tr -d '\r' | tail -n 1))"
  # Free recitation from the made-up take.
  adb shell am start -W -n $PKG/com.hazem.itqan.ui.FreePagesGalleryActivity >/dev/null; sleep 5; shot "$n-free"
  adb shell am start -W -n $PKG/com.hazem.itqan.ui.FreePagesGalleryActivity --ez night true >/dev/null; sleep 4; shot "$n-free-dark"
  adb shell am force-stop $PKG
  # The Qalun Mushaf (the app opens on the Mushaf it showed last).
  open_app
  tap Home; tap Mushaf; sleep 4; shot "$n-qalun"
  # The Hafs Mushaf.
  if tap Qalun && tap "Hafs from 'Asim"; then sleep 4; shot "$n-hafs"; fi
  adb shell input keyevent KEYCODE_BACK; sleep 2
  # Hide mode.
  tap Home; tap Recite; sleep 3; tap Hide; sleep 4; shot "$n-hide"
  # Free mode before anything is recognised.
  tap Free; sleep 3; shot "$n-free-empty"
  tap Show || true
  adb shell am force-stop $PKG
}
look phone 1080x2400 420
look phone-landscape 2400x1080 420
look tablet 1600x2560 320
look tablet-landscape 2560x1600 320
adb shell wm size reset; adb shell wm density reset

if adb logcat -d -b crash | grep -q "$PKG"; then note "CRASH:"; adb logcat -d -b crash | tail -n 40 | while IFS= read -r l; do note "$l"; done; fi
ls "$OUT" | wc -l | xargs -I{} echo "{} screenshots"
exit 0
