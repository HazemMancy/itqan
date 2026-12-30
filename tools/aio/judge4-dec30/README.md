# Judge 4 (Dec 30): better alerts with no new recordings

Live rule, false alerts per 100 right words / mistakes caught of 100, same words, package of 1.16.0 -> new:

| Set | package | 1. isti'adha + 2. stops | + 3. word limits |
|---|---|---|---|
| 16 ordinary people | .64 / 77.9 | .64 / 77.3 | .52 / 84.0 |
| Ikhlas learners kept out | .38 / 60 | .47 / 60 | .75 / 60 (4 more false of 1,066) |
| clean | .45 / 96.5 | .31 / 96.5 | .22 / 96.1 |
| phone | .80 / 84.3 | .76 / 84.3 | .76 / 86.1 |
| 122 Libyan readers, no labels | .64 | .64 | .73 |
| long recitation, 3-4 h, two readers | 2.40 | 1.66 | 1.40 |

1. **Isti'adha** (rec3.py): followed, never judged. Without it, 200 clips with isti'adha and basmala before them gave 211 false alerts in 1,759 words; with it 10 (one voice's prelude). Starts in mid-ayah too: 189 -> 18 of 2,436.
2. **Stops inside an ayah** (rec2.py): after .72 s of nothing the stopped form of the word is accepted, unless a vowel was sounded after the last letter. Cost: a wrong last haraka with a made stop after it is caught 108 of 130 (package 116).
3. **Word limits** (plc.py, plcev2.py): the best score four professional readers got at each place of the text moves that place's limit. Table made only for the tests' ayat; the app needs the whole Quran (about 3-4 hours of reading here). Limit t 1.80, kinds d and l lowered.

Independent review: figures confirmed, no test reader in the table; with settings chosen on half the people and measured on the other half the 16 people still gain 4-6. Its two faults (wrong last haraka before a stop was lost altogether; mid-ayah starts) are fixed above and re-measured with its own test; the fixed code was not reviewed a second time.

Long recitation (nurlingo events, CC BY 4.0): marks are letters only and mostly not in the sound. Of 108 marked substitutions checked by two related ears, 65 are not there, 31 can't be told, 12 are, 7 of them caught. So no training trial. Some of the remaining false alerts look like true haraka mistakes nobody marked.

Tried without gain: a detector on the ear's inner layers (hid, hfeat, hnet, hev, hev2; only learners' qalqalah 53 -> 64 at 5% false), settling on the reader's own level (adapt). Not tried: synthetic voices, since three trainings on made mistakes lowered the results.
