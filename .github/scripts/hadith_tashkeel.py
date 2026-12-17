"""Build hadith-more-v2: hadith-more-v1 (Musnad Ahmad and Sunan al-Darimi, unvowelled) with the vowel marks of
our own vowelling added where they were confirmed.

Usage: hadith_tashkeel.py SRC.db TEXTS.jsonl.gz OUT.db REPORT.txt

TEXTS holds one JSON line per hadith, {"id", "text"} (the vowelled text). The vowelling was made with the CATT model (Abjad AI,
Apache 2.0) and every mark was then checked letter by letter against a vowelled copy of the same book; a mark is kept
only where that copy has the very same mark on the same letter of the same word, and a word whose marks disagree is left
bare (only its last letter is left bare when the rest of the word agrees). The copy used for checking is not included.

This script only adds marks: it stops unless each new text, with its marks taken away, is exactly the old text, so
letters, words, punctuation and spacing (and with them the search index and the narrator links, which count words)
stay as they were."""
import gzip, json, re, shutil, sqlite3, sys

MARK = re.compile(r'[\u064b-\u0652\u0670]')
LET = re.compile(r'[\u0621-\u063a\u0641-\u064a]')

src, texts, out, report = sys.argv[1:5]
shutil.copyfile(src, out)
d = sqlite3.connect(out)
old = {i: (b, t) for i, b, t in d.execute('SELECT id, book, text FROM hadith')}
assert not any(MARK.search(t) for b, t in old.values() if b in (11, 12)), 'the source texts already have marks'
new = {}
for line in gzip.open(texts, 'rt', encoding='utf-8'):
    j = json.loads(line)
    i, t = j['id'], j['text']
    assert i in old and old[i][0] in (11, 12), i
    assert i not in new, i
    assert MARK.sub('', t) == old[i][1], i
    assert t != old[i][1], i
    new[i] = t
d.executemany('UPDATE hadith SET text = ? WHERE id = ?', [(t, i) for i, t in new.items()])
lines = []
for book in (11, 12):
    ids = [i for i, (b, _) in old.items() if b == book]
    words = marked = 0
    for i in ids:
        for w in (new.get(i) or old[i][1]).split():
            if LET.search(w):
                words += 1
                marked += bool(MARK.search(w))
    changed = sum(i in new for i in ids)
    lines.append('book %d: %d hadiths, %d with marks; %d words, %d with marks (%.1f%%)'
                 % (book, len(ids), changed, words, marked, 100 * marked / words))
d.execute("INSERT OR REPLACE INTO meta(k, v) VALUES('tashkeel', ?)",
          ("Vowel marks of Itqan's own vowelling (CATT, Apache 2.0), kept only where a vowelled copy of the same book "
           "has the very same marks; other words left bare.",))
d.commit()
d.execute('VACUUM')
d.close()
open(report, 'w').write('\n'.join(lines) + '\n')
print('\n'.join(lines))
