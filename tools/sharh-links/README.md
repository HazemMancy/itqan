# How the sharh v6 links were made

`.github/scripts/sharh6/entries.tsv.gz` and `links.tsv.gz` are the result of the scripts here: which stretch of which commentary
explains which hadith. The workflow `sharh6.yml` builds the packs and the app's index from those two tables alone; the scripts
are kept so that every decision can be read and repeated. They were run once, in a scratch folder (`/home/claude/w`), with the
sources of `.github/scripts/sharh6/sources.txt`, al-Mizzi's Tuhfat al-Ashraf (on the branch `resources`), the app's hadith
databases and the packs sharh-v4, sharh-v5 and isnad-v9.

## Why hadiths had no sharh

The v4 packs hold only what each commentary prints under the hadith's own number. The Fath al-Bari text prints about 5,000 of
al-Bukhari's 7,500 numbers, because Ibn Hajar explains a repeated hadith in one of its places; al-Nawawi explains the narrations of
a chapter together; the commentaries on the Sunan pass over narrations they have already explained. Musnad Ahmad, al-Darimi, the
40 Qudsi and al-Dehlawi's 40 had no commentary at all.

## The order of the work (`run_all.sh`)

1. `own_all.py`, with `irshad.py`, `docs*.py`, `tuhfa_rest.py`, `suyuti.py`, `bab.py`, `muslim_ch.py`: another commentary on the
   same book, matched by number *and* wording. `muslim_place.py`: Muslim repeats a hadith in another chapter under its first
   number; the chapter where the hadith stands comes first.
2. `ents.py`: the commentator's words alone. The hadith book printed at the top of the page, footnote marks, editors'
   cross-references and a modern centre's additions are taken out.
3. `cross2.py`, `decide2.py`: the same hadith in another place or book. A pair needs its wording (weighed by how rare the words
   are) *and* its Companion or the men of its chain; the Companion comes from Tuhfat al-Ashraf for the six books, from the Musnad's
   own arrangement, or from the text. The rules were measured against al-Mizzi's own grouping (97 to 100 in 100 right) and a rule
   below that was dropped. A chain that ends "the like of it" is linked only to the narration it points to.
4. `fathx.py`: for a gap of al-Bukhari, the place in Fath al-Bari where Ibn Hajar explains that hadith.
5. `links.py`, then `wide.py`: a second look at what is still without a commentary, for the same Companion, comparing the words
   shared whatever their order. Its limits come from reading its links in bands. `nasai_read.py`: al-Nasa'i's last hadiths, read one
   by one.
6. `rabbani.py` to `rabbani4.py`: al-Fath al-Rabbani, Musnad Ahmad's own commentary, from the typed copy in
   `rabbani-source.txt`. Each note is matched to its hadith by the chain it opens with and the hadith printed above it, up to
   where al-Sa'ati's own work ends (vol. 22, p. 212). Notes with gaps in the typed copy are left out. `rab_sib.py`: the Musnad's
   repeats of a hadith he explains.
7. `nopair.py`: pairs read by eye and refused (about 900 of the weakest pairs were read), with the commentary shown instead.
8. `tail.py`: a last look at what is left, for the same Companion and the same man telling it from him. All 696 links it gave were
   read by eye and 15 refused. Where the same words
   come from another Companion (`OTHER` in `nopair.py`, read by eye) the app says so.
9. `links.py` again and `pack6.py`: the tables.

