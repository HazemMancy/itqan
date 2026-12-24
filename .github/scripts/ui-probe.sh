#!/usr/bin/env bash
# A short look at chosen screens on the emulator, for one question at a time (the full walk is ui-check.sh).
# Now (after 1.14.1): the riwayat Mushafs out of the app. A Warsh reader of 1.14.0 updates to 1.14.1 and then to this
# build: Hafs must open on their page with no riwaya button or line, the Quran tab and Downloads must list no riwaya,
# the riwaya downloads must leave the phone and nothing else (settings, progress, other downloads). Light and dark,
# English and Arabic. The debug builds share a signing key, so each installs over the last.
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
held_files() { adb shell "run-as $PKG sh -c 'ls -R files/riwayat files/riwayat-fonts 2>/dev/null'" | tr -d '\r' | tr '\n' ' '; }
others() { adb shell "run-as $PKG sh -c 'ls files'" | tr -d '\r' | grep -v '^riwayat' | sort | tr '\n' ' '; }
look_mushaf() { # $1 picture
  open_app; tap Home; tap Mushaf; sleep 6; dump; shot $1
  if grep -q 'text="Hafs"\|text="حفص"' /tmp/ui.xml; then note "WRONG: $1: a riwaya button is still there"; bad=1; else note "$1: no riwaya button"; fi
  if grep -qi 'coming soon\|قريبًا\|riwaya' /tmp/ui.xml; then note "WRONG: $1: a line about the riwayat"; bad=1; else note "$1: no line about the riwayat"; fi
  note "$1: page shown: $(grep -o 'text="Surah [^"]*"\|text="سورة [^"]*"' /tmp/ui.xml | head -n 1)"
}
look_quran() { # $1 picture
  local i
  open_app; tap Home; tap Quran; sleep 2
  for i in 1 2 3 4 5; do dump; grep -q 'text="Shatibiyya"\|text="الشاطبية"' /tmp/ui.xml && break; swipe 50 80 50 35; sleep 1; done
  shot $1
  if grep -q "Choose a Mushaf\|from Nafi'\|اختر المصحف\|عن نافع" /tmp/ui.xml; then note "WRONG: $1: the Quran tab lists the riwayat"; bad=1; else note "$1: the Quran tab lists no riwaya Mushaf"; fi
}
look_downloads() { # $1 picture
  local i
  open_app; tap Home
  if tap Settings; then
    for i in 1 2 3 4 5 6 7 8; do has_text 'text="Open downloads"' && break; swipe 50 80 50 25; sleep 1; done
    if tap "Open downloads"; then sleep 3; dump; shot $1
      for i in 1 2; do grep -q 'text="Mushaf: ' /tmp/ui.xml && break; swipe 50 75 50 35; sleep 1; dump; done
      if grep -q 'text="Mushaf: ' /tmp/ui.xml; then note "WRONG: $1: Downloads offers a riwaya Mushaf"; bad=1; else note "$1: Downloads offers no riwaya Mushaf"; fi
    fi
  fi
}
open_first() { open_app; sleep 20; adb shell cmd locale set-app-locales $PKG --locales en || true; open_app; size; }

# A Warsh reader of 1.14.0 (Warsh downloaded and chosen, on page 2), who updated to 1.14.1, then to this build.
adb install -r -g old14.apk
open_first
tap Home; tap Mushaf; sleep 3
pick "Warsh from Nafi'"; shot before-warsh
note "1.14.0: riwaya files: $(held_files); $(chosen); $(page)"
adb install -r -g old141.apk
open_app; size; sleep 3
note "1.14.1: riwaya files: $(held_files); $(chosen); $(page)"
before_others=$(others)
note "1.14.1: other files: $before_others"
adb install -r -g new.apk
open_app; size; sleep 8
note "new: riwaya files: [$(held_files)]; $(chosen); $(page)"
after_others=$(others)
note "new: other files: $after_others"
[ -z "$(held_files)" ] && note "the riwaya downloads left the phone" || { note "WRONG: riwaya files still on the phone"; bad=1; }
missing=""; for f in $before_others; do case " $after_others " in *" $f "*) ;; *) missing="$missing $f";; esac; done
[ -z "$missing" ] && note "every other file of the app is still there" || { note "WRONG: files gone besides the riwayat:$missing"; bad=1; }
[ "$(chosen)" = '"mushafRiwaya":"warsh"' ] && note "the reader's choice is kept" || { note "WRONG: the choice changed: $(chosen)"; bad=1; }
[ "$(page)" = '"lastMushafPage":2' ] && note "the reader's page is kept" || { note "WRONG: the page changed: $(page)"; bad=1; }
look_mushaf after-mushaf
look_quran after-quran
look_downloads after-downloads
adb shell cmd uimode night yes; sleep 3
look_mushaf after-dark-mushaf
look_quran after-dark-quran
adb shell cmd uimode night no; sleep 3
adb shell cmd locale set-app-locales $PKG --locales ar || true
open_app; size
tap "الرئيسية"; tap "المصحف"; sleep 6; dump; shot after-ar-mushaf
if grep -q 'text="حفص"\|قريبًا' /tmp/ui.xml; then note "WRONG: Arabic: a riwaya button or line"; bad=1; else note "Arabic: no riwaya button or line"; fi
open_app; tap "الرئيسية"; tap "القرآن"; sleep 2; swipe 50 80 50 35; sleep 1; dump; shot after-ar-quran
grep -q 'text="الشاطبية"' /tmp/ui.xml || { note "WRONG: Arabic: the Quran tab did not open"; bad=1; }
if grep -q 'اختر المصحف\|عن نافع' /tmp/ui.xml; then note "WRONG: Arabic: the Quran tab lists the riwayat"; bad=1; else note "Arabic: the Quran tab lists no riwaya Mushaf"; fi
# Opening again does nothing more.
open_app; sleep 5
note "after a second start: riwaya files: [$(held_files)]; other files: $(others)"

if adb logcat -d -b crash | grep -q "$PKG"; then note "CRASH:"; adb logcat -d -b crash | tail -n 40 | while IFS= read -r l; do note "$l"; done; bad=1; fi
note "bad=$bad"
ls "$OUT" | wc -l | xargs -I{} echo "{} screenshots"
exit 0
