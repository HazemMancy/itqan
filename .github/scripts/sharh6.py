"""Builds the sharh v6 packs and the app's sharh index.

The packs sharh-v4 and sharh-v5 link a commentary to a hadith only where the commentator printed that hadith under its
number. Many hadiths had none: Ibn Hajar explains a repeated hadith once, al-Nawawi explains a chapter's narrations
together, and some commentaries skip numbers. This version adds, for those hadiths, other commentators on the same book and
commentaries on the same hadith in another collection. Which text goes with which hadith was worked out and checked outside
the build and is kept, line by line, in two tables beside this script:

  sharh6/entries.tsv.gz  pack, key, number, page range, lead and body as spans "paragraph:from:to" of the source, and the
                         first 12 hex digits of the text's SHA-256 (the build stops if a text differs)
  sharh6/rabbani.tsv.gz  the entries of al-Sa'ati's al-Fath al-Rabbani (on Musnad Ahmad) in full: key, first page, last page, text.
                         Its source isn't an OpenITI file; tools/sharh-links/rabbani*.py cut it (see the README there)
  sharh6/links.tsv.gz    hadith, slot, kind, pack, key, via (the hadith of ours the commentary belongs to, 0 if none)

usage: python3 -I sharh6.py packs SOURCES_DIR TABLES_DIR OUT_DIR   (one pack per commentary)
       python3 -I sharh6.py index TABLES_DIR OUT_FILE              (app/src/main/assets/hadith/sharh-index.bin)
"""
import collections
import gzip
import hashlib
import os
import re
import sqlite3
import struct
import sys
import unicodedata

KINDS = {"none": 0, "own": 1, "part": 2, "bab": 3, "same": 4, "ref": 5, "text": 6}
# The order of the packs in the index: never change it, only add at the end (SharhData.INDEX_PACKS in the app follows it).
PACKS = ["fath", "nawawi", "awn", "tuhfa", "sindinasai", "sindimajah", "baji", "ibnrajab",
         "irshad", "raslan", "badhl", "zurqani", "tuhfa6", "nawawi6", "suyuti", "sindimajah6", "mirqat", "fayd", "nayl", "rabbani"]
# The file each commentary goes to and where its entries start there: the small ones share one download.
FILES = {"irshad": ("irshad", 0), "raslan": ("sunan", 0), "badhl": ("sunan", 10_000_000), "tuhfa6": ("sunan", 20_000_000),
         "suyuti": ("sunan", 30_000_000), "sindimajah6": ("sunan", 40_000_000), "zurqani": ("zurqani", 0),
         "nawawi6": ("minhaj", 0), "mirqat": ("mirqat", 0), "fayd": ("fayd", 0), "nayl": ("nayl", 0), "rabbani": ("rabbani", 0)}
PAGE = r"(PageV\d+P\d+)"
FOOTNOTE = re.compile(r"\(¬\d+\)|¬\d+")
CROSS_REFERENCE = re.compile(
    r"\s*\[(?:ا?ل?حديث )?\s*[\d،, ]* ?-? ?(?:أطرافه|طرفه|طرفاه|أطراف)[^\]]*(?:\]|$)"
    r"|\s*\[(?:الحديث|انظر الحديث)[^\]]{0,40}(?:\]|$)")


def source_lines(key, path):
    """The commentator's own text. Badhl al-Majhud and Nayl al-Awtar print the explained book on top of every page, then a
    mark, then the commentary: the tops go. Fayd al-Qadir: what a modern centre added after the book's end goes."""
    t = open(path, encoding="utf-8").read()
    if key == "fayd":
        return t[:t.index("### | من شرح المركز")].split("\n")
    if key not in ("badhl", "nayl"):
        return t.split("\n")
    mark = r"^### \|+ *\[نيل الأوطار\] *$" if key == "nayl" else r"^# ===[ ]*$"
    k = t.index("#META#Header#End#")
    pg = re.split(PAGE, t[k:])
    out = [t[:k]]
    for i in range(0, len(pg), 2):
        a = pg[i]
        m = re.search(mark, a, re.M)
        if m:
            a = a[m.end():].lstrip("\n")
            prev = "".join(out[-3:]).rstrip()
            prev = re.sub(r"(?:# )?PageV\d+P\d+$", "", prev).rstrip()
            # A sentence that runs over the page goes on in the same paragraph.
            if key == "nayl":
                goes_on = re.match(r"# (?!\(|و?قوله|\d+ -)", a) and prev and \
                    not prev.splitlines()[-1].startswith("###") and prev[-1] not in ".؟!:]"
            else:
                goes_on = a.startswith("# ") and prev and prev[-1] not in ".؟!:]" and not re.match(r"# \(?\d+", a)
            a = ("\n~~" + a[2:]) if goes_on else "\n" + a
        out.append(a)
        out += pg[i + 1:i + 2]
    return re.sub(r"\n# (PageV\d+P\d+)(?=\n~~)", r" \1", "".join(out)).split("\n")


