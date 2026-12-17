#!/usr/bin/env python3
"""Builds isnad-v9 from isnad-v8: the heading corrections of kamal_fixes.tsv and the links of isnad_restores.tsv.

    python3 -I isnad_v9.py isnad-v8.db hadith-v3.db kamal_fixes.tsv isnad_restores.tsv isnad-v9.db report.txt

Each correction must find its old words exactly once in its heading; each restored link must find its words at its place
in the hadith's text and its position free. Anything else stops the build.
"""
import os
import shutil
import sqlite3
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from isnad_remap import words  # noqa: E402


def rows(path):
    with open(path, encoding="utf-8") as f:
        return [l.rstrip("\n").split("\t") for l in f if l.strip() and not l.startswith("#")]


def main(v8, hadith, fixes, restores, out, report):
    shutil.copyfile(v8, out)
    db = sqlite3.connect(out)
    texts = sqlite3.connect(hadith)
    lines = []
    for kid, num, old, new, why in rows(fixes):
        name, n = db.execute("SELECT name, num FROM kamal WHERE id = ?", (int(kid),)).fetchone()
        assert n == int(num), (kid, n, num)
        assert name.count(old) == 1, (kid, old)
        db.execute("UPDATE kamal SET name = ? WHERE id = ?", (name.replace(old, new), int(kid)))
        lines.append(f"heading {num}: {old} -> {new} ({why})")
    for hid, pos, at, ln, kid, want, why in rows(restores):
        hid, pos, at, ln, kid = map(int, (hid, pos, at, ln, kid))
        w = words(texts.execute("SELECT text FROM hadith WHERE id = ?", (hid,)).fetchone()[0])
        assert " ".join(w[at:at + ln]) == want, (hid, w[at:at + ln], want)
        assert db.execute("SELECT COUNT(*) FROM link WHERE hadith = ? AND pos = ?", (hid, pos)).fetchone()[0] == 0
        taken = db.execute("SELECT at, len FROM link WHERE hadith = ?", (hid,)).fetchall()
        assert all(a + l <= at or at + ln <= a for a, l in taken), (hid, taken)
        assert db.execute("SELECT COUNT(*) FROM kamal WHERE id = ?", (kid,)).fetchone()[0] == 1
        db.execute("INSERT INTO link(hadith, pos, at, len, lead, kamal) VALUES (?, ?, ?, ?, 0, ?)", (hid, pos, at, ln, kid))
        lines.append(f"link hadith {hid} pos {pos}: {want} -> kamal {kid} ({why})")
    db.execute("INSERT OR REPLACE INTO meta(k, v) VALUES ('fixes', ?)",
               (f"{len(rows(fixes))} heading corrections (kamal_fixes.tsv), {len(rows(restores))} links restored (isnad_restores.tsv)",))
    db.commit()
    db.execute("VACUUM")
    db.close()
    with open(report, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print("\n".join(lines))


if __name__ == "__main__":
    main(*sys.argv[1:])
