"""The streaming ear's rows for the whole Quran by professional readers, small: for each 40 ms the symbols over .4% as bytes.
python rows.py SHARD OF OUT MODEL. Audio: this repository's own releases (audio-v1-ar.*). Output: OUT/READER-SURAH.npz"""
import sys,os,io,urllib.request,time,multiprocessing as mp,numpy as np
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
B="https://github.com/HazemMancy/itqan/releases/download";RD=("husary","alafasy","minshawi","muhammadayyoub")
def get(u):
    for t in range(6):
        try:return urllib.request.urlopen(u,timeout=180).read()
        except Exception as e:print("again",u,e,flush=True);time.sleep(5*(t+1))
    raise SystemExit("no "+u)
def pcm(b):
    import av
    c=av.open(io.BytesIO(b));r=av.AudioResampler("flt","mono",16000);o=[]
    for f in c.decode(audio=0):o+=[g.to_ndarray()[0] for g in r.resample(f)]
    return np.concatenate(o).astype(np.float32)
def small(lp):
    """(count a row, symbols, -40*log p) of the symbols over .4%"""
    m=lp>np.log(.004);t,k=np.where(m);return m.sum(1).astype(np.uint8),k.astype(np.uint8),np.clip(np.round(-lp[t,k]*40),0,255).astype(np.uint8)
def one(a):
    r,s,i,cl,out,model=a
    import torch,xp;torch.set_num_threads(1);O=xp.Ort(model,1);d=get(f"{B}/audio-v1-ar.{r}/{s:03d}.mp3");p=0;Z={}
    for y,n in cl:
        q=d[p:p+n];p+=n
        if y is None:continue
        try:x=pcm(q)
        except Exception as e:print("bad",r,s,y,e,flush=True);continue
        if len(x)<4000:continue
        Z.update({f"{y}n":0,**dict(zip((f"{y}n",f"{y}k",f"{y}v"),small(O.logp(x))))})
    np.savez_compressed(f"{out}/{r}-{s:03d}-{i:03d}.npz",**Z);print("done",r,s,len(Z)//3,flush=True)
if __name__=="__main__":
    k,n,out,model=int(sys.argv[1]),int(sys.argv[2]),sys.argv[3],sys.argv[4];os.makedirs(out,exist_ok=True);J=[]
    for r in RD:
        S={}
        for l in get(f"{B}/audio-v1-ar.{r}/index-v1.txt").decode().splitlines():s,a,b,h=l.split();S.setdefault(int(s),[]).append((int(a),int(b)))
        for s,L in S.items():
            for i in range(0,len(L),72):J.append((sum(b for _,b in L[i:i+72]),r,s,i,[(a if i<=j<i+72 else None,b) for j,(a,b) in enumerate(L)]))
    J.sort(key=lambda j:(-j[0],j[1:4]));bins=[[0,[]] for _ in range(n)]
    for j in J:b=min(bins,key=lambda b:b[0]);b[0]+=j[0];b[1].append(j)
    M=[(r,s,i,cl,out,model) for _,r,s,i,cl in bins[k][1]];print(k,len(M),"MB",round(bins[k][0]/1e6),flush=True)
    with mp.Pool(4,maxtasksperchild=1) as p:list(p.imap_unordered(one,M,1))
