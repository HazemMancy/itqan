# إتقان · Itqan

تطبيق أندرويد مجاني بلا إعلانات لتلاوة القرآن الكريم وحفظه. يستمع إلى تلاوتك على هاتفك، ويتابعها كلمة بكلمة، وينبّهك إلى مواضع الخطأ.

A free, ad-free Android app for reciting and memorizing the Holy Quran. It listens to your recitation on your phone, follows it word by word and points out mistakes.

**Developer:** Hazem ElMancy · [LinkedIn](https://www.linkedin.com/in/hazemmancy) · [Facebook](https://www.facebook.com/share/1d8VQej3cJ/)

## Features

- **Today:** your daily wird (the next portion to memorize) and the reviews due today.
- **Recite:** the Mushaf text lights up as you recite; a gentle gold underline marks a word you got wrong.
- **Hide mode:** ayahs stay covered until you recite them from memory, with a hint for the first word when you need it.
- **Review:** spaced repetition (easy, okay, hard) so memorized portions come back before they fade.
- **Progress:** surahs memorized, solid ayahs, days recited and progress in each of the 30 juz.
- **Daily reminder** at a time you choose.
- **Arabic interface by default** (right to left), with English in Settings. The Quran text is always Arabic (Hafs from Asim).
- **Private:** recitation is recognized on the phone by [Tilawa](https://github.com/yazinsai/tilawa). Audio never leaves the device. Anonymous Tilawa usage counts are off unless you turn them on.
- **Built-in updater:** checks this repository's GitHub releases, downloads the new APK with progress, verifies its SHA-256 and opens Android's installer.

## Install

1. Open the [latest release](https://github.com/HazemMancy/itqan/releases/latest) on your phone and download `itqan-<version>.apk`.
2. Open the file. Android asks once to allow installs from your browser or file manager.
3. On first use of Recite, Itqan downloads its recognition model once (about 35 MB). After that it works offline.

Android 8.0 (API 26) or newer, ARM phones (arm64-v8a, armeabi-v7a).

## Updates

Settings → Updates → Check for updates, or let Itqan check automatically (twice a day at most). When a newer release exists, Itqan shows what's new, downloads the APK, checks it against the `.sha256` file published with the release and hands it to Android's package installer. Android installs it only when it is signed with the same key as the installed app.

## Build

```
./gradlew testDebugUnitTest assembleDebug
```

Needs JDK 17 and the Android SDK (compileSdk 35). A release build is signed when these environment variables (or a `keystore.properties` file in the project root with `storeFile`, `storePassword`, `keyAlias`, `keyPassword`) are present:

```
ITQAN_KEYSTORE_FILE  ITQAN_KEYSTORE_PASSWORD  ITQAN_KEY_ALIAS  ITQAN_KEY_PASSWORD
```

See [RELEASING.md](RELEASING.md) for publishing a new version.

## Project layout

- `app/src/main/java/com/hazem/itqan/data`: Quran text, the memorization plan, spaced repetition and storage.
- `.../recite`: the Tilawa engine and a recitation session.
- `.../update`: the GitHub release updater and installer.
- `.../reminder`: the daily reminder.
- `.../ui`: Jetpack Compose screens.
- `app/src/main/assets/quran/quran-uthmani.txt`: the Quran text, one ayah per line (`surah|ayah|words`).

## Credits and licenses

Itqan's code is under the [MIT License](LICENSE). It is built on other people's work; see [NOTICE.md](NOTICE.md):

- **Quran text:** [Tanzil](https://tanzil.net) Uthmani text, reproduced verbatim. Please keep it unchanged and keep the credit to Tanzil.
- **Recognition:** [Tilawa](https://github.com/yazinsai/tilawa) (MIT); its v2 models are CC BY 4.0.
- **Accurate check (optional):** a converted [Quran Muaalem](https://huggingface.co/obadx/muaalem-model-v3_2) model, under the Quran Muaalem License 1.0 ([licenses/QML-1.0-QuranMuaalem.txt](licenses/QML-1.0-QuranMuaalem.txt)). *This Quranic Teacher is an artificial-intelligence model that may make mistakes. It is intended for assistance only and must not be relied upon. It is not a replacement for a proficient, authorized teacher, because the Quran is only received through oral transmission (mushafahah).* هذا المعلّم القرآني نموذج ذكاء اصطناعي قد يخطئ؛ فهو للإعانة فقط ولا يُعتمد عليه، وليس بديلاً عن معلّمٍ مُتقِنٍ مُجاز؛ لأنّ القرآن لا يُؤخذ إلا بالمشافهة.
- **Fonts:** Amiri Quran and IBM Plex Sans Arabic (SIL Open Font License 1.1).
