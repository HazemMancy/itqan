"""The finished film against its neighbours: flashes, jumps, frozen stretches. review4.py film.mp4 i/k"""
import cv2,sys,numpy as np,subprocess
f=sys.argv[1]; i,k=map(int,sys.argv[2].split('/')); N=int(sys.argv[3]); a=N*i//k; b=min(N,N*(i+1)//k+2); w,h=136,240
p=subprocess.Popen(['ffmpeg','-v','error','-ss',f'{a/60:.4f}','-i',f,'-frames:v',str(b-a),'-vf',f'scale={w}:{h}:flags=area','-f','rawvideo','-pix_fmt','bgr24','-'],stdout=subprocess.PIPE); B=[];still=0;n=a
while True:
    r=p.stdout.read(w*h*3)
    if len(r)<w*h*3: break
    B.append(np.frombuffer(r,np.uint8).reshape(h,w,3).astype(np.int16)); B=B[-3:]
    if len(B)==3:
        s=cv2.blur(np.abs(B[0]-2*B[1]+B[2]).max(2).astype(np.float32),(5,5)); d=np.abs(B[2]-B[1]).mean(); y,x=np.unravel_index(s.argmax(),s.shape)
        if s.max()>14 or d>4: print(n-1,round((n-1)/60,2),round(float(s.max()),1),x*8,y*8,round(float(d),2))
    n+=1
print('#',a,n)
