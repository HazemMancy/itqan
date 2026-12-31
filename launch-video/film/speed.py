import sys; src=open('one_take.py').read(); i=src.index("    for n in L:\n"); sys.argv=['x','/tmp/w/none','1920','1','0']; g={'__name__':'__main__','__file__':'/tmp/w/film2/one_take.py'}; exec(compile(src[:i],'one_take','exec'),g)
import numpy as np; from bpy_extras.object_utils import world_to_camera_view as wv; from mathutils import Vector; bpy=g['bpy']; TL=g['TL']; S,cam=g['S'],g['cam']; P=[]; Q=dict(phone=g['on_screen'](S,.5,.5),mushaf=Vector((-.135,.1,.08)),chair=Vector((-.13,.88,.2)))
for n in range(TL.N):
    g['place'](n/60); bpy.context.view_layer.update(); P.append([(lambda q:(q.x*1080,q.y*1920))(wv(bpy.context.scene,cam,p)) for p in Q.values()]+[(cam.location.x*1000,cam.location.y*1000)])
P=np.array(P); v=np.diff(P,axis=0); s=np.hypot(v[...,0],v[...,1]); a=np.abs(np.diff(s,axis=0))
for j,k in enumerate([*Q,'camera mm']): print(k,'fastest per frame',round(s[:,j].max(),2),'at',round(s[:,j].argmax()/60,1),'s; biggest change of speed between two frames',round(a[:,j].max(),3))
print('phone, px a second, each 2 s:',[round(float(s[i:i+120,0].mean()*60)) for i in range(0,TL.N-1,120)]); np.save('/tmp/w/speed.npy',P)
