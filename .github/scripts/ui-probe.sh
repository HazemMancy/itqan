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
# A reader who never set anything: Home as it is after the update.
tap "الرئيسية"; shot new-home; swipe 50 80 50 30; sleep 1; shot new-home2
adb shell am force-stop $PKG
demo fill
home
walk() { # $1 the pictures' ending
  local e=$1
  home
  shot "home-$e"
  tap "أورادي" && shot "awrad-$e"; swipe 50 80 50 30; sleep 1; shot "awrad2-$e"
  home
  tap "الكل" && shot "tasks-$e"; swipe 50 80 50 30; sleep 1; shot "tasks2-$e"
  if tap "مهمة جديدة"; then
    tap "اكتب المهمة"; adb shell input keyevent KEYCODE_ESCAPE; sleep 1; tap "أيام محددة"; tap "بعد صلاة"; tap "المغرب"; shot "task-new-$e"
  fi
  home
  tap "أورادي"; tap "تعديل" && shot "reading-goal-$e"; swipe 50 80 50 30; sleep 1; shot "reading-goal2-$e"
  home
  tap "المراجعة" && shot "revision-$e"; swipe 50 80 50 30; sleep 1; shot "revision2-$e"
  home
  tap "التلاوة" && sleep 3 && shot "mushaf-$e"
  home
  tap "أورادي"; swipe 50 80 50 20; sleep 1; tap "التذكيرات" && shot "reminders-$e"; swipe 50 80 50 30; sleep 1; shot "reminders2-$e"
  demo remind; adb shell cmd statusbar expand-notifications; sleep 2; shot "notifications-$e"; tap "Expand" && shot "notifications2-$e"; adb shell cmd statusbar collapse
}
walk light
# The delete button beside each task: gone at once, back with Undo, and a goal's line can be put on the list again.
home; tap "الكل"; dump; n0=$(grep -o 'content-desc="\(حذف\|إزالة من القائمة\): [^"]*"' /tmp/ui.xml | sort | uniq | tee /tmp/rows0.txt | wc -l); note "tasks with a delete button: $n0"
first=$(grep -m1 -o 'حذف: [^"]*' /tmp/rows0.txt || true); [ -n "$first" ] || note "WRONG: no task of the reader's own to delete"
tap "$first" && shot tasks-deleted; dump; grep -q "content-desc=\"$first\"" /tmp/ui.xml && note "WRONG: still listed after delete"
adb shell input tap $(python3 .github/scripts/find_node.py /tmp/ui.xml "تراجع") ; sleep 1; dump; grep -q "content-desc=\"$first\"" /tmp/ui.xml && note "undo brought it back" || note "WRONG: undo did not bring it back"
tap "إزالة من القائمة: ورد التلاوة"; sleep 7; dump; grep -q 'text="تراجع"' /tmp/ui.xml && note "WRONG: the undo bar stayed"
for i in 1 2 3 4; do grep -q "أعد إلى القائمة" /tmp/ui.xml && break; swipe 50 75 50 30; sleep 1; dump; done; shot tasks-put-back; tap "+ ورد التلاوة"
home; tap "الكل"; dump; grep -q "إزالة من القائمة: ورد التلاوة" /tmp/ui.xml && note "the goal's line is back" || note "WRONG: the goal's line did not come back"
adb shell cmd uimode night yes; sleep 2
walk dark
home; tap "الكل"; tap "$first" && shot tasks-deleted-dark; adb shell input tap $(python3 .github/scripts/find_node.py /tmp/ui.xml "تراجع"); sleep 1
# A page read by itself: after its time the wird moves from 6 pages to 7.
adb shell cmd uimode night no; sleep 1; home
tap "التلاوة"; dump; note "before: $(grep -o 'text="[^"]*التلاوة: [^"]*"' /tmp/ui.xml | head -n 1)"
sleep 60; dump; note "after a minute on the page: $(grep -o 'text="[^"]*التلاوة: [^"]*"' /tmp/ui.xml | head -n 1)"; shot mushaf-counted
# The start of a day: no count begins with an Arabic zero, which looks like the dot between two parts.
demo start; home; shot start-home; dump; cp /tmp/ui.xml /tmp/z1.xml; tap "الكل"; shot start-tasks; cp /tmp/ui.xml /tmp/z2.xml; dump; cp /tmp/ui.xml /tmp/z3.xml
home; tap "أورادي"; shot start-awrad; dump; cp /tmp/ui.xml /tmp/z4.xml; home; tap "التلاوة"; sleep 3; shot start-mushaf; dump; cp /tmp/ui.xml /tmp/z5.xml
zero=$(python3 -c "import re,glob; print(' | '.join(t for f in sorted(glob.glob('/tmp/z?.xml')) for t in re.findall('text=\"([^\"]*)\"', open(f,encoding='utf-8').read()) if re.search('(?<![٠-٩])٠ من', t)))")
if [ -n "$zero" ]; then note "WRONG: a count that starts with a zero: $zero"; else note "no count starts with a zero"; fi
demo fill
# The largest text size: nothing of the tasks page is covered.
adb shell settings put system font_scale 1.6; sleep 2; home; swipe 50 80 50 60; sleep 1; tap "الكل"; shot tasks-large; swipe 50 80 50 10; swipe 50 80 50 10; sleep 1; shot tasks-large2
home; tap "أورادي"; tap "تعديل"; shot reading-goal-large
adb shell settings put system font_scale 1.0; sleep 2
# A wird's reminder at a prayer's very minute: both come, on time.
home; adb logcat -c; demo clash
at=$(adb logcat -d -s ItqanClash | grep -o 'at [0-9]*' | tail -n 1 | cut -d' ' -f2)
if [ -n "$at" ]; then
  note "alarm kind: $(adb shell dumpsys alarm | grep -c "$PKG" ) lines; next alarm clock: $(adb shell dumpsys alarm | tr -d '\r' | grep -m1 -i 'next alarm clock information' )"
  adb shell date "$(TZ=Africa/Cairo date -d @$((at - 25)) +%m%d%H%M%Y.%S)" >/dev/null; adb shell am broadcast -a android.intent.action.TIME_SET >/dev/null 2>&1
  sleep 45
  shown=$(adb shell dumpsys notification --noredact | tr -d '\r' | grep "NotificationRecord" | grep "$PKG" | grep -o 'channel=[a-z_]*' | sort | uniq -c | tr '\n' ' ')
  note "at the prayer's minute: $shown"
  echo "$shown" | grep -q "channel=awrad" && echo "$shown" | grep -q "channel=prayer" && note "both came: the prayer and the wird" || note "WRONG: one of the two is missing"
  adb logcat -d -s ItqanAlarm | tail -n 6 | while IFS= read -r l; do note "$l"; done
