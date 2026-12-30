#!/usr/bin/env bash
# Records Itqan as released, for the launch video. Everything on screen is the app's own.
set -u
PKG=com.hazem.itqan; ACT=com.hazem.itqan.MainActivity; HERE=launch-video/record; R=/tmp/rec; mkdir -p $R
now() { date +%s%3N; }
T0=$(now); note() { echo "$(( $(now) - T0 )) $*" | tee -a $R/log.txt; }
dump() { rm -f /tmp/ui.xml; timeout 25 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; grep -q "<hierarchy" /tmp/ui.xml 2>/dev/null || echo '<hierarchy/>' > /tmp/ui.xml; }
at() { python3 $HERE/find_node.py /tmp/ui.xml "$@"; }
tap() { dump; if grep -q "t responding" /tmp/ui.xml; then local c; c=$(at Wait) && adb shell input tap $c; sleep 3; dump; fi; local xy; xy=$(at "$@") || { note "not found: $*: $(grep -o 'text="[^"]\+"' /tmp/ui.xml | head -8 | tr '\n' ' ')"; return 1; }; note "tap $1 ($xy)"; adb shell input tap $xy; sleep 2; }
shot() { adb exec-out screencap -p > $R/$1.png; dump; cp /tmp/ui.xml $R/$1.xml; note "shot $1: $(grep -o 'text="[^"]\+"' /tmp/ui.xml | head -12 | tr '\n' ' ')"; }
rec() { adb shell screenrecord --bit-rate 16000000 --time-limit 170 /sdcard/$1.mp4 & RP=$!; note "REC $1"; (timeout 175 parec -d out.monitor --format=s16le --rate=48000 --channels=1 > /tmp/$1.pcm) & AP=$!; sleep 1.5; }
stop() { adb shell pkill -2 screenrecord; wait $RP; sleep 1; kill $AP 2>/dev/null; pkill parec; note "END $1"; adb pull /sdcard/$1.mp4 $R/$1.mp4 >/dev/null; ffmpeg -loglevel error -y -f s16le -ar 48000 -ac 1 -i /tmp/$1.pcm $R/$1-appsound.flac; }
play() { note "PLAY $1"; paplay -d mic /tmp/$1.wav; note "PLAYED $1"; }

note "abi $(adb shell getprop ro.product.cpu.abilist) android $(adb shell getprop ro.build.version.release)"
adb shell settings put system accelerometer_rotation 0
adb shell settings put global heads_up_notifications_enabled 0
adb shell cmd uimode night no >/dev/null
adb emu geo fix 31.33 30.06 >/dev/null
adb shell setprop persist.sys.timezone Africa/Cairo; adb shell cmd alarm set-timezone Africa/Cairo >/dev/null 2>&1
adb install -g app.apk; note "install $?"
adb shell dumpsys package $PKG | grep -m3 'versionName\|primaryCpuAbi' | tee -a $R/log.txt
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null
adb shell cmd locale set-app-locales $PKG --locales ar >/dev/null
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command $* >/dev/null; }
demo enter; demo clock -e hhmm 0941; demo battery -e level 100 -e plugged false; demo network -e mobile hide; demo notifications -e visible false
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 10
for i in 1 2 3 4; do dump; at "الرئيسية" >/dev/null && break; adb shell input keyevent KEYCODE_BACK; sleep 2; done
shot home
for u in user_03; do for k in correct incorrect; do ffmpeg -loglevel error -y -i /tmp/wa/user-study-recordings/$u/Tajweed__Iqlab__T4_2__$k.wav -ar 48000 -ac 1 -af loudnorm=I=-20:TP=-2 /tmp/$k.wav; done; done

# Recitation: the models first
dump; k=1; while at "التلاوة" $((k+1)) >/dev/null; do k=$((k+1)); done
tap "التلاوة" $k; shot recite0
tap "فهمت"; sleep 3; shot recite1
for i in $(seq 1 40); do sleep 5; dump; at "ابدأ الاستماع" >/dev/null && break; done; shot recite-ready
tap "اختر السورة"; shot picker
for i in $(seq 1 40); do dump; at "البلد" >/dev/null && break; if [ $i -le 5 ]; then adb shell input swipe 540 1650 540 700 150; sleep 2; else adb shell input swipe 540 1500 540 900 700; sleep 1; fi
  grep -q 'text="الهمزة"' /tmp/ui.xml && { adb shell input swipe 540 800 540 1500 700; adb shell input swipe 540 800 540 1500 700; sleep 1; }; done; shot picker2
tap "البلد"
sleep 3; shot balad
adb emu avd hostmicon; note "hostmicon $?"
rec recite
tap "ابدأ الاستماع"; sleep 5
pactl list short source-outputs | tee -a $R/log.txt; pactl list short sink-inputs | tee -a $R/log.txt
play incorrect; sleep 5; shot after-wrong
if grep -q 'لا يصل صوت\|ينتظر أول كلمات' /tmp/ui.xml; then note "mic silent: second way"; adb emu help-verbose 2>/dev/null | grep -i -A1 mic | tee -a $R/log.txt; pactl list sources | grep -E 'Name|State' | tee -a $R/log.txt; ps aux | grep -o 'qemu-system.*' | head -1 | cut -c1-600 >> $R/log.txt; adb emu avd hostmicoff; sleep 1; adb emu avd hostmicon; play incorrect; sleep 5; shot after-wrong2; fi
play correct; sleep 6; shot after-right
tap "أوقف الاستماع"; sleep 4
stop recite
shot result
adb logcat -d -s AndroidRuntime:E | tail -20 > $R/crash.txt
# Home and tabs, moving. Animations run at a third of their speed here and the video is sped up by three later, so the
# emulator's slow drawing still gives smooth motion.
for i in 1 2 3 4; do dump; at "الرئيسية" >/dev/null && break; adb shell input keyevent KEYCODE_BACK; sleep 2; done; shot back
for k in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $k 3; done
[ "$2" = notour ] && exit 0
rec tour
sleep 2; adb shell input swipe 540 1800 540 600 2600; sleep 3; adb shell input swipe 540 1800 540 600 2600; sleep 3; adb shell input swipe 540 600 540 1800 2200; adb shell input swipe 540 600 540 1800 2200; sleep 3
for t in "القرآن" "الحديث" "الصلاة" "الأذكار"; do tap "$t"; sleep 3; adb shell input swipe 540 1700 540 900 2400; sleep 3; done
stop tour
adb shell dumpsys gfxinfo $PKG | grep -m6 'frames\|percentile' >> $R/log.txt
exit 0
