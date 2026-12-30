import sys;sys.path[:0]=["/home/user/w/s"];from hev import *
X,Z=load(["te","trr","tr"]);te=rows(pickle.load(open(W+"hd/rows-te.pkl","rb")),X,4,5,7);tr=rows(pickle.load(open(W+"hd/rows-tr.pkl","rb")),X,4,5,7)
j=pickle.load(open(W+"hd/j.pkl","rb"));of=OF[te[1].numpy()];table(te,j-of,"judge 3")
IK=Z6.IK;sel=[];lab=[]
for i,r in enumerate(te[0]):
    if split(r)!="ikhdev":continue
    kd=KS[r[4]]
    if kd=="Q":
        q=Z6.qlab(r[0].split("|")[1],r[8])
        if q is not None:sel.append(i);lab.append(float(q))
    elif kd in "cvogdmle":
        if r[3] is False:sel.append(i);lab.append(0.)
        elif r[3] and r[8]==3 and kd=="v" and K.V[r[5][1]]=="ف":sel.append(i);lab.append(1.)
rng=np.random.default_rng(0);lab=np.array(lab);sel=np.array(sel);Qk=np.array([KS[te[0][i][4]]=="Q" for i in sel]);m=(lab>0)|Qk|(rng.random(len(lab))<6000/len(lab));sel=torch.tensor(sel[m]);ex=(te[1][sel],te[2][sel],te[3][sel],te[4][sel],torch.tensor(lab[m],dtype=torch.float32));print(len(sel),int(ex[4].sum()))
S={}
for ly,base in(([0,1],1),([2,3],1),([0,1,2,3],1),([1,2],1),([],1)):
    if not ly:continue
    s=np.mean([score(train(tr,Z,ly,base,sd,extra=ex),te,Z,ly) for sd in range(3)],0);nm="".join(map(str,ly));np.save(W+f"hd/sx-{nm}.npy",s);S[nm]=s
    for a in(.3,.5,1):table(te,(1-a)*(j-of)+a*(s-of),f"{nm} x{a}")
s=np.mean(list(S.values()),0)
for a in(.3,.5):table(te,(1-a)*(j-of)+a*(s-of),f"all x{a}")
# qalqalah of learners kept for the test
q=[(Z6.qlab(r[0].split("|")[1],r[8]),i) for i,r in enumerate(te[0]) if split(r)=="ikh" and KS[r[4]]=="Q"];q=[(l,i) for l,i in q if l is not None];l=np.array([a for a,_ in q]);ii=np.array([b for _,b in q])
with torch.no_grad():j0=N0(te[1][ii],te[2][ii],te[3][ii]).numpy()
for t,v in [("judge 3",j0)]+[(k,v[ii]) for k,v in S.items()]+[("mix",j0+s[ii])]:
    g,h=v[l==0],v[l==1];print("qalqalah",t,len(g),len(h),"AUC %.3f"%np.mean((h[:,None]>g)),[round(100*np.mean(h>np.quantile(g,1-z))) for z in(.02,.05,.1)])
