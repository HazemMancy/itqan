"""Works out which of Ibn Hajar's death years in the Taqrib can be shown as numbers, and which go to the review sheet.

Ibn Hajar's own rule (Taqrib, introduction): a year written without its hundreds is before 100 for the 1st-2nd generations,
after 100 for the 3rd-8th, after 200 for the 9th-12th. A year with its hundreds written out is taken as written. A year
read by his rule is shown only when al-Dhahabi's al-Kashif, Ibn Hajar's own Tahdhib al-Tahdhib or al-Mizzi's Tahdhib
al-Kamal puts the same man's death in the same century and within 15 years; anything else goes to the review sheet with
the reason.
Usage: taqrib_years.py rijal.db rijal-more.db isnad.db out.json review.json
"""
import json
import re
import sqlite3
import sys
import os

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from arnum import phrases  # noqa: E402


def kashif_years(t):
    ys = []
    for x in re.finditer(r'(?:مات|توفي|قتل|استشهد)[^0-9]{0,25}?(\d{1,3})(?:\s*(?:أو|او)\s*(?:في\s*)?(\d{1,3}))?', t):
        ys += [int(g) for g in x.groups() if g]
    return ys


def tahdhib_years(t):
    return [v for a, b, v, h, ok, p in phrases(t) if h and ok]


def main(rijal, more, isnad, out, review_out):
    r = sqlite3.connect(rijal)
    m = sqlite3.connect(more)
    kash = {n: t for n, t in m.execute("select narrator, text from entry where book = 'kashif'")}
    tahd = {n: t for n, t in m.execute("select narrator, text from entry where book = 'tahdhib'")}
    kamal = {}
    for n, t in sqlite3.connect(isnad).execute("select narrator, text from kamal where narrator is not null"):
        kamal[n] = kamal.get(n, '') + '\n' + t
    ok, review = {}, []
    stats = {}

    def count(k):
        stats[k] = stats.get(k, 0) + 1

    for nid, num, name, died, tab in r.execute("select id, num, name, died, tabaqa from narrator where died != '' order by id"):
        for a, b, v, has_h, form_ok, parts in phrases(died):
            ph = died[a:b]
            if not form_ok:
                review.append([nid, num, name, tab, died, ph, '', 'جزء من مدى بين سنتين أو أكثر']); count('range'); continue
            if has_h:
                ok.setdefault(nid, []).append([a, b, v]); count('explicit'); continue
            if 'ولد' in died[max(0, a - 12):a]:
                review.append([nid, num, name, tab, died, ph, '', 'سنة ميلاد، وقاعدة الطبقات للوفاة']); count('birth'); continue
            if tab in (1, 2):
                val = v
            elif 3 <= tab <= 8:
                val = v + 100
            elif 9 <= tab <= 12:
                val = v + 200
            else:
                review.append([nid, num, name, tab, died, ph, '', 'لم تُذكر الطبقة فالمئة غير معروفة']); count('no generation'); continue
            ky = kashif_years(kash.get(nid, ''))
            ty = tahdhib_years(tahd.get(nid, ''))
            my = tahdhib_years(kamal.get(nid, ''))

            def same(y):
                return y // 100 == val // 100 and abs(y - val) <= 15
            near = [k for k in ky if same(k) or (k < 100 and same(k * 10) and abs(k * 10 - val) <= 5)] + [t for t in ty + my if same(t)]
            if near:
                ok.setdefault(nid, []).append([a, b, val]); count('generation, confirmed'); continue
            seen = ('الكاشف: ' + '/'.join(map(str, ky)) if ky else 'الكاشف: لا سنة') + '؛ ' + ('تهذيب التهذيب: ' + '/'.join(map(str, ty)) if ty else 'تهذيب التهذيب: لا سنة بمئتها') + '؛ ' + ('تهذيب الكمال: ' + '/'.join(map(str, my)) if my else 'تهذيب الكمال: لا سنة بمئتها')
            review.append([nid, num, name, tab, died, ph, val, seen]); count('generation, not confirmed')
    with open(out, 'w', encoding='utf-8') as f:
        json.dump({'format': 1, 'pack': os.path.basename(rijal), 'years': ok}, f, ensure_ascii=False, separators=(',', ':'), sort_keys=True)
    with open(review_out, 'w', encoding='utf-8') as f:
        json.dump(review, f, ensure_ascii=False)
    print(stats, 'narrators with numbers:', len(ok))


if __name__ == '__main__':
    main(*sys.argv[1:6])
