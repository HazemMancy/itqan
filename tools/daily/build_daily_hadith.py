"""Builds app/src/main/assets/hadith/daily.tsv: the hadiths that the Home screen can show as the hadith of the day.

Only Sahih al-Bukhari and Sahih Muslim (the first hadith pack, hadith-v3), whose letters were compared with two copies
of the printed edition of each book. A hadith is left out when:
  - it is in assets/hadith/unsettled.tsv (a place where our text and the print differ and is not settled yet);
  - it is long (more than MAX_CHARS characters with its tashkeel), so the card stays readable;
  - it does not quote the Prophet (no "صلى الله عليه وسلم" and no quoted words);
  - it points to another text instead of giving its own wording ("مثله", "نحوه", "بهذا الإسناد", ...);
  - it is not a full chain ending in the Prophet's own words: it must open with "حدثنا", "وحدثنا", "أخبرنا" or
    "وأخبرنا", have one quotation only, opened by "قال" or "يقول", and end with that quotation (no note after it).

Usage: python3 tools/daily/build_daily_hadith.py path/to/hadith-v3.db
The database's SHA-256 must be HadithData.DB_SHA256.
"""
import hashlib
import re
import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app/src/main/assets/hadith"
DB_SHA256 = "baf8bde93ca02b0384fae9b1172d50821e37a9e915a84f9a07e4793f4454d2a1"
BOOKS = (1, 2)  # bukhari, muslim
MAX_CHARS = 420
MARKS = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]")
POINTERS = ("مثله", "بمثله", "مثل حديث", "نحوه", "بنحوه", "نحو حديث", "بهذا الاسناد", "بهذا الإسناد", "بمعناه",
            "بمعنى حديث", "بهذا الحديث", "فذكر الحديث", "فذكر نحو", "وساق الحديث", "الحديث بطوله")


def plain(t: str) -> str:
    return MARKS.sub("", t).replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")


def main(db_path: str) -> None:
    sha = hashlib.sha256(Path(db_path).read_bytes()).hexdigest()
    if sha != DB_SHA256:
        sys.exit(f"hadith-v3.db sha256 {sha} is not HadithData.DB_SHA256")
    unsettled = {
        int(line.split("\t")[0])
        for line in (ASSETS / "unsettled.tsv").read_text(encoding="utf-8").splitlines()
        if line.strip() and not line.startswith("#")
    }
    db = sqlite3.connect(db_path)
    keep = []
    for book in BOOKS:
        for hid, num, text in db.execute("SELECT id, num, text FROM hadith WHERE book = ? ORDER BY id", (book,)):
            if hid in unsettled or len(text) > MAX_CHARS:
                continue
            p = plain(text)
            if "صلى الله عليه وسلم" not in p or p.count('"') < 2:
                continue
            if any(plain(w) in p for w in POINTERS):
                continue
            if not re.match(r"(و?حدثنا|و?اخبرنا) ", p) or p.count('"') != 2:
                continue
            if not re.search(r'(قال|يقول) "', p) or not re.search(r'"\.?$', p.strip()):
                continue
            keep.append((hid, book, num))
    lines = ["# Hadiths the Home screen may show as the hadith of the day (tools/daily/build_daily_hadith.py).",
             "# hadith id in hadith-v3\tbook\tnumber"]
    lines += [f"{h}\t{b}\t{n}" for h, b, n in keep]
    (ASSETS / "daily.tsv").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"{len(keep)} hadiths (bukhari {sum(1 for k in keep if k[1] == 1)}, muslim {sum(1 for k in keep if k[1] == 2)})")


if __name__ == "__main__":
    main(sys.argv[1])
