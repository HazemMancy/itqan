#!/usr/bin/env bash
# itqan-aio on an emulator, with a debug build of this branch: the 28 reference clips of its package through the real
# models and judge with the app's own words (verdicts that differ, live scores against the package's), then its speed
# check (AioBench), with the app's memory from dumpsys. Results in /tmp/aio.
set -u
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/aio
mkdir -p "$OUT"
adb install -r new.apk > /dev/null
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb shell am start -n $PKG/$ACT > /dev/null
sleep 10
adb shell mkdir -p /data/local/tmp/aio-ref/audio
adb push app/src/test/resources/aio-run3/reference.json /data/local/tmp/aio-ref/ > /dev/null
adb push app/src/test/resources/aio-run3/audio/. /data/local/tmp/aio-ref/audio/ > /dev/null
adb shell chmod -R 755 /data/local/tmp/aio-ref
adb shell "run-as $PKG sh -c 'mkdir -p files/aio-ref/audio && cp /data/local/tmp/aio-ref/reference.json files/aio-ref/ && cp /data/local/tmp/aio-ref/audio/* files/aio-ref/audio/'"
echo "clips on the device: $(adb shell run-as $PKG ls files/aio-ref/audio | wc -l)"
run() {
  local what=$1 limit=$2 t=0
  adb shell am broadcast -n $PKG/com.hazem.itqan.harakat.AioCheckReceiver --es what "$what" > /dev/null
  while [ $t -lt $limit ]; do
    sleep 10; t=$((t+10))
    adb shell run-as $PKG cat files/aio-$what.txt > "$OUT/aio-$what.txt" 2>/dev/null
    grep -q '^DONE' "$OUT/aio-$what.txt" 2>/dev/null && break
    # While the speed check runs, the app's memory now and then.
    [ "$what" = bench ] && adb shell dumpsys meminfo $PKG | grep -E 'TOTAL PSS|TOTAL RSS|Native Heap  ' | tr -s ' ' | tr '\n' ' ' >> "$OUT/meminfo.txt" && echo >> "$OUT/meminfo.txt"
  done
  cat "$OUT/aio-$what.txt"
}
run port 1500
# The speed check in a fresh start of the app, so its memory before the models open is the app's own.
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/$ACT > /dev/null; sleep 10
run bench 600
adb logcat -d | grep -E "AioCheck|AndroidRuntime|FATAL" | tail -n 80 > "$OUT/log.txt"
echo "== memory during the speed check"; cat "$OUT/meminfo.txt" 2>/dev/null
grep -h '^SUMMARY' "$OUT/aio-port.txt" | while IFS= read -r l; do echo "::notice title=itqan-aio port::$l"; done
grep -q '^DONE' "$OUT/aio-port.txt" && grep -q '^DONE' "$OUT/aio-bench.txt"
