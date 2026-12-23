"""Checks every line in PrayerLines.kt against its source: verses against the KFGQPC Hafs text (quran-kfgqpc.txt, built
from UthmanicHafs v22), the Prophet's words and the question before them against the hadith file (hadith-v3).
    python3 tools/audit/prayer_lines_check.py QURAN_TXT HADITH_DB"""
import re, sqlite3, sys
src = open('app/src/main/java/com/hazem/itqan/salah/PrayerLines.kt', encoding='utf-8').read()
quran = open(sys.argv[1], encoding='utf-8').read().replace('~', ' ')
db = sqlite3.connect(sys.argv[2])
DIG = str.maketrans('٠١٢٣٤٥٦٧٨٩', '0123456789')
bad = 0
for m in re.finditer(r'Line\(\s*"([^"]+)", "([^"]+)"', src):
    text, where = m.groups()
    if '«' in text:
        book = 1 if 'البخاري' in where else 2
        n = re.search(r'[٠-٩]+', where).group().translate(DIG)
        col = 'num' if book == 1 else "CAST(arabic_num AS INTEGER)"
        rows = [t for (t,) in db.execute(f'select text from hadith where book=? and {col}=?', (book, int(n) if book == 2 else n))]
        parts = re.findall('«([^»]+)»', text) + [p for p in [text.split('«')[0].strip().rstrip('؟').strip()] if p]
        ok = all(any(p in t for t in rows) for p in parts)
    else:
        ok = all(part in quran for part in text.split(' ١ '))
    bad += not ok
    print('ok ' if ok else 'BAD', where, '|', text)
sys.exit(1 if bad else 0)
