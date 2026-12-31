"""Every frame against its neighbours: a patch that flashes for a frame, or a jump. review3.py DIR part/of"""
import cv2,sys,glob,numpy as np; D=sys.argv[1]; i,k=map(int,sys.argv[2].split('/')); F=sorted(glob.glob(D+'/f*.jpg')); N=len(F); L=range(N*i//k,min(N,N*(i+1)//k+2)); B=[];O=[]
for j in L:
    B.append(cv2.imread(F[j],cv2.IMREAD_REDUCED_COLOR_8).astype(np.int16)); B=B[-3:]
    if len(B)==3:
        a=np.abs(B[0]-2*B[1]+B[2]).max(2).astype(np.float32); a=cv2.blur(a,(5,5)); d=np.abs(B[2]-B[1]).max(2).astype(np.float32); d=cv2.blur(d,(5,5)); y,x=np.unravel_index(a.argmax(),a.shape); O.append((j-1,round(float(a.max()),1),int(x*8),int(y*8),round(float(d.max()),1)))
for o in O:
    if o[1]>14: print(*o)
