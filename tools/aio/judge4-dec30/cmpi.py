import sys;sys.path[:0]=["/home/user/w/s"];from evl2 import *;import sim,evl2;from evl2 import _r
def al(f):
    sim.G=pickle.load(open(f"/home/user/w/rep/rec-{f}.pkl","rb"));return {(S,)+k:(b,alert(d,OLD)) for S in("wa","ikh","clean","phone","lib","people","readers") for k,(b,d,w) in sim.words(S).items()}
A,B=al("fr4"),al("ist")
for S in("wa","ikh","clean","phone","lib","people","readers"):
    k=[q for q in A if q[0]==S and q in B and q[2]>=0];o=[]
    for nm,bb in(("false",False),("caught",True)):
        z=[q for q in k if (A[q][0] is False if bb is False else A[q][0])]
        if z:o.append(f"{nm} {sum(A[q][1] for q in z)}->{sum(B[q][1] for q in z)} of {len(z)} (new {sum(B[q][1] and not A[q][1] for q in z)}, gone {sum(A[q][1] and not B[q][1] for q in z)})")
    print(S,"; ".join(o))
for e in("","-ist"):
    evl2.EV=[o for o in pickle.load(open(f"/home/user/w/rep/rec-ev{e}.pkl","rb"))];ew=evl2.evw();isti={c for c in _r.C if "أعوذ" in _r.C[c]["transcript"].replace("اعوذ","أعوذ").replace("آعوذ","أعوذ")[:60]}
    for t,f in(("with isti'adha",lambda c:c in isti),("without",lambda c:c not in isti)):
        g=[alert(d,OLD) for (c,i),(b,d,r,k) in ew.items() if b is False and f(c)];h=[alert(d,OLD) for (c,i),(b,d,r,k) in ew.items() if b and f(c)];print("long",e or "package",t,len({c for c,_ in ew if f(c)}),"clips",sum(g),"of",len(g),"%.2f"%(100*np.mean(g)),"marked",sum(h),len(h))
