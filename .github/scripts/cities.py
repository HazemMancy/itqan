"""Builds Itqan's offline city list for prayer times from GeoNames' cities15000 (CC BY 4.0).

Keeps every city of 50,000 people or more, every capital, and in Arab League countries every city of 15,000 or more.
Each line: name<TAB>arabic name<TAB>country code<TAB>lat<TAB>lon<TAB>time zone<TAB>population, sorted by population.
"""
import re
import sys

ARAB = set("DZ BH KM DJ EG IQ JO KW LB LY MR MA OM PS QA SA SO SD SY TN AE YE".split())
# Arabic letters only: names with Persian or Urdu letters (ی ک گ پ چ) are often another language's spelling.
ARABIC = re.compile(r"^[ء-ي\s\-']+$")

# GeoNames' first Arabic name is sometimes a colloquial or old spelling; these are the usual written forms.
FIX = {
    ("Alexandria", "EG"): "الإسكندرية", ("Ismailia", "EG"): "الإسماعيلية", ("Luxor", "EG"): "الأقصر",
    ("Qina", "EG"): "قنا", ("Būsh", "EG"): "بوش", ("Madīnat an Naşr", "EG"): "مدينة نصر",
    ("6th of October City", "EG"): "السادس من أكتوبر", ("Kom Ombo", "EG"): "كوم أمبو",
    ("Madīnat as Sādāt", "EG"): "مدينة السادات", ("Kafr al Kurdī", "EG"): "كفر الكردي",
    ("Makkah", "SA"): "مكة المكرمة", ("Madinah", "SA"): "المدينة المنورة", ("Buraydah", "SA"): "بريدة",
    ("Unaizah", "SA"): "عنيزة", ("Hafar Al-Batin", "SA"): "حفر الباطن", ("Qaisumah", "SA"): "القيصومة",
    ("Istanbul", "TR"): "إسطنبول", ("Ankara", "TR"): "أنقرة",
}

if sys.argv[1] == "--fix":
    # Applies FIX to a list built earlier: cities.py --fix in.tsv out.tsv
    lines = open(sys.argv[2], encoding="utf-8").read().splitlines()
    with open(sys.argv[3], "w", encoding="utf-8") as o:
        for line in lines:
            f = line.split("\t")
            f[1] = FIX.get((f[0], f[2]), f[1])
            o.write("\t".join(f) + "\n")
    sys.exit(0)

src, out = sys.argv[1], sys.argv[2]
rows = []
for line in open(src, encoding="utf-8"):
    f = line.rstrip("\n").split("\t")
    name, alts, lat, lon, fcode, cc, pop, tz = f[1], f[3], f[4], f[5], f[7], f[8], int(f[14] or 0), f[17]
    if not (pop >= 50000 or fcode == "PPLC" or (cc in ARAB and pop >= 15000)):
        continue
    ar = FIX.get((name, cc)) or next((a.strip() for a in alts.split(",") if a.strip() and ARABIC.match(a.strip())), "")
    rows.append((pop, name, ar, cc, lat, lon, tz))
rows.sort(key=lambda r: -r[0])
with open(out, "w", encoding="utf-8") as o:
    for pop, name, ar, cc, lat, lon, tz in rows:
        o.write(f"{name}\t{ar}\t{cc}\t{float(lat):.4f}\t{float(lon):.4f}\t{tz}\t{pop}\n")
print(len(rows), "cities;", sum(1 for r in rows if r[2]), "with an Arabic name")
