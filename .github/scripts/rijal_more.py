#!/usr/bin/env python3
"""Fuller narrator entries for the narrator card, linked to the Taqrib entries of rijal-v1.db.

Usage: rijal_more.py tahdhib.md kashif.md rijal-v1.db OUT.db REPORT.txt

  Tahdhib al-Tahdhib by Ibn Hajar: al-Mizzi's entry shortened, with the scholars' sayings on each narrator, and Ibn
  Hajar's additions after "قلت". The Taqrib is Ibn Hajar's own summary of it, in the same order.
  al-Kashif by al-Dhahabi: a short entry for each narrator of the six books, with al-Dhahabi's verdict, in al-Mizzi's
  order too.
Both are cut into entries and linked to the Taqrib by one pass that keeps the order of both books: an entry may only
go to a Taqrib narrator whose name starts with the same word and shares most of its first words (names are compared
without "بن" and footnote numbers). Entries that link to no narrator are counted in the report and left out.
Each entry keeps the volume and page of the printed edition where it starts.
"""
import bisect, collections, os, re, sqlite3, sys, unicodedata

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from hadith import normalize  # noqa: E402

PAGE = re.compile(r"PageV(\d+)P(\d+)")


def paragraphs(path):
    """[kind, text, first page, last page], kind "h" heading or "p" paragraph; page marks inside a line are read too."""
    out, page, cur = [], "", None
    for raw in open(path, encoding="utf-8"):
        raw = raw.rstrip("\n")
        if raw.startswith("######OpenITI") or raw.startswith("#META#") or raw.startswith("#####"):
            continue
        m = re.match(r"^# PageV(\d+)P(\d+)\s*$", raw)
        if m:
            page = "%d/%d" % (int(m.group(1)), int(m.group(2)))
            continue
        if raw.startswith("~~"):
            kind, text = None, raw[2:]
        elif raw.startswith("### "):
            kind, text = "h", re.sub(r"^###\s*[|$]+\s*", "", raw)
        elif raw.startswith("# "):
            kind, text = "p", raw[2:]
        else:
            continue
        start = page
        for m in PAGE.finditer(text):
            page = "%d/%d" % (int(m.group(1)), int(m.group(2)))
        text = PAGE.sub(" ", text)
        if kind is None:
            if cur is not None:
                cur[1] += " " + text
                cur[3] = page
            continue
        cur = [kind, text, start, page]
        out.append(cur)
    for o in out:
        t = re.sub(r"\bms\d+\b", " ", o[1])
        t = unicodedata.normalize("NFC", t).replace("‏", "").replace("‎", "")
        t = re.sub(r"(?<=[ء-يً-ْ])\d{1,2}\b", "", t)  # footnote numbers stuck to a word
        o[1] = re.sub(r"\s+", " ", t).strip()
    return [o for o in out if o[1]]


TAHDHIB_START = re.compile(r'^(?:\d+\s*_?\s*)?"([^"]{1,60})"\s*')


def tahdhib_entries(paras):
    """(name words text, entry text, first page, last page) per entry."""
    out, last = [], 0
    for k, t, p0, p1 in paras:
        m = TAHDHIB_START.match(t) if k == "p" else None
        # An entry with no symbols in quotes (a cross-reference, or a namesake "تمييز") starts with its number alone;
        # it is taken only when that number follows the entry before.
        bare = re.match(r'^(\d+)\s+_?\s*(?:تمييز\s+|كن\s+"[^"]*"\s*)?(?=[\u0621-\u064A])', t) if k == "p" and not m else None
        if bare and not (0 < int(bare.group(1)) - last <= 50):
            bare = None
        if m or bare:
            num = re.match(r"^(\d+)", t)
            if num:
                last = int(num.group(1))
            if m:
                q = m.group(1)
                name = re.split(r"[-–]", q)[-1].strip()
                rest = t[m.end():]
            else:
                name, rest = "", t[bare.end():]
            out.append([name + " " + rest, rest, p0, p1, name, num.group(1) if num else ""])
        elif out and k == "p" and not re.match(r"^\d+\)", t):
            out[-1][1] += " " + t
            out[-1][3] = p1
    res = []
    for head, text, p0, p1, name, num in out:
        text = (name + " " + text).strip()
        # Ibn Hajar's own additions start with "قلت": on a line of their own.
        text = re.sub(r"\s+(قلت\s*:)", r"\n\1", text)
        res.append((head, text, p0, p1, num))
    return res


def kashif_entries(paras):
    """al-Kashif: each entry follows a heading "N-"; its text runs to the next heading."""
    out, open_entry = [], False
    for k, t, p0, p1 in paras:
        if k == "h":
            m = re.match(r"^(\d+)\s*-\s*$", t)
            open_entry = bool(m)
            if open_entry:
                out.append(["", p0, p1, m.group(1)])
            continue
        if open_entry and not re.match(r"^\d+\)", t):
            out[-1][0] = (out[-1][0] + " " + t).strip()
            out[-1][2] = p1
    # This copy of al-Kashif has no page marks (all "0/0"): its entries are cited by their number in the edition.
    return [(t, t, "", "", n) for t, p0, p1, n in out if t]


