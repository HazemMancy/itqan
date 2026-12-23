import sys;sys.path.insert(0,'/home/claude/w/scripts')
from sample import *
b,n,seed,kinds=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]),sys.argv[4].split(',')
random.seed(seed); P=[(h,i) for h,r in T.items() if out[h]['b']==b for i,x in enumerate(r) if x[0] in kinds]
for h,i in random.sample(P,min(n,len(P))):
    k,s,e,v=T[h][i]; n_,p,t=ent(s,e); mt=[w for w in dict.fromkeys(out[h]['m']) if len(w)>3]; B=' '.join(toks(t)); m=[w for w in mt if w not in B]
    q=matn(v) if v else (' '.join(toks(quoted(t)))[:130] or B[:130])
    print('#',h,out[h]['num'],k,s,n_,len(t),'%d/%d'%(len(mt)-len(m),len(mt)),'\n  A',matn(h)[:190],'\n  B',(out[v]['b']+' '+out[v]['num'] if v else ''),q[:190])
