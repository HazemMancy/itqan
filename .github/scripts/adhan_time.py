#!/usr/bin/env python3
"""The adhan timing check's helper (reads dumpsys output from a file; prints one line).

  adhan_time.py alarm FILE PKG NOW_MS     the next alarm of PKG after NOW_MS: "<when_ms> <clock|exact|other>"
  adhan_time.py prayer FILE AFTER_MS      the next prayer time logged by TimesDemoReceiver: "<when_ms> <prayer>"
  adhan_time.py notif FILE PKG            the package's notifications: "id:channel" for each, space separated
"""
import re, sys

cmd, path = sys.argv[1], sys.argv[2]
text = open(path, encoding='utf-8', errors='replace').read()
if cmd == 'alarm':
    pkg, now = sys.argv[3], int(sys.argv[4])
    best = None
    # Each alarm is a block that starts at a line like "RTC_WAKEUP #0: Alarm{... com.pkg}" and runs to the next one.
    blocks = re.split(r'\n(?=\s*(?:RTC_WAKEUP|RTC|ELAPSED_WAKEUP|ELAPSED) #\d+: Alarm\{)', text)
    for b in blocks:
        head = b.strip().split('\n', 1)[0]
        if pkg not in head or not re.match(r'(RTC_WAKEUP|RTC) #', head):
            continue
        # The widget's and the counter's own minute (1.16.0, when they write the time in the app's digits) is not the adhan.
        if 'WIDGET_TICK' in b:
            continue
        m = re.search(r'origWhen[= ](\d{12,})', b) or re.search(r'when=(\d{12,})', b)
        if not m:
            continue
        when = int(m.group(1))
        if when < now - 1000:
            continue
        fl = re.search(r'flags=0x([0-9a-f]+)', b)
        flags = int(fl.group(1), 16) if fl else 0
        # FLAG_WAKE_FROM_IDLE (0x2) is set on alarm clocks; FLAG_ALLOW_WHILE_IDLE (0x4) on setExactAndAllowWhileIdle.
        kind = 'clock' if flags & 0x2 else ('exact-allow-while-idle' if flags & 0x4 else f'other(0x{flags:x})')
        if best is None or when < best[0]:
            best = (when, kind)
    print(f'{best[0]} {best[1]}' if best else 'none')
elif cmd == 'prayer':
    # FILE: "ItqanTimes <i> <ms>" lines; prints the first prayer (not sunrise) at least AFTER_MS + 10 minutes away.
    after = int(sys.argv[3])
    best = None
    for m in re.finditer(r'ItqanTimes\s*:?\s*(\d) (\d{12,})', text):
        i, ms = int(m.group(1)), int(m.group(2))
        if i != 1 and ms > after + 600_000 and (best is None or ms < best[1]):
            best = (i, ms)
    print(f'{best[1]} {best[0]}' if best else 'none')
elif cmd == 'notif':
    pkg = sys.argv[3]
    out = []
    for rec in re.split(r'NotificationRecord\(', text)[1:]:
        head = rec.split('\n', 1)[0]
        if f'pkg={pkg}' not in head:
            continue
        idm = re.search(r'id=(-?\d+)', head)
        ch = re.search(r'channel=([\w.\-]+)', rec[:4000]) or re.search(r'mChannel=.*?mId=\'?([\w.\-]+)', rec[:4000])
        out.append(f'{idm.group(1) if idm else "?"}:{ch.group(1) if ch else "?"}')
    print(' '.join(sorted(set(out))))
