# word doubts of each model on real people's sets -> rep/ppl-<set>.pkl rows (model,set,clip,person,word,bad(True/False/None),letters+harakat doubt,sureness,clip label)
import sys,json,glob,pickle,numpy as np,multiprocessing as mp
sys.dont_write_bytecode=True;sys.path[:0]=["/home/claude/itqan/tools/student","/home/claude/itqan/training"];import aio_real as R
W="/home/user/w/";V=json.load(open(W+"aio/vocab.json"))["vocab"];C=[""]+V[1:];Q=R.K.text()
def meta(s):
    m={}
    for o in json.load(open(W+s+"/list.json")):
        if s=="rs":w=Q[o["s"],o["a"]][o["b"]:o["e"]];bad=[None]*len(w);who,lab=o["who"],o["label"]
        elif s=="sb":
            if o["n"][0]!="r":continue
            w=[Q[a,b][c] for a,b,c in o["words"]];bad=[None if x is None and not o["rev"] else bool(x) and "Letters" in x or bool(x) and "Tashkeel" in str(x) for x in o["marks"]];who,lab=o["rec"],str(o["marks"])
        else:w=Q[o["s"],o["a"]][o["lo"]:o["hi"]];bad=[o["wrong"] and o["cat"]!="Tajweed" and i+o["lo"] in o["bad"] for i in range(len(w))];who,lab=o["u"],o["v"]+("-" if o["wrong"] else "+")
        m[str(o["n"])]=(w,bad,who,lab)
    return m
def one(a):
    s,p=a;Z=np.load(p);M=meta(s);out=[]
    for key in Z.files:
        m,n=key.split("|")
        if n not in M or m[:3]=="til":continue
        w,bad,who,lab=M[n];x=np.zeros(len(w));ok=np.ones(len(w))
        for a,b,q,no in R.K.score(Z[key].astype(float),w,C,sukoon=True)[0]:
            q=[float(z) for z in q]
            if b==-2:x[a]=max(x[a],q[1],q[2],no);continue
            if b<0:x[a]=max(x[a],q[1],no);ok[a]=min(ok[a],q[0])
            else:x[a]=max([x[a],no]+[q[j] for j in range(3) if j!=b]);ok[a]=min(ok[a],q[b]+max(0,-no))
        for i in range(len(w)):out.append((m,s,n,who,i,bad[i],x[i],ok[i],lab))
    return out
if __name__=="__main__":
    with mp.Pool(4) as p:
        for s in sys.argv[1:]:
            r=sum(p.map(one,[(s,f) for f in sorted(glob.glob(W+f"lp2/{s}-*.npz"))],1),[]);pickle.dump(r,open(W+f"rep/ppl-{s}.pkl","wb"));print(s,len(r))
