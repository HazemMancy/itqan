"""Lays the app's own screen over a rendered frame: the plate has a phone with dark glass, this adds the light of the screen,
in perspective, with the lens' own blur by depth. put(plate, screen, info, gain)"""
import numpy as np, cv2
def lens(cam,w,h):  # blur in pixels at depth z = k*|1/zf-1/z|
    f=cam.data.lens/1000; zf=cam.data.dof.focus_distance; return dict(k=f*f/cam.data.dof.aperture_fstop*zf/(zf-f)/(cam.data.sensor_height/1000)*h,zf=zf)
def put(plate,screen,I,gain=1.0,warm=(.95,.985,1),glow=.10,bright=1.0,cut=1.0):
    h,w=plate.shape[:2]; S=2; c=np.float32(I['c']); sh,sw=screen.shape[:2]
    # shrink first where the screen is seen small, so that thin letters don't shimmer
    wide=max(np.linalg.norm(c[1]-c[0]),np.linalg.norm(c[2]-c[3]))*S; r=min(1,wide*1.15/sw); s=cv2.resize(screen,(round(sw*r),round(sh*r)),interpolation=cv2.INTER_AREA) if r<1 else screen
    sh,sw=s.shape[:2]; m=np.zeros((sh,sw),np.float32); q=round(sw*.085); cv2.rectangle(m,(q,0),(sw-q-1,sh-1),1,-1); cv2.rectangle(m,(0,q),(sw-1,sh-q-1),1,-1)
    for x in(q,sw-q-1):
        for y in(q,sh-q-1): cv2.circle(m,(x,y),q,1,-1,cv2.LINE_AA)
    if cut<1: m[int(sh*cut):]=0; m[int(sh*cut)-1]*=.5   # what stands in front of the glass below this line
    lin=(s.astype(np.float32)/255)**2.2*np.float32(warm)*bright; a=np.dstack([lin*m[...,None],m])
    M=cv2.getPerspectiveTransform(np.float32([[0,0],[sw,0],[sw,sh],[0,sh]]),c*S); o=cv2.warpPerspective(a,M,(w*S,h*S),flags=cv2.INTER_CUBIC if r==1 else cv2.INTER_LINEAR); o=cv2.resize(o,(w,h),interpolation=cv2.INTER_AREA).clip(0,None)
    # blur by depth: 1/z is a plane in the picture
    A=np.c_[c,np.ones(4)]; p=np.linalg.lstsq(A,1/np.float64(I['z']),rcond=None)[0]; Y,X=np.mgrid[0:h,0:w].astype(np.float32); d=(I['k']*np.abs(1/I['zf']-(p[0]*X+p[1]*Y+p[2]))).astype(np.float32); d=np.where(cv2.dilate(o[...,3],np.ones((3,3)))>0,d,0) if d.max()>400 else d
    L=[0,1.5,3,6,12,24,48]; B=[o]+[blur(o,x) for x in L[1:] ] if d[o[...,3]>.5].size and d[o[...,3]>.5].max()>.8 else None
    if B:
        i=np.interp(d,L,range(len(L))); out=np.zeros_like(o)
        for n,b in enumerate(B): out+=b*np.clip(1-np.abs(i-n),0,1)[...,None]
        o=out
    P=(plate.astype(np.float32)/255)**2.2; g=cv2.resize(cv2.GaussianBlur(cv2.resize(o[...,:3],(w//4,h//4),interpolation=cv2.INTER_AREA),(0,0),w/4*.035),(w,h))*glow
    y=P+o[...,:3]*gain+g*gain*(1-o[...,3:]*.7); return (y.clip(0,1)**(1/2.2)*255+.5).astype(np.uint8)
def blur(a,d):
    r=max(1,int(np.ceil(d/2))); k=np.zeros((2*r+1,2*r+1),np.float32); yy,xx=np.mgrid[-r:r+1,-r:r+1]; k=np.clip(d/2+.5-np.hypot(xx,yy),0,1).astype(np.float32); return cv2.filter2D(a,-1,k/k.sum(),borderType=cv2.BORDER_REPLICATE)
