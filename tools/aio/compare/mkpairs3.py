# natural haraka mistakes: a word of one ayah replaced by the same reciter's reading of the same word with one other haraka
import sys,random,collections,json,os,subprocess,hashlib,re
from concurrent.futures import ThreadPoolExecutor
sys.path.insert(0,"/home/claude/itqan/tools/student"); import eval as E
A="/home/user/w/a";B="https://github.com/HazemMancy/itqan/releases/download"
RE={"alijaber":"ea","hudhaify":"ar"}
Q={}
for l in open("/home/claude/itqan/app/src/main/assets/quran/quran-uthmani.txt",encoding="utf-8"):
    p=l.rstrip("\n").split("|")
    if len(p)==3:Q[(int(p[0]),int(p[1]))]=p[2].split(" ")
H=set("َُِ");NAME={"َ":"a","ُ":"u","ِ":"i"}
occ=collections.defaultdict(list)
for k,ws in Q.items():
    if not 5<=len(ws)<=11: continue
    if k[1]==1: continue
    for i in range(1,len(ws)-1):
        w,n,p=ws[i],ws[i+1],ws[i-1]
        if n[0]=="ٱ" or w[0]=="ٱ" or any(c in w for c in "ًࣰٌࣱٍࣲۖۗۚۛۜ") or any(c in p+n for c in "ۖۗۚۛۜ") or len(E.expected([w]))<2: continue
        occ[w].append((k,i))
print("distinct words",len(occ))
g=collections.defaultdict(list)
for w in occ:
    for j,c in enumerate(w):
        if c in H: g[w[:j]+"_"+w[j+1:]].append((w,j))
pairs=[];used={(x["r"],x["want"],x["said"]) for x in json.load(open("/home/user/w/ct/pairs.json"))}
for m,v in g.items():
    if len(v)>1:
        for a in v:
            for b in v:
                if a!=b: pairs.append((a[0],b[0],a[1]))
print("one-haraka pairs",len(pairs))
rnd=random.Random(1111);out=[]
for r in RE:
    P=pairs[:];rnd.shuffle(P);use=collections.Counter();n=0
    for a,b,j in P:
        if (r,a,b) in used:continue
        if use[frozenset((a,b))] or use[a]>1: continue
        use[frozenset((a,b))]+=1;use[a]+=1
        host=rnd.choice(occ[a]);don=rnd.choice(occ[b])
        same=[x for x in occ[a] if x[0]!=host[0]]
        out.append(dict(r=r,host=host,donor=don,ctrl=rnd.choice(same) if same else None,want=a,said=b,j=j,edge=E.is_mark(a[j]) and all(E.is_mark(c) for c in a[j:])));n+=1
        if n==330:break
json.dump(out,open("/home/user/w/ct2/pairs.json","w"),ensure_ascii=False)
print(len(out),sum(x["edge"] for x in out),"end-of-word",sum(x["ctrl"] is not None for x in out),"controls")
need={(x["r"],tuple(h[0])) for x in out for h in (x["host"],x["donor"],x["ctrl"]) if h}
off={}
for r,t in RE.items():
    os.makedirs(f"{A}/{r}",exist_ok=True);cur={}
    subprocess.run(["curl","-fsSL","-o",f"{A}/{r}/index.txt",f"{B}/audio-v1-{t}.{r}/index-v1.txt"],check=True)
    for l in open(f"{A}/{r}/index.txt"):
        s,a,n,h=l.split();s,a,n=int(s),int(a),int(n);o=cur.get(s,0);off[r,(s,a)]=(o,n,h);cur[s]=o+n
def go(j):
    r,k=j;o,n,h=off[j];p=f"{A}/{r}/{k[0]}_{k[1]}.mp3"
    if not os.path.exists(p): subprocess.run(["curl","-fsSL","--retry","5","-r",f"{o}-{o+n-1}","-o",p,f"{B}/audio-v1-{RE[r]}.{r}/{k[0]:03d}.mp3"],check=True)
    assert hashlib.sha256(open(p,'rb').read()).hexdigest()==h
with ThreadPoolExecutor(12) as ex:list(ex.map(go,need))
print(len(need),"clips")
