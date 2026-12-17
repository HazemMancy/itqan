#!/usr/bin/env python3
"""Builds Itqan's narrator pack from Ibn Hajar's Taqrib al-Tahdhib (OpenITI).

Usage: rijal.py TAQRIB_FILE OUT_DB REPORT

TAQRIB_FILE is OpenITI 0852IbnHajarCasqalani.TaqribTahdhib.JK000121-ara1.completed (ed. Muhammad Awwama, Dar al-Rashid,
1406/1986), numbered as that edition.

The database:
  meta(k, v)
  narrator(id, num, section, name, text, rank, level, tabaqa, died, books, xref)
      id       place in the book (1..), num the edition's number ('' for a cross-reference)
      text     the entry as Ibn Hajar wrote it, page and manuscript marks removed
      name     the words before Ibn Hajar's verdict (or before "هو" in a cross-reference)
      rank     Ibn Hajar's verdict as he worded it ('' when none was found)
      level    a coarse grouping of that verdict computed here, for colour only:
               1 companion, 2 trustworthy, 3 truthful, 4 acceptable/unknown standing, 5 weak, 6 abandoned or accused
      tabaqa   his generation (1-12, 0 when not given), died the words on his death
      books    the book symbols at the end of the entry, space separated, as Ibn Hajar gives them
      xref     1 for a cross-reference ("X هو Y"), 0 for an entry
  narrator_fts  FTS4 (contentless) over the normalised name (see norm_name; the app must match it)
"""
import os, re, sqlite3, sys, unicodedata

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from hadith import normalize  # noqa: E402

SYMBOLS = {"خ", "خت", "بخ", "عخ", "ر", "ي", "م", "مق", "د", "مد", "صد", "خد", "قد", "ف", "ل", "كد", "ت", "تم",
           "س", "سي", "عس", "كن", "ق", "فق", "ع", "4", "تمييز"}
RANK = re.compile(
    r"(?<![\u0621-\u064a])(?:[فو](?=[\u0621-\u064a]))?((?:ال(?=صحابي))?(?:صحابية?|له صحبة|له رؤية|يقال له صحبة|مختلف في صحبته|ثقة|صدوق|لا بأس به|ليس به بأس|مقبولة?|مستورة?|"
    r"مجهولة? الحال|مجهولة?|لين الحديث|ضعيفة?|متروكة?|واهي الحديث|ساقط|متهم بالكذب|اتهم بالكذب|كذاب|كذبوه|"
    r"وضاع|يضع الحديث|إمام(?! (?:مسجد|جامع|المسجد|الجامع))|ثبت|متقن|حافظ حجة|لين|فيه لين|منكر الحديث|"
    r"وثقه|ضعفه|كذبه|تكلم فيه|تكلموا فيه|ليس بالقوي|ليس بثقة|فيه ضعف|"
    r"من كبار الصحابة|من صغار الصحابة|له ولأبيه صحبة|له ولأبيه رؤية|متفق على جلالته)(?![\u0621-\u064a]))")
ORD = [("الحادية عشرة", 11), ("الثانية عشرة", 12), ("الأولى", 1), ("الثانية", 2), ("الثالثة", 3), ("الرابعة", 4),
       ("الخامسة", 5), ("السادسة", 6), ("السابعة", 7), ("الثامنة", 8), ("التاسعة", 9), ("العاشرة", 10)]
TABAQA = re.compile(r"من (?:كبار |صغار |أواسط |أوساط )?(?:الطبقة )?(" + "|".join(o for o, _ in ORD) + ")")
DEATH = re.compile(r"(?<![\u0621-\u064a])و?((?:مات|قتل|استشهد|توفي)(?![\u0621-\u064a])(?: [^.]*)?)")
NOISE = [re.compile(r"PageV\d+P\d+"), re.compile(r"\bms\d+\b"), re.compile(r"\|+")]


def norm_name(s):
    """Must match NarratorText.normalize in the app: hadith normalisation, and ابن written بن."""
    w = normalize(s).split()
    return " ".join("بن" if t == "ابن" and i > 0 else t for i, t in enumerate(w))


