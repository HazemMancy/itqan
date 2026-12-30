"""Itqan launch video: the 3D world (phone, star-and-cross wall, gold logo). Used by shots.py.
python3 scene-render: see render.py"""
import bpy, math, bmesh
from mathutils import Vector, Euler
R=math.radians
def lin(h):
    c=[int(h[i:i+2],16)/255 for i in (0,2,4)]
    return tuple((x/12.92 if x<=.04045 else ((x+.055)/1.055)**2.4) for x in c)+(1,)
GREEN,DEEP,NIGHT,GOLD,CREAM=map(lin,('1E5B45','153F31','0B231B','D4AF5A','F7F1E3'))
STAR=[(54,22.18),(63.32,31.5),(76.5,31.5),(76.5,44.68),(85.82,54),(76.5,63.32),(76.5,76.5),(63.32,76.5),(54,85.82),(44.68,76.5),(31.5,76.5),(31.5,63.32),(22.18,54),(31.5,44.68),(31.5,31.5),(44.68,31.5)]
STAR=[((x-54)/31.82,(54-y)/31.82) for x,y in STAR]  # tip radius 1

def mat(name,col,rough=.4,metal=0,coat=0,emit=None):
    m=bpy.data.materials.new(name); m.use_nodes=True; b=m.node_tree.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value=col; b.inputs['Roughness'].default_value=rough; b.inputs['Metallic'].default_value=metal
    b.inputs['Coat Weight'].default_value=coat; b.inputs['Coat Roughness'].default_value=.08
    if emit: b.inputs['Emission Color'].default_value=col; b.inputs['Emission Strength'].default_value=emit
    return m
def link(o): bpy.context.scene.collection.objects.link(o); return o
def empty(n): return link(bpy.data.objects.new(n,None))
def curve(name,polys,ext,bevel,m,fill='BOTH',cyclic=True,kind='POLY'):
    c=bpy.data.curves.new(name,'CURVE'); c.dimensions='2D' if fill!='NONE' else '3D'
    if fill!='NONE': c.fill_mode=fill
    c.extrude=ext; c.bevel_depth=bevel; c.bevel_resolution=4
    for p in polys:
        s=c.splines.new('POLY'); s.points.add(len(p)-1); s.use_cyclic_u=cyclic
        for i,q in enumerate(p): s.points[i].co=(q[0],q[1],0,1)
    o=link(bpy.data.objects.new(name,c)); c.materials.append(m); return o
def rrect(w,h,r,n=10):
    P=[]
    for cx,cy,a in ((w/2-r,h/2-r,0),(-w/2+r,h/2-r,90),(-w/2+r,-h/2+r,180),(w/2-r,-h/2+r,270)):
        for i in range(n+1): t=R(a+90*i/n); P.append((cx+r*math.cos(t),cy+r*math.sin(t)))
    return P
def quad(p0,p1,p2,n=14): return [((1-t)**2*p0[0]+2*t*(1-t)*p1[0]+t*t*p2[0],(1-t)**2*p0[1]+2*t*(1-t)*p1[1]+t*t*p2[1]) for t in (i/n for i in range(n+1))]
def cubic(p,n=16):
    return [tuple((1-t)**3*p[0][k]+3*t*(1-t)**2*p[1][k]+3*t*t*(1-t)*p[2][k]+t**3*p[3][k] for k in (0,1)) for t in (i/n for i in range(n+1))]

def logo():
    """The app's own mark, from its SVG, in gold and ivory. Lies in XY, faces +Z."""
    root=empty('logo'); g=mat('goldlogo',GOLD,.22,1); iv=mat('ivory',CREAM,.35,0,.4)
    k=lambda x,y:((x-54)/31.82,(54-y)/31.82)
    ring=curve('ring',[STAR],0,.055,g,'NONE'); ring.scale=(1,1,1.5)
    L=cubic([(53,46.5),(47.5,42.5),(41.5,41.5),(35.5,43.5)])+cubic([(35.5,66),(41.5,64),(47.5,65),(53,69)])
    Rr=[(108-x,y) for x,y in L]
    for i,p in enumerate((L,Rr)):
        o=curve('page%d'%i,[[k(*q) for q in p]],.05,.012,iv); o.parent=root
    ring.parent=root; return root

