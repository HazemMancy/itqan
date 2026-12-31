"""Puts the film together: plates (one in four, the rest made between them), the app's screen, the words. film.py OUTDIR HEIGHT [PLATES] [mid|i/k|FRAMES,...]"""
import sys,os,json,cv2,numpy as np; from multiprocessing import Pool
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from multiprocessing import get_context; Pool=get_context("fork").Pool; import comp,edit2; from plan import SHOTS,T; from PIL import Image,ImageDraw,ImageFont,ImageFilter
cv2.setNumThreads(1); FN=os.environ.get('FONTS','/home/claude/itqan/app/src/main/res/font')+'/plex_arabic_%s.ttf'; HERE=os.path.dirname(os.path.abspath(__file__)); G={}
def font(w,s): return ImageFont.truetype(FN%w,int(round(s)),layout_engine=ImageFont.Layout.RAQM)
def txt(d,xy,t,f,fill,anchor='mm'): d.text(xy,t,font=f,fill=fill,direction='rtl',language='ar',anchor=anchor)
_cap={}
def words(kind,t,W):
    """(picture with alpha, how dark the soft shade behind is)"""
    if (kind,t,W) in _cap: return _cap[kind,t,W]
    k=W/1080
    if kind in('say','tag'):
        L=t.split('\n'); size=(66 if kind=='say' else 92)*k; f=font('semibold',size); H=int(size*(1.5*len(L)+3)); im=Image.new('RGBA',(W,H),(0,0,0,0)); d=ImageDraw.Draw(im); y0=H/2-(len(L)-1)*size*.75
        sh=Image.new('L',(W,H),0); ds=ImageDraw.Draw(sh)
        for i,l in enumerate(L): txt(d,(W/2,y0+i*size*1.5),l,f,(255,250,238,255) if kind=='say' else (236,203,122,255)); txt(ds,(W/2,y0+i*size*1.5+2*k),l,f,255)
        a=sh.filter(ImageFilter.GaussianBlur(size*.10)).point(lambda v:min(200,int(v*1.3))); b=sh.filter(ImageFilter.GaussianBlur(size*.5)).point(lambda v:min(185,int(v*2.2))); o=Image.new('RGBA',im.size,(10,8,5,0)); o.putalpha(Image.fromarray(np.maximum(np.asarray(a),np.asarray(b)))); im=Image.alpha_composite(o,im); shade=.5
    else:
        a,b=t.split('|'); calm=kind=='calm'; f,g=font('semibold',(48 if calm else 46)*k),font('medium' if calm else 'regular',(40 if calm else 29)*k); w=int(max(f.getlength(a,direction='rtl',language='ar')+92*k,g.getlength(b,direction='rtl',language='ar'))+92*k); h=int((104 if calm and not b else 162 if calm else 150)*k); H=h+int(60*k); im=Image.new('RGBA',(W,H),(0,0,0,0)); x=(W-w)//2; y=30*k
        s=Image.new('RGBA',im.size,(0,0,0,0)); ImageDraw.Draw(s).rounded_rectangle((x,y+6*k,x+w,y+h+6*k),36*k,fill=(0,0,0,120)); im=Image.alpha_composite(im,s.filter(ImageFilter.GaussianBlur(12*k))); d=ImageDraw.Draw(im); c={'bad':(150,38,34),'good':(24,84,60),'calm':(34,40,36)}[kind]
        d.rounded_rectangle((x,y,x+w,y+h),36*k,fill=c+(246,)); tw=f.getlength(a,direction='rtl',language='ar'); cx=W/2-(26*k if kind!='calm' else 0); txt(d,(cx,y+54*k),a,f,(255,250,240,255)); txt(d,(W/2,y+112*k),b,g,(255,240,225,225)); r=17*k; ix=cx+tw/2+42*k; iy=y+54*k; lw=max(2,int(6*k))
        if kind=='bad': d.line((ix-r*.7,iy-r*.7,ix+r*.7,iy+r*.7),fill=(255,250,240,255),width=lw); d.line((ix-r*.7,iy+r*.7,ix+r*.7,iy-r*.7),fill=(255,250,240,255),width=lw)
        elif kind=='good': d.line((ix-r,iy,ix-r*.25,iy+r*.75,ix+r,iy-r*.75),fill=(255,250,240,255),width=lw,joint='curve')
        shade=0
    _cap[kind,t,W]=(np.asarray(im).astype(np.float32),shade); return _cap[kind,t,W]
