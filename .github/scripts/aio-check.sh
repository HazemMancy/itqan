#!/usr/bin/env bash
# itqan-aio run 4 on an emulator, with a debug build of this branch: the model downloaded from the repository, the 28
# recordings of its package through the app's own listener (no alert on the 18 read right, the people's mistakes over
# their limit found), then its speed check (AioBench), with the app's memory from dumpsys. Results in /tmp/aio.
set -u
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/aio
mkdir -p "$OUT"
adb install -r new.apk > /dev/null
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb shell am start -n $PKG/$ACT > /dev/null
sleep 10
adb shell mkdir -p /data/local/tmp/aio4
adb push app/src/test/resources/aio4/vectors/vectors.json /data/local/tmp/aio4/ > /dev/null
for f in app/src/test/resources/aio4/vectors/*.s16; do adb push "$f" /data/local/tmp/aio4/ > /dev/null; done
adb shell chmod -R 755 /data/local/tmp/aio4
adb shell "run-as $PKG sh -c 'mkdir -p files/aio4-vectors && cp /data/local/tmp/aio4/* files/aio4-vectors/'"
echo "recordings on the device: $(adb shell run-as $PKG ls files/aio4-vectors | grep -c s16)"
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
run port 2400
# The speed check in a fresh start of the app, so its memory before the models open is the app's own.
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/$ACT > /dev/null; sleep 10
run bench 600
adb logcat -d | grep -E "AioCheck|AndroidRuntime|FATAL" | tail -n 80 > "$OUT/log.txt"
echo "== memory during the speed check"; cat "$OUT/meminfo.txt" 2>/dev/null
grep -h '^SUMMARY' "$OUT/aio-port.txt" | while IFS= read -r l; do echo "::notice title=itqan-aio port::$l"; done
grep -q '^PASS' "$OUT/aio-port.txt" && grep -q '^DONE' "$OUT/aio-bench.txt"
