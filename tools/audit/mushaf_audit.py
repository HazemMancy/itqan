"""Final check of every Mushaf Itqan shows against the King Fahd Complex (KFGQPC) files kept in this repository
(branch "resources", folder sources/kfgqpc): letter by letter, haraka by haraka, every sign, every page and line.

Usage: mushaf_audit.py RESOURCES_DIR REPO_DIR OUT_DIR
  RESOURCES_DIR  a checkout of the "resources" branch (sources/kfgqpc, riwayat/v2, riwayat/v3)
  REPO_DIR       this repository (app/src/main/assets)
Writes OUT_DIR/MUSHAF-AUDIT.md (counts per Mushaf, with examples) and OUT_DIR/mushaf-audit.tsv (every difference).

What is compared:
1. Hafs, the Mushaf pages (mushaf/layout.txt, built from the Complex's Word file UthmanicHafs v22): the page and line
   where every aya starts and ends, and the number of words of every aya, against the Complex's Hafs developer data
   (hafsData_v18.json); and every word against the Word file itself, line by line.
2. Hafs, the written text (recitation, search, the ayah of the day, tafsir; app/src/main/assets/quran/
   quran-kfgqpc.txt): character by character against the Word file and against hafsData_v18's aya_text.
3. The seven riwayat: the text of every aya in the packs the app downloads (riwayat/v2), character by character
   against the Complex's developer data for that riwaya, and the page and line of every aya.
"""
import collections
import glob
import gzip
import json
import os
import re
import sqlite3
import sys
import unicodedata

NBSP = "\u00a0"
AYA_NUM = re.compile(r"[\s\u00a0]*[\u0660-\u0669\u06f0-\u06f9]+[\s\u00a0]*$")
RIWAYAT = [("shuba", "shouba"), ("warsh", "warsh"), ("qalun", "qaloon"), ("bazzi", "bazzi"), ("qunbul", "qumbul"),
           ("duri", "doori"), ("susi", "soosi")]


def kfgqpc(path):
    """{(sura, aya): row} from a developer-data JSON (a list of rows, or a dict holding one)."""
    raw = json.load(open(path, encoding="utf-8-sig"))
    if isinstance(raw, dict):
        raw = next(v for v in raw.values() if isinstance(v, list))
    out = {}
    for r in raw:
        s = int(r.get("sora") or r.get("sura_no") or r.get("sura"))
        a = int(r.get("aya_no") or r.get("aya"))
        out[(s, a)] = r
    return out


def aya_text(r):
    t = AYA_NUM.sub("", r["aya_text"]).replace(NBSP, " ")
    return re.sub(r"\s+", " ", t).strip()


def letters(t):
    """The letters alone (no vowels, no signs), to tell a letter difference from a sign difference."""
    return "".join(c for c in t if unicodedata.category(c) == "Lo")


def name(c):
    return "U+%04X %s" % (ord(c), unicodedata.name(c, "?"))


def char_diff(a, b):
    """Edit operations turning a into b: list of (op, char_a, char_b)."""
    n, m = len(a), len(b)
    d = [[0] * (m + 1) for _ in range(n + 1)]
    for i in range(n + 1):
        d[i][0] = i
    for j in range(m + 1):
        d[0][j] = j
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            d[i][j] = min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (a[i - 1] != b[j - 1]))
    ops, i, j = [], n, m
    while i > 0 or j > 0:
        if i > 0 and j > 0 and d[i][j] == d[i - 1][j - 1] + (a[i - 1] != b[j - 1]):
            if a[i - 1] != b[j - 1]:
                ops.append(("replace", a[i - 1], b[j - 1]))
            i, j = i - 1, j - 1
        elif i > 0 and d[i][j] == d[i - 1][j] + 1:
            ops.append(("extra", a[i - 1], ""))
            i -= 1
        else:
            ops.append(("missing", "", b[j - 1]))
            j -= 1
    return ops


