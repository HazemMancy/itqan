# Open issues

Every open item in Itqan, in one list. Built by `tools/open-issues/build.py` on 2026-12-17.
Nothing here ships as confirmed until it is settled from a source; each release note says how many items were closed.

| # | النوع | Type | Open | File | Note |
|---|---|---|---:|---|---|
| 1 | بنود نص القرآن والمصاحف | Quran and Mushaf text items | 3 | [open-issues/quran.tsv](open-issues/quran.tsv) |  |
| 2 | مواضع في نصوص الأحاديث لم تُحسم | Hadith wordings not settled | 227 | [open-issues/hadith-unsettled.tsv](open-issues/hadith-unsettled.tsv) |  |
| 3 | تصحيحات أحاديث تُركت بعد إعادة الفحص | Hadith corrections left out after the re-check | 205 | [open-issues/hadith-dropped-fixes.tsv](open-issues/hadith-dropped-fixes.tsv) |  |
| 4 | أحاديث يخالف لفظها الطبعة المطبوعة ولم تكن في قائمة | Hadiths whose wording differs from the printed edition, not listed before | 188 | [open-issues/hadith-print-diffs.tsv](open-issues/hadith-print-diffs.tsv) | found by a fresh comparison on Dec 17; many are spelling only (ان لا / الا) |
| 5 | أخطاء معروفة في التطبيق | Known bugs in the app | 1 | [open-issues/bugs.tsv](open-issues/bugs.tsv) |  |
| 6 | سنوات وفاة في التقريب بلا رقم مؤكد | Taqrib death years with no confirmed century | 536 | [open-issues/taqrib-years.tsv](open-issues/taqrib-years.tsv) |  |
| 7 | عبارات سنين في تهذيب التهذيب والكمال بلا رقم | Year phrases in Tahdhib al-Tahdhib and al-Kamal with no number | 2170 | [open-issues/tahdhib-years.tsv](open-issues/tahdhib-years.tsv) | the book's words show as written; only the number beside the year is missing |
| 8 | قراءات مفردة تحتاج الصفحة المطبوعة أو قرارًا | Single readings that need the printed page or a decision | 6 | [open-issues/readings.tsv](open-issues/readings.tsv) |  |
| 9 | روابط رواة أُخفيت لعدم التأكد | Narrator links hidden as unconfirmed | 4 | [open-issues/hidden-links.tsv](open-issues/hidden-links.tsv) |  |
| 10 | أحاديث في أحمد والدارمي فيها كلمات غير مكتملة الشكل | Ahmad and al-Darimi hadiths with words not fully vowelled | 22689 | [open-issues/tashkeel.tsv.gz](open-issues/tashkeel.tsv.gz) |  |
| 11 | كلمات ملوّنة في مصاحف الروايات بلا بيت من الشاطبية | Coloured riwaya words with no Shatibiyya bayt | 50899 | [open-issues/shatibiyya-unlinked.tsv.gz](open-issues/shatibiyya-unlinked.tsv.gz) | most are general rules (usul) that the commentaries explain once, not word by word |
| 12 | أبيات من الشاطبية عليها ملاحظة في نسختنا | Shatibiyya bayts with a note on our copy | 37 | [open-issues/shatibiyya-bayts.tsv](open-issues/shatibiyya-bayts.tsv) |  |
| 13 | كتب حديث بلا شرح | Hadith books with no commentary | 4 | [open-issues/no-sharh.tsv](open-issues/no-sharh.tsv) |  |
| 14 | خطوات مراجعة لم تتم بعد | Audit steps not done yet | 7 | [open-issues/audit.tsv](open-issues/audit.tsv) |  |
| 15 | بنود أخرى مفتوحة | Other open items | 2 | [open-issues/other.tsv](open-issues/other.tsv) |  |
| | **المجموع** | **Total** | **76978** | | |

Each file lists one item per row: id, book, place, what is open, the sources already tried, the status in the app, and the next step.
Files ending in .tsv.gz are gzip-compressed because they are long.

Order of work: the Quran text first, then the wording of the hadiths (unsettled, dropped and newly found), then known bugs, then single readings and hidden links, then the audit steps, then narrator years, then tashkeel and the Shatibiyya links.

## Closed

| Release | Type | Closed |
|---|---|---:|
| 1.9.7 | hidden-links | 2 |
| 1.9.7 | quran | 2 |
