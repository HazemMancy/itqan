#!/usr/bin/env bash
# Records one take of the recitation, for the launch video: takes.sh iqlab|forgot|hide. Everything on screen is the app's own.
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
WA=/tmp/wa/user-study-recordings/user_03; N=$HERE/audio
mic() { # mic N quiet file [from to]: one take's sound, with a minute of quiet after it
  ffmpeg -loglevel error -y -i "$3" -ar 16000 -ac 1 -af "${4:+atrim=$4:$5,asetpts=PTS-STARTPTS,}loudnorm=I=-20:TP=-2,aresample=16000,adelay=$(python3 -c "print(int($2*1000))"),apad=pad_dur=60" -f s16le /tmp/mic$1.s16; }
# Recitation: the models first
for i in 1 2 3 4 5 6; do dump; grep -q "t responding" /tmp/ui.xml && { adb shell input tap $(at Wait); sleep 3; continue; }; at "الرئيسية" >/dev/null && break; sleep 2; done; k=1; while at "التلاوة" $((k+1)) >/dev/null; do k=$((k+1)); done
tap "التلاوة" $k; shot recite0
tap "فهمت"; sleep 3; shot recite1
for i in $(seq 1 40); do sleep 5; dump; at "ابدأ الاستماع" >/dev/null && break; done; shot recite-ready

U=/tmp/wa/user-study-recordings; P=
wa() { mic 1 2.5 $U/user_$1/Tajweed__$2__incorrect.wav; mic 2 2 $U/user_$1/Tajweed__$2__correct.wav; W=30; }
case $1 in
iqlab) S="البلد"; wa 03 Iqlab__T4_2;;
qalqala1) S="البروج"; wa 04 Qalqala__T7_3;;
qalqala2) S="التكوير"; wa 09 Qalqala__T7_2;;
ikhfa1) S="عبس"; wa 14 Ikhfa__T6_1;;
ikhfa2) S="عبس"; wa 15 Ikhfa__T6_1;;
madd1) S="العصر"; wa 09 Mad_Tabeei__T1_3;;
madd2) S="الغاشية"; wa 12 Mad_Tabeei__T1_1;;
idgham1) S="المطففين"; P="ص ٥٨٨"; wa 10 Idgham_Ghunnah__T8_1;;
idgham2) S="المطففين"; P="ص ٥٨٨"; wa 11 Idgham_Ghunnah__T8_2;;
nogh1) S="الفجر"; wa 09 Idgham_NoGhunnah__T9_1;;
word) S="البقرة"; P="ص ٢٧"; W=48; mic 1 2.5 $N/test-051.flac 55.6 66.6; mic 2 2 $N/test-036.flac 0.95 11.6;;
clean1) S="القدر"; W=65; mic 1 2.5 $U/user_12/Tajweed__Idgham_Shafawi__T10_3__correct.wav;;
clean2) S="القدر"; W=65; mic 1 2.5 $U/user_15/Tajweed__Idgham_Shafawi__T10_3__correct.wav;;
idgham08) S="المطففين"; P="ص ٥٨٨"; wa 08 Idgham_Ghunnah__T8_1;;
idgham13) S="المطففين"; P="ص ٥٨٨"; wa 13 Idgham_Ghunnah__T8_1;;
clean07) S="القدر"; W=70; mic 1 2.5 $U/user_07/Tajweed__Idgham_Shafawi__T10_3__correct.wav;;
clean03) S="القدر"; W=70; mic 1 2.5 $U/user_03/Tajweed__Idgham_Shafawi__T10_3__correct.wav;;
clean04) S="القدر"; W=70; mic 1 2.5 $U/user_04/Tajweed__Idgham_Shafawi__T10_3__correct.wav;;
cleantwice12) S="القدر"; W=100; C=$U/user_12/Tajweed__Idgham_Shafawi__T10_3__correct.wav; ffmpeg -loglevel error -y -i $C -i $C -filter_complex "[0]atrim=0:9.2[a];[1]atrim=.3:9.2,asetpts=PTS-STARTPTS[b];[a][b]concat=n=2:v=0:a=1" /tmp/twice.wav; mic 1 2.5 /tmp/twice.wav;;
shaf12) S="القدر"; wa 12 Idgham_Shafawi__T10_3; W=60;;
shaf07) S="القدر"; wa 07 Idgham_Shafawi__T10_3; W=60;;
shaf03) S="القدر"; wa 03 Idgham_Shafawi__T10_3; W=60;;
hide07) S="القدر"; W=70; mic 1 2.5 $U/user_07/Tajweed__Idgham_Shafawi__T10_3__correct.wav;;
hide97) S="القدر"; W=70; mic 1 2.5 $U/user_12/Tajweed__Idgham_Shafawi__T10_3__correct.wav;;
hide103) S="العصر"; W=60; mic 1 2.5 $U/user_09/Tajweed__Mad_Tabeei__T1_3__correct.wav;;
hide) S="البقرة"; P="ص ١٦"; W=165; mic 1 2.5 $N/train-113.flac 2.1 46.9;;
esac
tap "اختر السورة"; for i in $(seq 1 40); do dump; at "$S" >/dev/null && break; if [ $i -le 5 ]; then sw 540 1650 540 700 150; sleep 2; else sw 540 1500 540 900 700; sleep 1; fi
  grep -q 'text="الهمزة"' /tmp/ui.xml && { sw 540 800 540 1500 700; sw 540 800 540 1500 700; sleep 1; }; done
