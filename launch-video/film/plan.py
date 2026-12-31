"""The film, shot by shot, on the narration's own timing (Hazem's three files) and the readers' recordings. Times inside a shot are its own seconds.
say: (file, from, to, at); read: (reader's file, from, to, at); caps: (at, till, text, kind); scr: (at, recording, its second, speed), read by edit.py."""
import json,os,math
D=os.path.dirname(os.path.abspath(__file__)); TK=json.load(open(D+'/takes.json')); WA='/home/claude/walaw-aya/user-study-recordings/user_%s/Tajweed__%s__%s.wav'; NUR='/tmp/w/nur/%s.flac'
SIM='محاكاة بتسجيل حقيقي لقارئ'; S=[]
def shot(name,d,look,a,b,env=None,**k): S.append(dict(name=name,d=round(d*24)/24,look=look,a=a,b=b,env=env or {},**k)); return S[-1]
def at(cam,aim,lens,focus,f): return dict(cam=cam,aim=aim,lens=lens,focus=focus,f=f)
def ph(az,el,fill,v=.5,f=7,u=.5,on=(.5,.5),focus=None,lens=55): return dict(az=az,el=el,fill=fill,u=u,v=v,f=f,on=on,focus=focus or on,lens=lens)
OPEN=dict(show='open beads lamp',lamp=((.2,.25,0),18),beads=((.06,-.1,0),0)); DESK=dict(show='mushaf beads cup lamp')
# 1. fajr: the question, the sheikh's chair, the phone beside the mushaf
shot('hook',4.55,'fajr',at((-.02,-.27,.245),(-.118,.05,.075),60,(-.10,.03,.08),4.5),at((-.065,-.235,.22),(-.112,.05,.075),60,(-.10,.03,.08),4.5),OPEN,nophone=True,
  say=[(1,0,4.15,.3)],caps=[(.25,4.4,'كام مرة راجعت لوحدك\nوما خدتش بالك إنك غلطت؟','say',1330)])
shot('chair',4.95,('fajr','light',0,.15),at((-.03,-.80,.27),(-.01,.35,.12),40,(-.02,.86,.2),4),at((-.01,-.68,.235),(.02,.3,.105),40,(-.02,.80,.2),4),DESK,
  say=[(1,4.5,9.05,.25)],caps=[(.4,2.9,'شيخك هو اللي بيصحّح لك\nويوجّهك','say',1500),(3.2,4.9,'وبين الدرس والتاني…','say',1500)],scr=[(0,'forgot',3.0,0)])
shot('near',5.3,('fajr','light',.15,.25),ph(-6,7,.52,.52,5),ph(-3,5,.66,.60,6),dict(show='mushaf cup lamp'),
  say=[(1,9.2,14.3,.15)],caps=[(.25,1.7,'إتقان يراجع معاك','say',350),(2.3,5.1,'اقرا براحتك\nوهو يمشي معاك كلمة بكلمة','say',350)],scr=[(0,'forgot',3.0,0),(1.8,'forgot',4.2,1)])
# 2. the forgotten word (Al-Baqarah 104): one reader's own recording leaves a word out; the app marks it; the ayah again, right
f1=TK['forgot']['feed']; X=1.0; t0=.35
shot('listen',8.0,('fajr','light',.25,.4),ph(-4,4,.86,.60,8,on=(.5,.5),focus=(.5,.6)),ph(-1,3,1.0,.56,8,on=(.5,.56),focus=(.5,.6)),dict(show='cup lamp'),size=.8,
  read=[(NUR%'test-033',9.9,27.5,t0)],caps=[(.3,7.8,'هنا القارئ نسي كلمة|'+SIM,'bad',235)],scr=[(0,'forgot',f1[0]+3*(2.5-t0),3)])
shot('follow',9.9,('fajr','light',.4,.6),ph(11,3,1.40,.5,10,on=(.57,.60)),ph(-7,3,1.50,.5,10,on=(.61,.64)),dict(show='cup'),size=.62,
  scr=[(0,'forgot',f1[0]+3*(2.5-t0+8.0),3)])
shot('note',5.75,('fajr','light',.6,.75),ph(-5,-3,1.16,.45,9,on=(.5,.80)),ph(-2,-4,1.22,.43,9,on=(.5,.80)),dict(show='cup'),size=.7,
  say=[(1,14.95,20.4,.2)],caps=[(.3,2.6,'نسيت كلمة؟ هيقول لك فين','say',1490),(2.8,5.6,'عيد الآية على مهلك\nوالعلامة تروح','say',1490)],scr=[(0,'forgot','note',0)])
