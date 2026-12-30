import sys;sys.path[:0]=["/home/user/w/s"];from sim import *;import glob
PL=collections.defaultdict(dict);RD=set()
for f in glob.glob("/home/user/w/hd/plc-*.pkl"):
    r=f.split("plc-")[1].split("-")[0];RD.add(r)
    for q,R in pickle.load(open(f,"rb")).items():
        for w,l,ok,m in R:
            for v,k,y in m:
                if k in KD:d=PL[q+(w,int(l>0),k)];d[r]=max(d.get(r,-99),v)
print("readers",RD,"places",len(PL))
P={}
for o in json.load(open("/home/user/w/wa/list.json")):P["wa",str(o["n"])]=(o["s"],o["a"])
for o in json.load(open("/home/user/w/ct2/list.json")):
    for S in("clean","phone"):P[S,o["n"]+"."+S]=(o["s"],o["a"])
IK=json.load(open("/home/user/w/rep/ikmeta.json"))
def key(S,n,w):
    if S=="ikh":return(112,IK[n]["v"],w)
    if S=="lib":return ((83,1,w) if w<2 else (83,2,w-2) if w<8 else (83,3,w-8))
    return P[S,n]+(w,)
def ev(beta,low,dl,tag):
    L=dict(OLD) if not dl else {k:min(OLD[k],cal(.05)[k]) if k[1] in"dl" else OLD[k] for k in OLD};G={};o=[]
    for S in("wa","ikh","clean","phone","lib"):
        g=[];h=[]
        for (n,w),(b,d,who) in W[S].items():
            if b is None:continue
            a=-99
            for q,v in d.items():
                p=PL.get(key(S,n,w)+q);x=v-L[q]
                if p:
                    u=max(p.values())-L[q];x-=beta*max(0,u+3) if u>-3 else 0;x+=low if u<-6 else 0
                a=max(a,x)
            (h if b else g).append(a)
        G[S]=(np.array(g),np.array(h))
    x=np.concatenate([G[S][0] for S in("wa","ikh","clean","phone")]);w=np.concatenate([np.full(len(G[S][0]),.25/len(G[S][0])) for S in("wa","ikh","clean","phone")]);i=np.argsort(-x);cw=np.cumsum(w[i])
    print("%-22s"%tag,"  ".join("[%s] "%f+" ".join("%s %.2f/%.1f"%(S,100*np.mean(g>t),100*np.mean(h>t) if len(h) else 0) for S,(g,h) in G.items()) for f in(.35,.57,.9) for t in [x[i][np.searchsorted(cw,f/100)]]))
if __name__=="__main__":
    for dl in(0,1):
        for b,l in((0,0),(.3,0),(.6,0),(1,0),(0,1),(.6,1),(.6,2)):ev(b,l,dl,f"dl{dl} beta {b} low {l}")
