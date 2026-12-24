#!/usr/bin/env bash
# The adhan check for 1.12.0 (Hazem, Dec 23): the two new adhans are everyone's adhan once, in this update only, and the
# reader's own adhan stays on the phone, one tap from coming back. On an emulator, with debug builds of 1.11.0 (old.apk)
# and of this branch (new.apk), which share one signing key:
#   A. a new install starts on the new adhans, and they download from our repository;
#   B. both adhans play to the end (the Fajr adhan 5:22), and Stop stops them;
#   C. an update from 1.11.0 with an adhan of the reader's own: the new adhans replace it, a prayer on vibrate keeps it,
#      the own file stays, Restore brings it back, and that choice survives a second launch and a later update;
#   D. an update from 1.11.0 with the prayer alerts off: they stay off, and only the sound changes.
set -u
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots
mkdir -p "$OUT"
: > /tmp/ui.txt
note() { echo "$*"; echo "$*" >> /tmp/ui.txt; }
bad=0
wrong() { note "WRONG: $*"; bad=1; }
W=1080; H=2400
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
    grep -q 'text="OK"' /tmp/ui.xml && { tap "OK"; continue; }
    grep -q 'text="حسنًا"' /tmp/ui.xml && { tap "حسنًا"; continue; }
    grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && { adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    break
  done
}
open_app() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 5; clear_dialogs; }
grants() {
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
  adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
}
install_new() { adb install -r -g new.apk >/dev/null && grants; }
fresh_old() { adb uninstall $PKG >/dev/null 2>&1; adb install -g old.apk >/dev/null && grants; }
prefs() { adb exec-out run-as $PKG cat shared_prefs/itqan.xml > /tmp/p.xml; python3 .github/scripts/adhan_prefs.py get /tmp/p.xml; }
field() { prefs | python3 -c "import json,sys; v=json.load(sys.stdin).get('$1'); print(json.dumps(v, separators=(',', ':')))"; }
set_prefs() {
  adb shell am force-stop $PKG
  adb exec-out run-as $PKG cat shared_prefs/itqan.xml > /tmp/p.xml
  python3 .github/scripts/adhan_prefs.py set /tmp/p.xml /tmp/p2.xml "$@"
  adb push /tmp/p2.xml /data/local/tmp/itqan.xml >/dev/null && adb shell chmod 644 /data/local/tmp/itqan.xml
  adb shell run-as $PKG cp /data/local/tmp/itqan.xml shared_prefs/itqan.xml
}
files() { adb shell run-as $PKG ls -l files/adhan files/adhan/mine 2>/dev/null | tr -d '\r'; }
wait_files() {
  local i got=""
  for i in $(seq 1 60); do
    got=$(files)
    echo "$got" | grep -q "4046637 .*fajr-v1.mp3" && echo "$got" | grep -q "3694046 .*salawat-v2.mp3" && { echo "$got"; return 0; }
    sleep 3
  done
  echo "$got"; return 1
}
to_prayer_settings() {
  open_app
  tap Home; tap Prayer
  local i
  for i in 1 2 3 4 5; do has_text 'text="Prayer settings"' && break; swipe 50 80 50 35; sleep 1; done
  tap "Prayer settings"; sleep 2
}
# The defaults from 1.15.0: the earlier Fajr adhan again, and v2's adhan for the other prayers.
V2='["adhan:fajr-v1","adhan:salawat-v2","adhan:salawat-v2","adhan:salawat-v2","adhan:salawat-v2"]'
V214='["adhan:fajr-v2","adhan:salawat-v2","adhan:salawat-v2","adhan:salawat-v2","adhan:salawat-v2"]'
V1='["adhan:fajr-v1","adhan:salawat-v1","adhan:salawat-v1","adhan:salawat-v1","adhan:salawat-v1"]'

