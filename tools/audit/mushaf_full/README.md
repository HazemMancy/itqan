# Full Mushaf check (letter by letter)

Checks the eight Mushafs exactly as users get them: the seven riwaya packs the app downloads (give the `.db` files
unpacked from the `.db.gz` the app fetches, whose SHA-256 the app checks) and the Hafs Mushaf inside the app.

    python3 -I audit.py PACKDIR SRCDIR APPDIR FIXES OUT.json
    python3 -I plant.py PACKDIR SRCDIR APPDIR FIXES WORKDIR      # SEED=n for another round

- PACKDIR: folder with riwayat-<id>-vN.db (names in RIW at the top of audit.py)
- SRCDIR: the resources branch's sources/kfgqpc (the Complex's Word files, developer data and fonts)
- APPDIR: app/src/main of this repository
- FIXES: the resources branch's riwayat/v4/riwayat_fixes.tsv (the words written as printed)

audit.py compares all 604 pages line by line with the Complex's Word file (every character; spacing alone is counted
apart), each ayah's text and page and line with the developer data, the Hafs written text with the Mushaf, the fonts
with the Complex's font files, and each word card's Hafs word with its Hafs ayah. A difference from the Word file is
accepted only when it is one of the printed words of FIXES. plant.py plants mistakes of every kind in copies and checks
that audit.py reports each at its own page and line, and nothing else.
