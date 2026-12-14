# Checkpoint: paused by Hazem, Dec 14 2026 18:45 UTC ("Stop all now ... I will tell you when to resume")

Main is at f647072 (v1.7.2, released). Nothing here is merged or released. Resume only when Hazem says so.

## Done
- Narrator sources copied unchanged into our repo, branch `resources`, folder `sources/openiti/` (commit 565c9c5):
  Tahdhib al-Kamal, Tuhfat al-Ashraf (Shamela + JK versions), Ithaf al-Mahara, with SHA256SUMS, SOURCES, licence.
- King Fahd Complex riwayat data copied unchanged into `resources`, folder `sources/kfgqpc/` (commits d7f6c53, ef97bcd):
  qpc-fonts (nuqayah@8a4f39d: Word layout, JSON, TTF for Warsh, Qalun, Bazzi, Qunbul, Shu'ba, Duri, Susi, Hafs) and
  developer-data (ibnhazm@25f2f88: per-aya page/line JSON + fonts).
- Check: for all 8 riwayat, the page and line where every aya starts in the Word file equals the developer data
  (0 differences). Counts: Warsh/Qalun 6214, Bazzi/Qunbul 6220, Duri/Susi 6217, Shu'ba/Hafs 6236.
  The qpc JSON is older (Warsh 6213, Bazzi/Qunbul 6221); the Word files are the authority.

## Half done
- `wip/riwayat-tools/`: docx_lines.py (pages/lines + paragraph alignment), build_riwaya.py (layout JSON per riwaya,
  lines typed s=surah title, b=basmala, a=aya text with sura/aya/word index), cmp_ih.py, align.py, diffchars.py.
- Rendering test started: PIL+raqm draws Warsh/Bazzi pages 1 and 3 with each riwaya's TTF; not yet looked at
  (need to confirm the fonts draw Arabic-Indic digits as aya-end markers).
- `wip/narrator/`: isnad.py with lineage_head (long lineages), post.py (al-Mizzi nisba list 194 heads, عن أبيه/جده by
  lineage, father rule); measured +14 links on a 7172-name sample, all 14 hand-checked correct.

## Next steps for 1.8.0
1. Look at the test renders; confirm aya markers and line widths.
2. Workflow `riwayat.yml`: from `resources/sources/kfgqpc` build, per riwaya, a layout.txt in the app's MushafLayout
   format (P/S/B/T/C; words `surah:ayah:w|m:text`, `~` for spaces) plus the riwaya font; add riwaya title/basmala text
   lines; checks as above; publish pack `riwayat-v1` on `resources` (app downloads from our repo only).
3. App: riwaya choice in Mushaf settings (Hafs default); MushafLayout parse per riwaya; layoutPage/ExactPage draw with
   the riwaya Typeface; titles = QCF2BSML frame + riwaya title text; basmala as riwaya text; centre a line only when it
   is much shorter than the page width (Word file centres pages 1-2 only); Hide mode and page bookmarks by page.
   Recitation check and Hafs audio stay Hafs-only; aya numbers differ per count, so map nothing to Hafs.
4. Add the 11 new Hafs recitations (plan Annex 3), mirrored to `audio-v1-<id>` first.
5. Narrator small fixes into .github/scripts/isnad.py (from wip/narrator), skip matn words as names, rebuild as
   isnad-v3, hand-check a sample, wire into the app.
6. Downloads page entries, About sources (KFGQPC licence: free, no modification, no sale), CHANGELOG 1.8.0, version bump,
   CI + UI check, merge, release.

## After 1.8.0 (approved by Hazem 18:25: "فقط افعله بدلا مني / موافق بعد 1.8.0")
- Parse Tuhfat al-Ashraf (six books) and Ithaf al-Mahara (Ahmad, Darimi, Muwatta) from `resources/sources/openiti`,
  match their entries to our hadith numbers, and use their chain-by-chain narrator identification; links only when
  confirmed ("لا نريد ربطا تقريبيا").

Full notes: /mnt/project-files/.task-notes/cmsg_01WTFyy5MKrGykADzXJwEWmz4KXTKrJPmTn8Qwi7r7pQuY/working-notes.md