# A. A new install.
adb uninstall $PKG >/dev/null 2>&1
install_new
open_app; sleep 15
adb shell cmd locale set-app-locales $PKG --locales en || true
open_app; sleep 5
if f=$(wait_files); then note "A. new install: both default adhans downloaded whole ($(echo $f | tr '\n' ' '))"; else wrong "A. the new adhans did not download: $f"; fi
s=$(field sounds)
[ "$s" = "$V2" ] && note "A. new install sounds: $s" || wrong "A. new install sounds: $s"
[ "$(field adhanOn1120)" = "true" ] && note "A. the 1.12.0 mark is saved" || wrong "A. no 1.12.0 mark: $(field adhanOn1120)"
to_prayer_settings; swipe 50 80 50 30; sleep 1; shot a-settings
has_text "Restore my adhan" && wrong "A. a new install offers to restore an adhan" || note "A. no restore offer on a new install"

# B. Both adhans play to the end; Stop and a volume key stop them. (The app is in front, as when its alarm rings.)
play() { # prayer, longest wait in seconds, then what stops it: wait | stop | volume
  adb logcat -c; open_app
  adb shell am broadcast -n $PKG/com.hazem.itqan.salah.AdhanDemoReceiver --ei prayer $1 >/dev/null
  local i dur="" end=""
  for i in $(seq 1 20); do dur=$(adb logcat -d -s ItqanAdhan:I | grep -o 'playing: [0-9]*' | tail -n 1); [ -n "$dur" ] && break; sleep 1; done
  note "B. prayer $1: ${dur:-no playing line}"
  case $3 in
    stop)
      sleep 6; adb shell cmd statusbar expand-notifications; sleep 2; shot "b-playing-$1"
      tap "Stop the adhan" || tap "STOP THE ADHAN" || true ;;
    screen) sleep 6; adb shell input keyevent KEYCODE_POWER; sleep 3; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard ;;
    volume)
      sleep 6
      note "B. volumes before the key: $(adb shell settings list system | grep -i '^volume' | tr -d '\r' | tr '\n' ' ')"
      adb shell input keyevent KEYCODE_VOLUME_DOWN; sleep 3
      note "B. volumes after the key: $(adb shell settings list system | grep -i '^volume' | tr -d '\r' | tr '\n' ' ')"
      note "B. audio log: $(adb shell dumpsys audio | grep -i 'adjustStreamVolume\|adj.*Volume' | tail -n 3 | tr -d '\r' | tr '\n' ' ')"
      note "B. adhan log: $(adb logcat -d -s ItqanAdhan:I | tail -n 4 | tr -d '\r' | tr '\n' ' ')"
      if ! adb logcat -d -s ItqanAdhan:I | grep -q "finished: volume key"; then
        adb shell input keyevent KEYCODE_VOLUME_DOWN; sleep 3
        adb logcat -d -s ItqanAdhan:I | grep -q "finished: volume key" && note "B. a second press stopped it" || note "B. a second press did not stop it either"
      fi ;;
  esac
  for i in $(seq 1 $2); do end=$(adb logcat -d -s ItqanAdhan:I | grep -o 'finished: .*' | tail -n 1); [ -n "$end" ] && break; sleep 1; done
  adb shell cmd statusbar collapse >/dev/null 2>&1
  note "B. prayer $1 ($3): ${end:-not finished after $2 s}"
  echo "$end"
}
e=$(play 2 30 stop | tail -n 1); echo "$e" | grep -q "finished: stop" || wrong "B. Stop did not stop the adhan: $e"
# Since 1.15.0 only the Stop button stops the adhan; volume keys and the power button are checked in adhan-stop.sh.
e=$(play 0 360 wait | tail -n 1); echo "$e" | grep -q "finished: complete after 2[45][0-9][0-9][0-9][0-9] ms" || wrong "B. the Fajr adhan did not play to its end (4:13): $e"
e=$(play 1 300 wait | tail -n 1); echo "$e" | grep -q "finished: complete after 2[56][0-9][0-9][0-9][0-9] ms" || wrong "B. the other adhan did not play to its end (4:20): $e"

