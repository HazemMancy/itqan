"""al-Fath al-Rabbani, al-Sa'ati's own commentary on Musnad Ahmad: cuts his notes into one entry per hadith (each opens with the
hadith's chain) and finds the hadith of the Musnad with that chain and that text."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
import re,collections,bisect
SRC='/home/claude/w/dl/rabbani/p.txt'
def pages():
    x=open(SRC,encoding='utf-8').read(); P=re.split(r'\((\d+)/(\d+)\)(?=[^)]|$)',x); out=[]
    for a in range(0,len(P)-3,3): out.append((int(P[a+1]),int(P[a+2]),P[a]))
    return out
def streams():
    "per volume: the text of the hadiths and the notes, each one string, with where each page starts"
    V=collections.OrderedDict()
    for v,p,t in pages():
        m,_,n=t.partition('__________'); d=V.setdefault(v,{'m':[],'n':[],'mp':[],'np':[],'ml':0,'nl':0})
        for k,s in(('m',m),('n',n)):
            s=re.sub(r'\s+',' ',s).strip()+' '; d[k+'p'].append((d[k+'l'],p)); d[k].append(s); d[k+'l']+=len(s)
    for d in V.values():
        for k in 'mn': d[k]=''.join(d[k])
    return V
def at(ps,i): return ps[bisect.bisect_right(ps,(i,10**9))-1][1]
if __name__=='__main__':
    V=streams()
    for v,d in V.items():
        S=[m.start() for m in re.finditer(r'\(? ?سنده ?\)',d['n'])]; st=collections.Counter()
        for i in S:
            b=d['n'][max(0,i-90):i]; m=re.findall(r'\((\d+)\)',b); st['num' if m else 'nonum']+=1
        print(v,len(d['m']),len(d['n']),len(S),dict(st),len(re.findall('زوائد الباب',d['m'])),len(re.findall('الأحكام',d['n'])))
    for v,k in((3,5),(6,3),(13,20),(16,30),(22,100)):
        d=V[v]; S=[m.start() for m in re.finditer(r'\(? ?سنده ?\)',d['n'])]; i=S[k]; print('\n##',v,at(d['np'],i),d['n'][i-150:i+900])
