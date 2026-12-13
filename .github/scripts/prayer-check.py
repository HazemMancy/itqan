"""Compares the Adhan library's prayer times (what Itqan shows) with AlAdhan's API, an independent implementation.

For each city, date and method it prints both and the largest gap in minutes. Run by prayer-check.yml.
"""
import json
import subprocess
import sys
import time
import urllib.request

CITIES = [
    # name, lat, lon, time zone, Adhan method, AlAdhan method id, madhab (school)
    ("Cairo", 30.0444, 31.2357, "Africa/Cairo", "EGYPTIAN", 5, "SHAFI", 0),
    ("Nasr City", 30.0561, 31.3301, "Africa/Cairo", "EGYPTIAN", 5, "SHAFI", 0),
    ("Alexandria", 31.2001, 29.9187, "Africa/Cairo", "EGYPTIAN", 5, "SHAFI", 0),
    ("Aswan", 24.0889, 32.8998, "Africa/Cairo", "EGYPTIAN", 5, "SHAFI", 0),
    ("Makkah", 21.4225, 39.8262, "Asia/Riyadh", "UMM_AL_QURA", 4, "SHAFI", 0),
    ("Riyadh", 24.7136, 46.6753, "Asia/Riyadh", "UMM_AL_QURA", 4, "SHAFI", 0),
    ("Dubai", 25.2048, 55.2708, "Asia/Dubai", "DUBAI", 16, "SHAFI", 0),
    ("Kuwait", 29.3759, 47.9774, "Asia/Kuwait", "KUWAIT", 9, "SHAFI", 0),
    ("Doha", 25.2854, 51.5310, "Asia/Qatar", "QATAR", 10, "SHAFI", 0),
    ("Istanbul", 41.0082, 28.9784, "Europe/Istanbul", "TURKEY", 13, "SHAFI", 0),
    ("Kuala Lumpur", 3.1390, 101.6869, "Asia/Kuala_Lumpur", "SINGAPORE", 11, "SHAFI", 0),
    ("Karachi", 24.8607, 67.0011, "Asia/Karachi", "KARACHI", 1, "HANAFI", 1),
    ("London", 51.5072, -0.1276, "Europe/London", "MUSLIM_WORLD_LEAGUE", 3, "SHAFI", 0),
    ("New York", 40.7128, -74.0060, "America/New_York", "NORTH_AMERICA", 2, "SHAFI", 0),
]
DATES = ["2026-12-14", "2027-03-20", "2027-06-21", "2027-09-23"]
NAMES = ["Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"]


def minutes(hhmm):
    h, m = hhmm.split(":")[:2]
    return int(h) * 60 + int(m[:2])


worst = 0
lines = []
for name, lat, lon, tz, method, mid, madhab, school in CITIES:
    for d in DATES:
        ours = subprocess.check_output(
            ["java", "-cp", sys.argv[1], "PrayerCheck", str(lat), str(lon), d, method, madhab, tz], text=True).split()
        y, m, day = d.split("-")
        url = (f"https://api.aladhan.com/v1/timings/{day}-{m}-{y}?latitude={lat}&longitude={lon}"
               f"&method={mid}&school={school}&timezonestring={tz}")
        for attempt in range(4):
            try:
                with urllib.request.urlopen(url, timeout=30) as r:
                    t = json.load(r)["data"]["timings"]
                break
            except Exception:
                time.sleep(3)
        else:
            lines.append(f"{name} {d}: AlAdhan didn't answer")
            continue
        theirs = [t[n].split()[0] for n in NAMES]
        gaps = [abs(minutes(a) - minutes(b)) for a, b in zip(ours, theirs)]
        worst = max(worst, max(gaps))
        lines.append(f"{name:11} {d} {method:20} Itqan {' '.join(ours)} | AlAdhan {' '.join(theirs)} | max gap {max(gaps)} min")
        time.sleep(0.4)
print("\n".join(lines))
print(f"SUMMARY: largest gap {worst} min over {len(lines)} city-days")
