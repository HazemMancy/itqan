# Itqan adhans (v2)

Two adhan recordings that Itqan offers as a built-in choice for prayer alerts, and from Itqan 1.12.0 the default for
every prayer. The app downloads them from this folder and checks each file's size and SHA-256 before it plays it. The
v1 adhans (../v1) stay available in the app as a choice.

| File | In the app | Use | Length |
|---|---|---|---|
| adhan-fajr.mp3 | أذان الفجر / Fajr adhan | Fajr | 5:22 |
| adhan-salawat.mp3 | أذان الصلوات / Adhan for the other prayers | Dhuhr, Asr, Maghrib, Isha | 4:20.6 |

## Where they come from

Both recordings were supplied by Itqan's developer, Hazem ElMancy, on 23 December 2026, who takes responsibility for
their licence. No muezzin's name is shown in the app.

## What was changed

- adhan-salawat.mp3 is the supplied file, byte for byte (MP3, 44.1 kHz stereo, -13.4 LUFS, peak -0.9 dBFS).
- adhan-fajr.mp3 is the first 5:22 of the supplied Fajr file, as Hazem asked: the MP3 frames were copied without
  re-encoding (ffmpeg -c copy -t 322) and the encoder tag dropped, so the sound is unchanged. The cut falls in the
  fading reverb before a pause (about -50 dB at 5:22). The kept part peaks at -6.2 dBFS with no clipping and measures
  -18.1 LUFS (MP3, 48 kHz stereo).
- original/adhan-fajr.mp3 is the supplied Fajr file, byte for byte (5:57.6), kept for reference.
