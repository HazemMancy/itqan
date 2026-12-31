"""The film's sound: Hazem's narration, the readers' recordings, and the room through its day, very low. No music. Nothing under recitation.  mix.py OUT.wav"""
import sys,subprocess,numpy as np,os; from plan import SHOTS,T
SR=48000; SD='/mnt/project-files/itqan/launch-video/film/sounds/'; NA='/tmp/w/na/%d.wav'
_w={}
def load(f,ss=0,to=None,af='anull'):
    if (f,af) not in _w: _w[f,af]=np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i',f,'-af',af,'-ar',str(SR),'-ac','1','-f','f32le','-'],capture_output=True,check=True).stdout,np.float32)
    x=_w[f,af][int(ss*SR):int(to*SR) if to else None]; assert len(x)>SR*.1,(f,ss,to); return x.copy()
def lufs(x):
    if len(x)<SR: x=np.tile(x,int(np.ceil(SR/len(x))))
    r=subprocess.run(['ffmpeg','-hide_banner','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-af','ebur128','-f','null','-'],input=x.astype(np.float32).tobytes(),capture_output=True).stderr.decode(); return float(r.split('I:')[-1].split('LUFS')[0])
def edge(x,a=.02,b=.06): n,m=int(a*SR),int(b*SR); x=x.copy(); x[:n]*=np.linspace(0,1,n); x[-m:]*=np.linspace(1,0,m); return x
N=int(T*SR); Z=lambda:np.zeros(N+4*SR,np.float32); voice,rec,bed=Z(),Z(),Z()
def put(b,x,t): i=int(t*SR); x=x[:len(b)-i]; b[i:i+len(x)]+=x
AF='highpass=f=70,acompressor=threshold=-22dB:ratio=2.2:attack=8:release=140,equalizer=f=3200:t=q:w=1.1:g=1.2'
SAY=[(f,a,b,s['t']+t) for s in SHOTS for f,a,b,t in s.get('say',[])]; READ=[(f,a,b,s['t']+t) for s in SHOTS for f,a,b,t in s.get('read',[])]
G={k:10**((-17-lufs(load(NA%k,af=AF)))/20) for k in{x[0] for x in SAY}}  # one level for a whole file, so the lines keep their own weight
for f,a,b,t in SAY:
    x=load(NA%f,a,b,AF); put(voice,edge(x)*G[f],t)
for f,a,b,t in READ: x=load(f,a,b,'highpass=f=60'); put(rec,edge(x*10**((-18-lufs(x))/20),.12,.22),t)
def loop(f,l,af='highpass=f=90,lowpass=f=9000'):
    x=load(SD+f+'.wav',af=af); x=np.r_[x[:int(6.4*SR)],x[int(8.6*SR):]] if f=='405054' else x; k=min(3*SR,len(x)//4); q=x[:-k].copy(); q[:k]=q[:k]*np.sqrt(np.linspace(0,1,k))+x[-k:]*np.sqrt(np.linspace(1,0,k)); q=np.tile(q,int(np.ceil((N+4*SR)/len(q))))[:N+4*SR]; return q*10**((l-lufs(q))/20)
at={s['name']:s['t'] for s in SHOTS}; TT=np.arange(N+4*SR)/SR
def ramp(P): return np.interp(TT,*zip(*P)).astype(np.float32)
bed+=loop('405054',-37)*ramp([(0,1),(at['sun'],1),(at['sun']+3,.35),(at['mosque'],.35),(at['adhkar'],.3),(at['off']-1,.3),(at['off']+.6,1),(T-2,1),(T,.2)])
bed+=loop('431748',-42)*ramp([(0,0),(at['sun'],0),(at['sun']+1.5,1),(at['hadith'],1),(at['mosque'],.3),(at['adhkar'],0),(at['open'],0),(at['open']+1,1),(T,.6)])
bed+=loop('275640',-41)*ramp([(0,0),(at['mosque'],0),(at['adhkar']+1,1),(at['off']-.5,1),(at['off']+.5,0),(T,0)])
quiet=np.ones(N+4*SR,np.float32)
for f,a,b,t in READ: quiet=np.minimum(quiet,np.interp(TT,[t-.35,t-.05,t+b-a+.1,t+b-a+.7],[1,0,0,1]).astype(np.float32))
bed=np.where(quiet<=0,0,bed).astype(np.float32); quiet=np.convolve(quiet,np.ones(960)/960,'same').astype(np.float32); bed*=quiet
click=load(SD+'422649.wav'); click=click[max(0,np.abs(click).argmax()-2400):][:int(.5*SR)]; click=edge(click*(10**(-30/20)/np.abs(click).max()),.005,.2); put(bed,click,at['off']+.98)
def limit(x,db,rel=90): return np.frombuffer(subprocess.run(['ffmpeg','-v','error','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-af',f'aresample=192000,alimiter=limit={10**(db/20):.4f}:attack=4:release={rel}:level=0:latency=1,aresample={SR}','-f','f32le','-'],input=x.astype(np.float32).tobytes(),capture_output=True,check=True).stdout,np.float32).copy()
pv,pr=np.abs(voice).max(),np.abs(rec).max(); voice,rec,bed=limit(voice,-2.2),limit(rec,-2.2),limit(bed*8,-9)/8; M=min(len(voice),len(rec),N); voice,rec,bed=voice[:M],rec[:M],bed[:M]
P=np.abs(bed); q=int(P.argmax()); print('loudest moment of the room',round(q/SR,2),round(20*np.log10(P.max()),1),'dB')
mix=(voice+rec+bed); k=int(.8*SR); mix[-k:]*=np.linspace(1,0,k); pk=max(pv,pr)
subprocess.run(['ffmpeg','-v','error','-y','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-ac','2','-c:a','pcm_s16le',sys.argv[1]],input=mix.tobytes(),check=True)
print('whole',lufs(mix),'peak',round(20*np.log10(np.abs(mix).max()),1),'before limiter',round(20*np.log10(pk),1))
for n,x in(('voice',voice),('recitation',rec),('room',bed)): print(n,lufs(x),'peak',round(20*np.log10(np.abs(x).max()),1))
ov=[(f,round(t,1)) for f,a,b,t in SAY for g,c,d,u in READ if t<u+d-c and u<t+b-a]; print('narration over recitation:',ov)
for f,a,b,t in READ: i,j=int((t+.1)*SR),int((t+b-a-.1)*SR); print(os.path.basename(f)[:44],round(t,2),round(b-a,2),'lufs',lufs(rec[i:j]),'room under it',round(20*np.log10(np.abs(bed[i:j]).max()+1e-9),0))