else note "WRONG: no clash time"; fi
adb shell cmd locale set-app-locales $PKG --locales en || true; sleep 1
home; shot home-en; tap "My awrad" && shot awrad-en; home; tap "All" && shot tasks-en

# The backup page: Google Drive (this emulator has Google's services but no account) and the backup file.
adb shell cmd locale set-app-locales $PKG --locales ar || true; adb shell am force-stop $PKG; demo fill
back() { adb shell am start --activity-single-top -n $PKG/$ACT --es itqan.open backup >/dev/null; sleep 4; clear_dialogs; }
for m in no yes; do
  adb shell cmd uimode night $m; sleep 1; home; back; shot "backup-$m"
done
adb shell cmd uimode night no; sleep 1; home; back
# Connecting without an account: Google's own screen opens, and coming back says in words that nothing was connected.
if tap "اربط حسابك"; then sleep 8; shot backup-google; note "after Connect: $(adb shell dumpsys activity activities | tr -d '\r' | grep -m1 -i 'topResumedActivity' | sed 's/.*u0 //')"
  for i in 1 2 3 4; do adb shell input keyevent KEYCODE_BACK; sleep 3; dump; grep -q 'text="اربط حسابك"' /tmp/ui.xml && break; done
  shot backup-after; said=$(grep -o 'text="لم يكتمل الربط[^"]*"' /tmp/ui.xml | head -n 1)
  if [ -n "$said" ] && grep -q 'text="حفظ نسخة"' /tmp/ui.xml; then note "closed Google's screen: $said, and the backup file is there"; else note "WRONG: no words after Google's screen was closed"; fi
fi
# With no Google services on the phone, only the backup file shows.
adb shell pm disable-user --user 0 com.google.android.gms >/dev/null 2>&1; sleep 4; home; back; shot backup-no-google
dump; if ! grep -q 'text="النسخ الاحتياطي"' /tmp/ui.xml; then note "WRONG: not on the backup page"; elif grep -q 'text="اربط حسابك"' /tmp/ui.xml; then note "WRONG: Drive shows without Google's services"; else note "Drive hidden without Google's services"; fi
adb shell pm enable com.google.android.gms >/dev/null 2>&1

if adb logcat -d -b crash | grep -q "$PKG"; then note "CRASH:"; adb logcat -d -b crash | tail -n 40 | while IFS= read -r l; do note "$l"; done; fi
ls "$OUT" | wc -l | xargs -I{} echo "{} screenshots"
exit 0
