import subprocess,os,cv2,numpy as np
R=subprocess.Popen('ffmpeg -v error -i cut.mp4 -vf scale=in_color_matrix=bt709:in_range=tv:flags=accurate_rnd+full_chroma_int+bicubic,format=bgr24 -f rawvideo -'.split(),stdout=subprocess.PIPE,bufsize=1<<24)
W=subprocess.Popen('ffmpeg -v error -y -f rawvideo -pix_fmt bgr24 -s 1080x1920 -framerate 60 -i - -i full.wav -vf scale=out_color_matrix=bt709:out_range=tv:flags=accurate_rnd+full_chroma_int+bicubic,format=yuv420p -c:v libx264 -preset fast -crf 16 -maxrate 16M -bufsize 36M -colorspace bt709 -color_primaries bt709 -color_trc bt709 -c:a aac -b:a 256k -shortest -movflags +faststart film_final.mp4'.split(),stdin=subprocess.PIPE)
n=k=0; M=None
def fit(j,d): j=j.reshape(-1,3)[::97].astype(float); return np.linalg.lstsq(np.c_[j,np.ones(len(j))],d.reshape(-1,3)[::97].astype(float),rcond=None)[0].astype(np.float32)
Z=1080*1920*3
while True:
    b=R.stdout.read(Z)
    if len(b)<Z: break
    p=f'fx/f{n:05d}.jpg'
    if os.path.exists(p):
        j=cv2.imread(p)
        if not os.path.exists(f'fx/f{n-1:05d}.jpg'): M=fit(j,np.frombuffer(b,np.uint8)); print(n,np.round(M[3],2),flush=True)   # the first frame of each stretch is the same picture in both
        b=(cv2.transform(j.astype(np.float32),M.T)+.5).clip(0,255).astype(np.uint8).tobytes(); k+=1
    W.stdin.write(b); n+=1
W.stdin.close(); W.wait(); print(n,'replaced',k)
