#!/usr/bin/env python3
"""Builds hadith-v2.db from hadith-v1.db: the same books, sections, numbers and gradings, with the hadith texts corrected.

    python3 -I hadith_fix.py hadith-v1.db hadith_fixes.tsv hadith-v2.db report.txt

1. hadith_fixes.tsv lists each correction as: id, start, end, the v1 text at [start, end), the new text, class, evidence.
   A row is applied only if v1 holds exactly that text there; otherwise the build stops. How the rows were chosen is
   written at the top of the file: the printed edition named for each book in hadith_editions.tsv is the authority for
   the words, read in two OpenITI copies, and a change is listed only when the copies agree and an independent copy
   (or, for the rest, the other copies and the book's commentary) agrees with them. Changes to narrators' names are
   checked in the narrator books. Words the edition adds are written as the edition prints them, without vowels.
2. Rows of class comma-in-name remove a comma that v1 puts inside a name ("سُلَيْمَانُ بْنُ، بِلاَلٍ عَنْ"). They were
   chosen after عبد, بن, ابن and بنت, and after أبي, أبو, أبا, أم and ذي only when Tahdhib al-Kamal has that kunya at least
   three times; never before a word that starts a new clause (عن, حدثنا, قال...), so "حَدَّثَنِي أَبِي، عَنْ" keeps its comma.
3. The search index is rebuilt from the corrected texts with the same normalisation as hadith.py.
"""
import collections
import os
import re
import shutil
import sqlite3
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from hadith import normalize  # noqa: E402


def main(v1, fixes, v2, report_path):
    rows = collections.defaultdict(list)
    for line in open(fixes, encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        hid, s, e, old, new, cls, ev = line.rstrip("\n").split("\t")
        rows[int(hid)].append((int(s), int(e), old, new, cls))
    shutil.copyfile(v1, v2)
    db = sqlite3.connect(v2)
    texts = dict(db.execute("SELECT id, text FROM hadith"))
    report, kinds = [], collections.Counter()
    for hid, rs in rows.items():
        t = texts[hid]
        for s, e, old, new, cls in sorted(rs, key=lambda r: (r[0], r[1]), reverse=True):
            if t[s:e] != old:
                raise SystemExit(f"hadith {hid}: expected {old!r} at {s}-{e}, found {t[s:e]!r}")
            if s == e:  # insertion after a word
                t = t[:s] + " " + new + t[s:]
            elif not new:  # deletion with the space before it
                cut = s - 1 if s > 0 and t[s - 1] == " " else s
                t = t[:cut] + t[e:]
            else:
                t = t[:s] + new + t[e:]
            kinds[cls] += 1
        texts[hid] = re.sub(" {2,}", " ", t).strip()
    changed = set(rows)
    left = [h for h, t in texts.items() if "\ufffd" in t]
    if left:
        raise SystemExit(f"replacement characters left in {len(left)} hadiths: {left[:10]}")
    for hid in sorted(changed):
        db.execute("UPDATE hadith SET text=? WHERE id=?", (texts[hid], hid))
    db.execute("DROP TABLE hadith_fts")
    db.execute("CREATE VIRTUAL TABLE hadith_fts USING fts4(content=\"\", norm)")
    for hid, t in sorted(texts.items()):
        db.execute("INSERT INTO hadith_fts(docid, norm) VALUES(?,?)", (hid, normalize(t)))
    db.execute("INSERT INTO hadith_fts(hadith_fts) VALUES('optimize')")
    db.execute("INSERT OR REPLACE INTO meta VALUES('schema', '1')")
    db.execute("INSERT OR REPLACE INTO meta VALUES('fixes', ?)", (str(sum(kinds.values())),))
    db.execute("INSERT OR REPLACE INTO meta VALUES('based_on', 'hadith-v1')")
    db.commit()
    db.execute("VACUUM")
    db.close()
    report.append(f"corrections applied: {sum(kinds.values())} in {len(rows)} hadiths")
    for k, v in sorted(kinds.items()):
        report.append(f"  {k}: {v}")
    report.append(f"hadiths changed: {len(changed)}")
    report.append(f"size: {os.path.getsize(v2)} bytes")
    open(report_path, "w", encoding="utf-8").write("\n".join(report) + "\n")
    print("\n".join(report))


if __name__ == "__main__":
    main(*sys.argv[1:5])
