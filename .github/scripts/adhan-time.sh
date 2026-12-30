#!/usr/bin/env bash
# The adhan timing check for 1.12.1 (Hazem, Dec 23: on a Huawei Nova the counter did not turn round after the adhan, on a
# Xiaomi the adhan came late after the counter reached zero). On an emulator, for a debug build of 1.12.0 (old.apk) and
# of this branch (new.apk), with the place set to Cairo:
#   A. the adhan's alarm while the phone saves battery as hard as stock Android can: Itqan in the "restricted" standby
#      bucket and limited in the background, on battery, screen off, Doze forced on. The clock is set 2.5 minutes before
#      the next prayer, and the time the prayer notification appears is measured against the prayer's time.
#   B. the counter when the phone freezes Itqan (as Huawei's and Honor's battery managers do): the counter before a
#      prayer is showing, Itqan's process is frozen a minute before the adhan, and the notification is read 40 seconds
#      after the adhan, then again once the process runs again.
#   C. the alarm after a restart and after an update.
#   D. new.apk only: the "Keep the adhan on time" list, and the widget with its weather, in light and dark.
set -u
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots
mkdir -p "$OUT"
: > /tmp/ui.txt
note() { echo "$*"; echo "$*" >> /tmp/ui.txt; }
bad=0
wrong() { note "WRONG: $*"; bad=1; }
W=1080; H=2400
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap() {
  dump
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
    grep -q 'text="OK"' /tmp/ui.xml && { tap "OK"; continue; }
    grep -q 'text="Later"' /tmp/ui.xml && { tap "Later"; continue; }
    grep -q 'text="Not now"' /tmp/ui.xml && { tap "Not now"; continue; }
    grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && { adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    break
  done
}
open_app() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 6; clear_dialogs; }
nowms() { adb shell date +%s%3N | tr -d '\r'; }
set_time() { adb shell cmd alarm set-time "$1" >/dev/null 2>&1 || adb shell date @"$(( $1 / 1000 ))" >/dev/null; note "clock set to $(adb shell date | tr -d '\r')"; sleep 2; }
prefs_set() {
  adb shell am force-stop $PKG
  adb exec-out run-as $PKG cat shared_prefs/itqan.xml > /tmp/p.xml
  python3 .github/scripts/adhan_prefs.py set /tmp/p.xml /tmp/p2.xml "$@"
  adb push /tmp/p2.xml /data/local/tmp/itqan.xml >/dev/null && adb shell chmod 644 /data/local/tmp/itqan.xml
  adb shell run-as $PKG cp /data/local/tmp/itqan.xml shared_prefs/itqan.xml
}
next_alarm() {  # prints "<when_ms> <kind>" of the package's next wall-clock alarm, and keeps the raw dump
  adb shell dumpsys alarm > /tmp/alarm.txt
  python3 .github/scripts/adhan_time.py alarm /tmp/alarm.txt $PKG "$(nowms)"
}
notifs() { adb shell dumpsys notification --noredact > /tmp/notif.txt; python3 .github/scripts/adhan_time.py notif /tmp/notif.txt $PKG; }
alarm_lines() { grep -n -B2 -A8 "$PKG" /tmp/alarm.txt | head -60 >> "$OUT/$1-alarm.txt"; grep -n -i -A3 "next alarm clock\|nextAlarmClock" /tmp/alarm.txt | head -20 >> "$OUT/$1-alarm.txt"; }
normal_power() {
  adb shell dumpsys deviceidle unforce >/dev/null 2>&1; adb shell dumpsys battery reset >/dev/null 2>&1
  adb shell am set-standby-bucket $PKG active >/dev/null 2>&1
  adb shell cmd appops set $PKG RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard >/dev/null 2>&1; sleep 1
}
setup() {  # $1 apk
  normal_power
  adb shell settings put global auto_time 0
  adb shell cmd alarm set-timezone Africa/Cairo >/dev/null 2>&1 || adb shell setprop persist.sys.timezone Africa/Cairo
  adb uninstall $PKG >/dev/null 2>&1
  adb install -g "$1" >/dev/null || { wrong "install $1"; return 1; }
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
  adb shell cmd locale set-app-locales $PKG --locales en >/dev/null 2>&1 || true
  open_app
  prefs_set 'lat=30.0444' 'lon=31.2357' 'place="Cairo"' 'placeEn="Cairo"' 'placeAr="القاهرة"' 'country="EG"' 'cityTz="Africa/Cairo"' 'fromGps=false' \
    'prayerAlerts=true' 'alertPrayers=[0,1,2,3,4]' 'sounds=["vibrate","vibrate","vibrate","vibrate","vibrate"]' \
    'dhikr=false' 'afterPrayer=false' 'morningEvening=false' 'wird=false' 'sleep=false' "$2"
  open_app
  adb shell input keyevent KEYCODE_HOME; sleep 2
}