shot('again',7.6,('light','sunrise',0,.35),at((.05,-.56,.185),(.060,.05,.070),46,(.108,-.015,.09),8),at((.052,-.47,.168),(.076,.05,.076),46,(.108,-.015,.09),8),DESK,
  read=[(NUR%'train-113',2.1,18.8,.35)],caps=[(.3,7.4,'وهنا القراءة الصحيحة|'+SIM,'good',300)],scr=[(0,'forgot',f1[1]+3*(2-.35),3)])
shot('green',9.6,('light','sunrise',.35,.8),ph(-9,3,1.48,.5,10,on=(.60,.60)),ph(8,3,1.38,.5,10,on=(.58,.60)),dict(show='cup'),size=.62,scr=[(0,'forgot',f1[1]+3*(2-.35+7.6),3)])
# 3. tashkeel and tajweed: four readers, four slips the app tells of by itself, each followed by the same reader's right reading; then a clean one
shot('sun',5.35,('sunrise','morning',0,.6),at((.05,-.74,.25),(.0,.3,.10),40,(-.10,.05,.09),6),at((.06,-.64,.225),(.02,.3,.10),40,(.108,-.015,.09),6),dict(show='open beads',open=((-.12,.05,0),0),beads=((-.02,-.17,0),0)),
  say=[(1,20.6,25.5,.2)],caps=[(.3,2.4,'وكمان التشكيل والتجويد','say',1500),(2.5,5.2,'يعلّم لك على الكلمة\nويكتب لك السبب','say',1500)],scr=[(0,'iqlab',3.2,0)])
def take(k,user,rule,w,g,look,label,side,env,uv):
    n=TK[k]; f=n['feed']; lead=.3; say=lambda t:(WA%(user,rule,'incorrect'),w[0],w[1],t); dw=max(w[1]-w[0],n['film_note']-w[0])+lead+.15
    shot(k+'_a',dw,look,ph(9*side,4,.92,.61,9,focus=uv),ph(5*side,3,1.04,.58,9,focus=uv),env,size=.8,read=[say(lead)],caps=[(.15,dw-.05,f'هنا غلطة: {label}|'+SIM,'bad',290)],scr=[(0,k,f[0]+3*(2.5+w[0]-lead),3)])
    shot(k+'_n',2.7,look,ph(-6*side,2,.90,.50,10,on=(.5,.60)),ph(-3*side,-2,1.12,.52,10,on=(.5,.74)),env,size=.7,scr=[(0,k,'note',0)])
    dg=g[1]-g[0]+lead+.75
    shot(k+'_g',dg,look,ph(-9*side,4,1.04,.58,9,focus=uv),ph(-5*side,3,.94,.60,9,focus=uv),env,size=.8,read=[(WA%(user,rule,'correct'),g[0],g[1],lead)],caps=[(.15,dg-.1,'وهنا القراءة الصحيحة|'+SIM,'good',290)],scr=[(0,k,f[1]+3*(2+g[0]-lead),3)])
