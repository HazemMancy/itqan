import os,sys;S=os.path.dirname(os.path.abspath(__file__));ROOT=os.path.join(S,"..","..")  # data folder: /home/user/w
import sys,json,numpy as np,pickle
sys.path.insert(0,S); import known_text as lat;E=lat.E
model,path,var,out=sys.argv[1:5]
V=json.load(open("/home/user/w/m/v3/student-vocab.json"))["vocab"];ch=[c if len(c)==1 else None for c in V];vi=[V.index(q) for q in "َُِ"]
Z=np.load(path)
Q={tuple(map(int,l.split("|")[:2])):l.strip().split("|")[2].split(" ") for l in open(ROOT+"/app/src/main/assets/quran/quran-uthmani.txt") if l.count("|")==2}
R=[];K=lat.text()
for l in open(f"/home/user/w/clips/{var}/list.txt"):
    f,s,a=l.split();W=Q[int(s),int(a)]
    lp=Z[f].astype(np.float64);mk,rt=E.judge(W,E.heard(E.ctc(lp,ch,0,vi)));assert len(K[int(s),int(a)])==len(W),(s,a);o,z=lat.score(lp,K[int(s),int(a)],ch)
    vow=[w for w in range(len(W)) if any(r["w"]==w and r["v"] for r in E.expected(W))]
    R.append((f,len(W),vow,mk,rt,o,z))
pickle.dump(R,open(out,"wb"))
