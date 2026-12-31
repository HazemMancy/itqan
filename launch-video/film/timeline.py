"""What happens when, in seconds of the film: one list for the camera, the light, the app's screen, the words and the sound."""
import json,os
FPS=60; WA='/home/claude/walaw-aya/user-study-recordings/user_%s/Tajweed__%s__%s.wav'; SIM='محاكاة بتسجيل حقيقي لقارئ'
CAMERA=[];LIGHT=[];SCREEN=[];CAPS=[];SAY=[];READ=[];NOTES=[]
AL=json.load(open(os.path.dirname(os.path.abspath(__file__))+'/words.json'))   # when each word of a reading is said, in the file's own seconds
LAG=.14  # the page answers this long after a word begins
def reading(t,file,a,b,key,first,looks,end,cross=.45):
    """a reading heard from t: `looks` are (word number, moment of the recording that shows the page at that word); `end` the look once the last word is over"""
    k,wd=AL[key]; READ.append((file,a,b,t)); w=lambda i:t+wd[i][1]-a; SCREEN.append((t-.45,first,cross)); [SCREEN.append((w(i)+LAG,m,.16)) for i,m in looks]
    e=t+wd[-1][2]-a; SCREEN.append((e+.10,end,.22)) if end else None; return e
# --- the whole film. now: the second the next thing starts at
NUR='/tmp/w/nur/%s.flac'; RECT=(42,2010,1038,2148); READY=[]
def say(f,a,b,t): SAY.append((f,a,b,t)); return t+b-a
def slip(t,file,a,b,key,first,looks,mark,label,hold=3.0,note_at=1.0):   # a slip, the app's mark, its note
    e=reading(t,file,a,b,key,first,looks,None); SCREEN.append((e+.12,mark,('squeeze',.5))); NOTES.append((e+note_at,e+note_at+hold,(mark[0],mark[3]),RECT)); CAPS.append((t-.35,e+note_at+hold+.15,f'هنا غلطة: {label}|'+SIM,'bad',204)); return e+note_at+hold
def right(t,file,a,b,key,first,looks,end,label='وهنا القراءة الصحيحة'):
    if label=='وهنا القراءة الصحيحة': SCREEN.append((t-.9,first,('squeeze',.42)))
    e=reading(t,file,a,b,key,first,looks,end); CAPS.append((t-.35,e+.75,label+'|'+SIM,'good',204)); return e
# 1. dawn: the question, the sheikh's chair, the glide to the phone
CAMERA+=[(0,'mushaf'),(7.4,'mushaf'),(13.8,'read')]; LIGHT+=[(-9,'fajr'),(9,'light')]
say(1,0,4.15,.3); say(1,4.4,14.35,4.75); CAPS+=[(.3,4.3,'كام مرة راجعت لوحدك\nوما خدتش بالك إنك غلطت؟','say',1500),(4.95,7.35,'شيخك هو اللي بيصحّح لك\nويوجّهك','say',1500),(7.75,9.3,'وبين الدرس والتاني…','say',1500),(9.65,10.8,'إتقان يراجع معاك','say',1500),(11.8,14.7,'اقرا براحتك|وهو يمشي معاك كلمة بكلمة','calm',204)]
SCREEN+=[(0,('forgot',10,0),0)]
# 2. the forgotten word
t=15.5; f=NUR%'test-033'; K='forgot_skip'; m=lambda x:('forgot',x,0)
e=reading(t,f,9.9,27.5,K,m(10),[(2,m(24.4)),(3,m(28.2)),(4,m(30.1)),(5,m(34.9)),(6,m(39.8)),(7,m(44.5)),(8,m(48.4)),(9,m(56.1)),(10,m(59.95))],None)
g=t+AL[K][1][8][1]-9.9; SCREEN.append((g+.95,('forgot',50.6,2.2,53),('squeeze',.5))); CAPS.append((t-.35,e+.6,'هنا القارئ نسي كلمة|'+SIM,'bad',204))
n=e+.9; NOTES.append((e+.5,n+5.3,('forgot',60),RECT)); say(1,14.95,20.4,n); CAPS+=[(n+.1,n+2.5,'نسيت كلمة؟|هيقول لك فين','calm',204),(n+2.7,n+5.4,'عيد الآية على مهلك|والعلامة تروح','calm',204)]
t=n+6.7; LIGHT+=[(t,'light'),(t+12,'sunrise')]; e=right(t,NUR%'train-113',2.1,18.8,'forgot_right',m(70),[(i,m(x)) for i,x in enumerate((78.8,80.6,83.5,86.4,88.3,91.2,95,99.8,102.7,110.4,115.2,119))],m(127.7))
# 3. tashkeel and tajweed
n=e+1.3; say(1,20.6,25.5,n); CAPS+=[(n+.05,n+2.2,'وكمان التشكيل والتجويد|','calm',204),(n+2.4,n+5.0,'يعلّم لك على الكلمة|ويكتب لك السبب','calm',204)]; SCREEN.append((n+1.6,('iqlab',10,0),'page')); LIGHT+=[(n+2,'sunrise'),(n+14,'morning')]; t=n+5.7
def pair(t,k,u,rule,w,g,key,l1,mark,clear,l2,green,label,next_):
    q=lambda x:(k,x,0); e=slip(t,WA%(u,rule,'incorrect'),*w,key+'_incorrect',q(10),[(i,q(x)) for i,x in l1],(k,mark[0],3,mark[1]),label); e=right(e+1.05,WA%(u,rule,'correct'),*g,key+'_correct',q(clear),[(i,q(x)) for i,x in l2],q(green)); SCREEN.append((e+.75,next_,'page')); return e+1.95
