import sys,json,glob,pickle,numpy as np,multiprocessing as mp,collections
sys.dont_write_bytecode=True;sys.path[:0]=["/home/user/w/s"];import judge2 as J
W=J.W;S=sys.argv[1];MS=sys.argv[2].split(",")
def meta():
    if S=="wa":return {str(o["n"]):(o["s"],o["a"],o["lo"],o["hi"],[None if o["wrong"] and o["cat"]=="Tajweed" and any(abs(i-b)<2 for b in o["bad"] if b is not None) or (o["s"],o["a"])==(79,11) and i==3 else o["wrong"] and i in o["bad"] for i in range(o["lo"],o["hi"])],o["u"],o["cat"]+("-" if o["wrong"] else "+")) for o in json.load(open(W+"wa/list.json"))}
    if S=="rs":return {str(o["n"]):(o["s"],o["a"],o["b"],o["e"],[None]*(o["e"]-o["b"]),o["who"],o["label"]) for o in json.load(open(W+"rs/list.json"))}
    if S=="ikh":
        sys.path[:0]=["/home/claude/itqan/tools/student","/home/claude/itqan/training"];sys.argv=["x","x","x","ct2"];import cmp3
        out={}
        for f,o in cmp3.ikmeta().items():
            Q=cmp3.Q[112,o["v"]];out[f]=(112,o["v"],0,len(Q),[cmp3.R.bare(w) in o["said"] for w in Q],f"p{o['who']}",o["kind"])
        return out
    n=lambda s,a:len(J.REF[s,a]["w"]);return {o["n"]+"."+S:(o["s"],o["a"],0,n(o["s"],o["a"]),[i==o["w"] for i in range(n(o["s"],o["a"]))],o["n"],o["kind"]) for o in json.load(open(W+"ct2/list.json"))}
M=meta()
KEEP=set(o["n"]+"."+S for o in json.load(open(W+"ct2/list.json"))[::4])
def one(p):
    out=[];z=np.load(p)
    for k in z.files:
        m,n=k.split("|")
        if m not in MS or n not in M or (S in("clean","phone") and n not in KEEP):continue
        s,a,lo,hi,bad,who,lab=M[n]
        for w,kd,x in J.judge(z[k],s,a,lo,hi):out.append((m,n,who,lab,w-lo,bad[w-lo],kd,x))
    return out
if __name__=="__main__":
    fs=glob.glob(W+f"lp2/{S}-*.npz")+(glob.glob(W+"lc/ikh-*")+glob.glob(W+"lc/f*ikh*") if S=="ikh" else [])+(glob.glob(W+"lc/oct-fc1*")+glob.glob(W+"lc/fct*") if S in("clean","phone") else [])
    with mp.Pool(4) as p:r=sum(p.map(one,fs,1),[])
    pickle.dump(r,open(W+f"rep/j2-{S}.pkl","wb"));print(S,len(r))