MOR=dict(show='open cup',open=((-.16,.10,0),8)); NOON=dict(show='books cup',books=((.0,.24,0),8))
take('iqlab','03','Iqlab__T4_2',(.68,5.1),(.55,5.95),'morning','الإقلاب',1,MOR,(.5,.25))
take('ikhfa2','15','Ikhfa__T6_1',(.58,4.75),(.87,5.25),'morning','الإخفاء',-1,MOR,(.5,.25))
take('idgham1','10','Idgham_Ghunnah__T8_1',(.62,5.37),(.66,6.65),'noon','الإدغام',1,NOON,(.5,.35))
take('madd1','09','Mad_Tabeei__T1_3',(.58,4.75),(1.2,4.75),'noon','مدّ زايد عن حقه',-1,NOON,(.5,.25))
f=TK['clean2']['feed']; shot('clean',7.7,'noon',hold=2.125,a=ph(8,4,.92,.61,9,focus=(.5,.5)),b=ph(2,3,1.06,.56,9,focus=(.5,.5)),env=NOON,size=.8,read=[(WA%('15','Idgham_Shafawi__T10_3','correct'),.6,6.4,.3)],caps=[(.15,9.65,'وتلاوة صحيحة: ولا علامة|'+SIM,'good',290)],scr=[(0,'clean2',f[0]+3*(2.5+.6-.3),3)])
# 4. from memory
shot('hide',5.3,'noon',ph(-12,5,.66,.60,6),ph(-7,4,.80,.61,7),NOON,size=.9,say=[(1,25.6,30.6,.15)],caps=[(.25,1.9,'عايز تسمّع من حفظك؟','say',315),(2.2,5.1,'اخفي الآيات، وكل آية\nتظهر بعد ما تقراها','say',315)],scr=[(0,'hide97',3.0,0)])
shot('hide_r',10.4,'noon',ph(-7,4,.92,.61,8,focus=(.5,.5)),ph(0,3,1.06,.56,8,focus=(.5,.5)),NOON,size=.8,read=[(WA%('12','Idgham_Shafawi__T10_3','correct'),.75,8.75,.3)],caps=[(.15,7.6,'تسميع من الحفظ|'+SIM,'good',290)],scr=[(0,'hide97',('feed',2.5+.75-.3),3)])
shot('yours',5.0,'noon',ph(10,8,.50,.54,5),ph(6,6,.58,.56,5),dict(show='mushaf cup beads'),say=[(1,30.95,38.42,.2)],caps=[(.3,1.9,'صوتك بيفضل على موبايلك','say',315),(2.1,4.9,'التطبيق بيساعدك\nوممكن يغلط','say',315)],scr=[(0,'home',2.0,1)])
shot('sheikh',3.1,'noon',at((.0,-.66,.27),(-.01,.35,.055),40,(-.02,.80,.15),5),at((-.01,-.60,.26),(-.015,.35,.055),40,(-.02,.80,.15),5),dict(show='open',open=((-.05,.0,0),0)),nophone=True,caps=[(.2,3.0,'والكلمة الأخيرة\nدايمًا لشيخك','say',1500)])
# 5. the sections: the second file runs on without a stop
P2=len(S); BK=dict(show='books cup',books=((.0,.22,0),8),cup=((.26,.10,0),40)); QK=dict(show='open cup',open=((-.17,.12,0),8))
shot('quran',3.75,'noon',ph(12,6,.66,.60,6),ph(7,5,.76,.62,6),QK,say=[(2,0,47.2,.15)],caps=[(.2,1.3,'القرآن','tag',330),(1.4,3.6,'المصحف كامل برواية حفص','say',315)],scr=[(0,'pages',3.4,3)])
shot('tafsir',3.3,'noon',ph(-10,4,.80,.62,7),ph(-6,4,.88,.62,7),QK,caps=[(.05,3.2,'التفسير، والإعراب، والبحث','say',315)],scr=[(0,'pages',35.9,3),(1.2,'pages',53.6,3),(2.25,'find',11.4,3)])
shot('reader',5.1,'noon',ph(9,5,.72,.61,6),ph(4,4,.82,.62,6),QK,caps=[(.1,2.0,'اسمع القارئ اللي بتحبه','say',315),(2.1,4.9,'وكرّر الآية لحد ما تثبت','say',315)],scr=[(0,'lset',5.2,3)])
shot('hadith',4.1,('noon','maghrib',0,.25),ph(-13,6,.66,.60,6),ph(-8,5,.78,.62,6),BK,caps=[(.1,.95,'الحديث','tag',330),(1.1,4.0,'الكتب التسعة\nوالأربعين النووية','say',315)],scr=[(0,'nine',.6,2.5)])
shot('sharh',4.0,('noon','maghrib',.25,.5),ph(8,4,.80,.62,7),ph(3,4,.88,.62,7),BK,caps=[(.1,3.9,'الشروح، والتخريج\nوتراجم الرواة','say',315)],scr=[(0,'tabs',2,1),(1.35,'tabs',6.1,3),(2.35,'tabs',26.6,3)])
shot('mosque',3.5,'maghrib',at((.03,-.62,.12),(.06,.3,.17),38,(.5,.5),9),at((.05,-.52,.12),(.06,.3,.175),37,(.5,.5),10),dict(show='mushaf beads far'),caps=[(.2,1.0,'الصلاة','tag',1500),(1.1,3.4,'مواقيت بلدك\nحتى من غير نت','say',1500)],scr=[(0,'count',1,1)])
shot('prayer',2.35,'maghrib',ph(9,4,.80,.62,7),ph(5,4,.86,.62,7),dict(show='beads'),caps=[(.05,2.3,'الأذان، وعدّاد للصلاة الجاية','say',315)],scr=[(0,'count',5,1)])
shot('qibla',2.0,'maghrib',ph(-8,5,.76,.62,7),ph(-4,4,.86,.62,7),dict(show='beads'),caps=[(.05,1.9,'واتجاه القبلة','say',315)],scr=[(0,'qibla',4.2,3)])
shot('adhkar',3.6,('maghrib','night',.75,1),ph(-6,12,.66,.60,6),ph(-3,9,.78,.62,6),dict(show='beads lamp',beads=((.09,-.1,0),20)),caps=[(.1,.9,'الأذكار','tag',330),(1.0,3.5,'أذكار حصن المسلم\nبتعدّها بلمسة','say',315)],scr=[(0,'adhkar',24.4,3)])
shot('tasbih',2.15,'night',ph(7,12,.72,.60,6),ph(4,10,.80,.62,6),dict(show='beads lamp',beads=((.09,-.1,0),20)),caps=[(.05,2.1,'والمسبحة','say',315)],scr=[(0,'tasbih',4.6,3)])
shot('home',5.9,'night',ph(-12,5,.64,.60,6),ph(-5,4,.80,.62,6),dict(show='cup lamp'),caps=[(.1,1.0,'الرئيسية','tag',330),(1.1,5.7,'وِرد يومك قدامك:\nتلاوة، وحفظ، ومراجعة','say',315)],scr=[(0,'home',3.2,2.3)])
shot('tasks',1.45,'night',ph(6,4,.80,.62,7),ph(4,4,.84,.62,7),dict(show='cup lamp'),caps=[(.05,1.4,'ومهامك كمان','say',315)],scr=[(0,'home',25.6,1)])
shot('widget',2.6,'night',ph(-8,5,.70,.60,6),ph(-4,4,.82,.62,6),dict(show='cup lamp'),caps=[(.05,2.5,'الصلاة الجاية\nعلى شاشة موبايلك','say',315)],scr=[(0,'widget',1,.6)])
shot('drive',3.9,'night',ph(8,5,.76,.61,6),ph(3,4,.84,.62,6),dict(show='cup lamp'),caps=[(.1,3.6,'تقدّمك محفوظ\nبنسخة على جوجل درايف','say',315)],scr=[(0,'backup',3.0,3)])
# 6. a new dawn: the phone off, the mushaf open, back to the sheikh
shot('off',2.3,('fajr','light',.6,.9),ph(-8,8,.44,.55,5),ph(-6,8,.42,.55,5),dict(show='open',open=((-.17,.06,0),0)),say=[(3,0,10.0,.15)],caps=[(.2,2.15,'وفي الآخر\nاقفل الموبايل','say',315)],scr=[(0,'home',2.0,1)],off=1.0)
shot('open',1.75,('light','sunrise',.3,.7),at((-.12,-.31,.31),(-.12,.05,.07),50,(-.12,.04,.08),6),at((-.12,-.29,.30),(-.12,.05,.075),50,(-.12,.04,.08),6),dict(show='open'),nophone=True,caps=[(.05,1.7,'افتح مصحفك','say',1500)])
shot('back',2.75,('light','sunrise',.8,1),at((-.02,-.50,.34),(-.02,.35,.02),40,(-.02,.0,.09),7),at((-.02,-.62,.31),(-.02,.45,.05),40,(-.02,.3,.12),7),dict(show='open',open=((-.02,-.02,0),0)),nophone=True,caps=[(.05,2.7,'وارجع لشيخك\nوإنت مستعد','say',1500)])
shot('card',7.2,('sunrise','morning',0,.35),at((-.02,-.62,.31),(-.02,.45,.12),40,(-.02,-.3,.1),2.0),at((-.02,-.70,.33),(-.02,.45,.13),40,(-.02,-.42,.1),1.6),dict(show='open',open=((-.02,-.02,0),0)),nophone=True,card=1)
FIX=('follow','again','green','iqlab_n','ikhfa2_n','idgham1_n','madd1_n')
SHOTS=S; FPS=24; t=0
pt=0
for s in S: s['t'],s['pt'],s['d0']=t,pt,s['d']; pt+=round(s['d0']*24)/24; s['d']+=s.get('hold',0); t+=round(s['d']*24)/24  # pt: the shot's place among the rendered frames; hold: seconds its last frame stays
T=t
def frames(part):
    L=[]
    for s in S:
        a=round(s['pt']*24); b=round((s['pt']+s['d0'])*24)-1; F=sorted(set(list(range(a,b,4))+[b])); L+=[(n,s,(n-a)/(b-a)) for n in F]
    if part=='mid': return [min((l for l in L if l[1] is s),key=lambda l:abs(l[2]-.6)) for s in S]
    if part.startswith('n:'): return [min((l for l in L if l[1]['name']==x),key=lambda l:abs(l[2]-y)) for x,y in((q.split('@')[0],float(q.split('@')[1])) for q in part[2:].split(','))]
    if part.startswith('r:'): i,k=map(int,part[2:].split('/')); R=[l for j,l in enumerate(L) if j%20 in(0,1,5,7,13,18,19)]; return [l for j,l in enumerate(R) if j%k==i]
    if part.startswith('x:'): i,k=map(int,part[2:].split('/')); R=[l for l in L if l[1]['name'] in FIX]; return [l for j,l in enumerate(R) if j%k==i]
    i,k=map(int,part.split('/')); return [l for j,l in enumerate(L) if j%k==i]
if __name__=='__main__':
    for s in S: print(f"{s['t']:7.2f} {s['d']:5.2f} {s['name']}")
    print('total',round(T,2),'plates',len(frames('0/1')))
