#!/bin/bash
# The home screen widget on the emulator's real launcher, over a busy photo-like wallpaper: the app in Arabic with the
# phone in English, each look chosen from the widget's own settings on the placed widget in the phone's light and dark
# modes, then the app in English. Pictures go to /tmp/shots.
set -u
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
PKG=com.hazem.itqan.debug
ACT=com.hazem.itqan.MainActivity
OUT=/tmp/shots
mkdir -p "$OUT"
: > /tmp/ui.txt
note() { echo "$*"; echo "$*" >> /tmp/ui.txt; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap() {
  dump
  local xy; xy=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1") || return 1
  adb shell input tap $xy; sleep 2
}
# The launcher puts the widget where there is room, often on another page, and an Arabic phone turns the pages the
# other way: the page shown and the pages on both sides are photographed, each noted with whether the widget is on it.
onpage() { adb shell uiautomator dump /sdcard/p.xml >/dev/null 2>&1; adb shell cat /sdcard/p.xml 2>/dev/null | grep -q 'widget_root\|widget_next_card' && echo widget || echo no-widget; }
shot() {
  adb exec-out screencap -p > "$OUT/$1-p1.png"; local a=$(onpage)
  adb shell input swipe 950 1300 120 1300 250; sleep 3
  adb exec-out screencap -p > "$OUT/$1-p2.png"; local b=$(onpage)
  adb shell input swipe 120 1300 950 1300 250; sleep 2
  adb shell input swipe 120 1300 950 1300 250; sleep 3
  adb exec-out screencap -p > "$OUT/$1-p3.png"; local c=$(onpage)
  adb shell input swipe 950 1300 120 1300 250; sleep 2
  note "shot $1: p1 $a, p2 $b, p3 $c"
}
clear_dialogs() {
  local i
  for i in 1 2 3 4 5 6; do
    dump
    grep -q "t responding" /tmp/ui.xml && { tap "Close app" || adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    for b in "I understand" "OK" "Later" "Not now" "حسنًا" "لاحقًا" "ليس الآن"; do grep -q "text=\"$b\"" /tmp/ui.xml && { tap "$b"; continue 2; }; done
    grep -q 'package="com.android.settings"\|permissioncontroller"' /tmp/ui.xml && { adb shell input keyevent KEYCODE_BACK; sleep 2; continue; }
    break
  done
}
open_app() { adb shell am force-stop $PKG; adb shell am start -W -n $PKG/$ACT >/dev/null; sleep 6; clear_dialogs; }
prefs_set() {
  adb shell am force-stop $PKG
  adb exec-out run-as $PKG cat shared_prefs/itqan.xml > /tmp/p.xml
  python3 .github/scripts/adhan_prefs.py set /tmp/p.xml /tmp/p2.xml "$@"
  adb push /tmp/p2.xml /data/local/tmp/itqan.xml >/dev/null && adb shell chmod 644 /data/local/tmp/itqan.xml
  adb shell run-as $PKG cp /data/local/tmp/itqan.xml shared_prefs/itqan.xml
}
home() { adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard >/dev/null 2>&1; adb shell input keyevent KEYCODE_HOME; sleep 4; }

adb shell cmd alarm set-timezone Africa/Cairo >/dev/null 2>&1 || adb shell setprop persist.sys.timezone Africa/Cairo
adb install -g new.apk >/dev/null || { note "WRONG: install"; exit 1; }
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell cmd locale set-app-locales $PKG --locales ar >/dev/null 2>&1
open_app
prefs_set 'lat=30.0444' 'lon=31.2357' 'place="Cairo"' 'placeEn="Cairo"' 'placeAr="القاهرة"' 'country="EG"' 'cityTz="Africa/Cairo"' 'fromGps=false' 'countdown=true'
open_app
# A busy, photo-like wallpaper (light and dark areas side by side), as on Hazem's phone, for the glass to be judged on.
adb push .github/scripts/busy-wallpaper.jpg /data/local/tmp/busy-wallpaper.jpg >/dev/null && adb shell chmod 644 /data/local/tmp/busy-wallpaper.jpg
adb shell run-as $PKG cp /data/local/tmp/busy-wallpaper.jpg files/busy-wallpaper.jpg
adb shell am broadcast -n $PKG/com.hazem.itqan.widget.WallpaperDemoReceiver >/dev/null; sleep 3
note "wallpaper: $(adb logcat -d -s ItqanWallpaper:I | tail -n 1)"
# Put the widget on the home screen through the launcher's own "add" dialog.
adb shell am start -W -n $PKG/com.hazem.itqan.widget.WidgetPinActivity >/dev/null; sleep 4
dump; cp /tmp/ui.xml "$OUT/pin-dialog.xml"
added=0
for b in "Add automatically" "ADD AUTOMATICALLY" "Add to home screen" "ADD TO HOME SCREEN" "Add" "ADD"; do
  if tap "$b"; then added=1; note "tapped: $b"; break; fi
done
[ $added = 1 ] || { note "WRONG: no add button in the launcher's dialog"; shot pin-dialog; }
sleep 3
home
shot "1-app-ar-phone-en"
# The widget's own settings on the placed widget (a long press, then Settings, opens the same page): each look chosen
# there has to reach the widget on the home screen at once, in the phone's light mode and in its dark mode.
wid=$(adb shell dumpsys appwidget | tr -d '\r' | grep -B2 -A2 "SalahWidgetProvider" | grep -o "id=[0-9]*" | head -n 1 | cut -d= -f2)
note "placed widget id: ${wid:-none}"
for mode in light dark; do
  if [ $mode = dark ]; then adb shell cmd uimode night yes >/dev/null 2>&1; else adb shell cmd uimode night no >/dev/null 2>&1; fi
  sleep 3; home
  shot "L-$mode-default"
  for look in "زجاج فاتح:light" "زجاج داكن:dark" "ألوان الخلفية:you"; do
    label=${look%%:*}; key=${look##*:}
    [ -n "$wid" ] || break
    adb shell am start -W -n $PKG/com.hazem.itqan.widget.WidgetConfigActivity --ei appWidgetId $wid >/dev/null; sleep 4
    tap "$label" || note "WRONG: no '$key' choice on the widget's settings page"
    adb exec-out screencap -p > "$OUT/S-$mode-$key.png"
    tap "تم" || adb shell input keyevent KEYCODE_BACK
    home
    shot "L-$mode-$key"
    dump; grep -o 'widget_next_name[^>]*' /tmp/ui.xml | head -n 1 >> /tmp/ui.txt
  done
done
adb shell cmd uimode night no >/dev/null 2>&1
dump; cp /tmp/ui.xml "$OUT/home-ar.xml"
adb shell cmd locale set-app-locales $PKG --locales en >/dev/null 2>&1; sleep 6
open_app; home
shot "3-app-en-phone-en"
adb logcat -c
# The three looks in the app's own gallery (the same views), Arabic and English.
for lang in ar; do
  adb shell cmd locale set-app-locales $PKG --locales $lang >/dev/null 2>&1; sleep 3
  for look in you dark light; do
    for night in false true; do
      adb shell am start -W -n $PKG/com.hazem.itqan.widget.WidgetGalleryActivity --es look $look --ez night $night --ei wx 2 --ei wxTemp 19 >/dev/null; sleep 4
      adb exec-out screencap -p > "$OUT/G-$lang-$look-night$night.png"
      adb shell input swipe 540 1800 540 600 300; sleep 2
      adb exec-out screencap -p > "$OUT/G-$lang-$look-night$night-b.png"
    done
  done
done
# The lock screen widget (1x1 and 2x1) as One UI and Android's own lock screen draw it, Arabic then English, over a
# light, a dark and a colourful wallpaper. Each wallpaper also changes the system's colours, which the home widget's
# wallpaper look and the lock widget on Android's own lock screen follow without being drawn again: the home screen is
# photographed right after each change, with the app not opened.
for w in light dark busy; do
  adb push .github/scripts/$w-wallpaper.jpg /data/local/tmp/$w-wallpaper.jpg >/dev/null && adb shell chmod 644 /data/local/tmp/$w-wallpaper.jpg
  adb shell run-as $PKG cp /data/local/tmp/$w-wallpaper.jpg files/$w-wallpaper.jpg
  adb shell am broadcast -n $PKG/com.hazem.itqan.widget.WallpaperDemoReceiver --es file $w-wallpaper.jpg >/dev/null; sleep 12
  home
  adb exec-out screencap -p > "$OUT/W-$w-home-p1.png"
  adb shell input swipe 950 1300 120 1300 250; sleep 3
  adb exec-out screencap -p > "$OUT/W-$w-home-p2.png"
  adb shell input swipe 120 1300 950 1300 250; sleep 2
  for lang in ar en; do
    adb shell cmd locale set-app-locales $PKG --locales $lang >/dev/null 2>&1; sleep 3
    adb shell am start -W -n $PKG/com.hazem.itqan.widget.WidgetGalleryActivity --ez lock true --ei wx 2 --ei wxTemp 19 >/dev/null; sleep 4
    adb exec-out screencap -p > "$OUT/LOCK-$w-$lang.png"
    if [ $w = light ]; then
      adb shell am start -W -n $PKG/com.hazem.itqan.widget.WidgetGalleryActivity --ez lockdesign true --ei wx 2 --ei wxTemp 19 >/dev/null; sleep 4
      adb exec-out screencap -p > "$OUT/LOCKDESIGN-$w-$lang.png"
    fi
  done
  adb shell cmd locale set-app-locales $PKG --locales ar >/dev/null 2>&1
done
# Is the lock screen widget offered to lock screens (and not to the home screen)? The provider as Android lists it.
adb shell dumpsys appwidget | tr -d '\r' | grep -A6 "LockWidgetProvider" | head -n 14 >> /tmp/ui.txt
adb logcat -d -b crash > "$OUT/crash.txt" 2>&1
adb logcat -d -s AndroidRuntime:E ItqanGallery:I > "$OUT/gallery-log.txt" 2>&1
cat /tmp/ui.txt
