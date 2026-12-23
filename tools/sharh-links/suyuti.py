"Suyuti's notes on Nasa'i: number + the words he starts from stand in the hadith, in order. Continuation text is only kept when it can't belong elsewhere."
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from lib import *; import pickle
P=load('suyutinasai'); H=hadiths('nasai'); by=collections.defaultdict(list)
for j,h in enumerate(H): by[int(re.match(r'\d+',h[1]).group())].append(j)
def pg(s):
    v,p=s.split('/') if '/' in s else (0,0); return int(v)*10000+int(p)
R={};bad=0;miss=[]
N=[]; 
for i,o in enumerate(P):
    m=re.match(r'^\[(\d+)\] *',o[1])
    if m: N.append((i,int(m.group(1)),m.end()))
for k,(i,n,e) in enumerate(N):
    nx=N[k+1][0] if k+1<len(N) else len(P)
    body=[P[i][1][e:]]; q=toks(body[0])[:7]
    best=(0,None)
    for j in by.get(n,()):
        t=set(toks(H[j][3])); c=0
        lead=toks(body[0])
        # leading run found as consecutive words of the hadith
        T=' '+' '.join(toks(H[j][3]))+' '; r=0
        for a in range(1,len(lead)+1):
            if ' '+' '.join(lead[:a])+' ' in T: r=a
            else: break
        best=max(best,(r,j),key=lambda v:v[0])
    if best[1] is None: miss.append(n); continue
    R[best[1]]=(best[0],n,i,nx)
print(len(N),len(R),'no number',len(miss),collections.Counter(min(v[0],6) for v in R.values()))
if __name__=='__main__':
    # confirmed: his opening words (3+) stand in the hadith; nothing after the paragraph is taken
    OUT={}
    for j,(r,n,i,nx) in R.items():
        t=P[i][1]; body=re.sub(r'^\[\d+\] *','',t)
        whole=nx<len(P) and (nx==i+1 or P[i+1][0]>0)   # the next item is a new number or heading: this one is complete
        whole=whole and (P[nx][0]>0 or nx+1>=len(P) or P[nx+1][0]>0 or P[nx+1][1].startswith('['))   # else a cut-off end may stand after the next note
        if r>=3 and whole and len(toks(body))>=6: OUT[H[j][0]]=(n,body,P[i][2])
    pickle.dump(OUT,open('/home/claude/w/suy.pkl','wb')); print('kept',len(OUT))
