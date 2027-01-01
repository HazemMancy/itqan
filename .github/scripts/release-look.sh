#!/bin/bash
# The look of a release against the last one, on one Android version: the prayer counter notification (45 and 27
# minutes before the adhan and 5 minutes after it) and the app's main screens, photographed with the last release's
# build and with this one, on a fresh install each, in Arabic and in light mode. Text with digits (clocks, countdowns,
# dates) and the status bar are masked, so only a change in the look is counted.
#
# A screen that looks different fails the run unless .github/release-look.txt lists it for this version, with the
# message that asked for it. The pictures (last release | this one | where they differ) go to /tmp/look.
#
#   release-look.sh <api> <version> <base.apk> <new.apk> <gate|report> <base tag>
set -u
api=$1; version=$2; base_apk=$3; new_apk=$4; mode=${5:-gate}; base_tag=${6:-base}
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/look
mkdir -p $OUT/base $OUT/new
tag="look-$base_tag-v$version-api$api"
note() { echo "$*"; echo "$*" >> $OUT/$tag.txt; }

dump() {
  local i
  for i in 1 2 3 4 5; do
    rm -f /tmp/ui.xml; adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1
    timeout 25 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
    grep -q "<hierarchy" /tmp/ui.xml 2>/dev/null && return 0
    sleep 2
  done
  echo '<hierarchy/>' > /tmp/ui.xml
  return 1
}
tap() {
  dump
  local xy
  xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1") || return 1
  adb shell input tap $xy
  sleep 3
}
# The screen and its dump, kept together: the dump says where the text with digits is.
shot() {
  sleep 2
  dump
  adb exec-out screencap -p > "$OUT/$side/$1.png"
  cp /tmp/ui.xml "$OUT/$side/$1.xml"
}
expand_shade() { adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || adb shell service call statusbar 1 >/dev/null 2>&1; sleep 3; }
collapse_shade() { adb shell cmd statusbar collapse >/dev/null 2>&1 || adb shell service call statusbar 2 >/dev/null 2>&1; sleep 1; }
to_tabs() {
  local i xy
  for i in 1 2 3 4 5; do
    dump
    python3 .github/scripts/find_node.py /tmp/ui.xml "الرئيسية" >/dev/null && return 0
    # The emulator's launcher stalls now and then on a busy runner: its "isn't responding" window is closed.
    if grep -q "t responding" /tmp/ui.xml; then
      xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Close app") || xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "Wait")
      [ -n "$xy" ] && adb shell input tap $xy; sleep 2; continue
    fi
    # The tashkeel model's notice (its licence asks that everyone sees it once) takes its own button, not Back.
    if xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "فهمت"); then adb shell input tap $xy; sleep 2; continue; fi
    adb shell input keyevent KEYCODE_BACK; sleep 2
  done
  adb shell am start -n $PKG/$ACT >/dev/null; sleep 3; dump
  python3 .github/scripts/find_node.py /tmp/ui.xml "الرئيسية" >/dev/null && return 0
  note "($side: the tabs are not on screen; it shows: $(grep -o 'text="[^"]\+"' /tmp/ui.xml | head -n 6 | tr '\n' ' '))"
}

photograph() { # side apk
  side=$1
  adb uninstall $PKG >/dev/null 2>&1 || true
  adb install -r -g "$2" >/dev/null || { note "WRONG: $side: install failed"; return 1; }
  adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
  adb shell cmd locale set-app-locales $PKG --locales ar >/dev/null 2>&1 || true
  adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 12
  # Android's own battery question on the first opening: Back answers it, the same for both builds.
  to_tabs
  shot tab-home
  for t in "القرآن:tab-quran" "الحديث:tab-hadith" "الصلاة:tab-salah" "الأذكار:tab-adhkar"; do
    to_tabs
    if tap "${t%%:*}"; then shot "${t##*:}"; else note "($side: no ${t%%:*} tab on screen)"; fi
  done
  to_tabs; tap "الرئيسية" >/dev/null
  if tap "الإعدادات"; then shot settings; else note "($side: no settings button on Home)"; fi
  adb shell input keyevent KEYCODE_HOME; sleep 1
  # The counter, posted by the debug build's demo receiver, then the shade opened on it.
  for c in "before:45:notif-before-45" "before:27:notif-before-27" "after:5:notif-after-5"; do
    IFS=: read -r phase minutes name <<< "$c"
    for try in 1 2 3; do
      adb shell am broadcast -f 0x20 -n $PKG/com.hazem.itqan.salah.CounterDemoReceiver --es phase $phase --ei minutes $minutes >/dev/null
      sleep 3
      adb shell dumpsys notification --noredact | tr -d '\r' | grep -q "pkg=$PKG" && break
    done
    expand_shade
    # The picture is for people. What the check compares is the notification as Android keeps it: whether it has the
    # app's own layouts (closed and open), and whether it asks to be shown as the system's own card. A screen dump of
    # the shade is not used for this: the counter ticks every second, and a dump of a screen that keeps changing can
    # miss it or take minutes.
    sleep 2
    adb exec-out screencap -p > "$OUT/$side/$name.png"
    adb shell dumpsys notification --noredact | tr -d '\r' > /tmp/notif.txt
    python3 - "$PKG" > "$OUT/$side/$name.notif" <<'PY'
import re, sys
text = open("/tmp/notif.txt", encoding="utf-8", errors="replace").read()
blocks = [b for b in re.split(r"\n(?=\s*NotificationRecord\()", text) if "pkg=" + sys.argv[1] in b and "prayer_counter" in b]
b = blocks[0] if blocks else ""
def has(key):
    m = re.search(key + r"=(\S+)", b)
    return "none" if not m else ("null" if m.group(1).startswith("null") else "set")
print("found" if b else "missing")
print("contentView", has("contentView"))
print("bigContentView", has("bigContentView"))
print("promoted", "yes" if "requestPromotedOngoing" in b or "promotedongoing" in b.lower() else "no")
PY
    collapse_shade
  done
  adb shell cmd notification cancel_all >/dev/null 2>&1 || true
}

