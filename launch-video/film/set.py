"""The film's one room, in metres: a desk, an empty chair facing it, a mashrabiya window behind. Desk top is z=0; camera looks along +Y."""
import bpy, math, random, os
from mathutils import Vector, Euler, Matrix
R=math.radians; GL=os.environ.get('GL','/tmp/w/gl')
def lin(h):
    c=[int(h[i:i+2],16)/255 for i in (0,2,4)]
    return tuple((x/12.92 if x<=.04045 else ((x+.055)/1.055)**2.4) for x in c)+(1,)
STAR=[(54,22.18),(63.32,31.5),(76.5,31.5),(76.5,44.68),(85.82,54),(76.5,63.32),(76.5,76.5),(63.32,76.5),(54,85.82),(44.68,76.5),(31.5,76.5),(31.5,63.32),(22.18,54),(31.5,44.68),(31.5,31.5),(44.68,31.5)]
STAR=[((x-54)/31.82,(54-y)/31.82) for x,y in STAR]
def link(o): bpy.context.scene.collection.objects.link(o); return o
class N:
    """small helper around a node tree"""
    def __init__(s,name):
        s.m=bpy.data.materials.new(name); s.m.use_nodes=True; s.t=s.m.node_tree; s.b=s.t.nodes['Principled BSDF']
    def n(s,k,**kw):
        x=s.t.nodes.new('ShaderNode'+k)
        for a,v in kw.items():
            if a in x.inputs: x.inputs[a].default_value=v
            else: setattr(x,a,v)
        return x
    def l(s,a,b): s.t.links.new(a,b)
    def set(s,**kw):
        for a,v in kw.items(): s.b.inputs[a.replace('_',' ')].default_value=v
        return s
    def coord(s,scale=(1,1,1),obj=True,rot=(0,0,0)):
        c=s.n('TexCoord'); m=s.n('Mapping'); m.inputs['Scale'].default_value=scale; m.inputs['Rotation'].default_value=rot; s.l(c.outputs['Object' if obj else 'UV'],m.inputs[0]); return m.outputs[0]
    def ramp(s,fac,stops):
        r=s.n('ValToRGB'); e=r.color_ramp.elements
        while len(e)<len(stops): e.new(.5)
        for x,(p,c) in zip(e,stops): x.position=p; x.color=c
        s.l(fac,r.inputs[0]); return r.outputs[0]
    def bump(s,h,strength=.2,dist=.001):
        b=s.n('Bump'); b.inputs['Strength'].default_value=strength; b.inputs['Distance'].default_value=dist; s.l(h,b.inputs['Height']); s.l(b.outputs[0],s.b.inputs['Normal']); return b
def wood(name,dark,mid,light,axis='X',scale=1,rough=(.32,.55),coat=.15):
    m=N(name); sc={'X':(1.1,16,16),'Z':(16,16,1.1),'Y':(16,1.1,16)}[axis]; v=m.coord(tuple(x*scale for x in sc))
    a=m.n('TexNoise',Scale=1.3,Detail=7,Roughness=.62,Distortion=.9); m.l(v,a.inputs['Vector'])
    w=m.n('TexWave',Scale=.55,Distortion=9,Detail=4); w.inputs['Detail Scale'].default_value=1.4; m.l(v,w.inputs['Vector'])
    mx=m.n('Math',operation='MULTIPLY_ADD'); m.l(a.outputs[0],mx.inputs[0]); mx.inputs[1].default_value=.75; k=m.n('Math',operation='MULTIPLY'); m.l(w.outputs[1],k.inputs[0]); k.inputs[1].default_value=.3; m.l(k.outputs[0],mx.inputs[2])
    c=m.ramp(mx.outputs[0],[(.28,dark),(.5,mid),(.74,light)]); m.l(c,m.b.inputs['Base Color'])
    f=m.n('TexNoise',Scale=9,Detail=4); fv=m.coord(tuple(x*scale*(1 if x<2 else 6) for x in sc)); m.l(fv,f.inputs['Vector'])
    rr=m.n('MapRange'); m.l(f.outputs[0],rr.inputs[0]); rr.inputs[3].default_value=rough[0]; rr.inputs[4].default_value=rough[1]; m.l(rr.outputs[0],m.b.inputs['Roughness'])
    ad=m.n('Math',operation='ADD'); m.l(f.outputs[0],ad.inputs[0]); m.l(mx.outputs[0],ad.inputs[1]); m.bump(ad.outputs[0],.22,.0006); m.set(Coat_Weight=coat,Coat_Roughness=.25); return m.m
