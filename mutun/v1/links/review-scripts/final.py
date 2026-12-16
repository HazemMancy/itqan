"""Tier-A links after the hand review -> app asset shatibiyya_links.tsv"""
import json, sys, hashlib
L = json.load(open('/root/dl/sharh/links_raw.json'))
R = {}
for ln in open('/root/work/scripts/shl/review.tsv', encoding='utf-8'):
    if ln.startswith('#') or not ln.strip(): continue
    r, k, act, why = ln.rstrip('\n').split('\t')
    R[(r, k)] = act
used = set(); out = []; cnt = {}
for r in ['shuba', 'warsh', 'qalun', 'bazzi', 'qunbul', 'duri', 'susi']:
    n = 0
    for k, v in sorted(L[r].items(), key=lambda x: tuple(map(int, x[0].split(':')))):
        ns = sorted({b for g, t in v if t == 'A' for b in g})
        if not ns: continue
        act = R.get((r, k))
        if act:
            used.add((r, k))
            if act == 'drop': continue
            kind, b = act.split(':'); b = int(b)
            if kind == 'only': assert b in ns, (r, k); ns = [b]
            elif kind == 'set': ns = [b]
        out.append(f'{r}\t{k}\t{",".join(map(str, ns))}'); n += 1
    cnt[r] = n
missing = set(R) - used
assert not missing, missing
src = '/root/dl/sharh/0801IbnCuthmanIbnQasihBaghdadiCudhri.SirajQari.Shamela0095577-ara1'
sha = hashlib.sha256(open(src, 'rb').read()).hexdigest()
hdr = ['#\tsource\tSiraj al-Qari, Ibn al-Qasih (d. 801), OpenITI 0825AH aec2e528f9cd87b5c712009125d34c0b7bf12cfa',
       f'#\tsha256\t{sha}', '#\tbayts\tShatibiyya, Suwaid edition (mutun/shatibiyya.tsv numbering)',
       '#\trule\tthe commentary cites this ayah, quotes the word, names this reader in the same sentence and not Hafs, the bayt quotes the word; then checked by hand (review.tsv)']
open(sys.argv[1], 'w', encoding='utf-8').write('\n'.join(hdr + out) + '\n')
print(cnt, sum(cnt.values()))