def paragraphs(key, path):
    """[heading level (0: text), text, first page, last page] for every paragraph; pages are "volume/page"."""
    out, page, cur = [], "", None
    for raw in source_lines(key, path):
        raw = raw.rstrip("\n")
        if raw.startswith(("######", "#META#")):
            continue
        m = re.match(r"^(?:# )?PageV(\d+)P(\d+)\s*$", raw)
        if m:
            if m.group(1) != "00":
                page = "%d/%d" % (int(m.group(1)), int(m.group(2)))
                if cur is not None:
                    cur[3] = page
            continue
        marks = re.findall(r"PageV(\d+)P(\d+)", raw)
        raw = re.sub(r"PageV\d+P\d+", " ", raw)
        if raw.startswith("~~"):
            if cur is not None:
                cur[1] += " " + raw[2:].strip()
        elif raw.startswith("### "):
            m = re.match(r"^### (\|+|\$+)\s*(.*)", raw)
            cur = [len(m.group(1)) if m else 1, m.group(2).strip() if m else raw[4:], page, page]
            out.append(cur)
        elif raw.startswith("# "):
            cur = [0, raw[2:].strip(), page, page]
            out.append(cur)
        elif raw.strip():
            if cur is not None:
                cur[1] += " " + raw.strip()
        for a, b in marks:
            if a != "00":
                page = "%d/%d" % (int(a), int(b))
                if cur is not None:
                    cur[3] = page
    for o in out:
        t = re.sub(r"</?span[^>]*>|\bms\d+\b|\bAUTO\b", " ", o[1])
        t = unicodedata.normalize("NFC", t).replace("\u200f", "").replace("\u200e", "")
        o[1] = re.sub(r"\s+", " ", t).strip()
    if key in ("tuhfa6", "nawawi6"):  # the edition's numbers also stand inside paragraphs
        cut = []
        for o in out:
            t = FOOTNOTE.sub("", o[1])
            for x in re.split(r"(?=(?:قوله )?\(?\[\d+\](?! ?\)?$))", t) if re.search(r"\[\d+\]", t) else [t]:
                if x.strip():
                    cut.append([o[0], x.strip(), o[2], o[3]])
        out = cut
    for o in out:
        t = CROSS_REFERENCE.sub("", FOOTNOTE.sub("", o[1])).replace(" # ", " ")
        o[1] = re.sub(r"\s+", " ", t).strip()
    return out


def text(paras, spans):
    """A stored text from its spans: a heading line starts with "## ", paragraphs are separated by one newline."""
    out = []
    for s in spans.split(",") if spans else ():
        i, a, b = (int(x) for x in s.split(":"))
        out.append(("## " if paras[i][0] else "") + paras[i][1][a:b])
    return "\n".join(out)


def read(path):
    with gzip.open(path, "rt", encoding="utf-8") as f:
        return [line.rstrip("\n").split("\t") for line in f]


def build_packs(src, tables, out_dir):
    by = collections.OrderedDict()
    for r in read(os.path.join(tables, "entries.tsv.gz")):
        by.setdefault(FILES[r[0]][0], collections.OrderedDict()).setdefault(r[0], []).append(r)
    by["rabbani"] = {"rabbani": [["rabbani", k, "", a, b, "", t.replace("\\n", "\n"), None]
                                 for k, a, b, t in read(os.path.join(tables, "rabbani.tsv.gz"))]}
    for name, parts in by.items():
        path = os.path.join(out_dir, "sharh-%s-v6.db" % name)
        if os.path.exists(path):
            os.remove(path)
        db = sqlite3.connect(path)
        db.executescript("""
            CREATE TABLE entry(hadith INTEGER PRIMARY KEY, how TEXT NOT NULL, num TEXT NOT NULL, first_page TEXT NOT NULL,
                               last_page TEXT NOT NULL, lead TEXT NOT NULL, body TEXT NOT NULL);
            CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
        """)
        for key, rows in parts.items():
            paras = paragraphs(key, os.path.join(src, key)) if key != "rabbani" else None
            offset, n = FILES[key][1], 0
            for _, k, num, first, last, lead, body, sha in rows:
                if paras:
                    lead, body = text(paras, lead), text(paras, body)
                    got = hashlib.sha256((lead + "\0" + body).encode()).hexdigest()[:12]
                    if got != sha:
                        raise SystemExit("%s %s: the text differs from the one that was checked" % (key, k))
                db.execute("INSERT INTO entry VALUES (?, ?, ?, ?, ?, ?, ?)", (offset + int(k), key, num, first, last, lead, body))
                n += len(body)
            db.execute("INSERT INTO meta VALUES (?, ?)", ("source " + key, "archive.org/details/2222Htm" if key == "rabbani" else os.environ.get("SHARH_" + key.upper(), "")))
            print("%s: %s, %d entries, %d characters" % (name, key, len(rows), n))
        db.commit()
        db.execute("VACUUM")
        db.close()
        # SQLite writes its own version into the header (bytes 96 to 99): one fixed number, so that every build gives the same bytes.
        with open(path, "r+b") as f:
            f.seek(96)
            f.write((3045000).to_bytes(4, "big"))


def build_index(tables, out):
    """Sorted rows of 14 bytes, big-endian: hadith (4), entry key (4), via (4), pack (1), kind and slot (1: kind * 8 + slot)."""
    rows = []
    for h, slot, kind, pack, key, via in read(os.path.join(tables, "links.tsv.gz")):
        rows.append((int(h), int(slot), KINDS[kind], PACKS.index(pack) if pack else 255, int(key), int(via)))
    rows.sort()
    with open(out, "wb") as f:
        f.write(b"SHX1" + struct.pack(">I", len(rows)))
        for h, slot, kind, pack, key, via in rows:
            f.write(struct.pack(">IIIBB", h, key, via, pack, kind * 8 + slot))
    print("index: %d rows, %d hadiths" % (len(rows), len({r[0] for r in rows})))


if __name__ == "__main__":
    if sys.argv[1] == "packs":
        build_packs(*sys.argv[2:5])
    else:
        build_index(*sys.argv[2:4])
