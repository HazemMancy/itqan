# the ear's log-probs on training clips whose place in the Quran is found from what was said. python ear.py k N model
import sys,os,glob,json,time,re,numpy as np,torch;sys.dont_write_bytecode=True;torch.set_num_threads(1)
W="/home/user/w/";k,N,m=int(sys.argv[1]),int(sys.argv[2]),sys.argv[3];sys.path[:0]=[W+"s","/home/claude/itqan/training","/home/claude/itqan/tools/student"]
import judge2 as J,aio_exp1 as A,aio_exp2 as B,distill as D,aio4_model as M
sk=lambda s:re.sub(r"(.)\1+",r"\1","".join(c for c in s.replace("ں","ن").replace("۾","م") if c in J.CON))
T="";P=[]                                      # the whole Quran's letters, with (s,a,word) of each
for (s,a),x in sorted(J.REF.items()):
    for w,p in enumerate(x["p"].split("|")):
        for c in p.replace("ں","ن"):
            if c in J.CON and not(T and T[-1]==c):T+=c;P.append((s,a,w))
def place(seq):
    g=sk("".join(J.V[i] for i in seq))
    if len(g)<8:return
    q=g[:-2];i=T.find(q)
    if i<0:return
    if i and P[i-1]==P[i]:return                # it must begin at a word
    s,a,lo=P[i];e=min(i+len(g)-1,len(P)-1);t=P[e]
    if t[:2]!=(s,a):e=i+len(q)-1;t=P[e]
    if t[:2]!=(s,a):return
    return s,a,lo,t[2]+1
if __name__=="__main__":
    L=[]
    for f in sorted(glob.glob(W+"rw/real-*.pt")):L+=[(it,"people") for it in B.real_items(f,0)]
    for f in sorted(glob.glob(W+"un/*.pt")):L+=[(it,"readers") for it in A.items_of(f,0,D.test_skeletons())]
    L=[(L[i],i) for i in range(k,len(L),N)]
    mod=M.load(W+f"ctr/{m}.pt").eval();out={};meta=[];n0=au=0
    for (it,src),i in L:
        x=np.asarray(it["x"],np.float32);n0+=1
        if not 1.2*16000<len(x)<14*16000:continue
        pl=place([c for c,_ in it["seq"]])
        if not pl:continue
        rng=np.random.default_rng(i);snd="as it is"
        if src=="readers" and i%2:
            y=D.augment(x,it["lp"],rng,[],1.)[0];snd="phone";x=np.asarray(y,np.float32)
        out[str(i)]=M.read(mod,x,6).astype(np.float16);meta.append((str(i),)+pl+(src,str(it["who"]),snd));au+=len(x)/16000
    np.savez(W+f"lp2/tr-{m}-{k}.npz",**out);json.dump(meta,open(W+f"lp2/tr-{m}-{k}.json","w"),ensure_ascii=False);print(n0,len(meta),"hours %.2f"%(au/3600))
