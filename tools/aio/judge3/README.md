# Judge 3 and the follower (Dec 30, 2026)

The ear is run 4's best weights (`aio-run4-best.pt`, release aio-run4), read in blocks of 0.24 s; `xp.py` writes it as an int8 streaming file.
Two parts decide what to tell the reciter:

- `judge3.py`: judge 2's places (letter, haraka, shadda, length, tajweed) with two places more (a letter merged inside a word, a last vowel
  drawn out). Three small nets (`judge3-nets.json`, 48 units) weigh each place from its surroundings.
- `fol.py`: where the reciter is, word by word, over a passage; sees skipped words and returns.

The nets learnt from right recitation (people and readers) whose EXPECTED text was changed, so the mistakes are natural sound, and from the
teacher's marks of the Ikhlas set (CC BY 4.0) for four people out of five. Tests: the fifth person, 16 people of the WalawAya study
(CC BY 4.0), unseen readers clean, in noise and on phone sound, RetaSy (CC BY 4.0).

The very same words judged by both, one limit for all sets (1% false over all), false per 100 right words / mistakes caught of 100, app 1.15.0 -> this.
`final.py`, after an independent audit that found a wrong app baseline and twins of RetaSy test clips in training (both fixed):

| test | app now | this | 95% of the difference |
| --- | --- | --- | --- |
| 16 people (188 mistakes) | 1.6 / 70 | 0.7 / 82 | 4 to 21 |
| 16 people, words by a tajweed mistake counted too | 1.5 / 70 | 1.4 / 82 | 4 to 21 |
| Ikhlas learners kept out (50, of which 35 one word) | 0.9 / 48 | 1.3 / 70 | 9 to 36 |
| phone sound, clips never looked at (172) | 1.4 / 88 | 1.6 / 91 | -1 to 7 |
| clean, clips never looked at (172) | 0.5 / 98 | 0.7 / 97 | -4 to 2 |
| noise (58) | 0.6 / 95 | 0.7 / 95 | -5 to 5 |
| RetaSy, right from wrong (AUC) | .735 | .730 | |

So: a sure gain on people, a tie on the rest. At a 0.5% limit phone is 85 -> 81 (-9 to 3).

Follower on really cut sound (`folsound.py`, `folsweep.py`; 160 cuts each): one word left out is told, at the word or its neighbour, 75%;
two words 96%; the very words named only about 30%; a word said twice never taken for a missed one 99%; false "missed" 0 to 0.2% of words.
The weights were chosen on these cuts.

Live (`live3.py`): a word is judged 0.12 s after its end (alert over 1) and again when the next word is over (alert over 0).
`vectors.json` holds inputs and outputs to check a port against. The reference text is Tilawa's (MIT). Judge 2's design was tuned while
looking at the 16 people, so that row is a little optimistic; live word ends came from the whole clip, so live delays are optimistic.
