#!/usr/bin/env python3
"""Builds isnad-v7.db from isnad-v6.db for the corrected texts of hadith-v2.

    python3 -I isnad_remap.py isnad-v6.db hadith-v1.db hadith-v2.db isnad-v7.db report.txt

A link of isnad-v6 names a narrator by the place of his words in the hadith's text (at, len: counted as HadithText.words
counts them). Where hadith-v2 corrected a text, the words before and after the correction keep their meaning but may move,
so each link is moved to the same words in the new text. A link whose words were changed by a correction is dropped: the
name it settled is no longer the name in the text, and an unconfirmed link is never shown. Everything else is v6, unchanged.
"""
import difflib
import shutil
import sqlite3
import sys

MARKS = set(range(0x0610, 0x061B)) | set(range(0x064B, 0x0660)) | {0x0670, 0x0640} | set(range(0x06D6, 0x06EE))
FOLD = {"آ": "ا", "أ": "ا", "إ": "ا", "ٱ": "ا", "ى": "ي", "ة": "ه", "ؤ": "و", "ئ": "ي"}


def words(text):
    """The words of a text as HadithText.words reads them: runs of letters and digits, tashkeel inside a word kept."""
    out, cur = [], []
    for c in text:
        if ord(c) in MARKS:
            continue
        f = FOLD.get(c, c)
        if "\u0621" <= f <= "\u064a" or "0" <= f <= "9":
            cur.append(f)
        elif cur:
            out.append("".join(cur))
            cur = []
    if cur:
        out.append("".join(cur))
    return out


def main(v6, h1, h2, v7, report_path):
    a = dict(sqlite3.connect(h1).execute("SELECT id, text FROM hadith"))
    b = dict(sqlite3.connect(h2).execute("SELECT id, text FROM hadith"))
    assert a.keys() == b.keys()
    changed = [h for h in a if a[h] != b[h]]
    shutil.copyfile(v6, v7)
    db = sqlite3.connect(v7)
    moved = dropped = same = 0
    for h in changed:
        links = db.execute("SELECT pos, at, len FROM link WHERE hadith = ?", (h,)).fetchall()
        if not links:
            continue
        w1, w2 = words(a[h]), words(b[h])
        new_at = {}
        for i, j, n in difflib.SequenceMatcher(None, w1, w2, autojunk=False).get_matching_blocks():
            for k in range(n):
                new_at[i + k] = j + k
        for pos, at, ln in links:
            js = [new_at.get(at + k) for k in range(ln)]
            if None in js or js != list(range(js[0], js[0] + ln)):
                db.execute("DELETE FROM link WHERE hadith = ? AND pos = ?", (h, pos))
                dropped += 1
            elif js[0] != at:
                db.execute("UPDATE link SET at = ? WHERE hadith = ? AND pos = ?", (js[0], h, pos))
                moved += 1
            else:
                same += 1
    # every link left must still name the same words it named in v6
    old = sqlite3.connect(v6)
    for h in changed:
        w1, w2 = words(a[h]), words(b[h])
        before = {(p, k): w1[t:t + n] for p, t, n, k in old.execute("SELECT pos, at, len, kamal FROM link WHERE hadith = ?", (h,))}
        for p, t, n, k in db.execute("SELECT pos, at, len, kamal FROM link WHERE hadith = ?", (h,)):
            assert w2[t:t + n] == before[(p, k)], (h, p)
    total = db.execute("SELECT COUNT(*) FROM link").fetchone()[0]
    db.execute("INSERT OR REPLACE INTO meta VALUES('hadith', 'hadith-v2')")
    db.commit()
    db.execute("VACUUM")
    db.close()
    report = [f"hadiths corrected: {len(changed)}", f"links in them kept in place: {same}", f"links moved: {moved}",
              f"links dropped because their words were corrected: {dropped}", f"links in all: {total}"]
    open(report_path, "w", encoding="utf-8").write("\n".join(report) + "\n")
    print("\n".join(report))


if __name__ == "__main__":
    main(*sys.argv[1:6])
