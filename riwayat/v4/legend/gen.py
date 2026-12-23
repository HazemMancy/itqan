"""Write app/src/main/assets/mushaf/riwayat_colours.tsv and the review lists, from classify3 over the seven packs."""
import sys, io, contextlib, collections, json
import os
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
# usage: gen.py PACKDIR OUTDIR   (PACKDIR holds riwayat-<r>-<v>.db, the packs' SQLite files unzipped)
PACKS = [('warsh', 'v4'), ('qalun', 'v4'), ('duri', 'v4'), ('susi', 'v4'), ('shuba', 'v4'), ('bazzi', 'v2'), ('qunbul', 'v2')]
PACKDIR, OUTDIR = sys.argv[1], sys.argv[2]
DBS = [os.path.join(PACKDIR, f'riwayat-{r}-{v}.db') for r, v in PACKS]
with contextlib.redirect_stdout(io.StringIO()):
    exec(open(os.path.join(HERE, 'classify.py')).read().replace("if __name__ == '__main__' else DBS", "if False else DBS"))
import spans as S
out = []; counts = collections.defaultdict(collections.Counter); review = []
for (db, s, a, w), (k, ks, why, hw, xw, mk) in sorted(RESULT.items(), key=lambda x: (x[0][0], x[0][1:])):
    r = db.split('riwayat-')[1].split('-')[0]
    sp = S.spans(xw, mk, L)
    if not sp:
        counts[r]['none'] += 1
        review.append((r, f'{s}:{a}:{w}', hw, xw, 'dabt', ';'.join(why)))
        continue
    codes = set(x[0] for x in sp.split())
    for c in codes: counts[r][c] += 1
    counts[r]['words'] += 1
    if codes == {'N'}: counts[r]['onlyN'] += 1
    if 'U' in codes: review.append((r, f'{s}:{a}:{w}', hw, xw, 'unsure', ';'.join(why)))
    out.append(f'{r}\t{s}:{a}:{w}\t{len(xw)}\t{sp}')
open(os.path.join(OUTDIR, 'riwayat_colours.body.tsv'), 'w').write('\n'.join(out) + '\n')
json.dump({r: dict(c) for r, c in counts.items()}, open(os.path.join(OUTDIR, 'counts.json'), 'w'), ensure_ascii=False, indent=1)
json.dump(review, open(os.path.join(OUTDIR, 'review.json'), 'w'), ensure_ascii=False)
for r, c in counts.items(): print(r, dict(c))
