import pickle,json,numpy as np,collections,sys
W="/home/user/w/";G=pickle.load(open(W+"rep/tajrec.pkl","rb"));WL={str(o["n"]):o for o in json.load(open(W+"wa/list.json"))}
RU=dict(Idgham_NoGhunnah="A",Idgham_Ghunnah="A",Idgham_Mutjanisain="A",Idgham_Mutqaribain="A",Qalqala="Q",Iqlab="I",Ikhfa="H",Ikhfa_Shafawi="W")
GM=int(sys.argv[1]) if len(sys.argv)>1 else 12
P=collections.defaultdict(list);H={};N=collections.Counter()
for S,L in G.items():
    for r in L:
        n=r[0]
        if S=="ev":bad={i for i,b in enumerate(r[3]) if b} if r[3] else set();R=r[4]
        elif S=="ikh":bad=set();R=r[4]
        else:bad={i+r[2] for i,b in enumerate(r[3]) if b};R=r[4]
        o=WL.get(n) if S=="wa" else None;seen=set()
        for w,fit,gap,ws,pl in R:
            if w not in seen:N[S]+=not(o and o["wrong"]);seen.add(w)
            if not fit:continue
            for k,a,b,end,sy,lag in pl:
                if end and(gap is None or gap>GM):continue
                if o and o["wrong"]:
                    if RU.get(o["sub"])==k and any(x is not None and abs(w-x)<2 for x in o["bad"]):q=H.setdefault((o["sub"],n),[-99,-99]);q[0]=max(q[0],a);q[1]=max(q[1],b)
                elif w not in bad:P[k].append((S,a,b,r[1],n,w,ws,sy))
print({S:N[S] for S in N});SS=[S for S in("wa","phone","clean","ev","people","readers","readers-ph","ikh") if N[S]]
for k in"AQHIW":
    n=collections.Counter(p[0] for p in P[k]);print("==",k,"places",dict(n))
    for j,nm in((0,"nets"),(1,"doubt")):
        g=np.array([p[1+j] for p in P[k]]);w=np.array([1/n[p[0]] if p[0] in("wa","ev","people","phone") else 0 for p in P[k]])
        for q in(.5,1,2,4):
            i=np.argsort(-g);t=g[i][min(len(g)-1,np.searchsorted(np.cumsum(w[i])/w.sum(),q/100))]
            c={u:"%d/%d"%(sum(H.get((u,m),[-99,-99])[j]>t for m,o in WL.items() if o["sub"]==u and o["wrong"]),16) for u in RU if RU[u]==k};f={S:round(100*sum(p[0]==S and p[1+j]>t for p in P[k])/N[S],2) for S in SS}
            print("  %-5s %.1f%% t %.2f"%(nm,q,t),c,"false/100 words",f)
