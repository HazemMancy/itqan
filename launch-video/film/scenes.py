"""The whole film's camera work: one room through one day. scenes.py OUT HEIGHT SAMPLES first|last|name...: renders the shot plan's frames.
Each shot is one slow move; the phone's screen is dark glass here and the app's own recording is laid over it later (comp.py)."""
import sys,os,json,time; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from set import *
FPS=24; EVERY=4  # one frame in four is rendered; the ones between are made from their two neighbours (slow moves)
PH=((.108,-.015,0),R(-16))
def leaf(name,tex,side,w=.104,h=.168,n=40):
    """one page of the open mushaf: a gentle curve from the spine; the picture is a page as the app draws it"""
    V=[];F=[];U=[]
    for i in range(n+1):
        u=i/n; z=.011*math.sin(math.pi*min(1,u*1.0)**.55)*(1-.35*u)+.0145*(1-u*.12)
        for j in(0,1): V.append((side*(.0012+u*w),(j-.5)*h,z)); U.append(((u if side>0 else 1-u),j))
    for i in range(n): a=2*i; F.append((a,a+2,a+3,a+1) if side>0 else (a,a+1,a+3,a+2))
    me=bpy.data.meshes.new(name); me.from_pydata(V,[],F); uv=me.uv_layers.new(); [setattr(p,'use_smooth',True) for p in me.polygons]
    for l in me.loops: uv.data[l.index].uv=U[l.vertex_index]
    m=N(name); m.set(Roughness=.62); im=m.n('TexImage'); im.image=bpy.data.images.load(tex); im.interpolation='Cubic'; m.l(im.outputs[0],m.b.inputs['Base Color']); me.materials.append(m.m); return link(bpy.data.objects.new(name,me))
def open_mushaf(right,left,mt,gold):
    """the mushaf open on its wooden stand (rehal): two boards that cross"""
    r=empty('open'); A=R(27); zp=.062
    L=N('leatherO'); L.set(Base_Color=lin('123B2C'),Roughness=.48); P=N('pagesO'); P.set(Roughness=.8); wv=P.n('TexWave',Scale=330,Distortion=.5,Detail=2,bands_direction='Z'); P.l(P.coord(),wv.inputs['Vector']); P.l(P.ramp(wv.outputs[1],[(0,lin('B9A67F')),(1,lin('EBDDBE'))]),P.b.inputs['Base Color'])
    for s,t in((1,right),(-1,left)):
        e=empty('half',(0,0,zp),(0,-s*A,0)); par(e,r)
        o=par(box('board',(.238,.15,.007),(s*.003,0,-.0045),mt,.002),e); par(box('cov',(.112,.182,.003),(s*.057,0,.0012),L.m,.0012),e)
        par(box('blk',(.1035,.168,.0105),(s*.0532,0,.0082),P.m,.0012),e); par(leaf('pg'+str(s),t,s),e)
    return r
def books(gold):
    r=empty('books'); z=0
    for k,(t,c,a,w,h) in enumerate(((.036,'5A1F1A',4,.165,.235),(.03,'1E3A4A',-5,.16,.23),(.04,'3B2A17',2,.155,.225),(.026,'123B2C',9,.145,.21))): par(cube_book(t,c,R(a),(0,0,z),w,h,gold,k==3),r); z+=t+.0004
    return r
def minaret(col='1B1420'):
    """a mosque far outside the window: a dome and a minaret, only a shape"""
    m=flat('far',lin(col),1); r=empty('far',(0,0,0)); m.node_tree.nodes['Principled BSDF'].inputs['Emission Color'].default_value=lin(col); m.node_tree.nodes['Principled BSDF'].inputs['Emission Strength'].default_value=1; r['m']=m.name
    par(lathe('min',[(.13,-2),(.13,.7),(.2,.76),(.2,.8),(.13,.82),(.1,.83),(.1,1.35),(.16,1.4),(.16,1.44),(.09,1.46),(.06,1.47),(.06,1.62),(.085,1.68),(.07,1.76),(.012,1.84),(.012,1.98)],m,24),r)
    d=par(lathe('dome',[(.56,-2),(.56,.42),(.53,.44),(.56,.6),(.5,.8),(.35,.98),(.16,1.1),(.02,1.17),(.012,1.2),(.012,1.36)],m,48),r); d.location.x=-.95
    par(box('hall',(3.4,.3,2.2),(-1.0,.2,-.82),m,0),r)
    for o in r.children: o.visible_shadow=False; o.visible_diffuse=False
    return r
PAGES=[os.path.dirname(os.path.abspath(__file__))+'/pgr.png',os.path.dirname(os.path.abspath(__file__))+'/pgl.png']
def build():
    S=room(); d=bpy.data.objects['desk']; bpy.data.objects.remove(d); bpy.data.objects.remove(bpy.data.objects['apron']); box('desk',(1.7,1.75,.042),(0,-.365,-.021),S['walnut'],.006,seg=5)  # deep enough that its near edge never shows
    S['open']=open_mushaf(PAGES[0],PAGES[1],S['walnut'],None); S['books']=books(brass('gilt2','D8B15C',.22,.42)); S['far']=minaret(); return S
