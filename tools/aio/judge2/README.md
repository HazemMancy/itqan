# itqan-aio 4: groundwork (Dec 26, 2026)

- `fctorch.py`: obadx/muaalem-fastconformer-base-v1 (streaming, QML 1.0) in plain torch, equal to its LiteRT file (1e-5). `fcm.py` runs the LiteRT file.
- `judge2.py`: the known text as it is said joined up, with a place for letter, haraka, shadda, long vowel, and tajweed (merge, iqlab, ikhfa, qalqalah).
- `follow.py`, `loc.py`: finding the place over the whole Quran from sound alone.
- Test sets built by `wa.py` (walaw-aya user study, CC BY 4.0: 16 people, right and wrong on purpose, never for training), `retasy.py` (RetaSy, CC BY 4.0, labelled people never for training), `sob.py` (sobolev210, MIT; marks too noisy).
- `j2t.py` + `j2r.py` score, `lim.py` limits chosen on one set and scored on the other.
Paths are those of the working machine (/home/user/w).
