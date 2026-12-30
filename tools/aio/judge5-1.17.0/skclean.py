import sys;sys.path[:0]=["/home/user/w/s"];import rec;from rec import *;from skrec import ayahs
def flat(t):return "".join(c for i,c in enumerate(t) if i==0 or c!=t[i-1])
def infix(p,h):
    d=[0]*(len(h)+1);best=None
    for i,c in enumerate(p):
        q=[i+1]
        for j,x in enumerate(h):q.append(min(d[j]+(c!=x),d[j+1]+1,q[j]+1))
        d=q
    return min(d)
SH=dict(a="َ",i="ِ",u="ُ",A="َا",I="ِۦ",U="ُۥ")
def go(p):
    G=pickle.load(open(W+"rep/live17p.pkl","rb"))["skip"];C=[c for c in pickle.load(open(W+"rep/folsound.pkl","rb")) if c[1]=="skip"][p::16];T={(r[0],r[1],str(r[2])):r for r in G};o=[]
    for i,c in enumerate(C):
        r=T.get((f"{c[0]}{c[2]}",i,str((c[7]+int(c[6][0]),c[7]+int(c[6][0])+c[2]-1))))
        P=[w for q in ayahs(c[3],c[4]) for w in J.REF[q]["p"].split("|")];a=c[7]+int(c[6][0]);b=a+c[2]-1;L=np.asarray(c[8]);h=flat("".join(J.V[k] for k in L.argmax(1) if k))
        ex=lambda t:flat("".join(SH.get(x,x) for x in t));A="".join(P[max(0,a-2):a]);B="".join(P[b+1:b+3]);d0=infix(ex(A+B),h);n=len(ex(A+B))
        o.append((c[2],d0,n,len(ex("".join(P[a:b+1]))),bool(r and any(x[1]=="S" and abs(x[0]-a)<2 for x in r[4])),bool(r and any(a-1<=x[0]<=b+1 for x in r[4]))))
    return o
if __name__=="__main__":
    with mp.Pool(4) as p:O=sum(p.map(go,range(16)),[])
    for t in(.05,.1,.15,.2,.3,1):
        for q in(1,2):
            z=[o for o in O if o[0]==q and o[1]<=t*o[2]];print(t,q,"clean cuts",len(z),"told %.0f%%"%(100*np.mean([o[4] for o in z])) if z else "","or a letter alert %.0f%%"%(100*np.mean([o[5] for o in z])) if z else "")
