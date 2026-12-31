"""Puts the continuous film together, 60 frames a second: plates, the app's screen tied to the reader's words, the note brought forward, the captions. film3.py OUTDIR HEIGHT PLATES [i/k|n,n,..]"""
import sys,os,json,cv2,numpy as np,bisect; from multiprocessing import get_context
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__))); cv2.setNumThreads(1)
import comp,edit2,film,tall,timeline as TL; from film import words,lay,flow,G; from one_take import smooth
FPS=TL.FPS; P_=TL.plates(); _pl={}
def load(n):
    if n not in _pl:
        if len(_pl)>5: _pl.clear()
        f=f"{G['pl']}/p{n:05d}."; im=cv2.imread(f+('png' if os.path.exists(f+'png') else 'webp')); I=json.load(open(f+'json')); W=G['h']*9//16; r=W/I['w']; im=cv2.resize(im,(W,G['h']),interpolation=cv2.INTER_LANCZOS4) if im.shape[1]!=W else im; I['c']=[[a*r,b*r] for a,b in I['c']]; I['k']*=r; _pl[n]=(im,I)
    return _pl[n]
def spline(p0,p1,p2,p3,h0,h1,h2,x):   # smooth through the rendered places, so that the screen keeps the camera's own ease
    m1=(p2-p0)/(h0+h1)*h1 if h0 else p2-p1; m2=(p3-p1)/(h1+h2)*h1 if h2 else p2-p1; return (2*x**3-3*x*x+1)*p1+(x**3-2*x*x+x)*m1+(-2*x**3+3*x*x)*p2+(x**3-x*x)*m2
def corners_at(t):
    n=min(max(t*FPS,0),P_[-1]); i=min(bisect.bisect_right(P_,n)-1,len(P_)-2); q=[max(i-1,0),i,i+1,min(i+2,len(P_)-1)]; J=[load_json(P_[k]) for k in q]; x=(n-P_[i])/(P_[i+1]-P_[i]); h=[P_[b]-P_[a] for a,b in zip(q,q[1:])]
    f=lambda k:spline(*[np.float64(j[k]) for j in J],*h,x); return dict(c=f('c').tolist(),z=f('z').tolist(),k=float(f('k')),zf=float(f('zf')))
_js={}
def load_json(n):
    if n not in _js: I=json.load(open(f"{G['pl']}/p{n:05d}.json")); r=G['h']*9//16/I['w']; I['c']=[[a*r,b*r] for a,b in I['c']]; I['k']*=r; _js[n]=I
    return _js[n]
PATH=np.load(os.path.dirname(os.path.abspath(__file__))+'/path.npy')   # where the phone, the mushaf and the chair stand in the picture (1080 wide) at each frame
def held(f,a,b):   # moving light is not movement: nothing in the room can travel further than the camera makes it
    d=PATH[min(b,len(PATH)-1),:3]-PATH[a,:3]; lim=(1.35*np.hypot(d[:,0],d[:,1]).max()+1.5)*G['h']/1920; m=np.hypot(f[...,0],f[...,1]); return f*np.where(m>lim,np.clip(1-(m-lim)/(lim+1),0,1),1)[...,None].astype(np.float32)
def plate(n):
    i=min(bisect.bisect_right(P_,n)-1,len(P_)-2); a,b=P_[i],P_[i+1]
    if n==a: return load(a)[0]
    if n==b: return load(b)[0]
    x=(n-a)/(b-a); p,q=load(a)[0],load(b)[0]
    if ('f',a) not in _pl: _pl['f',a]=tuple(held(f,a,b) for f in(flow(p,q),flow(q,p)))
    ab,ba=_pl['f',a]; h,w=p.shape[:2]; X,Y=np.meshgrid(np.arange(w,dtype=np.float32),np.arange(h,dtype=np.float32)); R=lambda m,f,k:cv2.remap(m,X-k*f[...,0],Y-k*f[...,1],cv2.INTER_CUBIC,borderMode=cv2.BORDER_REPLICATE)
    return cv2.addWeighted(R(p,ab,x),1-x,R(q,ba,1-x),x,0)
def swipe(a,b,top,bot,x):   # the page turns to the right, the next one follows it in from the left, as the app does it
    if x<=0: return a
    if x>=1: return b
    o=cv2.addWeighted(a,1-x,b,x,0); w=a.shape[1]; j=np.hstack([b[top:bot],a[top:bot]]); o[top:bot]=cv2.warpAffine(j,np.float32([[1,0,-(1-x)*w],[0,1,0]]),(w,bot-top),flags=cv2.INTER_LINEAR); return o
