# Third-party notices

Itqan's own code is under the MIT License (`LICENSE`). It includes or downloads the works below.

## Quran text: Tanzil

`app/src/main/assets/quran/quran-uthmani.txt` is the Tanzil Uthmani Quran text (https://tanzil.net), taken word for word from Tilawa's `ref-v3.json` reference (which is phonemized from the Tanzil text with quran-transcript 0.6.4, MIT) so that word positions match the recognition engine. Tanzil's terms ask that the text be reproduced verbatim, with Tanzil credited as its source and a link to tanzil.net. Do not change the text.

`app/src/main/assets/quran/waqf.txt` lists where the Mushaf's pause marks (waqf signs, the sakta sign and the sajda sign) stand in each ayah, so that an ayah copied or shared from the app carries them; Tilawa's reference leaves them out. It was built by `.github/scripts/waqf.py` from the Tanzil-based Uthmani edition served by AlQuran Cloud (https://alquran.cloud), keeping only the marks' positions, for the ayahs whose words match the app's text; the words themselves always come from `quran-uthmani.txt`.

## Tilawa (`dev.tilawa:tilawa-android` 2.4.0)

MIT License, Copyright (c) 2026 yazinsai. https://github.com/yazinsai/tilawa. Full text: `licenses/MIT-Tilawa.txt`.

On first use the app downloads Tilawa's v3 listener model (`tilawa-v3-lite-c16-l256-int8` or `tilawa-v3-full-c16-l256-int8`) and its reference `ref-v3.json`. It loads them from this repository's own unchanged copy (branch `resources`, folder `tilawa/v3/`, kept by `.github/workflows/resources.yml` with Tilawa's NOTICE and a SHA256SUMS file), and from https://tilawa.dev/v3/ if that copy can't be reached; the library checks each file's SHA-256 either way. The v3 model weights are released by Tilawa under **CC BY 4.0** (https://creativecommons.org/licenses/by/4.0/) and are trained on the sources below, plus about 104 hours of phone and learner audio reclaimed from `tarteel-ai/tlog`:

- tlog (`tarteel-ai/tlog`), by Tarteel, CC BY 4.0.
- `Salama1429/tarteel-ai-everyayah-Quran`, `azizbekphd/ikhlas_recitations`, `obadx/muaalem-annotated-v3`, `obadx/qdat`, `sobolev210/quran-recitation-errors`, MIT.
- `fawazahmed0/quran-audio`, CC0 1.0.
- `rabah2026/Quran-Ayah-Corpus`, `zaibihassan/Quranic-Recitation-Data`, Apache 2.0.
- Consented contributor recordings from tilawa.dev (not redistributed).

The architecture and training recipe come from k2-fsa icefall (Apache 2.0). Itqan does not use Tilawa's 0.x artifacts (NPL-1.2).

## itqan-aio run 4 (tashkeel check, from 1.16.0)

When the tashkeel check is on (it is on by default), the app downloads `aio-run4-stream-int8.onnx` (111,356,229 bytes, in two parts from this repository's `resources` branch, folder `harakat/aio-run4/`, each part and the joined file checked by size and SHA-256) and runs it on the phone with ONNX Runtime. Its weights are a fine-tuned, converted copy of `obadx/muaalem-fastconformer-base-v1` (https://huggingface.co/obadx/muaalem-fastconformer-base-v1), under the Quran Muaalem License (QML) 1.0, the version it had when it was taken (Dec 2026). Full text: `licenses/QML-1.0-QuranMuaalem.txt`. Itqan is free, has no ads and no ad tracking, credits obadx in About, and shows the Quranic Teacher notice (below, under Quran Muaalem) before the model is first used and in About.

It was trained further by Itqan (`training/`, branch `claude/itqan-aio4`) on recordings shared under CC BY 4.0: `tarteel-ai/tlog`, `greentechapps/user_recited_verses_full`, `nurlingo/quran-recitation-events`, `MuazAhmad7/Surah_Ikhlas-Labeled_Dataset`, `RetaSy/quranic_audio_dataset`; and on `tarteel-ai/everyayah`. The pronunciation text it judges against (`app/src/main/assets/aio4/aio4-ref.tsv`) is made from Tilawa's Quran reference (MIT, `licenses/MIT-Tilawa.txt`). The test recordings in `app/src/test/resources/aio4/vectors/people-*` come from the WalawAya user study (CC BY 4.0).

## HisnLabs Tajweed v2 (harakat check, up to 1.15.0)

When the harakat check is turned on (it is on by default), the app downloads `onnx/model-int8.onnx` (about 23 MB) of https://huggingface.co/HisnLabs/tajweed-v2 and runs it on the phone. It takes the file from this repository's unchanged copy (prerelease `resources-v1`, `tajweed-v2-int8.onnx`, with the licence and a SHA256SUMS file) and from Hugging Face if that copy can't be reached. The model and its code (https://github.com/HisnLabs/tajweed) are under the Apache License 2.0. Full text: `licenses/Apache-2.0.txt`. As its authors list:

- Base encoder: `tarteel-ai/whisper-base-ar-quran`, Apache 2.0.
- Teacher labels: `obadx/muaalem-model-v3_2`, MIT.
- Phonetizer: `obadx/quran-transcript`, MIT.

The app itself does not include the model file or HisnLabs' code. Its log-mel features and its comparison of the harakat with the Tanzil text are Itqan's own. Its authors note that the model is a practice aid and not a teacher's judgement.

## Quran Muaalem (optional accurate check, up to 1.8.2)

Since 1.9.0 the app no longer offers this check or downloads this model; HisnLabs Tajweed v2 (above) is its one tashkeel model, and the notice below stays in About because that model was taught with Quran Muaalem's labels. In versions up to 1.8.2, when the reader turned on the optional accurate check, the app downloaded `muaalem-int8.onnx` and `muaalem-vocab.json` from this repository's `muaalem-onnx-v1` prerelease and runs them on the phone. They are a derivative of the phoneme level of Quran Muaalem, `obadx/muaalem-model-v3_2` (https://huggingface.co/obadx/muaalem-model-v3_2, revision 5e1a722; code at https://github.com/obadx/quran-muaalem), converted to ONNX and quantised by `tools/muaalem/export.py` in the workflow `.github/workflows/muaalem-model.yml`. Quran Muaalem is under the Quran Muaalem License (QML) 1.0, Copyright (c) 2025 obadx. Full text: `licenses/QML-1.0-QuranMuaalem.txt`; the release carries the model's own LICENSE and NOTICE files too. Itqan is free and has no ads. As that licence requires, the app shows this notice before the accurate check is first used and keeps it in About:

> This Quranic Teacher is an artificial-intelligence model that may make mistakes. It is intended for assistance only and must not be relied upon. It is not a replacement for a proficient, authorized teacher, because the Quran is only received through oral transmission (mushafahah).
>
> هذا المعلّم القرآني نموذج ذكاء اصطناعي قد يخطئ؛ فهو للإعانة فقط ولا يُعتمد عليه، وليس بديلاً عن معلّمٍ مُتقِنٍ مُجاز؛ لأنّ القرآن لا يُؤخذ إلا بالمشافهة.

The training notebook in `training/` uses Quran Muaalem as a teacher; a model trained with it is a derivative work under the same licence.

## Madinah Mushaf: King Fahd Glorious Quran Printing Complex

The Mushaf view draws the 1421 H Madinah Mushaf (Hafs, 604 pages of 15 lines) as printed by the King Fahd Glorious Quran Printing Complex (مجمع الملك فهد لطباعة المصحف الشريف, https://qurancomplex.gov.sa/).

- Fonts: the KFGQPC QCF v2 fonts, one per page, and the surah-title and basmala font `QCF2BSML.ttf`. The Complex's copyright page (http://dm.qurancomplex.gov.sa/copyright-2/) says its Mushaf files, including the TrueType font, can be used for free, including in websites and software; printing the Quran for commercial sale is reserved to the Complex. Itqan is free and does not change the fonts. `QCF2BSML.ttf` ships in the app (`assets/mushaf/`); the page fonts are the files of the nuqayah/qpc-fonts mirror (https://github.com/nuqayah/qpc-fonts, commit 8a4f39d563ea69c994416a1692827e38156c548d), unchanged. The app downloads them once, from a copy in this repository's `mushaf-fonts-v2` release (also packed, unchanged, in the eight zip files listed in `assets/mushaf/packs.txt`), from that mirror, or from jsDelivr's copy of it, and checks each file against the size and SHA-256 listed in `assets/mushaf/fonts.txt`. Fonts © King Fahd Glorious Quran Printing Complex.
- Line layout: `assets/mushaf/layout.txt` gives the words of every line of every page and their codes in the page fonts. It was converted, without changing the text, from the per-page files of manaf/KFGQPC-Madinah-Mushaf (https://github.com/manaf/KFGQPC-Madinah-Mushaf, commit dad9cf67588ab66c914c155924d8a3699704a03d), which were exported from the Quranic Universal Library (QUL, https://qul.tarteel.ai/) layout database; that project asks for attribution and allows free Islamic, educational and personal use, with no sale of the data and no change to the Quran text. `Mushaf.kt` takes each page's first ayah from the same layout.

## Tafsir and i'rab: Tafsir Center for Quranic Studies

The seven books of tafsir and i'rab (al-Tafsir al-Muyassar, al-Mukhtasar fi Tafsir al-Quran, Taysir al-Karim al-Rahman by al-Sa'di, Tafsir al-Quran al-'Azim by Ibn Kathir, Ma'alim al-Tanzil by al-Baghawi, Jami' al-Bayan by al-Tabari, and the Center's i'rab of the Quran) come from the database of the Tafsir Center for Quranic Studies (https://tafsir.net), the file `quran.db` of the dataset tafsircenter/tafsir-mcp-data on Hugging Face (revision dbbfa77518a724a10e72d8d7fd48d2d36a50fa9e), licensed under Creative Commons Attribution 4.0 International (https://creativecommons.org/licenses/by/4.0/). Changes: `.github/scripts/tafsir.py` makes one SQLite file per book, turns the HTML into plain text with the Quran quotations and marked words kept as marks, and keeps the editors' footnotes apart from the text; the wording is not changed. The files are optional downloads, kept in this repository's `tafsir-v1` release and on the `resources` branch, and the app checks each against its size and SHA-256.

## Musnad Ahmad, Sunan al-Darimi and Taqrib al-Tahdhib: OpenITI

Two optional downloads are built by `.github/workflows/hadith-more.yml` from the OpenITI corpus (https://github.com/OpenITI), licensed under Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International (https://creativecommons.org/licenses/by-nc-sa/4.0/), read at pinned commits:

- `0241IbnHanbal.Musnad.Shamela0025794-ara1` (repository 0250AH, commit f696aad3d7ebc3c4fcaf0ef9f8fd6d17df736797): Musnad Ahmad, Mu'assasat al-Risala edition (ed. Shu'ayb al-Arna'ut and others, 1421/2001).
- `0255CabdAllahDarimi.Sunan.ShamAY0038095-ara4` (repository 0275AH, commit bcd338b0a4d98cfda90ff189320ddc4142e0f992): Sunan al-Darimi, Dar al-Ta'sil edition (1436/2015), with the Dar al-Bashair numbers.
- `0852IbnHajarCasqalani.TaqribTahdhib.JK000121-ara1.completed` (repository 0875AH, commit 84bcccb29e25e83b29d8a662c20a088d0d278a43): Taqrib al-Tahdhib by Ibn Hajar al-'Asqalani, ed. Muhammad 'Awwama (Dar al-Rashid, 1406/1986).

Changes: `.github/scripts/hadith_more.py` and `.github/scripts/rijal.py` remove page and manuscript marks, split the texts into hadiths and entries, add search indexes and links to similar texts, and pick Ibn Hajar's verdict, generation, death and book symbols out of each entry; the wording is not changed. The packs `hadith-more-v1` and `rijal-v1` are shared under the same licence, kept in this repository's releases of those names and on the `resources` branch, and the app checks each against its size and SHA-256. They are used without charge; Itqan has no ads or payments.

## Sharh, Tahdhib al-Tahdhib and al-Kashif: OpenITI

Two more kinds of optional download are built by `.github/workflows/sharh.yml` from the OpenITI corpus (https://github.com/OpenITI), licensed under Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International (https://creativecommons.org/licenses/by-nc-sa/4.0/), read at pinned commits:

- `0852IbnHajarCasqalani.FathBari.Shamela0001673-ara1` (repository 0875AH, commit 84bcccb29e25e83b29d8a662c20a088d0d278a43): Fath al-Bari by Ibn Hajar al-'Asqalani, on Sahih al-Bukhari.
- `0676Nawawi.MinhajFiSharhMuslim.Shamela0001711-ara1` (repository 0700AH, commit 392e5507e87835ec4ecde5bb7845010074dea245): al-Minhaj by al-Nawawi, on Sahih Muslim.
- `1329MuhammadAshrafCazimabadi.CawnMacbud.Shamela0005760-ara1` (repository 1350AH, commit fd015b10610f2dfc0c4d8faf14d0a17e54f1f972): 'Awn al-Ma'bud by al-'Azimabadi, on Sunan Abi Dawud.
- `1353IbnCabdRahimMubarakfuri.TuhfatAhwadhi.Shamela0021662-ara1` (repository 1375AH, commit e31bfbd7eb7f1e4b8c7e7279719b2ce4fa19ede8): Tuhfat al-Ahwadhi by al-Mubarakfuri, on Jami' al-Tirmidhi.
- `1138IbnCabdHadiNurDinSindi.HashiyaCalaNasai.Shamela0000522-ara1` and `1138IbnCabdHadiNurDinSindi.HashiyaCalaIbnMajah.Shamela0009810-ara1` (repository 1150AH, commit 5405cc44f3e6d6abc352f1cf195d43fc2121bf71): al-Sindi's notes on Sunan al-Nasa'i and on Sunan Ibn Majah.
- `0474IbnKhalafBaji.MuntaqaSharhMuwatta.Shamela0006684-ara1` (repository 0475AH, commit 261c51d1e97ba6c02a35d6aeea88e91e9349f8c6): al-Muntaqa by Abu al-Walid al-Baji, on the Muwatta.
- `0852IbnHajarCasqalani.TahdhibTahdhib.Shamela0003310-ara2` (repository 0875AH, commit 84bcccb29e25e83b29d8a662c20a088d0d278a43): Tahdhib al-Tahdhib by Ibn Hajar al-'Asqalani.
- `0748Dhahabi.Kashif.Shamela0002171-ara1` (repository 0750AH, commit ba5be3fa48bd0787c636982937df1a3da102b5af): al-Kashif by al-Dhahabi.

Changes: `.github/scripts/sharh.py` and `.github/scripts/rijal_more.py` remove page and manuscript marks, cut each commentary at its hadiths and link each part to a hadith of the first pack only when the link is confirmed: by its number and wording together (al-Baji, who prints no numbers: by quoting the hadith word for word), or, between two such parts, by the commentator's own opening words: he cites the start of the hadith's chain or quotes its opening wording, and that names no other hadith between the two; another narration printed under the same number shares that number's part only where the part cites its chain or quotes its wording (a part that cannot be confirmed is left unlinked; the app shows no approximate links), and link the entries of Tahdhib al-Tahdhib and al-Kashif to the Taqrib's narrators by name and order; the wording is not changed. The packs `sharh-<book>-v4` and `rijal-more-v2` (earlier versions are superseded) are shared under the same licence, kept in this repository's releases `sharh-v4` and `rijal-more-v2` and on the `resources` branch, and the app checks each against its size and SHA-256. They are used without charge; Itqan has no ads or payments.

## Mushaf quarters: fawazahmed0/quran-api

## Narrators of the chains: Tahdhib al-Kamal (OpenITI)

The optional download `isnad-v2` is built by `.github/workflows/isnad.yml` from `0742Mizzi.TahdhibKamal.Shamela0003722-ara1` (OpenITI repository 0750AH, commit ba5be3fa48bd0787c636982937df1a3da102b5af): Tahdhib al-Kamal fi Asma' al-Rijal by Jamal al-Din al-Mizzi, ed. Bashar 'Awwad Ma'ruf, from the OpenITI corpus (https://github.com/OpenITI), licensed under Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International (https://creativecommons.org/licenses/by-nc-sa/4.0/).

Changes: `.github/scripts/isnad.py` splits the book into its entries and reads, for each narrator, the book symbols and the lists of teachers and students that al-Mizzi gives. A name in a chain is settled only when exactly one entry fits it: its name, the book's symbol, and al-Mizzi's own statement that it heard from the next narrator and was heard by the previous one (or, where one of the two entries leaves the other out, the other's list names it in words that fit no other entry of the book); where the chain itself says who he is ("يعني ابن غياث", "هو ابن عيينة"), that is part of his name. Names that do not settle are left plain; the app shows no guesses or counts. The pack is shared under the same licence, kept in this repository's release `isnad-v2` and on the `resources` branch, and the app checks it against its size and SHA-256. It is used without charge; Itqan has no ads or payments.

`app/src/main/java/com/hazem/itqan/data/Mushaf.kt` lists the first ayah of each of the 240 quarters (rub') of the Mushaf, generated from `info.json` of fawazahmed0/quran-api (https://github.com/fawazahmed0/quran-api), released into the public domain under the Unlicense.

## Recitation audio: Islamic Network CDN and EveryAyah

Listen and repeat plays one recording per ayah, published by the Islamic Network audio CDN (`cdn.islamic.network`, run by the alquran.cloud project, which offers it as an open CDN for apps to use) and, for four reciters, by EveryAyah (`everyayah.com`). The Islamic Network project describes its audio as free to use, asks for attribution, and notes that the copyright stays with the reciters. `.github/workflows/audio-mirror.yml` copies every ayah of the 14 reciters, unchanged, into this repository's prereleases `audio-v1-<reciter>` (each surah's ayah files joined end to end, with `index-v1.txt` giving each ayah's length and SHA-256), and the app downloads each ayah from there first, falling back to the original only if that fails. The audio is not bundled with the app; each ayah downloads the first time it plays and is kept on the phone. The recitations belong to their reciters and publishers; Itqan is free and plays them without changes.

## ONNX Runtime

Microsoft ONNX Runtime for Android, MIT License (a dependency of Tilawa, also used directly for the harakat check).

## Fonts

- Amiri Quran, Copyright 2010-2022 The Amiri Quran Project Authors (https://github.com/aliftype/amiri), SIL Open Font License 1.1. `licenses/OFL-AmiriQuran.txt`.
- IBM Plex Sans Arabic, Copyright 2017 IBM Corp. with Reserved Font Name "Plex", SIL Open Font License 1.1. `licenses/OFL-IBMPlexSansArabic.txt`.

The font files were taken from the `@expo-google-fonts` packages on npm.

## Libraries

AndroidX (AppCompat, Activity, Lifecycle, WorkManager, Core), Jetpack Compose and Material 3, Kotlin and kotlinx.coroutines: Apache License 2.0.

## Icons

Navigation icons are Material Design icon paths, Apache License 2.0.

## Adhkar: Hisn al-Muslim

`app/src/main/assets/adhkar/adhkar.json` holds the adhkar of Hisn al-Muslim (حصن المسلم) by Sa'id bin Ali bin Wahf al-Qahtani, built by `tools/adhkar/build.py`:

- The text with tashkeel and the repeat counts are from azkar-db by osamayy (https://github.com/osamayy/azkar-db), whose README places it in the public domain ("بدون رخصة استخدام، يحق لك فعل ما تريد بها مجانا").
- The reference (takhrij) of each dhikr is the book's own footnote, as published in rn0x/hisn_almuslim_json (https://github.com/rn0x/hisn_almuslim_json). That repository states no licence; only the book's citations (book, volume and page) are taken from it.

The text is not changed apart from the typing fixes listed in `build.py` (each checked against the book's wording), the words of the Quran put right from the King Fahd Complex's text (`quran-corrections.tsv`), the slips of typing in the rest, each with its source (`text-corrections.tsv`), and the missing spaces of the references.

## Adhan (prayer times)

`com.batoulapps.adhan:adhan` 1.2.1, https://github.com/batoulapps/adhan-java, MIT License, Copyright (c) 2016 Batoul Apps. It works out the prayer times on the phone. The Turkey (Diyanet) and Singapore (MUIS) methods are built from their published angles and Diyanet's minute adjustments, since this version lacks them. `.github/workflows/prayer-check.yml` compares the app's times with AlAdhan (https://aladhan.com) for 14 cities on 4 dates.

## GeoNames (city list)

`app/src/main/assets/salah/cities.tsv` is built by `.github/scripts/cities.py` from GeoNames' `cities15000` (https://www.geonames.org), licensed under Creative Commons Attribution 4.0 (https://creativecommons.org/licenses/by/4.0/). Changes: only larger cities are kept, one Arabic name is picked from the alternate names, and a few Arabic names are replaced by their usual written form (listed in `cities.py`).
