"compact lists for reading by eye"
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from cross2 import *
O=pickle.load(open('/home/claude/w/own.pkl','rb'));D1,D2,D3,R=pickle.load(open('/home/claude/w/dec_s.pkl','rb'))
ALL=set(O)|set(D1)|set(D2)|set(D3)
b,frm,to,lo,hi=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]),float(sys.argv[4]),float(sys.argv[5])
def sc(p): return min(p[1],p[2]*1.5)+(.15 if p[3]==1 else -.05 if p[3]==-1 else 0)+.03*p[5]
DROP={'قال','رسول','الله','ان','النبي','يقول','انه','قالت','عن'}
def cut(ws,n): return ' '.join([w for w in ws if w not in DROP][:n])
seen={}; f=open('/home/claude/w/dups_%s.txt'%b,'a')
for h in sorted(out):
    if out[h]['b']!=b or h in ALL or not frm<=h<=to: continue
    k=' '.join(out[h]['n'][-3:]+out[h]['m'])
    if k in seen and len(k)>25: print('=%d %d'%(h,seen[k])); continue
    seen[k]=h
    r=[p for p in sorted(R.get(h,[]),key=lambda p:-sc(p)) if sc(p)>=lo]
    if not r or sc(r[0])>=hi: continue
    o=out[h]; print('#%d [%s] %s'%(h,' '.join(o['n'][-3:]),cut(o['m'],20)))
    for p in r[:2]: q=out[p[0]]; print(' >%d [%s] %s'%(p[0],' '.join(q['n'][-3:]),cut(q['m'],14)))
