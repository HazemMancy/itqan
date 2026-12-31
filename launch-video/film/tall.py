"""A list of the app as one long page, joined from the app's own recording, so that it can glide evenly: the emulator draws a scroll in jerks."""
import cv2,numpy as np,edit2
_t={}
def tall(k,t0,t1,top,bot):
    """rows top..bot scroll, the rest stands still. -> (first picture, long strip, how far it goes)"""
    if (k,t0,t1) in _t: return _t[k,t0,t1]
    T=edit2.rec(k)['T']; I=[i for i,t in enumerate(T) if t0<=t<=t1]; first=edit2.pic(k,I[0]).copy(); strip=first[top:bot].copy(); y=0; prev=first
    for i in I[1:]:
        cur=edit2.pic(k,i); g=lambda a:cv2.cvtColor(a[top:bot],cv2.COLOR_BGR2GRAY); a,b=g(prev),g(cur); H=bot-top
        if np.abs(a.astype(int)-b).mean()<.05: continue
        best=None; tpl=a[H//2:H//2+420]   # where the middle of the last picture stands in this one
        r=cv2.matchTemplate(b,tpl,cv2.TM_SQDIFF); _,_,(_,yy),_=cv2.minMaxLoc(r); d=H//2-yy; q=float(r[yy,0])/tpl.size
        if q>3: 
            tpl=a[-430:-10]; r=cv2.matchTemplate(b,tpl,cv2.TM_SQDIFF); _,_,(_,yy),_=cv2.minMaxLoc(r); d=H-430-yy; q=float(r[yy,0])/tpl.size
        if d<0 or q>12: print('odd',k,round(T[i],2),d,round(q,1)); prev=cur; continue
        y+=d; need=y+H-len(strip)
        if need>0: strip=np.vstack([strip,cur[bot-need:bot]])
        prev=cur
    _t[k,t0,t1]=(first,strip,len(strip)-(bot-top)); return _t[k,t0,t1]
def at(k,t0,t1,top,bot,off):
    f,s,m=tall(k,t0,t1,top,bot); off=min(max(off,0),m); i=int(off); x=off-i; h=bot-top; a=s[i:i+h]; o=f.copy(); b=s[i+1:i+1+h] if i+1+h<=len(s) else a; o[top:bot]=cv2.addWeighted(a,1-x,b,x,0) if x>.01 else a; return o
if __name__=='__main__':
    f,s,m=tall('nine',.6,14,128,2120); print(s.shape,m); cv2.imwrite('/tmp/w/sc.jpg',cv2.resize(np.hstack([np.pad(p,((0,max(0,2000-len(p))),(0,20),(0,0))) for p in np.array_split(s,3)]),None,fx=.4,fy=.4,interpolation=cv2.INTER_AREA))
