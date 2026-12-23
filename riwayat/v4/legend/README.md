# Colour key of the riwayat Mushafs (Itqan 1.12.1)

The words of each riwaya Mushaf that differ from the Complex's Hafs Mushaf (the `diff` table of the packs) are sorted
into the kinds of the colour key of Shaykh Ahmad Isa al-Ma'sarawi, *al-Kamil al-Mufassal fi al-Qira'at al-Arba'at
'Ashar*, printed around the colour-coded teaching Mushaf of the qira'at, p. 4 (short quotation, with attribution):

| Code | Colour | The book's words |
|---|---|---|
| R | red | الأصول والفرش |
| B | blue | النقل والسكت |
| G | green | التقليل والإمالة |
| P | pink (بمبي) | الإبدال |
| V | violet (بنفسجي) | الإدغام الصغير والكبير |
| N | grey | not the book's: silat al-mim and madd, which the book leaves uncoloured ("ولم يشذ عن هذا إلا صلة الميم والمد"); Hazem's choice, 23 Dec 2026 |

The book's gold and pistachio (idgham without/with ghunna at waw, ya, lam and ra) never come up in these seven riwayat;
its grey and navy are for shadh readings, which the app does not show.

How a word's kind is found (`classify.py`): its letters are compared with the Hafs word, and each difference is read by
the dabt signs that the Complex explains at the end of its riwaya prints ("اصطلاحات الضبط"; Warsh print 1428 PDF pages
563-567, al-Duri print pages 619-624): a dot under a letter in place of its fatha is taqlil or imala; a dot in place of
a hamza is tas-hil without a vowel and ibdal with one (the Mashriqi prints write that dot as U+06DF); a hamza written
as a madd letter is ibdal; a Maghribi word starting with a bare alif carrying the hamza's vowel, or a sukun that takes
a vowel before a dropped hamza, is naql; a shadda across two words or two letters, with the first letter losing its
vowel, is idgham; a dropped hamza is isqat (usul); the sila of ha is usul; any change in the letters is farsh; any other
change of vowel is red. As on the book's p. 5, the letter of the rule is coloured with its vowel, both letters of an
idgham, and a word with farsh in its letters in full. A word whose writing alone differs, with the same reading, is not
coloured ("-"): the hamza seat of يستأذن in Qalun, لقاءي, وألو written وأن لو (72:16), أن لن written ألن (73:20), and an
idgham that Hafs reads too, only marked differently (a nun sakina before يرملون, a lam before ra, فرطت، بسطت، أحطت).
The idgham after Hafs's sakt in بل ران (83:14) is the others' reading, so it is coloured. Low dots (U+06EA, U+06ED,
U+065C) are imala only before an alif or ya (or on the alif itself, or in a muqatta'a); elsewhere they and the high dot
(U+06EC) mark ikhtilas or ishmam (usul, red). The Mashriqi prints and Qalun write the dot of tas-hil as U+06DF.
Words whose Hafs counterpart is not one word at that place were settled by hand (`OVERRIDE` in classify.py).

`gen.py PACKDIR OUTDIR` rebuilds `riwayat_colours.tsv` (the app's `assets/mushaf/riwayat_colours.tsv`, header added by
hand) from the packs (Warsh, Qalun, al-Duri, al-Susi, Shu'ba v4; al-Bazzi, Qunbul v2). `counts.json` has the counts per
riwaya and kind. The colours were checked with a colour-blindness simulation and for 3:1 contrast on the cream page, the
dark page and the black night page.
