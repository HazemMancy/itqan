# Tashkeel of Musnad Ahmad and Sunan al-Darimi

`more-tashkeel-v2.jsonl.gz` (used by hadith-more-v2; `more-tashkeel-v1.jsonl.gz` is the first pass, kept for the record):
one JSON line per hadith of the pack hadith-more-v1 (ids from 100001), `{"id", "text"}`, the text of hadith-more-v1 with
vowel marks added. Letters, words, punctuation and spacing are those of hadith-more-v1 exactly; the workflow
`.github/workflows/hadith-tashkeel.yml` checks this before it builds hadith-more-v2.

How the marks were made:

1. Itqan's own vowelling of the whole text with the CATT model (Abjad AI, https://github.com/abjadai/catt, Apache 2.0):
   the encoder-only model for every hadith, and for al-Darimi also the encoder-decoder model on short windows around
   the words where the first vowelling disagreed with the copy below.
2. Each word was compared letter by letter with a vowelled copy of the same book in circulation (the hadith
   encyclopedia text of Islam Ware), in the reference hadith that shares most of its wording (a word aligned there is
   settled there alone). A mark is kept only where that copy has the very same mark on the same letter of the same
   aligned word. Where only our vowelling has a mark, the letter is left bare, as in the copy. Where only the copy has
   a mark, the letter is left bare, except two marks the spelling itself settles: the kasra under إ and the sukun on
   the letter after a word-opening hamzat al-wasl (not the last letter). Where both have marks and they differ on the
   last letter, the last letter is left bare; on any other letter the whole word is left bare (where our mark is a
   shadda alone and the copy has the shadda with a vowel, the shadda is kept).
3. A word the copy lacks altogether (such as "قال" between the narrators of a chain, or "رضي الله عنه") is vowelled
   only where the vowelled copies of the nine books (Islam Ware) vowel that spelling one way in at least 30 places
   (writings with some marks left out count as the same; stray writings may be at most 1 in 1000) and our vowelling
   gives exactly that; where the copies agree on all but the last letter, the last letter is left bare.

The copies used for checking are not part of this repository or of the app.

Musnad Ahmad: 1,573,605 words: 95.4% exactly as the copy vowels them, 2.8% with some marks left out (mostly the last
letter), 1.7% bare. Sunan al-Darimi: 173,600 words: 94.4%, 3.8% and 1.7%.
