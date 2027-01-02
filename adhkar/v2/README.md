# The adhkar, version 2

`adhkar-v2.json` is the app's `assets/adhkar/adhkar.json` (Hisn al-Muslim), corrected. From 1.18.0 on, phones take it as data through `data/catalog.json`, with no new version of the app.

What changed from version 1, the file inside 1.18.0:

- 113 words of the Quran, put right from the King Fahd Complex's text (`tools/adhkar/quran-corrections.tsv`).
- 39 slips of typing in the rest of the text and the references, each with its source (`tools/adhkar/text-corrections.tsv`).
- 152 missing spaces in the references.

The chapters, their order, the counts and the virtues are as they were. `tools/adhkar/build.py` builds the file; it and the two tables are on the branch `claude/adhkar-text` until the next version of the app brings them to `main`. Where the text comes from: `NOTICE.md`, "Adhkar: Hisn al-Muslim".
