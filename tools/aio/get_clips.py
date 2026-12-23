import os,sys;S=os.path.dirname(os.path.abspath(__file__));ROOT=os.path.join(S,"..","..")  # data folder: /home/user/w
import subprocess,sys,os
from concurrent.futures import ThreadPoolExecutor
A="/home/user/w/a"; B="https://github.com/HazemMancy/itqan/releases/download"
RE=["husary","alafasy","minshawi","abdulbasitmurattal","mahermuaiqly","hudhaify"]
AY="1:2 1:5 1:7 2:2 2:5 3:8 18:10 20:25 20:26 20:27 20:28 36:3 36:4 36:5 55:3 55:4 67:1 67:2 67:3 67:5 78:6 78:7 112:1 112:4".split()
jobs=[]
for r in RE:
    off={};cur={}
    for l in open(f"{A}/{r}/index.txt"):
        s,a,n,h=l.split();s=int(s);o=cur.get(s,0);off[f"{s}:{a}"]=(s,o,int(n),h);cur[s]=o+int(n)
    for q in AY: jobs.append((r,q)+off[q])
import hashlib
def go(j):
    r,q,s,o,n,h=j;p=f"{A}/{r}/{q.replace(':','_')}.mp3"
    if not os.path.exists(p): subprocess.run(["curl","-fsSL","--retry","4","-r",f"{o}-{o+n-1}","-o",p,f"{B}/audio-v1-ar.{r}/{s:03d}.mp3"],check=True)
    assert hashlib.sha256(open(p,'rb').read()).hexdigest()==h,p
with ThreadPoolExecutor(8) as ex: list(ex.map(go,jobs))
print(len(jobs))
