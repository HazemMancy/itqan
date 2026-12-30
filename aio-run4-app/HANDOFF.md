# itqan-aio run 4 in the app (for 1.16.0)

One streaming model for letters, harakat, shadda and vowel length (Hafs). It takes the place of the harakat models (run 3, Itqan v3,
HisnLabs). Hazem, Dec 30: two models only and no choice in Settings: Tilawa hears, itqan-aio checks the tashkeel. Tilawa stays: it places the reader and reports left-out and added words, as today.
Hazem asked for it in 1.16.0 (Dec 30, 2026).

## Files
| file | where it goes |
|---|---|
| `Aio4.kt` | `harakat/`: features, judge, follower, session. Pure Kotlin, needs only org.json |
| `Aio4Ear.kt` | `harakat/`: the model with ONNX Runtime (needs `java.io`/`ai.onnxruntime` only) |
| `aio4-ref.tsv` (4 MB, zips to under 1 MB), `judge3-nets.json` | assets |
| `Aio4Test.kt`, `vectors/` | unit tests; `AIO4_DIR` names the folder that holds these files |
| the model, in two parts (GitHub's limit is 100 MB a file) | downloaded by the app from our repo only, then joined: part1 followed by part2, 111,356,229 bytes in all |

https://raw.githubusercontent.com/HazemMancy/itqan/resources/harakat/aio-run4/aio-run4-stream-int8.onnx.part1 (56,000,000 bytes, SHA-256 `01f448b259fa9fd8633bbb9da40fc5f85ee73af4699aa486d3f1d6abe2a4fca0`)
https://raw.githubusercontent.com/HazemMancy/itqan/resources/harakat/aio-run4/aio-run4-stream-int8.onnx.part2 (55,356,229 bytes, SHA-256 `462427c5efbbea94eb82cad86d39dcdd848bdd4d0aaeff6953b65e0334c7d59f`)

Joined file, `aio-run4-stream-int8.onnx`: SHA-256 `0661ca912a8653c9d5c063d8ff31758f280290ca22ea56b7c219ec59299833c2`. Check it after joining. `HarakatModel.MAX_BYTES` is 60 MB today and must be raised.

## Use
```kotlin
val ear = Aio4Ear(modelPath, threads = 2)
val listener = Aio4.Listener(ear, Aio4.Session(ref, nets, listOf(2 to 13, 2 to 14), start = 0))
// on one worker thread, every microphone chunk (16 kHz mono floats, -1..1, any size), from the first one on:
for (a in listener.push(chunk)) show(a)      // a.surah, a.ayah, a.word (0-based), a.kind, a.expected, a.heard, a.endMs
listener.finish()                            // when the take ends: reads a second of quiet, gives the last alerts
ear.close()                                  // when the screen closes
```
- Give the session the ayahs the reader is about to say (the page, or the page and the next). Do not add the basmala: it is handled.
- `start` is the first word to be said, counted over all the ayahs. If the reader is elsewhere (Tilawa's place is more than 3 words from
  `session.position` for about 2 s), call `session.moveTo(index, ms)` with the time Tilawa first heard that word.
- `a.kind`: c letter, v / e haraka, o haraka on a letter that has none, g shadda left out, d letter doubled, m long vowel cut, l short vowel drawn out.
- Show an alert at once; it is final (there is no second check after the ayah). Hold it only if Tilawa places the reader in another ayah.
  A word Tilawa already marks as left out or added should not get a second mark.
- `strict = 0.5` in the session: about a third fewer false alerts, a little less caught. 0 is what the numbers below are for.
- Tajweed (qalqalah, ghunna, idgham, ikhfa) is NOT reported yet.

## Speed
A step is due every 0.24 s. Here: about 26 ms for the model on one thread, 0.4 ms for judging, 300 MB of memory. Not measured on any phone.
Please log the step time in `DelayLog`. If the steps cannot keep up (median over about 150 ms beside Tilawa), tell the model thread and Hazem before release; run 3's two files could serve such phones by themselves, with no choice shown.

## Must hold
1. `Aio4Test` passes (8 tests; `soundToAlerts` needs the model and a desktop ONNX Runtime, and skips itself without the model).
2. On a phone or emulator, the wav-like files in `vectors/` (`.s16`: 16-bit, 16 kHz, mono) through the whole app: no alert on the 18
   `right-*` files. They hold 2:13, 87:1-2 and 86:11-12 (the three false alarms on Hazem's phone) read by five reciters, and with the basmala.
   `people-*` files: the alerts in `vectors.json` whose score is over 1.5 (0.5 when `late`) must come. 8-bit arithmetic differs a little
   between processors, so scores can move by about 0.2.

## Measured, live as in this code (people and reciters not in training)
False alerts per 100 right words / mistakes caught of 100:
16 people 0.6 / 75. Learners of al-Ikhlas 0.4 / 60. Unseen reciters, clean 0.5 / 97. The same as a phone hears them 0.8 / 84.
78 minutes of recitation without a stop: false 0.5, 58 of 64 mistakes caught, never lost its place.
Half the alerts come within 0.4 to 0.8 s of the word's end, 90% within 2 s (audio time, without the phone's own computing).
Three false alarms of 1.15.0 (2:13:14, 87:1:3, 86:12:2): read right by 9 reciters, no alert.

## Limits to know
- Another ayah or talk instead of the text: about 4 alerts a minute (the guard in `Session` holds back most). Hence the check with Tilawa.
- One word said again at once can give an alert now and then (7 of 260 tries).
- Going back further than the start of the ayah before needs `moveTo`.
- Isti'adha was not tested.

## Licence, credit and notice
The weights are a fine-tuned, converted copy of `obadx/muaalem-fastconformer-base-v1`, under the Quran Muaalem License 1.0 (the version it had when
we took it; since Dec 27 its page says 1.1, which changes only paid access). The app must stay free of ads and ad tracking, carry the licence text,
credit obadx, and show this notice **before the model is first used and in About**, in Arabic and in the interface's language:

> هذا المعلّم القرآني نموذج ذكاء اصطناعي قد يخطئ؛ فهو للإعانة فقط ولا يُعتمد عليه، وليس بديلاً عن معلّمٍ مُتقِنٍ مُجاز؛ لأنّ القرآن لا يُؤخذ إلا بالمشافهة.
>
> This Quranic Teacher is an artificial-intelligence model that may make mistakes. It is intended for assistance only and must not be relied upon. It is not a replacement for a proficient, authorized teacher, because the Quran is only received through oral transmission (mushafahah).

The app has this notice (`HarakatNoticeDialog`), but only for the Itqan v3 choice: readers on run 3 have not seen it and must before this model runs.

For About and NOTICE.md: base model obadx/muaalem-fastconformer-base-v1 (QML 1.0). Trained further by Itqan on, CC BY 4.0: tarteel-ai/tlog,
greentechapps/user_recited_verses_full, nurlingo/quran-recitation-events, MuazAhmad7/Surah_Ikhlas-Labeled_Dataset, RetaSy/quranic_audio_dataset; and
tarteel-ai/everyayah. Phoneme text of the Quran: Tilawa (MIT). Test voices in `vectors/people-*`: WalawAya user study (CC BY 4.0).
