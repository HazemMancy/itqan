#!/usr/bin/env python3
"""Builds Itqan's second hadith pack: Musnad Ahmad and the Sunan (Musnad) of al-Darimi, from OpenITI.

Usage: hadith_more.py AHMAD_FILE DARIMI_FILE HADITH_V1_DB OUT_DB REPORT

  AHMAD_FILE   OpenITI 0241IbnHanbal.Musnad.Shamela0025794-ara1.mARkdown (Mu'assasat al-Risala edition,
               ed. Shu'ayb al-Arna'ut et al., 1421/2001), text without tashkeel, numbered as that edition.
  DARIMI_FILE  OpenITI 0255CabdAllahDarimi.Sunan.ShamAY0038095-ara4 (Dar al-Ta'sil edition, 1436/2015), numbered as
               that edition; each hadith also carries its number in the Dar al-Bashair edition (kept as arabic_num).
  HADITH_V1_DB the first pack (hadith-v1.db), read only to link texts with the same wording across the two packs.

The database has the same tables as hadith-v1 (see hadith.py), so the app reads both the same way. Its books are 11
(Ahmad) and 12 (al-Darimi) and its hadith ids start at 100001, so they never meet the first pack's ids. Its similar
table holds the links in both directions between this pack and the first one, and within this pack.
The editors' footnotes are not in the OpenITI text; their markers, page and manuscript marks are removed.
"""
import collections, os, re, sqlite3, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from hadith import normalize  # noqa: E402

FIRST_ID = 100001
NOISE = [
    re.compile(r"PageV\d+P\d+"),
    re.compile(r"\bms\d+\b"),
    re.compile(r"\s*\(\d{1,2}\)"),  # footnote markers: the footnotes themselves are not in the text
]


def lines_of(path):
    text = open(path, encoding="utf-8-sig").read()
    body = text.split("#META#Header#End#", 1)[1]
    return body.splitlines()


def scrub(s):
    for r in NOISE:
        s = r.sub("", s)
    return s


REFS = re.compile(r"\(الإتحاف: [^)]*\)\s*[,،]?\s*(?:\(البشائر: ([0-9]+)\))?\.?|\(البشائر: ([0-9]+)\)\.?")
DOTS = re.compile(r"^[\s.…]*$")
ENDS = tuple(".:؟?!\"»)]}،")


def tidy(paragraphs):
    out = []
    for p in paragraphs:
        p = re.sub(r"[ \t]+", " ", scrub(p)).strip()
        p = re.sub(r"\.{4,}", "", p).strip()
        p = re.sub(r" ([،,:؛.!?؟])", r"\1", p)
        p = re.sub(r"^[.،,]\s*", "", p).strip()
        if not p or DOTS.match(p) or p == "-":
            continue
        # A paragraph mark that only came from a page break joins the sentence it cuts.
        if out and not out[-1].endswith(ENDS):
            out[-1] += " " + p
        else:
            out.append(p)
    return "\n".join(out).strip()


def header_title(line):
    t = re.sub(r"^###\s*\|+\s*", "", line)
    t = re.sub(r"^(CHECK|AUTO)\s*", "", t).strip()
    t = t.strip("[]").strip()
    t = scrub(t)
    t = re.sub(r"^\d+\s*-\s*", "", t)
    return re.sub(r"\s+", " ", t).strip(" .")


class Book:
    def __init__(self):
        self.sections = []          # [title]
        self.hadiths = []           # [section index, num, arabic_num, [paragraphs]]


def parse_ahmad(path, report):
    b = Book()
    start = re.compile(r"^# ((?:[*°•] )*)(\d+) - ")
    cur = None
    title = None
    for raw in lines_of(path):
        if raw.startswith("###"):
            t = header_title(raw)
            if t:
                title = t
            cur = None
            continue
        if raw.startswith("# "):
            m = start.match(raw)
            if m:
                if title is not None and (not b.sections or b.sections[-1] != title or b._last_title_used is not title):
                    b.sections.append(title)
                    b._last_title_used = title
                cur = [len(b.sections), m.group(2), "", [raw[m.end():]]]
                b.hadiths.append(cur)
            elif cur is not None:
                cur[3].append(raw[2:])
        elif raw.startswith("~~") and cur is not None:
            cur[3][-1] += " " + raw[2:]
    report.append(f"ahmad: {len(b.hadiths)} hadiths in {len(b.sections)} sections")
    return b