STOP = {"عن", "روي", "سمع", "وعنه", "حدث", "قال", "من", "هو", "يقال", "صحابي", "له", "ثقه", "تقدم", "ياتي"}


def name_words(t, n=6):
    """The first words of a name: the text is cut where the entry goes on past the name ("عن", "روى", ...), and
    vowelling notes such as "بفتح الجيم" are skipped."""
    ws = []
    skip = 0
    for w in normalize(re.split(r"[,،:(]", t)[0]).split():
        if skip:
            skip -= 1
            continue
        if re.match(r"^(ب|و)?(فتح|ضم|كسر|سكون|تشديد|تخفيف|بالفتح|بالضم|بالكسر|مهمله|معجمه|اخره|اوله)", w):
            skip = 1
            continue
        if w in STOP:
            break
        if w in ("بن", "ابن", "بنت") or w.isdigit() or (not ws and len(w) <= 2):
            continue
        ws.append(w)
    return ws[:n]


def chain(items, rows, report, label):
    """Links items (head, ...) to Taqrib rows in order: {item index: row index}."""
    first = collections.defaultdict(list)
    rw = []
    for j, r in enumerate(rows):
        ws = name_words(r[1])
        rw.append(ws)
        if ws:
            first[ws[0]].append(j)
    n, m = len(items), len(rows)
    pairs = []
    for i, it in enumerate(items):
        ws = name_words(it[0])
        if not ws:
            continue
        expect = i * m / max(n, 1)
        for j in first.get(ws[0], ()):
            if abs(j - expect) > 2500:
                continue
            a, b = ws, rw[j]
            if len(a) > 1 and len(b) > 1 and a[1] not in b[:5]:
                continue
            k = min(len(a), 3)
            s = sum(1 for x in a[:k] if x in b) / max(k, 1)
            if s >= 0.66:
                pairs.append((i, j, s + 0.1 * sum(1 for x in a[3:] if x in b)))
    tree = [(0.0, -1)] * (m + 1)

    def best(j):
        r = (0.0, -1)
        while j > 0:
            if tree[j][0] > r[0]:
                r = tree[j]
            j -= j & -j
        return r

    def put(j, v):
        j += 1
        while j <= m:
            if v[0] > tree[j][0]:
                tree[j] = v
            j += j & -j

    nodes, by = [], collections.defaultdict(list)
    for p in pairs:
        by[p[0]].append(p)
    for i in sorted(by):
        made = []
        for _, j, s in by[i]:
            t, prev = best(j)
            made.append((t + s, prev, i, j))
        for x in made:
            nodes.append(x)
            put(x[3], (x[0], len(nodes) - 1))
    links, end = {}, best(m)[1] if nodes else -1
    while end != -1:
        _, prev, i, j = nodes[end]
        links[i] = j
        end = prev
    report.append("%s: %d entries, %d linked to a Taqrib narrator" % (label, n, len(links)))
    return links


def main(tahdhib, kashif, rijal_db, out_db, report_path):
    rows = sqlite3.connect(rijal_db).execute("SELECT id, name FROM narrator ORDER BY id").fetchall()
    report = ["taqrib narrators: %d" % len(rows)]
    te = tahdhib_entries(paragraphs(tahdhib))
    ke = kashif_entries(paragraphs(kashif))
    tl = chain(te, rows, report, "tahdhib al-tahdhib")
    kl = chain(ke, rows, report, "al-kashif")
    if os.path.exists(out_db):
        os.remove(out_db)
    out = sqlite3.connect(out_db)
    out.executescript("""
        CREATE TABLE entry(narrator INTEGER NOT NULL, book TEXT NOT NULL, num TEXT NOT NULL, first_page TEXT NOT NULL,
                           last_page TEXT NOT NULL, text TEXT NOT NULL, PRIMARY KEY (narrator, book));
        CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
    """)
    for book, items, links in (("tahdhib", te, tl), ("kashif", ke, kl)):
        for i, j in links.items():
            _, text, p0, p1, num = items[i]
            out.execute("INSERT OR REPLACE INTO entry VALUES (?, ?, ?, ?, ?, ?)", (rows[j][0], book, num, p0, p1, text))
    for k in ("source", "commit"):
        out.execute("INSERT INTO meta VALUES (?, ?)", (k, os.environ.get("SHARH_" + k.upper(), "")))
    out.commit()
    report.append("stored: %s" % out.execute("SELECT book, COUNT(*), SUM(LENGTH(text)) FROM entry GROUP BY book").fetchall())
    out.execute("VACUUM")
    out.close()
    open(report_path, "w", encoding="utf-8").write("\n".join(report) + "\n")
    print("\n".join(report))


if __name__ == "__main__":
    main(*sys.argv[1:6])
