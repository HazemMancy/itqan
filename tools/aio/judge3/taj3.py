import sys;sys.path[:0]=["/home/user/w/s"];from j3mix import *
import json
nm=sys.argv[1];TT=pickle.load(open(W+f"rep/j3te-{nm}.pkl","rb"));ns=[]
for d in torch.load(W+f"rep/j3C-{nm}.pt"):n=Net();n.load_state_dict(d);ns.append(n.eval())
A={str(o["n"]):o for o in json.load(open(W+"wa/list.json"))};RULE=dict(Qalqala="Q",Iqlab="I",Ikhfa="H",Ikhfa_Shafawi="W",Idgham_Ghunnah="A",Idgham_NoGhunnah="A",Idgham_Mutqaribain="A",Idgham_Mutjanisain="A")
D={}
for w in(0,1.):
    mix=Mix(ns,w);allg=collections.defaultdict(list);X={}
    for s in("wa","ikh","phone","clean"):
        T=TT[s];k,y,x=arr(T,5,6)
        with torch.no_grad():v=torch.cat([mix(k[i:i+50000],y[i:i+50000],x[i:i+50000]) for i in range(0,len(k),50000)]).numpy()
        for r,q in zip(T,v):
            kd=KS[r[5]]
            if s=="wa":
                X[r[0],r[3],kd]=max(X.get((r[0],r[3],kd),-99),q)
                if not A[r[0]]["wrong"]:allg[kd].append(q)
            elif r[4] is False:allg[kd].append(q)
    for u,kd in RULE.items():
        b=np.array([max([X.get((n,w2-o["lo"],kd),-99) for w2 in o["bad"] if w2 is not None]) for n,o in A.items() if o["sub"]==u and o["wrong"]]);g=np.array(allg[kd]);print("judge 3" if w==0 else "judge 2","%-20s"%u,kd,"right places",len(g),"wrong",len(b),"caught at .5/1/2%% false: %s"%[round(100*np.mean(b>np.quantile(g,1-q/100))) for q in(.5,1,2)])