def phone(tex):
    root=empty('phone'); W,H,D=1.5,3.24,.15
    body=curve('body',[rrect(W-.05,H-.05,.2)],D/2-.03,.03,mat('titan',lin('23302B'),.28,1)); body.parent=root
    gl=curve('glass',[rrect(W-.055,H-.055,.2)],.004,0,mat('black',(.002,.002,.002,1),.12,0,1)); gl.parent=root; gl.location.z=D/2+.001
    sw,sh=1.4,1.4*2400/1080; P=rrect(sw,sh,.15,12)
    me=bpy.data.meshes.new('screen'); me.from_pydata([(x,y,0) for x,y in P],[],[list(range(len(P)))]); uv=me.uv_layers.new()
    for l in me.loops: x,y=P[l.vertex_index]; uv.data[l.index].uv=(x/sw+.5,y/sh+.5)
    s=link(bpy.data.objects.new('screen',me)); s.parent=root; s.location.z=D/2+.0075
    m=bpy.data.materials.new('screen'); m.use_nodes=True; n=m.node_tree; n.nodes.clear()
    im=n.nodes.new('ShaderNodeTexImage'); im.image=bpy.data.images.load(tex); im.interpolation='Cubic'
    e=n.nodes.new('ShaderNodeEmission'); gs=n.nodes.new('ShaderNodeBsdfGlossy'); gs.inputs['Roughness'].default_value=.06
    fr=n.nodes.new('ShaderNodeFresnel'); fr.inputs['IOR'].default_value=1.25; mx=n.nodes.new('ShaderNodeMixShader'); out=n.nodes.new('ShaderNodeOutputMaterial')
    n.links.new(im.outputs[0],e.inputs[0]); n.links.new(fr.outputs[0],mx.inputs[0]); n.links.new(e.outputs[0],mx.inputs[1]); n.links.new(gs.outputs[0],mx.inputs[2]); n.links.new(mx.outputs[0],out.inputs[0])
    me.materials.append(m)
    cam=curve('punch',[[(.028*math.cos(R(a)),.028*math.sin(R(a))) for a in range(0,360,15)]],0,0,mat('hole',(0,0,0,1),.1)); cam.parent=root; cam.location=(0,sh/2-.085,D/2+.009)
    for y,l in ((.55,.4),(.1,.22)):
        b=curve('btn',[rrect(.05,l,.024,5)],.012,.004,bpy.data.materials['titan']); b.parent=root; b.location=(W/2+.003,y,0); b.rotation_euler=(R(90),0,R(90)); b.rotation_euler=(0,R(90),0)
    root['img']=im.image.name; return root

def wall(nx=15,ny=25,s=.62,y=2.6):
    """The star-and-cross pattern: deep green stars with thin gold rims, moving in a slow wave."""
    g=mat('goldrim',GOLD,.3,1); a=mat('tile',lin('17513C'),.5,0,.1); b=mat('back',lin('0C3022'),.9)
    t=curve('tile0',[[(x*.93,z*.93) for x,z in STAR]],.05,.012,a); r=curve('rim0',[[(x*.95,z*.95) for x,z in STAR]],0,.011,g,'NONE')
    out=[]
    for i in range(nx):
        for j in range(ny):
            e=empty('t'); e.location=((i-nx//2)*2*s,y,(j-ny//2)*2*s); e.rotation_euler=(R(90),0,0); e.scale=(s,s,s)
            for src,dz in ((t,0),(r,.062)):
                o=link(bpy.data.objects.new('w',src.data)); o.parent=e; o.location.z=dz
            out.append((e,(i-nx//2),(j-ny//2)))
    bpy.data.objects.remove(t); bpy.data.objects.remove(r)
    bpy.ops.mesh.primitive_plane_add(size=60,location=(0,y+.4,0),rotation=(R(90),0,0)); bpy.context.object.data.materials.append(b)
    return out

def area(n,loc,at,size,energy,col=(1,1,1),sy=None):
    d=bpy.data.lights.new(n,'AREA'); d.energy=energy; d.color=col[:3]; d.size=size
    if sy: d.shape='RECTANGLE'; d.size_y=sy
    o=link(bpy.data.objects.new(n,d)); o.location=loc; o.rotation_euler=(Vector(at)-Vector(loc)).to_track_quat('-Z','Y').to_euler(); return o

def setup(w,h,samples):
    bpy.ops.wm.read_factory_settings(use_empty=True); sc=bpy.context.scene
    sc.render.engine='CYCLES'; c=sc.cycles; c.device='CPU'; c.samples=samples; c.use_adaptive_sampling=True; c.adaptive_threshold=.03; c.use_denoising=True
    c.max_bounces=4; c.diffuse_bounces=2; c.glossy_bounces=3; c.transmission_bounces=0; c.caustics_reflective=c.caustics_refractive=False; c.sample_clamp_indirect=4
    r=sc.render; r.resolution_x=w; r.resolution_y=h; r.use_persistent_data=True; r.fps=30; r.use_motion_blur=True; r.motion_blur_shutter=.35
    sc.view_settings.view_transform='Standard'
    wd=bpy.data.worlds.new('w'); sc.world=wd; wd.use_nodes=True; wd.node_tree.nodes['Background'].inputs[0].default_value=lin('16382C'); wd.node_tree.nodes['Background'].inputs[1].default_value=.35
    area('key',(-4,-5,5),(0,0,0),3,420,(1,.95,.85)); area('rimR',(4,-1.2,1.5),(0,0,0),.6,170,(1,.85,.55),4); area('rimL',(-3.6,-.6,-.5),(0,0,0),.5,120,(.6,1,.85),4); area('top',(0,-1.5,6.5),(0,2.5,.5),3,150,(1,.88,.65))
    cd=bpy.data.cameras.new('cam'); cam=link(bpy.data.objects.new('cam',cd)); sc.camera=cam; cd.lens=50; cd.sensor_fit='VERTICAL'; cd.sensor_height=36; cd.dof.use_dof=True; cd.dof.aperture_fstop=1.1
    return sc,cam

def ease(t): t=max(0,min(1,t)); return t*t*t*(t*(6*t-15)+10)
def eout(t): t=max(0,min(1,t)); return 1-(1-t)**4
def back(t): t=max(0,min(1,t)); s=1.3; t-=1; return t*t*((s+1)*t+s)+1
def track(keys,t,f=ease):
    """keys: [(time, tuple)] eased between."""
    if t<=keys[0][0]: return keys[0][1]
    for (a,x),(b,y) in zip(keys,keys[1:]):
        if t<=b: k=f((t-a)/(b-a)); return tuple(p+(q-p)*k for p,q in zip(x,y))
    return keys[-1][1]