_sq={}
def sq_fit(a,b):   # the page of b is that of a drawn shorter: how much, and from which line
    f=lambda i:cv2.GaussianBlur(255-cv2.cvtColor(i,cv2.COLOR_BGR2GRAY).astype(np.float32)[:,150:930].mean(1).reshape(-1,1),(1,9),0).ravel(); p,q=f(a),f(b); best=(1e9,1,330)
    for y0 in range(300,420,6):
        for k in np.arange(.86,1.0,.004):
            y=np.arange(y0+20,1900); e=np.abs(np.interp(y0+(y-y0)/k,np.arange(len(p)),p)-q[y]).mean()
            if e<best[0]: best=(e,k,y0)
    e,k,y0=best
    for dy in range(-6,7):
        for dk in np.arange(-.004,.0041,.0005):
            y=np.arange(y0+20,1900); r=np.abs(np.interp(y0+dy+(y-y0-dy)/(k+dk),np.arange(len(p)),p)-q[y]).mean()
            if r<best[0]: best=(r,k+dk,y0+dy)
    return best
def squeeze(a,b,x,key):   # a to b with the lines kept on each other
    if key not in _sq:
        u,v=sq_fit(a,b),sq_fit(b,a); _sq[key]=(u,False) if u[0]<=v[0] else (v,True)
    (e,k,y0),back=_sq[key]; big,small=(b,a) if back else (a,b); z=1-x if back else x; s=1+(k-1)*z; H=a.shape[0]; Y=np.arange(H,dtype=np.float32); bot=2170   # z: how far the page is drawn in
    def w(im,f):  # im's page drawn at f of its size
        end=y0+(bot-y0)*f; m=np.where(Y<=y0,Y,y0+(Y-y0)/f).astype(np.float32); X=np.tile(np.arange(a.shape[1],dtype=np.float32),(H,1)); return cv2.remap(im,X,np.tile(np.minimum(m,H-1)[:,None],(1,a.shape[1])),cv2.INTER_LINEAR)
    big=big.copy(); under=big.copy(); under[int(y0+(2150-y0)*k)-14:2168]=(224,239,245)
    page=cv2.addWeighted(w(big,s),1-z,w(small,s/k),z,0); rest=cv2.addWeighted(under,1-z,small,z,0); edge=int(y0+(2150-y0)*s)   # under the page: the note and the buttons, which only fade
    lim=max(edge,1); g=np.clip((lim-Y)/8,0,1)[:,None,None].astype(np.float32); return (page*g+rest*(1-g)+.5).astype(np.uint8)
def look(m,since):
    if m[0]=='glide': _,k,t0,t1,top,bot,wait,d=m; return tall.at(k,t0,t1,top,bot,smooth((since-wait)/d)*tall.tall(k,t0,t1,top,bot)[2])
    if m[0]=='swipe': _,k,ta,tb,top,bot,wait,d=m; return swipe(edit2.moment(k,ta,0),edit2.moment(k,tb,0),top,bot,smooth((since-wait)/d))
    k,t=m[0],m[1]; r=m[2] if len(m)>2 else 0; t=t+max(0,since)*r; t=min(t,m[3]) if len(m)>3 else t; return edit2.moment(k,t,r)
UP=64; CUT=.9635; GAIN=.92   # the page moves up into the empty status strip, so that the stand's lip hides nothing of it
def screen(t): a=screen_(t); return np.vstack([a[UP:],np.repeat(a[-1:],UP,0)])
def screen_(t):
    i=max(j for j,s in enumerate(TL.SCREEN) if s[0]<=t+1e-6); t0,m,c=TL.SCREEN[i]; a=look(m,t-t0)
    if c=='page':   # one page gives way to another through the app's own paper
        d=.62; x=(t-t0)/d
        if x>=1: return a
        s0,m0,_=TL.SCREEN[i-1]; o=look(m0,t-s0) if x<.5 else a; paper=np.full_like(o,(224,239,245)); return cv2.addWeighted(paper,1-smooth(abs(2*x-1)),o,smooth(abs(2*x-1)),0)
    if isinstance(c,tuple):
        if t-t0>=c[1]: return a
        s0,m0,_=TL.SCREEN[i-1]; return squeeze(look(m0,t-s0),a,smooth((t-t0)/c[1]),(m0[0],m0[1],m[1]))
    if not c or t-t0>=c: return a
    s0,m0,_=TL.SCREEN[i-1]; x=smooth((t-t0)/c); return cv2.addWeighted(a,x,look(m0,t-s0),1-x,0)
