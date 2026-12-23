# Riwayat packs v4: words written as the Complex's printed Mushaf writes them

Version 4 is built by `riwayat.py` in this folder from the same King Fahd Complex files as version 2
(`sources/kfgqpc`). Without corrections it gives the version 2 packs' pages, diff table and fonts unchanged (checked
table by table). Five riwayat get a v4 pack (Shu'ba, Warsh, Qalun, al-Duri, al-Susi); al-Bazzi and Qunbul stay at v2,
because no printed Mushaf of the Complex for them could be found to compare with.

Where the Complex's Word file of a riwaya (the text the app showed) and its developer data differ, every such word was
compared with the Complex's own printed Mushaf of that riwaya (prints/kfgqpc/v1 in this branch; the editions are named
in each row of `riwayat_fixes.tsv`). In 77 words the print writes the developer data's form. On 23 Dec 2026 the
reader decided: follow the print. Version 4 writes those 77 words as printed, and nothing else changes.

| Riwaya | Words | Kinds |
|---|---|---|
| Qalun | 64 | 61 pause marks (ۖ added or removed), 1 word joined (15:32 مَالَكَ), 1 wasl sign (33:37 وَاَ۬للَّهُ), 1 more pause mark |
| Warsh | 6 | 5 pause marks, 1 wasl sign (33:37) |
| al-Duri | 3 | 2 pause marks, 1 hamza form (2:71) |
| Shu'ba | 2 | 2 words split (36:22 وَمَا لِيَ, 37:17 أَوَ ءَابَآؤُنَا) |
| al-Susi | 2 | 1 pause mark, 1 word joined (12:11 مَالَكَ) |

Each row of `riwayat_fixes.tsv` gives the word by its place in the Word file, the Word file's text (the build stops if
the file says anything else; two words when the print joins them), the text written (two words when the print splits
it), and the printed edition and page it was checked on. A split or join renumbers the later words of the aya in the
pack. A split or join whose words read exactly as the Hafs word at that place is not entered in the diff table, since it
changes only how the words are divided.
