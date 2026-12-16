# المتون الثلاثة في إتقان | The three matns in Itqan

Every file here is the source the app's matn screen is built from (`.github/scripts/mutun.py` in the main repo, also copied here). Nothing is fetched from anywhere else.

## حرز الأماني (الشاطبية) — `shatibiyya_suwaid.json`
- Edition: تحقيق د. أيمن رشدي سويد، مكتبة ابن الجزري، سلسلة متون التجويد والقراءات (5).
- Transcription: jashan190/hifz-al-mutun- (file `Tools/sources/shatibiyyah_suwaid.json`), copied unchanged. That repository is under the Apache License 2.0 (`shatibiyya_LICENSE-Apache-2.0.txt`); its notes on the file are in `shatibiyya_SHATIBIYYAH_DATA.md`. The rights in the edition itself stay with its editor and publisher.
- 1173 bayts, transcribed page by page from the print and proofread against it (212 corrections). 37 bayts carry `review_notes`: spots the proofreader could not settle. The app marks these bayts; they are also on the review sheet.
- The app shows the `markup` field (blue `{q}`, red `{r}`), with footnote markers removed (the file has no footnote texts). Where the `text` field puts a second vowel before the small nun (U+06E8), the app follows `markup`, which leaves the small nun bare as the file's own encoding rules say.

## الدرة المضية — `durra_reviewed.txt`
- Base text: Shamela book 7749 (`durra_shamela.txt`), compared bayt by bayt with the images of al-Zu'bi's print (archive.org item sa71mir_gmail_20151124_1941, images n9 to n23). 52 corrections, each with its reason in `durra_scan_diffs.tsv`; typing faults found first are in `durra_mechanical_issues.md`.
- `durra_notes_ar.txt`: the print's two footnotes (bayts 174 and 238).

## طيبة النشر — `taiba_reviewed.txt`
- Base text: Shamela, al-Zu'bi's edition (`taiba_source.txt`, from b2b-abdulrhman/taiba-tasmee), letters checked against a second digital copy (OpenITI Sham30K0044437), vowels checked bayt by bayt with the images of al-Zu'bi's print (archive.org item sa71mir_gmail_20151124_2043, images n10 to n52). Every change is in `taiba_scan_diffs.tsv` (1156 edits).
- `taiba_notes.txt`: the print's 30 footnotes as recorded during the review; `taiba_notes_ar.txt` is the Arabic text the app shows. Notes marked (بالمعنى) give the footnote's meaning, not its words.
- `review-scripts/`: the scripts used during the review.

## روابط الكلمات الملونة بأبيات الشاطبية — `links/`
- `links/shatibiyya_links.tsv` (in the app as `assets/mutun/shatibiyya_links.tsv`): 573 coloured riwaya words, each with the bayt numbers (Suwaid's numbering above) that Siraj al-Qari by Ibn al-Qasih settles for it. The commentary is kept whole in `sources/openiti` (al-Halabi, 3rd ed. 1373 AH, OpenITI text).
- `links/review.tsv`: every one of the 664 candidates was read by hand; 91 dropped, 8 narrowed to one bayt, 1 moved, each with its reason. `links/review-scripts/` holds the scripts and the candidate lists as read.
