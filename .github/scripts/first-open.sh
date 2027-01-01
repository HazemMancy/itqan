#!/usr/bin/env bash
# 1.18.0 (Hazem, Jan 1): a new reader's first opening asks for the location with Android's other questions, and the adhan
# then works by itself, without a visit to the prayer tab. One emulator, five readers:
#   A new, allows everything       -> place, alarm, counter and a full adhan, the prayer tab never opened
#   B new, refuses the location    -> no place, not asked again, the prayer tab offers the city list as before
#   C new, the phone's location off-> no place; found at a later opening, once it is on
#   D 1.17.0 with a city picked by hand and the alerts off -> not asked, every prayer setting as it was
#   E 1.17.0 with no place and the alerts off -> asked once; the place is set, the alerts stay off
#
#   first-open.sh <api>      (one.apk this version, base.apk 1.17.0)
set -u
api=$1; T0=$(date +%s); mkdir -p /tmp/shots
adb() { local t=60; case "${1:-}" in install) t=240;; wait-for-device) t=120;; esac; case "$*" in *uiautomator*) t=25;; esac; timeout $t adb "$@" </dev/null; }
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
PKG=com.hazem.itqan.debug; ACT=com.hazem.itqan.MainActivity; S=.github/scripts
OUT=/tmp/shots; LOG=$OUT/first-open-api$api.txt; : > $LOG
note() { echo "[$(( $(date +%s) - T0 ))s] $*"; echo "$*" >> $LOG; }
okif() { if eval "$2"; then note "ok: $1"; else note "WRONG: $1"; fi; }
shot() { adb exec-out screencap -p > "$OUT/fo-api$api-$1.png"; }
dump() { local i; for i in 1 2 3; do rm -f /tmp/ui.xml; adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; grep -q "<hierarchy" /tmp/ui.xml 2>/dev/null && return 0; sleep 1; done; echo '<hierarchy/>' > /tmp/ui.xml; }
tap() { dump; local xy; xy=$(python3 $S/find_node.py /tmp/ui.xml "$1") || return 1; adb shell input tap $xy; sleep 2; }
# The node whose resource id ends with one of the names given.
tapid() { dump; local xy; xy=$(python3 - "$@" <<'P'
import re, sys, xml.etree.ElementTree as E
for n in E.parse('/tmp/ui.xml').getroot().iter('node'):
    if n.get('resource-id', '').split('/')[-1] in sys.argv[1:]:
        a = list(map(int, re.findall(r'\d+', n.get('bounds')))); print((a[0]+a[2])//2, (a[1]+a[3])//2); break
else: sys.exit(1)
P
) || return 1; adb shell input tap $xy; sleep 2; }
nowms() { adb shell date +%s%3N | tr -d '\r'; }
set_time() { adb shell cmd alarm set-time "$1" >/dev/null 2>&1 || adb shell date @"$(( $1 / 1000 ))" >/dev/null; note "clock: $(TZ=Africa/Cairo date -d @$(( $(nowms) / 1000 )) '+%a %H:%M:%S') Cairo"; }
salah() { sleep 2; adb exec-out run-as $PKG cat shared_prefs/itqan.xml > /tmp/p.xml; python3 $S/adhan_prefs.py get /tmp/p.xml > /tmp/salah.json 2>/dev/null || echo '{}' > /tmp/salah.json; }
placed() { salah; python3 -c "import json;d=json.load(open('/tmp/salah.json'));import sys;sys.exit(0 if abs((d.get('lat') or 0)-30.04)<.2 and abs((d.get('lon') or 0)-31.23)<.2 else 1)"; }
noplace() { salah; python3 -c "import json,sys;sys.exit(0 if json.load(open('/tmp/salah.json')).get('lat') is None else 1)"; }
prefs_set() { adb shell am force-stop $PKG; adb exec-out run-as $PKG cat shared_prefs/itqan.xml > /tmp/p.xml; python3 $S/adhan_prefs.py set /tmp/p.xml /tmp/p2.xml "$@"; adb push /tmp/p2.xml /data/local/tmp/put >/dev/null; adb shell chmod 644 /data/local/tmp/put; adb shell run-as $PKG cp /data/local/tmp/put shared_prefs/itqan.xml; }
alarm() { adb shell dumpsys alarm > /tmp/alarm.txt; python3 $S/adhan_time.py alarm /tmp/alarm.txt $PKG "$(nowms)"; }
notifs() { adb shell dumpsys notification --noredact > /tmp/notif.txt; python3 $S/adhan_time.py notif /tmp/notif.txt $PKG; }
# The phone is in Cairo. From Android 12 the emulator's own GPS says so. Before it the approximate permission doesn't reach
# GPS, so the app's debug build plays the network provider; never on 12 and up, where Android's permission screen allows
# the location at once, unasked, to an app that is itself a location provider.
cairo() {
  adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1; [ "$api" -ge 31 ] && return 0
  adb shell appops set $PKG android:mock_location allow >/dev/null 2>&1; adb shell am broadcast -f 0x20 -n $PKG/com.hazem.itqan.salah.PlaceDemoReceiver >/dev/null
}
start() { adb shell am start -W -n $PKG/$ACT >/dev/null; }
ALLOW="permission_allow_foreground_only_button permission_allow_button"
DENY="permission_deny_button permission_deny_and_dont_ask_again_button"
front() { adb shell dumpsys activity activities | grep -m1 'ResumedActivity'; }
# Answers Android's questions in their order and writes each down: location as told ($1 allow|deny), the rest allowed.
questions() {
  local i asked="" perm
  for i in $(seq 1 20); do
    dump
    # The emulator's launcher stalls now and then, and its window lies over everything: closed before anything else.
    if grep -q "t responding" /tmp/ui.xml; then tap "Close app" || tap "Wait"
    elif grep -q 'permission_message' /tmp/ui.xml; then
      perm=$(python3 -c "
import xml.etree.ElementTree as E
print(next(n.get('text') for n in E.parse('/tmp/ui.xml').getroot().iter('node') if n.get('resource-id','').endswith('permission_message')))")
      if echo "$perm" | grep -qi 'location'; then
        echo "$asked" | grep -q 'location$' || { asked="$asked location"; shot "$2-location"; }
        # $1 off: allowed, with no location to give.
        if [ "$1" = deny ]; then tapid $DENY; else [ "$1" = allow ] && cairo; tapid $ALLOW; fi
      else echo "$asked" | grep -q 'notifications$' || asked="$asked notifications"; tapid $ALLOW; fi
    elif grep -q 'package="com.android.settings"' /tmp/ui.xml && grep -qi 'unknown\|from this source' /tmp/ui.xml; then
      asked="$asked install"; adb shell input keyevent KEYCODE_BACK; sleep 3
    elif grep -qi 'battery\|background' /tmp/ui.xml && ! grep -q "package=\"$PKG\"" /tmp/ui.xml; then
      asked="$asked battery"; tap Allow || tap ALLOW || adb shell input keyevent KEYCODE_BACK; sleep 1
    else [ -n "$asked" ] && [ "$i" -gt 6 ] && break; sleep 2; fi
  done
  echo "$asked" > /tmp/asked; [ "$api" -ge 30 ] && note "$2: permission screens opened: $(adb logcat -d -s ActivityTaskManager:I | grep -c 'START.*REQUEST_PERMISSIONS')"; note "$2: Android asked for:$asked"
}
# Each reader is new. Android's own backup would give a reinstalled app its data and its permissions back, so it is off;
# what a just-installed app starts with is written down.
fresh() {
  adb uninstall $PKG >/dev/null 2>&1; adb install "$1" >/dev/null || note "WRONG: install $1"
  note "$2: starts with: location $(adb shell dumpsys package $PKG | grep -o 'ACCESS_COARSE_LOCATION: granted=[a-z]*' | tail -1 | cut -d= -f2), data: $(adb shell run-as $PKG ls shared_prefs 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
}
WANT="location"; [ "$api" -ge 33 ] && WANT="$WANT notifications"; WANT="$WANT battery"; [ "$api" -ge 31 ] && WANT="$WANT install"

note "Android $(adb shell getprop ro.build.version.release | tr -d '\r') (API $api)"
# The emulator's launcher often stalls on a busy runner; its "isn't responding" window would lie over the app and keep
# another screen in front. Crashes of the app are read from the log at the end.
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
adb shell settings put global auto_time 0; adb shell settings put secure location_mode 3
adb shell cmd alarm set-timezone Africa/Cairo >/dev/null 2>&1 || adb shell setprop persist.sys.timezone Africa/Cairo
set_time $(( $(TZ=Africa/Cairo date -d "$(TZ=Africa/Cairo date +%F) 09:00" +%s) * 1000 ))

note "backup was: $(adb shell bmgr enabled | tr -d '\r'), $(adb shell bmgr list transports 2>/dev/null | grep '\*' | tr -d '\r')"; adb shell bmgr enable false >/dev/null 2>&1

# ---- A ----
fresh one.apk A; adb logcat -c; start; questions allow A
okif "A: the questions come once each, the location first ($WANT)" "[ \"\$(echo \$(cat /tmp/asked))\" = '$WANT' ]"
for i in $(seq 1 12); do placed && break; sleep 3; done
okif "A: the place is set by itself" placed
adb logcat -d -s ItqanLocate:I ItqanPlace:I | grep 'ItqanLocate\|ItqanPlace' | sed 's/^/   /' | tee -a $LOG
for i in $(seq 1 40); do [ "$(adb shell run-as $PKG ls files/adhan 2>/dev/null | grep -c 'mp3')" -ge 2 ] && break; sleep 3; done
note "A: adhans on the phone: $(adb shell run-as $PKG ls files/adhan 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
shot A-home
adb shell am broadcast -n $PKG/com.hazem.itqan.salah.TimesDemoReceiver >/dev/null; sleep 3; adb logcat -d -s ItqanTimes:I > /tmp/times.txt
P=$(python3 $S/adhan_time.py prayer /tmp/times.txt "$(nowms)" | cut -d' ' -f1); [ "$P" -gt 0 ] 2>/dev/null || P=$(nowms); note "A: next prayer $(TZ=Africa/Cairo date -d @$((P/1000)) +%H:%M) Cairo"
adb shell input keyevent KEYCODE_HOME; sleep 1; adb shell input keyevent KEYCODE_SLEEP
set_time $((P - 1200000)); sleep 8
okif "A: the counter shows 20 minutes before ($(notifs))" "notifs | grep -q '130:prayer_counter'"
adb logcat -c; set_time $((P - 25000)); sleep 20
for i in $(seq 1 20); do adb logcat -d -s ItqanAdhan:I | grep -q 'playing: ' && break; sleep 2; done
okif "A: the adhan plays at its time, app closed, prayer tab never opened ($(adb logcat -d -s ItqanAdhan:I | grep -o 'playing: [0-9]*' | tail -1) ms)" "adb logcat -d -s ItqanAdhan:I | grep -q 'playing: [0-9][0-9][0-9][0-9][0-9]'"
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard >/dev/null 2>&1; sleep 1; adb shell cmd statusbar expand-notifications; sleep 3; shot A-adhan; adb shell cmd statusbar collapse
adb shell am force-stop $PKG; start; sleep 6; dump
okif "A: nothing is asked again" "! grep -q 'permission_message' /tmp/ui.xml && front | grep -q $PKG"
tap "الصلاة"; shot A-prayer

# ---- B ----
fresh one.apk B; adb logcat -c; start; questions deny B
okif "B: location refused: the other questions still come" "[ \"\$(echo \$(cat /tmp/asked))\" = '$WANT' ]"
sleep 5; okif "B: no place" noplace
adb shell am force-stop $PKG; start; sleep 6; dump
okif "B: it isn't asked again" "! grep -q 'permission_message' /tmp/ui.xml && front | grep -q $PKG"
tap "الصلاة"; dump; shot B-prayer
okif "B: the prayer tab offers the place as before" "grep -q 'تحديد المكان' /tmp/ui.xml"

# ---- C ----
fresh one.apk C; adb shell settings put secure location_mode 0; start; questions off C; sleep 3
okif "C: the phone's location off: no place" noplace
adb shell input keyevent KEYCODE_HOME; adb shell settings put secure location_mode 3; sleep 2; start; sleep 1; cairo
for i in $(seq 1 12); do placed && break; sleep 3; done
okif "C: found at a later opening, once it is on" placed

# ---- D ----
fresh base.apk D; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1; start; sleep 10
prefs_set 'lat=31.2001' 'lon=29.9187' 'place="Alexandria"' 'placeEn="Alexandria"' 'placeAr="الإسكندرية"' 'country="EG"' 'cityTz="Africa/Cairo"' 'fromGps=false' 'prayerAlerts=false' 'countdown=false' 'dhikr=false'
start; sleep 5; adb shell am force-stop $PKG; salah; cp /tmp/salah.json /tmp/d0
adb install -r one.apk >/dev/null || note "WRONG: update"; start; cairo; questions allow D
okif "D: a city picked by hand: the location isn't asked for" "! grep -q location /tmp/asked"
salah; okif "D: every prayer setting as it was" "cmp -s /tmp/d0 /tmp/salah.json"

# ---- E ----
fresh base.apk E; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1; start; sleep 10
prefs_set 'prayerAlerts=false' 'countdown=false' 'dhikr=false'
adb install -r one.apk >/dev/null || note "WRONG: update"; start; questions allow E
okif "E: 1.17.0 with no place: the location is asked for" "grep -q location /tmp/asked"
for i in $(seq 1 12); do placed && break; sleep 3; done
okif "E: the place is set" placed
okif "E: alerts and counter turned off stay off" "python3 -c \"import json,sys;d=json.load(open('/tmp/salah.json'));sys.exit(0 if d.get('prayerAlerts') is False and d.get('countdown') is False else 1)\""
okif "E: no adhan is set ($(alarm))" "[ \"$(alarm)\" = none ] || ! adb shell dumpsys alarm | grep -A12 'RTC_WAKEUP.*$PKG' | grep -q 'Alarm clock'"
adb logcat -d -b crash | grep -q "Process: $PKG" && { note "WRONG: the app crashed"; adb logcat -d -b crash | grep -A14 "$PKG" | head -30 | tee -a $LOG; }
note "done"
true
