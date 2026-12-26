# hearing alone, Tilawa's listener v ours: words read back whole. Each model's greedy reading aligned to its own reference (consonants only, then with harakat)
import json,sys,re,glob,numpy as np,collections,multiprocessing as mp
sys.dont_write_bytecode=True;sys.path[:0]=["/home/claude/itqan/tools/student","/home/claude/itqan/training"];import aio_real as R
W="/home/user/w/";V=json.load(open(W+"aio/vocab.json"))["vocab"];ref={(x["s"],x["a"]):x for x in json.load(open(W+"tilawa/ref.json"))["ayahs"]}
S=json.load(open(W+"tilawa/full/manifest.json"))["symbols"];ONE={"aa":"A","ii":"I","uu":"U","blank":"","foreign":"~"}
def greedy(l,sy):
    a=l.argmax(1);p=-1;o=[]
    for i in a:
        if i!=p and i:o.append(sy[i])
        p=i
    return "".join(o)
CONS=set("ءبتثجحخدذرزسشصضطظعغفقكلمنهوي")
def cons(s,ours):
    if ours:s=s.replace("ں","ن").replace("۾","م").replace("ۦ","ي").replace("ۥ","و") # held yaa/waw
    s=s.replace("ں","ن");s="".join(c for c in s if c in CONS and c not in "وي");return re.sub(r"(.)\1+",r"\1",s)
def ed(a,b):
    d=np.arange(len(b)+1)
    for i,c in enumerate(a,1):
        q=d.copy();d[0]=i
        for j in range(1,len(b)+1):d[j]=min(q[j]+1,d[j-1]+1,q[j-1]+(c!=b[j-1]))
    return d[-1]
def job(p):
    Z=np.load(p);O={o["n"]:o for o in json.load(open(W+"ct2/list.json"))};A={str(o["n"]):o for o in json.load(open(W+"wa/list.json"))};out=[]
    for k in Z.files:
        m,n=k.split("|");c="people"
        if "lp2/wa" in p:
            o=A[n]
            if o["wrong"]:continue
            r=ref[o["s"],o["a"]];t="".join(r["p"].split("|")[o["lo"]:o["hi"]])
        else:
            b,c=(n.rsplit(".",1) if "." in n else (n,p.split("/")[-1].split("-")[0]));o=O[b]
            if o["kind"]!="cor":continue
            r=ref[o["s"],o["a"]];t=r["p"]
        sy=[ONE.get(x,x) for x in S] if m[:3]=="til" else V
        t=cons(t,0);h=cons(greedy(Z[k],sy),m[:3]!="til");out.append((c,m,ed(t,h),len(t)))
    return out
if __name__=="__main__":
    fs=[f for f in glob.glob(W+"lp2/clean-*")+glob.glob(W+"lp2/phone-*")+glob.glob(W+"lp2/wa-*")]+glob.glob(W+"lc/oct-*")
    with mp.Pool(3) as p:r=sum(p.map(job,fs),[])
    d=collections.defaultdict(lambda:[0,0,0]);
    for c,m,e,n in r:d[c,m][0]+=e;d[c,m][1]+=n;d[c,m][2]+=1
    for k,v in sorted(d.items()):print(k,"letters wrong %.2f%%"%(100*v[0]/v[1]),v[2])
