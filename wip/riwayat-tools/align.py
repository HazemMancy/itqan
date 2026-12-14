import json, re, sys, difflib
exec(open('/home/claude/kfgtools/build_riwaya.py').read().split("order = sorted(texts)")[0])
order = sorted(texts)
N = lambda s: ' '.join(re.sub('[' + DIG + ']', '', s).replace('۞ ', '۞').replace('ـ','').split())
A = [N(t) for t, n in ref]; B = [N(texts[k]) for k in order]
sm = difflib.SequenceMatcher(None, A, B, autojunk=False)
eq = 0
for op, i1, i2, j1, j2 in sm.get_opcodes():
    if op == 'equal': eq += i2 - i1; continue
    if op == 'replace' and i2 - i1 == j2 - j1: 
        eq += 0; continue
    print(op, 'ref', i1, i2, 'doc', [order[j] for j in range(j1, j2)][:4])
    for i in range(i1, min(i2, i1+3)): print('   R', A[i][:200])
    for j in range(j1, min(j2, j1+3)): print('   D', order[j], B[j][:200])
print('equal', eq, 'of', len(A), len(B))
