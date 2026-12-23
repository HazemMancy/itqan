# Building the twelve missing riwayat (plan, Dec 23 2026)

The app has Hafs and the King Fahd Complex's seven riwayat (Shu'ba, Warsh, Qalun, al-Bazzi, Qunbul, al-Duri, al-Susi).
Twelve are missing for the ten qira'at by way of the Shatibiyya and the Durra: Hisham, Ibn Dhakwan, Khalaf and Khallad
(Hamza), Abu al-Harith and al-Duri (al-Kisa'i), Ibn Wardan and Ibn Jammaz (Abu Ja'far), Ruways and Rawh (Ya'qub), Ishaq
and Idris (Khalaf al-'Ashir).

No published full text exists for them that we may copy, so each is built here: the Complex's Hafs text, changed word by
word by the rules and readings of the Shatibiyya and the Durra (the texts in `app/src/main/assets/mutun`), with
al-Banna al-Dimyati's Ithaf Fudala' al-Bashar (OpenITI, public-domain text) as the word-by-word statement of each
reading. The State of Kuwait Mushaf of the ten qira'at (2022) and al-Ma'sarawi's al-Kamil al-Mufassal are read as
references to check against only: both say their rights are reserved, so nothing of theirs (scans, margin wording,
tables) goes into this repository or the app.

## Order of work

1. Build the seven riwayat we already have by this same method, the whole Mushaf, and compare word by word with the
   Complex's own texts (`complex_diffs.py` lists the Complex's words that differ from Hafs). Every difference is
   explained before going on.
2. One of the twelve as a pilot, compared throughout with both references.
3. The other eleven.
4. Where a narrator has two wajhs, nothing is chosen here: what the published references put first is cited, and the
   cases are listed for the reader to decide. Dabt signs, aya counts and rasm differences each need a source; words
   that cannot be confirmed go on a list, never in as confirmed.

Nothing is released without a preview and the owner's yes.
