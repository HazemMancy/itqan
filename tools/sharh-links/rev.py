"lists for reading by eye: hadith and its best candidates"
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from cross2 import *
O=pickle.load(open('/home/claude/w/own.pkl','rb'));D1,D2,D3,R=pickle.load(open('/home/claude/w/dec_s.pkl','rb'))
ALL=set(O)|set(D1)|set(D2)|set(D3)
b=sys.argv[1]; lo=int(sys.argv[2]); n=int(sys.argv[3]); thr=float(sys.argv[4]); k=int(sys.argv[5]) if len(sys.argv)>5 else 3
SKIP=set()
if b=='tirmidhi':
    for h,r in pickle.load(open('/home/claude/w/tuh_rest.pkl','rb')).items():
        if r[2]=='number' or sum(x[1] for x in r[3])>=2: SKIP.add(h)
L=[h for h in sorted(out) if out[h]['b'] in b.split(',') and h not in ALL and h not in SKIP]
def sc(p): return min(p[1],p[2]*1.5)+(.15 if p[3]==1 else -.05 if p[3]==-1 else 0)+.03*p[5]
c=0; last=''; frm=int(os.environ.get('FROM','0')); to=int(os.environ.get('TO','99999999'))
for h in L:
    if h<frm or h>to: continue
    tx=' '.join(out[h]['n']+out[h]['m'])
    if tx==last and len(tx)>30: continue
    last=tx
    r=sorted(R.get(h,[]),key=lambda p:-sc(p))[:k]
    r=[p for p in r if sc(p)>=thr]
    if 0 and b.startswith('nasai'): continue
    if thr>0 and not r: continue
    c+=1
    if c<=lo or c>lo+n: continue
    o=out[h]; print('#%s%s'%('' if o['b']==b else o['b']+' ',h),o['num'],'[',' '.join(o['c'][-4:]),'/',' '.join(o['n']),']',' '.join(o['m'][:26]))
    for p in r:
        y=p[0]; q=out[y]; print('  >%d'%y,q['b'],q['num'],' '.join(q['n'][-5:]),'/',' '.join(q['m'][:20]))
print('total',c)