tap "$S"; sleep 3
[ -n "$P" ] && { for i in $(seq 1 20); do dump; at "$P" >/dev/null && break; sw 300 437 900 437 500; sleep 1; done; tap "$P"; sleep 2; }
[[ $1 = hide* ]] && { tap "إخفاء"; sleep 2; }
shot ready
D=/sdcard/Android/data/$PKG/files; adb shell mkdir -p $D; adb root; sleep 3; for f in /tmp/mic?.s16; do adb push $f $D/ >/dev/null; done; adb shell "chown \$(stat -c %u:%g /data/data/$PKG) $D $D/mic*.s16; chmod 666 $D/mic*.s16; ls -la $D" | tee -a $R/log.txt
[ -z "$BIG" ] && for z in 1; do adb shell screenrecord --bit-rate 20000000 --time-limit 180 /sdcard/take.mp4 & RP=$!; note "REC"; sleep 2; done
[ $BIG ] && { pip install -q pillow; python3 $HERE/grab.py $R/f $T0 & GP=$!; }
for k in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $k 3; done; sleep 1
tap "ابدأ الاستماع"
case $1 in hide*|clean*) SOLO=1;; *) SOLO=;; esac
if [ $SOLO ]; then sleep $W; dump; cp /tmp/ui.xml $R/a.xml; else
  sleep 8; for i in $(seq 1 40); do dump; RT=$(grep -o 'text="أعد[^"]*"' /tmp/ui.xml | head -1 | cut -d'"' -f2); [ -n "$RT" ] && break; done
  note "button: $RT"; cp /tmp/ui.xml $R/a.xml; XY=$(at "$RT"); [ $1 = word ] && sleep 9; adb shell input tap $XY; note "tapped"
  sleep $W; dump; cp /tmp/ui.xml $R/b.xml
fi
adb shell input tap $((121*X)) $((2242*X)); sleep 6; adb exec-out screencap -p > $R/c.png
[ $BIG ] && { touch $R/f/stop; wait $GP; rm $R/f/stop; ls $R/f | wc -l; }
[ -z "$BIG" ] && { adb shell pkill -2 screenrecord; wait $RP; sleep 1; adb pull /sdcard/take.mp4 $R/take.mp4 >/dev/null; }; note END
for x in a b; do [ -f $R/$x.xml ] && note "$x: $(grep -o 'text="[^"]\+"' $R/$x.xml | tr '\n' ' ')"; done
adb logcat -d -v epoch -s ItqanFeed:I screenrecord:V | tail -5 | tee -a $R/log.txt; note "epoch0 $T0"; adb logcat -d -s AndroidRuntime:E | tail -20 > $R/crash.txt
exit 0
