#!/usr/bin/env bash
# Records one take of the recitation, for the launch video: scenes.sh s-pray|s-adhkar|s-hadith|s-mushaf|s-home|s-widget: the sections, one film scene at a time. Everything on screen is the app's own.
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
sw2() { sw 540 $1 540 $2 ${3:-900}; sleep ${4:-2}; }
# One scene's recording: "V name" starts it, "E" ends it; the log keeps each touch's own time.
V() { adb shell screenrecord --bit-rate 20000000 --time-limit 175 /sdcard/$1.mp4 & RP=$!; VN=$1; sleep 2; note "REC $1"; }
E() { sleep 2; adb shell pkill -2 screenrecord; wait $RP; sleep 1; adb pull /sdcard/$VN.mp4 $R/$VN.mp4 >/dev/null; note "END $VN"; }
slow() { for k in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $k $1; done; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 3; }
place() { tap "الصلاة"; tap "تحديد المكان"; any "استخدم موقعي"; sleep 15; home; }
case $1 in
s-pray) place; slow 3; V pray; tap "الصلاة"; sleep 5; sw2 1700 1000; shot pray-low; E
  slow 1; V count; sleep 14; E; slow 3
  home; tap "الصلاة"; V sounds; any "إعدادات الصلاة"; sleep 2; shot psettings; sw2 1800 900; shot psettings2; E
  home; adb emu sensor set acceleration 0:0:9.81; adb emu sensor set magnetic-field 0:30:-30; tap "القبلة"; sleep 5; shot qibla0; slow 1; V qibla
  python3 - <<'P'
import math,subprocess,time
a=0
for i in range(1,61):
    t=i/60; h=math.radians(138*(1-(1-t)**2)); subprocess.run(['adb','emu','sensor','set','magnetic-field',f'{-30*math.sin(h):.2f}:{30*math.cos(h):.2f}:-30'],capture_output=True); time.sleep(.12)
P
  sleep 5; shot qibla1; E;;
s-adhkar) slow 3; V adhkar; tap "الأذكار"; sleep 2; shot adhkar0; tap "أذكار الصباح"; sleep 3; shot adhkar1; for i in 1 2 3 4 5; do adb shell input tap 540 900; sleep 2.5; done; shot adhkar2; sw2 1700 900; for i in 1 2 3 4; do adb shell input tap 540 1200; sleep 2.5; done; shot adhkar3; E
  home; tap "الأذكار"; tap "المسبحة"; sleep 3; shot tasbih0; V tasbih; for i in $(seq 1 14); do adb shell input tap 540 1300; sleep 2.2; done; shot tasbih1; E;;
s-hadith) tap "الحديث"; tap "تنزيل كتب الحديث"; waitfor "صحيح البخاري" 60; sleep 6
  sw2 1900 700; sw2 1900 700; shot books-low; sw2 700 1900; sw2 700 1900
  slow 3; V hadith; sleep 2; sw2 1800 800 1500 3; sw2 1800 800 1500 3; sw2 700 2000 900 2; sw2 700 2000 900 2; tap "صحيح البخاري"; sleep 4; shot h-chapters; any "كتاب بدء الوحي" "بدء الوحي"; sleep 4; shot h-list; tap "الشرح والتخريج"; sleep 5; shot h-sharh; any "تحميل الشرح"; E
  waitfor "عرض الباقي" 30; sleep 3; shot h-sharh2; V sharh; sw2 1700 900 1500 3; sw2 1700 900 1500 3; tap "التخريج"; sleep 5; shot h-takhrij; sw2 1700 900 1500 3; tap "الرواة"; sleep 4; shot h-rijal; E
  any "تنزيل تراجم الرواة"; sleep 40; shot h-rijal2; V rijal; sleep 2; sw2 1700 1000 1500 3; shot h-rijal3; E
  home; tap "الحديث"; sw2 1900 500; sw2 1900 500; sw2 1900 500; shot h-low; V nawawi; any "الأربعون النووية" "الأربعين النووية"; sleep 4; sw2 1700 1000 1500 3; shot nawawi; E;;
s-mushaf) tap "المصحف"; sleep 4; shot m0; adb shell input swipe 540 1100 540 1100 900; sleep 3; shot m-menu; tap "تنزيل السعدي"; sleep 25; any "الإعراب"; sleep 2; any "تنزيل الإعراب"; sleep 15; shot irab; back; shot m1
  slow 3; V pages; sleep 2; for i in 1 2 3; do sw 200 1200 950 1200 500; sleep 4; done; shot m2; adb shell input swipe 540 1100 540 1100 900; sleep 4; shot m3; any "السعدي"; sleep 3; sw2 1700 1000 1500 3; any "الإعراب"; sleep 4; shot m-irab; sw2 1700 1100 1500 3; E
  back; home; tap "القرآن"; shot q0; for i in 1 2 3; do sw2 1800 800; shot q$i; done; sw2 600 2000; sw2 600 2000; sw2 600 2000; V search; any "بحث في القرآن" "ابحث في القرآن"; sleep 3; shot search0; any "ابحث في القرآن"; adb shell am start -n $PKG/$ACT >/dev/null; sleep 1; shot search1; E
  home; tap "المصحف"; sleep 3; adb shell input tap 540 1500; sleep 2; shot m-bar; V listen; any "استمع للصفحة" "استمع وكرّر" "استمع"; sleep 6; shot listen0; sw2 1700 1000 1200 2; shot listen1; E;;
