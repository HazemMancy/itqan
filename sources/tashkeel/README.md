# Tashkeel of Musnad Ahmad and Sunan al-Darimi

`more-tashkeel-v1.jsonl.gz`: one JSON line per hadith of the pack hadith-more-v1 (ids from 100001), `{"id", "text"}`,
the text of hadith-more-v1 with vowel marks added. Letters, words, punctuation and spacing are those of hadith-more-v1
exactly; the workflow `.github/workflows/hadith-tashkeel.yml` checks this before it builds hadith-more-v2.

How the marks were made:

1. Itqan's own vowelling of the whole text with the CATT model (Abjad AI, https://github.com/abjadai/catt, Apache 2.0):
   the encoder-only model for every hadith, and for al-Darimi also the encoder-decoder model on short windows around
   the words where the first vowelling disagreed with the copy below.
2. Each word was compared letter by letter with a vowelled copy of the same book in circulation (the hadith
   encyclopedia text of Islam Ware). A mark is kept only where that copy has the very same mark on the same letter of
   the same aligned word. Where the two disagree on the last letter only, the last letter is left bare and the rest
   kept; where they disagree on any other letter, the whole word is left bare. The copy itself is not part of this
   repository or of the app.

Musnad Ahmad: 1,573,605 words, 94.3% with all their marks confirmed, 3.2% with all but the last letter, 2.5% bare.
Sunan al-Darimi: 173,600 words, 89.8% with all their marks confirmed, 3.9% with all but the last letter, 6.3% bare.