def flat(name,col,rough=.5,metal=0,**kw):
    m=N(name); m.set(Base_Color=col,Roughness=rough,Metallic=metal,**kw); return m.m
def brass(name='brass',col='C49A45',r0=.18,r1=.4):
    m=N(name); m.set(Base_Color=lin(col),Metallic=1); x=m.n('TexNoise',Scale=60,Detail=5); m.l(m.coord(),x.inputs['Vector']); q=m.n('MapRange'); m.l(x.outputs[0],q.inputs[0]); q.inputs[3].default_value=r0; q.inputs[4].default_value=r1; m.l(q.outputs[0],m.b.inputs['Roughness']); return m.m
def box(name,size,loc,mt,bevel=.003,rot=(0,0,0),seg=3):
    x,y,z=[s/2 for s in size]; me=bpy.data.meshes.new(name); me.from_pydata([(i*x,j*y,k*z) for i in(-1,1) for j in(-1,1) for k in(-1,1)],[],[(0,1,3,2),(4,6,7,5),(0,4,5,1),(2,3,7,6),(0,2,6,4),(1,5,7,3)])
    o=link(bpy.data.objects.new(name,me)); o.location=loc; o.rotation_euler=rot; me.materials.append(mt)
    if bevel: b=o.modifiers.new('b','BEVEL'); b.width=bevel; b.segments=seg; b.harden_normals=False
    for p in me.polygons: p.use_smooth=True
    s=o.modifiers.new('wn','WEIGHTED_NORMAL'); return o
def lathe(name,prof,mt,seg=64,loc=(0,0,0)):
    V=[];F=[];n=len(prof)
    for i in range(seg):
        a=2*math.pi*i/seg; V+=[(r*math.cos(a),r*math.sin(a),z) for r,z in prof]
    for i in range(seg):
        for j in range(n-1): q=(i+1)%seg; F.append((i*n+j,q*n+j,q*n+j+1,i*n+j+1))
    me=bpy.data.meshes.new(name); me.from_pydata(V,[],F); [setattr(p,'use_smooth',True) for p in me.polygons]; me.materials.append(mt); o=link(bpy.data.objects.new(name,me)); o.location=loc; return o
def curve(name,polys,ext,bevel,mt,fill='BOTH',cyclic=True):
    c=bpy.data.curves.new(name,'CURVE'); c.dimensions='2D' if fill!='NONE' else '3D'
    if fill!='NONE': c.fill_mode=fill
    c.extrude=ext; c.bevel_depth=bevel; c.bevel_resolution=4
    for p in polys:
        s=c.splines.new('POLY'); s.points.add(len(p)-1); s.use_cyclic_u=cyclic
        for i,q in enumerate(p): s.points[i].co=(q[0],q[1],q[2] if len(q)>2 else 0,1)
    o=link(bpy.data.objects.new(name,c)); c.materials.append(mt); return o
def rrect(w,h,r,n=12):
    P=[]
    for cx,cy,a in ((w/2-r,h/2-r,0),(-w/2+r,h/2-r,90),(-w/2+r,-h/2+r,180),(w/2-r,-h/2+r,270)):
        for i in range(n+1): t=R(a+90*i/n); P.append((cx+r*math.cos(t),cy+r*math.sin(t)))
    return P
def par(o,p): o.parent=p; return o
def empty(n,loc=(0,0,0),rot=(0,0,0)): e=link(bpy.data.objects.new(n,None)); e.location=loc; e.rotation_euler=rot; return e