# C. An update from 1.11.0 with an adhan of the reader's own.
fresh_old
adb shell run-as $PKG true || wrong "C. run-as does not work on 1.11.0"
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 25; clear_dialogs; sleep 5
note "C. 1.11.0 installed: $(adb shell dumpsys package $PKG | grep -m1 versionName | tr -d ' \r')"
curl -sSL -o /tmp/mine.mp3 https://raw.githubusercontent.com/HazemMancy/itqan/resources/adhan/v1/adhan-salawat.mp3
adb push /tmp/mine.mp3 /data/local/tmp/mine.mp3 >/dev/null && adb shell chmod 644 /data/local/tmp/mine.mp3
adb shell am force-stop $PKG
adb shell run-as $PKG mkdir -p files/adhan/mine
adb shell run-as $PKG cp /data/local/tmp/mine.mp3 files/adhan/mine/my-adhan.mp3
MINE="file:file:///data/user/0/$PKG/files/adhan/mine/my-adhan.mp3"
OWN="[\"$MINE\",\"$MINE\",\"vibrate\",\"adhan:salawat-v1\",\"default\"]"
set_prefs "sounds=$OWN"
s=$(field sounds); [ "$s" = "$OWN" ] && note "C. 1.11.0 sounds set: $s" || wrong "C. 1.11.0 sounds not set: $s"
[ "$(field adhanOn1120)" = "null" ] || wrong "C. 1.11.0 settings already have the 1.12.0 mark"
install_new
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 20; clear_dialogs
adb shell cmd locale set-app-locales $PKG --locales en || true
open_app; sleep 3
s=$(field sounds)
WANT='["adhan:fajr-v1","adhan:salawat-v2","vibrate","adhan:salawat-v2","default"]'
[ "$s" = "$WANT" ] && note "C. after the update: $s" || wrong "C. after the update: $s (want $WANT)"
b=$(field soundsBefore); [ "$b" = "$OWN" ] && note "C. kept to restore: $b" || wrong "C. kept to restore: $b"
files | grep -q "my-adhan.mp3" && note "C. the reader's own adhan file is still on the phone" || wrong "C. the reader's own adhan file is gone"
f=$(wait_files) && note "C. the new adhans downloaded" || wrong "C. the new adhans did not download: $f"
to_prayer_settings
for i in 1 2 3 4 5 6; do has_text "Restore my adhan" && break; swipe 50 80 50 40; sleep 1; done
shot c-restore-offer
if tap "Restore my adhan"; then
  sleep 2; shot c-restored
  s=$(field sounds); [ "$s" = "$OWN" ] && note "C. restored: $s" || wrong "C. restore gave: $s"
  [ "$(field soundsBefore)" = "null" ] && note "C. the restore offer is gone" || wrong "C. soundsBefore still $(field soundsBefore)"
else wrong "C. no Restore my adhan button"; fi
open_app; sleep 3
s=$(field sounds); [ "$s" = "$OWN" ] && note "C. second launch keeps the reader's adhan" || wrong "C. second launch: $s"
install_new; open_app; sleep 3
s=$(field sounds); [ "$s" = "$OWN" ] && note "C. a later update keeps the reader's adhan" || wrong "C. a later update: $s"
# The reader's own adhan plays after the restore (Fajr is set to it).
e=$(play 0 20 stop | tail -n 1); echo "$e" | grep -q "finished: stop" && note "C. the restored adhan plays" || wrong "C. the restored adhan: $e"

# D. An update from 1.11.0 with the prayer alerts off.
fresh_old
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 25; clear_dialogs; sleep 5
set_prefs "sounds=$V1" "prayerAlerts=false" 'alertPrayers=[0,4]'
install_new
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 20; clear_dialogs; sleep 3
[ "$(field prayerAlerts)" = "false" ] && note "D. the prayer alerts stay off" || wrong "D. the prayer alerts: $(field prayerAlerts)"
a=$(field alertPrayers); { [ "$a" = "[0,4]" ] || [ "$a" = "[4,0]" ]; } && note "D. the chosen prayers stay [0, 4]" || wrong "D. alertPrayers: $(field alertPrayers)"
s=$(field sounds); [ "$s" = "$V2" ] && note "D. sounds: $s" || wrong "D. sounds: $s"
[ "$(field soundsBefore)" = "null" ] && note "D. nothing to restore (Itqan's earlier adhans)" || wrong "D. soundsBefore: $(field soundsBefore)"