def level_of(rank):
    r = rank
    if not r:
        return 0
    if re.search(r"صحاب|صحبة|رؤية", r):
        return 1
    if re.search(r"كذ|وضاع|يضع|متهم|اتهم|متروك|واهي|ساقط", r):
        return 6
    if re.search(r"ضعيف", r):
        return 5
    if re.search(r"مقبول|مستور|مجهول|لين", r):
        return 4
    if re.search(r"صدوق|لا بأس|ليس به بأس", r):
        return 3
    if re.search(r"ثقة|ثبت|متقن|إمام|حجة", r):
        return 2
    return 0


# The digital copy sometimes writes ه for the ة of an ordinal ("من الرابعه"); the ordinals are a closed list, so the
# slip is put right wherever the generation is named.
ORD_SLIP = re.compile(r"(من (?:كبار |صغار |أواسط |أوساط )?(?:الطبقة )?)(الحادية |الثانية )?(ال[\u0621-\u064a]+?|)ه(?= |$)")


def ord_fix(m):
    word = (m.group(2) or "") + m.group(3) + "ة"
    if word.endswith("عشرة") or word in dict(ORD):
        return m.group(1) + word
    return m.group(0)


# The edition writes a word-final hamza on a dotless ya (يخطىء، المقرىء، هانىء); modern
# spelling, and what a reader types, is ئ. شىء and سىء keep the hamza on the line (شيء، سيء).
OLD_HAMZA = re.compile(r"(?<![\u0621-\u064a])([\u0621-\u064a]*)ىء(?![\u0621-\u064a])")


def hamza_fix(m):
    return m.group(0) if m.group(1) in ("ش", "س", "بش", "لش", "وش", "فش") else m.group(1) + "ئ"


def clean(s):
    for r in NOISE:
        s = r.sub(" ", s)
    s = unicodedata.normalize("NFC", s)
    s = re.sub(r"\s+", " ", s).strip()
    s = OLD_HAMZA.sub(hamza_fix, s)
    s = re.sub(r"(من (?:كبار |صغار |أواسط |أوساط )?(?:الطبقة )?(?:الحادية|الثانية)) عشره(?= |$)", r"\1 عشرة", s)
    s = ORD_SLIP.sub(ord_fix, s)
    return re.sub(r" ([،,:؛.])", r"\1", s)


def parse(path):
    body = open(path, encoding="utf-8-sig").read().split("#META#Header#End#", 1)[1].splitlines()
    entries = []  # [num or '', section, text, xref]
    section = ""
    cur = None
    for raw in body:
        if raw.startswith("### $$$"):
            cur = ["", section, raw[7:], 1]
            entries.append(cur)
        elif raw.startswith("### $ "):
            m = re.match(r"### \$ (\d+) ", raw)
            if m:
                cur = [m.group(1), section, raw[m.end():], 0]
                entries.append(cur)
            else:
                cur = None
        elif raw.startswith("### |"):
            t = clean(re.sub(r"^### \|+\s*\d*", "", raw)).strip(" ()")
            if t:
                section = t
            cur = None
        elif raw.startswith("~~") and cur is not None:
            cur[2] += " " + raw[2:]
        elif raw.startswith("#"):
            cur = None
    return entries