SW,SH=.0702,.156      # the lit screen, 9:20
def phone():
    """Upright in its own XY, facing +Z. The screen itself is black glass here: the recording is laid on it afterwards, by the camera's own numbers."""
    r=empty('phone'); W,H,D=.0752,.1612,.0082
    ti=N('titan'); ti.set(Base_Color=lin('2A2F2C'),Metallic=1,Roughness=.3); par(curve('body',[rrect(W-.0016,H-.0016,.0118)],D/2-.0009,.0008,ti.m),r)
    g=N('glass'); g.set(Base_Color=(.004,.004,.0045,1),Roughness=.05,Coat_Weight=1,Coat_Roughness=.02); o=par(curve('front',[rrect(W-.0022,H-.0022,.0113)],.0002,.0002,g.m),r); o.location.z=D/2
    for y,l in ((.028,.02),(.004,.011)): b=par(box('btn',(.0012,l,.0026),(W/2+.0002,y,0),ti.m,.0004),r)
    bk=par(curve('back',[rrect(W-.002,H-.002,.0113)],.0002,.0002,flat('backglass',lin('24362E'),.35)),r); bk.location.z=-D/2
    return r
def stand(mt):
    """Two small walnut wedges and a lip."""
    r=empty('stand')
    par(box('foot',(.09,.095,.012),(0,.02,.006),mt,.002),r); par(box('rest',(.062,.009,.105),(0,.034,.055),mt,.002,(R(-18),0,0)),r); par(box('lip',(.09,.007,.013),(0,-.0235,.0165),mt,.0015),r); return r
def cube_book(t,col,ang,loc,w=.15,h=.22,gold=None,tool=False):
    r=empty('book',loc,(0,0,ang)); L=N('leather'+col); L.set(Base_Color=lin(col),Roughness=.48); v=L.n('TexVoronoi',Scale=900); L.l(L.coord(),v.inputs['Vector']); L.bump(v.outputs[0],.18,.0004)
    P=N('pages'); P.set(Roughness=.8); wv=P.n('TexWave',Scale=260,Distortion=.6,Detail=2,bands_direction='Z'); P.l(P.coord(),wv.inputs['Vector']); P.l(P.ramp(wv.outputs[1],[(0,lin('B9A67F')),(1,lin('EBDDBE'))]),P.b.inputs['Base Color'])
    for z in (.0016,t-.0016): par(box('cover',(w,h,.0032),(0,0,z),L.m,.0012),r)
    par(box('spine',(.0036,h,t),(-w/2+.001,0,t/2),L.m,.0014),r); par(box('block',(w-.009,h-.009,t-.006),(-.002,0,t/2),P.m,.0012),r)
    if tool:
        z=t+.0001; g=gold
        for k,d in ((.0085,.00045),(.0115,.00022)): par(curve('rule',[rrect(w-2*k,h-2*k,.003,4)],0,d,g,'NONE'),r).location.z=z
        for s,d in ((.043,.0006),(.036,.0003)): q=par(curve('star',[STAR],0,d/s,g,'NONE'),r); q.location.z=z; q.scale=(s,s,s*.5)
        for sx in(-1,1):
            for sy in(-1,1): q=par(curve('st',[STAR],0,.0003/.009,g,'NONE'),r); q.location=(sx*(w/2-.026),sy*(h/2-.026),z); q.scale=(.009,.009,.005)
    return r
def beads(mt,n=33,loc=(0,0,0)):
    r=empty('misbaha',loc); random.seed(3); P=[]
    for i in range(400): a=2*math.pi*i/400; P.append((.052*math.cos(a)*(1+.22*math.sin(2*a+.6)),.034*math.sin(a)*(1+.18*math.cos(3*a))))
    d=[0]
    for a,b in zip(P,P[1:]+P[:1]): d.append(d[-1]+math.dist(a,b))
    me=bpy.data.meshes.new('bead'); import bmesh; b=bmesh.new(); bmesh.ops.create_uvsphere(b,u_segments=24,v_segments=16,radius=1); b.to_mesh(me); b.free(); [setattr(p,'use_smooth',True) for p in me.polygons]; me.materials.append(mt); s=d[-1]/n*.485
    for i in range(n):
        t=i*d[-1]/n; j=next(k for k in range(400) if d[k+1]>=t); o=par(link(bpy.data.objects.new('b',me)),r); o.location=(P[j][0],P[j][1],s); o.scale=(s,s,s*1.02)
    return r
