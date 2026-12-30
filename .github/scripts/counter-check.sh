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
# A screen dump can fail while something on screen keeps changing (the counter ticks every second), so it is tried a
# few times and the screenshots stay the record where it can't be had.
dump() {
  for i in 1 2 3 4 5; do
    rm -f /tmp/ui.xml
    adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
    grep -q "<hierarchy" /tmp/ui.xml 2>/dev/null && return 0
    sleep 2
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
    # The system's own clock, or the counter's own text when the app's digits differ from the phone's (1.16.0).
    if n.get("resource-id", "").endswith((":id/counter_clock", ":id/counter_clock_own")) and n.get("text", ""):
        print(n.get("text", "")); break
PY
}

note "Android API $api: $(adb shell getprop ro.build.version.release | tr -d '\r')"
adb install -r -g app-debug.apk >/dev/null || { note "WRONG: install failed"; exit 1; }
# Open Itqan once, as anyone would after installing it: it sets Arabic for itself.
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 10
shot first-open
adb shell input keyevent KEYCODE_HOME; sleep 1
if [ "$api" -ge 33 ]; then
  l=$(adb shell cmd locale get-app-locales $PKG 2>/dev/null | tr -d '\r')
  note "Itqan's language after its first opening: ${l:-not set}"
  echo "$l" | grep -q "ar" || { note "WRONG: Itqan didn't set Arabic for itself on its first opening"; bad=1; }
fi

for mode in light dark; do
  if [ $mode = dark ]; then
    adb shell cmd uimode night yes >/dev/null 2>&1 || { note "dark mode can't be set on this version"; continue; }
  else adb shell cmd uimode night no >/dev/null 2>&1 || true; fi
  sleep 2
  for phase in before after; do
    # 0x20: include a stopped app (Android 15 and up count an app as stopped until it is opened again).
    # The app's own refresh (its first opening, or a reminder's alarm going off at that moment) takes away a counter
    # that isn't due by the real clock, so the demo counter is posted again until Android lists it.
    for try in 1 2 3; do
      adb shell am broadcast -f 0x20 -n $PKG/com.hazem.itqan.salah.CounterDemoReceiver --es phase $phase >/dev/null
      sleep 3
      adb shell dumpsys notification --noredact | tr -d '\r' | grep -q "channel=prayer_counter" && break
      note "($mode $phase: the demo counter was taken away by the app's own refresh, posting it again)"
    done
    expand_shade
    shot $mode-$phase
    # Android 16 and on, before the adhan: the system's own live card (a promoted notification with no layout of the
    # app's), carrying the count in its short text; the screenshot is the record of how it looks.
    if [ "$api" -ge 36 ] && [ $phase = before ]; then
      n=$(adb shell dumpsys notification --noredact | tr -d '\r' | grep -A60 "channel=prayer_counter" | head -n 60)
      if echo "$n" | grep -q "requestPromotedOngoing"; then
        note "$mode before the adhan: the system's live card ($(echo "$n" | grep -o 'shortCriticalText=[^,]*' | head -n 1))"
      else note "WRONG ($mode, before): the live card was not posted"; bad=1; fi
      collapse_shade
      continue
    fi
    if ! dump; then note "($mode $phase: no screen dump on this version, the screenshot is the record)"; shot $mode-$phase-open; collapse_shade; continue; fi
    t=$(clock_text)
    # A dump taken while the shade still opens can miss the counter, so it is read again before it counts as missing.
    for try in 1 2; do [ -n "$t" ] && break; sleep 2; dump && t=$(clock_text); done
    if [ -z "$t" ]; then note "WRONG ($mode, $phase): the counter's own layout is not on screen"; bad=1
    elif [ $phase = before ] && [[ "$t" == "−"* ]] && [[ "$t" != "−−"* ]]; then note "$mode before the adhan: $t (one minus)"
    elif [ $phase = after ] && [[ "$t" == "+"* ]]; then note "$mode after the adhan: $t (plus)"
    else note "WRONG ($mode, $phase): the clock reads '$t'"; bad=1; fi
    # Open it, unless Android already shows it open: Android's expand arrow if there is one, or a pull down on it.
    if ! grep -q 'id/counter_label' /tmp/ui.xml; then
      if xy=$(python3 .github/scripts/find_expand.py /tmp/ui.xml counter_clock); then adb shell input tap $xy
      else
        b=$(python3 - <<'PY'
import re, xml.etree.ElementTree as ET
for n in ET.parse("/tmp/ui.xml").getroot().iter("node"):
    if n.get("resource-id", "").endswith(":id/counter_prayer"):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds"))); print((x1 + x2) // 2, (y1 + y2) // 2); break
PY
)
        if [ -n "$b" ]; then read -r bx by <<< "$b"; adb shell input swipe $bx $by $bx $((by + 400)) 400; fi
      fi
      sleep 2
      dump >/dev/null
    fi
    shot $mode-$phase-open
    if grep -q 'id/counter_label' /tmp/ui.xml; then note "$mode $phase: open, with what it counts"; else note "($mode $phase: the open view was not caught)"; fi
    collapse_shade
  done
done
adb shell cmd uimode night no >/dev/null 2>&1 || true
if adb logcat -d -b crash | grep -q "$PKG"; then note "WRONG: Itqan crashed"; adb logcat -d -b crash | tail -n 30; bad=1; fi
[ $bad = 0 ] && note "API $api: counter OK"
exit $bad
