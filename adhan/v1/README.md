# Itqan adhans (v1)

Two adhan recordings that Itqan offers as a built-in choice for prayer alerts. The app downloads them from this folder and checks each file's size and SHA-256 before it plays it.

| File | In the app | Use |
|---|---|---|
| adhan-fajr.mp3 | أذان الفجر / Fajr adhan | Fajr |
| adhan-salawat.mp3 | أذان الصلوات / Adhan for the other prayers | Dhuhr, Asr, Maghrib, Isha |

## Where they come from

Both recordings were supplied by Itqan's developer, Hazem ElMancy, on 18 December 2026. He states that the page he took them from gives explicit permission to redistribute them, and he takes responsibility for that. No muezzin's name is shown in the app, at his request.

## What was changed

- adhan-salawat.mp3 is the supplied file, byte for byte.
- adhan-fajr.mp3 is the supplied Fajr file with its volume lowered by 8 dB and nothing else changed. The supplied file was encoded too loud: its decoded samples reach 1.20 times full scale (+1.6 dB), and 2.4% of them are above full scale, so a phone would clip them and the adhan would sound distorted. After the change it peaks at 0.46 of full scale and measures -11.6 LUFS, the same loudness as adhan-salawat.mp3. Re-encoded with LAME at 128 kbps, 48 kHz stereo; length unchanged (252.9 s).
- original/adhan-fajr.mp3 is the supplied Fajr file, byte for byte, kept for reference.