def lamp(br):
    r=empty('lamp'); par(lathe('base',[(0,0),(.062,0),(.064,.003),(.062,.009),(.03,.014),(.008,.02),(.0055,.026),(0,.026)],br),r)
    pts=[(0,0,.02+.33*i/20) for i in range(21)]+[(-.045*(1-math.cos(R(a)))*1.0,0,.35+.045*math.sin(R(a))) for a in range(8,181,8)]; par(curve('stem',[pts],0,.0042,br,'NONE',False),r)
    sh=empty('shade',(-.09,0,.345)); par(sh,r); o=[(.012,.028),(.016,.026),(.03,.02),(.052,-.004),(.07,-.04),(.074,-.056)]; i=[(x-.0016,z-.0012) for x,z in reversed(o)]
    par(lathe('dome',o+i,br),sh); par(lathe('cap',[(0,.034),(.012,.034),(.013,.02),(0,.02)],br),sh); par(lathe('white',[(x-.0022,z-.0018) for x,z in o],flat('enamel',lin('F6EAD2'),.45)),sh)
    bl=N('bulb'); bl.set(Base_Color=(0,0,0,1),Emission_Color=lin('FFC98A'),Emission_Strength=0); b=par(lathe('bulb',[(0,-.034),(.012,-.03),(.017,-.02),(.014,-.006),(.008,.004),(0,.006)],bl.m),sh)
    d=bpy.data.lights.new('lampL','POINT'); d.shadow_soft_size=.016; d.color=(1,.66,.36); L=par(link(bpy.data.objects.new('lampL',d)),sh); L.location=(0,0,-.037); r['bulb']=bl.m.name; return r
def chair(mt,seat):
    r=empty('chair')
    for x in(-.2,.2): par(box('leg',(.034,.034,.44),(x,-.19,-.53),mt,.006),r); par(box('post',(.034,.034,.99),(x,.21,-.255),mt,.006,(R(-5),0,0)),r)
    par(box('seat',(.45,.44,.045),(0,0,-.3),seat,.018,seg=5),r)
    for z,h in ((.2,.07),(-.12,.045)): par(box('rail',(.4,.022,h),(0,.21+(z+.255)*.087,z),mt,.007),r)
    for x in (-.12,-.04,.04,.12): par(box('slat',(.022,.012,.3),(x,.225,.04),mt,.004,(R(-5),0,0)),r)
    for y in(-.19,.2): par(box('st',(.38,.02,.03),(0,y,-.58),mt,.005),r)
    return r
def lattice(mt,w,h,loc,p=.058):
    r=empty('lattice',loc); import bmesh
    me=bpy.data.meshes.new('knot'); b=bmesh.new(); bmesh.ops.create_uvsphere(b,u_segments=14,v_segments=10,radius=1); b.to_mesh(me); b.free(); [setattr(q,'use_smooth',True) for q in me.polygons]; me.materials.append(mt)
    nx,nz=int(w/p),int(h/p)
    for i in range(nx+1):
        for j in range(nz+1):
            o=par(link(bpy.data.objects.new('k',me)),r); s=.0118 if (i+j)%2 else .0165; o.location=(-w/2+i*p,0,j*p); o.scale=(s,s*.8,s)
    prof=[]
    for i in range(nx+1): par(lathe('v',[(.0048,0),(.0048,h)],mt,10,(-w/2+i*p,0,0)),r)
    for j in range(nz+1): o=par(lathe('hz',[(.0048,0),(.0048,w)],mt,10,(-w/2,0,j*p)),r); o.rotation_euler=(0,R(90),0)
    for x in(-w/2-.04,w/2+.04): par(box('fr',(.075,.07,h+.15),(x,0,h/2),mt,.006),r)
    for z in(-.04,h+.04): par(box('fr',(w+.15,.07,.075),(0,0,z),mt,.006),r)
    return r
