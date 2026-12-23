#!/usr/bin/env bash
# From $OLD to this branch with the hadith books and all eight older sharh books already on the phone: the files stay as they
# are, nothing is fetched again, and their commentaries open with no network. Then start-up time and memory of both, in turns.
set -u
PKG=com.hazem.itqan.debug; ACT=com.hazem.itqan.MainActivity; D=/tmp/upd; P=/tmp/packs; mkdir -p $D $P; : > $D/log.txt
note() { echo "$*"; echo "$*" >> $D/log.txt; }
get() { [ -s "$P/$2" ] || curl -sfL --retry 4 "https://github.com/HazemMancy/itqan/releases/download/$1/$2.gz" | gunzip > "$P/$2"; [ -s "$P/$2" ] || note "WRONG: could not get $2"; }
put() { adb push "$P/$1" /data/local/tmp/p.db >/dev/null; adb shell "run-as $PKG mkdir -p files/$2 && run-as $PKG cp /data/local/tmp/p.db files/$2/$1"; }
start() { adb shell am force-stop $PKG; sleep 1; adb shell am start -W -f 0x10008000 -n $PKG/$ACT | tr -d '\r' | sed -n 's/^TotalTime: //p'; }
files() { adb shell "run-as $PKG sh -c 'cd files && stat -c \"%n %i %s %Y\" hadith/*.db hadith-more/*.db sharh-*/*'" | tr -d '\r' | sort; }
dump() { local i xy; for i in 1 2 3 4 5; do adb shell rm -f /sdcard/ui.xml; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; if [ -s /tmp/ui.xml ]; then grep -q "t responding" /tmp/ui.xml || return; grep -o "text=\"[^\"]*t responding\"" /tmp/ui.xml | grep -qi "itqan\|إتقان" && note "WRONG: Itqan is not responding"; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Close app") && adb shell input tap $xy; sleep 2; fi; sleep 1; done; echo '<hierarchy/>' > /tmp/ui.xml; }
get hadith-v3 hadith-v3.db; get hadith-more-v2 hadith-more-v2.db
for k in fath nawawi awn tuhfa sindinasai sindimajah baji; do get sharh-v4 sharh-$k-v4.db; done; get sharh-v5 sharh-ibnrajab-v5.db
adb install -g old.apk; adb shell dumpsys deviceidle whitelist +$PKG >/dev/null; adb shell settings put system accelerometer_rotation 0
start; sleep 10; adb shell am force-stop $PKG
put hadith-v3.db hadith; put hadith-more-v2.db hadith-more
for f in $P/sharh-*.db; do n=$(basename $f .db); put $n.db ${n%-v*}; done
seen() { # reads every first-opening notice away
  local i xy; for i in 1 2 3 4 5; do dump; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "فهمت" || python3 .github/scripts/find_node.py /tmp/ui.xml "I understand") && { adb shell input tap $xy; sleep 3; continue; }
    grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && { adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }; return; done; }
start; sleep 8; seen; sleep 20; files > $D/f-old.txt; note "on the phone before: $(wc -l < $D/f-old.txt) files"
[ "$(wc -l < $D/f-old.txt)" = 10 ] || note "WRONG: not the 10 books"
measure() { # $1 a name
  local t=() i m; start >/dev/null; sleep 12
  for i in 1 2 3 4 5 6 7 8 9 10; do t+=("$(start)"); sleep 4; done
  sleep 10; adb shell dumpsys -t 60 meminfo "$(adb shell pidof $PKG | tr -d '\r')" > /tmp/mem.txt 2>&1; m=$(tr -d '\r' < /tmp/mem.txt | grep -oE 'TOTAL( PSS:)? +[0-9]+' | grep -oE '[0-9]+' | head -n 1); [ -n "$m" ] || { note "WRONG: no memory reading"; head -n 12 /tmp/mem.txt; }
  note "$1: start $(printf '%s\n' "${t[@]}" | sort -n | sed -n '5p;6p' | awk '{s+=$1} END{print int(s/NR)}') ms (median of ${t[*]}), memory on Home $((${m:-0} / 1024)) MB"
}
adb shell settings put global airplane_mode_on 1; adb shell svc wifi disable; adb shell svc data disable; sleep 3
measure "$OLD, first"
adb install -r -g new.apk || note "WRONG: the update did not install"
note "now: $(adb shell dumpsys package $PKG | grep -m1 versionName | tr -d '\r ')"
start; sleep 12; seen; files > $D/f-new.txt
diff $D/f-old.txt $D/f-new.txt && note "the ten books are untouched" || note "WRONG: a book changed"
python3 - $P > $D/look.txt <<'PY'
import glob, sqlite3, sys, os
for f in sorted(glob.glob(sys.argv[1] + '/sharh-*.db')):
    c = sqlite3.connect(f)
    for off in (3, c.execute('select count(*) from entry').fetchone()[0] // 2):
        h, body = c.execute('select hadith, body from entry where length(body) > 60 and lead = "" order by hadith limit 1 offset ?', (off,)).fetchone() or c.execute('select hadith, body from entry order by hadith limit 1 offset ?', (off,)).fetchone()
        p = next(x for x in body.split('\n') if not x.startswith('##') and len(x) > 30)
        print(os.path.basename(f), h, p[:40].replace('|', ' '), sep='|')
PY
while IFS='|' read -r f h words <&3; do
  adb shell am start --activity-single-top -n $PKG/$ACT --es itqan.open "hadith:$h" >/dev/null; sleep 4; : > /tmp/all.xml
  for i in 1 2 3 4 5 6 7 8 9 10; do adb shell input swipe 540 700 540 1900 120; done; sleep 1
  for i in 1 2 3 4 5 6; do dump; cat /tmp/ui.xml >> /tmp/all.xml; adb shell input swipe 540 1800 540 700 400; sleep 1; done
  W="$words" python3 - <<'PY' && note "opens with no network: $f, hadith $h" || { note "WRONG: $f, hadith $h does not show its commentary"; adb exec-out screencap -p > $D/miss-$h.png; grep -oh 'text="[^"]\{3,120\}' /tmp/all.xml | sort -u | head -n 25; }
import os, re, html, sys
n = lambda s: re.sub(r'[^\u0621-\u064a]', '', re.sub(r'[\u064b-\u065f\u0670]', '', s))
sys.exit(0 if n(os.environ['W'])[:26] in n(html.unescape(open('/tmp/all.xml', encoding='utf-8').read())) else 1)
PY
done 3< $D/look.txt
measure "this build, first"
adb install -r -d -g old.apk >/dev/null && measure "$OLD, second"
adb install -r -g new.apk >/dev/null && measure "this build, second"
files | diff $D/f-old.txt - >/dev/null || note "WRONG: a book changed at the end"
adb logcat -d -b crash | grep -q $PKG && { note "WRONG: crash"; adb logcat -d -b crash | tail -n 40; }
grep -q WRONG $D/log.txt && exit 1; note "ALL GOOD"
