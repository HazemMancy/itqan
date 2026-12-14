import json, re, sys, difflib, collections
sys.argv=[sys.argv[0]]+sys.argv[1:]
exec(open('/home/claude/kfgtools/build_riwaya.py').read().split("order = sorted(texts)")[0])
order = sorted(texts)
strip = lambda s: re.sub('[' + DIG + ']', '', s).split()
C = collections.Counter(); ex = {}
for k, (t, n) in zip(order, ref):
    a = ' '.join(strip(t)); b = texts[k]
    if a.split() != b.split():
        sm = difflib.SequenceMatcher(None, a, b, autojunk=False)
        for op, i1, i2, j1, j2 in sm.get_opcodes():
            if op != 'equal':
                key = (op, ' '.join('%04x' % ord(c) for c in a[i1:i2]), ' '.join('%04x' % ord(c) for c in b[j1:j2]))
                C[key] += 1; ex.setdefault(key, (k, a[max(0,i1-8):i2+8], b[max(0,j1-8):j2+8]))
for key, c in C.most_common(15): print(c, key, ex[key])