def curtain(loc,w=.55,h=2.3,folds=7):
    V=[];F=[];nx,nz=140,40
    for j in range(nz+1):
        for i in range(nx+1):
            u=i/nx; z=j/nz; a=.028*(1.15-.35*z); V.append((u*w*(1-.12*z),a*math.sin(u*folds*2*math.pi+.7*math.sin(3*z))+.012*math.sin(u*31+z*2),z*h))
    for j in range(nz):
        for i in range(nx): q=j*(nx+1)+i; F.append((q,q+1,q+nx+2,q+nx+1))
    me=bpy.data.meshes.new('curtain'); me.from_pydata(V,[],F); [setattr(p,'use_smooth',True) for p in me.polygons]; o=link(bpy.data.objects.new('curtain',me)); o.location=loc
    m=N('linen'); m.set(Base_Color=lin('E9DDC4'),Roughness=.9,Sheen_Weight=.3); t=m.n('BsdfTranslucent'); t.inputs[0].default_value=lin('EBD9B4'); x=m.n('MixShader'); x.inputs[0].default_value=.55; out=m.t.nodes['Material Output']; m.l(m.b.outputs[0],x.inputs[1]); m.l(t.outputs[0],x.inputs[2]); m.l(x.outputs[0],out.inputs[0]); me.materials.append(m.m); return o
def glb(a,loc,scale=1,rz=0,keep=None,drop=()):
    b=set(bpy.data.objects); bpy.ops.import_scene.gltf(filepath=f'{GL}/{a}.glb'); n=[o for o in bpy.data.objects if o not in b]; r=empty(a,loc,(0,0,rz)); r.scale=(scale,)*3
    for o in n:
        if any(o.name.startswith(d) for d in drop) or (keep and o.type=='MESH' and not any(o.name.startswith(k) for k in keep)): bpy.data.objects.remove(o); continue
        if o.animation_data: o.animation_data_clear()
        if o.parent is None: o.parent=r
    return r
def light(n,kind,loc,at,e,col,size=1,sy=None,**kw):
    d=bpy.data.lights.new(n,kind); d.energy=e; d.color=col
    if kind=='AREA': d.size=size; 
    if sy: d.shape='RECTANGLE'; d.size_y=sy
    for k,v in kw.items(): setattr(d,k,v)
    o=link(bpy.data.objects.new(n,d)); o.location=loc; o.rotation_euler=(Vector(at)-Vector(loc)).to_track_quat('-Z','Y').to_euler(); return o

