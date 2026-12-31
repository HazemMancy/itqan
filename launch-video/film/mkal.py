import json,re,unicodedata
Q={}
for l in open('/home/claude/itqan/app/src/main/assets/quran/quran-uthmani.txt',encoding='utf8'):
    p=l.rstrip('\n').split('|')
    if len(p)==3: Q[int(p[0]),int(p[1])]=p[2]
def plain(s):
    s=s.replace('ٱ','ا').replace('ٰ','ا').replace('ۥ','').replace('ۦ',''); s=''.join(c for c in unicodedata.normalize('NFC',s) if not(unicodedata.combining(c)) and c not in 'ـۖۗۚۛۜ'); return ' '.join(w for w in s.split() if re.search('[ء-ي]',w))
WA='/home/claude/walaw-aya/user-study-recordings/user_%s/Tajweed__%s__%s.wav'; J=[]
def add(n,f,a,b,k,drop=None):
    t=plain(Q[k]).split(); t=[w for i,w in enumerate(t) if i!=drop]; J.append([n,f,a,b,' '.join(t)])
import soundfile as sf
for n,u,r,k in [('iqlab','03','Iqlab__T4_2',(90,2)),('ikhfa2','15','Ikhfa__T6_1',(80,2)),('idgham08','08','Idgham_Ghunnah__T8_1',(83,10)),('idgham13','13','Idgham_Ghunnah__T8_1',(83,10)),('idgham10','10','Idgham_Ghunnah__T8_1',(83,10)),('madd1','09','Mad_Tabeei__T1_3',(103,2))]:
    for s in('incorrect','correct'): f=WA%(u,r,s); add(n+'_'+s,f,0,sf.info(f).duration,k)
for u in('12','03','04','07'): f=WA%(u,'Idgham_Shafawi__T10_3','correct'); add('clean'+u,f,0,sf.info(f).duration,(97,4))
add('forgot_right','/tmp/w/nur/train-113.flac',2.1,18.8,(2,104)); add('forgot_all','/tmp/w/nur/test-033.flac',9.9,27.5,(2,104))
json.dump(J,open('al.json','w'),ensure_ascii=False); [print(j[0],j[4]) for j in J if 'corr' not in j[0] or '_correct' in j[0]]
