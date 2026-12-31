"""The film's camera, second cut: one continuous take of one desk through a day. The camera rests in a few places (the mushaf, the phone read closely, the phone
among its room, the mushaf before the sheikh's chair) and glides between them; over it runs a drift so slow that it is felt, not seen. The app's screens change on the phone.
one_take.py OUT HEIGHT SAMPLES n,n,.. (frame numbers of the film, 60 a second; 'i/k' for a share of the plates)"""
import sys,os,json,time,math; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
FPS=60; LENS=50; PHONE=((.075,-.075,0),15,7)   # place, turn, tilt back
SET=dict(open=((-.135,.10,0),4),chair=((-.13,.88,0),-3),beads=((-.115,-.085,0),20),cup=((.20,.14,0),40),lamp=((.46,.38,0),18),far=((-.02,4.2,-.12),0))
PLACE=dict(  # phone places: az, el from the screen's own facing, fill of the height, the screen's middle at (u,v); free ones: camera, aim. foc: a place, f: aperture
 mushaf=dict(cam=(-.115,-.52,.27),aim=(-.128,.45,.075),foc=(-.13,.06,.085),f=7),
 read=dict(az=0,el=1,fill=.88,u=.5,v=.475,f=9),
 room=dict(az=-2,el=1,fill=.77,u=.52,v=.595,f=9),
 sheikh=dict(cam=(-.125,-.64,.31),aim=(-.13,.45,.085),foc=(-.13,.10,.09),f=8))
def smooth(x): x=min(1,max(0,x)); return x*x*x*(10-15*x+6*x*x)   # minimum jerk: speed and acceleration start and end at nothing
def drift(t): return (1.8*math.sin(2*math.pi*t/80+.6),.6*math.sin(2*math.pi*t/113))
import timeline as TL
def look_at(t,key):  # (value a, value b, how far) of a track of (second, value) points, eased between
    K=key
    if t<=K[0][0]: return K[0][1],K[0][1],0
    for (a,p),(b,q) in zip(K,K[1:]):
        if t<=b: return p,q,smooth((t-a)/(b-a))
    return K[-1][1],K[-1][1],0
if __name__=='__main__':
    import scenes; from scenes import *; FPS=60
    LOOK['night']=('1B2A48','0A1020',.45,(0,(1,1,1),10,0),(8,(.42,.56,1)),2.8,.016)
    out,h,sm=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]); L=TL.plates(); w=sys.argv[4]; L=L[int(w.split('/')[0])::int(w.split('/')[1])] if '/' in w else [int(x) for x in w.split(',')]; os.makedirs(out,exist_ok=True); W=h*9//16
    sc,cam=setup(W,h,sm); S=build(); env(S,'fajr','open chair beads cup lamp far',**SET); seat_phone(S,PHONE[0],R(PHONE[1]),PHONE[2]); bpy.context.view_layer.update(); screen_glow(S,.10,(1,.93,.8)); sc.cycles.seed=0; sc.view_settings.exposure=1.0
    fm=bpy.data.materials[S['far']['m']].node_tree.nodes['Principled BSDF']; FAR=dict(maghrib='3A2233',night='060A14',fajr='2A3550',light='4A5878')
    def pose(name,t):
        p=PLACE[name]; dz,de=drift(t)
        if 'cam' in p:
            c,a=Vector(p['cam']),Vector(p['aim']); c=a+(Matrix.Rotation(R(dz*.8),3,'Z')@(c-a))+Vector((0,0,de*.002)); return c,a,Vector(p['foc']),p['f']
        c,a,_=cam_at(S,p['az']+dz,p['el']+de,p['fill'],p['u'],p['v'],LENS); return c,a,on_screen(S,.5,.5),p['f']
    sc.render.use_motion_blur=True; sc.render.motion_blur_shutter=1.0; sc.render.motion_blur_position='CENTER'
    def place(t):
        a,b,x=look_at(t,TL.CAMERA); A,B=pose(a,t),pose(b,t); m=lambda i:A[i]+(B[i]-A[i])*x; aim(cam,m(0),m(1),LENS,m(2),m(3))
    for n in L:
        t=n/FPS; cam.animation_data_clear()
        for fr,d in((9,-1),(11,1)): place(t+d/FPS); cam.keyframe_insert('location',frame=fr); cam.keyframe_insert('rotation_euler',frame=fr)   # the true path across the shutter
        place(t); sc.frame_set(10); bpy.context.view_layer.update()
        la,lb,y=look_at(t,TL.LIGHT); light_room(S,blend(la,lb,y)); c0,c1=(lin(FAR.get(k,'5C6B86')) for k in(la,lb)); fm.inputs['Emission Color'].default_value=tuple(p+(q-p)*y for p,q in zip(c0,c1)); fm.inputs['Base Color'].default_value=(0,0,0,1)
        bpy.context.view_layer.update(); q=time.time(); sc.render.image_settings.file_format='PNG'; sc.render.filepath=f'{out}/p{n:05d}.png'; bpy.ops.render.render(write_still=True); json.dump(dict(corners(S,cam,W,h),w=W),open(f'{out}/p{n:05d}.json','w')); print(n,round(time.time()-q,1),flush=True)