if [ "${PART:-all}" = D ]; then
  setup new.apk 'countdown=true'
else
# The prayer times for three days, from new.apk's debug receiver (the times are the same in both builds).
setup new.apk 'countdown=false'
adb logcat -c
adb shell am broadcast -n $PKG/com.hazem.itqan.salah.TimesDemoReceiver >/dev/null; sleep 3
adb logcat -d -s ItqanTimes:I > /tmp/times.txt
note "prayer times: $(grep -c ItqanTimes /tmp/times.txt) logged"
next_prayer() { python3 .github/scripts/adhan_time.py prayer /tmp/times.txt "$(nowms)"; }

for build in old new; do
  apk=$build.apk
  note "=== $build ==="
  adb logcat -c

  # ---- A. the adhan on battery saving, without the counter
  setup $apk 'countdown=false'
  read P pi < <(next_prayer)
  note "A-$build. prayer $pi at $(TZ=Africa/Cairo date -d @$((P/1000)) '+%a %H:%M:%S') Cairo"
  adb shell dumpsys battery unplug
  adb shell am set-standby-bucket $PKG restricted
  adb shell cmd appops set $PKG RUN_ANY_IN_BACKGROUND ignore
  set_time $((P - 150000))
  read T2 kind2 < <(next_alarm); note "A-$build. after the clock change: next alarm $(date -u -d @$((T2/1000)) +%H:%M:%S) $kind2 (bucket $(adb shell am get-standby-bucket $PKG | tr -d '\r'))"
  alarm_lines "A-$build"
  adb shell input keyevent KEYCODE_SLEEP; sleep 2
  adb shell dumpsys deviceidle force-idle >/dev/null
  note "A-$build. doze: $(adb shell dumpsys deviceidle get deep | tr -d '\r')"
  seen=""
  for i in $(seq 1 60); do  # up to 5 minutes past the clock change
    n=$(notifs)
    if echo "$n" | grep -q ":prayer"; then seen=$(nowms); break; fi
    sleep 5
  done
  if [ -n "$seen" ]; then
    d=$(( (seen - P) / 1000 ))
    note "A-$build. the prayer notification was there $d s after the prayer's time ($n)"
    [ $build = new ] && [ $d -gt 20 ] && wrong "A-new. the adhan came $d s late"
    [ $build = new ] && [ "$kind2" != clock ] && wrong "A-new. the adhan's alarm is not an alarm clock: $kind2"
  else
    note "A-$build. no prayer notification within 2.5 minutes after the prayer's time"
    [ $build = new ] && wrong "A-new. the adhan did not come on time"
  fi
  adb logcat -d -s ItqanAlarm:I | tail -5 >> /tmp/ui.txt
  normal_power; shot "A-$build-after"

  # ---- B. the counter when Itqan is frozen at the adhan
  setup $apk 'countdown=true'
  read P pi < <(next_prayer)
  note "B-$build. prayer $pi at $(TZ=Africa/Cairo date -d @$((P/1000)) '+%a %H:%M:%S') Cairo"
  set_time $((P - 150000))
  sleep 5
  read T2 kind2 < <(next_alarm); alarm_lines "B-$build"
  [ "$T2" != "$P" ] && note "B-$build. the next alarm is not the adhan: $T2 vs $P"
  [ $build = new ] && [ "$kind2" != clock ] && wrong "B-new. the alarm at the adhan is not an alarm clock: $kind2"
  # The next alarm is now the adhan itself (the counter is up); freeze Itqan a minute before it.
  note "B-$build. counter up: $(notifs); next alarm $(date -u -d @$((T2/1000)) +%H:%M:%S) $kind2"
  adb shell cmd statusbar expand-notifications; sleep 2; shot "B-$build-1-before"; adb shell cmd statusbar collapse
  while [ $(nowms) -lt $((P - 60000)) ]; do sleep 2; done
  pid=$(adb shell pidof $PKG | tr -d '\r')
  [ -z "$pid" ] && { adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 4; adb shell input keyevent KEYCODE_HOME; pid=$(adb shell pidof $PKG | tr -d '\r'); }
  adb shell kill -STOP $pid && note "B-$build. froze Itqan (pid $pid) a minute before the adhan"
  while [ $(nowms) -lt $((P + 40000)) ]; do sleep 2; done
  n=$(notifs); note "B-$build. 40 s after the adhan, Itqan frozen: notifications $n"
  adb shell cmd statusbar expand-notifications; sleep 2; shot "B-$build-2-frozen"; adb shell cmd statusbar collapse
  # Android can end a frozen app that leaves a broadcast unanswered (the counter's minute in the app's digits, 1.16.0) and
  # start it again for the adhan: then the adhan's notification is up, posted by the restarted app, and the counter is the
  # one after the adhan, turned round by it. That is right, but it is not the frozen case this part is for.
  if [ $build = new ] && echo "$n" | tr " " "\n" | grep ":prayer" | grep -qv "counter" && echo "$n" | grep -q "130:"; then
    note "B-new. Android restarted Itqan at the adhan (its notification is up), and the counter was turned round by it"
    adb logcat -d -s ItqanCounter:I | tail -n 3 >> /tmp/ui.txt
  elif [ $build = new ] && echo "$n" | grep -q "130:"; then
    # Still up: it must already be the counter after the adhan (it cannot be: Itqan is frozen), so the old one stayed.
    wrong "B-new. the counter before the adhan is still showing after it"
  fi
  adb shell kill -CONT $pid
  sleep 12
  n=$(notifs); note "B-$build. after Itqan runs again: $n"
  adb shell cmd statusbar expand-notifications; sleep 2; shot "B-$build-3-resumed"; adb shell cmd statusbar collapse
  [ $build = new ] && ! echo "$n" | grep -q "130:" && wrong "B-new. no counter after the adhan once Itqan ran again"
  adb shell dumpsys notification --noredact | grep -A30 "pkg=$PKG" | grep -i "id=130\|when=\|timeout\|chronometer\|android.title\|android.text" | head -12 >> /tmp/ui.txt
  normal_power
