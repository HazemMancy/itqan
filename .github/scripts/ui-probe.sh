#!/usr/bin/env bash
# A short look at chosen screens on the emulator, for one question at a time (the full walk is ui-check.sh).
# Now: the downloads page's reciters and whole-surah recitations, before and after a download starts, in Arabic and
# English, on the default screen, a small one and with large text; and the riwaya Mushaf pages.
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
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
adb shell settings put system accelerometer_rotation 0
size() { read -r W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -n 1 | tr -d '\r'); W=${W:-1080}; H=${H:-2400}; }
size
swipe() { adb shell input swipe $((W*$1/100)) $((H*$2/100)) $((W*$3/100)) $((H*$4/100)) 300; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
tap() { dump; grep -q "t responding" /tmp/ui.xml && { local c; c=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Close app") && adb shell input tap $c; sleep 2; dump; }; local xy; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1") || { note "not found: $1"; return 1; }; adb shell input tap $xy; sleep 2; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
# Taps the first node whose text starts with $1 and lies below the node whose text is $2.
tap_after() {
  dump
  local xy
  xy=$(python3 - "$1" "$2" <<'PY'
import re, sys, xml.etree.ElementTree as ET
pre, after = sys.argv[1], sys.argv[2]
seen = None
for n in ET.parse("/tmp/ui.xml").getroot().iter("node"):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    t = n.get("text") or ""
    if t == after: seen = y2
    elif seen is not None and y1 > seen and t.startswith(pre):
        print((x1 + x2) // 2, (y1 + y2) // 2); sys.exit(0)
sys.exit(1)
PY
) || { note "not found: $1 after $2"; return 1; }
  adb shell input tap $xy; sleep 2
}
# Prints the gaps (in dp) between the reciter rows' titles that are on screen, to measure the spacing.
gaps() {
  dump
  python3 - "$1" <<'PY' | while IFS= read -r l; do note "$l"; done
import re, sys, xml.etree.ElementTree as ET
nodes = []
for n in ET.parse("/tmp/ui.xml").getroot().iter("node"):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
    t = n.get("text") or ""
    if m and t: nodes.append((int(m.group(2)), int(m.group(4)), t))
nodes.sort()
print(sys.argv[1] + ": " + " | ".join(f"{a}-{b} {t[:40]}" for a, b, t in nodes))
PY
}

open_downloads() { # $1 settings label, $2 open-downloads label
  adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 6
  local i
  for i in 1 2 3 4 5 6; do
    dump
    # The emulator's launcher stalls on a busy runner: its "isn't responding" dialog covers the app.
    grep -q "t responding" /tmp/ui.xml && { tap "Close app" || adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    grep -q 'text="فهمت"' /tmp/ui.xml && { tap "فهمت"; continue; }
    grep -q 'text="I understand"' /tmp/ui.xml && { tap "I understand"; continue; }
    # Android's battery question or any other system dialog over the app.
    grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && { adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    break
  done
  tap "$1" || { tap "الرئيسية" || tap "Home"; tap "$1"; } || {
    shot "fail-$(date +%s)"
    grep -o 'text="[^"]\+"\|content-desc="[^"]\+"' /tmp/ui.xml | head -n 30 | tr '\n' ' ' | while IFS= read -r l; do note "on screen: $l"; done
    return 1
  }
  for i in $(seq 1 10); do has_text "text=\"$2\"" && break; swipe 50 80 50 30; sleep 1; done
  tap "$2"; sleep 3
}
look() { # $1 prefix, $2 settings, $3 open downloads, $4 reciters heading, $5 whole heading, $6 download word
  local p=$1
  open_downloads "$2" "$3" || { note "WRONG: no settings ($p)"; return; }
  shot "$p-0"
  for i in $(seq 1 30); do has_text "text=\"$4\"" && break; swipe 50 75 50 45; sleep 1; done
  shot "$p-reciters"; gaps "$p-reciters"
  for i in $(seq 1 6); do swipe 50 80 50 30; sleep 1; shot "$p-r$i"; done
  for i in $(seq 1 40); do has_text "text=\"$5\"" && break; swipe 50 75 50 45; sleep 1; done
  swipe 50 70 50 40; sleep 1
  shot "$p-whole"; gaps "$p-whole"
  for i in $(seq 1 8); do swipe 50 80 50 40; sleep 1; shot "$p-w$i"; gaps "$p-w$i"; done
  for i in $(seq 1 40); do has_text "text=\"$5\"" && break; swipe 50 40 50 75; sleep 1; done
  if tap_after "$6 " "$5"; then
    sleep 4; shot "$p-whole-started"; gaps "$p-whole-started"
    sleep 15; shot "$p-whole-running"; gaps "$p-whole-running"
    swipe 50 80 50 40; sleep 1; shot "$p-whole-running2"; gaps "$p-whole-running2"
  fi
  # Back to the top: the reciters, then start one reciter too.
  for i in $(seq 1 40); do has_text "text=\"$4\"" && break; swipe 50 40 50 75; sleep 1; done
  if tap_after "$6 " "$4"; then sleep 5; shot "$p-reciter-started"; gaps "$p-reciter-started"; fi
  adb shell am force-stop $PKG
  # Stop every download it started, so the next look starts clean.
  adb shell pm clear $PKG >/dev/null; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
  adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
}

AR=("الإعدادات" "فتح التنزيلات" "القراء" "تلاوات للسورة كاملة" "تنزيل")
EN=("Settings" "Open downloads" "Reciters" "Whole-surah recitations" "Download")
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 6
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell cmd locale set-app-locales $PKG --locales ar || true; sleep 2
look ar "${AR[@]}"
adb shell cmd locale set-app-locales $PKG --locales ar || true; sleep 2
adb shell cmd uimode night yes
look ar-dark "${AR[@]}"
adb shell cmd uimode night no
adb shell cmd locale set-app-locales $PKG --locales en || true; sleep 2
look en "${EN[@]}"
# Large text, as many phones set it.
adb shell settings put system font_scale 1.3
adb shell cmd locale set-app-locales $PKG --locales ar || true; sleep 2
look ar-bigfont "${AR[@]}"
adb shell settings put system font_scale 1.0
# A small screen.
adb shell wm size 720x1280; adb shell wm density 320; sleep 3; size
adb shell cmd locale set-app-locales $PKG --locales ar || true; sleep 2
look ar-small "${AR[@]}"
adb shell wm size reset; adb shell wm density reset; sleep 3; size

if adb logcat -d -b crash | grep -q "$PKG"; then note "CRASH:"; adb logcat -d -b crash | tail -n 40 | while IFS= read -r l; do note "$l"; done; fi
ls "$OUT" | wc -l | xargs -I{} echo "{} screenshots"
exit 0
