#!/bin/bash
# The prayer counter on one Android version (the API level is $1): photographed before and after the adhan, closed and
# open, light and dark, in Arabic, and its clock read back: red with a minus before the adhan, green with a plus after.
# The debug build's CounterDemoReceiver shows the counter at once, so nothing else of the app has to be set up.
set -u
api=$1
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/counter
mkdir -p $OUT
bad=0
note() { echo "$*"; echo "$*" >> $OUT/counter-api$api.txt; }
dump() {
  for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1 && return 0
    sleep 1
  done
  return 1
}
shot() { adb exec-out screencap -p > "$OUT/counter-api$api-$1.png"; }
expand_shade() { adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || adb shell service call statusbar 1 >/dev/null 2>&1; sleep 3; }
collapse_shade() { adb shell cmd statusbar collapse >/dev/null 2>&1 || adb shell service call statusbar 2 >/dev/null 2>&1; sleep 1; }
clock_text() {
  python3 - <<'PY'
import xml.etree.ElementTree as ET
for n in ET.parse("/tmp/ui.xml").getroot().iter("node"):
    if n.get("resource-id", "").endswith(":id/counter_clock"):
        print(n.get("text", "")); break
PY
}

note "Android API $api: $(adb shell getprop ro.build.version.release | tr -d '\r')"
adb install -r -g app-debug.apk >/dev/null || { note "WRONG: install failed"; exit 1; }
# Open Itqan once, as anyone would after installing it: it sets Arabic for itself.
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 8
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell am force-stop $PKG; sleep 1

for mode in light dark; do
  if [ $mode = dark ]; then
    adb shell cmd uimode night yes >/dev/null 2>&1 || { note "dark mode can't be set on this version"; continue; }
  else adb shell cmd uimode night no >/dev/null 2>&1 || true; fi
  sleep 2
  for phase in before after; do
    adb shell am broadcast -n $PKG/com.hazem.itqan.salah.CounterDemoReceiver --es phase $phase >/dev/null
    sleep 3
    expand_shade
    shot $mode-$phase
    dump || { note "WRONG: no screen dump"; bad=1; continue; }
    t=$(clock_text)
    if [ -z "$t" ]; then note "WRONG ($mode, $phase): the counter's own layout is not on screen"; bad=1
    elif [ $phase = before ] && [[ "$t" == "−"* ]] && [[ "$t" != "−−"* ]]; then note "$mode before the adhan: $t (one minus)"
    elif [ $phase = after ] && [[ "$t" == "+"* ]]; then note "$mode after the adhan: $t (plus)"
    else note "WRONG ($mode, $phase): the clock reads '$t'"; bad=1; fi
    # Open it: Android's expand arrow if there is one, or a pull down on the notification.
    if xy=$(python3 .github/scripts/find_expand.py /tmp/ui.xml counter_clock); then adb shell input tap $xy
    else
      b=$(python3 - <<'PY'
import re, xml.etree.ElementTree as ET
for n in ET.parse("/tmp/ui.xml").getroot().iter("node"):
    if n.get("resource-id", "").endswith(":id/counter_prayer"):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds"))); print((x1 + x2) // 2, (y1 + y2) // 2); break
PY
)
      [ -n "$b" ] && set -- $b && adb shell input swipe $1 $2 $1 $(($2 + 400)) 400
      set -- $api
    fi
    sleep 2
    shot $mode-$phase-open
    dump && grep -q 'id/counter_label' /tmp/ui.xml && note "$mode $phase: opens with what it counts" || note "($mode $phase: the open view was not caught)"
    collapse_shade
  done
done
adb shell cmd uimode night no >/dev/null 2>&1 || true
if adb logcat -d -b crash | grep -q "$PKG"; then note "WRONG: Itqan crashed"; adb logcat -d -b crash | tail -n 30; bad=1; fi
[ $bad = 0 ] && note "API $api: counter OK"
exit $bad
