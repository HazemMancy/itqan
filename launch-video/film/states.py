"""Settled looks of the page in a take: when each begins, and a strip to read them. states.py take [from to]"""
import cv2,sys,numpy as np,json
k=sys.argv[1]; a=float(sys.argv[2]) if len(sys.argv)>2 else 0; b=float(sys.argv[3]) if len(sys.argv)>3 else 1e9
v=cv2.VideoCapture(f'/home/claude/lv/{k}/take.mp4'); L=[]; 
while True:
    ok=v.grab(); t=v.get(cv2.CAP_PROP_POS_MSEC)/1000; f=v.retrieve()[1] if ok else None
    if not ok or t>b: break
    if t<a: continue
    if f.shape[0]!=2400: f=cv2.resize(f,(1080,2400))
    L.append((t,cv2.resize(f[330:2080],(270,437),interpolation=cv2.INTER_AREA).astype(np.int16)))
S=[]; ref=None
for i,(t,x) in enumerate(L):
    nxt=L[i+1][0] if i+1<len(L) else t+9
    if nxt-t<.10: continue   # still moving
    if ref is None or (np.abs(x-ref).max(2)>28).sum()>25: S.append((round(t,2),x)); ref=x
print(k,len(L),[s[0] for s in S]); json.dump([s[0] for s in S],open(f'/tmp/w/st_{k}.json','w'))
W=[]
for i,(t,x) in enumerate(S): 
    p=S[i-1][1] if i else x; ys,xs=np.where(np.abs(x-p).max(2)>28); q=x.astype(np.uint8).copy(); cv2.putText(q,f'{t:.1f}',(5,430),0,.8,(0,0,255),2)
    if len(ys): cv2.rectangle(q,(int(xs.min())-3,int(ys.min())-3),(int(xs.max())+3,int(ys.max())+3),(255,0,0),1)
    W.append(q)
c=8; W+= [np.zeros_like(W[0])]*(-len(W)%c); cv2.imwrite(f'/tmp/w/st_{k}.jpg',np.vstack([np.hstack(W[i:i+c]) for i in range(0,len(W),c)]))
