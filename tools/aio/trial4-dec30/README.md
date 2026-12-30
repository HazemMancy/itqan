# Last training trial (Dec 30, 2026): failed, so there is no Kaggle run

**What was different.** Earlier trials taught the ear to write down what was said, or to copy a teacher. Here the ear is taught by the judge's own
answer (`k8post.py`: judge3.post with gradients, equal to it to 1e-14), on real recitation only: learners' mistakes marked by teachers (Ikhlas, four
people of five), and right recitation asked about a changed text. Run 4's upper 9 layers; the lower 8 kept. Run 4 itself holds the rest in place.

Same words, one limit for all four sets, judge 3's nets as they are. Mistakes caught of 100 at 1% false over all, false per 100 in brackets:

| | 16 people | Ikhlas learners | phone | clean | learners' qalqalah at 5% false | no-ghunna AUC |
| --- | --- | --- | --- | --- | --- | --- |
| run 4 | 82.4 (.68) | 70 (1.22) | 93.1 (1.30) | 96.6 (.75) | 52.9 | .965 |
| 160 steps, 3e-5 | 78.7 (.68) | 68 (1.59) | 91.4 (1.16) | 96.6 (.55) | 52.9 | .963 |
| 320 steps, 2e-4 | 80.3 (.64) | 66 (1.59) | 91.4 (1.09) | 96.6 (.65) | 53.5 | .959 |

At .5% false the falls are larger (16 people 75 -> 65 and 57). With the study's own people added to training (one fold of four people, too small to
weigh): 91.7 -> 87.5. Judge 2's bare rule on the first one shows no gain either, but for Ikhlas (34 -> 46, mostly one word).
Not done: judge 3's nets fitted again to the taught ear, so part of the fall may be theirs. The gates: 1 not proven, 2 failed, 3 and 4 not reached.
With the three of this morning (`trials-dec30`), six small trainings of four recipes, none better than run 4.

**Why.** (`miss.py`) The left-out rules that run 4 misses are missed by run 4 in long blocks and by the base too, on the same clips (no-ghunna: users 2,
13, 14; qalqalah in 85:3: users 1, 13, 14). The three are related, so this suggests, and does not prove, that the mistake can hardly be heard there.

**What needs no training**
- Tajweed (`taj.py`, whole clips, 16 people, 1% of right places flagged): caught 16 of 16 for each of iqlab, ikhfa, idgham with ghunna, mutajanisain,
  mutaqaribain; ikhfa shafawi 14, qalqalah 13, no-ghunna 11: 118 of 128. False .2 to 1 per 100 words. Idgham shafawi 0 of 16 (no place for it in the judge
  yet), plain madd 2 of 16. Limits were set on the same right clips; live not measured.
- Skipped words (`skip.py`, run 4's ear and our follower, looks every .24 s, really cut sound): told 78 of 100 (one word 31 of 44, two words 47 of 56),
  .84 s after the next word begins (median), 90% under 1.9 s, worst 3.1; 1 false in 4,522 right words. The phone's own time comes on top.
