#!/usr/bin/env bash
# The corrected adhkar reaching 1.18.0 as data, with no new version of the app.   adhkar-data.sh <api> <feed|real> <shard>
#   feed: v1.18.0's code reading a catalogue on this machine; real: the released itqan-1.18.0.apk reading ours on main.
set -u
api=$1; T0=$(date +%s); mkdir -p /tmp/shots
adb() { local t=60; case "${1:-}" in install) t=240;; wait-for-device) t=120;; esac; case "$*" in *uiautomator*) t=25;; esac; timeout $t adb "$@" </dev/null; }
MODE=$2; PKG=com.hazem.itqan.debug; [ "$MODE" = real ] && PKG=com.hazem.itqan
 ACT=com.hazem.itqan.MainActivity; S=.github/scripts
OUT=/tmp/shots; LOG=$OUT/adhkar-data-$MODE-api$api.txt; : > $LOG
note() { echo "[$(( $(date +%s) - T0 ))s] $*"; echo "$*" >> $LOG; }
okif() { if eval "$2"; then note "ok: $1"; else note "WRONG: $1"; fi; }
shot() { adb exec-out screencap -p > "$OUT/ad-$MODE-api$api-$1.png"; }
dump() { local i; for i in 1 2 3; do rm -f /tmp/ui.xml; adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; grep -q "<hierarchy" /tmp/ui.xml 2>/dev/null && { grep -q "t responding" /tmp/ui.xml || return 0; adb shell input tap $(python3 $S/find_node.py /tmp/ui.xml "Close app" || python3 $S/find_node.py /tmp/ui.xml "Wait"); }; sleep 1; done; echo '<hierarchy/>' > /tmp/ui.xml; }
tap() { dump; local xy; xy=$(python3 $S/find_node.py /tmp/ui.xml "$1") || return 1; adb shell input tap $xy; sleep 2; }
open() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT --es itqan.open "$1" >/dev/null; sleep 6; adb shell dumpsys window | grep -q "mCurrentFocus.*$PKG" || { adb shell input keyevent KEYCODE_BACK; sleep 2; }; }
setup() { for p in POST_NOTIFICATIONS ACCESS_COARSE_LOCATION ACCESS_FINE_LOCATION; do adb shell pm grant $PKG android.permission.$p >/dev/null 2>&1; done
  adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1; adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1; adb shell cmd locale set-app-locales $PKG --locales ar >/dev/null 2>&1; }
