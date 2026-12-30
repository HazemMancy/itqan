#!/usr/bin/env bash
# The tasmee' Mushaf as large as the screen allows (Hazem, Dec 24). The recite screen on page 2 (al-Baqarah), before
# (v1.14.1, old141.apk) and after (this branch, new.apk, installed over it), on a tall phone like the Galaxy M52 (the
# emulator's own 1080x2400), a small phone (720x1280 at 320 dpi), with large system text (1.3) and in landscape, ready
# and while listening (the emulator's microphone sends silence). Pictures go to /tmp/shots as size-<build>-<case>.png.
set -u
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots
mkdir -p "$OUT"
note() { echo "$*"; echo "$*" >> /tmp/ui.txt; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap() {
  dump
  local xy; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1") || { note "not found: $1"; return 1; }
  adb shell input tap $xy; sleep 2
}
tap_has() { # first node whose text contains $1
  dump
  local xy
  xy=$(python3 - "$1" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
for n in ET.parse("/tmp/ui.xml").getroot().iter("node"):
    if sys.argv[1] in (n.get("text") or ""):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
        if m:
            a, b, c, d = map(int, m.groups()); print((a + c) // 2, (b + d) // 2); break
PY
)
  [ -n "$xy" ] || { note "not found: *$1*"; return 1; }
  adb shell input tap $xy; sleep 2
}
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
clear_dialogs() {
  local i
  for i in 1 2 3 4 5 6; do
    dump
    grep -q 'text="I understand"' /tmp/ui.xml && { tap "I understand"; continue; }
    grep -q 'text="Updated to ' /tmp/ui.xml && { tap "Later"; continue; }
    grep -q 'text="Later"' /tmp/ui.xml && { tap "Later"; continue; }
    grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && { adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    break
  done
}
open_app() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 5; clear_dialogs; }
# 1.17.0: the recitation models (Tilawa and the tashkeel/tajweed model) download together at the first recitation, after the
# model's notice: by themselves on Wi-Fi, after a tap on "Download (N MB)" on mobile data. Before 1.17.0: "Download the model".
models_dl() {
  dump
  local xy
  python3 .github/scripts/find_node.py /tmp/ui.xml "I understand" >/dev/null && { tap "I understand"; sleep 3; dump; }
  xy=$(python3 - <<'PY'
import re, xml.etree.ElementTree as ET
for n in ET.parse('/tmp/ui.xml').getroot().iter('node'):
    t = n.get('text') or ''
    if t.startswith('Download (') or t == 'Download the model':
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get('bounds', ''))
        if m:
            a, b, c, d = map(int, m.groups()); print((a + c) // 2, (b + d) // 2); break
PY
)
  [ -n "$xy" ] && { adb shell input tap $xy; sleep 3; }
  dump
  python3 .github/scripts/find_node.py /tmp/ui.xml "Start listening" >/dev/null && return 1
  return 0
}
to_recite() {
  open_app; tap Home
  # On a small screen the Recite button can be below the fold.
  local k
  for k in 1 2 3 4 5; do tap Recite 2>/dev/null && break; adb shell input swipe 300 900 300 300 400; sleep 2; done
  sleep 2
  if models_dl; then
    local i
    for i in $(seq 1 60); do sleep 5; dump; python3 .github/scripts/find_node.py /tmp/ui.xml "Start listening" >/dev/null && break; done
  fi
  if ! grep -q 'Al-Baqarah' /tmp/ui.xml; then
    tap_has "Surah " && tap_has "Al-Baqarah" || true
    sleep 3
  fi
}
both() { # $1 build, $2 case
  to_recite; dump; shot "size-$1-$2"
  if tap "Start listening"; then sleep 5; shot "size-$1-$2-listening"; tap "Stop listening"; sleep 3; fi
}
cases() { # $1 build
  adb shell wm size reset; adb shell wm density reset; adb shell settings put system font_scale 1.0; adb shell settings put system user_rotation 0; sleep 3
  both $1 tall
  adb shell wm size 720x1280; adb shell wm density 320; sleep 4
  both $1 small
  adb shell wm size reset; adb shell wm density reset; adb shell settings put system font_scale 1.3; sleep 4
  both $1 largetext
  adb shell settings put system font_scale 1.0; adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1
  adb shell cmd window user-rotation lock 1 >/dev/null 2>&1 || adb shell wm user-rotation lock 1 >/dev/null 2>&1 || true
  sleep 3
  # Some emulator images keep portrait whatever the settings say: turn the emulator itself.
  adb shell dumpsys window | grep -q 'mRotation=ROTATION_0\|mCurrentRotation=ROTATION_0' && { adb emu rotate >/dev/null 2>&1; ROTATED=1; }
  sleep 5
  note "landscape: $(adb shell dumpsys window | grep -m1 -o 'mRotation=[0-9A-Z_]*\|mCurrentRotation=[0-9A-Z_]*')"
  both $1 landscape
  [ "${ROTATED:-0}" = 1 ] && { adb emu rotate; adb emu rotate; adb emu rotate; } >/dev/null 2>&1; ROTATED=0
  adb shell cmd window user-rotation lock 0 >/dev/null 2>&1 || true
  adb shell settings put system user_rotation 0; sleep 4
}

adb uninstall $PKG >/dev/null 2>&1
adb install -r -g old141.apk >/dev/null
adb shell pm grant $PKG android.permission.RECORD_AUDIO 2>/dev/null || true
open_app; sleep 15
adb shell cmd locale set-app-locales $PKG --locales en 2>/dev/null || true
cases before
adb install -r -g new.apk >/dev/null
cases after
note "recite-size: $(ls $OUT/size-* 2>/dev/null | wc -l) pictures"
exit 0