done

# ---- C. after a restart and after an update (new.apk is installed)
read T kind < <(next_alarm); note "C. before restart: $T $kind"
adb reboot; adb wait-for-device; until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done; sleep 25
adb root >/dev/null 2>&1; sleep 3
read T3 kind3 < <(next_alarm); alarm_lines "C-reboot"; note "C. after restart: $T3 $kind3"
[ "$T3" = none ] && wrong "C. no alarm after the restart"
adb install -r -g new.apk >/dev/null; sleep 8
read T4 kind4 < <(next_alarm); alarm_lines "C-update"; note "C. after an update: $T4 $kind4"
[ "$T4" = none ] && wrong "C. no alarm after the update"

fi  # PART

# ---- D. the steps list and the widget (new.apk)
# A real read from Open-Meteo, as the widget's hourly read does (Cairo, rounded to two decimals).
adb logcat -c
adb shell am broadcast -n $PKG/com.hazem.itqan.widget.WeatherDemoReceiver >/dev/null; sleep 15
w=$(adb logcat -d -s ItqanWeather:I | grep "fetch ok" | tail -1); note "D. weather: $w"
echo "$w" | grep -q "ok=true" || wrong "D. the weather read from Open-Meteo failed"
adb shell am set-standby-bucket $PKG restricted
adb shell cmd appops set $PKG RUN_ANY_IN_BACKGROUND ignore
open_app
adb shell input keyevent KEYCODE_HOME
for lang in en ar; do
  adb shell cmd locale set-app-locales $PKG --locales $lang >/dev/null 2>&1; sleep 2
  adb shell am start -W -n $PKG/com.hazem.itqan.ui.ReliableGalleryActivity --ei late 4 >/dev/null; sleep 5
  shot "D-steps-$lang"
  dump; python3 - <<'PY2' >> /tmp/ui.txt
import re
t=open('/tmp/ui.xml',encoding='utf-8').read()
print('D. steps list:', ' | '.join(x for x in re.findall(r'text="([^"]+)"', t))[:1500])
PY2
  adb shell am start -W -n $PKG/com.hazem.itqan.ui.ReliableGalleryActivity --ez night true >/dev/null; sleep 4
  shot "D-steps-$lang-dark"
done
adb shell am set-standby-bucket $PKG active; adb shell cmd appops set $PKG RUN_ANY_IN_BACKGROUND allow
for lang in ar en; do
adb shell cmd locale set-app-locales $PKG --locales $lang >/dev/null 2>&1; sleep 2
for night in false true; do
  for wx in 0 2 61 95 -1; do
    adb shell am start -W -n $PKG/com.hazem.itqan.widget.WidgetGalleryActivity --ez night $night --ei wx $wx --ei wxTemp 21 >/dev/null; sleep 3
    shot "D-widget-$lang-night$night-wx$wx"
  done
  adb shell am start -W -n $PKG/com.hazem.itqan.widget.WidgetGalleryActivity --ez night $night --ei wx 0 --ei wxTemp -3 --ez wxDay false --ei wxAgeMin 200 >/dev/null; sleep 3
  shot "D-widget-$lang-night$night-old"
done
done
cat /tmp/ui.txt
exit $bad
