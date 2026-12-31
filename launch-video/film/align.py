"""When each word of a reading begins and ends: CTC forced alignment. align.py wav from to 'words' -> json. The words are only a ruler for time, never shown."""
import sys,json,torch,soundfile as sf,torchaudio.functional as F,re
from transformers import Wav2Vec2ForCTC,Wav2Vec2FeatureExtractor
D='/tmp/w/w2v'; V=json.load(open(D+'/vocab.json')); m=Wav2Vec2ForCTC.from_pretrained(D).eval(); fe=Wav2Vec2FeatureExtractor.from_pretrained(D)
def align(f,a,b,text):
    w,sr=sf.read(f,dtype='float32'); w=w if w.ndim==1 else w.mean(1); w=w[int(a*sr):int(b*sr)]; assert sr==16000
    with torch.inference_mode(): lp=torch.log_softmax(m(fe(w,sampling_rate=sr,return_tensors='pt').input_values).logits,-1)
    W=text.split(); tk=[];own=[]
    for i,x in enumerate(W):
        for c in x:
            if c in V: tk.append(V[c]); own.append(i)
        if i<len(W)-1: tk.append(V['|']); own.append(-1)
    al,sc=F.forced_align(lp,torch.tensor([tk]),blank=V.get('<pad>',0)); sp=F.merge_tokens(al[0],sc[0].exp(),blank=V.get('<pad>',0)); r=len(w)/sr/lp.shape[1]
    out=[]
    for i,x in enumerate(W):
        q=[s for s,o in zip(sp,own) if o==i]; out.append((x,round(a+q[0].start*r,2),round(a+q[-1].end*r,2),round(sum(s.score for s in q)/len(q),2)))
    return out
if __name__=='__main__':
    for j in json.load(open(sys.argv[1])): print(j[0]); [print('  ',*q) for q in align(*j[1:])]