def note(o,t,C):
    """the app's own note, brought a little forward so that it can be read"""
    for t0,t1,m,(x0,y0,x1,y1) in TL.NOTES:
        g=min(smooth((t-t0)/.6),smooth((t1-t)/.5))
        if t<=t0 or t>=t1: continue
        c=edit2.moment(m[0],m[1],0)[y0:y1,x0:x1]; h,w=c.shape[:2]; k=o.shape[1]/1080; H=cv2.getPerspectiveTransform(np.float32([[0,0],[1080,0],[1080,2400],[0,2400]]),np.float32(C)); q=cv2.perspectiveTransform(np.float32([[[x0,y0-UP],[x1,y0-UP],[x1,y1-UP],[x0,y1-UP]]]),H)[0]
        W=960*k; hh=W*h/w; cx,cy=540*k,1484*k; e=np.float32([[cx-W/2,cy-hh/2],[cx+W/2,cy-hh/2],[cx+W/2,cy+hh/2],[cx-W/2,cy+hh/2]]); d=q+(e-q)*g
        m1=np.zeros((h,w),np.uint8); r=34; cv2.rectangle(m1,(r,0),(w-r-1,h-1),255,-1); cv2.rectangle(m1,(0,r),(w-1,h-r-1),255,-1); [cv2.circle(m1,p,r,255,-1,cv2.LINE_AA) for p in((r,r),(w-r-1,r),(r,h-r-1),(w-r-1,h-r-1))]
        S=2; M=cv2.getPerspectiveTransform(np.float32([[0,0],[w,0],[w,h],[0,h]]),d*S); z=(o.shape[1]*S,o.shape[0]*S); im=cv2.resize(cv2.warpPerspective(c,M,z,flags=cv2.INTER_CUBIC),None,fx=1/S,fy=1/S,interpolation=cv2.INTER_AREA).astype(np.float32); al=cv2.resize(cv2.warpPerspective(m1,M,z),None,fx=1/S,fy=1/S,interpolation=cv2.INTER_AREA).astype(np.float32)[...,None]/255
        sh=cv2.GaussianBlur(np.roll(al[...,0],int(10*k),0),(0,0),22*k)[...,None]*.42*g; o[:]=o*(1-sh*(1-al)); al=al*min(1,g*5); o[:]=o*(1-al)+im*al
def frame(n):
    t=n/FPS; off=getattr(TL,'OFF',1e9); GAIN=globals()['GAIN']*(1-smooth((t-off)/.45)); H=G['h']; W=H*9//16; P=plate(n); C=corners_at(t); scr=screen(t); c0,c1=[np.float32(corners_at(t+d)['c']) for d in(-.5/FPS,.5/FPS)]; v=float(np.abs(c1-c0).max())
    if min(p[0] for p in C['c'])>W or max(p[0] for p in C['c'])<0 or GAIN<.003: o=P.astype(np.float32)
    elif v>1.6:   # the shutter: the screen smears with the phone it is on
        K=min(6,int(np.ceil(v/1.6))); acc=0
        for j in range(K): acc=acc+comp.put(P,scr,corners_at(t+((j+.5)/K-.5)/FPS),GAIN,glow=.05,cut=CUT).astype(np.float32)
        o=acc/K
    else: o=comp.put(P,scr,C,GAIN,glow=.05,cut=CUT).astype(np.float32)
    note(o,t,C['c']); o=film.grade(o,n//2)
    for t0,t1,s,kind,y in TL.CAPS:
        if t0<=t<=t1:
            al=min(smooth((t-t0)/.45),smooth((t1-t)/.4)); im,sh=words(kind,s,W); k=H/1920
            if sh: film.shade(o,y*k,(135 if kind=='tag' or chr(10) not in s else 175)*k,sh*al)
            lay(o,im,y*k,al)
    if t>=getattr(TL,'CARD',1e9): film.card(o,t-TL.CARD,W)
    f=min(1,(TL.T-t)/.6); cv2.imwrite(f"{G['o']}/f{n:05d}.jpg",(o*f).clip(0,255).astype(np.uint8),[1,97]); return n
def run(L): return len([frame(n) for n in L])
if __name__=='__main__':
    G.update(o=sys.argv[1],h=int(sys.argv[2]),pl=sys.argv[3],near=False); os.makedirs(G['o'],exist_ok=True); w=sys.argv[4] if len(sys.argv)>4 else '0/1'; N=TL.N
    L=[n for n in range(N) if n*int(w.split('/')[1])//N==int(w.split('/')[0])] if '/' in w else [int(v) for v in w.split(',')]
    B=[L[i:i+24] for i in range(0,len(L),24)] if len(L)>60 else [L[i::4] for i in range(4)]
    with get_context('fork').Pool(4) as p: print(sum(p.imap_unordered(run,B)))
