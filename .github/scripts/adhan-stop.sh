#!/usr/bin/env bash
# The adhan stops only from the Stop button in its notification (Hazem, Dec 24). On an emulator, with a debug build of
# this branch, on the Android version the workflow names:
#   1. a volume key changes the volume and the adhan goes on; 2. the power button turns the screen off and it goes on;
#   3. the lock screen shows the notification with its Stop button; 4. tapping the notification opens Itqan and it goes
#   on; 5. a notification swiped away comes back; 6. the Stop button stops it; 7. with Itqan's notifications turned
#   off, opening Itqan stops it.
set -u
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots
mkdir -p "$OUT"
: > /tmp/ui.txt
note() { echo "$*"; echo "$*" >> /tmp/ui.txt; }
bad=0
# The Stop button in English or Arabic (the app's language follows the phone's on older Android versions).
STOP_RE='Stop the adhan\|STOP THE ADHAN\|إيقاف الأذان'
# A swipe lock screen, as on most phones (some emulator images start without one).
adb shell locksettings set-disabled false >/dev/null 2>&1 || true
# Lock at once when the screen goes off (some images wait 5 s), so the power button below brings up the lock screen.
adb shell settings put secure lock_screen_lock_after_timeout 0 >/dev/null 2>&1 || true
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
wait_files() {
  local i got=""
  for i in $(seq 1 60); do
    got=$(files)
    echo "$got" | grep -q "4046637 .*fajr-v1.mp3" && echo "$got" | grep -q "3694046 .*salawat-v2.mp3" && { echo "$got"; return 0; }
    sleep 3
  done
  echo "$got"; return 1
}
files() { adb shell run-as $PKG ls -l files/adhan 2>/dev/null | tr -d '\r'; }
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
note "Android API $SDK"
ended() { adb logcat -d -s ItqanAdhan:I | grep -o 'finished: .*' | tail -n 1; }
start_adhan() { # prayer
  adb logcat -c
  adb shell am broadcast -n $PKG/com.hazem.itqan.salah.AdhanDemoReceiver --ei prayer $1 >/dev/null
  local i dur=""
  for i in $(seq 1 20); do dur=$(adb logcat -d -s ItqanAdhan:I | grep -o 'playing: [0-9]*' | tail -n 1); [ -n "$dur" ] && break; sleep 1; done
  note "prayer $1: ${dur:-no playing line}"
  [ -n "$dur" ]
}
still() { # step name: the adhan must still be playing
  sleep 3; local e; e=$(ended)
  if [ -z "$e" ]; then note "$1: the adhan goes on"; else wrong "$1: the adhan stopped ($e)"; fi
}
ours() { adb shell dumpsys notification --noredact 2>/dev/null | grep -c "pkg=$PKG.*id=10[0-4]\|NotificationRecord.*$PKG.*id=10[0-4]"; }
stop_now() { adb shell am startservice -n $PKG/com.hazem.itqan.salah.AdhanService -a com.hazem.itqan.ADHAN_STOP >/dev/null 2>&1 || true; sleep 2; }

adb uninstall $PKG >/dev/null 2>&1
adb install -r -g new.apk >/dev/null
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
open_app; sleep 15
adb shell cmd locale set-app-locales $PKG --locales en 2>/dev/null || true
open_app; sleep 5
if f=$(wait_files); then note "adhans downloaded"; else wrong "the adhans did not download: $f"; fi
adb shell input keyevent KEYCODE_HOME; sleep 2

