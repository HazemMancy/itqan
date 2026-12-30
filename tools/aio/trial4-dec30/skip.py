# how soon would our own follower tell a skipped word? looks every .24 s on what has been heard so far; told when HOLD looks running show the jump
import os
os.environ['OPENBLAS_NUM_THREADS']='1'
import sys,pickle,glob,numpy as np;W="/home/user/w/";sys.path[:0]=[W+"s","/home/claude/itqan/training"];import os;os.chdir(W);import fol,judge2 as J
C=pickle.load(open(W+"rep/folsound.pkl","rb"));from folplant import passage
rng=np.random.default_rng(0);K_,N_=int(sys.argv[2]),int(sys.argv[3]);sk=[c for c in C if c[1]=="skip"];sk=[sk[i] for i in rng.permutation(len(sk))[:int(sys.argv[1])]][int(sys.argv[2])::int(sys.argv[3])]
def looks(P,L,st,upto,stop=1):
    F=fol.Fol(P);o=[]
    for t in range(18,upto+1,6):
        _,seg=F.path(L[:t],st);w=[x[0] for x in seg];o.append((t,[(x,y,seg[k+1][1]) for k,(x,y) in enumerate(zip(w,w[1:])) if y>x+1]))
        if len(o)>3 and stop and all(any(j[:2]==z[:2] for j in o[-1][1]) for q in o[-3:] for z in q[1][:1]) and o[-3][1]:break
    return o
def told(o,H):
    run={}
    for t,j in o:
        run={(x,y):(run.get((x,y),(0,0))[0]+1,b) for x,y,b in j}
        for k,(n,b) in run.items():
            if n>=H:return k,t,b
R={}
for S,kd,q,s,a,off,full,i,L in sk:
    P,_=passage(s,a);L=np.asarray(L,np.float32);P=P[full[0]:full[-1]+13];o=looks(P,L,0,len(L)//6*6)
    for H in(1,2,3):R.setdefault((H,q),[]).append((told(o,H),i-1,i+q))
pickle.dump(R,open(W+f"k8/skip-{K_}.pkl","wb"));print("skips",len(sk))
for (H,q),v in sorted(R.items()):
    ok=[(k,t,b) for (z,x,y) in v if z for k,t,b in[z] if abs(k[0]-x)<2 and abs(k[1]-y)<2];d=np.array([(t-b)*.04 for _,t,b in ok]);print("looks running %d, %d word(s) out: told right %d of %d, other place %d; after the next word begins: median %.2f s, 90%% under %.2f, worst %.2f"%(H,q,len(ok),len(v),sum(z is not None for z,_,_ in v)-len(ok),np.median(d),np.quantile(d,.9),d.max()))
# right recitation: words told as skipped that were not
N=0;F_={1:0,2:0,3:0};from foltest import load
for S in("wa","clean","phone"):
    for n,(s,a,lo,hi,bad,who,lab),L in load(S)[::5][K_::N_]:
        if any(b for b in bad):continue
        P,off=passage(s,a);L=np.asarray(L,np.float32)[:240];P=P[off+lo:off+hi+12];o=looks(P,L,0,len(L)//6*6);N+=hi-lo
        for H in F_:F_[H]+=told(o,H) is not None
print("right recitation: words",N,"told a skip that is not there, by looks running",F_)