t=pair(t,'iqlab','03','Iqlab__T4_2',(.6,5.2),(1.0,6.1),'iqlab',[(2,24.6),(3,26.3)],(26.9,29.9),31,[(0,44.6),(1,45.4),(2,49.2),(3,52.1)],56.6,'الإقلاب',('ikhfa2',10,0))
t=pair(t,'ikhfa2','15','Ikhfa__T6_1',(.5,5.12),(.75,5.38),'ikhfa2',[],(25.45,29),30.5,[(1,42),(2,49.4)],61.6,'الإخفاء',('idgham13',10,0)); LIGHT+=[(t,'morning'),(t+14,'noon')]
t=pair(t,'idgham13','13','Idgham_Ghunnah__T8_1',(1.3,6.4),(1.5,6.5),'idgham13',[],(25.4,28.4),30.5,[(0,42.5),(1,45.2),(2,48.1)],61.3,'الإدغام',('madd1',10,0))
t=pair(t,'madd1','09','Mad_Tabeei__T1_3',(.6,4.85),(1.1,4.85),'madd1',[(2,25.1),(3,26.05)],(27.45,29.4),32,[(0,43.65),(1,44.55),(2,48.35),(3,49.4)],62.4,'مدّ زايد عن حقه',('shaf12',46,0))
e=right(t,WA%('12','Idgham_Shafawi__T10_3','correct'),.7,8.75,'clean12',('shaf12',46,0),[(i,('shaf12',x,0)) for i,x in enumerate((52.65,54.5,61.2,63.1,65,66,69.8,72.7,73.7))],('shaf12',104.3,0),'وتلاوة صحيحة: ولا علامة')
# 4. from memory
n=e+1.3; SCREEN.append((e+.75,('hide07',8,0),'page')); say(1,25.6,30.6,n); CAPS+=[(n+.3,n+1.95,'عايز تسمّع من حفظك؟|','calm',204),(n+2.1,n+5.05,'اخفي الآيات|وكل آية تظهر بعد ما تقراها','calm',204)]
t=n+5.7; f=WA%('07','Idgham_Shafawi__T10_3','correct'); e=reading(t,f,.9,11.1,'clean07',('hide07',20,0),[(2,('hide07',30,0)),(8,('hide07',46,0))],None); CAPS.append((t-.35,e+1.1,'تسميع من الحفظ|'+SIM,'good',204))
# 5. the phone among its room, and every section on it; the light goes from noon to night
t=e+1.2; CAMERA+=[(e+.2,'read'),(e+3.6,'room')]; SCREEN.append((t+.75,('home',2,1,4),'page')); say(1,30.95,38.42,t); CAPS+=[(t+.35,t+1.9,'صوتك بيفضل على موبايلك','say',290),(t+2.1,t+4.6,'التطبيق بيساعدك\nوممكن يغلط','say',270),(t+4.9,t+7.5,'والكلمة الأخيرة\nدايمًا لشيخك','say',270)]
t=t+7.75; P2=t; say(2,0,47.2,t); LIGHT+=[(t+10,'noon'),(t+22,'maghrib'),(t+27,'maghrib'),(t+35,'night')]
for a,b,x,k,y in ((.05,1.2,'القرآن','tag',290),(1.25,3.6,'المصحف كامل برواية حفص','say',290),(3.65,6.8,'التفسير، والإعراب، والبحث','say',290),(7.0,8.75,'اسمع القارئ اللي بتحبه','say',290),(8.95,11.6,'وكرّر الآية لحد ما تثبت','say',290),(12.35,13.3,'الحديث','tag',290),(13.4,16.15,'الكتب التسعة\nوالأربعين النووية','say',270),(16.4,20.0,'الشروح، والتخريج\nوتراجم الرواة','say',270)): CAPS.append((t+a,t+b,x,k,y))
st=lambda k,x:(k,x,0)
SCREEN+=[(t+x,m,c) for x,m,c in ((-.35,('swipe','pages',3.4,7.5,290,2190,1.75,1.15),'page'),(2.95,('swipe','pages',7.5,12.1,290,2190,.1,.9),0),
 (3.75,st('pages',35.5),'page'),(4.85,st('pages',54.3),.35),(5.75,st('find',13),'page'),(6.95,st('lset',5.0),'page'),(7.75,st('lset',11.5),.45),
 (12.1,('glide','nine',.6,10.4,128,2120,.5,3.7),'page'),(16.45,st('tabs',2.5),'page'),(17.75,st('tabs',8.6),.35),(18.6,st('tabs',30.5),.35),
 (20.2,('count',1,1,6),'page'),(26.05,('qibla',7.2,1.7,10.4),'page'),(27.9,('adhkar',24.4,3),'page'),(31.85,('tasbih',4.6,3),'page'),
 (34.0,('glide','home',3.2,9.6,128,2120,1.6,3.6),'page'),(39.6,('home',25.6,1),'page'),(41.1,st('widget',2),'page'),(43.6,st('backup',9),'page'))]
