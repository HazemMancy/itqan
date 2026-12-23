import os,sys;S=os.path.dirname(os.path.abspath(__file__));ROOT=os.path.join(S,"..","..")  # data folder: /home/user/w
# finding the ayah anywhere in the Quran from the first seconds, from the phoneme model's letters alone
import sys,json,numpy as np,collections
sys.path.insert(0,S);import known_text as lat;E=lat.E
name,path,var=sys.argv[1:4]
V=json.load(open("/home/user/w/m/v3/student-vocab.json"))["vocab"];ch=[c if len(c)==1 else None for c in V];vi=[V.index(q) for q in "َُِ"];E.VOCAB=V;m=E.Model(name,path,1)
K=lat.text();seq=[];pos=[]
for k,W in K.items():
    for e in E.expected(W): seq.append(e["c"]+(e["v"] or ""));pos.append((k,e["w"]))
G=4;ix=collections.defaultdict(list);cs=[s[0] for s in seq]
for i in range(len(cs)-G): ix["".join(cs[i:i+G])].append(i)
key=lambda k:" ".join(K[k])
res=collections.defaultdict(lambda:[0,0,0])
for l in open(f"/home/user/w/clips/{var}/list.txt"):
    f,s,a=l.split();x=np.fromfile(f"/home/user/w/clips/{var}/{f}",np.float32)
    on=np.argmax(np.abs(x)>.05*np.max(np.abs(x)))
    for sec in (3,5,8):
        y=x[:on+sec*16000]
        if len(x)-on<sec*16000*.8: continue
        lp,_=m.logp(y);h=E.heard(E.ctc(lp,ch,0,vi));hs=[q["c"]+(q["v"] or "") for q in h];hc="".join(q[0] for q in hs)
        vote=collections.Counter()
        for j in range(len(hc)-G+1):
            for i in ix.get(hc[j:j+G],()): vote[(i-j)//3]+=1
        best=[]
        for d,_ in vote.most_common(40):
            o=max(0,d*3-3);best.append((E.edits(hs,seq[o:o+len(hs)+6])-6,o))
        best.sort();r=res[sec];r[0]+=1
        if best:
            top=best[0][0];c=[pos[min(o+4+len(hs)//2,len(pos)-1)][0] for e,o in best if e==top]
            T=(int(s),int(a));near=lambda k:k[0]==T[0] and abs(k[1]-T[1])<=1
            r[1]+=near(c[0]);r[2]+=any(near(k) for k in c)
print(name,var,{k:(v[0],round(100*v[1]/v[0],1),round(100*v[2]/v[0],1)) for k,v in res.items()})
