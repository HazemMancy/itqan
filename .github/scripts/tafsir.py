"""Builds Itqan's tafsir and i'rab packs from the Tafsir Center's quran.db (CC BY 4.0).

usage: tafsir.py QURAN_DB OUT_DIR REPORT

Each pack is a small SQLite file, one per book:
    meta(key TEXT PRIMARY KEY, value TEXT)          -- id, title, author, source, licence, version
    t(k INTEGER PRIMARY KEY, g INTEGER NOT NULL, text TEXT, notes TEXT)
k = surah * 1000 + ayah for every ayah of the Quran. Some books explain several ayahs together and leave the rows of
the ayahs after the first empty (or repeat the same text): those rows get text NULL and g = the k of the row that
holds the explanation, so the app shows one explanation for the group and names the ayahs it covers.

The text is cleaned for plain display: HTML line breaks become new lines, other tags and entities go, and the
editors' notes of the printed editions, written ¬note¥ in the source, become anchors ⟦1⟧ ⟦2⟧ … in the text with the
notes in `notes`, separated by U+001F. Quran quoted in the text stays between { }, and words the Mukhtasar marks
between _ _; the app draws both.
"""
import collections, html, re, sqlite3, sys

BOOKS = [
    # id, table, surah column, ayah column, text column, Arabic title, author
    ("muyassar", "tafsir_moyassar", "sura", "aya", "tafsir", "التفسير الميسر", "مجمع الملك فهد لطباعة المصحف الشريف"),
    ("mukhtasar", "QuranTafseer", "surahNo", "ayahNo", "Mukhtasarar", "المختصر في تفسير القرآن الكريم", "مركز تفسير للدراسات القرآنية"),
    ("saadi", "tafsir_saadi", "sura", "aya", "tafsir", "تيسير الكريم الرحمن (تفسير السعدي)", "عبد الرحمن بن ناصر السعدي"),
    ("ibnkathir", "tafsir_katheer", "sura", "aya", "tafsir", "تفسير القرآن العظيم (ابن كثير)", "إسماعيل بن عمر بن كثير"),
    ("baghawi", "tafsir_baghawy", "sura", "aya", "tafsir", "معالم التنزيل (تفسير البغوي)", "الحسين بن مسعود البغوي"),
    ("tabari", "tafsir_tabary", "sura", "aya", "tafsir", "جامع البيان (تفسير الطبري)", "محمد بن جرير الطبري"),
    ("irab", "ayah_content_irab", "surahNo", "ayahNo", "irabAyah1", "إعراب القرآن (مركز تفسير)", "مركز تفسير للدراسات القرآنية"),
]
SOURCE = "Tafsir Center for Quranic Studies (https://tafsir.net), dataset tafsircenter/tafsir-mcp-data, file quran.db"
LICENCE = "CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/)"

NOTE = re.compile(r"¬(.*?)¥", re.S)

def clean(t):
    t = t.replace("\ufeff", "").replace("\r", "")
    t = re.sub(r"<\s*br\s*/?\s*>|<\s*/?\s*p\s*>", "\n", t, flags=re.I)
    t = re.sub(r"<[a-zA-Z/][^<>]{0,80}>", "", t)
    t = html.unescape(t).replace("\u00a0", " ")
    t = re.sub(r"\[as\d+\]", "", t)
    t = t.replace("**", "")
    notes = []
    def anchor(m):
        n = re.sub(r"\s+", " ", m.group(1)).strip()
        if not n:
            return ""
        notes.append(n)
        return f"⟦{len(notes)}⟧"
    t = NOTE.sub(anchor, t).replace("¬", "").replace("¥", "")
    t = "\n".join(re.sub(r"[ \t]+", " ", line).strip() for line in t.split("\n"))
    t = re.sub(r"\n{3,}", "\n\n", t).strip()
    return t, notes

