#!/usr/bin/env bash
# A short look at chosen screens on the emulator, for one question at a time (the full walk is ui-check.sh).
# Now: the awrad (reading, revision, memorizing), their goals and reminders, and the to-do list, light and dark, with a
# made-up reader's data (AwradDemoReceiver, debug builds only) on a Wednesday afternoon in Cairo.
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
adb shell pm grant $PKG android.permission.RECORD_AUDIO || true
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
adb shell settings put system accelerometer_rotation 0
W=1080; H=2400
size() { read -r W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -n 1 | tr -d '\r'); W=${W:-1080}; H=${H:-2400}; }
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
    grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && { adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    break
  done
}
open_app() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 5; clear_dialogs; }

adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
adb shell settings put global auto_time 0
adb shell settings put global auto_time_zone 0
adb shell cmd alarm set-timezone Africa/Cairo >/dev/null 2>&1 || adb shell setprop persist.sys.timezone Africa/Cairo
adb shell date 122316102026.00 >/dev/null 2>&1
note "clock: $(adb shell date | tr -d '\r')"
demo() { adb shell am broadcast -n $PKG/com.hazem.itqan.salah.AwradDemoReceiver --es do "$1" >/dev/null; sleep 4; }
home() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 5; clear_dialogs; }

open_app
sleep 15
open_app
# The backup page: Google Drive (this emulator has Google's services but no account) and the backup file.
adb shell am force-stop $PKG; demo fill
back() { adb shell am start --activity-single-top -n $PKG/$ACT --es itqan.open backup >/dev/null; sleep 4; clear_dialogs; }
for m in no yes; do
  adb shell cmd uimode night $m; sleep 1; home; back; shot "backup-$m"
done
adb shell cmd uimode night no; sleep 1; home; back
# Connecting without an account: Google's own screen opens, and coming back says in words that nothing was connected.
if tap "اربط حسابك"; then sleep 8; shot backup-google; note "after Connect: $(adb shell dumpsys activity activities | tr -d '\r' | grep -m1 -i 'topResumedActivity' | sed 's/.*u0 //')"
  adb shell input keyevent KEYCODE_BACK; sleep 3; adb shell input keyevent KEYCODE_BACK; sleep 2; back; shot backup-after; dump; note "words: $(grep -o 'text="لم يكتمل[^"]*"\|text="تعذّر الوصول[^"]*"' /tmp/ui.xml | head -n 1)"; fi
# With no Google services on the phone, only the backup file shows.
adb shell pm disable-user --user 0 com.google.android.gms >/dev/null 2>&1; sleep 4; home; back; shot backup-no-google
dump; if ! grep -q 'text="النسخ الاحتياطي"' /tmp/ui.xml; then note "WRONG: not on the backup page"; elif grep -q 'text="اربط حسابك"' /tmp/ui.xml; then note "WRONG: Drive shows without Google's services"; else note "Drive hidden without Google's services"; fi
adb shell pm enable com.google.android.gms >/dev/null 2>&1

if adb logcat -d -b crash | grep -q "$PKG"; then note "CRASH:"; adb logcat -d -b crash | tail -n 40 | while IFS= read -r l; do note "$l"; done; fi
ls "$OUT" | wc -l | xargs -I{} echo "{} screenshots"
exit 0
