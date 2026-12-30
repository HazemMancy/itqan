import pickle,json,numpy as np,collections;W="/home/user/w/";import sys;G=pickle.load(open(W+"rep/%s.pkl"%(sys.argv[1] if len(sys.argv)>1 else "livefin5"),"rb"));WL={str(o["n"]):o for o in json.load(open(W+"wa/list.json"))}
RU=dict(Idgham_NoGhunnah="A",Idgham_Ghunnah="A",Idgham_Mutjanisain="A",Idgham_Mutqaribain="A",Qalqala="Q",Iqlab="I",Ikhfa="H",Ikhfa_Shafawi="W",Idgham_Shafawi="M",Mad_Lazem="L",Mad_Wajib="T",Mad_Tabeei="N")
c=collections.Counter();lat=[]
for r in G["wa"]:
    o=WL[r[0]]
    if o["wrong"] and o["sub"] in RU:
        g=[a for a in r[4] if a[1]==RU[o["sub"]] and any(x is not None and abs(a[0]-x)<2 for x in o["bad"])];c[o["sub"]]+=bool(g);lat+=[a[4] for a in g[:1]]
print("caught live",dict(c),sum(c.values()),"after the word's end: median %.2f s, 90%% %.2f"%(np.median(lat),np.quantile(lat,.9)))
for S in(S for S in("wa","clean","phone","people","readers","readers-ph","ev") if S in G):
    n=0;k=collections.Counter();w=0
    for r in G[S]:
        if S=="wa" and WL[r[0]]["wrong"]:continue
        n+=len(r[3])
        for a in r[4]:k[a[1] if a[1] in "AQHIWSsMLTN" else "word"]+=1
    print(S,"words",n,{q:"%d (%.2f)"%(v,100*v/n) for q,v in sorted(k.items())},"tajweed %.2f per 100"%(100*sum(k[q] for q in "AQHIWMLTN")/n))
for q in(1,2):
    v=[r for r in G.get("skip",[]) if r[3]==q];d=[];fst=0;back=0;two=0
    for nm,i,(a,b),_,al,*_x in v:
        z=[x for x in al if x[1]=="S" and abs(x[0]-a)<2]
        if z:d.append(z[0][4]);fst+=z[-1][0]==a;back+=al and [x[1] for x in al if x[1] in"Ss"][-1]=="s";two+=any(x[1] in "cvogdmle" and a-1<=x[0]<=b+1 for x in al)
    if d:print(q,"left out: told",len(d),"of",len(v),"%.2f s median, 90%% %.2f"%(np.median(d),np.quantile(d,.9)),"first word right",fst,"taken back at the end",back,"with a word alert beside it",two)
