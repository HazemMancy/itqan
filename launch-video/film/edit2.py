"""Which moment of the app's own recordings shows at each frame, and the words on the picture."""
import cv2,json,os,numpy as np
from plan import SHOTS,TK,T
LV=os.environ.get('LV','/home/claude/lv/'); V={k:LV+k+'/take.mp4' for k in TK}
for k,p in dict(pages='s-mushaf/pages',lset='s-mushaf2/lset',find='s-find/find',hadith='s-hadith/hadith',sharh='s-hadith/sharh',nine='s-hadith2/nine',tabs='s-hadith2/tabs',count='s-pray/count',sounds='s-pray/sounds',qibla='s-pray/qibla',adhkar='s-adhkar/adhkar',tasbih='s-adhkar/tasbih',home='s-home2/home',wird='s-home2/wird',awrad='s-home/awrad',backup='s-home/backup',widget='s-widget2/widget',home0='s-home/home').items(): V[k]=LV+p+'.mp4'
_v={}
def rec(k):
    assert os.path.exists(V[k]),V[k]
    if k not in _v:
        v=cv2.VideoCapture(V[k]); X=[]
        while v.grab(): X.append(v.get(cv2.CAP_PROP_POS_MSEC)/1000)
        _v[k]=dict(v=v,T=np.array(X),f={},n=-1)
    return _v[k]
def clean(im):  # the emulator's own status bar (not the app's) is left empty, in the colour under it
    if im.shape[0]!=2400: im=cv2.resize(im,(1080,2400),interpolation=cv2.INTER_AREA)
    im=im.copy(); im[:128]=im[140,16]; return im
def pic(k,i):
    c=rec(k)
    if i not in c['f']:
        if len(c['f'])>10: c['f'].clear()
        if c['n']!=i: c['v'].set(cv2.CAP_PROP_POS_FRAMES,i)
        ok,f=c['v'].read(); c['n']=i+1; c['f'][i]=clean(f)
    return c['f'][i]
def moment(k,t,rate):  # one frame, softly crossing from the one before: the emulator draws in small jumps
    X=rec(k)['T']; i=max(0,int(np.searchsorted(X,t+1e-6))-1); a=pic(k,i); q=(t-X[i])/(.12*max(rate,1)/3 if rate else .12)
    if i==0 or q>=1: return a
    b=pic(k,i-1); return a if np.abs(cv2.resize(a,(54,120)).astype(int)-cv2.resize(b,(54,120))).mean()>4 else cv2.addWeighted(a,q,b,1-q,0)
KEEP=json.load(open(os.path.dirname(os.path.abspath(__file__))+'/keep.json')) if os.path.exists(os.path.dirname(os.path.abspath(__file__))+'/keep.json') else {}
def start(k,v):
    if v=='note': return TK[k]['note'][1]-.45
    if isinstance(v,tuple): return TK[k][v[0]][0]+3*v[1]
    return v
def screen(s,x):
    """the phone's screen at x seconds into shot s"""
    q=[c for c in s.get('scr',[]) if c[0]<=x+1e-6][-1]; k=q[1]; t=start(k,q[2])+(x-q[0])*q[3]; t=min(t,TK[k]['note'][1]-.45) if s['name'].endswith('_a') else t; return moment(k,min(t,rec(k)['T'][-1]),q[3])
