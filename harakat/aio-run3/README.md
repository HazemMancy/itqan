# itqan-aio run 3: the harakat model files the app downloads

Hafs only. `aio-run3-full-int8.onnx` hears the whole stretch (the check after an ayah); `aio-run3-live-int8.onnx` hears
0.32 s ahead at most (alerts while reciting, and the second opinion after an ayah). Both take `mel` [1, 80, frames] and
give `logp` [1, frames/2, 43]. Package, judge and the 28 reference clips: branch `claude/aio-run3-app`, folder
`aio-run3-app` (HANDOFF.md). Checksums: SHA256SUMS.

Sources: the weights go on from HisnLabs Tajweed v2 (Apache-2.0). Readings for training by uabbas79/quran-phoneme-w2v-bert
(MIT). Recitations: tarteel-ai/everyayah. People's recordings, CC BY 4.0: greentechapps/user_recited_verses_full,
nurlingo/quran-recitation-events, MuazAhmad7/Surah_Ikhlas-Labeled_Dataset (exact revisions in the prerelease
real-work-v1, SOURCES.txt).
