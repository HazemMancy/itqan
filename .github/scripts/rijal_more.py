#!/usr/bin/env python3
"""Fuller narrator entries for the narrator card, linked to the Taqrib entries of rijal-v1.db.

Usage: rijal_more.py tahdhib.md kashif.md rijal-v1.db OUT.db REPORT.txt

  Tahdhib al-Tahdhib by Ibn Hajar: al-Mizzi's entry shortened, with the scholars' sayings on each narrator, and Ibn
  Hajar's additions after "قلت". The Taqrib is Ibn Hajar's own summary of it, in the same order.
  al-Kashif by al-Dhahabi: a short entry for each narrator of the six books, with al-Dhahabi's verdict, in al-Mizzi's
  order too.
Both are cut into entries and matched to the Taqrib in the order the three books share (isnad.ordered_match): an entry
goes to a Taqrib narrator only when their names agree and both give the same book symbols (Ibn Hajar's in quotes
before the name in the Tahdhib, al-Dhahabi's after the entry in al-Kashif). Entries with no such match are counted in
the report and left out.
Each entry keeps the volume and page of the printed edition where it starts.
"""
import bisect, collections, os, re, sqlite3, sys, unicodedata

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from hadith import normalize  # noqa: E402
import isnad  # noqa: E402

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


TAHDHIB_START = re.compile(r'^(?:\d+\s*(?:ms\d+\s*)?[_–-]?\s*)?"([^"]{1,60})"\s*')
SYMWORDS = set("خ م د ت س ق ع 4 خت بخ عخ ر ي مق مد صد خد قد ف ل كد تم سي عس كن فق ص تمييز".split())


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
            syms = []
            if m:
                q = m.group(1)
                name = re.split(r"[-–]", q)[-1].strip()
                if re.search(r"[-–]", q):
                    syms = re.split(r"[-–]", q)[0].split()
                rest = t[m.end():]
            else:
                name, rest = "", t[bare.end():]
                if re.match(r"^\d+\s+_?\s*تمييز", t):
                    syms = ["تمييز"]
                ws = rest.split()
                while ws and ws[0] in SYMWORDS:  # "ت عبد الرحيم بن هارون": the symbols without quotes
                    syms.append(ws.pop(0))
                rest = " ".join(ws)
            out.append([name + " " + rest, rest, p0, p1, name, num.group(1) if num else "", syms])
        elif out and k == "p" and not re.match(r"^\d+\)", t):
            out[-1][1] += " " + t
            out[-1][3] = p1
    res = []
    for head, text, p0, p1, name, num, syms in out:
        text = (name + " " + text).strip()
        # Ibn Hajar's own additions start with "قلت": on a line of their own.
        text = re.sub(r"\s+(قلت\s*:)", r"\n\1", text)
        res.append((head, text, p0, p1, num, syms))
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
    return [(t, t, "", "", n, kashif_symbols(t)) for t, p0, p1, n in out if t]


KASHIF_SYMS = set("خ م د ت س ق ع 4 خت بخ عخ مق مد قد تم سي كن ق ف فق صد خد".split())


def kashif_symbols(t):
    """al-Dhahabi ends each entry with the symbols of the books that narrate from the narrator: "... ثقة خ م د ت س"."""
    ws = re.sub(r"[^\u0621-\u064A0-9 ]", " ", t).split()
    out = []
    while ws and ws[-1] in KASHIF_SYMS:
        out.append(ws.pop())
    return out[::-1]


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


def short(t):
    """The name at the head of an entry: before "عن"/"روى عن"/"وعنه" and before the first full stop."""
    return re.split(r"\s(?:عن|روى|وعنه)\s", t, maxsplit=1)[0]


def chain(items, rows, report, label):
    """Links items (head, text, first page, last page, num, symbols) to Taqrib rows (id, name, books): {item: row}."""
    A = [(isnad.short_name(short(it[0])), isnad.expand(it[5])) for it in items]
    B = [(isnad.short_name(r[1]), isnad.expand(r[2].split())) for r in rows]
    links, anchors = isnad.ordered_match(A, B)
    report.append("%s: %d entries, %d matched to a Taqrib narrator (%d fixed by unique names)" % (label, len(items), len(links), anchors))
    return links


def main(tahdhib, kashif, rijal_db, out_db, report_path):
    rows = sqlite3.connect(rijal_db).execute("SELECT id, name, books FROM narrator WHERE xref = 0 ORDER BY id").fetchall()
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
            _, text, p0, p1, num, _ = items[i]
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
