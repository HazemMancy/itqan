import sys;from hnet import *;import sc6 as Z6,json,time
N,N0,N1=Z6.nets("rep/j3C-fr4.pt");OF=np.array([float(dict(g=3,d=3,m=3,l=3).get(k,0)) for k in KS])
WD=[i for i,k in enumerate(KS) if k in "cvogdmle"]
WAX={str(o["n"]) for o in json.load(open(W+"wa/list.json")) if o["sub"]=="Error_3"}
def split(r):
    S=r[0].split("|")[0]
    if S=="ikh":return "ikh" if int(r[2][1:])%5==0 else "ikhdev"
    return S
def table(D,s,tag,qs=(.5,1)):
    """s: a score a row; one limit for the four sets"""
    O={}
    for r,v in zip(D[0],s):
        if r[4] in WD and r[3] is not None:
            q=(split(r),r[0],r[8]);O[q]=(max(O[q][0],v) if q in O else v,r[3])
    G={}
    for (S,_,_),(v,b) in O.items():G.setdefault(S,([],[]))[int(bool(b))].append(v)
    T=("wa","ikh","phone","clean");x=np.concatenate([G[S][0] for S in T]);w=np.concatenate([np.full(len(G[S][0]),.25/len(G[S][0])) for S in T]);i=np.argsort(-x);cw=np.cumsum(w[i]);o=[]
    for q in qs:
        t=x[i][np.searchsorted(cw,q/100)];o.append("%s%%: "%q+" ".join("%s %.1f"%(S,100*np.mean(np.array(G[S][1])>t)) for S in T+("ikhdev",)))
    auc={S:round(float(np.mean([(np.array(G[S][0][::max(1,len(G[S][0])//3000)])<h).mean() for h in G[S][1]])),4) for S in G}
    print("%-26s"%tag," | ".join(o),"| AUC",auc,flush=True)
if __name__=="__main__":
    X,Z=load(["te","trr","tr"]);print(Z.shape,Z.float().std());te=rows(pickle.load(open(W+"hd/rows-te.pkl","rb")),X,4,5,7);tr=rows(pickle.load(open(W+"hd/rows-tr.pkl","rb")),X,4,5,7);print(len(te[0]),len(tr[0]),flush=True)
    with torch.no_grad():j=torch.cat([N.n(te[1][i:i+50000],te[2][i:i+50000],te[3][i:i+50000]) for i in range(0,len(te[1]),50000)]).numpy()
    of=OF[te[1].numpy()];table(te,j-of,"judge 3");table(te,j-of*np.array([.0 if k in "dl" else 1 for k in KS])[te[1].numpy()],"judge 3, d l free");pickle.dump(j,open(W+"hd/j.pkl","wb"))
    for ly,base in(([0],0),([1],0),([2],0),([3],0),([0,1],1),([2,3],1),([0,1,2,3],1)):
        t=time.time();n=train(tr,Z,ly,base,0);s=score(n,te,Z,ly);nm="".join(map(str,ly))+("+j" if base else "");torch.save(n.state_dict(),W+f"hd/h-{nm}.pt");np.save(W+f"hd/s-{nm}.npy",s);print(nm,round(time.time()-t))
        table(te,s-of,nm);table(te,.6*(j-of)+.4*(s-of),nm+" with judge 3")
