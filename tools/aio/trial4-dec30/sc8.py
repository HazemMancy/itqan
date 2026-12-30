# trial 4's score: the same test words for run 4 and for the taught ear; each of the 16 people judged by the ear that never heard them
# python sc8.py feats NAME(k8 weights or fr4) FOLD | show PREFIX (reads PREFIX0..3)
import sys,json,glob,pickle,os,numpy as np,multiprocessing as mp,collections;W="/home/user/w/";cmd,nm=sys.argv[1],sys.argv[2];FD=int(sys.argv[3]) if len(sys.argv)>3 else -1
sys.path[:0]=[W+"s",W+"k8","/home/claude/itqan/training"]
WL={str(o["n"]):o for o in json.load(open(W+"wa/list.json"))}
def go(a):
    f,Ss=a;import torch;torch.set_num_threads(1);sys.argv=["x","k","1","1","-1"];import importlib,judge3 as K,aio4_model as M,k8 as T
    m=T.Up(M.load(W+"ctr/fr4.pt")).eval()
    if nm!="fr4":m.load_state_dict({k:v.float() for k,v in torch.load(W+f"k8/{nm}.pt").items()})
    z=np.load(f);out=[]
    def meta(S):sys.argv=["x",S,"x"];sys.modules.pop("j2t",None);return importlib.import_module("j2t").M
    for S in Ss:
        ME=meta(S)
        for k in z.files:
            s0,n=k.split("|",1)
            if s0!=S or n.endswith("|n") or n not in ME or (S=="wa" and FD>=0 and int(WL[n]["u"][-2:])%4!=FD):continue
            x=torch.from_numpy(z[k]).float()[None]
            with torch.no_grad():l=m(x,torch.tensor([x.shape[1]]))[0].numpy()
            l=l[M.LEAD//640:][:int(z[k+"|n"])];s,a,lo,hi,bad,who,lab=ME[n]
            for i,w,kd,sy,q in K.feats(l,K.slots(s,a,lo,hi)):out.append((S,(n,who,lab,w-lo,bad[w-lo],K.KS.index(kd),sy,q)))
    return out
if cmd=="feats" and __name__=="__main__":
    T=collections.defaultdict(list);J=[(f,(S,)) for S in("wa","ikh","phone","clean") for f in sorted(glob.glob(W+"k8/t-?.npz"))]
    with mp.Pool(int(os.environ.get("NP","4"))) as p:
        for o in p.imap_unordered(go,J,1):
            for S,r in o:T[S].append(r)
    pickle.dump(dict(T),open(W+f"k8/te-{nm}.pkl","wb"));print(nm,{s:len(v) for s,v in T.items()})
if cmd=="show":
    import torch,sc6;from j3mix import *;N,N0,N1=sc6.nets("rep/j3C-fr4.pt");RU=dict(Idgham_NoGhunnah="A",Qalqala="Q",Iqlab="I",Ikhfa="H",Ikhfa_Shafawi="W",Mad_Tabeei="m")
    if os.environ.get("RULE"):N=N1
    def tab(TT):
        O={}
        for S in TT:
            D,B,_=words(N,TT[S]);O[S]={k:(v,B[k][4]) for k,v in D.items() if B[k][4] is not None};k,y,x=arr(TT[S],5,6)
            with torch.no_grad():a=N0(k,y,x).numpy()
            for r,u in zip(TT[S],a):
                q=KS[r[5]]
                if q in"AQHIWm":O.setdefault("k"+q,{})[S,r[0],r[3]]=max(u,O.get("k"+q,{}).get((S,r[0],r[3]),(-99,))[0]),r[4]
        return O
    b=tab(pickle.load(open(W+"k8/te-fr4.pkl","rb")));F=[pickle.load(open(W+f"k8/te-{nm}{f}.pkl","rb")) for f in range(4) if os.path.exists(W+f"k8/te-{nm}{f}.pkl")];t={}
    for q in[tab(x) for x in F]:
        for S,v in q.items():
            for k,x in v.items():t.setdefault(S,{}).setdefault(k,[]).append(x)
    auc=lambda h,g:float(np.mean((np.array(h)[:,None]>np.array(g)[None])+.5*(np.array(h)[:,None]==np.array(g)[None])))
    # several ears judge the sets nobody of theirs taught: their mean result over ears; each of the 16 people has one ear only
    def lim(O,q,j):
        x=[];w=[]
        for S in("wa","ikh","phone","clean"):g=[v[min(j,len(v)-1)][0] for v in O[S].values() if not v[0][1]];x+=g;w+=[1/len(g)/4]*len(g)
        x,w=np.array(x),np.array(w);i=np.argsort(-x);return x[i][np.searchsorted(np.cumsum(w[i]),q/100)]
    b1={S:{k:[v] for k,v in d.items() if k in t.get(S,{})} for S,d in b.items()}
    for tag,O in(("run 4",b1),(nm,t)):
        J=max(len(v) for S in("ikh",) for v in O[S].values());R=[]
        for q in(.5,1.):
            o=[]
            for S in("wa","ikh","phone","clean"):
                z=[]
                for j in range(J):L=lim(O,q,j);g=[v[min(j,len(v)-1)] for v in O[S].values()];z.append((100*np.mean([a>L for a,c in g if not c]),100*np.mean([a>L for a,c in g if c])))
                z=np.mean(z,0);o.append("%s %.2f/%.1f"%(S,*z))
            R.append("%s%%: "%q+" ".join(o))
        print("%-6s"%tag," | ".join(R))
        for u,kd in RU.items():
            g=[v[0][0] for (S,n,w),v in O["k"+kd].items() if S=="wa" and not WL[n]["wrong"] or S in("phone","clean") and v[0][1] is False];h={}
            for (S,n,w),v in O["k"+kd].items():
                if S=="wa" and WL[n]["sub"]==u and WL[n]["wrong"] and any(x is not None and abs(w+WL[n]["lo"]-x)<2 for x in WL[n]["bad"]):h[n]=max(h.get(n,-99),v[0][0])
            h=list(h.values());print("    %-17s n %d AUC %.3f caught at 1/2/5%% false"%(u,len(h),auc(h,g)),[round(100*np.mean(np.array(h)>np.quantile(g,1-q/100))) for q in(1,2,5)])
        Qs=[]
        for j in range(J):
            q=[(sc6.qlab(n,w),v[min(j,len(v)-1)][0]) for (S,n,w),v in O["kQ"].items() if S=="ikh"];g=[p for l,p in q if l==0];h=[p for l,p in q if l==1];Qs.append([auc(h,g)*100]+[100*np.mean(np.array(h)>np.quantile(g,1-z)) for z in(.02,.05,.1)])
        print("    learners' qalqalah %d/%d AUC, caught at 2/5/10%% false"%(len(g),len(h)),np.mean(Qs,0).round(1))
