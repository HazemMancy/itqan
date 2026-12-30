import pickle,json,sys,numpy as np,os;W="/home/user/w/";sys.path[:0]=[W+"s"];os.chdir(W);import sc6;from j3mix import *
_,N0,N1=sc6.nets("rep/j3C-fr4.pt");TT=pickle.load(open("k8/te-fr4.pkl","rb"));WL={str(o["n"]):o for o in json.load(open("wa/list.json"))};RU=dict(A=("Idgham_NoGhunnah","Idgham_Ghunnah","Idgham_Mutjanisain","Idgham_Mutqaribain"),Q=("Qalqala",),I=("Iqlab",),H=("Ikhfa",),W=("Ikhfa_Shafawi","Idgham_Shafawi"))
G={k:[] for k in RU};H={};words=0;Wd={}
for S in("wa","phone","clean","ikh"):
    k,y,x=arr(TT[S],5,6)
    with torch.no_grad():a=N0(k,y,x).numpy()
    Wd[S]=len({(r[0],r[3]) for r in TT[S] if S!="wa" or not WL[r[0]]["wrong"]})
    for r,v in zip(TT[S],a):
        q=KS[r[5]]
        if q not in RU:continue
        if S=="wa" and WL[r[0]]["wrong"]:
            o=WL[r[0]]
            if o["sub"] in RU[q] and any(b is not None and abs(r[3]+o["lo"]-b)<2 for b in o["bad"]):H[o["sub"],r[0]]=max(H.get((o["sub"],r[0]),-99),v)
        elif S!="ikh":G[q].append((v,S))
lim={q:np.quantile([v for v,_ in G[q]],.99) for q in G}
for q in RU:
    for u in RU[q]:
        h=[v for (s,n),v in H.items() if s==u];n=sum(o["sub"]==u and o["wrong"] for o in WL.values());print(q,u,"caught",sum(v>lim[q] for v in h),"of",n,"limit",round(float(lim[q]),2))
for S in("wa","phone","clean"):print(S,"false tajweed alerts per 100 right words %.2f"%(100*sum(v>lim[q] and s==S for q in G for v,s in G[q])/Wd[S]),Wd[S])
