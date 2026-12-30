import sys,json,glob,pickle,numpy as np,torch;W="/home/user/w/";sys.path[:0]=[W+"s","/home/claude/itqan/training"];import os;os.chdir(W);import judge2 as J,judge3 as K
WL={str(o["n"]):o for o in json.load(open("wa/list.json"))}
def ld(p,m):
    o={}
    for f in glob.glob(p):
        z=np.load(f)
        for k in z.files:
            a,n=k.split("|")
            if a==m:o[n]=z[k]
    return o
E={"run4 .24":ld("lp2/wa-fr4@6-?.npz","fr4@6"),"run4 .52":ld("lp2/wa-t13@6-0.npz","t13@6"),"base .52":ld("lp2/wa-b13@6-0.npz","b13@6")}
print({k:len(v) for k,v in E.items()})
for u,kd in(("Idgham_NoGhunnah","A"),("Qalqala","Q")):
    print(u)
    for n,o in WL.items():
        if o["sub"]!=u or not o["wrong"]:continue
        r=[]
        for e,D in E.items():
            if n not in D:continue
            S=K.slots(o["s"],o["a"],o["lo"],o["hi"]);q,_,_=K.post(D[n].astype(np.float32),S);r.append(max([round(float(K.doubt(z[0],z,p)),2) for z,p in zip(S,q) if z[0]==kd and any(b is not None and abs(z[1]-b)<2 for b in o["bad"])] or [-1]))
        print("  ",o["u"],o["s"],o["a"],r)