HOME=dict(mushaf=((-.13,.05,0),-6),beads=((-.06,-.13,0),0),cup=((.31,.08,0),40),chair=((-.02,.86,0),-3),lamp=((.42,.32,0),18),open=((-.12,.06,0),0),books=((.36,.2,0),12),far=((.12,4.2,.1),0))
def env(S,look,show='mushaf beads cup lamp',**put):
    for k,(l,a) in {**HOME,**put}.items():
        o=S[k]; o.location=l; o.rotation_euler=(0,0,R(a)); hide=k!='chair' and k not in show.split()
        for q in [o]+list(o.children_recursive): q.hide_render=hide
    if isinstance(look,str): light_room(S,look)
    if 'far' in show: m=bpy.data.materials[S['far']['m']]; c=lin({'maghrib':'3A2233','night':'060A14'}.get(look if isinstance(look,str) else look[0],'5C6B86')); m.node_tree.nodes['Principled BSDF'].inputs['Emission Color'].default_value=c; m.node_tree.nodes['Principled BSDF'].inputs['Base Color'].default_value=(0,0,0,1)
def cam_at(S,az,el,fill,u=.5,v=.5,lens=55,on=(.5,.5)):
    """a camera around the phone: turned az, raised el degrees from the screen's own facing; the screen fills `fill` of the height, with its point `on` at (u,v) of the picture"""
    M=S['phone'].matrix_world; c=on_screen(S,*on); n=(M.to_3x3()@Vector((0,0,1))).normalized(); q=Matrix.Rotation(R(az),3,'Z')@n; side=q.cross(Vector((0,0,1))).normalized(); q=(Matrix.Rotation(R(el),3,-side)@q) if el else q
    D=SH*lens/(36*fill); H=SH/fill; W=H*9/16; f=-q; rt=f.cross(Vector((0,0,1))).normalized(); up=rt.cross(f); o=rt*(-(u-.5)*W)+up*((v-.5)*H); return c+q*D+o,c+o,lens
def ease(x,k=.18):
    x=min(1,max(0,x)); v=1/(1-k); return v*x*x/(2*k) if x<k else (v*(x-k/2) if x<1-k else 1-v*(1-x)**2/(2*k))
def shoot(S,cam,a,b,x,Wd,H):
    e=ease(x); p,q=[(cam_at(S,**{k:v for k,v in s.items() if k not in('f','focus')}) if 'fill' in s else (Vector(s['cam']),Vector(s['aim']),s['lens'])) for s in(a,b)]
    mix=lambda i,j:i+(j-i)*e; fo=[on_screen(S,*s.get('focus',(.5,.5))) if len(s.get('focus',(.5,.5)))==2 else Vector(s['focus']) for s in(a,b)]
    aim(cam,mix(p[0],q[0]),mix(p[1],q[1]),mix(p[2],q[2]),mix(*fo),mix(a['f'],b['f'])); bpy.context.view_layer.update()
def blend(la,lb,x):
    """a look between two looks"""
    A,B=LOOK[la],LOOK[lb]; h=lambda c:lin(c)[:3]
    def m(p,q): return tuple(m(i,j) for i,j in zip(p,q)) if isinstance(p,tuple) else p+(q-p)*x
    from_lin=lambda c:''.join('%02X'%round(255*(v*12.92 if v<=.0031308 else 1.055*v**(1/2.4)-.055)) for v in c)
    LOOK['now']=(from_lin(m(h(A[0]),h(B[0]))),from_lin(m(h(A[1]),h(B[1]))),*[m(p,q) for p,q in zip(A[2:],B[2:])]); return 'now'
LOOK['light']=('E8B98A','6E8FBC',1.15,(0,(1,.8,.6),10,-20),(34,(.72,.78,1)),1.6,.05)
LOOK['sunrise']=('FFD9A0','9DB6D8',2.4,(7,(1,.74,.46),17,-20),(48,(1,.9,.8)),0,.08)
if __name__=='__main__':
    from plan import SHOTS,frames
    out,h,sm=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]); os.makedirs(out,exist_ok=True); part=sys.argv[4]; sc,cam=setup(h*9//16,h,sm); S=build(); last=None; sc.cycles.seed=0
    todo=frames(part)
    for n,s,x in todo:
        q=s.get('size',1); H=round(h*q/16)*16; Wd=H*9//16; sc.render.resolution_x=Wd; sc.render.resolution_y=H
        if last is not s:
            env(S,s['look'] if isinstance(s['look'],str) else s['look'][0],**s.get('env',{})); seat_phone(S,*s.get('ph',PH)); flatp=s.get('lay')
            if flatp: S['phone'].matrix_world=Matrix.Translation(flatp[0])@Matrix.Rotation(R(flatp[1]),4,'Z'); [setattr(q,'hide_render',True) for q in S['stand'].children_recursive]
            else: [setattr(q,'hide_render',s.get('nophone',False)) for q in list(S['stand'].children_recursive)+list(S['phone'].children_recursive)]
            bpy.context.view_layer.update(); screen_glow(S,s.get('glow',.10),(1,.93,.8)); last=s
        if not isinstance(s['look'],str): l=s['look']; light_room(S,blend(l[0],l[1],l[2]+(l[3]-l[2])*x if len(l)>2 else x))
        sc.view_settings.exposure=s.get('ev',1.0); shoot(S,cam,s['a'],s['b'],x,Wd,H)
        t=time.time(); sc.render.image_settings.file_format='PNG'; sc.render.filepath=f'{out}/p{n:05d}.png'; bpy.ops.render.render(write_still=True); json.dump(dict(corners(S,cam,Wd,H),w=Wd),open(f'{out}/p{n:05d}.json','w')); print(n,s['name'],round(time.time()-t,1),flush=True)
