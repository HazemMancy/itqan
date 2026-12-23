#!/usr/bin/env bash
# An update from $OLD (1.12.0, 1.12.1 or 1.13.0) to this branch: a memorizing goal, portions, days, mistakes and reminders set before it all stay.
set -u
PKG=com.hazem.itqan.debug; ACT=com.hazem.itqan.MainActivity; D=/tmp/upd; mkdir -p $D; : > $D/log.txt
note() { echo "$*"; echo "$*" >> $D/log.txt; }
prefs() { adb shell am force-stop $PKG; adb exec-out run-as $PKG cat shared_prefs/itqan.xml > "$1"; }
launch() { adb shell am start -W -f 0x10008000 -n $PKG/$ACT >/dev/null; sleep 12; adb shell pidof $PKG >/dev/null || { note "WRONG: not running after launch"; adb shell dumpsys activity exit-info $PKG | head -n 30; adb logcat -d -b crash | tail -n 40; adb logcat -d | grep -i "itqan" | tail -n 30; }; }
adb install -g old.apk; adb shell dumpsys deviceidle whitelist +$PKG >/dev/null; launch; prefs $D/a.xml
python3 .github/scripts/update_prefs.py seed $D/a.xml $D/b.xml
adb push $D/b.xml /data/local/tmp/itqan.xml >/dev/null; adb shell chmod 644 /data/local/tmp/itqan.xml
adb shell run-as $PKG cp /data/local/tmp/itqan.xml shared_prefs/itqan.xml
launch; prefs $D/old.xml
note "old: $(adb shell dumpsys package $PKG | grep -m1 versionName | tr -d '\r ')"
adb install -r -g new.apk || note "WRONG: the update did not install"
launch; prefs $D/new.xml; launch; prefs $D/new2.xml
note "new: $(adb shell dumpsys package $PKG | grep -m1 versionName | tr -d '\r ')"
python3 .github/scripts/update_prefs.py compare $D/old.xml $D/new.xml $D/new2.xml | tee -a $D/log.txt
adb logcat -d -b crash | grep -q $PKG && { note "WRONG: crash"; adb logcat -d -b crash | tail -n 30; }
grep -q WRONG $D/log.txt || { grep -q "compared" $D/log.txt && note "ALL GOOD"; }
grep -q WRONG $D/log.txt && exit 1; grep -q 'ALL GOOD' $D/log.txt
