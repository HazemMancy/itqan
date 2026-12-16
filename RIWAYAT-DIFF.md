# Words read differently from Hafs in the riwayat Mushafs

A riwaya Mushaf in Itqan colours the words that its text writes differently from Hafs. This file says how those words
are found. The code is `.github/scripts/riwayat_diff.py`; `.github/scripts/riwayat.py` runs it when it builds the packs
(`riwayat/v2` on the branch `resources`).

## The two texts

Both texts are the King Fahd Complex's own Unicode texts, kept whole in our repository (branch `resources`,
`sources/kfgqpc/qpc-fonts`):

- Hafs: `UthmanicHafs_V22/UthmanicHafs v22.docx`
- the riwaya: its own Word file in the same folder (Shu'ba V20, Warsh V21, Qalun V21, al-Bazzi V20, Qunbul V20,
  al-Duri V20, al-Susi V20)

Nothing else decides a colour: no list of qira'at differences, no other book, no guess. A word is coloured only where the
Complex's riwaya Mushaf and the Complex's Hafs Mushaf write it differently.

## How the words are paired

Each surah's words are paired in order. Two words pair when their letters (without vowels and signs) are the same; where
letters differ the words still pair one to one when the stretch of differing words has the same length in both texts.
Where it doesn't (a word added or dropped, two words read as one), every riwaya word of that stretch shows all the Hafs
words of the stretch. Hafs words the riwaya doesn't have are shown on the riwaya word that follows them. A riwaya word
Hafs doesn't have says so.

Al-Fatiha: Hafs counts the basmala as the surah's first aya, Warsh, Qalun, al-Duri and al-Susi don't (their Mushafs
print it above the surah); that is not marked.

## Kinds

- Letters (red): a letter is added, dropped or changed (hamza included: a hamza dropped by naql or ibdal, eased, or two
  hamzas read otherwise), or the words don't pair one to one.
- Vowels and signs (blue): the letters are the same and a vowel, shadda, tanween or another reading sign differs
  (madd, sila of the pronoun and of mim al-jam', imala and taqlil, tasheel, ishmam).

## Differences that are only in the writing

These are taken away before comparing, because the two Mushafs write the same reading in two ways. The Warsh and Qalun
Mushafs use the Maghribi signs of dabt, the others the Mashriqi signs (as the Complex's own description of its riwayat
Mushafs says), so most of these come from Warsh and Qalun.

1. Pause signs (ۖ ۗ ۘ ۙ ۚ ۛ ۜ), the hizb sign ۞, the sajda sign ۩ and the line over the sajda words (U+06E4; all 26
   uses in the Hafs text are on the sajda words), and tatweel.
2. Hamzat al-wasl: the Hafs Mushaf prints the wasla sign (ٱ), the others the vowel it starts with when one begins with
   it. It is not read when the word is joined to the one before.
3. The forms of the same letter: ٱ and ا, the dagger alef and ا, ے and ى and ي, the hamza above or below and ء.
4. Tanween read with iqlab: Hafs prints a vowel and a small meem, the others the tanween and the meem; the high
   (U+06E2) and the low (U+06ED) small meem are both the iqlab sign.
5. The lam of الله and of الذي، التي، الذين: the Maghribi dabt leaves it bare where Hafs prints shadda and fatha.
6. The small rectangular zero (U+06E0, a letter not read in wasl) where one Mushaf prints it and the other doesn't, and
   nothing else differs.
7. Idgham of nun sakina and tanween into ي ر م ل و ن, read alike in all seven riwayat: Hafs prints no shadda on the
   second letter after tanween, the Maghribi dabt does.
8. The opening letters of surahs (الم، حم، كهيعص...): the Maghribi dabt prints vowels, hamza and shadda on them that
   Hafs leaves out, for the same reading. Only an imala or taqlil sign on them is marked.

## What this does not claim

The colours show where the Complex's two Mushafs differ, and the tap shows the two texts. They don't name the rule of the
riwaya. The verse of the Shatibiyya is named only where the next section settles it. A word whose reading the riwaya's Mushaf writes like Hafs (for example
where the riwaya has two ways and the Mushaf prints the one Hafs reads) is not coloured.

## Links to the Shatibiyya

A coloured word links to a bayt of ash-Shatibiyya (Suwaid's edition, assets/mutun/shatibiyya.tsv) only when Ibn
al-Qasih's commentary Siraj al-Qari (OpenITI 0825AH, kept whole on the resources branch in sources/openiti) settles it:

1. The commentary on that bayt (or on the bayts it explains together) cites the ayah of the word, as [surah: ayah].
2. The words it quotes before that citation hold the coloured word, as the riwaya or as Hafs writes it, and not only a
   small word such as ما، لا، من.
3. The same sentence names this riwaya's reader (its rawi, its imam, or a group that holds him, such as الحرميان) and
   doesn't name Hafs, 'Asim, the Kufans or all seven.
4. The bayt itself quotes the word among its blue Quranic words.
5. Every link that passed was then read by hand against the bayt and the commentary: of 664, 91 were dropped and 9
   narrowed or moved to the right bayt (the commentary was about another word or another reader, the bayt covered the
   word for another reason than its colour, or the word follows the general rule rather than the bayt). Each decision
   and its reason is in mutun/v1/links/review.tsv on the resources branch; 573 links remain.

Words with no link are listed, with the sources tried, in the review sheet made for this release.
