"""The sample's camera work. shots.py OUTDIR HEIGHT SAMPLES FIRST LAST [STEP]: writes p%05d.png and p%05d.json (the screen's place)
Each shot is one slow move. Places in metres; focus is a point of the screen (u,v)."""
import sys,os,json,time; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from set import *
PH=((.108,-.015,0),R(-16)); FPS=24  # on the student's side, beside the mushaf; the chair across the desk is the sheikh's
OLD=Matrix.Translation((0,.03,0))@Matrix.Rotation(R(-6),4,'Z'); NEW=Matrix.Translation(PH[0])@Matrix.Rotation(PH[1],4,'Z'); REL=NEW@OLD.inverted()  # phone shots are written around the phone
# name, seconds, look a->b (0 fajr .. 1 first light), (camera, aim, lens, focus uv, f) from -> to
SHOTS=[ # a third camera place: the move settles there halfway, then goes on very slowly to the last
 ('mushaf',3.9,(0,.02),((-.30,-.40,.17),(-.105,.02,.03),56,(-.12,.0,.034),3.2),((-.235,-.40,.155),(-.09,.02,.034),56,(-.12,.0,.034),3.2)),
 ('chair',7.0,(.02,.05),((-.02,-.88,.275),(.005,.35,.10),42,(-.02,.86,.2),3.6),((-.005,-.72,.23),(.022,.3,.088),42,(.108,-.015,.08),4.5)),
 ('listen',8.4,(.05,.12),((-.085,-.43,.13),(.006,.03,.0805),58,(.5,.6),8),((-.045,-.375,.12),(.003,.03,.080),58,(.5,.6),8)),
 ('follow',9.5,(.12,.2),((-.052,-.085,.050),(-.014,.03,.0715),52,(.36,.63),13),((.050,-.074,.051),(.0175,.03,.0685),54,(.85,.66),13),((.054,-.062,.053),(.0195,.03,.0675),54,(.87,.66),13)),
 ('note',5.3,(.2,.24),((-.034,-.175,.036),(.001,.02,.052),54,(.55,.78),9),((-.022,-.164,.038),(.000,.02,.051),54,(.55,.78),9)),
 ('again',8.3,(.24,.38),((.01,-.56,.195),(.034,.05,.070),46,(.108,-.015,.09),7),((-.004,-.515,.183),(.038,.05,.069),46,(.108,-.015,.09),7)),
 ('green',8.7,(.38,.5),((.052,-.070,.052),(.0185,.03,.068),54,(.86,.66),13),((-.040,-.098,.054),(-.004,.03,.0705),52,(.45,.65),13)),
 ('rest',4.6,(.5,.75),((.05,-.70,.22),(-.02,.35,.12),44,(-.10,.05,.03),5),((.03,-.80,.25),(-.03,.4,.14),44,(-.13,.86,.2),5))]
def ease(x,k=.16):  # constant speed with a soft start and end
    x=min(1,max(0,x)); v=1/(1-k); return v*x*x/(2*k) if x<k else (v*(x-k/2) if x<1-k else 1-v*(1-x)**2/(2*k))
def at(fr):
    t=fr/FPS
    for s in SHOTS:
        if t<s[1]-1e-9: return s,t/s[1]
        t-=s[1]
    return SHOTS[-1],1
mix=lambda a,b,x:tuple(p+(q-p)*x for p,q in zip(tuple(a),tuple(b)))
def dawn(S,x):  # from the last of the night to first light
    a,b=LOOK['fajr'],('E8B98A','6E8FBC',1.15,(0,(1,.8,.6),10,-20),(34,(.72,.78,1)),1.6,.05)
    LOOK['now']=('','',a[2]+(b[2]-a[2])*x,a[3],(a[4][0]+(b[4][0]-a[4][0])*x,mix(a[4][1],b[4][1],x)),a[5]+(b[5]-a[5])*x,a[6]+(b[6]-a[6])*x)
    LOOK['now']=(LOOK['fajr'][0],LOOK['fajr'][1])+LOOK['now'][2:]; light_room(S,'now'); e=S['sky'][1].color_ramp.elements
    for i in(0,1): e[i].color=mix(lin(a[i]),lin(b[i]),x)
def arrange(S):
    S['mushaf'].location=(-.13,.05,0); S['mushaf'].rotation_euler=(0,0,R(-6)); S['beads'].location=(-.06,-.13,0); S['cup'].location=(.31,.08,0); S['chair'].location=(-.02,.86,0); S['chair'].rotation_euler=(0,0,R(-3)); S['lamp'].location=(.42,.32,0)
SIZE=dict(mushaf=1,chair=1,listen=.72,follow=.56,note=.56,again=.8,green=.56,rest=1)  # softly focused shots need fewer pixels; the screen is laid over at full size later
TOTAL=round(sum(s[1] for s in SHOTS)*FPS)
if __name__=='__main__':
    out,h,sm,f0,f1=sys.argv[1],*map(int,sys.argv[2:6]); st=int(sys.argv[6]) if len(sys.argv)>6 else 1; os.makedirs(out,exist_ok=True); w=h*9//16; sc,cam=setup(w,h,sm); S=room(); arrange(S); seat_phone(S,*PH); bpy.context.view_layer.update(); screen_glow(S,.10,(1,.93,.8)); sc.cycles.seed=0
    for fr in range(f0,min(f1,TOTAL-1)+1,st):
        s,x=at(fr); e=ease(x); q=SIZE[s[0]]; H=round(h*q/16)*16; Wd=H*9//16; sc.render.resolution_x=Wd; sc.render.resolution_y=H; dawn(S,s[2][0]+(s[2][1]-s[2][0])*x); sc.view_settings.exposure=1.0
        a,b=s[3],s[4]
        if len(s)>5: a,b,e=(a,b,ease(x/.52,.4)) if x<.52 else (b,s[5],ease((x-.52)/.48,.4))
        m=(lambda v:v) if len(a[3])==3 else (lambda v:tuple(REL@Vector(v))); fo=mix(a[3],b[3],e); aim(cam,m(mix(a[0],b[0],e)),m(mix(a[1],b[1],e)),a[2]+(b[2]-a[2])*e,fo if len(fo)==3 else on_screen(S,*fo),a[4]+(b[4]-a[4])*e); bpy.context.view_layer.update()
        t=time.time(); sc.render.image_settings.file_format='PNG'; sc.render.filepath=f'{out}/p{fr:05d}.png'; bpy.ops.render.render(write_still=True); json.dump(dict(corners(S,cam,Wd,H),w=Wd),open(f'{out}/p{fr:05d}.json','w')); print(fr,s[0],round(time.time()-t,1),flush=True)
