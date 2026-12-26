import openpyxl,json,re,sys,os,glob,difflib,numpy as np,librosa,collections
sys.dont_write_bytecode=True;sys.path[:0]=["/home/claude/itqan/tools/student","/home/claude/itqan/training"];import aio_real as R;Q=R.K.text()
src=open("s/retasy.py").read();exec(src[src.index("def nb"):src.index("name=")])
D="/home/claude/walaw-aya/datasets/";V={}
for r in list(openpyxl.load_workbook(D+"user-study-verse-pool.xlsx",read_only=True).worksheets[0].iter_rows(values_only=True))[1:]:
    if r[2]:V[r[2]]=r
os.makedirs("wa",exist_ok=True);out=[];info={}
for v,r in V.items():
    s,a=int(r[7]),int(r[8]);q=[nb(x) for x in Q[s,a]];qi=[i for i,x in enumerate(q) if x]
    c,w=(r[3].split(),r[4].split()) if v[0]!="T" else (re.sub("⟪[^⟫]*⟫","",r[5]).split(),)*2
    cz=[nb(x) for x in c];ci=[i for i,x in enumerate(cz) if x]
    # the words of the pool against the Mushaf's
    m=difflib.SequenceMatcher(None,[cz[i][0] for i in ci],[q[i][0] for i in qi],autojunk=False);mp={}
    for i,j,n in m.get_matching_blocks():
        for k in range(n):mp[ci[i+k]]=qi[j+k]
    if v[0]=="T":
        a5,a6=r[5].split(),r[6].split();bad=[i for i in range(min(len(a5),len(a6))) if a5[i]!=a6[i]]
    else:bad=[i for i in range(max(len(c),len(w))) if i>=len(c) or i>=len(w) or c[i]!=w[i]]
    info[v]=dict(s=s,a=a,sub=r[1],n=[len(c),len(w),len(Q[s,a])],bad=[mp.get(i) for i in bad],words=[(c[i],w[i]) for i in bad if i<min(len(c),len(w))],lo=min(mp.values()),hi=max(mp.values())+1)
    print(v,info[v])
n=0
for p in sorted(glob.glob(D+"user-study-recordings/*/*.wav")):
    u=p.split("/")[-2];c,sub,v,k=os.path.basename(p)[:-4].split("__");x,_=librosa.load(p,sr=16000);x.astype(np.float16).tofile(f"wa/{n}.f16")
    out.append(dict(n=n,u=u,cat=c,sub=sub,v=v,wrong=k=="incorrect",sec=len(x)/16000,**{k:info[v][k] for k in("s","a","bad","lo","hi")}));n+=1
json.dump(out,open("wa/list.json","w"));print(len(out),sum(o["sec"] for o in out)/3600,max(o["sec"] for o in out))