def parse_darimi(path, report):
    b = Book()
    start = re.compile(r"^(?:# |~~)(\d+) ?- ")
    first = re.compile(r"^# - (?:أخبرنا|حدثنا)")  # the first hadith carries no number in this text
    cur = None
    title = None
    want = 1
    skipped = []
    for raw in lines_of(path):
        if "|EDITOR|" in raw or "ENDNOTES" in raw:
            break  # the editors' endnotes follow the last hadith
        if raw.startswith("###"):
            t = header_title(raw)
            if t and "OpenITI" not in t:
                title = t
            cur = None
            continue
        if "_حاشية" in raw:
            continue
        if title is None:
            continue  # the editors' introduction before the first book
        m = start.match(raw)
        if m is None and want == 1 and first.match(raw):
            if title is not None:
                b.sections.append(title)
            cur = [len(b.sections), "1", "", [raw[4:]]]
            b.hadiths.append(cur)
            want = 2
            continue
        if m:
            rest = raw[m.end():]
            n = int(m.group(1))
            if rest.startswith("باب") or rest.startswith("بَابُ") or rest.lstrip().startswith("."):
                cur = None  # a chapter heading inside a book
                continue
            if n == want:
                if title is not None and (not b.sections or b.sections[-1] != title):
                    b.sections.append(title)
                cur = [len(b.sections), str(n), "", [rest]]
                b.hadiths.append(cur)
                want = n + 1
                continue
            skipped.append(n)
        if cur is None:
            continue
        body = raw[2:] if raw.startswith(("# ", "~~")) else raw
        r = REFS.search(body)
        if r:
            n = r.group(1) or r.group(2)
            if n and not cur[2]:
                cur[2] = n
            body = REFS.sub("", body)
            if not body.strip(" .،,"):
                continue
        if raw.startswith("~~"):
            cur[3][-1] += " " + body
        elif raw.startswith("# "):
            cur[3].append(body)
    report.append(f"darimi: {len(b.hadiths)} hadiths in {len(b.sections)} sections, last number {want - 1}, "
                  f"{sum(1 for h in b.hadiths if h[2])} with a Dar al-Bashair number, "
                  f"{len(skipped)} numbered lines out of order taken as text")
    return b


