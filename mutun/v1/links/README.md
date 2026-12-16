# Links from coloured riwaya words to ash-Shatibiyya

shatibiyya_links.tsv (copied into the app as assets/mutun/shatibiyya_links.tsv): riwaya, word (surah:ayah:word in the
King Fahd Complex riwaya Mushaf, as in the diff table of riwayat/v2), bayt numbers in Suwaid's edition
(mutun/v1/shatibiyya_suwaid.json).

Source: Siraj al-Qari, Ibn al-Qasih, kept whole in sources/openiti. How the candidates were found is in
RIWAYAT-DIFF.md of the app repository (section "Links to the Shatibiyya") and in review-scripts/link.py.
review-scripts/candidates_<riwaya>.txt lists the 664 candidates as they were read; review.tsv holds every
decision taken by hand (drop, keep one bayt, or move to another bayt) with its reason. final.py applies review.tsv.