def main(src, out_dir, report_path):
    db = sqlite3.connect(f"file:{src}?mode=ro", uri=True)
    rep = []
    def say(*a):
        rep.append(" ".join(str(x) for x in a))
    tables = [r[0] for r in db.execute("SELECT name FROM sqlite_master WHERE type='table' ORDER BY name")]
    say("tables:", len(tables))
    for t in tables:
        cols = [c[1] for c in db.execute(f'PRAGMA table_info("{t}")')]
        n = db.execute(f'SELECT COUNT(*) FROM "{t}"').fetchone()[0]
        say(f"  {t} rows={n} cols={cols}")
    counts = {s: n for s, n in db.execute("SELECT surahNo, ayahCount FROM surah_stats")}
    keys = [s * 1000 + a for s in range(1, 115) for a in range(1, counts[s] + 1)]
    say("ayahs:", len(keys))
    for bid, table, sc, ac, tc, title, author in BOOKS:
        rows = collections.defaultdict(list)
        for s, a, x in db.execute(f'SELECT "{sc}", "{ac}", "{tc}" FROM "{table}"'):
            rows[int(s) * 1000 + int(a)].append(x)
        multi = sum(1 for v in rows.values() if len(v) > 1)
        missing = [k for k in keys if k not in rows]
        extra = [k for k in rows if k not in set(keys)]
        out = sqlite3.connect(f"{out_dir}/{bid}.db")
        out.execute("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
        out.execute("CREATE TABLE t(k INTEGER PRIMARY KEY, g INTEGER NOT NULL, text TEXT, notes TEXT)")
        note_count = 0
        left = collections.Counter()
        empty = repeat = 0
        prev_k = prev_text = None
        chars = 0
        longest = (0, 0)
        tags = collections.Counter()
        for k in keys:
            parts = [p for p in rows.get(k, []) if p and p.strip() and p.strip() != "-"]
            text = "\n\n".join(dict.fromkeys(parts)) or None
            same_surah = prev_k is not None and prev_k // 1000 == k // 1000
            if text is None and same_surah:
                empty += 1
                out.execute("INSERT INTO t VALUES (?,?,NULL,NULL)", (k, g))
                continue
            if text is not None and text == prev_text and same_surah:
                repeat += 1
                out.execute("INSERT INTO t VALUES (?,?,NULL,NULL)", (k, g))
                continue
            g = k
            prev_k, prev_text = k, text
            notes = []
            if text:
                for m in re.findall(r"<[a-zA-Z/][^>]{0,20}>|&[a-z]+;|\[\[|\]\]|\(\(|\*\*|#|\[[a-z]+\d*\]", text):
                    tags[m[:12]] += 1
                text, notes = clean(text)
                note_count += len(notes)
                for m in re.findall(r"[<>¬¥&]|\[[a-z]+\d*\]", text):
                    left[m] += 1
            out.execute("INSERT INTO t VALUES (?,?,?,?)", (k, k, text or None, "\x1f".join(notes) or None))
            if text:
                chars += len(text)
                longest = max(longest, (len(text), k))
        for kv in (("id", bid), ("title", title), ("author", author), ("source", SOURCE), ("licence", LICENCE), ("version", "1")):
            out.execute("INSERT INTO meta VALUES (?,?)", kv)
        out.commit()
        out.execute("VACUUM")
        out.close()
        say(f"\n== {bid} ({table}.{tc}) {title}")
        say(f"  rows={sum(len(v) for v in rows.values())} ayahs={len(rows)} multi={multi} missing={len(missing)} {missing[:8]} extra={len(extra)}")
        say(f"  empty-after-first={empty} repeated={repeat} chars={chars} longest={longest}")
        say(f"  marks before cleaning: {tags.most_common(15)}")
        say(f"  notes: {note_count}; left after cleaning: {left.most_common(10)}")
        for k in (1001, 1002, 2001, 2002, 2003, 2255, 112001):
            t = out_text(f"{out_dir}/{bid}.db", k)
            say(f"  [{k}] {t[:500]!r}")
        groups = [(k, g) for k, g in sqlite3.connect(f"{out_dir}/{bid}.db").execute("SELECT k, g FROM t WHERE k != g LIMIT 6")]
        say(f"  first grouped ayahs (k, g): {groups}")
    say("\n== word i'rab samples (word_content_irab.irabMushakkal)")
    for s, a in ((1, 1), (2, 2)):
        for w, x in db.execute("SELECT r.word, i.irabMushakkal FROM word_content_rasm r LEFT JOIN word_content_irab i ON i.surahNo=r.surahNo AND i.ayahNo=r.ayahNo AND i.wordNo=r.wordNo WHERE r.surahNo=? AND r.ayahNo=? ORDER BY r.wordNo", (s, a)):
            say(f"  {s}:{a} {w}: {x!r}")
    open(report_path, "w", encoding="utf-8").write("\n".join(rep) + "\n")

def out_text(path, k):
    d = sqlite3.connect(path)
    r = d.execute("SELECT g FROM t WHERE k=?", (k,)).fetchone()
    t, n = d.execute("SELECT text, notes FROM t WHERE k=?", (r[0],)).fetchone() if r else (None, None)
    return f"(g={r[0] if r else None}) " + (t or "") + (" || NOTES: " + n[:300] if n else "")

if __name__ == "__main__":
    main(*sys.argv[1:4])
