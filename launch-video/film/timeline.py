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
# --- the sample: the opening, a madd slip and its right reading, a clean ayah, and the join between two sections
CAMERA+=[(0,'mushaf'),(3.0,'mushaf'),(9.4,'read')]; LIGHT+=[(-7,'fajr'),(5,'light'),(11,'sunrise'),(17,'morning'),(26,'noon')]
SAY+=[(1,4.4,14.35,.45)]; CAPS+=[(.6,3.05,'شيخك هو اللي بيصحّح لك\nويوجّهك','say',1500),(3.45,5.0,'وبين الدرس والتاني…','say',1500),(5.35,6.5,'إتقان يراجع معاك','say',1500),(7.5,10.4,'اقرا براحتك|وهو يمشي معاك كلمة بكلمة','calm',204)]
SCREEN+=[(0,('madd1',10,0),0)]
t=11.2; f=WA%('09','Mad_Tabeei__T1_3','incorrect'); e=reading(t,f,.6,4.85,'madd1_incorrect',('madd1',10,0),[(2,('madd1',25.1,0)),(3,('madd1',26.05,0))],None)
SCREEN.append((e+.12,('madd1',26.2,3,29.4),.1)); NOTES.append((e+1.0,e+4.0,('madd1',29.4),(42,2010,1038,2148))); CAPS.append((t-.35,e+4.15,'هنا غلطة: مدّ زايد عن حقه|'+SIM,'bad',204))
t=e+5.0; f=WA%('09','Mad_Tabeei__T1_3','correct'); SCREEN.append((e+4.1,('madd1',32,0),.4)); e=reading(t,f,1.1,4.85,'madd1_correct',('madd1',32,0),[(0,('madd1',43.65,0)),(1,('madd1',44.55,0)),(2,('madd1',48.35,0)),(3,('madd1',49.4,0))],('madd1',62.4,0)); CAPS.append((t-.35,e+.75,'وهنا القراءة الصحيحة|'+SIM,'good',204))
t=e+2.0; f=WA%('12','Idgham_Shafawi__T10_3','correct'); SCREEN.append((e+.75,('shaf12',46,0),'page')); e=reading(t,f,.7,8.75,'clean12',('shaf12',46,0),[(i,('shaf12',m,0)) for i,m in enumerate((52.65,54.5,61.2,63.1,65,66,69.8,72.7,73.7))],('shaf12',104.3,0)); CAPS.append((t-.35,e+.8,'وتلاوة صحيحة: ولا علامة|'+SIM,'good',204)); CLEAN_END=e
t=e+1.25; CAMERA+=[(e-.1,'read'),(e+3.1,'room')]; SAY+=[(2,8.85,16.35,t)]; CAPS+=[(t+.35,t+2.6,'وكرّر الآية لحد ما تثبت','say',290),(t+3.5,t+4.5,'الحديث','tag',290),(t+4.65,t+7.35,'الكتب التسعة\nوالأربعين النووية','say',270)]
SCREEN+=[(t-.35,('lset',11.2,3,16),'page'),(t+2.95,('glide','nine',.6,10.4,128,2120,.45,4.7),'page')]; LIGHT+=[(t+.5,'noon'),(t+9.5,'maghrib')]; T=round(t+8.0,2); JOIN=t
BED=[('405054',-37,[(0,1),(10.5,1),(14,.35),(T-2,.35),(T,.1)]),('431748',-42,[(0,0),(11,0),(13,1),(T-1.5,1),(T,.2)])]   # the room: dawn air, then a far morning
SCREEN.sort(key=lambda s:s[0]); N=round(T*FPS)
def plates():
    """which frames are truly rendered: close together where the camera travels, further apart where it only drifts"""
    L=[];n=0
    while n<N:
        L.append(n); s=n/FPS; mv=any(a-.3<s<b+.1 and p!=q for (a,p),(b,q) in zip(CAMERA,CAMERA[1:])); big=mv and any(a-.3<s<b+.1 and {p,q}!={'read','room'} and p!=q for (a,p),(b,q) in zip(CAMERA,CAMERA[1:])); n+=4 if big else 8 if mv else 16
    return L+[N-1] if L[-1]!=N-1 else L
if __name__=='__main__': print('length',T,'plates',len(plates()),'clean ends',round(CLEAN_END,2),'join',round(JOIN,2)); [print(round(s[0],2),s[1:]) for s in SCREEN]
