# correct recitation: 90 random ayahs of each of two readers in no training shard
import random,subprocess,hashlib,os,json
from concurrent.futures import ThreadPoolExecutor
A="/home/user/w/a";B="https://github.com/HazemMancy/itqan/releases/download";RE={"alijaber":"ea","hudhaify":"ar"}
Q={}
for l in open("/home/claude/itqan/app/src/main/assets/quran/quran-uthmani.txt",encoding="utf-8"):
    p=l.rstrip("\n").split("|")
    if len(p)==3:Q[int(p[0]),int(p[1])]=p[2].split(" ")
old={tuple(map(int,l.split()[1:])) for l in open("/home/user/w/clips/clean/list.txt")}
used={(r,tuple(k)) for r,k in json.load(open("/home/user/w/ct/cor.json"))}
rn=random.Random(771);out=[]
for r in RE:
    off={};cur={}
    for l in open(f"{A}/{r}/index.txt"):
        s,a,n,h=l.split();s,a,n=int(s),int(a),int(n);o=cur.get(s,0);off[s,a]=(o,n,h);cur[s]=o+n
    ks=[k for k in Q if 5<=len(Q[k])<=16 and k[1]>1 and k not in old and (r,k) not in used];rn.shuffle(ks)
    for k in ks[:500]:out.append((r,k,off[k]))
def go(j):
    r,k,(o,n,h)=j;p=f"{A}/{r}/{k[0]}_{k[1]}.mp3"
    if not os.path.exists(p):subprocess.run(["curl","-fsSL","--retry","5","-r",f"{o}-{o+n-1}","-o",p,f"{B}/audio-v1-{RE[r]}.{r}/{k[0]:03d}.mp3"],check=True)
    assert hashlib.sha256(open(p,'rb').read()).hexdigest()==h
with ThreadPoolExecutor(12) as ex:list(ex.map(go,out))
json.dump([(r,k) for r,k,_ in out],open("/home/user/w/ct2/cor.json","w"));print(len(out))
