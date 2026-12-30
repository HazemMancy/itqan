"""Pictures of the screen one after another at full size, kept when something changed: grab.py OUTDIR T0_MS (stops when OUTDIR/stop exists)"""
import sys,os,time,subprocess,zlib
from concurrent.futures import ThreadPoolExecutor
from PIL import Image
o,t0=sys.argv[1],int(sys.argv[2]); os.makedirs(o,exist_ok=True); last=None; ex=ThreadPoolExecutor(2)
def save(b,w,h,t): Image.frombuffer('RGBA',(w,h),b[-w*h*4:]).convert('RGB').save(f'{o}/{t:07d}.jpg',quality=94,subsampling=0)
while not os.path.exists(o+'/stop'):
    a=int(time.time()*1000)-t0; b=subprocess.run(['adb','exec-out','screencap'],capture_output=True).stdout
    if len(b)<1000: continue
    w,h=int.from_bytes(b[:4],'little'),int.from_bytes(b[4:8],'little'); k=zlib.adler32(b[-w*h*4+w*4*(h//16):])
    if k!=last: ex.submit(save,b,w,h,a); last=k
ex.shutdown()
