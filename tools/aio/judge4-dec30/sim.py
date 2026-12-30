import pickle,numpy as np,collections,sys,os;sys.path[:0]=["/home/user/w/s"];import judge2 as J
G=pickle.load(open("/home/user/w/rep/rec-%s.pkl"%os.environ.get("EAR","fr4"),"rb"));KD="cvogdmle"
A={}
import json
for o in json.load(open("/home/user/w/wa/list.json")):A[str(o["n"])]=o
def words(S):
    """{(clip,word):(bad,{(look>0,kind):best score})}, places outside too"""
    O={}
    for n,who,lo,bad,R in G[S]:
        for i in range(len(bad) if bad else 13):
            b=bad[i] if bad else False
            if S=="wa" and b and J.REF[A[n]["s"],A[n]["a"]]["w"][lo+i]=="وَٱلْأَرْضِ" and A[n]["sub"]=="Error_3":b=None
            O[n,lo+i]=[b,{},who]
        for w,l,ok,m in R:
            if (n,w) not in O:O[n,w]=[False,{},who]
            if not ok:continue
            for v,k,y in m:
                if k in KD:
                    q=(int(l>0),k);O[n,w][1][q]=max(O[n,w][1].get(q,-99),v)
    return O
W={S:words(S) for S in G}
def alert(d,L):return any(v>L[q] for q,v in d.items())
def rate(L,S,split=None):
    g=[alert(d,L) for b,d,w in W[S].values() if b is False];h=[alert(d,L) for b,d,w in W[S].values() if b];return 100*np.mean(g),100*np.mean(h) if h else 0,len(g),len(h)
OLD={(l,k):(1-l)+(3 if k in"gdml" else 0) for l in(0,1) for k in KD}
CAL=("people","readers","readers-ph","lib")
def cal(q,sets=CAL,floor=-99):
    L={}
    for l in(0,1):
        for k in KD:
            x=[];w=[]
            for S in sets:
                y=[d.get((l,k),-99) for b,d,_ in W[S].values()];x+=y;w+=[1/len(y)]*len(y)
            x=np.array(x);w=np.array(w)/len(sets);i=np.argsort(-x);j=min(np.searchsorted(np.cumsum(w[i]),q/100),len(i)-1);L[l,k]=max(floor,float(x[i][j]))
    return L
def show(L,t):print("%-22s"%t," ".join("%s %.2f/%.1f"%((S,)+rate(L,S)[:2]) for S in("wa","ikh","clean","phone")),"| right only"," ".join("%s %.2f"%(S,rate(L,S)[0]) for S in("people","readers","readers-ph","lib","retasy") if S in W))
if __name__=="__main__":
    print({S:rate(OLD,S)[2:] for S in W});show(OLD,"now")
    for q in(.02,.03,.05,.08,.12,.2):L=cal(q);show(L,"per kind %.2f"%q)
    L=cal(.05);print({k:(round(L[0,k],1),round(L[1,k],1),OLD[0,k],OLD[1,k]) for k in KD})