# 1. A volume key.
if start_adhan 2; then
  before=$(adb shell settings get system volume_alarm_speaker | tr -d '\r')
  adb shell input keyevent KEYCODE_VOLUME_DOWN; sleep 2
  after=$(adb shell settings get system volume_alarm_speaker | tr -d '\r')
  note "1. alarm volume $before -> $after"
  still "1. volume down"
  adb shell input keyevent KEYCODE_VOLUME_UP; sleep 1
  still "1. volume up"
  # 2. The power button, then 3. the lock screen.
  adb shell input keyevent KEYCODE_POWER; sleep 4
  still "2. power button (screen off)"
  adb shell input keyevent KEYCODE_WAKEUP; sleep 3
  dump; shot "lock-$SDK"
  # Judge the lock screen only when it is up: the home screen showing means the phone didn't lock, so lock it again.
  for k in 1 2 3; do grep -q 'package="com.google.android.apps.nexuslauncher"\|package="com.android.launcher3"' /tmp/ui.xml || break
    note "3. the phone showed the home screen, not the lock screen (try $k): locking it again"
    adb shell input keyevent KEYCODE_SLEEP; sleep 7; adb shell input keyevent KEYCODE_WAKEUP; sleep 3; dump; shot "lock-$SDK-relock$k"; done
  # Some Android 15 images don't lock without a PIN: set one for this step, as most phones have, and take it off after.
  PIN=""
  if grep -q 'package="com.google.android.apps.nexuslauncher"\|package="com.android.launcher3"' /tmp/ui.xml; then
    PIN=1357; adb shell locksettings set-pin $PIN >/dev/null 2>&1
    note "3. no lock screen without a PIN: set a PIN for this step"
    adb shell input keyevent KEYCODE_SLEEP; sleep 7; adb shell input keyevent KEYCODE_WAKEUP; sleep 3; dump; shot "lock-$SDK-pin"
    grep -q 'package="com.google.android.apps.nexuslauncher"\|package="com.android.launcher3"' /tmp/ui.xml && wrong "3. the emulator never showed its lock screen, so the lock-screen check could not run"
  fi
  # The lock screen may still be drawing: look twice more before pulling the notification open.
  for k in 1 2; do grep -q "$STOP_RE" /tmp/ui.xml && break
    note "3. look $k: texts $(grep -o 'text="[^"]*"' /tmp/ui.xml | grep -v 'text=""' | head -n 15 | tr '\n' ' ')"
    sleep 3; dump; shot "lock-$SDK-$k"; done
  grep -q "$STOP_RE" /tmp/ui.xml || note "3. lock-screen record: $(adb shell dumpsys notification --noredact 2>/dev/null | grep -A30 'pkg=com.hazem.itqan' | grep -m6 -o 'vis=[A-Z]*\|importance=[0-9]*\|style=[A-Za-z.$]*\|isLocked=[a-z]*' | tr '\n' ' ')"
  if grep -q "$STOP_RE" /tmp/ui.xml; then note "3. the lock screen shows the Stop button as it is, without opening the notification"
  else
    swipe 50 30 50 70; sleep 2; dump; shot "lock-$SDK-pulled"
    grep -q "$STOP_RE" /tmp/ui.xml && wrong "3. the lock screen shows the Stop button only once the notification is opened" || {
      wrong "3. no Stop button on the lock screen"
      note "3. texts on the lock screen: $(grep -o 'text="[^"]*"' /tmp/ui.xml | grep -v 'text=""' | head -n 25 | tr '\n' ' ')"
      note "3. keyguard: $(adb shell dumpsys window | grep -m1 -o 'mKeyguardShowing=[a-z]*\|isKeyguardShowing=[a-z]*')"
    }
  fi
  still "3. lock screen"
  if [ -n "$PIN" ]; then
    adb shell wm dismiss-keyguard; sleep 2; adb shell input text $PIN; adb shell input keyevent KEYCODE_ENTER; sleep 3
    adb shell locksettings clear --old $PIN >/dev/null 2>&1 && note "3. PIN taken off again" || wrong "3. the PIN could not be taken off"
  fi
  adb shell wm dismiss-keyguard; sleep 2; adb shell input keyevent KEYCODE_MENU; sleep 1
  # 4. Tapping the notification.
  adb shell cmd statusbar expand-notifications; sleep 2; shot "shade-$SDK"
  dump; t=$(grep -o 'text="\(Time for\|حان وقت\) [^"]*"' /tmp/ui.xml | head -n 1 | sed 's/^text="//; s/"$//')
  [ -n "$t" ] && tap "$t" || note "4. no notification title to tap"
  sleep 3; dump; shot "tapped-$SDK"
  still "4. notification tapped"
  grep -q "package=\"$PKG\"" /tmp/ui.xml && note "4. Itqan opened" || note "4. Itqan not in front after the tap (see tapped-$SDK)"
  # 5. Swiped away.
  adb shell input keyevent KEYCODE_HOME; sleep 1
  n0=$(ours)
  adb shell cmd statusbar expand-notifications; sleep 2; dump
  xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Stop the adhan" 2>/dev/null || python3 .github/scripts/find_node.py /tmp/ui.xml "STOP THE ADHAN" 2>/dev/null || python3 .github/scripts/find_node.py /tmp/ui.xml "إيقاف الأذان" 2>/dev/null)
  if [ -n "$xy" ]; then set -- $xy; adb shell input swipe 150 $(( $2 - 120 )) 1000 $(( $2 - 120 )) 250; sleep 3; fi
  dump; shot "swiped-$SDK"
  n1=$(ours)
  note "5. our notifications before the swipe $n0, after $n1"
  grep -q "$STOP_RE" /tmp/ui.xml && note "5. the Stop button is still in the shade" || wrong "5. the Stop button is gone after the swipe"
  still "5. swiped"
  # 6. The Stop button.
  dump; tap "Stop the adhan" || tap "STOP THE ADHAN" || tap "إيقاف الأذان" || true
  for i in $(seq 1 10); do e=$(ended); [ -n "$e" ] && break; sleep 1; done
  echo "$e" | grep -q "finished: stop" && note "6. the Stop button stopped it ($e)" || wrong "6. the Stop button did not stop it: ${e:-still playing}"
  adb shell cmd statusbar collapse >/dev/null 2>&1
  adb shell settings put system volume_alarm_speaker "$before" 2>/dev/null || true
else
  wrong "the adhan did not start"
fi

# 7. Itqan's notifications turned off: opening Itqan stops the adhan.
if [ "$SDK" -ge 33 ]; then adb shell pm revoke $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
else
  # Before Android 13 there is no permission to take back: the app's own switch in its notification settings is turned off.
  adb shell am start -a android.settings.APP_NOTIFICATION_SETTINGS --es android.provider.extra.APP_PACKAGE $PKG >/dev/null; sleep 3; dump
  # Android 9 sometimes opens the app's info page instead: its Notifications row leads to the switch.
  if ! grep -q 'class="android.widget.Switch"' /tmp/ui.xml && n=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Notifications"); then
    note "7. Android opened the app's info page; opening its Notifications row"
    adb shell input tap $n; sleep 3; dump
  fi
  xy=$(python3 - <<'PY'
import re
x = open('/tmp/ui.xml', encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*class="android.widget.Switch"[^>]*>', x):
    n = m.group(0)
    if 'checked="true"' in n:
        b = list(map(int, re.findall(r'\d+', re.search(r'bounds="([^"]+)"', n).group(1))))
        print((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
        break
PY
)
  [ -n "$xy" ] && adb shell input tap $xy && sleep 2
  dump; shot "notifications-off-$SDK"
  grep -q 'class="android.widget.Switch"[^>]*checked="true"' /tmp/ui.xml && note "7. the first switch in Itqan's notification settings is still on (see notifications-off-$SDK)"
  note "7. texts in Itqan's notification settings: $(grep -o 'text="[^"]*"' /tmp/ui.xml | grep -v 'text=""' | head -n 12 | tr '\n' ' ')"
  note "7. switches: $(grep -o 'class="android.widget.Switch"[^>]*' /tmp/ui.xml | grep -o 'checked="[a-z]*"' | tr '\n' ' ')"
  adb shell input keyevent KEYCODE_HOME; sleep 1
fi
adb shell input keyevent KEYCODE_HOME; sleep 2
if start_adhan 3; then
  still "7. notifications off, before opening Itqan"
  adb shell am start -n $PKG/$ACT >/dev/null; sleep 4
  e=$(ended)
  echo "$e" | grep -q "finished: stop" && note "7. notifications off: opening Itqan stopped it" || { wrong "7. notifications off: opening Itqan did not stop it (${e:-still playing})"; stop_now; }
else
  note "7. with notifications off the adhan did not start (Android refused the foreground service)"
fi

if adb logcat -d -b crash | grep -q "$PKG"; then wrong "a crash"; adb logcat -d -b crash | tail -n 30 | while IFS= read -r l; do note "$l"; done; fi
cp /tmp/ui.txt "$OUT/adhan-stop-$SDK.txt"
[ $bad = 0 ] && note "ALL GOOD" && cp /tmp/ui.txt "$OUT/adhan-stop-$SDK.txt"
exit 0
