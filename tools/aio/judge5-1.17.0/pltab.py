import pickle,glob,collections,json,numpy as np;W="/home/user/w/"
def build():
    PL=collections.defaultdict(dict);LEN=collections.defaultdict(list);AL=collections.Counter()
    for f in glob.glob(W+"pl/*.pkl"):
        r,s=f.split("/")[-1].split("-")[:2];s=int(s)
        for a,(L,o) in pickle.load(open(f,"rb")).items():
            seen=set();cnt=set()
            for w,ok,O,T,H,gap in L:
                l=int(w in seen);seen.add(w)
                if not ok:continue
                if O:
                    m={}
                    for alt in O:
                        for v,k in alt:pass
                    best=min((alt for alt in O if alt),key=lambda t:max(v for v,k in t),default=[])
                    for v,k in best:m[k]=max(m.get(k,-99),v)
                    for k,v in m.items():d=PL[s,a,w,l,k];d[r]=max(d.get(r,-99),v)
                for k,v in T:d=PL[s,a,w,1,k];d[r]=max(d.get(r,-99),v) if l else d.get(r,-99)
                if l:
                    for h in H:LEN[s,a,w,h[0]].append((r,)+tuple(h[1:])+(gap,))
            for w,u,k,v in o:AL[s,a,w,k]+=1
    return PL,LEN,AL
if __name__=="__main__":
    P=build();pickle.dump(tuple(map(dict,P[:2]))+(P[2],),open(W+"rep/pltab.pkl","wb"));PL,LEN,AL=P
    print(len(PL),len(LEN));c=collections.Counter(k[3] for k,v in AL.items() if v>=2);print("told for 2+ readers",c)
    for k in "TLMN":
        z=[(q,v) for q,v in LEN.items() if q[3]==k];d=np.array([x[1] for q,v in z for x in v]);print(k,len(z),np.round(np.quantile(d,[0,.001,.01,.1,.5,.9,.99,1]),1))
    for k in "AQHIW":
        d=np.array([max(v.values()) for q,v in PL.items() if q[4]==k]);print(k,len(d),np.round(np.quantile(d,[0,.01,.1,.5,.9,.95,.99,1]),1))
