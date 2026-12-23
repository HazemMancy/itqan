import os,sys;S=os.path.dirname(os.path.abspath(__file__));ROOT=os.path.join(S,"..","..")  # data folder: /home/user/w
import subprocess,os,sys,numpy as np
from concurrent.futures import ThreadPoolExecutor
exec(open(S+"/get_clips.py").read().split("jobs=[]")[0])
C="/home/user/w/clips"
def ff(p,filt):
    return np.frombuffer(subprocess.run(["ffmpeg","-loglevel","error","-i",p,*(["-af",filt] if filt else []),"-ac","1","-ar","16000","-f","f32le","-"],check=True,capture_output=True).stdout,np.float32).copy()
F="asetrate=44100*1.12,aresample=44100,atempo=0.95,highpass=f=300,lowpass=f=3400"
def noise(x,snr,k):
    r=np.random.default_rng(k);p=float(np.mean(x**2)) or 1e-9
    return x+r.normal(0,np.sqrt(p/10**(snr/10)),len(x)).astype(np.float32)
def codec(x):
    e=subprocess.run(["ffmpeg","-loglevel","error","-f","f32le","-ar","16000","-ac","1","-i","-","-c:a","libopus","-application","voip","-b:a","12k","-f","ogg","-"],input=x.astype(np.float32).tobytes(),capture_output=True,check=True).stdout
    d=subprocess.run(["ffmpeg","-loglevel","error","-i","-","-f","f32le","-ar","16000","-ac","1","-"],input=e,capture_output=True,check=True).stdout
    return np.frombuffer(d,np.float32)
def room(x,k):
    r=np.random.default_rng(k);n=int(.35*16000);h=r.normal(0,1,n)*np.exp(-np.arange(n)/16000*6.9/.35)*.05;h[0]=1
    N=len(x)+n;return np.fft.irfft(np.fft.rfft(x,N)*np.fft.rfft(h,N),N)[:len(x)].astype(np.float32)
def go(j):
    i,(r,q)=j;p=f"{A}/{r}/{q.replace(':','_')}.mp3";nm=f"{r}-{q.replace(':','_')}.f32"
    fix="aresample=44100,"+F
    out=dict(clean=ff(p,None))
    out["noise"]=noise(out["clean"],15,i)
    # as fetch.py does it (abdulbasit came at 44.1 kHz there, so only the 22.05 kHz mahermuaiqly file is hit)
    out["phone_old"]=noise(ff(p,F if r=="mahermuaiqly" else fix),25,i)
    out["phone_fix"]=noise(ff(p,fix),25,i)
    out["phone_real"]=codec(noise(room(out["clean"]*.5,i),18,i))
    for v,x in out.items():
        os.makedirs(f"{C}/{v}",exist_ok=True);x.astype(np.float32).tofile(f"{C}/{v}/{nm}")
    return nm,q,[len(x)/16000 for x in out.values()]
L=[(r,q) for r in RE for q in AY]
with ThreadPoolExecutor(4) as ex: R=list(ex.map(go,enumerate(L)))
for v in ["clean","noise","phone_old","phone_fix","phone_real"]:
    open(f"{C}/{v}/list.txt","w").write("".join(f"{n} {q.replace(':',' ')}\n" for n,q,_ in R))
print(np.sum([d for _,_,d in R],0)/60)
