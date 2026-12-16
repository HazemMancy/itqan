#!/usr/bin/env python3
"""Build the app's three matn files (assets/mutun/*.tsv) from the sources kept on the resources branch (mutun/v1/).

  python3 mutun.py SRC_DIR OUT_DIR

Sources, copied whole into our repo (resources branch, mutun/v1/):
  shatibiyya_suwaid.json   ash-Shatibiyya, Dr. Ayman Suwaid's edition, as transcribed in jashan190/hifz-al-mutun- (Apache-2.0)
  durra_reviewed.txt       al-Durra al-Mudiyya, Shamela text checked bayt by bayt against the al-Zu'bi print
  taiba_reviewed.txt       Tayyibat al-Nashr, Shamela text checked bayt by bayt against the al-Zu'bi print
  durra_notes_ar.txt, taiba_notes_ar.txt   the print's footnotes, shown under their bayt

Output lines (tab separated, no tab inside a field):
  #	key	value                         header (source and its sha256)
  H	heading                              a heading (Shatibiyya only; Durra and Tayyiba texts carry none)
  B	n	sadr	ajuz	open	note        a bayt; sadr/ajuz keep {q}..{/q} (blue) and {r}..{/r} (red);
                                         open = 1 when the transcriber left a spot unsettled; note = footnote text
The build refuses anything unexpected (a missing bayt, a stray tag, a tab) rather than guessing.
"""
import hashlib, json, os, re, sys, unicodedata

TAG = re.compile(r"\{/?[qr]\}")


def sha(path):
    return hashlib.sha256(open(path, "rb").read()).hexdigest()


def clean(s, where):
    s = unicodedata.normalize("NFC", s)
    if "\t" in s or "\n" in s or "<GAP>" in s:
        sys.exit(f"{where}: tab, newline or gap in text")
    rest = TAG.sub("", s)
    if "{" in rest or "}" in rest:
        sys.exit(f"{where}: unknown tag: {s}")
    # tags must pair and not nest
    depth = None
    for t in re.findall(r"\{(/?)([qr])\}", s):
        if t[0] == "":
            if depth is not None: sys.exit(f"{where}: nested tag")
            depth = t[1]
        else:
            if depth != t[1]: sys.exit(f"{where}: unpaired tag")
            depth = None
    if depth is not None: sys.exit(f"{where}: open tag")
    return s.strip()


def notes(path):
    out = {}
    if not os.path.exists(path):
        return out
    for line in open(path, encoding="utf-8"):
        line = line.rstrip("\n")
        if not line.strip():
            continue
        k, v = line.split("\t", 1)
        a, _, b = k.partition("-")
        first, last = int(a), int(b or a)
        for n in range(first, last + 1):
            out[n] = (out.get(n, "") + " " + v).strip() if n in out else v.strip()
    return out


def shatibiyya(src, out):
    path = os.path.join(src, "shatibiyya_suwaid.json")
    d = json.load(open(path, encoding="utf-8"))
    rows = [f"#\tsource\tshatibiyya_suwaid.json\n", f"#\tsha256\t{sha(path)}\n"]
    n_expected, opened = 1, 0
    for p in d["pages"]:
        for it in p["items"]:
            if it["type"] == "heading":
                rows.append("H\t" + clean(re.sub(r"\{fn:[^}]*\}", "", it["markup"]), "heading") + "\n")
                continue
            n = it["n"]
            if n != n_expected:
                sys.exit(f"shatibiyya: bayt {n_expected} missing (found {n})")
            n_expected += 1
            half = [clean(re.sub(r"\{fn:[^}]*\}", "", it[h]["markup"]), f"shatibiyya {n} {h}") for h in ("sadr", "ajuz")]
            op = "1" if it.get("review_notes") else "0"
            opened += op == "1"
            rows.append(f"B\t{n}\t{half[0]}\t{half[1]}\t{op}\t\n")
    if n_expected - 1 != d["meta"]["bayt_count"]:
        sys.exit("shatibiyya: bayt count")
    open(os.path.join(out, "shatibiyya.tsv"), "w", encoding="utf-8").writelines(rows)
    print("shatibiyya", n_expected - 1, "bayts, open", opened)


def plain(src, out, name, count):
    path = os.path.join(src, f"{name}_reviewed.txt")
    npath = os.path.join(src, f"{name}_notes_ar.txt")
    ns = notes(npath)
    rows = [f"#\tsource\t{name}_reviewed.txt\n", f"#\tsha256\t{sha(path)}\n"]
    if os.path.exists(npath):
        rows.append(f"#\tnotes\t{name}_notes_ar.txt {sha(npath)}\n")
    n_expected = 1
    for line in open(path, encoding="utf-8"):
        line = line.rstrip("\n")
        if not line.strip():
            continue
        k, text = line.split("\t", 1)
        n = int(k)
        if n != n_expected:
            sys.exit(f"{name}: bayt {n_expected} missing (found {n})")
        n_expected += 1
        parts = text.split(" ... ")
        if len(parts) != 2:
            sys.exit(f"{name} {n}: not one sadr and one ajuz")
        sadr, ajuz = (clean(x, f"{name} {n}") for x in parts)
        # a word split across the halves: the print joins it with a kashida, as the Shatibiyya file does
        if ajuz.startswith("-"):
            ajuz = "ـ" + ajuz[1:]
        if "-" in sadr + ajuz:
            sys.exit(f"{name} {n}: stray dash")
        if "{" in sadr + ajuz:
            sys.exit(f"{name} {n}: brace")
        note = ns.pop(n, "")
        if "\t" in note:
            sys.exit(f"{name} {n}: tab in note")
        rows.append(f"B\t{n}\t{sadr}\t{ajuz}\t0\t{note}\n")
    if n_expected - 1 != count:
        sys.exit(f"{name}: {n_expected - 1} bayts, expected {count}")
    if ns:
        sys.exit(f"{name}: notes for missing bayts {sorted(ns)}")
    open(os.path.join(out, f"{name}.tsv"), "w", encoding="utf-8").writelines(rows)
    print(name, count, "bayts")


if __name__ == "__main__":
    src, out = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    shatibiyya(src, out)
    plain(src, out, "durra", 241)
    plain(src, out, "taiba", 1015)
