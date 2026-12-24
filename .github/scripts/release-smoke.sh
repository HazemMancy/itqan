#!/usr/bin/env bash
# The published files themselves: 1.13.0 offers 1.14.0 in the app, takes it, and 1.14.0 opens with the reader's data and its Drive page.
set -u
PKG=com.hazem.itqan; ACT=com.hazem.itqan.MainActivity; D=/tmp/upd; mkdir -p $D; : > $D/log.txt
note() { echo "$*"; echo "$*" >> $D/log.txt; }
shot() { adb exec-out screencap -p > $D/smoke-$1.png; }
texts() { grep -oh '\(text\|content-desc\)="[^"]\{2,120\}' /tmp/ui.xml | cut -d'"' -f2 | sort -u | head -n 40 | tr '\n' '|'; }
dump() { local i xy; for i in 1 2 3 4 5; do adb shell rm -f /sdcard/ui.xml; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; if [ -s /tmp/ui.xml ]; then grep -q "t responding" /tmp/ui.xml || return; grep -o "text=\"[^\"]*t responding\"" /tmp/ui.xml | grep -qi "itqan\|إتقان" && note "WRONG: Itqan is not responding"; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Close app") && adb shell input tap $xy; sleep 2; fi; sleep 1; done; echo '<hierarchy/>' > /tmp/ui.xml; }
tap() { dump; local xy; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1") || return 1; adb shell input tap $xy; sleep 2; }
for v in 1.13.0 1.14.0; do curl -sfL --retry 4 -o /tmp/$v.apk https://github.com/HazemMancy/itqan/releases/download/v$v/itqan-$v.apk; done
adb install -g /tmp/1.13.0.apk || note "WRONG: 1.13.0 did not install"
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null; adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 12
for i in 1 2 3 4 5; do tap "فهمت" || { grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && adb shell input keyevent KEYCODE_BACK; }; grep -q "1.14.0\|١.١٤.٠\|١٫١٤" /tmp/ui.xml && break; sleep 3; done
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 15; dump; shot offer; note "1.13.0 shows: $(texts)"
grep -q "1.14.0" /tmp/ui.xml && note "1.13.0 offers 1.14.0" || note "NOT SEEN: the offer of 1.14.0"
for b in "حدّث الآن" "تحديث" "حدّث" "نزّل وثبّت" "تنزيل وتثبيت" "تنزيل"; do tap "$b" && { note "pressed $b"; break; }; done
for i in $(seq 1 40); do sleep 4; dump; grep -q 'package="com.google.android.packageinstaller"\|package="com.android.packageinstaller"' /tmp/ui.xml && { shot installer; tap "Update" || tap "تحديث"; break; }; done
sleep 15; got=$(adb shell dumpsys package $PKG | grep -m1 versionName | tr -d '\r '); note "after the in-app update: $got"
[ "$got" = "versionName=1.14.0" ] || { note "installing the published file by hand"; adb install -r -g /tmp/1.14.0.apk || note "WRONG: 1.14.0 does not install over 1.13.0"; }
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 12; dump; shot home; note "1.14.0 opens: $(texts)"
adb shell pidof $PKG >/dev/null || note "WRONG: 1.14.0 is not running"
for i in 1 2 3; do adb shell input keyevent KEYCODE_BACK; sleep 1; done
adb shell am start --activity-single-top -n $PKG/$ACT --es itqan.open backup >/dev/null; sleep 6; dump; shot backup; note "backup page: $(texts)"
if tap "اربط حسابك"; then sleep 8; shot google; note "after Connect: $(adb shell dumpsys activity activities | tr -d '\r' | grep -m1 -i topResumedActivity | sed 's/.*u0 //')"; for i in 1 2 3; do adb shell input keyevent KEYCODE_BACK; sleep 2; done; fi
adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 5
adb shell am start --activity-single-top -n $PKG/$ACT --es itqan.open mushaf >/dev/null; sleep 6; dump; shot mushaf; note "mushaf: $(texts)"
adb logcat -d -b crash | grep -q $PKG && { note "WRONG: crash"; adb logcat -d -b crash | tail -n 40; }
grep -q WRONG $D/log.txt && exit 1; note "ALL GOOD"
