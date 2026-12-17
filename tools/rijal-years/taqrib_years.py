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


DEATH = re.compile(r'(?:مات|توفي|توفى|قتل|استشهد|هلك|وفاته)')
BIRTH = re.compile(r'(?:ولد|مولده|مولد)')


def digit_years(t):
    """Years printed in digits ("مات سنة 284"), as Tahdhib al-Tahdhib's printed text has them: three digits only, after a
    word for death within 60 characters, and not after a word for birth."""
    ys = []
    for x in re.finditer(r'سنة\s*"?(\d{3})(?!\d)', t):
        before = t[max(0, x.start() - 60):x.start()]
        d = [y.end() for y in DEATH.finditer(before)]
        if not d:
            continue
        if any(b.start() >= d[-1] for b in BIRTH.finditer(before)):
            continue
        ys.append(int(x.group(1)))
    return ys


def tahdhib_years(t):
    return [v for a, b, v, h, ok, p in phrases(t) if h and ok] + digit_years(t)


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
        prev = None
        for a, b, v, has_h, form_ok, parts in phrases(died):
            ph = died[a:b]
            last, prev = prev, v
            bare = parts == ['u']
            if bare and last is not None and last % 100 >= 20:
                # "مات سنة خمس وثمانين وقيل سنة ست": a bare unit after a year keeps that year's tens (86, not 6).
                v = last // 10 * 10 + v
            if not form_ok:
                review.append([nid, num, name, tab, died, ph, '', 'جزء من مدى بين سنتين أو أكثر']); count('range'); continue
            if has_h:
                ok.setdefault(nid, []).append([a, b, v]); count('explicit'); continue
            if 'ولد' in died[max(0, a - 12):a]:
                review.append([nid, num, name, tab, died, ph, '', 'سنة ميلاد، وقاعدة الطبقات للوفاة']); count('birth'); continue
            ky = kashif_years(kash.get(nid, ''))
            ty = tahdhib_years(tahd.get(nid, ''))
            my = tahdhib_years(kamal.get(nid, ''))
            # al-Kashif or Tahdhib al-Tahdhib / al-Kamal giving the whole year with the very units and tens the Taqrib
            # wrote settles the century, whatever the generation says.
            whole = sorted({k for k in ky if v < 100 and k % 100 == v} | {t for t in ty + my if v < 100 and t % 100 == v})
            if tab in (1, 2):
                val = v
            elif 3 <= tab <= 8:
                val = v + 100
            elif 9 <= tab <= 12:
                val = v + 200
            elif len(whole) == 1:
                ok.setdefault(nid, []).append([a, b, whole[0]]); count('no generation, whole year confirmed'); continue
            else:
                review.append([nid, num, name, tab, died, ph, '', 'لم تُذكر الطبقة فالمئة غير معروفة']); count('no generation'); continue

            def same(y):
                # A bare unit ("مات سنة سبع") is the least sure reading, so only the very same year confirms it.
                return y // 100 == val // 100 and abs(y - val) <= (0 if bare else 15)
            near = [k for k in ky if same(k) or (not bare and k < 100 and same(k * 10) and abs(k * 10 - val) <= 5)] + [t for t in ty + my if same(t)]
            if near:
                ok.setdefault(nid, []).append([a, b, val]); count('generation, confirmed'); continue
            # The rule's century is wrong for some men (Sa'id ibn Jubayr, 3rd generation, killed 95).
            if len(whole) == 1:
                ok.setdefault(nid, []).append([a, b, whole[0]]); count('other century, confirmed'); continue
            seen = ('الكاشف: ' + '/'.join(map(str, ky)) if ky else 'الكاشف: لا سنة') + '؛ ' + ('تهذيب التهذيب: ' + '/'.join(map(str, ty)) if ty else 'تهذيب التهذيب: لا سنة بمئتها') + '؛ ' + ('تهذيب الكمال: ' + '/'.join(map(str, my)) if my else 'تهذيب الكمال: لا سنة بمئتها')
            review.append([nid, num, name, tab, died, ph, val, seen]); count('generation, not confirmed')
    with open(out, 'w', encoding='utf-8') as f:
        json.dump({'format': 1, 'pack': os.path.basename(rijal), 'years': ok}, f, ensure_ascii=False, separators=(',', ':'), sort_keys=True)
    with open(review_out, 'w', encoding='utf-8') as f:
        json.dump(review, f, ensure_ascii=False)
    print(stats, 'narrators with numbers:', len(ok))


if __name__ == '__main__':
    main(*sys.argv[1:6])
