# Third-party notices

Itqan's own code is under the MIT License (`LICENSE`). It includes or downloads the works below.

## Quran text: Tanzil

`app/src/main/assets/quran/quran-uthmani.txt` is the Tanzil Uthmani Quran text (https://tanzil.net), taken word for word from Tilawa's `ref-v3.json` reference (which is phonemized from the Tanzil text with quran-transcript 0.6.4, MIT) so that word positions match the recognition engine. Tanzil's terms ask that the text be reproduced verbatim, with Tanzil credited as its source and a link to tanzil.net. Do not change the text.

## Tilawa (`dev.tilawa:tilawa-android` 2.4.0)

MIT License, Copyright (c) 2026 yazinsai. https://github.com/yazinsai/tilawa. Full text: `licenses/MIT-Tilawa.txt`.

On first use the app downloads Tilawa's v2 listener model and its reference from tilawa.dev. The v2 model weights are released under **CC BY 4.0** and are trained on:

- tlog (`tarteel-ai/tlog`), by Tarteel, CC BY 4.0.
- `Salama1429/tarteel-ai-everyayah-Quran`, `azizbekphd/ikhlas_recitations`, `obadx/muaalem-annotated-v3`, `obadx/qdat`, `sobolev210/quran-recitation-errors`, MIT.
- `fawazahmed0/quran-audio`, CC0 1.0.
- `rabah2026/Quran-Ayah-Corpus`, `zaibihassan/Quranic-Recitation-Data`, Apache 2.0.
- Consented contributor recordings from tilawa.dev (not redistributed).

The architecture and training recipe come from k2-fsa icefall (Apache 2.0). Itqan does not use Tilawa's 0.x artifacts (NPL-1.2).

## HisnLabs Tajweed v2 (harakat check)

When the experimental harakat check is turned on, the app downloads `onnx/model-int8.onnx` (about 23 MB) from https://huggingface.co/HisnLabs/tajweed-v2 and runs it on the phone. The model and its code (https://github.com/HisnLabs/tajweed) are under the Apache License 2.0. Full text: `licenses/Apache-2.0.txt`. As its authors list:

- Base encoder: `tarteel-ai/whisper-base-ar-quran`, Apache 2.0.
- Teacher labels: `obadx/muaalem-model-v3_2`, MIT.
- Phonetizer: `obadx/quran-transcript`, MIT.

Itqan does not include the model file or HisnLabs' code. Its log-mel features and its comparison of the harakat with the Tanzil text are Itqan's own. Its authors note that the model is a practice aid and not a teacher's judgement.

## Mushaf page data: fawazahmed0/quran-api

`app/src/main/java/com/hazem/itqan/data/Mushaf.kt` lists the first ayah of each of the 604 pages and 240 quarters of the Madani Mushaf, generated from `info.json` of fawazahmed0/quran-api (https://github.com/fawazahmed0/quran-api), released into the public domain under the Unlicense. Only the page and quarter boundaries are used; the page text is drawn in the app's own font, not copied from a printed Mushaf's images or layout.

## Recitation audio: Islamic Network CDN

Listen and repeat streams one recording per ayah from the Islamic Network audio CDN (`cdn.islamic.network`, run by the alquran.cloud project, which offers it as an open CDN for apps to use). The audio is not bundled with the app; each ayah downloads the first time it plays and is kept in the app's cache. The recitations belong to their reciters and publishers; Itqan is free and plays them without changes.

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
