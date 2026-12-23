#!/usr/bin/env bash
# A short look at chosen screens on the emulator, for one question at a time (the full walk is ui-check.sh).
# Now: the riwayat colour key, before (v1.12.0, old.apk) and after (this branch, new.apk): the first page of
# al-Baqarah in each riwaya Mushaf by day, at night and in the dark theme, the key's legend and dialog, a tapped word,
# in English and Arabic and at a large text size. The two debug builds share a signing key, so the second installs
# over the first and keeps the downloaded packs.
set -u
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots
mkdir -p "$OUT"
: > /tmp/ui.txt
note() { echo "$*"; echo "$*" >> /tmp/ui.txt; }
adb logcat -c || true
adb install -r -g old.apk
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

# First opening: the battery question and the tashkeel notice, then English.
open_app
sleep 20
adb shell cmd locale set-app-locales $PKG --locales en || true
open_app
size

CUR="Hafs"
pick() { # $1 short name now shown, $2 long name to choose, $3 short name after
  tap "$CUR" || return 1
  tap "$2" || return 1
  local i
  for i in $(seq 1 45); do sleep 2; dump; python3 .github/scripts/find_node.py /tmp/ui.xml "Go to" >/dev/null && break; done
  CUR=$3
  tap "Go to" && tap "2. Al-Baqarah"; sleep 3
}
coloured_word() { # taps across the page until a coloured word opens its card
  local x y
  for y in 30 36 42 48 54 60 66 72; do
    for x in 80 68 56 44 32 20; do
      adb shell input tap $((W * x / 100)) $((H * y / 100)); sleep 1; dump
      if grep -q 'Read differently from Hafs\|الاختلاف عن رواية حفص' /tmp/ui.xml; then return 0; fi
      grep -q 'text="Copy"\|text="نسخ"' /tmp/ui.xml && { adb shell input keyevent KEYCODE_BACK; sleep 1; }
    done
  done
  return 1
}
walk() { # $1 before or after
  local t=$1
  tap Home; tap Mushaf; sleep 3
  dump; for b in Hafs Warsh Qalun "al-Duri" "al-Susi" "Shu'ba" "al-Bazzi"; do python3 .github/scripts/find_node.py /tmp/ui.xml "$b" >/dev/null && { CUR=$b; break; }; done
  pick "$CUR" "Warsh from Nafi'" Warsh && { shot $t-warsh-day; tap "Night reading" && sleep 2 && shot $t-warsh-night; tap "Turn off night reading"; sleep 1; }
  pick "$CUR" "Qalun from Nafi'" Qalun && shot $t-qalun-day
  pick "$CUR" "al-Duri from Abu 'Amr" "al-Duri" && shot $t-duri-day
  pick "$CUR" "al-Susi from Abu 'Amr" "al-Susi" && { shot $t-susi-day; tap "Night reading" && sleep 2 && shot $t-susi-night; tap "Turn off night reading"; sleep 1; }
  pick "$CUR" "Shu'ba from 'Asim" "Shu'ba" && shot $t-shuba-day
  pick "$CUR" "al-Bazzi from Ibn Kathir" "al-Bazzi" && shot $t-bazzi-day
  pick "$CUR" "Warsh from Nafi'" Warsh
  adb shell cmd uimode night yes; sleep 3; shot $t-warsh-dark; adb shell cmd uimode night no; sleep 3
}
walk before
note "before: $(ls $OUT | wc -l) shots"

adb install -r -g new.apk
open_app
size
walk after
pick "$CUR" "Warsh from Nafi'" Warsh
if tap "Colour key"; then sleep 2; shot after-key-dialog; dump; grep -o 'text="[^"]*"' /tmp/ui.xml | head -n 20 | while IFS= read -r l; do note "  $l"; done; adb shell input keyevent KEYCODE_BACK; sleep 1
else note "WRONG: no Colour key button"; fi
if coloured_word; then shot after-word-card; grep -o 'text="[^"]*"' /tmp/ui.xml | head -n 14 | while IFS= read -r l; do note "  $l"; done; adb shell input keyevent KEYCODE_BACK; sleep 1
else note "WRONG: no coloured word opened its card"; fi
pick "$CUR" "al-Susi from Abu 'Amr" "al-Susi"
if coloured_word; then shot after-word-card-susi; adb shell input keyevent KEYCODE_BACK; sleep 1; fi

# Arabic, and a large text size.
adb shell cmd locale set-app-locales $PKG --locales ar || true
open_app; size
tap "الرئيسية"; tap "المصحف"; sleep 4; shot after-ar-susi
if tap "دليل الألوان"; then sleep 2; shot after-ar-key-dialog; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
if coloured_word; then shot after-ar-word-card; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
adb shell settings put system font_scale 1.3; sleep 3; open_app
tap "الرئيسية"; tap "المصحف"; sleep 4; shot after-ar-large-text
if tap "دليل الألوان"; then sleep 2; shot after-ar-large-key; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
adb shell settings put system font_scale 1.0

if adb logcat -d -b crash | grep -q "$PKG"; then note "CRASH:"; adb logcat -d -b crash | tail -n 40 | while IFS= read -r l; do note "$l"; done; fi
ls "$OUT" | wc -l | xargs -I{} echo "{} screenshots"
exit 0
