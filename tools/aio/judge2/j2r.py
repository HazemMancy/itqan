# judge 2: per kind false flags on right words and catches, then best thresholds; models averaged on request
import sys,pickle,numpy as np,collections
W="/home/user/w/";S=sys.argv[1];R=pickle.load(open(W+f"rep/j2-{S}.pkl","rb"));NM=dict(Q="qalqalah",W="shafawi",A="merge",I="iqlab",H="ikhfa",c="letter",v="haraka",g="shadda dropped",d="shadda added",m="long dropped",l="drawn out",o="vowel added",e="ending")
D=collections.defaultdict(lambda:collections.defaultdict(lambda:collections.defaultdict(float)));bad={};who={};lab={}
for m,n,u,l,w,b,k,x in R:
    D[n,w][m][k]=max(D[n,w][m][k],x);bad[n,w]=b;who[n,w]=u;lab[n,w]=l
def comb(n,ms,k):return np.mean([D[n][m].get(k,0) for m in ms])
g=[n for n in D if bad[n] is False];h=[n for n in D if bad[n]]
for ms in [x.split("+") for x in sys.argv[2:]]:
    print("==","+".join(ms),"right",len(g),"wrong",len(h))
    X={k:(np.array([comb(n,ms,k) for n in g]),np.array([comb(n,ms,k) for n in h])) for k in NM}
    for k in NM:print("  %-15s"%NM[k],"false at .5/.9: %.2f %.2f"%tuple(100*np.mean(X[k][0]>=t) for t in(.5,.905)),"caught %.1f %.1f"%tuple(100*np.mean(X[k][1]>=t) for t in(.5,.905)))
    
    lg=lambda x:np.log((x+1e-4)/(1-x+1e-4))
    TH=dict(c=.9,v=.9,o=.4,e=.5,g=.5,d=.4,m=.5,l=.5)
    for ks in("cv","cvoe","cvoegd","cvoegdml"):
        a=np.max([lg(X[k][0])-lg(TH[k]) for k in ks],0);b=np.max([lg(X[k][1])-lg(TH[k]) for k in ks],0)
        print("   own limits",ks,"false %.2f caught %.1f"%(100*np.mean(a>=0),100*np.mean(b>=0)),{q:round(float(100*np.mean(b>np.quantile(a,1-q/100))),1) for q in(.25,.5,1,2)})
    for ks in()and("cvo","cvoe","cvogd","cvogdm","cvogdml","cvogdmle"):
        a=np.max([X[k][0] for k in ks],0);b=np.max([X[k][1] for k in ks],0)
        print("  ",ks,"at .905 false %.2f caught %.1f"%(100*np.mean(a>=.905),100*np.mean(b>=.905)),{q:round(100*np.mean(b>np.quantile(a,1-q/100)),1) for q in(.25,.5,1,2)})

# tajweed: the rule's own clips, done right v left out on purpose
J=__import__("json");A={str(o["n"]):o for o in J.load(open(W+"wa/list.json"))} if S=="wa" else {}
for ms in [x.split("+") for x in sys.argv[2:]]:
    T=collections.defaultdict(lambda:([],[]))
    for (n,w) in D:
        o=A.get(n)
        if o and o["cat"]=="Tajweed" and w+o["lo"] in o["bad"]:T[o["sub"]][o["wrong"]].append({k:comb((n,w),ms,k) for k in NM})
    print("+".join(ms));
    for r,(ok,no) in T.items():
        z={k:(round(np.mean([v[k]>=.5 for v in ok]),2),round(np.mean([v[k]>=.5 for v in no]),2)) for k in NM};print("  %-20s"%r,len(ok),len(no),{NM[k]:v for k,v in z.items() if max(v)>.05})
