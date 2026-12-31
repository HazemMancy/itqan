import cv2,numpy as np,json
M=json.load(open('/tmp/w/film2/takes.json'))
for k in('iqlab','ikhfa1','ikhfa2','madd1','idgham1'):
    v=cv2.VideoCapture(f'/home/claude/lv/{k}/take.mp4'); on=None; R=[]; mk=None
    while v.grab():
        t=v.get(0)/1000; ok,f=v.retrieve(); h=f.shape[0]; s=h/2400; b=f[int(2050*s):int(2075*s),int(100*s):int(900*s)].reshape(-1,3).mean(0); p=b[0]>b[1]+8 and b[2]>b[1]+4
        if p and on is None: on=t; R.append(['on',round(t,2)])
        if not p and on is not None: on=None; R.append(['off',round(t,2)])
    print(k,R,'film sec into file 1:',[round((r[1]-M[k]['feed'][0])/3-2.5,2) for r in R]); M[k]['note']=[r[1] for r in R]
json.dump(M,open('/tmp/w/film2/takes.json','w'))
for k in M:
    if M[k].get('note'): M[k]['film_note']=round((M[k]['note'][0]-M[k]['feed'][0])/3-2.5+.35,2)
M['forgot']['note']=[64.5,67.6]; json.dump(M,open('/tmp/w/film2/takes.json','w'))
