"""Writes a dhikr.db with a year of sample counts, for the statistics screenshots only (the UI check puts it on the
emulator after its own checks of real taps). The tables are the app's own (DhikrLog), and each key is made the way
DhikrStats.key makes it. Usage: dhikr_seed.py OUT.db YYYY-MM-DD (the emulator's today)."""
import datetime
import random
import sqlite3
import sys

CHOICES = [
    "اللَّهُ أَكْبَرُ",
    "لَا إِلَهَ إِلَّا اللَّهُ",
    "الْحَمْدُ لِلَّهِ",
    "سُبْحَانَ اللَّهِ",
    "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ",
    "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ",
    "اللَّهُمَّ صَلِّ وَسَلِّمْ وَبَارِكْ عَلَى نَبِيِّنَا مُحَمَّدٍ",
    "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
    "أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ",
]


def key(text):
    out, space = [], False
    for ch in text:
        c = {"أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ى": "ي"}.get(ch, ch)
        o = ord(c)
        if 0x064B <= o <= 0x065F or o == 0x0670 or 0x06D6 <= o <= 0x06ED or o == 0x0640:
            continue
        if c.isalnum():
            if space and out:
                out.append(" ")
            space = False
            out.append(c.lower())
        else:
            space = True
    return "".join(out)


def main():
    out, today = sys.argv[1], datetime.date.fromisoformat(sys.argv[2])
    rnd = random.Random(198)
    db = sqlite3.connect(out)
    db.executescript(
        """
        CREATE TABLE android_metadata (locale TEXT);
        INSERT INTO android_metadata VALUES ('en_US');
        CREATE TABLE counts (day TEXT NOT NULL, k TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY (day, k));
        CREATE TABLE texts (k TEXT PRIMARY KEY, t TEXT NOT NULL);
        CREATE TABLE own (k TEXT PRIMARY KEY, t TEXT NOT NULL, added INTEGER NOT NULL);
        CREATE TABLE running (k TEXT PRIMARY KEY, n INTEGER NOT NULL);
        CREATE TABLE meta (name TEXT PRIMARY KEY, v TEXT NOT NULL);
        PRAGMA user_version = 1;
        """
    )
    weights = [9, 7, 6, 8, 3, 4, 5, 6, 7]
    for back in range(365):
        day = today - datetime.timedelta(days=back)
        # Today always has counts, so the Day view has its list.
        if back > 0 and rnd.random() < 0.15:
            continue
        for text, w in zip(CHOICES, weights):
            if rnd.random() < 0.55:
                n = rnd.choice([10, 33, 33, 34, 100]) * w // 6 + rnd.randint(0, 20)
                db.execute("INSERT INTO counts VALUES (?, ?, ?)", (day.isoformat(), key(text), n))
    for text in CHOICES:
        db.execute("INSERT INTO texts VALUES (?, ?)", (key(text), text))
    db.execute("INSERT INTO meta VALUES ('selected', ?)", (CHOICES[7],))
    db.execute("INSERT INTO running VALUES (?, 47)", (key(CHOICES[7]),))
    db.commit()
    db.close()


main()
