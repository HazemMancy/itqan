#!/usr/bin/env python3
"""Builds a new isnad pack from isnad-v6.db for a corrected text pack (isnad-v8.db for hadith-v3.db).

    python3 -I isnad_remap.py isnad-v6.db hadith-v1.db hadith-v3.db isnad-v8.db report.txt

A link of isnad-v6 names a narrator by the place of the narrator's words in the hadith's text (at, len: counted as
HadithText.words counts them). Where the corrected text changed a hadith, the words before and after the correction keep
their meaning but may move, so each link is moved to the same words in the new text. Where the edition writes the same
narrator's name shorter or longer at the same place, the link is kept only when the new words fit al-Mizzi's heading for
that narrator (see renamed). Any other link whose words were changed by a correction is dropped: the name it settled is no
longer the name in the text, and an unconfirmed link is never shown. Everything else is v6, unchanged.
"""
import difflib
import shutil
import sqlite3
import os, sys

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


NAMEP = {"بن", "ابن", "ابي", "ابو", "ابا", "ام", "بنت", "و"}


def _key(w):
    """A name word for comparison: ibn and bin alike, abi/aba/abu alike."""
    if w == "ابن":
        return "بن"
    if w in ("ابي", "ابا"):
        return "ابو"
    return w


def _sub(a, b):
    """True if the words a appear in b in the same order."""
    it = iter(b)
    return all(any(x == y for y in it) for x in a)


def _short_ok(o, n):
    """True if n is o written shorter the way names are shortened: by dropping the end of the name (nisba, laqab,
    ancestors), a "bin X" pair, or the name before a kunya or a laqab; never by dropping a lone abu or the ism before a
    father's name (Umayya bin Khalid is not Khalid)."""
    keep, j = [], 0
    for i, x in enumerate(o):
        if j < len(n) and x == n[j]:
            keep.append(i)
            j += 1
    if j < len(n):
        return False
    chunks, cur = [], []
    for i in range(len(o)):
        if i in keep:
            if cur:
                chunks.append(cur)
                cur = []
        else:
            cur.append(i)
    if cur:
        chunks.append(cur)
    for c in chunks:
        first, last = c[0], c[-1]
        if last == len(o) - 1:
            continue                                   # the end of the name
        if o[first] == "بن":
            continue                                   # a "bin X" pair, or the bin before a nisba
        if first == 0 and o[last + 1] in ("ابو", "ام") and o[last] not in NAMEP:
            continue                                   # the ism before a kunya
        if first == 0 and o[first] in ("ابو", "ام"):
            continue                                   # a kunya before the ism
        if first == 0 and last + 1 == len(o) - 1 and o[last] not in NAMEP:
            continue                                   # the name before a laqab
        return False
    return True


def renamed(w1, w2, new_at, at, ln, kamal):
    """Where the corrected text writes a narrator's name shorter or longer than v1 at the same place, the span of the
    new name, else None. The words around the name must be unchanged. A shorter name keeps only words of the old one,
    dropped the way names are shortened; a longer name keeps all the old words, and the new name must be al-Mizzi's own
    heading for that narrator, up to its first comma, with words left out."""
    if at > 0 and new_at.get(at - 1) is None:
        return None
    if at + ln < len(w1) and new_at.get(at + ln) is None:
        return None
    st = new_at[at - 1] + 1 if at > 0 else 0
    en = new_at[at + ln] if at + ln < len(w1) else len(w2)
    old, new = w1[at:at + ln], w2[st:en]
    if not new or len(new) > ln + 4:
        return None
    o = [_key(x) for x in old]
    n = [_key(x) for x in new]
    if o[0].startswith("و") and n[0].startswith("و"):
        o[0], n[0] = o[0][1:], n[0][1:]
    if not [x for x in n if x not in NAMEP]:
        return None
    if len(n) < len(o) and _short_ok(o, n):
        return st, en - st
    if len(n) > len(o) and _sub(o, n) and _sub(n, [_key(x) for x in kamal]):
        return st, en - st
    return None

def main(v6, h1, h2, v7, report_path):
    a = dict(sqlite3.connect(h1).execute("SELECT id, text FROM hadith"))
    b = dict(sqlite3.connect(h2).execute("SELECT id, text FROM hadith"))
    assert a.keys() == b.keys()
    changed = [h for h in a if a[h] != b[h]]
    shutil.copyfile(v6, v7)
    db = sqlite3.connect(v7)
    moved = dropped = same = kept_renamed = 0
    relinked = {}
    names = dict(db.execute("SELECT id, name FROM kamal"))

    def kamal_words(k):
        return words(names.get(k, "").split("،")[0])
    for h in changed:
        links = db.execute("SELECT pos, at, len, kamal FROM link WHERE hadith = ?", (h,)).fetchall()
        if not links:
            continue
        w1, w2 = words(a[h]), words(b[h])
        new_at = {}
        for i, j, n in difflib.SequenceMatcher(None, w1, w2, autojunk=False).get_matching_blocks():
            for k in range(n):
                new_at[i + k] = j + k
        for pos, at, ln, km in links:
            js = [new_at.get(at + k) for k in range(ln)]
            if None in js or js != list(range(js[0], js[0] + ln)):
                span = renamed(w1, w2, new_at, at, ln, kamal_words(km))
                if span:
                    db.execute("UPDATE link SET at = ?, len = ? WHERE hadith = ? AND pos = ?", (span[0], span[1], h, pos))
                    relinked[(h, pos)] = w2[span[0]:span[0] + span[1]]
                    kept_renamed += 1
                    continue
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
            if (h, p) in relinked:
                assert w2[t:t + n] == relinked[(h, p)], (h, p)
            else:
                assert w2[t:t + n] == before[(p, k)], (h, p)
    total = db.execute("SELECT COUNT(*) FROM link").fetchone()[0]
    db.execute("INSERT OR REPLACE INTO meta VALUES('hadith', ?)", (os.path.basename(h2).rsplit(".", 1)[0],))
    db.commit()
    db.execute("VACUUM")
    db.close()
    report = [f"hadiths corrected: {len(changed)}", f"links in them kept in place: {same}", f"links moved: {moved}",
              f"links kept on a name the edition writes shorter or longer (same narrator, words checked against al-Mizzi's entry): {kept_renamed}",
              f"links dropped because their words were corrected: {dropped}", f"links in all: {total}"]
    open(report_path, "w", encoding="utf-8").write("\n".join(report) + "\n")
    print("\n".join(report))


if __name__ == "__main__":
    main(*sys.argv[1:6])