def main(ahmad_path, darimi_path, v1_path, out_db, report_path):
    report = []
    Book._last_title_used = None
    books = [
        (11, "ahmad", "مسند أحمد", "Musnad Ahmad", parse_ahmad(ahmad_path, report)),
        (12, "darimi", "سنن الدارمي", "Sunan ad-Darimi", parse_darimi(darimi_path, report)),
    ]
    if os.path.exists(out_db):
        os.remove(out_db)
    db = sqlite3.connect(out_db)
    db.executescript("""
        PRAGMA page_size=4096;
        CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT);
        CREATE TABLE book(id INTEGER PRIMARY KEY, key TEXT, name_ar TEXT, name_en TEXT, count INTEGER);
        CREATE TABLE section(book INTEGER, num INTEGER, name_ar TEXT, name_en TEXT, first INTEGER, last INTEGER,
                             count INTEGER, PRIMARY KEY(book, num));
        CREATE TABLE hadith(id INTEGER PRIMARY KEY, book INTEGER, section INTEGER, num TEXT, arabic_num TEXT,
                            text TEXT, grades TEXT);
        CREATE INDEX hadith_book ON hadith(book, section, id);
        CREATE VIRTUAL TABLE hadith_fts USING fts4(content="", norm);
        CREATE TABLE similar(a INTEGER, b INTEGER, score INTEGER);
    """)
    hid = FIRST_ID - 1
    norms = {}
    book_of = {}
    for bid, key, ar, en, b in books:
        seen = collections.Counter()
        sec_ids = collections.defaultdict(list)
        empty = 0
        for s, num, an, paras in b.hadiths:
            text = tidy(paras)
            if len(text) < 5:
                empty += 1
                continue
            seen[num] += 1
            shown = num if seen[num] == 1 else f"{num}.{seen[num]}"
            hid += 1
            sec = max(1, s)
            db.execute("INSERT INTO hadith VALUES(?,?,?,?,?,?,NULL)", (hid, bid, sec, shown, an, text))
            n = normalize(text)
            db.execute("INSERT INTO hadith_fts(docid, norm) VALUES(?,?)", (hid, n))
            norms[hid] = n.split()
            book_of[hid] = bid
            sec_ids[sec].append(hid)
        count = sum(len(v) for v in sec_ids.values())
        db.execute("INSERT INTO book VALUES(?,?,?,?,?)", (bid, key, ar, en, count))
        titles = b.sections or [ar]
        for i, t in enumerate(titles, start=1):
            ids = sec_ids.get(i, [])
            db.execute("INSERT INTO section VALUES(?,?,?,?,?,?,?)",
                       (bid, i, t, t, ids[0] if ids else None, ids[-1] if ids else None, len(ids)))
        dup = sum(1 for v in seen.values() if v > 1)
        report.append(f"{key}: {count} hadiths stored, {empty} empty skipped, {dup} numbers with more than one text")

    # Links by shared wording, as in hadith.py (same rules), across both packs.
    v1 = sqlite3.connect(f"file:{v1_path}?mode=ro", uri=True)
    v1_norms = {}
    for i, b, text in v1.execute("SELECT id, book, text FROM hadith"):
        v1_norms[i] = normalize(text).split()
        book_of[i] = b
    K, DF_MAX, COVER = 4, 40, 0.25
    SALLA = "صلي الله عليه وسلم".split()

    def matn(w):
        for j in range(len(w) - 3):
            if w[j:j + 4] == SALLA:
                rest = w[j + 4:]
                return rest if len(rest) >= 6 else []
        return []

    df = collections.Counter()
    shingles = {}
    for i, w in list(v1_norms.items()) + list(norms.items()):
        w = matn(w)
        sh = {" ".join(w[j:j + K]) for j in range(len(w) - K + 1)}
        shingles[i] = sh
        df.update(sh)
    index = collections.defaultdict(list)
    for i, sh in shingles.items():
        for s in sh:
            if df[s] <= DF_MAX:
                index[s].append(i)
    rare_n = {i: sum(1 for s in sh if df[s] <= DF_MAX) for i, sh in shingles.items()}
    links = 0
    for i, sh in shingles.items():
        rare = [s for s in sh if 1 < df[s] <= DF_MAX]
        if not rare:
            continue
        c = collections.Counter()
        for s in rare:
            for j in index[s]:
                if j != i and book_of[j] != book_of[i]:
                    c[j] += 1
        best = {}
        for j, n in c.items():
            if n < 3 or min(rare_n[i], rare_n[j]) < 4:
                continue
            cover = n / max(1, min(rare_n[i], rare_n[j]))
            if cover < COVER:
                continue
            bk = book_of[j]
            score = int(round(min(1.0, cover) * 100))
            if bk not in best or score > best[bk][1]:
                best[bk] = (j, score)
        for j, score in best.values():
            if i >= FIRST_ID or j >= FIRST_ID:  # links among the first pack's books are already in that pack
                db.execute("INSERT INTO similar VALUES(?,?,?)", (i, j, score))
                links += 1
    db.execute("CREATE INDEX similar_a ON similar(a)")
    report.append(f"similar: {links} links touching this pack")
    db.executemany("INSERT INTO meta VALUES(?,?)", [
        ("schema", "1"),
        ("source", "OpenITI (https://github.com/OpenITI), CC BY-NC-SA 4.0"),
        ("ahmad", "0241IbnHanbal.Musnad.Shamela0025794-ara1 (Mu'assasat al-Risala, 1421/2001)"),
        ("darimi", "0255CabdAllahDarimi.Sunan.ShamAY0038095-ara4 (Dar al-Ta'sil, 1436/2015)"),
        ("commits", os.environ.get("OPENITI_COMMITS", "")),
        ("hadiths", str(hid - FIRST_ID + 1)),
    ])
    db.execute("INSERT INTO hadith_fts(hadith_fts) VALUES('optimize')")
    db.commit()
    db.execute("VACUUM")
    db.close()
    report.append(f"total: {hid - FIRST_ID + 1} hadiths (ids {FIRST_ID}-{hid}), {os.path.getsize(out_db)} bytes")
    open(report_path, "w", encoding="utf-8").write("\n".join(report) + "\n")
    print("\n".join(report))


if __name__ == "__main__":
    main(*sys.argv[1:6])
