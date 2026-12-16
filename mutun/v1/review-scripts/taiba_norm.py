import re,sys
M=set(chr(c) for c in range(0x64b,0x653))
multi=[]
def fixword(w):
    if not w or w[0] not in M: return w,0
    out=[];i=0;pairs=0
    while i+1<len(w) and w[i] in M:
        j=i
        while j<len(w) and w[j] in M: j+=1
        if j>=len(w): break
        out.append(w[j]+w[i:j]); i=j+1; pairs+=1
    return ''.join(out)+w[i:],pairs
res=[]
for line in open(sys.argv[1],encoding='utf-8'):
    b,t=line.rstrip('\n').split('\t',1)
    if b=='102': t=t.replace('والله ُحَسْبِيْ','واللهُ حَسْبِيْ')
    ws=[]
    for w in t.split(' '):
        nw,p=fixword(w)
        if p>1: multi.append(f'{b}\t{w}\t{nw}')
        ws.append(nw)
    res.append(f'{b}\t'+' '.join(ws))
open(sys.argv[2],'w',encoding='utf-8').write('\n'.join(res)+'\n')
print('\n'.join(multi))
