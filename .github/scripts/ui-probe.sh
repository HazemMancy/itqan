#!/usr/bin/env bash
# A short look at chosen screens on the emulator, for one question at a time (the full walk is ui-check.sh).
# Now (1.17.0): the tashkeel and tajweed check is always on, and its model downloads with Tilawa at the first recitation.
#  1. A 1.16.2 reader who had the check off and has Tilawa updates: the notice, then only the missing model; with no
#     network it fails, says so, and offers reciting now without the check; back online, Try again brings it.
#  2. A fresh install on Wi-Fi: the notice, then both download by themselves, one progress.
#  3. A fresh install on mobile data only: the notice, then the card waits for a tap on Download (with its size).
# Arabic, light mode. The debug builds share a signing key, so the new one installs over the old.
set -u
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots
mkdir -p "$OUT"
: > /tmp/ui.txt
bad=0
note() { echo "$*"; echo "$*" >> /tmp/ui.txt; }
dump() { rm -f /tmp/ui.xml; timeout 25 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; grep -q "<hierarchy" /tmp/ui.xml 2>/dev/null || echo '<hierarchy/>' > /tmp/ui.xml; }
has() { dump; grep -q "text=\"$1" /tmp/ui.xml; }
texts() { grep -o 'text="[^"]\+"' /tmp/ui.xml | head -n ${1:-14} | tr '\n' ' '; }
tap() {
  dump
  if grep -q "t responding" /tmp/ui.xml; then local c; c=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Close app") && adb shell input tap $c; sleep 2; dump; fi
  local xy; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1") || { note "not found: $1"; return 1; }
  adb shell input tap $xy; sleep 3
}
# The first node whose text starts with $1.
tap_prefix() {
  dump
  local xy
  xy=$(python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
for n in ET.parse('/tmp/ui.xml').getroot().iter('node'):
    if (n.get('text') or '').startswith(sys.argv[1]):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get('bounds', ''))
        if m:
            a, b, c, d = map(int, m.groups()); print((a + c) // 2, (b + d) // 2); break
else:
    sys.exit(1)
PY
) || { note "not found (starting with): $1"; return 1; }
  adb shell input tap $xy; sleep 3
}
shot() { sleep 1; adb exec-out screencap -p > "$OUT/$1.png"; dump; cp /tmp/ui.xml "$OUT/$1.xml"; note "[$1] $(texts 16)"; }
net() { # wifi on|off, data on|off
  adb shell svc wifi "$( [ "$1" = on ] && echo enable || echo disable )"; adb shell svc data "$( [ "$2" = on ] && echo enable || echo disable )"
  sleep 8
  note "network: wifi $1, data $2: default $(adb shell dumpsys connectivity 2>/dev/null | grep -m1 -o 'Active default network: [0-9]*'); $(adb shell dumpsys connectivity 2>/dev/null | grep -o 'NetworkAgentInfo{network{[0-9]*}[^]]*Transports: [A-Z|]*[^]]*' | grep -o 'network{[0-9]*}\|Transports: [A-Z|]*\|NOT_METERED' | tr '\n' ' ')"
}
install() { adb install -r -g "$1" >/dev/null || { note "WRONG: install of $1 failed"; bad=1; }; adb shell cmd locale set-app-locales $PKG --locales ar >/dev/null 2>&1; adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true; }
open_app() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 8; }
clear_start() { # the battery question and the like; not the notice
  local i
  for i in 1 2 3 4 5; do
    dump
    grep -q "t responding" /tmp/ui.xml && { tap "Close app" || adb shell input keyevent KEYCODE_BACK; continue; }
    grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && { adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    python3 .github/scripts/find_node.py /tmp/ui.xml "الرئيسية" >/dev/null && return 0
    grep -q 'text="فهمت"\|text="أوقف فحص التشكيل"\|text="تم التحديث' /tmp/ui.xml && return 0
    adb shell input keyevent KEYCODE_BACK; sleep 2
  done
}
to_recite() { # Home's microphone tile "التلاوة" (the last of that text: the reading goal is called the same)
  tap "الرئيسية"; dump
  local k=1; while python3 .github/scripts/find_node.py /tmp/ui.xml "التلاوة" $((k + 1)) >/dev/null; do k=$((k + 1)); done
  local xy; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "التلاوة" $k) && adb shell input tap $xy
  sleep 4
  dump; grep -q 'text="هدف التلاوة"' /tmp/ui.xml && { note "(opened the reading goal, not recitation: back)"; adb shell input keyevent KEYCODE_BACK; sleep 2; }
}
wait_ready() { # seconds
  local i
  for i in $(seq 1 $(( $1 / 5 ))); do
    sleep 5; dump
    python3 .github/scripts/find_node.py /tmp/ui.xml "ابدأ الاستماع" >/dev/null && { note "ready after about $((i * 5)) s"; return 0; }
    [ $((i % 6)) = 1 ] && note "  waiting: $(grep -o 'text="جارٍ[^"]*"' /tmp/ui.xml | head -n 1)"
  done
  note "not ready after $1 s: $(texts 12)"; return 1
}
adb shell settings put system accelerometer_rotation 0
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true

# ---------- 0. Adhkar (Hazem, Dec 30 15:45): a dhikr no longer folds when its number is reached ----------
# The first dhikr of the morning adhkar, tapped past its number, then said again alone. 1.16.2 first, then this build.
tap_card() { # the Nth long text on screen (a dhikr)
  dump
  local xy
  xy=$(python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
k = int(sys.argv[1])
for n in ET.parse('/tmp/ui.xml').getroot().iter('node'):
    t = n.get('text') or ''
    if len(t) > 40 and 'اضغط' not in t:
        k -= 1
        if k: continue
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get('bounds', ''))
        if m:
            a, b, c, d = map(int, m.groups()); print((a + c) // 2, (b + d) // 2); break
else:
    sys.exit(1)
PY
) || { note "no dhikr on screen"; return 1; }
  adb shell input tap $xy; sleep 1
}
adhkar() { # side
  open_app; clear_start
  dump; grep -q 'text="أوقف فحص التشكيل"' /tmp/ui.xml && tap "فهمت"
  tap "الأذكار"; tap "أذكار الصباح"; sleep 3
  shot "0-$1-adhkar-start"
  tap_card 1; sleep 2; shot "0-$1-adhkar-said"
  tap_card 1; tap_card 1; sleep 2; shot "0-$1-adhkar-past"
  if [ "$1" = new ]; then
    tap "الذكر مرة أخرى" && sleep 2 && shot "0-new-adhkar-again"
    tap "من البداية" && sleep 2 && shot "0-new-adhkar-restart"
  fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
}
net on on
adb uninstall $PKG >/dev/null 2>&1
install old.apk; adhkar old
adb uninstall $PKG >/dev/null 2>&1
install new.apk; adhkar new
grep -q 'content-desc="الذكر مرة أخرى"' "$OUT/0-new-adhkar-past.xml" && note "adhkar: the finished dhikr stays open with its repeat button" || { note "WRONG: no repeat button on a finished dhikr"; bad=1; }
adb uninstall $PKG >/dev/null 2>&1

# ---------- 1. A 1.16.2 reader with the check off and Tilawa on the phone updates ----------
net on on
install old.apk
adb shell pm grant $PKG android.permission.RECORD_AUDIO
open_app; clear_start
dump
if grep -q 'text="أوقف فحص التشكيل"' /tmp/ui.xml; then tap "أوقف فحص التشكيل"; note "1.16.2: the notice, check turned off"; fi
to_recite
shot 1-old-recite
tap "تنزيل النموذج" && wait_ready 300
shot 1-old-ready
install new.apk
open_app; clear_start
shot 1-new-after-update
dump; grep -q 'text="تم التحديث' /tmp/ui.xml && tap "لاحقًا"
to_recite
shot 1-new-notice
if has "فهمت"; then note "update: the notice shows before the first recitation"; else note "WRONG: no notice on the recitation screen"; bad=1; fi
net off off
tap "فهمت"; sleep 5
shot 1-new-offline-card
tap_prefix "تنزيل (" ; sleep 20
shot 1-new-offline
if has "التسميع الآن دون فحص التشكيل والتجويد"; then note "offline: the error and reciting without the check are offered"; else note "WRONG: no way to recite without the check offline"; bad=1; fi
tap "التسميع الآن دون فحص التشكيل والتجويد"
shot 1-new-without
if tap "ابدأ الاستماع"; then sleep 6; shot 1-new-without-listening; tap "أوقف الاستماع"; sleep 2; fi
if grep -q "متوقف في هذا التسميع" "$OUT/1-new-without-listening.xml" 2>/dev/null; then note "without the check: the status line says it is off"; else note "WRONG: nothing says the check is off"; bad=1; fi
net on on
# Back online, between takes: the line above the page offers Try again; the next take has the check.
shot 1-new-back-online
tap "إعادة المحاولة" && sleep 4 && shot 1-new-downloading
for i in $(seq 1 60); do sleep 5; dump; grep -q 'text="جارٍ تنزيل\|text="إعادة المحاولة"' /tmp/ui.xml || { note "the model came after about $((i * 5)) s"; break; }; done
dump; python3 .github/scripts/find_node.py /tmp/ui.xml "ابدأ الاستماع" >/dev/null || tap "سمّع مرة أخرى"
shot 1-new-ready
if tap "ابدأ الاستماع"; then sleep 6; shot 1-new-listening; tap "أوقف الاستماع"; sleep 2; fi
if grep -q "فحص التشكيل والتجويد يعمل" "$OUT/1-new-listening.xml" 2>/dev/null; then note "update: the check runs after the download"; else note "WRONG: the check isn't running"; bad=1; fi
adb shell input keyevent KEYCODE_BACK; sleep 2
# Settings: no switches, the check said always on.
tap "الرئيسية"; tap "الإعدادات"
for i in 1 2 3 4 5 6 7 8 9 10; do has "فحص التشكيل والتجويد" && break; adb shell input swipe 540 1900 540 900 300; sleep 1; done
shot 1-settings
if grep -q 'checkable="true"[^>]*text="فحص\|text="فحص التجويد"' /tmp/ui.xml; then note "WRONG: a switch for the check is still in Settings"; bad=1; fi

# ---------- 2. A fresh install on Wi-Fi ----------
adb uninstall $PKG >/dev/null
net on off
install new.apk; adb shell pm grant $PKG android.permission.RECORD_AUDIO
open_app; clear_start
to_recite
shot 2-fresh-notice
tap "فهمت"; sleep 4
shot 2-fresh-downloading
if grep -q 'text="جارٍ' /tmp/ui.xml; then note "Wi-Fi: the download started by itself"; else note "WRONG: on Wi-Fi the download didn't start by itself"; bad=1; fi
wait_ready 400
shot 2-fresh-ready

# ---------- 3. A fresh install on mobile data only ----------
adb uninstall $PKG >/dev/null
net off on
install new.apk; adb shell pm grant $PKG android.permission.RECORD_AUDIO
open_app; clear_start
to_recite
tap "فهمت"; sleep 15
shot 3-data-waits
if grep -q 'text="جارٍ' /tmp/ui.xml; then note "WRONG: on mobile data the download started without a tap"; bad=1
elif grep -q 'text="تنزيل (' /tmp/ui.xml; then note "mobile data: it waits for a tap: $(grep -o 'text="تنزيل ([^"]*"' /tmp/ui.xml)"
else note "WRONG: no Download button on mobile data"; bad=1; fi
tap_prefix "تنزيل (" && sleep 4 && shot 3-data-downloading
wait_ready 400
shot 3-data-ready
net on on
note "result: $([ $bad = 0 ] && echo PASS || echo FAIL)"
exit $bad
