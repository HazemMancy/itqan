#!/usr/bin/env bash
# The app keeping itself up to date, whole, on an emulator (1.18.0): a reader of v1.17.0 (base.apk) gets this version
# (one.apk) over it, and this version then finds, downloads and installs the next one (two.apk) and newer copies of some
# data from a release feed on this machine. Nothing of it touches the public releases.
#   Android 12 and up: nothing is shown or asked; not while the app is open, not near an adhan; afterwards the alarm, the
#   counter and the widget are back by themselves, and the reader's data is as it was.
#   Android 11 and older: one quiet notification, whose tap opens Android's own install screen.
#
#   self-update.sh <api>
set -u
api=$1
T0=$(date +%s)
# No single command may hold the run: the emulator sometimes leaves one waiting for ever.
adb() { local t=60; case "${1:-}" in install) t=240;; wait-for-device) t=120;; esac; case "$*" in *uiautomator*) t=25;; esac; timeout $t adb "$@" </dev/null || { local r=$?; [ $r = 124 ] && echo "slow: adb $* (over ${t}s)" >> /tmp/shots/slow.txt; return $r; }; }
mkdir -p /tmp/shots
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots; FEED=/tmp/feed; URL=http://10.0.2.2:8099
mkdir -p $OUT $FEED; LOG=$OUT/self-update-api$api.txt; : > $LOG
note() { echo "[$(( $(date +%s) - T0 ))s] $*"; echo "$*" >> $LOG; }
wrong() { note "WRONG: $*"; }
okif() { if eval "$2"; then note "ok: $1"; else wrong "$1"; fi; }
S=.github/scripts
dump() { local i; for i in 1 2 3 4; do rm -f /tmp/ui.xml; adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; grep -q "<hierarchy" /tmp/ui.xml 2>/dev/null && return 0; sleep 2; done; echo '<hierarchy/>' > /tmp/ui.xml; }
tap() { dump; local xy; xy=$(python3 $S/find_node.py /tmp/ui.xml "$1") || return 1; adb shell input tap $xy; sleep 2; }
shot() { adb exec-out screencap -p > "$OUT/su-api$api-$1.png"; }
nowms() { adb shell date +%s%3N | tr -d '\r'; }
set_time() { adb shell cmd alarm set-time "$1" >/dev/null 2>&1 || adb shell date @"$(( $1 / 1000 ))" >/dev/null; note "clock: $(TZ=Africa/Cairo date -d @$(( $(nowms) / 1000 )) '+%a %d %b %H:%M:%S') Cairo"; sleep 2; }
version() { adb shell dumpsys package $PKG | grep -m1 versionName | tr -d '\r ' | cut -d= -f2; }
notifs() { adb shell dumpsys notification --noredact > /tmp/notif.txt; python3 $S/adhan_time.py notif /tmp/notif.txt $PKG; }
next_alarm() { adb shell dumpsys alarm > /tmp/alarm.txt; python3 $S/adhan_time.py alarm /tmp/alarm.txt $PKG "$(nowms)"; }
ulog() { adb logcat -d -s ItqanUpdate:I ItqanData:I | tr -d '\r' | grep -v '^---'; }
waitlog() { local i; for i in $(seq 1 "$2"); do ulog | grep -q "$1" && return 0; sleep 5; done; return 1; }
state() { adb logcat -c -b main >/dev/null 2>&1; adb shell am broadcast -f 0x20 -n $PKG/com.hazem.itqan.update.UpdateCheckReceiver --es do state >/dev/null; local i; for i in $(seq 1 15); do sleep 2; adb logcat -d -s ItqanState:I | grep -q 'end=' && break; done; adb logcat -d -s ItqanState:I | tr -d '\r' | sed -n 's/.*ItqanState: //p' | grep -v '^end' > /tmp/state.txt; sed 's/^/   /' /tmp/state.txt | tee -a $LOG; }
has() { grep -q "$1" /tmp/state.txt; }
wake() { adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard >/dev/null 2>&1; sleep 1; }
# No window of any kind about an update: none of the old one's words on screen, and the app itself in front.
nowindow() { dump; okif "no window about an update ($1)" "! grep -q 'لاحقًا\|تخطَّ\|يتوفر تحديث\|تم التحديث\|تنزيل وتثبيت' /tmp/ui.xml"; }
put() { adb push "$1" /data/local/tmp/put >/dev/null; adb shell chmod 644 /data/local/tmp/put; adb shell run-as $PKG mkdir -p "$(dirname "$2")"; adb shell run-as $PKG cp /data/local/tmp/put "$2"; }
prefs_set() {
  adb shell am force-stop $PKG
  adb exec-out run-as $PKG cat shared_prefs/itqan.xml > /tmp/p.xml
  python3 $S/adhan_prefs.py set /tmp/p.xml /tmp/p2.xml "$@"; put /tmp/p2.xml shared_prefs/itqan.xml
}
reader() { adb exec-out run-as $PKG cat shared_prefs/itqan.xml | python3 -c "
import sys,json,hashlib,xml.etree.ElementTree as E
d=json.loads(next(n for n in E.fromstring(sys.stdin.read()) if n.get('name')=='data.v1').text)
for k in ('lastUpdateCheck','lastSeenVersion'): d.get('settings',{}).pop(k,None)
print(hashlib.sha256(json.dumps(d,sort_keys=True).encode()).hexdigest()[:16], len(json.dumps(d)))"; }

note "Android $(adb shell getprop ro.build.version.release | tr -d '\r') (API $api)"
# The emulator's launcher often stalls on a busy runner; its "isn't responding" window would lie over the app and keep
# another screen in front. Crashes of the app are read from the log at the end.
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
adb shell settings put global auto_time 0
adb shell cmd alarm set-timezone Africa/Cairo >/dev/null 2>&1 || adb shell setprop persist.sys.timezone Africa/Cairo
set_time $(( $(TZ=Africa/Cairo date -d '2027-01-08 09:00' +%s) * 1000 ))   # a Friday

# ---- a reader of 1.17.0 with a place set, two tafsirs and some progress ----
adb install -g base.apk >/dev/null || { wrong "install 1.17.0"; exit 0; }
adb shell cmd locale set-app-locales $PKG --locales ar >/dev/null 2>&1
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 12
prefs_set 'lat=30.0444' 'lon=31.2357' 'place="Cairo"' 'placeEn="Cairo"' 'placeAr="القاهرة"' 'country="EG"' 'cityTz="Africa/Cairo"' 'fromGps=false' \
  'prayerAlerts=true' 'alertPrayers=[0,1,2,3,4]' 'sounds=["vibrate","vibrate","vibrate","vibrate","vibrate"]' 'countdown=true' 'countdownPrayers=[0,1,2,3,4]' 'countdownBefore=30' 'countdownAfter=30' \
  'dhikr=false' 'afterPrayer=false' 'morningEvening=false' 'wird=false' 'sleep=false'
put muyassar-v1.db files/tafsir/muyassar-v1.db; put mukhtasar-v1.db files/tafsir/mukhtasar-v1.db; put salawat.mp3 files/adhan/salawat-v2.mp3
note "1.17.0 installed: $(version)"

# ---- this version over it ----
python3 $S/self-update-feed.py $FEED $URL release 1.18.1 two.apk
python3 $S/self-update-feed.py $FEED $URL data app/src/main/assets/adhkar/adhkar.json muyassar-v1.db mukhtasar-v1.db salawat2.mp3
adb logcat -c
adb install -r one.apk >/dev/null || wrong "install this version over 1.17.0"
note "now: $(version)"
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 9
if [ "$api" -ge 31 ]; then
  dump; grep -q "t responding" /tmp/ui.xml && { tap "Close app"; dump; }; shot ask-install
  okif "Android's own page for installing is asked once, after the other permissions" "grep -q 'package=\"com.android.settings\"' /tmp/ui.xml"
  # Left as a reader leaves it; closed while still in front, Android would bring the same page back with the app.
  for i in 1 2 3 4; do adb shell input keyevent KEYCODE_BACK; sleep 3; adb shell dumpsys activity activities | grep -m1 'ResumedActivity' | grep -q com.android.settings || break; done
  okif "Back leaves it for Itqan" "adb shell dumpsys activity activities | grep -m1 'ResumedActivity' | grep -q $PKG"
  adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 6; dump
  okif "it isn't asked again" "! grep -q 'package=\"com.android.settings\"' /tmp/ui.xml"
fi
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
state
okif "the data of 1.17.0 is kept" "has 'tafsir-muyassar=v1' && has 'tafsir-mukhtasar=v1' && has 'adhan=v1'"
# Only now is there anything new to find: allowing installs restarts the app, which would put it in before this look.
( cd $FEED && exec python3 -m http.server 8099 </dev/null >/tmp/feed.log 2>&1 ) & SERVER=$!

# ---- the widget, on the home screen ----
adb shell am start -W -n $PKG/com.hazem.itqan.widget.WidgetPinActivity >/dev/null; sleep 4
for b in "Add automatically" "ADD AUTOMATICALLY" "Add to home screen" "ADD TO HOME SCREEN" "Add" "ADD"; do tap "$b" && break; done
adb shell dumpsys appwidget | grep -q "$PKG" && note "widget placed"

# ---- it finds the update by itself, with the app open ----
adb shell am broadcast -n $PKG/com.hazem.itqan.salah.TimesDemoReceiver >/dev/null; sleep 3
adb logcat -d -s ItqanTimes:I > /tmp/times.txt
D=$(grep -o 'ItqanTimes.*: 2 [0-9]*' /tmp/times.txt | head -1 | awk '{print $NF}')
note "Friday's Dhuhr: $(TZ=Africa/Cairo date -d @$((D/1000)) +%H:%M)"
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 3
waitlog 'update is waiting' 24 || { note "not found by itself within 2 minutes: asked for now"; adb shell am broadcast -n $PKG/com.hazem.itqan.update.UpdateCheckReceiver --es do sync >/dev/null; waitlog 'sync: ' 40; }
waitlog 'update is waiting' 40
okif "the update is found and downloaded" "ulog | grep -q 'update is waiting'"
waitlog 'mukhtasar v2: refused' 6
okif "a damaged book is refused" "ulog | grep -q 'mukhtasar v2: refused'"
nowindow "after the download, app open"; shot open-after-download
state
okif "nothing in use changes while the app runs" "has 'app=1.18.0' && has 'tafsir-muyassar=v1' && has 'adhan=v1' && ! has 'adhkar=\[v2\]'"
reader > /tmp/before.txt; note "the reader's data: $(cat /tmp/before.txt)"

if [ "$api" -ge 31 ]; then
  sleep 75
  okif "not installed while the app is on screen" "[ \"$(version)\" = 1.18.0-debug ]"
  # Eight minutes before the adhan, the app left and the screen off: it must wait.
  set_time $((D - 480000)); adb shell input keyevent KEYCODE_HOME; adb shell input keyevent KEYCODE_SLEEP
  waitlog 'later (near an alarm)' 30
  okif "not installed near an adhan" "ulog | grep -q 'later (near an alarm)' && [ \"$(version)\" = 1.18.0-debug ]"
  wake; adb shell cmd statusbar expand-notifications; sleep 3; shot counter-before; adb shell cmd statusbar collapse
  adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 4; shot friday-home; tap "الصلاة" && shot friday-prayer
  # Eleven minutes after it the counter still counts up, and nothing else is due for a while: the moment to update.
  set_time $((D + 630000)); sleep 4
  note "before: alarm $(next_alarm), notifications $(notifs)"
  next_alarm | cut -d' ' -f1 > /tmp/a1
  adb shell input keyevent KEYCODE_HOME; sleep 1; adb shell input keyevent KEYCODE_SLEEP
  t0=$(date +%s)
  for i in $(seq 1 100); do [ "$(version)" = 1.18.1-debug ] && break; sleep 3; done
  okif "installed by itself, app closed, screen off ($(( $(date +%s) - t0 )) s after leaving)" "[ \"$(version)\" = 1.18.1-debug ]"
  [ "$(version)" = 1.18.1-debug ] || { note "--- why not"; ulog | tail -12 | tee -a $LOG; adb shell dumpsys jobscheduler $PKG | grep -i "minimum latency\|Required constraints\|Unsatisfied\|Ready:\|standby\|Run time" | head -20 | tee -a $LOG; }
  sleep 12
  note "after: alarm $(next_alarm), notifications $(notifs), process $(adb shell pidof $PKG | tr -d '\r')"
  okif "the alarm is set again for the same moment" "[ \"$(next_alarm | cut -d' ' -f1)\" = \"$(cat /tmp/a1)\" ]"
  okif "the counter is back" "notifs | grep -q '130:prayer_counter'"
  okif "no notification about the update" "! notifs | grep -q '170:'"
  wake; adb shell input keyevent KEYCODE_HOME; sleep 4; shot widget-after
  adb shell input swipe 900 1100 150 1100 200; sleep 3; shot widget-after-2; adb shell input keyevent KEYCODE_HOME; sleep 1
  adb shell cmd statusbar expand-notifications; sleep 3; shot counter-after; adb shell cmd statusbar collapse
else
  adb shell input keyevent KEYCODE_HOME
  waitlog 'needs a tap' 40
  okif "one quiet notification" "notifs | grep -q '170:app_update'"
  okif "it makes no sound and doesn't pop up (importance low)" "grep -A3 'NotificationChannel{mId=.app_update' /tmp/notif.txt | grep -q 'mImportance=2'"
  okif "nothing installed without the reader's word" "[ \"$(version)\" = 1.18.0-debug ]"
  nowindow "home screen"
  adb shell cmd statusbar expand-notifications; sleep 3; shot notice
  tap "تحديث إتقان جاهز"; sleep 8; shot android-asks
  for i in 1 2 3 4; do dump; grep -q 'package="com.[a-z.]*packageinstaller"' /tmp/ui.xml && break; sleep 3; done
  okif "its tap opens Android's own install screen" "grep -q 'package=\"com.[a-z.]*packageinstaller\"' /tmp/ui.xml"
  tap Install || tap INSTALL || tap Update || tap UPDATE || tap "تثبيت" || tap "تحديث"
  for i in $(seq 1 40); do [ "$(version)" = 1.18.1-debug ] && break; sleep 3; done
  okif "installed after that tap" "[ \"$(version)\" = 1.18.1-debug ]"
  sleep 10; shot after-install
fi

# ---- the new version ----
state
okif "the newer adhkar, book and adhan are in use" "has 'adhkar=\[v2\]' && has 'tafsir-muyassar=v2 \[v2\]' && has 'adhan=v2 salawat-v2-r2.mp3'"
okif "the book with the damaged copy stays as it was" "has 'tafsir-mukhtasar=v1' && ! grep 'mukhtasar' /tmp/state.txt | grep -q '\[v2\]'"
reader > /tmp/after.txt
okif "the reader's data is as it was ($(cat /tmp/after.txt))" "cmp -s /tmp/before.txt /tmp/after.txt"
wake; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 7; nowindow "first opening after the update"; shot first-open-after
tap "الإعدادات"; for i in 1 2 3 4 5 6; do dump; grep -q 'التحديث التلقائي' /tmp/ui.xml && break; adb shell input swipe 540 1700 540 700 300; sleep 1; done; adb shell input swipe 540 1500 540 1100 300; sleep 1; shot settings

# ---- with no network, and then the next releases: one stopped, one whose file doesn't match its checksum ----
adb shell svc wifi disable; adb shell svc data disable; sleep 4
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 5; state
okif "with no network the newer data is still there" "has 'tafsir-muyassar=v2 \[v2\]' && has 'adhkar=\[v2\]'"
adb shell svc wifi enable; adb shell svc data enable; sleep 12
python3 $S/self-update-feed.py $FEED $URL release 1.18.2 two.apk; python3 $S/self-update-feed.py $FEED $URL stop 1.18.2
adb logcat -c; adb shell am broadcast -n $PKG/com.hazem.itqan.update.UpdateCheckReceiver --es do sync >/dev/null; waitlog 'sync: ' 30
okif "a stopped release isn't downloaded" "ulog | grep -q 'no update to install' && ! grep -q 'GET /itqan-1.18.2.apk ' /tmp/feed.log"
python3 $S/self-update-feed.py $FEED $URL release 1.18.3 two.apk badsum
adb logcat -c; adb shell am broadcast -n $PKG/com.hazem.itqan.update.UpdateCheckReceiver --es do sync >/dev/null
for i in $(seq 1 40); do grep -q 'GET /itqan-1.18.3.apk ' /tmp/feed.log && break; sleep 3; done
# That download's own end, not a second look: a second one takes the first one's place and stops it halfway.
for i in $(seq 1 40); do [ "$(ulog | grep -c 'no update to install')" -ge 1 ] && ! adb shell run-as $PKG ls files/updates 2>/dev/null | grep -q '1.18.3' && break; sleep 3; done
okif "a file that doesn't match its checksum is thrown away" "ulog | grep -q 'no update to install' && grep -q 'GET /itqan-1.18.3.apk ' /tmp/feed.log && ! adb shell run-as $PKG ls files/updates 2>/dev/null | grep -q apk"
note "--- the app's log"; ulog | tail -40 >> $LOG
adb logcat -d -b crash | grep -A12 "$PKG" | head -40 >> $LOG
adb logcat -d -b crash | grep -q "Process: $PKG" && wrong "the app crashed"
kill $SERVER 2>/dev/null
[ -s /tmp/shots/slow.txt ] && note "$(cat /tmp/shots/slow.txt)"
true
