"Tirmidhi hadiths whose commentary the aligner left inside a neighbour's block: find the paragraph that quotes them."
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from align import *
P,R=pickle.load(open('/home/claude/w/al_tuhfa.pkl','rb')); H=hadiths('tirmidhi'); ix={h[0]:j for j,h in enumerate(H)}
T=[HT(h[3]) for h in H]; ph=[phrases(o[1]) for o in P]
def rest(left):
    out={}
    for h in left:
        j=ix[h]; r=R.get(j)
        if r and r[6]: out[h]=(r[0],r[1],'number',[]); continue
        a=max((R[k] for k in range(max(0,j-4),j) if k in R),key=lambda r:r[0],default=None); b=min((R[k] for k in range(j+1,min(len(H),j+5)) if k in R),key=lambda r:r[0],default=None)
        if not a or not b: continue
        hit=[]
        for p in range(a[0],b[0]+3):
            for q in ph[p]:
                if len(q)>=2 and T[j].has(q):
                    o=sum(T[k].has(q) for k in range(max(0,j-3),min(len(H),j+4)) if k!=j)
                    if o==0: hit.append((p,len(q),' '.join(q)))
        out[h]=(a[0],b[0],'quote',hit)
    return out
if __name__=='__main__':
    left=[h for h in pickle.load(open('/tmp/left.pkl','rb')) if h in ix]; o=rest(left); n=0
    for h in left:
        r=o.get(h); w=sum(x[1] for x in r[3]) if r else 0
        if r and (r[2]=='number' or w>=2): n+=1
        print(h,H[ix[h]][1],r and r[:3],r and r[3][:4])
    print(n,len(left))
    pickle.dump(o,open('/home/claude/w/tuh_rest.pkl','wb'))
