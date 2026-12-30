# every look of the live session on right recitation by professional readers, for each ayah of the tests. python plc.py READER K
import sys,os,json,subprocess,pickle,numpy as np,io,time;sys.path[:0]=["/home/user/w/s","/home/claude/itqan/training"]
import torch;torch.set_num_threads(1);W="/home/user/w/";r=sys.argv[1];k=int(sys.argv[2])
sys.argv=["x"];import rec,three,aio4_model as M;B=three.B
off={};cur={}
for l in open(W+f"a/{r}/index.txt"):s,a,n,h=l.split();s=int(s);o=cur.get(s,0);off[s,int(a)]=(o,int(n));cur[s]=o+int(n)
P=[tuple(x) for x in json.load(open(W+"hd/extra.json"))][k::4] if os.environ.get("EXTRA") else sorted({(o["s"],o["a"]) for f in("wa","ct2") for o in json.load(open(W+f"{f}/list.json"))}|{(112,i) for i in(1,2,3,4)}|{(83,1),(83,2),(83,3)})[k::4]
m=M.load(W+"ctr/fr4.pt").eval();O={};bad=0;S=__import__("requests").Session()
for q in P:
    if q not in off:continue
    o,n=off[q];u=f"{B}/audio-v1-{'ea' if r in('alijaber','nasserqatami') else 'ar'}.{r}/{q[0]:03d}.mp3"
    for t in range(4):
        try:
            z=S.get(u,headers={"Range":f"bytes={o}-{o+n-1}"},timeout=60)
            if z.status_code==206:break
            time.sleep(5*(t+1))
        except Exception:time.sleep(5)
    else:bad+=1;continue
    try:x=three.pcm(z.content)
    except Exception:bad+=1;continue
    if len(x)>90*16000 or len(x)<8000:continue
    lp=M.read(m,x,6);O[q]=rec.go(lp,[q],0,None)
pickle.dump(O,open(W+f"hd/plc-{r}-{"x" if os.environ.get("EXTRA") else ""}{k}.pkl","wb"));print(r,k,len(O),"bad",bad)
