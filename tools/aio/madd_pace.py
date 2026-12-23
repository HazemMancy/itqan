# Madd length by time and the reader's own pace, against the experts' marks of qdat_bench. Data folder: /home/user/w
import sys,os,json,torch,numpy as np
sys.argv=["x","mix"];exec(open("/home/user/w/s/rtest.py").read().split("f=lambda")[0].replace("d=R.tests()","d=[('bench',R.sound(r['audio']),r) for r in R.rows('bench')]"))
import aio_exp2 as B
X=[]
for _,x,r in d:
    with torch.no_grad():lp=m(D.app_mel(fe,x)[None])[0]
    q=B.timed(lp,0);S=[V[i[0]] for i in q]
    def find(p,frm=0):
        for j in range(frm,len(S)-len(p)+1):
            if S[j:j+len(p)]==p:return j
    # pace: from the first sound to the last before the long ones, per written sound
    t=[a[1] for a in q];gaps=[(q[j+1][1]-q[j-1][1])*.02 for j in range(1,len(q)-1) if S[j] in A.SHORT and S[j+1] in A.LETTERS]
    pace=np.median(gaps);g=D.greedy(lp.argmax(-1).tolist(),0);G="".join(V[i] for i in g)
    row={}
    j=find(["ن","َ","ا","ء"])
    if j is not None:row["separate_madd"]=((q[j+3][1]-q[j+1][2])*.02/pace,len(G.split("ن")[0]) and max((len(z) for z in __import__("re").findall("نَ(ا+)ء",G)),default=0))
    j=find(["ي","ُ","ۥ","ب"])
    if j is not None:row["madd_aared_len"]=((q[j+3][1]-q[j+1][2])*.02/pace,max((len(z) for z in __import__("re").findall("يُ(ۥ+)ب",G)),default=0))
    X.append((r,row))
for k,lo,hi in(("separate_madd",2,4),("madd_aared_len",2,4)):
    P=[(r[k],w[k]) for r,w in X if k in w];a=[v[0] for y,v in P if y<=lo];b=[v[0] for y,v in P if y>=hi]
    auc=np.mean([(p>q_)+.5*(p==q_) for p in b for q_ in a]);best=max(np.mean([v<=th for v in a]+[v>th for v in b]) for th in a+b)
    c=np.mean([v[1]<=lo+0 for y,v in P if y<=lo]+[v[1]>=hi-0 for y,v in P if y>=hi])
    print(k,"clips",len(P),"short",len(a),"long",len(b),"median time in paces",round(np.median(a),2),round(np.median(b),2),"AUC",round(float(auc),3),"best threshold right",round(100*float(best),1),"| written counts right",round(100*float(c),1))
