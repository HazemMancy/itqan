# the merged/hidden/echo rules with each place's own readers
from ev17 import *
RU=dict(Idgham_NoGhunnah="A",Idgham_Ghunnah="A",Idgham_Mutjanisain="A",Idgham_Mutqaribain="A",Qalqala="Q",Iqlab="I",Ikhfa="H",Ikhfa_Shafawi="W")
O=words();R=collections.defaultdict(list);H=collections.defaultdict(dict)
for o in O:
    S,c,who,w,b,pl,L=o;m={}
    for l,ok,_,T in L:
        if ok and l:
            for k,v in T:m[k]=max(m.get(k,-99),v)
    wl=WL[c] if S=="wa" else None
    for k,v in m.items():
        p=PL.get(pl+(1,k)) if pl else None;u=max(p.values()) if p else None;n=len(p) if p else 0
        if wl and wl["wrong"]:
            if RU.get(wl["sub"])==k and any(x is not None and abs(w-x)<2 for x in wl["bad"]):H[wl["sub"],k].setdefault(c,[]).append((v,u,pl,n))
        elif not b:R[k].append((S,v,u,c,w,pl,n))
N=collections.Counter(o[0] for o in O if not o[4] and not(o[0]=="wa" and WL[o[1]]["wrong"]))
if __name__=="__main__":
    for k in "QAHIW":
        print("==",k,"subs",[(s,len(d)) for (s,q),d in H.items() if q==k])
        for nm,rule in [("now",lambda v,u:v>0)]+[(f"u+{a} floor {f}",lambda v,u,a=a,f=f:v>0 if u is None or u<-50 else v>max(min(0,u+a),f) if u<=0 else v>u+1) for a in(2,3,4,5) for f in(-4,-3,-2)]:
            ct={s:"%d/16"%sum(any(rule(v,u) for v,u,_,_ in x) for x in d.values()) for (s,q),d in H.items() if q==k}
            f={S:"%.2f"%(100*sum(rule(v,u) for s,v,u,*_ in R[k] if s==S)/N[S]) for S in N}
            print(" ",nm,ct,f)
