#!/usr/bin/env python3
"""Build OPEN-ISSUES.md and open-issues/*.tsv: every open item in Itqan, one list.

Inputs are the review sheets sent to Hazem (kept in the project folder, not in the repo,
because one of them quotes a copy we may only compare against). This script copies each
row's place, what is open and the sources tried, and leaves that copy's text out.

usage: build.py REVIEW_DIR OUT_REPO_DIR
  REVIEW_DIR holds narrator-years-review.xlsx, itqan-1.9.3-review.xlsx (which also carries
  the 1.9.2 Shatibiyya sheets).
"""
import csv, gzip, io, os, sys, datetime
import openpyxl

review, out = sys.argv[1], sys.argv[2]
od = os.path.join(out, "open-issues")
os.makedirs(od, exist_ok=True)

def rows(path, sheet):
    wb = openpyxl.load_workbook(path, read_only=True)
    r = list(wb[sheet].iter_rows(values_only=True))
    return [h for h in r[0]], [[("" if v is None else str(v)) for v in x] for x in r[1:] if any(v is not None for v in x)]

def clean(s):
    return " ".join(s.replace("\t", " ").split())

FIELDS = ["id", "book", "place", "open", "sources_tried", "status", "next"]
summary = []

# Items closed since the list began: type, words found in the item's place and what is open, the release, how.
CLOSED = []
for line in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "closed.tsv"), encoding="utf-8"):
    if line.startswith("#") or not line.strip():
        continue
    CLOSED.append((line.rstrip("\n").split("\t") + [""] * 4)[:4])
closed = []

def write(name, title_ar, title_en, items, big=False, note=""):
    keep = []
    for it in items:
        hit = [c for c in CLOSED if c[0] == name and c[1] in clean(it.get("place", "") + " " + it.get("open", ""))]
        if hit:
            closed.append((name, hit[0][2]))
        else:
            keep.append(it)
    items = keep
    fn = name + (".tsv.gz" if big else ".tsv")
    buf = io.StringIO()
    w = csv.writer(buf, delimiter="\t", lineterminator="\n", quoting=csv.QUOTE_NONE, escapechar="\\")
    w.writerow(FIELDS)
    for i, it in enumerate(items, 1):
        w.writerow([f"{name}-{i}"] + [clean(it.get(k, "")) for k in FIELDS[1:]])
    data = buf.getvalue().encode()
    p = os.path.join(od, fn)
    if big:
        with open(p, "wb") as f:
            f.write(gzip.compress(data, mtime=0))
    else:
        open(p, "wb").write(data)
    summary.append((title_ar, title_en, len(items), fn, note))

NY = os.path.join(review, "narrator-years-review.xlsx")
R3 = os.path.join(review, "itqan-1.9.3-review.xlsx")

# 1. Taqrib death years with no confirmed century
h, r = rows(NY, "التقريب")
write("taqrib-years", "سنوات وفاة في التقريب بلا رقم مؤكد", "Taqrib death years with no confirmed century",
      [dict(book="Taqrib al-Tahdhib", place=f"#{x[0]} {x[1]} (tabaqa {x[2]})", open=f"{x[4]} | rule guess {x[5]}",
            sources_tried=x[6], status="shown as written, no number", next="find the whole year in another book") for x in r])

# 2. Tahdhib al-Tahdhib / Tahdhib al-Kamal phrases left without a number
h, r = rows(NY, "تهذيب التهذيب والكمال")
write("tahdhib-years", "عبارات سنين في تهذيب التهذيب والكمال بلا رقم", "Year phrases in Tahdhib al-Tahdhib and al-Kamal with no number",
      [dict(book=x[0], place=f"#{x[1]} {x[2]}", open=f"{x[3]} | {x[4]}", sources_tried="", status=x[5],
            next="read the context; add a number only where certain") for x in r],
      note="the book's words show as written; only the number beside the year is missing")