# E. An update from 1.14.1 (Fajr on fajr-v2, the default then): Fajr moves to fajr-v1 once; the others stay; until
#    fajr-v1 is on the phone, Fajr plays fajr-v2.
fresh141() { adb uninstall $PKG >/dev/null 2>&1; adb install -g old141.apk >/dev/null && grants; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 25; clear_dialogs; sleep 5; }
fresh141
note "E. 1.14.1 installed: $(adb shell dumpsys package $PKG | grep -m1 versionName | tr -d ' \r')"
s=$(field sounds); [ "$s" = "$V214" ] && note "E. 1.14.1 sounds: $s" || wrong "E. 1.14.1 sounds: $s (want $V214)"
set_prefs "prayerAlerts=false" 'alertPrayers=[0,2]'
# fajr-v1 is not on the phone yet, so the fallback can be seen.
adb shell run-as $PKG rm -f files/adhan/fajr-v1.mp3
install_new
# The prayer alert before the app's screen opens (no download has started): Fajr must play fajr-v2 (5:22).
adb logcat -c
adb shell am broadcast -n $PKG/com.hazem.itqan.salah.AdhanDemoReceiver --ei prayer 0 >/dev/null
for i in $(seq 1 20); do dur=$(adb logcat -d -s ItqanAdhan:I | grep -o 'playing: [0-9]*' | tail -n 1); [ -n "$dur" ] && break; sleep 1; done
echo "$dur" | grep -q "playing: 3[12][0-9][0-9][0-9][0-9]" && note "E. before fajr-v1 is on the phone, Fajr plays fajr-v2 ($dur ms)" || wrong "E. before fajr-v1 is on the phone, Fajr played: ${dur:-nothing}"
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 20; clear_dialogs; sleep 3
s=$(field sounds); [ "$s" = "$V2" ] && note "E. after the update: $s" || wrong "E. after the update: $s (want $V2)"
[ "$(field prayerAlerts)" = "false" ] && note "E. the prayer alerts stay off" || wrong "E. the prayer alerts: $(field prayerAlerts)"
a=$(field alertPrayers); { [ "$a" = "[0,2]" ] || [ "$a" = "[2,0]" ]; } && note "E. the chosen prayers stay [0, 2]" || wrong "E. alertPrayers: $a"
[ "$(field fajrV1_1150)" = "true" ] && note "E. the 1.15.0 mark is saved" || wrong "E. no 1.15.0 mark: $(field fajrV1_1150)"
f=$(wait_files) && note "E. fajr-v1 downloaded by itself" || wrong "E. fajr-v1 did not download: $f"
# Chosen again after the move: fajr-v2 stays.
set_prefs "sounds=$V214"
install_new; open_app; sleep 3
s=$(field sounds); [ "$s" = "$V214" ] && note "E. fajr-v2 chosen after the move stays" || wrong "E. fajr-v2 chosen after the move: $s"
# The reader's other Fajr sounds stay as they were in 1.14.1.
for other in '"vibrate"' '"silent"' '"default"'; do
  fresh141
  set_prefs "sounds=[$other,\"adhan:salawat-v2\",\"adhan:salawat-v2\",\"adhan:salawat-v2\",\"adhan:salawat-v2\"]"
  install_new; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 15; clear_dialogs
  s=$(field sounds); echo "$s" | grep -q "^\[$other," && note "E. Fajr on $other stays" || wrong "E. Fajr on $other: $s"
done

[ $bad = 0 ] && note "ALL GOOD" || note "SOME CHECKS FAILED"
cp /tmp/ui.txt "$OUT/adhan.txt"
exit 0
