# Riwayat pack version 5 (Itqan 1.14.0): al-Susi and al-Duri

Built by `riwayat.py` in this folder: the version 4 script and corrections (riwayat/v4), with one more row in
`riwayat_fixes.tsv` for al-Susi and one for al-Duri.

- al-Susi 32:27, word 7, «اِ۬لۡأَرۡضِ» written «اَ۬لۡأَرۡضِ», the wasl alif's sign as the Complex's
printed Mushaf of al-Susi (1437 AH, page 417) has it. Both of the Complex's digital files (the Word file and the
developer data) write the kasra sign there; the reader's rule since 23 Dec 2026 is to follow the print. A rule check of
the wasl-alif signs over al-Duri, al-Susi, Qalun and Warsh found no other such place.
- al-Duri 43:78, word 1, «لَقَدۡ» written «لَقَد»: the Complex's printed Mushaf of al-Duri (1443 AH, page 495) writes the
  dal without a sukun (its idgham into the jim of «جِّئۡنَٰكُم»); both digital files write the sukun.

Compared with their v4 packs, each v5 pack differs in that one word (al-Susi page 417, al-Duri page 495) and in its
meta row "fixes"; fonts, the diff table and every other page are identical. Shu'ba, Warsh and Qalun stay at version 4,
al-Bazzi and Qunbul at 2.

    PYTHONPATH=. python3 riwayat.py ../../sources/kfgqpc OUT susi duri
    gzip -9 -n -k OUT/riwayat-susi-v5.db OUT/riwayat-duri-v5.db