# 3. Taqrib and other single readings that need the printed page
h, r = rows(R3, "بنود أخرى")
write("readings", "قراءات مفردة تحتاج الصفحة المطبوعة أو قرارًا", "Single readings that need the printed page or a decision",
      [dict(book=x[0], place=x[1], open=f"ours: {x[2]} | other: {x[3]}", sources_tried=x[4], status=x[5],
            next="check the printed page" if "printed" in x[5] else "") for x in r
       if "needs the printed page" in x[5]])

# 4. Hadith wordings not settled (copies disagree)
h, r = rows(R3, "أحاديث لم تُحسم")
write("hadith-unsettled", "مواضع في نصوص الأحاديث لم تُحسم", "Hadith wordings not settled",
      [dict(book=x[0], place=f"hadith {x[1]}", open=f"{x[2]}: ours «{x[4]}» edition «{x[5]}»",
            sources_tried="two copies of the printed edition (see .github/scripts/hadith_editions.tsv) and a third copy",
            status="our text kept, shown with a mark and the printed word", next="third copy of the printed edition") for x in r])

# 5. Corrections dropped after the re-check
h, r = rows(R3, "تصحيحات تُركت بعد إعادة الفحص")
write("hadith-dropped-fixes", "تصحيحات أحاديث تُركت بعد إعادة الفحص", "Hadith corrections left out after the re-check",
      [dict(book=x[0], place=f"hadith {x[1]}", open=f"ours «{x[3]}» edition «{x[4]}»", sources_tried=x[7],
            status=f"our text kept, shown with a mark and the printed word: {x[6]}", next="decide each with the printed page") for x in r])

# 5b. Hadiths whose wording differs from the printed edition and that no earlier sheet listed
HERE = os.path.dirname(os.path.abspath(__file__))
pd = []
for line in open(os.path.join(HERE, "matn-print-diffs.tsv"), encoding="utf-8"):
    if line.startswith("#") or not line.strip():
        continue
    book, num, diff, against = (line.rstrip("\n").split("\t") + [""] * 4)[:4]
    pd.append(dict(book=book, place=f"hadith {num}", open=f"ours | print: {diff}",
                   sources_tried=("the copy of the edition our text follows (ShamAY0033960)" if against == "maknaz"
                                  else "both copies of the printed edition in .github/scripts/hadith_editions.tsv"),
                   status="our text shown with a mark and the printed word", next="read the printed page; fix or confirm ours"))
write("hadith-print-diffs", "أحاديث يخالف لفظها الطبعة المطبوعة ولم تكن في قائمة", "Hadiths whose wording differs from the printed edition, not listed before",
      pd, note="found by a fresh comparison on Dec 17; many are spelling only (ان لا / الا)")

# 6. Narrator links hidden
h, r = rows(R3, "روابط رواة أُخفيت")
write("hidden-links", "روابط رواة أُخفيت لعدم التأكد", "Narrator links hidden as unconfirmed",
      [dict(book=x[0], place=f"hadith {x[1]}", open=f"{x[2]} -> {x[3]} (was {x[4]})", sources_tried=x[6],
            status=f"no link: {x[5]}", next="confirm from Tuhfat al-Ashraf or the printed edition") for x in r])

# 7. Tashkeel of Ahmad and al-Darimi: hadiths with words partly or not vowelled
h, r = rows(R3, "تشكيل أحمد والدارمي")
write("tashkeel", "أحاديث في أحمد والدارمي فيها كلمات غير مكتملة الشكل", "Ahmad and al-Darimi hadiths with words not fully vowelled",
      [dict(book=x[0], place=f"hadith {x[1]}", open=f"full {x[2]}, part {x[3]}, bare {x[4]}", sources_tried=x[7],
            status="shown with the marks that agree only", next="a second vowelled reference") for x in r], big=True)

# 8. Riwaya words coloured but not linked to a Shatibiyya bayt
h, r = rows(R3, "كلمات بلا بيت")
write("shatibiyya-unlinked", "كلمات ملوّنة في مصاحف الروايات بلا بيت من الشاطبية", "Coloured riwaya words with no Shatibiyya bayt",
      [dict(book=x[0], place=x[1], open=f"{x[3]} (Hafs {x[4]}) {x[6]}", sources_tried="Siraj al-Qari", status=x[7],
            next="Ibraz al-Ma'ani (Abu Shama), already downloaded") for x in r], big=True,
      note="most are general rules (usul) that the commentaries explain once, not word by word")

