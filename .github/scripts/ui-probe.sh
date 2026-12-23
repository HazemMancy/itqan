#!/usr/bin/env bash
# A short look at chosen screens on the emulator, for one question at a time (the full walk is ui-check.sh).
# Now: the riwayat colour key, before (v1.13.0, old.apk) and after (this branch, new.apk): the first page of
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

SHORTS=(Hafs Warsh Qalun "al-Duri" "al-Susi" "Shu'ba" "al-Bazzi" "Qunbul" حفص ورش قالون الدوري السوسي شعبة البزي قنبل)
current() { # the riwaya button now shown in the bar
  dump; local b
  for b in "${SHORTS[@]}"; do grep -q "text=\"$b\"" /tmp/ui.xml && { echo "$b"; return 0; }; done
  return 1
}
pick() { # $1 long name to choose (the row in the riwaya choice); opens al-Baqarah
  local cur i
  cur=$(current) || { note "no riwaya button"; return 1; }
  tap "$cur" || return 1
  for i in 1 2 3 4; do dump; python3 .github/scripts/find_node.py /tmp/ui.xml "$1" >/dev/null && break; swipe 50 75 50 40; sleep 1; done
  tap "$1" || { adb shell input keyevent KEYCODE_BACK; return 1; }
  for i in $(seq 1 45); do sleep 2; dump; grep -q 'text="Go to"\|text="Surah \|text="انتقال"' /tmp/ui.xml && break; done
  # The same page before and after: the surah title opens the surah list (and "Go to" where the screen shows it).
  local xy
  xy=$(python3 - <<'EOF'
import re, xml.etree.ElementTree as ET
for n in ET.parse('/tmp/ui.xml').getroot().iter('node'):
    t = n.get('text') or ''
    if t.startswith('Surah ') or t == 'Go to':
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get('bounds', ''))
        if m:
            a, b, c, d = map(int, m.groups()); print((a + c) // 2, (b + d) // 2); break
EOF
)
  if [ -n "$xy" ]; then adb shell input tap $xy; sleep 2; tap "2. Al-Baqarah" || adb shell input keyevent KEYCODE_BACK; else note "no surah title to go to page 2"; fi
  sleep 3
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
  pick "Warsh from Nafi'" && { shot $t-warsh-day; tap "Night reading" && sleep 2 && shot $t-warsh-night; tap "Turn off night reading"; sleep 1; }
  pick "Qalun from Nafi'" && shot $t-qalun-day
  pick "al-Duri from Abu 'Amr" && shot $t-duri-day
  pick "al-Susi from Abu 'Amr" && shot $t-susi-day
  pick "Shu'ba from 'Asim" && shot $t-shuba-day
  pick "al-Bazzi from Ibn Kathir" && shot $t-bazzi-day
  # Qunbul is on hold from 1.14.0 (under review): only the old version opens it.
  [ "$t" = before ] && pick "Qunbul from Ibn Kathir" && shot $t-qunbul-day
  pick "Warsh from Nafi'"
  adb shell cmd uimode night yes; sleep 3; shot $t-warsh-dark; adb shell cmd uimode night no; sleep 3
}
walk before
# The update arrives with Qunbul chosen (and downloaded) in 1.13.0.
pick "Qunbul from Ibn Kathir"
note "before: $(ls $OUT | wc -l) shots"

adb install -r -g new.apk
open_app
size
# Qunbul on hold: the reader who had it chosen sees Hafs with one line saying why; the lists say "Under review".
tap Home; tap Mushaf; sleep 5; shot after-qunbul-hold; dump
grep -q 'under review' /tmp/ui.xml && note "Qunbul hold: the Mushaf says it is under review" || note "WRONG: no under-review line after the update with Qunbul chosen"
grep -o 'text="[^"]*review[^"]*"' /tmp/ui.xml | head -n 3 | while IFS= read -r l; do note "  $l"; done
if tap "Hafs"; then sleep 2
  for i in 1 2 3 4; do dump; grep -q 'text="Under review"' /tmp/ui.xml && break; swipe 50 70 50 45; sleep 1; done
  shot after-hold-picker
  grep -q 'text="Under review"' /tmp/ui.xml && note "Qunbul listed as Under review" || note "WRONG: Qunbul not marked Under review"
  tap "Qunbul from Ibn Kathir" || true; sleep 3; dump
  # The row does nothing: the list stays open, and the Mushaf behind it is still Hafs.
  grep -q 'text="Riwaya"' /tmp/ui.xml && note "Qunbul row can't be opened (the list stays)" || note "WRONG: the Qunbul row did something"
  adb shell input keyevent KEYCODE_BACK; sleep 2; dump
  grep -q 'text="Hafs"' /tmp/ui.xml && note "still Hafs after tapping Qunbul" || note "WRONG: not Hafs after tapping Qunbul"
