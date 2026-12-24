"""Checks the built sharh v6 packs: the app's sizes and hashes are theirs, every link of the index leads to an entry with text."""
import gzip
import hashlib
import os
import re
import sqlite3
import sys

out, kotlin, tables = sys.argv[1:4]
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sharh6  # noqa: E402

code = open(kotlin, encoding="utf-8").read()
dbs = {}
for name, gz_bytes, gz_sha, size, sha in re.findall(
        r'pack\("(\w+)", ([\d_]+)L, "([0-9a-f]{64})",\s*([\d_]+)L, "([0-9a-f]{64})", \d+, \d+, v = 6\)', code):
    path = os.path.join(out, "sharh-%s-v6.db" % name)
    raw, packed = open(path, "rb").read(), open(path + ".gz", "rb").read()
    assert gzip.decompress(packed) == raw
    assert (len(packed), hashlib.sha256(packed).hexdigest()) == (int(gz_bytes.replace("_", "")), gz_sha), name + ".gz"
    assert (len(raw), hashlib.sha256(raw).hexdigest()) == (int(size.replace("_", "")), sha), name
    dbs[name] = {k: n for k, n in sqlite3.connect(path).execute("SELECT hadith, LENGTH(body) FROM entry")}
assert set(dbs) == {f for f, _ in sharh6.FILES.values()}, sorted(dbs)
used, links = set(), 0
for h, slot, kind, pack, key, via in sharh6.read(os.path.join(tables, "links.tsv.gz")):
    if pack in sharh6.FILES:
        name, offset = sharh6.FILES[pack]
        assert dbs[name][offset + int(key)] > 20, (h, pack, key)
        used.add((name, offset + int(key)))
        links += 1
assert used == {(n, k) for n, d in dbs.items() for k in d}, "entries that no hadith uses"
print("%d links into %d entries of %d packs" % (links, len(used), len(dbs)))
