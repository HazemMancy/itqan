#!/usr/bin/env bash
# Screenshots of the sharh tab for hadiths that the v6 packs cover, on the emulator. The packs aren't published yet at this point:
# they come from the job before (in /tmp/packs) and are put into the debug app's own folder, with the hadith books and the older
# packs from this repository's releases. Any missing commentary or crash fails the run. Shots go to /tmp/shots.
set -u
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots
mkdir -p "$OUT"
: > /tmp/ui.txt
note() { echo "$*"; echo "$*" >> /tmp/ui.txt; }
bad=0
adb logcat -c || true
adb install -r -g app/build/outputs/apk/debug/*x86_64*.apk 2>/dev/null || adb install -r -g "$(ls app/build/outputs/apk/debug/*.apk | head -n 1)"
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
adb shell settings put system accelerometer_rotation 0
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap() {
  dump
  local xy; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1") || { note "not found on screen: $1"; return 1; }
  adb shell input tap $xy; sleep 2
}
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
put() { # file, folder in the app
  adb push "$1" /data/local/tmp/p.db >/dev/null
  adb shell "run-as $PKG mkdir -p files/$2 && run-as $PKG cp /data/local/tmp/p.db files/$2/$(basename "$1") && rm /data/local/tmp/p.db"
}
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 6
adb shell am force-stop $PKG
put /tmp/packs/hadith-v3.db hadith
put /tmp/packs/hadith-more-v2.db hadith-more
for f in /tmp/packs/sharh-*.db; do n=$(basename "$f" .db); put "$f" "${n%-v*}"; done
adb shell "run-as $PKG ls -R files" | grep '\.db' | while IFS= read -r l; do note "on the phone: $l"; done
adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 6
for i in 1 2 3 4 5 6; do
  dump
  if grep -q "t responding" /tmp/ui.xml; then tap "Close app" || adb shell input keyevent KEYCODE_BACK
  elif grep -q 'text="فهمت"' /tmp/ui.xml; then tap "فهمت"
  elif grep -q 'text="I understand"' /tmp/ui.xml; then tap "I understand"
  elif grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml; then adb shell input keyevent KEYCODE_BACK
  else break; fi
  sleep 2
done
look() { # name, hadith id, words that must be on the page, then tabs to tap for further shots
  local name=$1 id=$2 want=$3; shift 3
  adb shell am start --activity-single-top -n $PKG/$ACT --es itqan.open "hadith:$id" >/dev/null; sleep 4
  # the page before may have left the list scrolled down
  for _ in 1 2 3; do adb shell input swipe 540 800 540 1900 150; done; sleep 1
  # a long hadith pushes the sharh below the first screen, so the second one counts too
  dump; cp /tmp/ui.xml /tmp/ui1.xml; shot "$name"
  adb shell input swipe 540 1900 540 900 400; sleep 1; dump; shot "$name-2"
  if grep -q "$want" /tmp/ui1.xml /tmp/ui.xml; then note "$name ($id): $want"; else
    note "WRONG: $name ($id): '$want' is not on the page"; bad=1
    grep -ho 'text="[^"]\{3,160\}' /tmp/ui1.xml /tmp/ui.xml | head -n 24 | while IFS= read -r l; do note "    $l"; done
  fi
  local n=3 t
  for t in "$@"; do
    adb shell input swipe 540 900 540 1900 400; sleep 1
    if tap "$t"; then adb shell input swipe 540 1700 540 1100 400; sleep 1; shot "$name-$n"; else bad=1; fi
    n=$((n + 1))
  done
}
adb shell cmd locale set-app-locales $PKG --locales ar || true; sleep 3
while IFS='|' read -r name id want tab <&3; do
  case "$name" in ''|'#'*) continue;; esac
  if [ -n "$tab" ]; then look "$name" "$id" "$want" "$tab"; else look "$name" "$id" "$want"; fi
done 3< .github/scripts/sharh6-preview.txt
adb shell cmd locale set-app-locales $PKG --locales en || true; sleep 3
look en-bukhari 3109 "Irshad al-Sari"
if adb logcat -d -b crash | grep -q "$PKG"; then note "WRONG: a crash"; adb logcat -d -b crash | tail -n 30; bad=1; fi
exit $bad