size=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -n1); W=${size%x*}; H=${size#*x}
say() { open "adhkar:$1"; local i; for i in $(seq 1 15); do dump; grep -q "يَؤُودُهُ\|يَنْفُثُ" /tmp/ui.xml && break; sleep 2; done; for i in $(seq 1 $2); do adb shell input tap $((W / 2)) $((H * 40 / 100)); sleep 0.6; done; sleep 1; }   # the first dhikr, $2 times
db() { adb exec-out cat $D/databases/dhikr.db > /tmp/d.db; python3 - <<'P'
import sqlite3
d=sqlite3.connect('/tmp/d.db')
print(";".join(f"{k[:14]}…{k[-12:]}={n}" for k,n in d.execute("select k,sum(n) from counts group by k order by k")))
P
}
total() { adb exec-out cat $D/databases/dhikr.db > /tmp/d.db; python3 -c "import sqlite3;print(sqlite3.connect('/tmp/d.db').execute('select coalesce(sum(n),0) from counts').fetchone()[0])"; }
stats() { open tasbih; adb shell input keyevent KEYCODE_BACK; sleep 2; tap "الأذكار"; tap "إحصاء الأذكار"; sleep 1; dump; cp /tmp/ui.xml "/tmp/stats-$1.xml"; shot "stats-$1"; }
adb shell settings put system accelerometer_rotation 0; adb shell settings put global heads_up_notifications_enabled 0


SHARD=$3; D=/data/data/$PKG; NEW=app/src/main/assets/adhkar/adhkar.json; SHA=$(sha256sum < $NEW | cut -c1-64)
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
okif "root, to read the app's files" '[ "$(adb shell id -u | tr -d "\r")" = 0 ]'
inuse() { adb shell cat $D/files/data/files/v2-adhkar-v2.json 2>/dev/null | sha256sum | cut -c1-64; }
ready() { adb shell cat "$D/files/data/ready/${SHA:0:16}" 2>/dev/null | sha256sum | cut -c1-64; }
see() { dump; python3 - "$1" "$2" "$3" <<'P'
import json, sys, xml.etree.ElementTree as E
f, c, i = sys.argv[1:]
d = json.load(open(f))
t = [x["text"] for g in d["groups"] for k in g["categories"] if k["id"] == c for x in k["items"]][int(i)]
sys.exit(0 if any(n.get("text") == t for n in E.parse("/tmp/ui.xml").getroot().iter("node")) else 1)
P
}
git show v1.18.0:$NEW > /tmp/old.json
if [ "$MODE" = feed ]; then
  mkdir -p /tmp/feed; echo '{"format":1,"app":{"waitHours":24,"stop":[]},"items":{}}' > /tmp/feed/catalog.json
  ( cd /tmp/feed && exec python3 -m http.server 8099 </dev/null >/tmp/feed.log 2>&1 ) &
fi
adb install -r -g old.apk >/dev/null || note "WRONG: install"; setup
note "installed: $(adb shell dumpsys package $PKG | grep -m1 versionName | tr -d '\r ')"
if [ "$MODE" = feed ]; then open tasbih; open tasbih; else
  adb logcat -c; adb shell am start -W -n $PKG/$ACT | tee -a $LOG; for i in 1 2 3 4 5 6; do sleep 10; echo "$(adb shell pidof $PKG) $(adb shell dumpsys window | grep mCurrentFocus)" | tee -a $LOG; done; shot first
  adb shell getprop ro.product.cpu.abilist | tee -a $LOG; adb shell dumpsys package $PKG | grep -i cpuabi | tee -a $LOG
  adb logcat -d -b main,crash,system | grep -i "AndroidRuntime\|DEBUG  \|libc  \|houdini\|ndk_translation\|$PKG\|itqan" | tail -150 > $OUT/log-api$api.txt
fi
say sleep 3; shot old-sleep
okif "before: the old words of the adhkar before sleep" 'see /tmp/old.json sleep 0'
say morning 2; shot old-morning
note "kept: $(db)"; okif "5 counted" '[ "$(total)" = 5 ]'
if [ "$MODE" = feed ]; then
  cp $NEW /tmp/feed/adhkar-v2.json
  python3 - "$SHA" "$(stat -c %s $NEW)" <<'P'
import json, sys
json.dump({"format": 1, "app": {"waitHours": 24, "stop": []}, "items": {"file:adhkar/adhkar.json": {"schema": 1, "version": 2, "name": "adhkar-v2.json",
    "urls": ["http://10.0.2.2:8099/adhkar-v2.json"], "bytes": int(sys.argv[2]), "sha256": sys.argv[1]}}}, open("/tmp/feed/catalog.json", "w"))
P
  adb shell am broadcast -n $PKG/com.hazem.itqan.update.UpdateCheckReceiver --es do sync >/dev/null
  for i in $(seq 1 30); do [ "$(ready)" = "$SHA" ] && break; sleep 3; done
  okif "the new file is downloaded whole, and waits" '[ "$(ready)" = "$SHA" ]'
  okif "nothing changes on the open page" 'see /tmp/old.json morning 0'
  open adhkar:sleep
else
  # By itself: the first start looks at the catalogue on main, and the copy goes in at the next start.
  for i in $(seq 1 40); do [ "$(ready)" = "$SHA" ] || [ "$(inuse)" = "$SHA" ] && break; sleep 5; done
  okif "the released app fetched the new file by itself from our repository" '[ "$(ready)" = "$SHA" ] || [ "$(inuse)" = "$SHA" ]'
  open adhkar:sleep
fi
sleep 3
okif "after the next start the new file is the one in use" '[ "$(inuse)" = "$SHA" ]'
for i in 1 2 3 4 5; do see $NEW sleep 0 && break; sleep 3; done
okif "the corrected words are on the screen" 'see $NEW sleep 0'; shot new-sleep
okif "still 1.18.0" 'adb shell dumpsys package $PKG | grep -m1 versionName | grep -q "1\.18\.0"'
okif "the counts are all there" '[ "$(total)" = 5 ]'
say sleep 2; note "said twice more: $(db)"
okif "nothing counted before is lost: 7" '[ "$(total)" = 7 ]'
stats new
okif "the statistics page opens with the total 7" 'grep -q "text=\"[7٧]\"" /tmp/ui.xml'

# Every corrected chapter, from top to bottom: each corrected text and reference is on the screen as in the file.
for c in $(cat tools/adhkar/quran-corrections.tsv tools/adhkar/text-corrections.tsv | grep -v '^#' | cut -f1 | sort -u | awk "NR % 3 == $SHARD"); do
  open "adhkar:$c"; : > /tmp/seen.txt; last=""
  for i in $(seq 1 60); do
    dump; python3 -c "
import xml.etree.ElementTree as E
for n in E.parse('/tmp/ui.xml').getroot().iter('node'):
    if n.get('text'): print(repr(n.get('text')))" > /tmp/now.txt
    cat /tmp/now.txt >> /tmp/seen.txt; [ "$i" -le 14 ] && shot "$c-$(printf %02d $i)"
    now=$(md5sum < /tmp/now.txt; python3 -c "import re;print(re.findall(r'bounds=\"[^\"]*\"',open('/tmp/ui.xml').read())[-6:])"); [ "$now" = "$last" ] && break; last=$now
    adb shell input swipe $((W / 2)) $((H * 78 / 100)) $((W / 2)) $((H * 30 / 100)) 700; sleep 1
  done
  okif "$c: every dhikr and reference on the screen is the file's" 'python3 - '"$c"' <<"P"
import json, sys, ast
seen = {ast.literal_eval(l) for l in open("/tmp/seen.txt")}
d = json.load(open("app/src/main/assets/adhkar/adhkar.json"))
x = [x for g in d["groups"] for c in g["categories"] if c["id"] == sys.argv[1] for x in c["items"]]
miss = [i for i, y in enumerate(x) if y["text"] not in seen or y["ref"] not in seen]
print(sys.argv[1], len(x), "adhkar, missing", miss)
sys.exit(1 if miss else 0)
P'
done
note done
