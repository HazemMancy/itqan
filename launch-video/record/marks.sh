#!/usr/bin/env bash
# Real recordings with real mistakes, one after another, for the pictures of the features post: marks.sh KIND. Everything on screen is the app's own.
set -u
BIG=; X=1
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

# One start after another, each with the next recording; a picture and the texts of the screen when the app says something.
IK=https://huggingface.co/datasets/MuazAhmad7/Surah_Ikhlas-Labeled_Dataset/resolve/main/data
ik() { local n=0; for f in $*; do curl -fsSL --retry 4 -o /tmp/$f.wav $IK/$f.wav && { n=$((n+1)); mic $n 2.5 /tmp/$f.wav; note "mic$n = $f"; }; done; N=$n; }
P=; W=40
case $1 in
haraka1) S="الإخلاص"; ik ID52V4F ID69V4F ID142V4F ID266V4F ID12V4F;;
haraka2) S="الإخلاص"; ik ID14V4F ID15V4F ID38V4F ID90V4F ID26V4F;;
haraka3) S="الإخلاص"; ik ID43V4F ID9V4F ID2V4F ID10V4F ID7V4F;;
qalqala) S="الإخلاص"; ik ID1V2F ID2V2F ID8V2F ID9V2F ID12V2F ID14V2F ID16V2F ID17V2F;;
forgot60) S="البقرة"; P="ص ٩"; W=290; N=1; pip install -q pyarrow requests; curl -fsSL -o /tmp/nl.parquet https://huggingface.co/datasets/nurlingo/quran-recitation-events/resolve/main/audio/train.parquet
  python3 -c "
import pyarrow.parquet as q
for r in q.read_table('/tmp/nl.parquet').to_pylist():
    if r['case_id']=='train-042': open('/tmp/t42.flac','wb').write(r['audio']['bytes'])"
  mic 1 2.5 /tmp/t42.flac 0 80;;
shafawi) S="القدر"; N=3; W=70; U=/tmp/wa/user-study-recordings; k=0; for u in 12 07 03; do k=$((k+1)); mic $k 2.5 $U/user_$u/Tajweed__Idgham_Shafawi__T10_3__incorrect.wav; done;;
esac
pick() { # the surah, chosen from the list and checked
for t in 1 2 3; do
  tap "اختر السورة"; for i in $(seq 1 40); do dump; at "$S" >/dev/null && { sleep 2; dump; break; }; if [ $i -le 5 ]; then sw 540 1650 540 700 150; sleep 2; else sw 540 1500 540 900 700; sleep 1; fi
  [ "$S" = "القدر" ] && grep -q 'text="الهمزة"' /tmp/ui.xml && { sw 540 800 540 1500 700; sw 540 800 540 1500 700; sleep 1; }; done
  adb shell input tap $(at "$S"); sleep 3; dump; grep -q "text=\"سورة $S\"" /tmp/ui.xml && break; note "picked another: $(grep -o 'text="سورة[^"]*"' /tmp/ui.xml | head -1)"
done; }
pick
[ -n "$P" ] && { for i in $(seq 1 20); do dump; at "$P" >/dev/null && break; sw 300 437 900 437 500; sleep 1; done; tap "$P"; sleep 2; }
shot ready
D=/sdcard/Android/data/$PKG/files; adb shell mkdir -p $D; adb root; sleep 3; for f in /tmp/mic?.s16; do adb push $f $D/ >/dev/null; done; adb shell "chown \$(stat -c %u:%g /data/data/$PKG) $D $D/mic*.s16; chmod 666 $D/mic*.s16"
for n in $(seq 1 $N); do
  [ $n -gt 1 ] && { dump; grep -q "text=\"سورة $S\"" /tmp/ui.xml || pick; }
  for i in $(seq 1 12); do dump; if at "ابدأ الاستماع" >/dev/null; then adb shell input tap $(at "ابدأ الاستماع"); break; elif at "سمّع مرة أخرى" >/dev/null; then adb shell input tap $(at "سمّع مرة أخرى"); sleep 2; else sleep 2; fi; done
  note "start $n"; T=$(now); m=0; last=
  while [ $(( $(now)-T )) -lt $((W*1000)) ]; do dump; if at "اضغط الميكروفون وابدأ التلاوة" >/dev/null && [ $(( $(now)-T )) -gt 15000 ]; then break; fi
    x=$(grep -o 'text="\(في كلمة\|نسيت\|قرأت\|أضفت\|زدت\)[^"]*"' /tmp/ui.xml | tr '\n' ' ')
    [ -n "$x" ] && [ "$x" != "$last" ] && { last="$x"; m=$((m+1)); for s in 1 2 3; do adb exec-out screencap -p > $R/t$n-$m-$s.png; sleep 1; done; cp /tmp/ui.xml $R/t$n-$m.xml; note "SAID $n-$m: $x"; }
  done
  adb exec-out screencap -p > $R/t$n-end.png; cp /tmp/ui.xml $R/t$n-end.xml
  adb shell input tap 121 2242; sleep 7; adb exec-out screencap -p > $R/t$n-after.png
done
note END; adb logcat -d -s AndroidRuntime:E | tail -20 > $R/crash.txt
exit 0
