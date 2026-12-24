# itqan-aio run 3: package to try inside the app

For a test inside the app only. Hazem approved preparing and trying it (Dec 24, 2026), not publishing it.
Hafs only. Tilawa stays. The two old harakat models stay as they are.

## Files
| file | what |
|---|---|
| `aio-run3-full-int8.onnx` (26 MB) | hears the whole stretch; for the check after an ayah |
| `aio-run3-live-int8.onnx` (26 MB) | hears 0.32 s ahead at most; for alerts while reciting, and the second opinion after an ayah |
| `judge.py` | the judge to port (numpy only). It does not replace `Harakat.compare` for the old models |
| `reference/` | 28 clips: `audio/*.wav`, `logp/*.f32`, `reference.json` |
| `SHA256SUMS` | checksums of everything |

Both models: same input, output and 43 symbols as `HarakatModel.kt` feeds today: `LogMel`, 0.4 s of silence on each side,
input `mel` [1, 80, frames], output `logp` [1, frames/2, 43], output 0 the CTC blank. The numbers below hold for this feeding.

## The check after an ayah
1. Run both models on the same audio.
2. `word_scores` on each, then the plain mean of the two, per word (mistake, sureness).
3. mistake >= 0.905: wrong. Otherwise sureness >= 0.6: confirmed. Otherwise unsure: show nothing.

The words come from `app/src/main/assets/quran/quran-kfgqpc.txt`, not `quran-uthmani.txt`: the judge needs its sukoon and stop signs.
A letter with a sukoon is in the lattice but not judged (a missing qalqalah or a long ghunnah is not reported).

## Alerts while reciting (suggested, for trying)
A look every 0.2 s with the live model on the audio so far; drop the first 20 output frames (the lead silence) and those past the audio.
`live_scores`, then flag a word when its score is >= 0.97 in 2 looks running; never word 0.
Only another haraka or another letter. A sound left out is judged after the ayah. The check after the ayah has the last word.
Measured with audio up to 11 s from the ayah's start; the app keeps the last 8 s, so a shifted start needs its own check.

## Checking the port
1. Judge alone: `reference/logp/<clip>.<full|live>.f32` (float32 little endian, frames x 43, frames in the json) must give
   `mistake_sure.full`, `.live`, `.mean` within 0.001 and the same `verdict`. Use double precision inside.
2. `live` in the json: `live_scores` of the live model at those seconds; these need the model, so allow 0.05.
3. Whole way: the wav files through the app must give the same verdicts. Allow a rare flip near a threshold: 16-bit rounding alone
   changed 1 of 179 here.

## What was measured (these int8 files)
Ali Jaber and Hudhaify, not in our training: 988 fresh ayahs (9,815 words) and 230 fresh spliced harakat; people: 1,094 clips of
al-Ikhlas never trained on (3,897 right words, 233 mistakes, 146 of them the same word). The threshold came from an earlier set.

| after the ayah | this | app, HisnLabs | app, Itqan v3 |
|---|---|---|---|
| right words flagged: clean / noise / phone | 0.3 / 0.3 / 0.6 % | 0.1 / 0.1 / 0.7 | 0.1 / 0.2 / 0.5 |
| right words confirmed | 98.4 / 97.7 / 93.9 % | 96.7 / 94.4 / 77.3 | 96.4 / 93.7 / 83.0 |
| spliced harakat caught | 95.7 / 92.2 / 86.5 % | 94.8 / 90.4 / 73.9 | 94.8 / 91.3 / 82.6 |
| people's mistakes caught | 35.6 % | 6.9 | 5.6 |
| people's right words flagged | 1.3 % | 0.6 | 1.2 |

With the same judge at equal false flags: better than Itqan v3 in noise, equal on clean and phone.

Alerts while reciting (0.97, 2 looks; the setting was picked on this same data, so expect a little worse): 88 spliced
harakat, caught within 2 s: 82 clean, 76 phone, half of them 0.2 s after the word's end and 90% within 0.4 s. Right words ever
flagged while reciting: 1.07% clean, 0.86% phone (935 words). At 0.99: 79 and 68 caught, with about half the false flags or less.
The delay is audio time after the word's end and leaves out the phone's own computing time.

## Not measured
- Speed, heat, battery and memory on any phone, the Galaxy M52 included. Here, one thread: 0.03 s (full) and 0.04 s (live) per second
  of audio, so a check after an ayah costs about 2.4 times one model's.
- Whether looks every 0.2 s fit on the phone beside Tilawa. If not, look less often: the delay grows by the same amount.
- Alerts for real people's mistakes, for left-out sounds, and with the app's 8 s window.
- People's mistakes outside al-Ikhlas. HisnLabs' training data is unknown.
- Madd lengths and other tajweed: not judged here.

## Sources, for About
Weights go on from HisnLabs Tajweed v2 (Apache-2.0). Readings for training by uabbas79/quran-phoneme-w2v-bert (MIT). Recitations:
tarteel-ai/everyayah. People's recordings, CC BY 4.0: greentechapps/user_recited_verses_full, nurlingo/quran-recitation-events,
MuazAhmad7/Surah_Ikhlas-Labeled_Dataset (exact revisions in the prerelease real-work-v1, SOURCES.txt).