fi
walk after
# al-Susi 32:27 as printed (pack version 5, downloaded by itself over version 4): page 417.
pick "al-Susi from Abu 'Amr"
for i in $(seq 1 60); do sleep 2; dump; grep -q 'text="Surah ' /tmp/ui.xml && break; done
xy=$(python3 - <<'EOF'
import re, xml.etree.ElementTree as ET
for n in ET.parse('/tmp/ui.xml').getroot().iter('node'):
    t = n.get('text') or ''
    if t.startswith('Surah '):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get('bounds', ''))
        if m:
            a, b, c, d = map(int, m.groups()); print((a + c) // 2, (b + d) // 2); break
EOF
)
if [ -n "$xy" ]; then adb shell input tap $xy; sleep 2
  for i in 1 2 3 4 5 6 7 8 9 10 11 12; do dump; python3 .github/scripts/find_node.py /tmp/ui.xml "32. As-Sajdah" >/dev/null && break; swipe 50 75 50 35; sleep 1; done
  tap "32. As-Sajdah" && { sleep 3; swipe 15 50 85 50; sleep 2; swipe 15 50 85 50; sleep 3; shot after-susi-32-27; }
fi
# al-Duri 43:78 as printed (pack version 5): page 495, six pages after the start of az-Zukhruf (489).
go_surah() { # $1 the row in the surah list ("43. Az-Zukhruf")
  local xy i
  for i in $(seq 1 60); do sleep 2; dump; grep -q 'text="Surah ' /tmp/ui.xml && break; done
  xy=$(python3 -c "
import re, xml.etree.ElementTree as ET
for n in ET.parse('/tmp/ui.xml').getroot().iter('node'):
    t = n.get('text') or ''
    if t.startswith('Surah '):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds', ''))
        if m:
            a, b, c, d = map(int, m.groups()); print((a + c) // 2, (b + d) // 2); break
")
  [ -n "$xy" ] || return 1
  adb shell input tap $xy; sleep 2
  for i in $(seq 1 16); do dump; python3 .github/scripts/find_node.py /tmp/ui.xml "$1" >/dev/null && break; swipe 50 75 50 35; sleep 1; done
  tap "$1"
}
pick "al-Duri from Abu 'Amr"
if go_surah "43. Az-Zukhruf"; then sleep 3; for i in 1 2 3 4 5 6; do swipe 15 50 85 50; sleep 2; done; sleep 2; shot after-duri-43-78; fi
pick "Warsh from Nafi'"
if tap "Colour key"; then sleep 2; shot after-key-dialog; dump; grep -o 'text="[^"]*"' /tmp/ui.xml | head -n 20 | while IFS= read -r l; do note "  $l"; done; adb shell input keyevent KEYCODE_BACK; sleep 1
else note "WRONG: no Colour key button"; fi
if coloured_word; then shot after-word-card; grep -o 'text="[^"]*"' /tmp/ui.xml | head -n 14 | while IFS= read -r l; do note "  $l"; done; adb shell input keyevent KEYCODE_BACK; sleep 1
else note "WRONG: no coloured word opened its card"; fi
pick "al-Susi from Abu 'Amr"
if coloured_word; then shot after-word-card-susi; adb shell input keyevent KEYCODE_BACK; sleep 1; fi

# The listening settings in the Mushaf player (1.14.0): Hafs light and dark, while playing, the reciters, a riwaya
# with its own recitation and one with none, and landscape.
panel() { # $1 the picture's name, $2 the button's label
  if tap "${2:-Listening settings}"; then sleep 2; shot $1; dump; grep -o 'text="[^"]*"' /tmp/ui.xml | head -n 24 | while IFS= read -r l; do note "  $1 $l"; done; adb shell input keyevent KEYCODE_BACK; sleep 1
  else note "WRONG: no listening settings button ($1)"; fi
}
pick "Hafs from 'Asim"
panel after-panel-light
adb shell cmd uimode night yes; sleep 3; panel after-panel-dark; adb shell cmd uimode night no; sleep 3
if tap "Listen to the page"; then sleep 12; shot after-listening
  if tap "Listening settings"; then sleep 2; shot after-panel-playing
    if tap "Mahmoud Khalil Al-Husary"; then sleep 2; shot after-panel-reciters; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
    adb shell input keyevent KEYCODE_BACK; sleep 1
  fi
  tap "Stop" || true
fi
pick "Warsh from Nafi'"; panel after-panel-warsh
pick "Shu'ba from 'Asim"; panel after-panel-shuba
pick "Hafs from 'Asim"
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 4; size
panel after-panel-landscape
adb shell settings put system user_rotation 0; sleep 4; size

# Arabic, and a large text size.
adb shell cmd locale set-app-locales $PKG --locales ar || true
open_app; size
tap "الرئيسية"; tap "المصحف"; sleep 4; pick "ورش عن نافع"; shot after-ar-warsh
if tap "دليل الألوان"; then sleep 2; shot after-ar-key-dialog; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
if coloured_word; then shot after-ar-word-card; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
pick "حفص عن عاصم"; panel after-ar-panel "إعدادات الاستماع"
adb shell settings put system font_scale 1.3; sleep 3; open_app
tap "الرئيسية"; tap "المصحف"; sleep 4; pick "السوسي عن أبي عمرو"; shot after-ar-large-text
if tap "دليل الألوان"; then sleep 2; shot after-ar-large-key; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
pick "حفص عن عاصم"; panel after-ar-large-panel "إعدادات الاستماع"
adb shell settings put system font_scale 1.0

if adb logcat -d -b crash | grep -q "$PKG"; then note "CRASH:"; adb logcat -d -b crash | tail -n 40 | while IFS= read -r l; do note "$l"; done; fi
ls "$OUT" | wc -l | xargs -I{} echo "{} screenshots"
exit 0
