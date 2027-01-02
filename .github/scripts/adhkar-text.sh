#!/usr/bin/env bash
# 1.18.1: the corrected adhkar on a phone. What was counted with 1.18.0 stays after the update, under the corrected words,
# and every corrected chapter shows the corrected texts.   adhkar-text.sh <api>   (old.apk 1.18.0, new.apk this version)
set -u
api=$1; T0=$(date +%s); mkdir -p /tmp/shots
adb() { local t=60; case "${1:-}" in install) t=240;; wait-for-device) t=120;; esac; case "$*" in *uiautomator*) t=25;; esac; timeout $t adb "$@" </dev/null; }
PKG=com.hazem.itqan.debug; ACT=com.hazem.itqan.MainActivity; S=.github/scripts
OUT=/tmp/shots; LOG=$OUT/adhkar-text-api$api.txt; : > $LOG
note() { echo "[$(( $(date +%s) - T0 ))s] $*"; echo "$*" >> $LOG; }
okif() { if eval "$2"; then note "ok: $1"; else note "WRONG: $1"; fi; }
shot() { adb exec-out screencap -p > "$OUT/at-api$api-$1.png"; }
dump() { local i; for i in 1 2 3; do rm -f /tmp/ui.xml; adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; grep -q "<hierarchy" /tmp/ui.xml 2>/dev/null && { grep -q "t responding" /tmp/ui.xml || return 0; adb shell input tap $(python3 $S/find_node.py /tmp/ui.xml "Close app" || python3 $S/find_node.py /tmp/ui.xml "Wait"); }; sleep 1; done; echo '<hierarchy/>' > /tmp/ui.xml; }
tap() { dump; local xy; xy=$(python3 $S/find_node.py /tmp/ui.xml "$1") || return 1; adb shell input tap $xy; sleep 2; }
open() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT --es itqan.open "$1" >/dev/null; sleep 6; adb shell dumpsys window | grep -q "mCurrentFocus.*$PKG" || { adb shell input keyevent KEYCODE_BACK; sleep 2; }; }
setup() { for p in POST_NOTIFICATIONS ACCESS_COARSE_LOCATION ACCESS_FINE_LOCATION; do adb shell pm grant $PKG android.permission.$p >/dev/null 2>&1; done
  adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1; adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1; adb shell cmd locale set-app-locales $PKG --locales ar >/dev/null 2>&1; }
size=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -n1); W=${size%x*}; H=${size#*x}
say() { open "adhkar:$1"; local i; for i in $(seq 1 15); do dump; grep -q "يَؤُودُهُ\|يَنْفُثُ" /tmp/ui.xml && break; sleep 2; done; for i in $(seq 1 $2); do adb shell input tap $((W / 2)) $((H * 40 / 100)); sleep 0.6; done; sleep 1; }   # the first dhikr, $2 times
db() { adb exec-out run-as $PKG cat databases/dhikr.db > /tmp/d.db; python3 - <<'P'
import sqlite3
d=sqlite3.connect('/tmp/d.db')
print(";".join(f"{k[:14]}…{k[-12:]}={n}" for k,n in d.execute("select k,sum(n) from counts group by k order by k")))
P
}
total() { adb exec-out run-as $PKG cat databases/dhikr.db > /tmp/d.db; python3 -c "import sqlite3;print(sqlite3.connect('/tmp/d.db').execute('select coalesce(sum(n),0) from counts').fetchone()[0])"; }
stats() { open tasbih; adb shell input keyevent KEYCODE_BACK; sleep 2; tap "الأذكار"; tap "إحصاء الأذكار"; sleep 1; dump; cp /tmp/ui.xml "/tmp/stats-$1.xml"; shot "stats-$1"; }
adb shell settings put system accelerometer_rotation 0; adb shell settings put global heads_up_notifications_enabled 0

adb install -r -g old.apk >/dev/null; setup; open tasbih; open tasbih
say sleep 3; shot old-sleep; say morning 2; shot old-morning
note "1.18.0 kept: $(db)"; okif "1.18.0 counted 5" '[ "$(total)" = 5 ]'; stats old
adb install -r -g new.apk >/dev/null; setup
stats new; note "after the update: $(db)"
okif "the counts are all there after the update" '[ "$(total)" = 5 ]'
cat > /tmp/st.py <<'P'
import json, re, sys, xml.etree.ElementTree as E
d = json.load(open("app/src/main/assets/adhkar/adhkar.json"))
t = {(c["id"], i): x["text"] for g in d["groups"] for c in g["categories"] for i, x in enumerate(c["items"])}
ui = [n.get("text") for n in E.parse(sys.argv[1]).getroot().iter("node") if n.get("text")]
n = str(sys.argv[2])
num = lambda s: s.translate(str.maketrans("٠١٢٣٤٥٦٧٨٩", "0123456789"))
s, m = t[("sleep", 0)], t[("morning", 0)]
ok = ui.count(s) == 1 and ui.count(m) == 1 and sum("يَنْفُثُ" in x for x in ui) == 1 and sum("يَؤُودُهُ" in x for x in ui) == 1
ok = ok and num(ui[ui.index(s) + 1]) == n and num(ui[ui.index(m) + 1]) == "2"
print(ui[:40]) if not ok else None
sys.exit(0 if ok else 1)
P
okif "the statistics show both with their corrected words and their counts" 'python3 /tmp/st.py /tmp/stats-new.xml 3'
say sleep 2; note "said twice more: $(db)"; stats more
okif "old and new counts of the dhikr before sleep are one: 5" 'python3 /tmp/st.py /tmp/stats-more.xml 5'

# Every corrected chapter, from top to bottom: each corrected text and reference is on the screen as in the file.
for c in $(cut -f1 tools/adhkar/quran-corrections.tsv | grep -v '^#' | uniq); do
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
