#!/usr/bin/env python3
"""Builds Itqan's hadith database from the public-domain Hadith API data (github.com/fawazahmed0/hadith-api).

Usage: hadith.py SRC_DIR SECTIONS_TSV OUT_DB REPORT

SRC_DIR holds info.json and editions/ara-<book>.json from the source repository, at a pinned commit.
SECTIONS_TSV gives each book section its Arabic title (book, section key, Arabic title, English title).

The database:
  meta(k, v)                     source, commit, licence, counts, schema
  book(id, key, name_ar, name_en, count)
  section(book, num, name_ar, name_en, first, last, count)   first/last are hadith ids
  hadith(id, book, section, num, arabic_num, text, grades)   text keeps its tashkeel; grades is JSON or NULL
  hadith_fts  FTS4 (contentless) over the normalised text: no tashkeel, one form of alef, ya, ta marbuta, hamza seats
  similar(a, b, score)           texts in other books that share long runs of the same wording (computed, see below)

The app applies the same normalisation (HadithText.normalize) to a search before it queries hadith_fts.
"""
import collections, json, math, os, re, sqlite3, sys, unicodedata

BOOKS = [  # key, Arabic name, English name
    ("bukhari", "صحيح البخاري", "Sahih al-Bukhari"),
    ("muslim", "صحيح مسلم", "Sahih Muslim"),
    ("abudawud", "سنن أبي داود", "Sunan Abi Dawud"),
    ("tirmidhi", "جامع الترمذي", "Jami' at-Tirmidhi"),
    ("nasai", "سنن النسائي", "Sunan an-Nasa'i"),
    ("ibnmajah", "سنن ابن ماجه", "Sunan Ibn Majah"),
    ("malik", "موطأ مالك", "Muwatta Malik"),
    ("nawawi", "الأربعون النووية", "An-Nawawi's Forty"),
    ("qudsi", "الأربعون القدسية", "Forty Hadith Qudsi"),
    ("dehlawi", "الأربعون للدهلوي", "Shah Waliullah's Forty"),
]

DIACRITICS = re.compile("[ؐ-ًؚ-ٰٟۖ-ۭـ]")


def normalize(s):
    """Must match HadithText.normalize in the app."""
    s = DIACRITICS.sub("", unicodedata.normalize("NFC", s))
    s = re.sub("[آأإٱ]", "ا", s)
    s = s.replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي")
    s = re.sub("[^ء-ي0-9]+", " ", s)
    return " ".join(s.split())


def clean(text):
    t = unicodedata.normalize("NFC", text).replace("‏", "").replace("‎", "")
    t = re.sub(r"[ \t]+", " ", t)
    t = re.sub(r" ([،,:؛.])", r"\1", t)  # "الزُّبَيْرِ ، قَالَ" -> "الزُّبَيْرِ، قَالَ"
    return t.strip()