def room():
    S={}
    walnut=wood('walnut',lin('24140B'),lin('4A2C18'),lin('7A4E2C')); dk=wood('darkwood',lin('1A0E08'),lin('341D10'),lin('57351C'),'Z'); br=brass(); S.update(walnut=walnut,brass=br)
    box('desk',(1.7,.78,.042),(0,.12,-.021),walnut,.006,seg=5); box('apron',(1.6,.02,.09),(0,-.2,-.088),walnut,.004)
    for x in(-.78,.78): box('dleg',(.06,.06,.7),(x,-.16,-.39),dk,.006); box('dleg',(.06,.06,.7),(x,.42,-.39),dk,.006)
    p=N('plaster'); p.set(Roughness=.88); a=p.n('TexNoise',Scale=2.2,Detail=6); p.l(p.coord(),a.inputs['Vector']); p.l(p.ramp(a.outputs[0],[(.3,lin('C9B896')),(.7,lin('DCCDAE'))]),p.b.inputs['Base Color']); f=p.n('TexNoise',Scale=45,Detail=8,Roughness=.65); p.l(p.coord(),f.inputs['Vector']); p.bump(f.outputs[0],.35,.004)
    WX,WZ,WW,WH=-.18,.12,1.16,1.51; Y=1.55                                     # the window, in the wall behind the chair
    for sz,lc in (((3,.16,3.4),(WX-WW/2-.06-1.5,Y,.8)),((3,.16,3.4),(WX+WW/2+.06+1.5,Y,.8)),((WW+.12,.16,1.05),(WX,Y,WZ-.06-.525)),((WW+.12,.16,.95),(WX,Y,WZ+WH+.06+.475))): box('wall',sz,lc,p.m,0)
    box('wallL',(.1,5,3.4),(-1.9,-.6,.8),p.m,0); box('wallR',(.1,5,3.4),(1.75,-.6,.8),p.m,0); box('ceil',(4,5,.1),(0,-.6,2.45),p.m,0); box('wallB',(4,.1,3.4),(0,-3.1,.8),p.m,0)
    box('floor',(4,5,.05),(0,-.6,-.775),dk,0)
    S['lattice']=lattice(dk,WW,WH,(WX,Y,WZ)); S['curtain']=curtain((WX+WW/2-.13,Y-.17,-.72),.5,2.72)
    sky=N('sky'); sky.b.inputs['Base Color'].default_value=(0,0,0,1); g=sky.n('TexCoord'); sp=sky.n('SeparateXYZ'); sky.l(g.outputs['Generated'],sp.inputs[0]); rp=sky.n('ValToRGB'); sky.l(sp.outputs[2],rp.inputs[0]); sky.l(rp.outputs[0],sky.b.inputs['Emission Color']); S['sky']=(sky.m,rp,sky.b)
    o=box('skyc',(9,.02,6),(WX,Y+3.2,1.2),sky.m,0); o.visible_shadow=False; o.visible_diffuse=False
    S['chair']=chair(dk,flat('cushion',lin('2B4A3C'),.85,Sheen_Weight=.5)); S['chair'].location=(-.13,.86,0); S['chair'].rotation_euler=(0,0,R(-7))
    S['lamp']=lamp(br); S['lamp'].location=(.36,.3,0); S['lamp'].rotation_euler=(0,0,R(18))
    S['mushaf']=cube_book(.034,'123B2C',R(-14),(-.2,.02,0),gold=brass('gilt','D8B15C',.22,.42),tool=True)
    S['phone']=phone(); S['stand']=stand(walnut)
    S['cup']=glb('DiffuseTransmissionTeacup',(.17,.02,0),.92,R(40)); S['beads']=beads(flat('amber',lin('6B2F12'),.16,Coat_Weight=.6,Subsurface_Weight=.2),loc=(-.03,-.12,0))
    return S
def seat_phone(S,loc=(0,0,0),rz=0,tilt=18):
    """phone resting on its stand; loc is the stand's place on the desk"""
    S['stand'].location=loc; S['stand'].rotation_euler=(0,0,rz); b=Matrix.Translation(loc)@Matrix.Rotation(rz,4,'Z')@Matrix.Translation((0,-.0125,.0135))@Matrix.Rotation(R(90-tilt),4,'X')@Matrix.Translation((0,.0806,.0041)); S['phone'].matrix_world=b
LOOK={ # sky bottom, sky top, sky strength, sun (energy, colour, elevation, azimuth), window fill, lamp watts, room fill
 'fajr':('7E93B8','20304F',.55,(0,(1,.8,.6),10,-20),(16,(.42,.6,1)),2.6,.02),
 'morning':('FFE9C4','BFD3E6',3.0,(9,(1,.84,.62),30,-24),(60,(.95,.95,1)),0,.10),
 'noon':('F6F4EA','A9C8E8',4.2,(11,(1,.94,.84),46,-12),(95,(.92,.97,1)),0,.16),
 'maghrib':('FF9A4A','6B5A86',1.6,(8,(1,.52,.22),13,22),(30,(1,.62,.4)),.0,.05),
 'night':('16233C','070C18',.35,(0,(1,1,1),10,0),(5,(.4,.55,1)),3.0,.012)}