10. `sahabi.py`: a second reading of the finished links, made after a sample of 46 turned up a wrong one (al-Nasa'i 1266). The
    cause was in `cross2.py`: once the text is folded, the preposition "على" is written like the name "علي", so almost any two
    texts seemed to name the same Companion. `sahabi.py` settles the Companion of both sides afresh, strictly (al-Mizzi's index, the
    Musnad's sections, the name in the text, the chain), and what it could not settle was read:

    | What was read | Links | Wrong | Same words, another Companion |
    |---|---|---|---|
    | Companion differs or is not settled | 882 | 13 | about 320 |
    | Companion settled by a shared name only (all looked through) | 926 | 1 | 27 |
    | Chain settles it, no name (the ones not plain at sight, about 560 of 807) | 560 | 0 | 2 |
    | Weakest wording, 1 to 200 | 200 | 16 | |
    | 201 to 500 | 300 | 6 | 2 |
    | 501 to 820 | 320 | 5 | |
    | 821 to 1100 | 280 | 0 new | |
    | Drawn at random above that (18,075 links) | 175 | 0 | |
    | Drawn at random, 90% of the words shared (9,381 links) | 121 | 0 | |
    | Drawn at random, one entry of al-Mizzi (2,016 links) | 60 | 0 | |

    The wrong ones are in `BADY` and `REP2` (what stands there now), the relabelled ones in `OTHER`.

11. The whole set again, from the commentary's side (`etext.py`, `sig*.py`; applied by `text_check` in `links.py` from `textadd.py`
    and `textlinks.json`). Each commentary passage quotes the words it explains. Those words are taken out of the passage and
    weighed, by how rare they are, against the hadith it is linked to and against every other hadith. A link stands when the
    passage itself shows that it explains that hadith; everything the check could not show was read by eye.

    The check was tried first on the 41 wrong links of step 10 (it caught all of them) and on wrong links planted within the same
    chapter (it caught about 99.5 in 100).

    | Hadiths with a commentary | |
    |---|---|
    | Shown by the check | 35,971 |
    | Not shown by the check, read | 3,046 |
    | Added in this step, all read | 799 |
    | Total | 39,816 |

    What it found: 8 hadiths with a wrong commentary, 27 with a second passage that was not theirs, 20 in Abu Dawud and the
    Muwatta on the neighbouring section (the copy of the commentary lacks theirs, or prints the next hadith at the end of the
    section). Two of the 8, and 12 of the 27, were short texts that only say "the like of it", matched on those very words to
    another such text (three of this step's own new links were too). The check does not always catch these, so all 2,030 texts of
    that kind were compared with the hadiths before them and the 492 left open were read. Four links came off with nothing in their place.

    22,914 hadiths open their own book's commentary. 16,902 open another book's, which the page names: 16,141 the same hadith,
    761 the same words from another Companion.

12. All of it once more, looking for what step 11 lets through (the numbers in step 11 are from before this step).
    - `second.py`: plain words in their order, the Companion, and the hadiths standing beside it, with none of step 11's weights.
      About 3,400 links on which the two checks differ were read: 13 passages were not the hadith's.
    - All 803 texts that only say "the like of it" were read against the hadith they point back to: 21 stood on the one before (`FIX`, `LIKE`).
    - The label "the same words from another Companion" was read wherever the Companions could not be shown to agree: the passages
      were right, 123 labels said "another" of the same man and 9 the reverse (`ISSAME`, `ISTEXT`).
    - The hadiths still without a commentary: the nearest 1,100 read beside the closest hadith that has one (`GROUP4`).
    - `owncheck.py`: does the passage speak of the words the reader has in front of him, or of another part of a longer version, or only of
      who else has the hadith? 967 did not; `review3.json` holds what stands there now. 435 hadiths of the Musnad keep al-Fath al-Rabbani's
      own note though it only names sources, and are counted apart. 94 long texts with a word or two explained got a second, fuller passage;
      about 580 others still have only that (right hadith, short gloss; about 80 of these read here).
    - 300 links to a commentary written elsewhere, drawn at random at the end and read: no wrong hadith, one passage on another part of the text.

    | | |
    |---|---|
    | Hadiths that had no commentary before 1.12.1 | 45,787 |
    | Now with one | 40,146 |
    | of them, their own book's | 22,310 |
    | of them, another book's, the same hadith | 16,956 |
    | of them, the same words from another Companion | 880 |
    | (of the 40,146, only sources named) | 435 |
    | Nothing confirmed | 5,641 |

`reviewed_*.txt` and `muslim_ch.py` hold what was read and settled by eye, `sample.py` and `sample2.py` print random links with
the hadith and the commentary side by side for reading, and `compcheck.py` and `compmus.py` compare the Companions afresh.
A hadith with nothing confirmed is in the index as "none", and the app says so.