def lay(o,im,cy,al,dy=0):
    h,w=im.shape[:2]; H=o.shape[0]; y=int(cy-h/2+dy); a0,b0=max(0,y),min(H,y+h); m=im[a0-y:b0-y]; r=o[a0:b0]; a=m[...,3:]/255*al; r[:]=r*(1-a)+m[...,2::-1]*a
def shade(o,cy,half,al):  # a soft dark band, so that the words read over the window and the sunlit desk
    H=o.shape[0]; y=np.arange(H,dtype=np.float32); d=(y-cy) if cy<H*.5 else (cy-y); d=np.clip(d+half*.25,0,None); g=np.exp(-(d/(half*.95))**2.4)[:,None,None]*al; o*=1-g
def grade(f,n):
    h,w=f.shape[:2]; Y,X=np.mgrid[-1:1:h*1j,-1:1:w*1j].astype(np.float32); v=1-.16*np.clip((X*X*.6+Y*Y*.7)-.35,0,1)[...,None]
    g=np.random.default_rng(n).normal(0,1,(h//2+1,w//2+1,1)).astype(np.float32); g=cv2.resize(g,(w,h),interpolation=cv2.INTER_LINEAR)[...,None]; l=f.mean(2,keepdims=True)/255; return f*v+g*2.0*(1-l)**1.5
def flow(a,b,s=.5):
    g=lambda x:cv2.cvtColor(cv2.resize(x,None,fx=s,fy=s,interpolation=cv2.INTER_AREA),cv2.COLOR_BGR2GRAY); d=cv2.DISOpticalFlow_create(cv2.DISOPTICAL_FLOW_PRESET_MEDIUM); f=cv2.GaussianBlur(d.calc(g(a),g(b),None),(0,0),2); return cv2.resize(f,(a.shape[1],a.shape[0]))/s
_pl={}
def load(n):
    if n not in _pl:
        if len(_pl)>3: _pl.clear()
        _pl[n]=(cv2.imread(f"{G['pl']}/p{n:05d}."+('png' if os.path.exists(f"{G['pl']}/p{n:05d}.png") else 'webp')),json.load(open(f"{G['pl']}/p{n:05d}.json")))
    return _pl[n]
def plate(s,n):
    n+=round(s['pt']*24)-round(s['t']*24); a=round(s['pt']*24); b=round((s['pt']+s['d0'])*24)-1; n=min(n,b); i=min(a+(n-a)//4*4,b); j=min(i+4,b)
    if n==b or n==i: return load(n)
    (p,I),(q,J)=load(i),load(j); x=(n-i)/(j-i)
    if p.shape!=q.shape: q=cv2.resize(q,p.shape[1::-1])
    if ('f',i) not in _pl: _pl['f',i]=(flow(p,q),flow(q,p))
    ab,ba=_pl['f',i]; h,w=p.shape[:2]; X,Y=np.meshgrid(np.arange(w,dtype=np.float32),np.arange(h,dtype=np.float32)); R=lambda m,f,k:cv2.remap(m,X-k*f[...,0],Y-k*f[...,1],cv2.INTER_CUBIC,borderMode=cv2.BORDER_REPLICATE)
    M=lambda u,v:[M(c,d) for c,d in zip(u,v)] if isinstance(u,list) else u+(v-u)*x
    return cv2.addWeighted(R(p,ab,x),1-x,R(q,ba,1-x),x,0),{k:M(I[k],J[k]) for k in I}
ease=lambda x:(lambda v:v*v*(3-2*v))(min(1,max(0,x)))
def card(o,x,W):
    H=o.shape[0]; k=W/1080; b=ease(x/1.1); d=cv2.GaussianBlur(o,(0,0),1+16*k*b) if b>.02 else o; tone=np.float32([26,44,16])*(.55+.75*np.exp(-((np.arange(H,dtype=np.float32)/H-.5)/.42)**2))[:,None,None]; o[:]=d*(1-.78*b)+tone*b
    ic=G.setdefault('icon',{})
    if W not in ic:
        im=Image.new('RGBA',(W,H),(0,0,0,0)); d=ImageDraw.Draw(im); q=Image.open(HERE+'/icon.png').convert('RGBA').resize((int(250*k),)*2,Image.LANCZOS); im.alpha_composite(q,(int(W/2-125*k),int(480*k))); L=[im]
        for t,w,sz,y,c in(('إتقان','semibold',150,860,(255,250,238)),('مجاني، ومن غير إعلانات','medium',56,1030,(236,203,122)),('بيراجع معاك، والكلمة الأخيرة لشيخك','regular',44,1130,(240,232,214)),('تصميم وتطوير: Hazem ElMancy','regular',38,1290,(240,232,214)),('github.com/HazemMancy/itqan','medium',38,1360,(236,203,122))):
            m=Image.new('RGBA',(W,H),(0,0,0,0)); D=ImageDraw.Draw(m); f=font(w,sz*k); (D.text((W/2,y*k),t,font=f,fill=c+(255,),anchor='mm') if t.isascii() else txt(D,(W/2,y*k),t,f,c+(255,))); L.append(m)
        ic[W]=[np.asarray(m).astype(np.float32) for m in L]
    for i,(m,t0) in enumerate(zip(ic[W],(.35,.55,1.5,2.4,3.2,3.4))):
        a=ease((x-t0)/.6)
        if a>0: lay(o,m,H/2,a,14*k*(1-a))
def frame(n):
    s=next(z for z in SHOTS if round(z['t']*24)<=n<round((z['t']+z['d'])*24)); H=G['h']; W=H*9//16; x=n/24-s['t']
    if G['near']: P,I=load(n)
    else: P,I=plate(s,n)
    I=json.loads(json.dumps(I)); r=W/I['w']; P=cv2.resize(P,(W,H),interpolation=cv2.INTER_LANCZOS4) if P.shape[1]!=W else P.copy()
    if s.get('nophone'): o=P.astype(np.float32)
    else:
        I['c']=[[a*r,b*r] for a,b in I['c']]; I['k']*=r; g=.74 if 'off' not in s else .74*(1-ease((x-s['off'])/.35)); o=comp.put(P,edit2.screen(s,x),I,g,glow=.05).astype(np.float32) if g>.003 else P.astype(np.float32)
    o=grade(o,n)
    if s.get('card'): card(o,x,W)
    for t0,t1,t,kind,y in s.get('caps',[]):
        if t0<=x<=t1:
            al=min(ease((x-t0)/.3),ease((t1-x)/.25)); im,sh=words(kind,t,W); k=H/1920
            if sh: shade(o,y*k,(135 if kind=='tag' or chr(10) not in t else 175)*k,sh*al)
            lay(o,im,y*k,al)
    f=min(1,(T-n/24)/.8); cv2.imwrite(f"{G['o']}/f{n:05d}.jpg",(o*f).clip(0,255).astype(np.uint8),[1,97]); return n
def run(L):
    for n in L: frame(n)
    return len(L)
if __name__=='__main__':
    G.update(o=sys.argv[1],h=int(sys.argv[2]),pl=sys.argv[3] if len(sys.argv)>3 else '/tmp/w/pl2',near=False); os.makedirs(G['o'],exist_ok=True); w=sys.argv[4] if len(sys.argv)>4 else '0/1'; N=round(T*24)
    if w=='mid': G['near']=True; L=sorted(int(f[1:6]) for f in os.listdir(G['pl']) if f.endswith('.json'))
    elif '/' in w: i,k=map(int,w.split('/')); L=[n for n in range(N) if n*k//N==i]
    else: L=[int(v) for v in w.split(',')]
    B=[L[i:i+24] for i in range(0,len(L),24)] if len(L)>60 else [L[i::4] for i in range(4)]
    with Pool(4) as p: print(sum(p.imap_unordered(run,B)))