s-home) place; tap "ضع هدفًا"; tap "ابدأ"; sleep 2; home; tap "أضف"; sleep 2; home; shot home1
  V home; sleep 4; slow 3; sw2 1800 1100 1500 3; sw2 1000 1700 1500 3; tap "الكل"; sleep 4; shot tasks; E; home; V awrad; tap "أورادي"; sleep 4; shot awrad; sw2 1700 1000 1500 3; E
  home; tap "القرآن"; V hifz; tap "الحفظ"; sleep 3; sw2 1700 1100 1500 3; tap "التقدم"; sleep 4; sw2 1700 1100 1500 3; shot progress; E
  home; tap "الإعدادات"; for i in 1 2 3 4 5 6; do dump; at "النسخ الاحتياطي" >/dev/null && break; sw2 1900 1000 600 1; done; V backup; tap "النسخ الاحتياطي"; sleep 5; shot backup; sw2 1700 1200 1500 3; E;;
s-mushaf2) tap "المصحف"; sleep 4; slow 3; V lset; sleep 1; tap "إعدادات الاستماع"; sleep 5; shot lset0; sw2 1700 1000 1500 3; shot lset1; E; back; dump; at "بحث في القرآن" >/dev/null || back; shot m0
  V find; sleep 1; tap "بحث في القرآن"; sleep 3; shot find0; any "ابحث في القرآن"; python3 $HERE/clip.py "رحمة" 2>&1 | tail -1 | tee -a $R/log.txt; sleep 2; adb shell input keyevent 279; sleep 5; shot find1; back; sleep 2; sw2 1700 1000 1500 3; shot find2; E;;
s-hadith2) tap "الحديث"; tap "تنزيل كتب الحديث"; waitfor "صحيح البخاري" 60; sleep 6; sw2 1900 700; sw2 1900 700; any "تنزيل الكتابين"; sleep 60; shot nine0; sw2 700 1900; sw2 700 1900; sw2 700 1900
  any "تراجم الرواة"; sleep 3; any "تنزيل تراجم الرواة"; sleep 45; shot rij0; back; slow 3; V nine; sleep 2; sw2 1800 800 1500 3; sw2 1800 800 1500 3; E; shot nine1; sw2 700 2000; sw2 700 2000; sw2 700 2000
  tap "صحيح البخاري"; sleep 4; tap "كتاب بدء الوحي"; sleep 4; tap "الشرح والتخريج"; sleep 5; any "تحميل الشرح"; waitfor "فتح الباري" 40; sleep 8
  V tabs; sleep 2; tap "التخريج"; sleep 5; shot takh; sw2 1700 1100 1500 3; sw2 1100 1700 1500 3; tap "الرواة"; sleep 5; shot ruw; sw2 1700 1100 1500 3; shot ruw2; E
  home; tap "الحديث"; sw2 1900 500; sw2 1900 500; sw2 1900 500; any "الأربعون النووية"; sleep 3; adb shell input tap 540 440; sleep 4; shot naw; V naw; sleep 1; sw2 1700 1100 1500 3; E;;
s-find) tap "المصحف"; sleep 4; slow 3; tap "بحث في القرآن"; sleep 4; adb shell input tap 670 255; sleep 3; V find; sleep 1; for p in "345 2030" "927 1722" "831 1872" "540 2030"; do adb shell input tap $p; sleep 2.5; done; sleep 2; shot find1; back; sleep 2; sw2 1700 1000 1500 3; shot find2; E;;
s-home2) place; tap "ضع هدفًا"; tap "ابدأ"; sleep 2; home; tap "أضف"; sleep 2; home; tap "أورادي"; sleep 3; slow 3; V wird; sleep 1; tap "قرأت ورد اليوم في مصحف آخر"; sleep 5; shot wird1; E; home; sleep 2; shot home2; V home; sleep 4; sw2 1800 1100 1500 3; sw2 1000 1700 1500 3; tap "الكل"; sleep 4; shot tasks; adb shell input tap 961 450; sleep 4; shot tasks2; E;;
s-widget2) place; tap "ضع هدفًا"; tap "ابدأ"; sleep 2; home; tap "أورادي"; tap "قرأت ورد اليوم في مصحف آخر"; home; tap "الصلاة"; tap "إعدادات الصلاة"; for i in $(seq 1 16); do dump; at "إضافة إلى الشاشة الرئيسية" >/dev/null && break; sw2 1800 1300 700 1; done; shot w0
  tap "إضافة إلى الشاشة الرئيسية"; sleep 4; shot w1; any "Add to home screen" "Add automatically" "Add" "إضافة تلقائيًا" "إضافة"; sleep 5; shot w2; any "تم"; sleep 2; shot w2b
  adb shell cmd uimode night no; adb shell input keyevent KEYCODE_HOME; sleep 4; shot w3; for i in 1 2; do sw 950 1200 100 1200 300; sleep 3; shot w4$i; done
  V widget; sleep 12; E
  adb shell input swipe 540 1200 540 1200 1200; sleep 3; shot w5;;
esac
note END; adb logcat -d -s AndroidRuntime:E | tail -20 > $R/crash.txt
exit 0