# 9. Shatibiyya bayts with a note on our copy
h, r = rows(R3, "أبيات الشاطبية للمراجعة")
write("shatibiyya-bayts", "أبيات من الشاطبية عليها ملاحظة في نسختنا", "Shatibiyya bayts with a note on our copy",
      [dict(book="ash-Shatibiyya (Suwaid ed.)", place=f"bayt {x[0]}", open=x[2], sources_tried="Suwaid edition data",
            status="shown with a mark", next="check the printed page") for x in r])

# 10. Books with no commentary
h, r = rows(R3, "كتب بلا شرح")
write("no-sharh", "كتب حديث بلا شرح", "Hadith books with no commentary",
      [dict(book=x[0], place="", open=x[2], sources_tried=x[4], status=x[3], next="a complete digital copy") for x in r])

# 11. Hand-kept items: Quran items, audit steps not yet done, known bugs
hand = []
for line in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "hand.tsv"), encoding="utf-8"):
    if line.startswith("#") or not line.strip():
        continue
    kind, book, place, what, tried, status, nxt = (line.rstrip("\n").split("\t") + [""] * 7)[:7]
    hand.append((kind, dict(book=book, place=place, open=what, sources_tried=tried, status=status, next=nxt)))
write("quran", "بنود نص القرآن والمصاحف", "Quran and Mushaf text items", [d for k, d in hand if k == "quran"])
write("audit", "خطوات مراجعة لم تتم بعد", "Audit steps not done yet", [d for k, d in hand if k == "audit"])
write("bugs", "أخطاء معروفة في التطبيق", "Known bugs in the app", [d for k, d in hand if k == "bug"])
write("other", "بنود أخرى مفتوحة", "Other open items", [d for k, d in hand if k == "other"])

FIRST = ["quran.tsv", "hadith-unsettled.tsv", "hadith-dropped-fixes.tsv", "hadith-print-diffs.tsv", "bugs.tsv"]
summary.sort(key=lambda s: FIRST.index(s[3]) if s[3] in FIRST else len(FIRST))
total = sum(s[2] for s in summary)
md = ["# Open issues", "",
      f"Every open item in Itqan, in one list. Built by `tools/open-issues/build.py` on {datetime.date.today().isoformat()}.",
      "Nothing here ships as confirmed until it is settled from a source; each release note says how many items were closed.", "",
      "| # | النوع | Type | Open | File | Note |", "|---|---|---|---:|---|---|"]
for i, (ar, en, n, fn, note) in enumerate(summary, 1):
    md.append(f"| {i} | {ar} | {en} | {n} | [open-issues/{fn}](open-issues/{fn}) | {note} |")
md += [f"| | **المجموع** | **Total** | **{total}** | | |", "",
       "Each file lists one item per row: id, book, place, what is open, the sources already tried, the status in the app, and the next step.",
       "Files ending in .tsv.gz are gzip-compressed because they are long.", "",
       "Order of work: the Quran text first, then the wording of the hadiths (unsettled, dropped and newly found), then known bugs, then single readings and hidden links, then the audit steps, then narrator years, then tashkeel and the Shatibiyya links.", ""]
used = {(c[0], c[1]) for c in CLOSED}
for c in CLOSED:
    assert sum(1 for n, r in closed if n == c[0]) >= 1, c
md += ["## Closed", "", "| Release | Type | Closed |", "|---|---|---:|"]
by = {}
for n, r in closed:
    by[(r, n)] = by.get((r, n), 0) + 1
for (r, n), k in sorted(by.items()):
    md.append(f"| {r} | {n} | {k} |")
md.append("")
open(os.path.join(out, "OPEN-ISSUES.md"), "w", encoding="utf-8").write("\n".join(md))
for s in summary:
    print(s[2], s[1])
print(total, "total")
for (r, n), k in sorted(by.items()):
    print("closed", r, n, k)