def main(src, sections_tsv, out_db, report_path):
    info = json.load(open(os.path.join(src, "info.json"), encoding="utf-8"))
    titles = {}
    for line in open(sections_tsv, encoding="utf-8"):
        b, k, ar, en = line.rstrip("\n").split("\t")
        titles[(b, k)] = (ar, en)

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
    report = []
    norms = {}
    book_of = {}
    hid = 0
    for bi, (key, ar, en) in enumerate(BOOKS, start=1):
        ed = json.load(open(os.path.join(src, "editions", f"ara-{key}.json"), encoding="utf-8"))
        meta = info[key]["metadata"]
        grades = {str(h["hadithnumber"]): h.get("grades") or [] for h in info[key]["hadiths"]}
        secs = sorted([k for k, v in meta["sections"].items() if v], key=float)
        ranges = []
        for k in secs:
            d = meta["section_details"][k]
            ranges.append((float(d["hadithnumber_first"]), float(d["hadithnumber_last"]), int(float(k))))

        def section_of(h):
            ref = h.get("reference") or {}
            if ref.get("book"):
                return int(ref["book"])
            n = float(h["hadithnumber"])
            for a, b, s in ranges:
                if a <= n <= b:
                    return s
            before = [r for r in ranges if r[0] <= n]  # a number between two sections' ranges joins the earlier one
            return max(before)[2] if before else None

        rows = []
        empty = 0
        orphan = 0
        for h in ed["hadiths"]:
            text = clean(h["text"])
            if len(text) < 5:
                empty += 1
                continue
            s = section_of(h)
            if s is None:
                orphan += 1
                s = ranges[0][2] if ranges else 1
            num = h["hadithnumber"]
            num = str(int(num)) if float(num).is_integer() else str(num)
            an = h.get("arabicnumber")
            an = "" if an in (None, "") else (str(int(an)) if float(an).is_integer() else str(an))
            g = grades.get(str(h["hadithnumber"])) or []
            g = json.dumps([[x["name"], x["grade"]] for x in g], ensure_ascii=False) if g else None
            rows.append((float(h["hadithnumber"]), s, num, an, text, g))
        rows.sort(key=lambda r: r[0])
        first_id = hid + 1
        sec_ids = collections.defaultdict(list)
        for _, s, num, an, text, g in rows:
            hid += 1
            db.execute("INSERT INTO hadith VALUES(?,?,?,?,?,?,?)", (hid, bi, s, num, an, text, g))
            n = normalize(text)
            db.execute("INSERT INTO hadith_fts(docid, norm) VALUES(?,?)", (hid, n))
            norms[hid] = n.split()
            book_of[hid] = bi
            sec_ids[s].append(hid)
        db.execute("INSERT INTO book VALUES(?,?,?,?,?)", (bi, key, ar, en, len(rows)))
        missing_titles = []
        for k in secs:
            s = int(float(k))
            t = titles.get((key, k))
            if not t:
                missing_titles.append(k)
                t = ("", meta["sections"][k])
            ids = sec_ids.get(s, [])
            db.execute("INSERT INTO section VALUES(?,?,?,?,?,?,?)",
                       (bi, s, t[0], t[1], ids[0] if ids else None, ids[-1] if ids else None, len(ids)))
        if missing_titles:
            sys.exit(f"{key}: no Arabic title for sections {missing_titles}")
        report.append(f"{key}: {len(rows)} hadiths (ids {first_id}-{hid}), {len(secs)} sections, "
                      f"{empty} numbers with no text in the source, {orphan} with no section")

    # Similar wording in other books. Long chains of narrators repeat across thousands of hadiths, so a 5-word
    # run counts only if it appears in at most 12 hadiths; two hadiths are linked when they share at least 3 such
    # runs and those cover at least 30% of the shorter one's rare runs (its wording outside the common chains). This finds the same saying with different chains; it is
    # a computed hint, not a scholar's takhrij, and the app says so.
    K = int(os.environ.get("SIM_K", "4"))
    DF_MAX = int(os.environ.get("SIM_DF", "40"))
    SALLA = "صلي الله عليه وسلم".split()

    def matn(w):
        # The saying usually starts after the first "صلى الله عليه وسلم"; the chain of narrators comes before it.
        for j in range(len(w) - 3):
            if w[j:j + 4] == SALLA:
                rest = w[j + 4:]
                return rest if len(rest) >= 6 else []
        return []  # no clear start of the saying: better no link than a link made by the chain of narrators

    df = collections.Counter()
    shingles = {}
    for i, w in norms.items():
        w = matn(w)
        sh = {" ".join(w[j:j + K]) for j in range(len(w) - K + 1)}
        shingles[i] = sh
        df.update(sh)
    index = collections.defaultdict(list)
    for i, sh in shingles.items():
        for s in sh:
            if df[s] <= DF_MAX:
                index[s].append(i)
    links = 0
    rare_n = {i: sum(1 for s in sh if df[s] <= DF_MAX) for i, sh in shingles.items()}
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
            if cover < float(os.environ.get("SIM_COVER", "0.25")):
                continue
            b = book_of[j]
            score = int(round(min(1.0, cover) * 100))
            if b not in best or score > best[b][1]:
                best[b] = (j, score)
        for j, score in best.values():
            db.execute("INSERT INTO similar VALUES(?,?,?)", (i, j, score))
            links += 1
    db.execute("CREATE INDEX similar_a ON similar(a)")
    with_links = db.execute("SELECT COUNT(DISTINCT a) FROM similar").fetchone()[0]
    report.append(f"similar: {links} links, {with_links} hadiths with at least one")

    db.executemany("INSERT INTO meta VALUES(?,?)", [
        ("schema", "1"),
        ("source", "https://github.com/fawazahmed0/hadith-api"),
        ("commit", os.environ.get("HADITH_COMMIT", "")),
        ("licence", "The Unlicense (public domain dedication)"),
        ("hadiths", str(hid)),
    ])
    db.execute("INSERT INTO hadith_fts(hadith_fts) VALUES('optimize')")
    db.commit()
    db.execute("VACUUM")
    db.close()
    report.append(f"total: {hid} hadiths, {os.path.getsize(out_db)} bytes")
    open(report_path, "w", encoding="utf-8").write("\n".join(report) + "\n")
    print("\n".join(report))


if __name__ == "__main__":
    main(*sys.argv[1:5])
