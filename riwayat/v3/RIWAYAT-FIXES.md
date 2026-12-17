# Riwayat packs v3: corrections to the King Fahd Complex files

Version 3 is built by `riwayat.py` in this folder from the same Complex files as version 2 (`sources/kfgqpc`, copied
from nuqayah/qpc-fonts at 8a4f39d563ea69c994416a1692827e38156c548d and ibnhazm/KFGQPC at
25f2f8886d6ad0b47190f252d9d7fb1e296f3231, both mirrors of the Complex's developer site). Without the corrections it
gives the version 2 packs byte for byte. Only the Mushafs with a correction get a v3 pack (Warsh and Qunbul); the other
five stay at v2.

How the words were found: every riwaya was compared word by word with the Complex's developer data and its font JSON
(pages, lines, aya starts and aya-end numbers all equal in the seven), and the two riwayat of each reader were compared
with each other (Qalun with Warsh, al-Bazzi with Qunbul, al-Duri with al-Susi). Every difference left after the known
rules of each riwaya (naql, ibdal, silat al-mim, Qalun's ha of هو, taqlil and imala signs, and so on) was read against
al-Shatibiyya, al-Nashr of Ibn al-Jazari and Tahbir al-Taysir (OpenITI 0850AH at
c0fc55c9525a8eaf48adac0257c9c465181fa509). These twelve are the words where the Complex's files write a reading the
riwaya does not have.

| Riwaya | Place (riwaya's numbering) | Complex files | Written in v3 | Proof |
|---|---|---|---|---|
| Warsh | 4:15:1, 4:23:13, 4:23:21, 4:23:26, 4:34:22, 4:126:16, 12:50:16, 24:58:4, 33:50:7, 33:50:25 | اُ۬لتِے (no shadda, fatha or small alif: it reads التي) | اُ۬لَّٰتِے | No reader differs in اللاتي (al-Nashr, al-Shatibiyya); the Complex's Qalun, al-Duri, al-Susi, al-Bazzi, Qunbul, Shu'ba and Hafs Mushafs write it with shadda, fatha and the small alif. The v2 pack coloured these ten as letters read differently from Hafs. |
| Qunbul | 4:135:14 (Hafs 4:136) | أُنزَلَ (docx), أُنِزَلَ (developer data, font JSON) | أُنزِلَ | al-Shatibiyya 610; al-Nashr: "فقرأ ابن كثير وأبو عمرو وابن عامر بضم النون والهمزة وكسر الزاي فيهما"; the Complex's al-Bazzi, al-Duri and al-Susi Mushafs write أُنزِلَ. |
| Qunbul | 10:16:8 | وَلَا أَدۡرَىٰكُمُۥ (the madd) | وَلَاْ (the short reading, written as the Complex writes Qunbul's لَاْ أُقۡسِمُ in 75:1) | al-Shatibiyya 743: "وَقَصْرُ وَلَا هَادٍ بِخُلْفٍ زَكَا"; al-Nashr: "فروى قنبل من طرقه بحذف الألف التي بعد اللام"; Tahbir al-Taysir: "قنبل: (ولأدراكم به) بغير ألف بعد اللام". |

`riwayat_fixes.tsv` holds each word with the exact text the Complex files give (the build stops if a file says
anything else) and the proof in Arabic. Each pack's meta table lists its corrected words under `fixes`.
