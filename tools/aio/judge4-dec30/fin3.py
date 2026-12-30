import sys,os;sys.path[:0]=["/home/user/w/s"];from evl2 import *
# final rule against the package, same words; one limit each, set so that the mean false rate of the four sets equals the package's
pk=pickle.load(open("/home/user/w/rep/rec-fr4.pkl","rb"));import sim
def allw(G0):
    sim.G=G0;return {S:sim.words(S) for S in("wa","ikh","clean","phone","lib","people","readers")}
A0,B0=allw(pk),allw(pickle.load(open("/home/user/w/rep/rec-i18.pkl","rb")))
kf=lambda S,n,w:None
def rows(D,L,pl):
    O={}
    for S in("wa","ikh","clean","phone","lib"):
        for (n,w),(b,d,who) in D[S].items():
            if b is not None:O[S,n,w]=(b,sco(d,key(S,n,w),L,*((.6,2,-3,-6) if pl else (0,0,0,-99))),who)
    return O
M=("wa","ikh","clean","phone")
def lim(O,f):
    t=0
    x=np.array([v for (S,_,_),(b,v,_) in O.items() if S in M and not b]);c=collections.Counter(S for (S,_,_),(b,v,_) in O.items() if not b);w=np.array([.25/c[S] for (S,_,_),(b,v,_) in O.items() if S in M and not b]);i=np.argsort(-x);return x[i][np.searchsorted(np.cumsum(w[i]),f)]
def fr(O,t):return np.mean([np.mean([v>t for (S,_,_),(b,v,_) in O.items() if S==q and not b]) for q in M])
P=rows(A0,OLD,0);f0=fr(P,0);V={"package":(P,0),"stop+istiadha":(rows(B0,OLD,0),0)}
for nm,L,pl in(("+ d,l limits",LD,0),("+ word limits",LD,1)):
    O=rows(B0,L,pl);V[nm]=(O,lim(O,f0))
rng=np.random.default_rng(0)
for nm,(O,t) in V.items():
    o=[]
    for S in M+("lib",):
        g=[v>t for (q,_,_),(b,v,_) in O.items() if q==S and not b];h=[k for k,(b,v,_) in O.items() if k[0]==S and b];s="%s %.2f"%(S,100*np.mean(g))
        if h:
            a=np.array([O[k][1]>t for k in h],float);b0=np.array([P[k][1]>0 for k in h],float);who=[O[k][2] for k in h];u=sorted(set(who));ix={x:[i for i,y in enumerate(who) if y==x] for x in u}
            bs=[np.mean((a-b0)[np.concatenate([ix[x] for x in rng.choice(u,len(u))]).astype(int)]) for _ in range(1000)] if nm!="package" else [0];s+="/%.1f [%+.0f,%+.0f]"%(100*a.mean(),100*np.quantile(bs,.025),100*np.quantile(bs,.975))
        o.append(s)
    print("%-15s t %.2f"%(nm,t)," ".join(o))
os.environ
for tag,e,L,pl,t in(("package","",OLD,0,0),("fixes","-i18",OLD,0,0),("+word limits","-i18",LD,1,V["+ word limits"][1])):
    E0=[o for o in pickle.load(open(f"/home/user/w/rep/rec-ev{e}.pkl","rb")) if okc(o)];g=[]
    import evl2;evl2.EV=E0;ew=evl2.evw();g=[sco(d,k,L,*((.6,2,-3,-6) if pl else (0,0,0,-99)))>t for b,d,r,k in ew.values() if b is False];print("long recitation",tag,len(g),"%.2f"%(100*np.mean(g)))