note "Android API $api: $(adb shell getprop ro.build.version.release | tr -d '\r')"
adb shell settings put system accelerometer_rotation 0
# No notification drops over the app's screens while they are photographed (they stay in the shade).
adb shell settings put global heads_up_notifications_enabled 0
adb shell cmd uimode night no >/dev/null 2>&1 || true
# From 1.18.0 an allowed location sets the prayer place by itself: with the phone's location off both builds have none.
adb shell settings put secure location_mode 0 >/dev/null 2>&1 || true
photograph base "$base_apk"
photograph new "$new_apk"

python3 -m pip install -q pillow numpy >/dev/null 2>&1 || true
python3 - "$api" "$version" "$mode" "$tag" <<'PY'
import re, sys, os, xml.etree.ElementTree as ET
from PIL import Image, ImageChops, ImageDraw
import numpy as np
api, version, mode, tag = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4]
OUT = "/tmp/look"
allowed = set()
for line in open(".github/release-look.txt", encoding="utf-8"):
    f = line.split("#")[0].split()
    if len(f) >= 3 and f[0] == version and f[2] in ("*", api):
        allowed.add(f[1])
DIGITS = re.compile(r"[0-9\u0660-\u0669\u06F0-\u06F9]")
def rects(xml):
    out = []
    try:
        root = ET.parse(xml).getroot()
    except Exception:
        return out
    for n in root.iter("node"):
        if DIGITS.search(n.get("text", "") + n.get("content-desc", "")) or n.get("class", "").endswith("Chronometer"):
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
            if m: out.append(tuple(map(int, m.groups())))
    return out
names = sorted(f[:-4] for f in os.listdir(f"{OUT}/base") if f.endswith(".png"))
bad = []
report = open(f"{OUT}/{tag}.txt", "a", encoding="utf-8")
def counter_ids(xml):
    """The counter's own views in the shade: its layout, or none where the system draws its own card."""
    try:
        root = ET.parse(xml).getroot()
    except Exception:
        return None
    return sorted({n.get("resource-id").split("/")[-1] for n in root.iter("node") if re.search(r":id/counter_", n.get("resource-id", ""))})
for name in names:
    b, n = f"{OUT}/base/{name}.png", f"{OUT}/new/{name}.png"
    if not os.path.exists(n):
        print(f"WRONG: {name}: not photographed with this build", file=report); bad.append(name); continue
    A, B = Image.open(b).convert("RGB"), Image.open(n).convert("RGB")
    if A.size != B.size:
        print(f"WRONG: {name}: sizes differ", file=report); bad.append(name); continue
    mask = rects(b[:-4] + ".xml") + rects(n[:-4] + ".xml")
    top = int(A.size[1] * 0.045)
    for im in (A, B):
        d = ImageDraw.Draw(im)
        d.rectangle([0, 0, im.size[0], top], fill=(128, 128, 128))
        for r in mask: d.rectangle([r[0] - 4, r[1] - 4, r[2] + 4, r[3] + 4], fill=(128, 128, 128))
    diff = np.asarray(ImageChops.difference(A, B)).max(axis=2) > 40
    share = diff.mean() * 100
    w, h = A.size
    side = Image.new("RGB", (w * 3 + 40, h), (255, 255, 255))
    side.paste(Image.open(b).convert("RGB"), (0, 0)); side.paste(Image.open(n).convert("RGB"), (w + 20, 0))
    red = B.copy(); red.paste((255, 0, 0), mask=Image.fromarray((diff * 255).astype("uint8")))
    side.paste(red, (2 * w + 40, 0))
    side.resize((side.size[0] // 2, h // 2)).save(f"{OUT}/{tag}-{name}.png")
    if name.startswith("notif-"):
        # In the shade the order and opening of the app's other notifications vary from run to run, so the counter is
        # judged as Android keeps it: found, with the app's own layouts, not asking to be the system's card.
        def facts(p):
            try: return open(p, encoding="utf-8").read().split("\n")
            except Exception: return ["missing"]
        ib, inew = facts(b[:-4] + ".notif"), facts(n[:-4] + ".notif")
        same = ib == inew and ib[:1] == ["found"]
        detail = f"counter {' '.join(ib).strip()} / {' '.join(inew).strip()}"
        if same:
            print(f"{name}: same counter layout ({detail})", file=report)
        elif name in allowed:
            print(f"{name}: differs ({detail}), listed for {version} in release-look.txt", file=report)
        else:
            print(f"WRONG: {name}: differs ({detail}) and is not listed for {version} in release-look.txt", file=report); bad.append(name)
        continue
    if share <= 0.3:
        print(f"{name}: same ({share:.2f}% of the screen differs)", file=report)
    elif name in allowed:
        print(f"{name}: differs ({share:.2f}%), listed for {version} in release-look.txt", file=report)
    else:
        print(f"WRONG: {name}: differs ({share:.2f}%) and is not listed for {version} in release-look.txt", file=report); bad.append(name)
report.close()
print(open(f"{OUT}/{tag}.txt", encoding="utf-8").read())
sys.exit(1 if bad and mode == "gate" else 0)
PY
