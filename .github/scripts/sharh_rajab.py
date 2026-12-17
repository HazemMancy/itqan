#!/usr/bin/env python3
"""Builds the sharh pack of al-Nawawi's Forty from Ibn Rajab's Jami' al-'Ulum wa-l-Hikam (OpenITI text of the edition of
Shu'ayb al-Arna'ut and Ibrahim Bajis, Mu'assasat al-Risala), in the same form as the packs of sharh.py.

Usage: sharh_rajab.py SOURCE.md hadith.db OUT.db REPORT.txt

Ibn Rajab explains fifty hadiths: the forty-two of al-Nawawi, in al-Nawawi's order, then eight of his own. The edition
heads each with "[الحديث <ordinal> ...]" and opens it with the text of the hadith. Commentary n is linked to hadith n of
al-Nawawi's Forty in our pack (book "nawawi") only where both hold: the number written out in the heading is n, and
the hadith text printed at its start is hadith n: at least 80% of its words (weighted by rarity) are in hadith n, at
least 0.2 more than in any other of the forty-two, and they cover at least 40% of hadith n's own (al-Nawawi adds who
narrated it, which Ibn Rajab leaves out) (how "n", number and text). Ibn Rajab's own introduction and the
commentaries on his eight added hadiths are not in the pack."""
import collections, math, os, sqlite3, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from hadith import normalize  # noqa: E402
from sharh import paragraphs, render  # noqa: E402

UNITS = {"الأول": 1, "الحادي": 1, "الثاني": 2, "الثالث": 3, "الرابع": 4, "الخامس": 5, "السادس": 6, "السابع": 7,
         "الثامن": 8, "التاسع": 9, "العاشر": 10}
TENS = {"العشرون": 20, "والعشرون": 20, "الثلاثون": 30, "والثلاثون": 30, "الأربعون": 40, "والأربعون": 40,
        "الخمسون": 50, "والخمسون": 50}
OWN = ("هذا الحديث", "وهذا الحديث", "حديث", "قال الشيخ")


def ordinal(head):
    """The number written out after "الحديث" in a heading, or None."""
    ws = head.strip("[] ").split()
    if len(ws) < 2 or ws[0] != "الحديث":
        return None
    a = ws[1]
    if a in TENS:
        return TENS[a]
    if a not in UNITS:
        return None
    b = ws[2] if len(ws) > 2 else ""
    if b == "عشر":
        return UNITS[a] + 10 if a != "العاشر" else None
    if b in TENS:
        return UNITS[a] + TENS[b]
    return UNITS[a]


def words(t):
    return [w for w in normalize(t).split() if len(w) >= 3]


def quotes(body):
    """The hadith as the edition prints it at the start of a commentary, after its label ("الحديث العاشر"), from
    "عن <companion>", read two ways: (a) to the closing "»" of the first paragraph (or to "رواه" or the commentary's
    first words where there is none); (b) to the first paragraph of Ibn Rajab's own ("هذا الحديث ...", "حديث فلان ...")
    or al-Nawawi's note "قال الشيخ", which keeps a second hadith quoted under the same number."""
    first = " ".join(p[1] for p in body[:2])
    first = first[max(0, first.find("عن ")):]
    stop = first.find("هذا الحديث")
    cut = first.rfind("»", 0, stop if stop >= 0 else len(first))
    if cut < 0:
        cut = min([x for x in (first.find("رواه"), stop, first.find("قال الشيخ")) if x > 0] or [len(first)])
    longer = []
    for p in body[:4]:
        if longer and p[1].startswith(OWN):
            break
        longer.append(p[1])
    longer = " ".join(longer)
    return [("a", first[:cut]), ("b", longer[max(0, longer.find("عن ")):])]


def main(src, hadith_db, out_db, report_path):
    paras = paragraphs(src)
    heads = [(i, ordinal(t)) for i, (k, t, _, _) in enumerate(paras) if k == "h" and ordinal(t)]
    assert [n for _, n in heads] == list(range(1, 51)), [n for _, n in heads]
    rows = sqlite3.connect(hadith_db).execute(
        "SELECT id, num, text FROM hadith WHERE book = (SELECT id FROM book WHERE key = 'nawawi') ORDER BY id").fetchall()
    assert [r[1] for r in rows] == [str(n) for n in range(1, 43)], [r[1] for r in rows]
    hw = [set(words(t)) for _, _, t in rows]
    df = collections.Counter(w for s in hw for w in s)
    idf = {w: math.log(len(rows) / c) + 0.1 for w, c in df.items()}
    top = math.log(len(rows)) + 0.1
    weight = lambda ws: sum(idf.get(w, top) for w in ws) or 1.0
    report = ["paragraphs %d, commentaries %d" % (len(paras), len(heads))]
    if os.path.exists(out_db):
        os.remove(out_db)
    out = sqlite3.connect(out_db)
    out.executescript("""
        CREATE TABLE entry(hadith INTEGER PRIMARY KEY, how TEXT NOT NULL, num TEXT NOT NULL, first_page TEXT NOT NULL,
                           last_page TEXT NOT NULL, lead TEXT NOT NULL, body TEXT NOT NULL);
        CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
        CREATE TABLE variant(hadith INTEGER PRIMARY KEY, entry INTEGER NOT NULL, how TEXT NOT NULL);
    """)
    for k, (i, n) in enumerate(heads):
        end = heads[k + 1][0] if k + 1 < len(heads) else len(paras)
        body = [p for p in paras[i + 1:end] if p[1]]
        if n > len(rows):
            report.append("commentary %d: not in al-Nawawi's Forty, not linked" % n)
            continue
        ok, why = False, []
        for label, q in quotes(body):
            quote = set(words(q))
            cover = [weight(quote & s) / weight(quote) for s in hw]
            share = weight(quote & hw[n - 1]) / weight(hw[n - 1])
            best = max(range(len(rows)), key=lambda j: cover[j])
            second = max(cover[j] for j in range(len(rows)) if j != n - 1)
            ok = ok or (best == n - 1 and cover[n - 1] >= 0.8 and cover[n - 1] - second >= 0.2 and share >= 0.4)
            why.append("%s %.2f of its quoted words in hadith %d (next best %.2f), %.2f of the hadith's" % (
                label, cover[n - 1], n, second, share))
        report.append("commentary %d: %s -> %s" % (n, "; ".join(why), "linked" if ok else "NOT linked"))
        if ok:
            out.execute("INSERT INTO entry VALUES (?, ?, ?, ?, ?, ?, ?)", (
                rows[n - 1][0], "n", str(n), body[0][2], body[-1][3], render([paras[i]]), render(body)))
    for key in ("source", "commit"):
        out.execute("INSERT INTO meta VALUES (?, ?)", (key, os.environ.get("SHARH_" + key.upper(), "")))
    out.commit()
    sizes = out.execute("SELECT COUNT(*), SUM(LENGTH(body) + LENGTH(lead)) FROM entry").fetchone()
    report.append("stored %d entries, %d characters" % sizes)
    out.execute("VACUUM")
    out.close()
    open(report_path, "w", encoding="utf-8").write("\n".join(report) + "\n")
    print("\n".join(report))


if __name__ == "__main__":
    main(*sys.argv[1:5])
