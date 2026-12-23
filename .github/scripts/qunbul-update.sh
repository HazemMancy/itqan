#!/usr/bin/env bash
# From $OLD to this branch for a reader whose Mushaf was Qunbul's, now under review: the goals, tasks, reminders and days
# stay, the reading wird opens a Mushaf that can be read and counts its pages, and a backup made with Qunbul comes back.
set -u
PKG=com.hazem.itqan.debug; ACT=com.hazem.itqan.MainActivity; D=/tmp/upd; mkdir -p $D; : > $D/log.txt
note() { echo "$*"; echo "$*" >> $D/log.txt; }
dump() { local i xy; for i in 1 2 3 4 5; do adb shell rm -f /sdcard/ui.xml; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; if [ -s /tmp/ui.xml ]; then grep -q "t responding" /tmp/ui.xml || return; grep -o "text=\"[^\"]*t responding\"" /tmp/ui.xml | grep -qi "itqan\|إتقان" && note "WRONG: Itqan is not responding"; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Close app") && adb shell input tap $xy; sleep 2; fi; sleep 1; done; echo '<hierarchy/>' > /tmp/ui.xml; }
shot() { adb exec-out screencap -p > $D/$1.png; }
tap() { dump; local xy; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1") || return 1; adb shell input tap $xy; sleep 2; }
texts() { grep -oh '\(text\|content-desc\)="[^"]\{2,90\}' /tmp/ui.xml | cut -d'"' -f2 | sort -u | head -n ${1:-30} | tr '\n' '|'; }
prefs() { adb shell am force-stop $PKG; adb exec-out run-as $PKG cat shared_prefs/itqan.xml > "$1"; }
launch() { adb shell am start -W -f 0x10008000 -n $PKG/$ACT >/dev/null; sleep 10; }
seen() { local i; for i in 1 2 3 4; do tap "فهمت" || tap "I understand" || { grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && adb shell input keyevent KEYCODE_BACK; }; done; }
open() { adb shell am start --activity-single-top -n $PKG/$ACT --es itqan.open "$1" >/dev/null; sleep 4; }
adb install -g old.apk; adb shell dumpsys deviceidle whitelist +$PKG >/dev/null; adb shell settings put system accelerometer_rotation 0; launch; seen; prefs $D/a.xml
python3 .github/scripts/update_prefs.py seed $D/a.xml $D/b.xml
python3 - $D/b.xml <<'PY'
import json, sys, xml.etree.ElementTree as ET
t = ET.parse(sys.argv[1]); n = next(n for n in t.getroot() if n.get('name') == 'data.v1'); d = json.loads(n.text)
d['settings']['mushafRiwaya'] = 'qunbul'; d['settings']['harakatNoticeSeen'] = True; d['settings']['lastMushafPage'] = 25; n.text = json.dumps(d, ensure_ascii=False); t.write(sys.argv[1], encoding='utf-8', xml_declaration=True)
PY
adb push $D/b.xml /data/local/tmp/itqan.xml >/dev/null; adb shell chmod 644 /data/local/tmp/itqan.xml; adb shell run-as $PKG cp /data/local/tmp/itqan.xml shared_prefs/itqan.xml
curl -sfL --retry 4 "$(grep -o 'https://[^"]*' app/src/main/java/com/hazem/itqan/mushaf/RiwayatData.kt | head -n 1)v2/riwayat-qunbul-v2.db.gz" | gunzip > /tmp/q.db; ls -l /tmp/q.db
adb push /tmp/q.db /data/local/tmp/q.db >/dev/null; adb shell "run-as $PKG mkdir -p files/riwayat/qunbul && run-as $PKG cp /data/local/tmp/q.db files/riwayat/qunbul/riwayat-qunbul-v2.db"
for k in susi duri; do
  curl -sfL --retry 4 "https://raw.githubusercontent.com/HazemMancy/itqan/resources/riwayat/v4/riwayat-$k-v4.db.gz" | gunzip > /tmp/$k.db; [ "$(stat -c %s /tmp/$k.db)" -gt 3000000 ] || note "WRONG: no v4 of $k"
  adb push /tmp/$k.db /data/local/tmp/q.db >/dev/null; adb shell "run-as $PKG mkdir -p files/riwayat/$k && run-as $PKG cp /data/local/tmp/q.db files/riwayat/$k/riwayat-$k-v4.db"
done
launch; open mushaf; dump; shot old-mushaf; grep -q 'قنبل\|Qunbul' /tmp/ui.xml && note "before: the Mushaf opens in Qunbul" || note "WRONG: the seed did not open Qunbul: $(texts)"
prefs $D/old.xml
adb install -r -g new.apk || note "WRONG: the update did not install"
launch; prefs $D/new.xml; launch; prefs $D/new2.xml
python3 .github/scripts/update_prefs.py compare $D/old.xml $D/new.xml $D/new2.xml | tee -a $D/log.txt
launch; dump; shot new-home; note "home: $(texts 40)"
open mushaf; dump; shot new-mushaf; note "the wird opens: $(texts 40)"
grep -q 'مصحف قنبل تحت المراجعة' /tmp/ui.xml && note "one line says why it is Hafs" || note "WRONG: no word on why Qunbul does not open"
grep -q 'text="حفص"' /tmp/ui.xml || note "WRONG: the Hafs Mushaf did not open"
adb shell pidof $PKG >/dev/null || note "WRONG: not running"
sleep 100; adb shell input swipe 200 1200 900 1200 300; sleep 5; dump; shot new-mushaf-2; prefs $D/read.xml
python3 - $D/old.xml $D/read.xml <<'PY' | tee -a $D/log.txt
import json, sys, xml.etree.ElementTree as ET
o, r = (json.loads(next(n for n in ET.parse(p).getroot() if n.get('name') == 'data.v1').text) for p in sys.argv[1:3])
a, b = o['awrad']['pages'], r['awrad']['pages']
if r['settings']['mushafRiwaya'] != 'qunbul': print('WRONG: the choice was not kept')
print('pages read, before and after a minute and a half on the page:', a, b, '| last page', o['settings']['lastMushafPage'], r['settings']['lastMushafPage'], '| riwaya', r['settings']['mushafRiwaya'])
if a == b: print('WRONG: the page did not count')
PY
# Every way to the Mushaf from the awrad and the tasks, and the riwaya choice.
launch; open awrad; shot new-awrad; open task:app:reading; dump; shot new-task-reading; note "the reading task opens: $(texts 25)"
adb shell pidof $PKG >/dev/null || note "WRONG: not running after the reading task"
open mushaf; dump; b=$(grep -o 'text="\(حفص\|قنبل\|Hafs\|Qunbul\)"' /tmp/ui.xml | head -n 1 | cut -d'"' -f2); note "riwaya button: $b"; [ -n "$b" ] && tap "$b"; adb shell input swipe 540 1900 540 1200 300; sleep 1; dump; shot new-picker; note "the choice: $(texts 60)"
tap "قنبل عن ابن كثير" || tap "Qunbul from Ibn Kathir" || true; sleep 3; dump; shot new-qunbul-tapped; note "after a tap on Qunbul: $(texts 40)"
grep -q 'برواية قنبل' /tmp/ui.xml && note "WRONG: Qunbul opened"
adb shell "run-as $PKG ls -l files/riwayat/qunbul" | grep -q "v2.db" && note "Qunbul's download is kept" || note "WRONG: Qunbul's download is gone"
# A choice of the reader's put straight into the data: $1 riwaya, $2 page.
choose() {
  prefs /tmp/c.xml
  python3 - "$1" "$2" <<'PY'
import json, sys, xml.etree.ElementTree as ET
t = ET.parse('/tmp/c.xml'); n = next(n for n in t.getroot() if n.get('name') == 'data.v1'); d = json.loads(n.text)
d['settings']['mushafRiwaya'] = sys.argv[1]; d['settings']['lastMushafPage'] = int(sys.argv[2]); d['awrad'].pop('reading', None)
n.text = json.dumps(d, ensure_ascii=False); t.write('/tmp/c2.xml', encoding='utf-8', xml_declaration=True)
PY
  adb push /tmp/c2.xml /data/local/tmp/itqan.xml >/dev/null; adb shell chmod 644 /data/local/tmp/itqan.xml; adb shell run-as $PKG cp /data/local/tmp/itqan.xml shared_prefs/itqan.xml
}
net() { adb shell cmd connectivity airplane-mode $1 >/dev/null 2>&1; sleep 6; }
# al-Susi and al-Duri: version 4 on the phone, version 5 in the app. With no network a plain word and a way to try again; with one it comes by itself.
SUSI=50d35744b0accd9f1cc4ffcb3dd9422479048455e753c7c74bb268f9e63cf9c2; DURI=5f6f5261cf507139d2b00f76c27b25d0ecbbb40a01208ec65d47c0b7cf993861
sha() { adb shell "run-as $PKG sha256sum files/riwayat/$1/riwayat-$1-v5.db 2>/dev/null" | cut -d' ' -f1; }
have() { adb shell "run-as $PKG ls files/riwayat/$1" | tr -d '\r' | tr '\n' ' '; }
if [ "$(sha susi)" = $SUSI ] && [ "$(sha duri)" = $DURI ]; then note "both new packs came at the first start, on Home: $(have susi)$(have duri)"; else note "WRONG: after the first starts: $(have susi)$(have duri)"; fi
# Again, as a phone that had no network at its first starts after the update.
adb shell am force-stop $PKG; net enable
for k in susi duri; do adb push /tmp/$k.db /data/local/tmp/q.db >/dev/null; adb shell "run-as $PKG sh -c 'rm -f files/riwayat/$k/*; cp /data/local/tmp/q.db files/riwayat/$k/riwayat-$k-v4.db'"; done
for k in susi:417 duri:495; do id=${k%:*}; choose $id ${k#*:}; launch; open mushaf; sleep 12; dump; shot $id-offline; note "$id with no network: $(texts 30)"; adb shell pidof $PKG >/dev/null || note "WRONG: closed with no network"; note "$id on the phone: $(have $id)"; done
adb shell am force-stop $PKG; net disable; sleep 10; launch
for i in $(seq 1 20); do [ "$(sha susi)" = $SUSI ] && [ "$(sha duri)" = $DURI ] && break; sleep 3; done
if [ "$(sha susi)" = $SUSI ] && [ "$(sha duri)" = $DURI ]; then note "back online: both came by themselves on Home, the old ones went: $(have susi)$(have duri)"; else note "WRONG: back online: $(have susi)$(have duri)"; fi
have susi | grep -q v4 && note "WRONG: the old al-Susi stayed"
for k in susi:417:السوسي duri:495:الدوري; do IFS=: read -r id page name <<< "$k"; choose $id $page; net enable; launch; open mushaf; sleep 4; dump; shot $id-online
  grep -q "$name" /tmp/ui.xml && grep -q "دليل الألوان" /tmp/ui.xml && note "$id opens on page $page with no network" || note "WRONG: $id does not show: $(texts 30)"; done
net disable
# The page's text before, behind and after the listening settings (a page of plain lines, and page 2).
ink() { python3 - $D/$1.png $2 $3 <<'PY'
import sys
from PIL import Image
i = Image.open(sys.argv[1]).convert('L'); w, h = i.size; b = i.crop((int(w * .08), int(h * float(sys.argv[2])), int(w * .92), int(h * float(sys.argv[3]))))
x = sorted(b.getdata()); mid = x[len(x) // 2]; print(round(100 * sum(abs(v - mid) > 40 for v in x) / len(x), 2))
PY
}
python3 -c "import PIL" 2>/dev/null || python3 -m pip install -q pillow
for t in no yes; do for p in 3 2; do
  adb shell cmd uimode night $t; choose hafs $p; launch; open mushaf; sleep 6; shot panel-$p-$t-1; a=$(ink panel-$p-$t-1 .14 .28); f=$(ink panel-$p-$t-1 .14 .80)
  if tap "إعدادات الاستماع"; then sleep 2; shot panel-$p-$t-2; b=$(ink panel-$p-$t-2 .14 .28); adb shell input keyevent KEYCODE_BACK; sleep 3; shot panel-$p-$t-3; c=$(ink panel-$p-$t-3 .14 .80)
    note "page $p, night $t: ink at the top before $a, behind the panel $b; on the whole page before $f, after $c"
    [ "$f" = "$c" ] || note "page $p: the page looks different after the panel ($f, $c)"
  else note "WRONG: no listening settings button: $(texts 30)"; fi
done; done
adb shell cmd uimode night no
adb logcat -d -b crash | grep -q $PKG && { note "WRONG: crash"; adb logcat -d -b crash | tail -n 40; }
grep -q WRONG $D/log.txt && exit 1; note "ALL GOOD"