def light_room(S,look):
    a,b,st,(se,sc,el,az),(we,wc),lw,fill=LOOK[look]; m,rp,bs=S['sky']; e=rp.color_ramp.elements; e[0].position=.15; e[0].color=lin(a); e[1].position=.8; e[1].color=lin(b); bs.inputs['Emission Strength'].default_value=st
    for n in ('sun','win','fill'):
        if n in bpy.data.objects: bpy.data.objects.remove(bpy.data.objects[n])
    if se: d=Vector((math.sin(R(az))*math.cos(R(el)),math.cos(R(az))*math.cos(R(el)),math.sin(R(el)))); light('sun','SUN',d*5,(0,0,0),se,sc,angle=R(.6))
    w=light('win','AREA',(-.18,1.9,.95),(-.1,0,.1),we,wc,1.5,1.8); w.visible_camera=False
    f=light('fill','AREA',(-.9,-1.6,1.7),(0,.1,0),fill*30,(wc[0]*.5+.5,wc[1]*.5+.5,wc[2]*.5+.5),1.6); f.visible_camera=False; f.visible_glossy=False
    bpy.data.lights['lampL'].energy=lw; bpy.data.materials[S['lamp']['bulb']].node_tree.nodes['Principled BSDF'].inputs['Emission Strength'].default_value=lw*9
def screen_glow(S,e,col=(1,.95,.85)):
    if 'glow' in bpy.data.objects: bpy.data.objects.remove(bpy.data.objects['glow'])
    d=bpy.data.lights.new('glow','AREA'); d.shape='RECTANGLE'; d.size=SW; d.size_y=SH; d.energy=e; d.color=col; o=link(bpy.data.objects.new('glow',d)); o.matrix_world=S['phone'].matrix_world@Matrix.Translation((0,0,.0052))@Matrix.Rotation(math.pi,4,'X'); o.visible_camera=False; o.visible_glossy=False
def setup(w,h,samples,persist=True):
    bpy.ops.wm.read_factory_settings(use_empty=True); sc=bpy.context.scene; sc.render.engine='CYCLES'; c=sc.cycles; c.device='CPU'; c.samples=samples; c.use_adaptive_sampling=True; c.adaptive_threshold=.04; c.adaptive_min_samples=8; c.use_denoising=True; c.denoiser='OPENIMAGEDENOISE'
    try: c.denoising_input_passes='RGB_ALBEDO_NORMAL'; c.denoising_prefilter='ACCURATE'
    except Exception: pass
    c.max_bounces=6; c.diffuse_bounces=3; c.glossy_bounces=3; c.transmission_bounces=4; c.caustics_reflective=c.caustics_refractive=False; c.sample_clamp_indirect=3; c.sample_clamp_direct=0
    r=sc.render; r.resolution_x=w; r.resolution_y=h; r.use_persistent_data=persist; r.fps=24; sc.view_settings.view_transform='AgX'; sc.view_settings.look='AgX - Medium High Contrast'
    wd=bpy.data.worlds.new('w'); sc.world=wd; wd.use_nodes=True; wd.node_tree.nodes['Background'].inputs[1].default_value=0
    d=bpy.data.cameras.new('cam'); cam=link(bpy.data.objects.new('cam',d)); sc.camera=cam; d.sensor_fit='VERTICAL'; d.sensor_height=36; d.clip_start=.01; d.dof.use_dof=True; d.dof.aperture_blades=9; return sc,cam
def aim(cam,loc,at,lens,focus,f):
    cam.location=loc; cam.rotation_euler=(Vector(at)-Vector(loc)).to_track_quat('-Z','Y').to_euler(); cam.data.lens=lens; cam.data.dof.focus_distance=(Vector(focus)-Vector(loc)).dot((Vector(at)-Vector(loc)).normalized()); cam.data.dof.aperture_fstop=f
def corners(S,cam,w,h):
    """the screen's four corners in picture pixels: TL TR BR BL"""
    from bpy_extras.object_utils import world_to_camera_view as wv
    M=S['phone'].matrix_world; out=[]
    for x,y in ((-1,1),(1,1),(1,-1),(-1,-1)): q=wv(bpy.context.scene,cam,M@Vector((x*SW/2,y*SH/2,.0046))); out.append((q.x*w,(1-q.y)*h,q.z))
    from comp import lens
    return dict(c=[o[:2] for o in out],z=[o[2] for o in out],**lens(cam,w,h))
def on_screen(S,u,v,out=0.):
    """a point of the screen (u from its left, v from its top, 0..1), and `out` metres in front of it"""
    return S['phone'].matrix_world@Vector(((u-.5)*SW,(.5-v)*SH,.0046+out))
