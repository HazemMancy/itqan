#!/usr/bin/env bash
# Records one take of the recitation, for the launch video: sections.sh: a look at every section, to plan the film. Everything on screen is the app's own.
set -u
K=${1%-big}; BIG=; X=1; [ $K != $1 ] && { BIG=1; X=2; }; set -- $K
sw() { local a=(); for v in $1 $2 $3 $4; do a+=($((v*X))); done; adb shell input swipe ${a[@]} $5; }
PKG=com.hazem.itqan; ACT=com.hazem.itqan.MainActivity; HERE=launch-video/record; R=/tmp/rec; mkdir -p $R
now() { date +%s%3N; }
T0=$(now); note() { echo "$(( $(now) - T0 )) $*" | tee -a $R/log.txt; }
dump() { rm -f /tmp/ui.xml; timeout 25 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; grep -q "<hierarchy" /tmp/ui.xml 2>/dev/null || echo '<hierarchy/>' > /tmp/ui.xml; }
at() { python3 $HERE/find_node.py /tmp/ui.xml "$@"; }
tap() { dump; if grep -q "t responding" /tmp/ui.xml; then local c; c=$(at Wait) && adb shell input tap $c; sleep 3; dump; fi; local xy; xy=$(at "$@") || { note "not found: $*: $(grep -o 'text="[^"]\+"' /tmp/ui.xml | head -8 | tr '\n' ' ')"; return 1; }; note "tap $1 ($xy)"; adb shell input tap $xy; sleep 2; }
shot() { adb exec-out screencap -p > $R/$1.png; dump; cp /tmp/ui.xml $R/$1.xml; note "shot $1: $(grep -o 'text="[^"]\+"' /tmp/ui.xml | head -12 | tr '\n' ' ')"; }
rec() { adb shell screenrecord --bit-rate 16000000 --time-limit 170 /sdcard/$1.mp4 & RP=$!; note "REC $1"; (timeout 175 python3 $HERE/listen.py /tmp/$1.pcm 2>>$R/log.txt) & AP=$!; note "LISTEN"; sleep 1.5; }
stop() { adb shell pkill -2 screenrecord; wait $RP; sleep 1; pkill -f listen.py; sleep 1; note "END $1"; adb pull /sdcard/$1.mp4 $R/$1.mp4 >/dev/null; ffmpeg -loglevel error -y -f s16le -ar 48000 -ac 1 -i /tmp/$1.pcm $R/$1-appsound.flac; }
play() { note "PLAY $1"; python3 $HERE/inject.py /tmp/$1.wav 2>&1 | tail -3 | tee -a $R/log.txt; note "PLAYED $1"; }

note "abi $(adb shell getprop ro.product.cpu.abilist) android $(adb shell getprop ro.build.version.release)"
[ $BIG ] && adb shell wm density 840; adb shell wm size; adb shell wm density; adb shell settings put system accelerometer_rotation 0
adb shell settings put global heads_up_notifications_enabled 0
adb shell settings put global hide_error_dialogs 1; adb shell cmd uimode night no >/dev/null
adb emu geo fix 31.33 30.06 >/dev/null
adb shell setprop persist.sys.timezone Africa/Cairo; adb shell cmd alarm set-timezone Africa/Cairo >/dev/null 2>&1
adb install -g app.apk; note "install $?"
adb shell dumpsys package $PKG | grep -m3 'versionName\|primaryCpuAbi' | tee -a $R/log.txt
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null
adb shell cmd locale set-app-locales $PKG --locales ar >/dev/null
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command $* >/dev/null; }
demo enter; demo clock -e hhmm 0941; demo battery -e level 100 -e plugged false; demo notifications -e visible false
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 10
for i in 1 2 3 4; do dump; at "الرئيسية" >/dev/null && break; adb shell input keyevent KEYCODE_BACK; sleep 2; done
shot home
demo network -e wifi show -e level 4; demo network -e mobile hide; demo network -e satellite hide; demo status -e location hide
home() { for i in 1 2 3 4 5; do dump; at "الرئيسية" >/dev/null && { adb shell input tap $(at "الرئيسية"); sleep 2; dump; return; }; adb shell input keyevent KEYCODE_BACK; sleep 2; done; }
waitfor() { for i in $(seq 1 ${2:-30}); do dump; at "$1" >/dev/null && return 0; sleep 4; done; note "waited for $1"; return 1; }
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION; adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION
for i in 1 2 3 4 5 6; do dump; grep -q "t responding" /tmp/ui.xml && { adb shell input tap $(at Wait); sleep 3; continue; }; at "الرئيسية" >/dev/null && break; sleep 2; done
any() { for x in "$@"; do dump; at "$x" >/dev/null && { tap "$x"; return 0; }; done; note "none of: $*"; return 1; }
tap "الصلاة"; tap "تحديد المكان"; shot place0; any "استخدم موقعي" "استخدم موقعي الحالي" "موقعي الحالي"; sleep 15; shot place1; at "٠" ; home; tap "الصلاة"; shot prayer1; sw 540 1700 540 700 600; sleep 2; shot prayer2
home; tap "القبلة"; sleep 2; shot qibla
home; tap "الحديث"; tap "تنزيل كتب الحديث"; waitfor "صحيح البخاري" 60; sleep 4; shot hadith1; tap "صحيح البخاري"; sleep 4; shot hadith2; adb shell input tap 540 700; sleep 4; shot hadith3; any "الشرح والتخريج"; sleep 5; shot hadith4; home
tap "المصحف"; sleep 3; adb shell input swipe 540 1100 540 1100 900; sleep 3; tap "تنزيل السعدي"; sleep 25; shot tafsir; any "الإعراب"; sleep 3; shot irab; adb shell input keyevent KEYCODE_BACK; sleep 1; home
tap "ضع هدفًا"; tap "ابدأ"; sleep 2; shot goal1; home; shot home1; tap "القرآن"; tap "الحفظ"; shot hifz; tap "التقدم"; shot progress; home
tap "الأذكار"; tap "إحصاء الأذكار"; shot stats; home; tap "الإعدادات"; for i in 1 2 3 4 5 6 7; do sw 540 1900 540 500 600; sleep 1; shot set$i; done
note END; adb logcat -d -s AndroidRuntime:E | tail -20 > $R/crash.txt
exit 0