CAPS+=[(t+a,t+b,x,k,y) for a,b,x,k,y in ((20.5,21.3,'الصلاة','tag',290),(21.45,23.55,'مواقيت بلدك\nحتى من غير نت','say',270),(23.75,26.1,'الأذان، وعدّاد للصلاة الجاية','say',290),(26.3,27.7,'واتجاه القبلة','say',290),
 (28.1,29.05,'الأذكار','tag',290),(29.2,31.9,'أذكار حصن المسلم\nبتعدّها بلمسة','say',270),(32.1,33.7,'والمسبحة','say',290),(34.2,35.2,'الرئيسية','tag',290),(35.35,39.35,'وِرد يومك قدامك:\nتلاوة، وحفظ، ومراجعة','say',270),
 (39.85,41.0,'ومهامك كمان','say',290),(41.35,43.45,'الصلاة الجاية\nعلى شاشة موبايلك','say',270),(43.9,47.1,'تقدّمك محفوظ\nبنسخة على جوجل درايف','say',270))]
# 6. a new dawn: the phone goes dark, and the way back to the mushaf and the sheikh's chair
E=t+47.55; say(3,0,2.2,E); OFF=E+1.75; say(3,2.4,3.7,E+4.0); say(3,3.9,6.4,E+6.6); say(3,6.7,10,E+10.3); LIGHT+=[(E-.5,'night'),(E+4.5,'light'),(E+10,'sunrise'),(E+17,'morning')]
CAMERA+=[(E+2.1,'room'),(E+8.9,'sheikh')]; CAPS+=[(E+.1,E+1.95,'وفي الآخر\nاقفل الموبايل','say',270),(E+4.0,E+5.5,'افتح مصحفك','say',1500),(E+6.6,E+9.4,'وارجع لشيخك\nوإنت مستعد','say',1500)]
CARD=E+9.9; T=round(CARD+7.4,2); N=round(T*FPS)
BED=[('405054',-37,[(0,1),(READ[0][3]-1,1),(P2,.35),(P2+30,.3),(E,.3),(E+4,1),(T-1.5,1),(T,.1)]),('431748',-42,[(0,0),(P2-9,0),(P2-7,1),(P2+20,1),(P2+27,0),(E+4,0),(E+8,1),(T,.4)]),('275640',-41,[(0,0),(P2+22,0),(P2+30,1),(E,1),(E+3,0),(T,0)])]
SCREEN.sort(key=lambda s:s[0]); LIGHT.sort(key=lambda s:s[0]); CAMERA.sort(key=lambda s:s[0])
def plates():
    """which frames are truly rendered: close together where the camera travels, further apart where it only drifts"""
    L=[];n=0
    while n<N:
        L.append(n); s=n/FPS; mv=any(a-.3<s<b+.1 and p!=q for (a,p),(b,q) in zip(CAMERA,CAMERA[1:])); big=mv and any(a-.3<s<b+.1 and {p,q}!={'read','room'} and p!=q for (a,p),(b,q) in zip(CAMERA,CAMERA[1:])); n+=4 if big else 8 if mv else 32
    return L+[N-1] if L[-1]!=N-1 else L
if __name__=='__main__': print('length',T,'plates',len(plates()),'sections',round(P2,2),'end',round(E,2)); [print(round(s[0],2),s[1:]) for s in SCREEN]