def layout_places(lines):
    """From a Mushaf layout (P/S/B/T/C/E lines): {(sura, aya): [(page, line, word_or_m)]} for every word token."""
    out = collections.defaultdict(list)
    page = line = 0
    for raw in lines:
        raw = raw.rstrip("\n")
        if not raw or raw.startswith("#"):
            continue
        if raw.startswith("P"):
            page, line = int(raw[1:]), 0
            continue
        line += 1
        if raw[0] in "TC":
            for tok in raw[2:].split(" "):
                p = tok.split(":", 3)
                if len(p) == 4 and p[0].isdigit():
                    out[(int(p[0]), int(p[1]))].append((page, line, p[2], p[3]))
    return out


def main():
    res, repo, outdir = sys.argv[1:4]
    os.makedirs(outdir, exist_ok=True)
    md, tsv = [], ["mushaf\tsura\taya\tkind\tapp\tkfgqpc"]
    kf = os.path.join(res, "sources", "kfgqpc", "developer-data")
    hafs = kfgqpc(os.path.join(kf, "hafs", "hafsData_v18.json"))
    md.append("# Mushaf check against the King Fahd Complex\n")
    md.append("Source: the Complex's developer data kept in this repository (resources branch, sources/kfgqpc).\n")

    # 1. Hafs pages
    lay = layout_places(open(os.path.join(repo, "app", "src", "main", "assets", "mushaf", "layout.txt"), encoding="utf-8"))
    bad_start = bad_end = bad_words = 0
    for (s, a), r in sorted(hafs.items()):
        toks = lay.get((s, a), [])
        words = [t for t in toks if t[2] == "w"]
        if not toks:
            tsv.append("hafs-pages\t%d\t%d\tmissing\t\t" % (s, a))
            bad_start += 1
            continue
        first = words[0] if words else toks[0]
        if (first[0], first[1]) != (int(str(r["page"]).split("-")[0]), int(r["line_start"])):
            bad_start += 1
            tsv.append("hafs-pages\t%d\t%d\tstart\t%d:%d\t%s:%s" % (s, a, first[0], first[1], r["page"], r["line_start"]))
        last = words[-1] if words else toks[-1]
        if last[1] != int(r["line_end"]):
            bad_end += 1
            tsv.append("hafs-pages\t%d\t%d\tend line\t%d:%d\t%s" % (s, a, last[0], last[1], r["line_end"]))
        kwords = [w for w in aya_text(r).split(" ") if letters(w)]
        if len(words) != len(kwords):
            bad_words += 1
            tsv.append("hafs-pages\t%d\t%d\twords\t%d\t%d" % (s, a, len(words), len(kwords)))
    # Every line of the pages against the Word file, word for word.
    sys.path.insert(0, os.path.join(repo, ".github", "scripts"))
    import riwayat as rw
    word_pages = []
    rw.build("hafs", os.path.join(res, "sources", "kfgqpc"), "UthmanicHafs_V22", "UthmanicHafs v22", "hafs", None,
             layout=word_pages)
    app_pages = open(os.path.join(repo, "app", "src", "main", "assets", "mushaf", "layout.txt"), encoding="utf-8").read()
    app_lines = [l for l in app_pages.split("\n") if l]
    word_lines = [re.sub(r"^(S \d+) .*", r"\1", re.sub(r"^B .*", "B", l)) for p in word_pages for l in p.split("\n") if l]
    line_diff = sum(1 for x, y in zip(app_lines, word_lines) if x != y) + abs(len(app_lines) - len(word_lines))
    for n, (x, y) in enumerate(zip(app_lines, word_lines)):
        if x != y:
            tsv.append("hafs-lines\t\t\tline %d\t%s\t%s" % (n + 1, x, y))
    md.append("## 1. Hafs Mushaf pages (built from the Complex's Word file UthmanicHafs v22)\n")
    md.append("- ayas: %d; start page or line different from hafsData_v18: %d; end line different: %d; word count "
              "different: %d\n- lines of the 604 pages different from the Word file: %d of %d\n"
              % (len(hafs), bad_start, bad_end, bad_words, line_diff, len(word_lines)))

    # 2. Hafs written text
    tz = {}
    for line in open(os.path.join(repo, "app", "src", "main", "assets", "quran", "quran-kfgqpc.txt"), encoding="utf-8"):
        p = line.rstrip("\n").split("|", 2)
        if len(p) == 3:
            tz[(int(p[0]), int(p[1]))] = p[2].replace("~", " ")
    wf = collections.defaultdict(list)
    for p in word_pages:
        for l in p.split("\n"):
            if l[:1] in "TC":
                for tok in l[2:].split(" "):
                    q = tok.split(":", 3)
                    if q[2] == "w":
                        wf[(int(q[0]), int(q[1]))].append(q[3].replace("~", " "))
    word_same = sum(1 for k in hafs if tz.get(k) == " ".join(wf[k]))
    same = letters_diff = 0
    ops = collections.Counter()
    for k, r in sorted(hafs.items()):
        a, b = tz.get(k, ""), aya_text(r)
        if a == b:
            same += 1
            continue
        if letters(a) != letters(b):
            letters_diff += 1
        d = char_diff(a, b)
        for op, x, y in d:
            ops[(op, x, y)] += 1
        tsv.append("hafs-text\t%d\t%d\t%d edits\t%s\t%s" % (k[0], k[1], len(d), a, b))
    md.append("## 2. Hafs written text (quran-kfgqpc.txt)\n")
    md.append("- ayas identical to the Complex's Word file UthmanicHafs v22: %d of %d\n" % (word_same, len(hafs)))
    md.append("- ayas identical to hafsData_v18's aya_text: %d of %d; ayas whose letters (without signs) differ: %d"
              " (the remaining differences are between the Complex's two files)\n" % (same, len(hafs), letters_diff))
    md.append("- most frequent differences (app -> Complex):\n")
    for (op, x, y), n in ops.most_common(25):
        md.append("  - %s %s -> %s: %d" % (op, name(x) if x else "-", name(y) if y else "-", n))
    md.append("")

    # 3. Riwayat
    md.append("## 3. The seven riwayat packs\n")
    for rid, folder in RIWAYAT:
        packs = sorted(glob.glob(os.path.join(res, "riwayat", "v2", "riwayat-%s-v2.db.gz" % rid)))
        data = glob.glob(os.path.join(kf, folder, "*.json"))
        if not packs or not data:
            md.append("- %s: pack or data missing" % rid)
            continue
        ref = kfgqpc(data[0])
        db = os.path.join(outdir, "%s.db" % rid)
        open(db, "wb").write(gzip.open(packs[0]).read())
        con = sqlite3.connect(db)
        pages = con.execute("select n, layout from page order by n").fetchall()
        lines = []
        for n, lay_ in pages:
            lines.append("P%d" % n)
            lines += lay_.split("\n")
        places = layout_places(lines)
        same = diff = letters_diff = start_bad = 0
        ex = []
        for (s, a), r in sorted(ref.items()):
            toks = places.get((s, a), [])
            text = " ".join(t[3].replace("~", " ") for t in toks if t[2] == "w")
            kt = aya_text(r)
            if toks and (toks[0][0], toks[0][1]) != (int(str(r["page"]).split("-")[0]), int(r["line_start"])):
                start_bad += 1
                tsv.append("%s-pages\t%d\t%d\tstart\t%d:%d\t%s:%s" % (rid, s, a, toks[0][0], toks[0][1], r["page"], r["line_start"]))
            if text == kt:
                same += 1
                continue
            diff += 1
            if letters(text) != letters(kt):
                letters_diff += 1
            tsv.append("%s-text\t%d\t%d\tdiffers\t%s\t%s" % (rid, s, a, text, kt))
            if len(ex) < 3:
                ex.append("%d:%d" % (s, a))
        md.append("- %s (%s, pack %s): ayas %d; identical %d; different %d (letters differ in %d); aya start page or "
                  "line different %d; examples %s" % (rid, os.path.basename(data[0]), os.path.basename(packs[0]), len(ref),
                                                     same, diff, letters_diff, start_bad, ", ".join(ex)))
        con.close()
        os.remove(db)
    open(os.path.join(outdir, "MUSHAF-AUDIT.md"), "w", encoding="utf-8").write("\n".join(md) + "\n")
    open(os.path.join(outdir, "mushaf-audit.tsv"), "w", encoding="utf-8").write("\n".join(tsv) + "\n")
    print("\n".join(md))


if __name__ == "__main__":
    main()
