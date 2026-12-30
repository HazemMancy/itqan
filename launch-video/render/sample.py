"""The 19.6-second sample. python3 sample.py SCREENS_DIR OUT_DIR FIRST LAST WIDTH SAMPLES  (screens: s0001.jpg... from SCR0)"""
import sys,os; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from scene import *
FPS=30; DUR=19.6; SCR0=3.8
def pose(t):
    """phone loc/rot(deg), logo loc/rot/scale, camera loc/target, focus y"""
    ph=track([(0,(-.4,-1.0,-6.5,30,0,120)),(3.0,(-.4,-1.0,-6.5,30,0,120)),(4.9,(0,0,-.42,3,0,-16)),(8.0,(0,0,-.42,2,0,9)),(10.3,(0,0,-.42,1,0,-2)),(11.3,(0,0,-.42,0,0,-5)),(12.4,(0,0,-.42,0,0,-3)),(13.4,(0,0,-.42,0,0,4)),(14.8,(0,0,-.42,0,0,6)),(16.4,(0,.6,-6.2,-20,0,-80)),(20,(0,.6,-6.2,-20,0,-80))],t)
    lg=track([(0,(0,.2,-.35,0,0,-150,.35)),(1.5,(0,0,-.35,0,0,-14,1.12)),(3.0,(0,0,-.35,0,0,12,1.12)),(4.3,(0,-3.0,5.2,-60,0,70,1.12)),(15.0,(0,1.2,5.2,60,0,-160,.7)),(16.7,(0,0,.35,0,0,-12,1.2)),(20,(0,0,.35,0,0,12,1.2))],t)
    cam=track([(0,(-.5,-7.4,.1,0,0,-.05)),(3.0,(.35,-8.1,.2,0,0,.05)),(4.9,(.2,-7.0,.35,0,0,.05)),(10.2,(-.1,-6.2,.2,0,0,.06)),(11.3,(.12,-4.6,.12,.0,0,.08)),(12.4,(.0,-4.5,.12,.0,0,.08)),(13.4,(-.1,-4.0,-1.25,0,0,-1.5)),(14.8,(.0,-3.9,-1.25,0,0,-1.5)),(16.4,(0,-8.2,.3,0,0,.0)),(20,(.25,-7.6,.15,0,0,0))],t)
    return ph,lg,cam
if __name__=='__main__':
    sd,od,a,b,w,sm=sys.argv[1],sys.argv[2],int(sys.argv[3]),int(sys.argv[4]),int(sys.argv[5]),int(sys.argv[6]); os.makedirs(od,exist_ok=True)
    files=sorted(os.listdir(sd)); sc,cam=setup(w,w*16//9,sm); ph=phone(sd+'/'+files[0]); W=wall(); lg=logo(); f=empty('focus'); cam.data.dof.focus_object=f
    img=bpy.data.images[ph['img']]
    for fr in range(a-1,b+2):
        t=fr/FPS; p,l,c=pose(t)
        ph.location=p[:3]; ph.rotation_euler=(R(90+p[3]),R(p[4]),R(p[5])); ph.rotation_euler=(Euler((0,0,R(p[5]))).to_matrix()@Euler((R(90+p[3]),0,0)).to_matrix()).to_euler('XYZ',ph.rotation_euler)
        lg.location=l[:3]; lg.rotation_euler=(Euler((0,0,R(l[5]))).to_matrix()@Euler((R(90+l[3]),0,0)).to_matrix()).to_euler('XYZ',lg.rotation_euler); lg.scale=(l[6],)*3
        cam.location=c[:3]; cam.rotation_euler=(Vector(c[3:])-Vector(c[:3])).to_track_quat('-Z','Y').to_euler('XYZ',cam.rotation_euler); f.location=(0,-.1,0)
        for o in (ph,lg,cam):
            o.keyframe_insert('location',frame=fr); o.keyframe_insert('rotation_euler',frame=fr)
        lg.keyframe_insert('scale',frame=fr)
    for fr in range(a,b+1):
        t=fr/FPS; i=max(0,min(len(files)-1,int((t-SCR0)*FPS))); img.filepath=sd+'/'+files[i]; img.reload()
        for e,x,y in W: e.location.y=2.6+.17*math.sin(x*.55+y*.38-t*1.15)+.09*math.sin(y*.7-x*.3+t*.8)
        sc.frame_set(fr); sc.render.image_settings.file_format='JPEG'; sc.render.image_settings.quality=96; sc.render.filepath='%s/f%04d.jpg'%(od,fr); bpy.ops.render.render(write_still=True)
