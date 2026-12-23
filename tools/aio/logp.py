import os,sys;S=os.path.dirname(os.path.abspath(__file__));ROOT=os.path.join(S,"..","..")  # data folder: /home/user/w
import sys,json,numpy as np;sys.path.insert(0,S); import known_text as lat;E=lat.E
model,path,var,out=sys.argv[1:5]
E.VOCAB=json.load(open("/home/user/w/m/v3/student-vocab.json"))["vocab"];m=E.Model(model,path,1);D={}
for l in open(f"/home/user/w/clips/{var}/list.txt"):
    f=l.split()[0];D[f]=m.logp(np.fromfile(f"/home/user/w/clips/{var}/{f}",np.float32))[0].astype(np.float16)
np.savez(out,**D)
