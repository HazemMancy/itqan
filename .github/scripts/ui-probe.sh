#!/usr/bin/env bash
# A short look at chosen screens on the emulator, for one question at a time (the full walk is ui-check.sh).
# Now (1.14.1): every riwaya Mushaf held back until its review. A reader of Warsh in 1.14.0 and a reader of al-Susi in
# 1.13.0 update in place (online, and offline for the second): each must see Hafs with one line saying why, the lists
# must say "coming soon, under review", nothing may open or download, and the pack on the phone, the choice and the
# page must stay. Light and dark, English and Arabic. The debug builds share a signing key, so each installs over the last.
set -u
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots
mkdir -p "$OUT"
: > /tmp/ui.txt
note() { echo "$*"; echo "$*" >> /tmp/ui.txt; }
adb logcat -c || true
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
    grep -q 'text="Updated to \|text="تم التحديث' /tmp/ui.xml && { tap "Later" || tap "لاحقًا"; continue; }
    grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && { adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    break
  done
}
open_app() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 5; clear_dialogs; }


SHORTS=(Hafs Warsh Qalun "al-Duri" "al-Susi" "Shu'ba" "al-Bazzi" "Qunbul" حفص ورش قالون الدوري السوسي شعبة البزي قنبل)
current() { dump; local b; for b in "${SHORTS[@]}"; do grep -q "text=\"$b\"" /tmp/ui.xml && { echo "$b"; return 0; }; done; return 1; }
surah_title() {
  python3 - <<'EOF'
import re, xml.etree.ElementTree as ET
for n in ET.parse('/tmp/ui.xml').getroot().iter('node'):
    t = n.get('text') or ''
    if t.startswith('Surah ') or t == 'Go to':
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get('bounds', ''))
        if m:
            a, b, c, d = map(int, m.groups()); print((a + c) // 2, (b + d) // 2); break
EOF
}
pick() { # $1 the row in the riwaya choice; then al-Baqarah (page 2)
  local cur i xy
  cur=$(current) || { note "no riwaya button"; return 1; }
  tap "$cur" || return 1
  for i in 1 2 3 4; do dump; python3 .github/scripts/find_node.py /tmp/ui.xml "$1" >/dev/null && break; swipe 50 75 50 40; sleep 1; done
  tap "$1" || { adb shell input keyevent KEYCODE_BACK; return 1; }
  for i in $(seq 1 45); do sleep 2; dump; grep -q 'text="Surah \|text="Go to"' /tmp/ui.xml && break; done
  xy=$(surah_title)
  if [ -n "$xy" ]; then adb shell input tap $xy; sleep 2; tap "2. Al-Baqarah" || adb shell input keyevent KEYCODE_BACK; fi
  sleep 3
}
files() { adb shell "run-as $PKG sh -c 'ls files/riwayat/$1 2>/dev/null'" | tr -d '\r' | tr '\n' ' '; }
prefs() { adb shell "run-as $PKG cat shared_prefs/itqan.xml" 2>/dev/null | sed 's/&quot;/"/g'; }
chosen() { prefs | grep -o '"mushafRiwaya":"[^"]*"' | head -n 1; }
page() { prefs | grep -o '"lastMushafPage":[0-9]*' | head -n 1; }
net() { adb shell svc wifi $1; adb shell svc data $1; sleep 3; }
bad=0
check_reader() { # $1 picture prefix, $2 the riwaya's short name in the line
  open_app; tap Home; tap Mushaf; sleep 6; dump; shot $1-reader
  if grep -q "coming soon" /tmp/ui.xml && grep -q "$2" /tmp/ui.xml; then note "$1: Hafs opens with the line about $2"
  else note "WRONG: $1: no coming-soon line naming $2"; bad=1; fi
  grep -o 'text="[^"]*coming soon[^"]*"' /tmp/ui.xml | head -n 1 | while IFS= read -r l; do note "  $l"; done
  if grep -q 'text="Hafs"' /tmp/ui.xml; then note "$1: the Mushaf shown is Hafs"; else note "WRONG: $1: the Mushaf shown is not Hafs"; bad=1; fi
  note "$1: page shown: $(grep -o 'text="Surah [^"]*"' /tmp/ui.xml | head -n 1)"
}
check_lists() { # $1 picture prefix
  local i n
  open_app; tap Home; tap Mushaf; sleep 4
  if tap Hafs; then sleep 2; dump; shot $1-picker
    n=$(grep -o 'text="Coming soon, under review"' /tmp/ui.xml | wc -l)
    note "$1: riwaya choice shows $n rows marked Coming soon, under review"
    swipe 50 75 50 40; sleep 1; dump; shot $1-picker-end
    note "$1: after scrolling, $(grep -o 'text="Coming soon, under review"' /tmp/ui.xml | wc -l) rows marked"
    if grep -q 'MB to download\|text="On the phone"' /tmp/ui.xml; then note "WRONG: $1: a held row offers a download"; bad=1; fi
    swipe 50 40 50 75; sleep 1
    tap "Warsh from Nafi'" || true; sleep 3; dump
    if grep -q "text=\"Hafs from 'Asim\"" /tmp/ui.xml; then note "$1: the Warsh row opens nothing"; else note "WRONG: $1: the Warsh row did something"; bad=1; fi
    adb shell input keyevent KEYCODE_BACK; sleep 2
  else note "WRONG: $1: no Hafs button"; bad=1; fi
  open_app; tap Home; tap Quran; sleep 2
  for i in 1 2 3 4 5 6; do dump; grep -q 'text="Choose a Mushaf"' /tmp/ui.xml && break; swipe 50 80 50 35; sleep 1; done
  swipe 50 70 50 40; sleep 1; shot $1-quran-list; dump
  n=$(grep -o 'text="Coming soon, under review"' /tmp/ui.xml | wc -l)
  note "$1: Quran tab list shows $n rows marked Coming soon, under review"
  if grep -q 'MB to download\|text="On the phone"' /tmp/ui.xml; then note "WRONG: $1: a held row in the Quran tab offers a download"; bad=1; fi
  if tap "al-Susi from Abu 'Amr"; then sleep 3; dump
    if grep -q 'text="Choose a Mushaf"\|Coming soon, under review' /tmp/ui.xml; then note "$1: the al-Susi row in the Quran tab opens nothing"
    else note "WRONG: $1: the al-Susi row in the Quran tab opened something"; shot $1-quran-row-tap; bad=1; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
  fi
}
check_downloads() { # $1 picture prefix
  local i
  open_app; tap Home
  if tap Settings; then
    for i in 1 2 3 4 5 6 7 8; do has_text 'text="Open downloads"' && break; swipe 50 80 50 25; sleep 1; done
    if tap "Open downloads"; then sleep 3; dump; shot $1-downloads
      for i in 1 2; do grep -q 'text="Mushaf: ' /tmp/ui.xml && break; swipe 50 75 50 35; sleep 1; dump; done
      if grep -q 'text="Mushaf: ' /tmp/ui.xml; then note "WRONG: $1: Downloads still offers a riwaya Mushaf"; bad=1; else note "$1: Downloads offers no riwaya Mushaf"; fi
      adb shell input keyevent KEYCODE_BACK; sleep 1
    else note "WRONG: $1: no Open downloads"; bad=1; fi
    adb shell input keyevent KEYCODE_BACK; sleep 1
  fi
}
open_first() { open_app; sleep 20; adb shell cmd locale set-app-locales $PKG --locales en || true; open_app; size; }

# 1) A Warsh reader of 1.14.0, online.
adb install -r -g old14.apk
open_first
tap Home; tap Mushaf; sleep 3
pick "Warsh from Nafi'"; shot before14-warsh
note "1.14.0 before: Warsh files: $(files warsh); $(chosen); $(page)"
adb install -r -g new.apk
open_app; size
note "1.14.1 after: Warsh files: $(files warsh); $(chosen); $(page)"
check_reader after14 Warsh
adb shell cmd uimode night yes; sleep 3; check_reader after14-dark Warsh; adb shell cmd uimode night no; sleep 3
check_lists after14
adb shell cmd uimode night yes; sleep 3; check_lists after14-dark; adb shell cmd uimode night no; sleep 3
check_downloads after14
note "1.14.1 after the walk: Warsh files: $(files warsh); $(chosen); $(page)"

adb shell cmd locale set-app-locales $PKG --locales ar || true; open_app; size
tap "الرئيسية"; tap "المصحف"; sleep 6; dump; shot after14-ar-reader
if grep -q "قريبًا" /tmp/ui.xml && grep -q "ورش" /tmp/ui.xml; then note "Arabic: the line names ورش and says قريبًا"; else note "WRONG: Arabic: no coming-soon line"; bad=1; fi
grep -o 'text="[^"]*قريبًا[^"]*"' /tmp/ui.xml | head -n 1 | while IFS= read -r l; do note "  $l"; done
if tap "حفص"; then sleep 2; dump; shot after14-ar-picker
  if grep -q 'text="قريبًا، تحت المراجعة"' /tmp/ui.xml; then note "Arabic: rows say قريبًا، تحت المراجعة"; else note "WRONG: Arabic rows not marked"; bad=1; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
fi
adb shell cmd uimode night yes; sleep 3; open_app
tap "الرئيسية"; tap "المصحف"; sleep 6; shot after14-ar-dark-reader
if tap "حفص"; then sleep 2; shot after14-ar-dark-picker; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
adb shell cmd uimode night no; sleep 3

# 2) An al-Susi reader of 1.13.0 (pack version 4), updated with no network, then online again.
adb uninstall $PKG >/dev/null 2>&1
adb install -r -g old13.apk
open_first
tap Home; tap Mushaf; sleep 3
pick "al-Susi from Abu 'Amr"; shot before13-susi
note "1.13.0 before: al-Susi files: $(files susi); $(chosen); $(page)"
net disable
adb install -r -g new.apk
open_app; size
note "1.14.1 offline: al-Susi files: $(files susi); $(chosen); $(page)"
check_reader after13-offline al-Susi
check_lists after13-offline
net enable
open_app; sleep 10
note "1.14.1 online again: al-Susi files: $(files susi); $(chosen); $(page)"
check_reader after13-online al-Susi
sleep 30
note "1.14.1 after 30 s more online: al-Susi files: $(files susi)"

if adb logcat -d -b crash | grep -q "$PKG"; then note "CRASH:"; adb logcat -d -b crash | tail -n 40 | while IFS= read -r l; do note "$l"; done; bad=1; fi
note "bad=$bad"
ls "$OUT" | wc -l | xargs -I{} echo "{} screenshots"
exit 0