def fields(text, xref):
    words = text.split()
    books = []
    while words and words[-1].strip(".") in SYMBOLS:
        books.insert(0, words.pop().strip("."))
    core = " ".join(words)
    if xref:
        name = core.split(" هو ", 1)[0] if " هو " in core else core
        return name.strip(" ."), "", 0, 0, "", books
    m = RANK.search(core, 1)  # from the second letter: an entry opens with the name ("مستور بن عباد")
    rank = ""
    name = core
    if m:
        name = core[:m.start()]
        tail = core[m.start(1):]
        # The verdict runs on to his generation ("من الثالثة") or to the words on his death, whichever comes first,
        # and is never shortened, so nothing Ibn Hajar wrote in it is cut.
        stops = [x.start() for x in (TABAQA.search(tail), DEATH.search(tail)) if x and x.start() > 0]
        rank = tail[:min(stops)] if stops else tail
        rank = rank.strip(" ،,.")
    else:
        t = TABAQA.search(core)
        d = DEATH.search(core)
        cut = min([x for x in (t.start() if t else -1, d.start() if d else -1) if x >= 0], default=-1)
        if cut > 0:
            name = core[:cut]
    name = name.strip(" ،,.")
    tab = 0
    t = TABAQA.search(core)
    if t:
        tab = dict(ORD)[t.group(1)]
    died = ""
    d = DEATH.search(core)
    if d:
        died = d.group(1).strip(" ،,.")
    return name, rank, level_of(rank), tab, died, books


def load_fixes():
    """rijal_fixes.tsv: corrections to the text of single entries, each with its evidence. Every one must apply."""
    fixes = {}
    for line in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "rijal_fixes.tsv"), encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        num, wrong, right, _ = line.rstrip("\n").split("\t")
        fixes.setdefault(num, []).append((wrong, right))
    return fixes


def main(src, out_db, report_path):
    entries = parse(src)
    fixes = load_fixes()
    n_fixes = sum(map(len, fixes.values()))
    if os.path.exists(out_db):
        os.remove(out_db)
    db = sqlite3.connect(out_db)
    db.executescript("""
        PRAGMA page_size=4096;
        CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT);
        CREATE TABLE narrator(id INTEGER PRIMARY KEY, num TEXT, section TEXT, name TEXT, text TEXT, rank TEXT,
                              level INTEGER, tabaqa INTEGER, died TEXT, books TEXT, xref INTEGER);
        CREATE VIRTUAL TABLE narrator_fts USING fts4(content="", name);
    """)
    stats = {"entries": 0, "xrefs": 0, "no_rank": 0, "no_tabaqa": 0, "no_books": 0}
    for i, (num, section, raw, xref) in enumerate(entries, start=1):
        text = clean(raw)
        for wrong, right in fixes.pop(num, []) if not xref else []:
            if text.count(wrong) != 1:
                sys.exit(f"fix for {num} does not apply: {wrong}")
            text = text.replace(wrong, right)
        name, rank, level, tab, died, books = fields(text, xref)
        db.execute("INSERT INTO narrator VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                   (i, num, section, name, text, rank, level, tab, died, " ".join(books), xref))
        db.execute("INSERT INTO narrator_fts(docid, name) VALUES(?,?)", (i, norm_name(name)))
        if xref:
            stats["xrefs"] += 1
        else:
            stats["entries"] += 1
            stats["no_rank"] += not rank
            stats["no_tabaqa"] += not tab
            stats["no_books"] += not books
    if fixes:
        sys.exit(f"fixes left unapplied: {sorted(fixes)}")
    db.executemany("INSERT INTO meta VALUES(?,?)", [
        ("schema", "1"),
        ("source", "OpenITI 0852IbnHajarCasqalani.TaqribTahdhib.JK000121-ara1, CC BY-NC-SA 4.0"),
        ("edition", "Muhammad Awwama, Dar al-Rashid, Syria, 1406/1986"),
        ("commit", os.environ.get("OPENITI_COMMIT", "")),
        ("entries", str(stats["entries"])),
        ("fixes", f"{n_fixes} corrections from rijal_fixes.tsv, each checked against Tahdhib al-Kamal or other printed copies"),
    ])
    db.execute("INSERT INTO narrator_fts(narrator_fts) VALUES('optimize')")
    db.commit()
    db.execute("VACUUM")
    db.close()
    report = [f"{k}: {v}" for k, v in stats.items()] + [f"bytes: {os.path.getsize(out_db)}"]
    open(report_path, "w", encoding="utf-8").write("\n".join(report) + "\n")
    print("\n".join(report))


if __name__ == "__main__":
    main(*sys.argv[1:4])
