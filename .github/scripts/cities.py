"""Builds Itqan's offline city list for prayer times from GeoNames (CC BY 4.0): cities1000, admin1CodesASCII and the
Arabic names of the first-order divisions from alternateNamesV2.

Keeps every city of 50,000 people or more, every capital, in Arab League countries every city of 15,000 or more, and
in every country the seat of each first-order division (governorate, province, emirate, state: GeoNames PPLA), whatever
its size. Each line: name<TAB>arabic name<TAB>country code<TAB>lat<TAB>lon<TAB>time zone<TAB>population<TAB>kind
(C capital, A seat of a division, empty otherwise)<TAB>division's English name<TAB>division's Arabic name, sorted by
population.

Usage: cities.py cities1000.txt admin1CodesASCII.txt admin1-ar.tsv ar-names.tsv out.tsv
(admin1-ar.tsv: geonameid<TAB>Arabic name, the preferred Arabic name of each division, cut from alternateNamesV2;
ar-names.tsv: every Arabic name in alternateNamesV2, as geonameid, name, preferred, short, colloquial, historic.)
A city's Arabic name is its preferred Arabic name in alternateNamesV2, else its first one that is neither colloquial nor
historic, else (as before) the first Arabic-lettered name in cities1000's own list (that one also where the first only
adds the division's kind or drops the article); FIX below overrides them.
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
    # GeoNames gives the emirate's name for the city, and دبى with a dotless ya.
    ("Dubai", "AE"): "دبي", ("Sharjah", "AE"): "الشارقة",
    # Where alternateNamesV2's Arabic name is another place's name (the district's, a quarter's, a colonial or a
    # Kurdish one) or drops the article, the name the city goes by in Arabic, as it was in the earlier list or as its
    # own country writes it.
    ("Amman", "JO"): "عمّان", ("Khartoum", "SD"): "الخرطوم", ("Khartoum North", "SD"): "الخرطوم بحري",
    ("Al Khums", "LY"): "الخمس", ("Al Ajaylat", "LY"): "العجيلات", ("Bani Walid", "LY"): "بني وليد",
    ("Al Bayḑā’", "LY"): "البيضاء", ("Brak", "LY"): "براك", ("Mohammedia", "MA"): "المحمدية",
    ("Asilah", "MA"): "أصيلة", ("Ouarzazate", "MA"): "ورزازات", ("Al-Tabqa", "SY"): "الطبقة", ("I‘zāz", "SY"): "أعزاز",
    ("Seeb", "OM"): "السيب", ("Al ‘Amārah", "IQ"): "العمارة", ("Xebat", "IQ"): "خبات", ("Baḥarkah", "IQ"): "بحركة",
    ("Nahiyat Ghammas", "IQ"): "غماس", ("‘Anah", "IQ"): "عنة", ("Sa'dah", "YE"): "صعدة", ("Laḩij", "YE"): "الحوطة",
    ("Dhī as Sufāl", "YE"): "ذي السفال", ("Bayt Ḩānūn", "PS"): "بيت حانون", ("Aş Şalāḩāt", "EG"): "الصلاحات",
    ("Al Aḩmadī", "KW"): "الأحمدي", ("Az̧ Z̧ulayl", "JO"): "الضليل", ("Safi", "JO"): "الصافي", ("Borama", "SO"): "بوراما",
    ("Az̧ Z̧a‘āyin", "QA"): "الظعاين",
    # No Arabic name that could be trusted: the English one is shown.
    ("Garbahaarrey", "SO"): "", ("Xuddur", "SO"): "",
}
# A name that only adds the kind of division ("ولاية الجلفة") or drops the article is not taken over the city's own.
PREFIX = ("ولاية ", "شعبية ", "محافظة ", "حي ", "ناحية ", "قضاء ", "قرية ", "إمارة ", "منطقة ", "مدينة ")


def arabic_name(pref, alias):
    if not pref:
        return alias
    if alias and (alias == "ال" + pref or (pref.startswith(PREFIX) and not alias.startswith(PREFIX))):
        return alias
    return pref

if sys.argv[1] == "--fix":
    # Applies FIX to a list built earlier: cities.py --fix in.tsv out.tsv
    lines = open(sys.argv[2], encoding="utf-8").read().splitlines()
    with open(sys.argv[3], "w", encoding="utf-8") as o:
        for line in lines:
            f = line.split("\t")
            f[1] = FIX.get((f[0], f[2]), f[1])
            o.write("\t".join(f) + "\n")
    sys.exit(0)

src, admin1, admin1_ar, ar_names, out = sys.argv[1:6]
city_ar = {}  # geonameid -> (rank, name): preferred 0, plain 1
for line in open(ar_names, encoding="utf-8"):
    f = line.rstrip("\n").split("\t")
    if len(f) < 6 or f[4] == "1" or f[5] == "1" or not ARABIC.match(f[1].strip()):
        continue
    r = 0 if f[2] == "1" else 1
    if f[0] not in city_ar or r < city_ar[f[0]][0]:
        city_ar[f[0]] = (r, f[1].strip())
regions = {}  # "EG.06" -> (English name, geonameid)
for line in open(admin1, encoding="utf-8"):
    f = line.rstrip("\n").split("\t")
    if len(f) >= 4:
        regions[f[0]] = (f[1], f[3])
region_ar = {}
for line in open(admin1_ar, encoding="utf-8"):
    f = line.rstrip("\n").split("\t")
    if len(f) >= 2 and ARABIC.match(f[1].strip()):
        region_ar[f[0]] = f[1].strip()
rows = []
for line in open(src, encoding="utf-8"):
    f = line.rstrip("\n").split("\t")
    name, alts, lat, lon, fcode, cc, a1, pop, tz = f[1], f[3], f[4], f[5], f[7], f[8], f[10], int(f[14] or 0), f[17]
    seat = fcode in ("PPLA", "PPLC")
    if not (pop >= 50000 or fcode == "PPLC" or seat or (cc in ARAB and pop >= 15000)):
        continue
    if fcode.startswith("PPLH") or fcode in ("PPLQ", "PPLW"):
        continue  # historical, abandoned or destroyed places
    alias = next((a.strip() for a in alts.split(",") if a.strip() and ARABIC.match(a.strip())), "")
    ar = FIX[(name, cc)] if (name, cc) in FIX else arabic_name(city_ar.get(f[0], (0, ""))[1], alias)
    kind = "C" if fcode == "PPLC" else "A" if fcode == "PPLA" else ""
    reg_en, gid = regions.get(f"{cc}.{a1}", ("", ""))
    rows.append((pop, name, ar, cc, lat, lon, tz, kind, reg_en if kind else "", region_ar.get(gid, "") if kind else ""))
rows.sort(key=lambda r: -r[0])
with open(out, "w", encoding="utf-8") as o:
    for pop, name, ar, cc, lat, lon, tz, kind, reg_en, reg_ar in rows:
        o.write(f"{name}\t{ar}\t{cc}\t{float(lat):.4f}\t{float(lon):.4f}\t{tz}\t{pop}\t{kind}\t{reg_en}\t{reg_ar}\n")
print(len(rows), "cities;", sum(1 for r in rows if r[2]), "with an Arabic name;", sum(1 for r in rows if r[7] == "A"), "division seats;",
      sum(1 for r in rows if r[9]), "with the division's Arabic name")
