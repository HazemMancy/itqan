import sys;sys.path.insert(0,'/home/claude/w/scripts')
from lib import *
R={'nawawi':r'^\[(\d+)\]','awn':r'^\[(\d+)\]','tuhfa':r'^\[(\d+)\]','sindinasai':r'^\[(\d+)\]','suyutinasai':r'^\[(\d+)\]','raslan':r'^\[?(\d+)\]? ?-? ?\(','badhl':r'^\(?(\d+)\)? - ','qut':r'^\[(\d+)\]','dibaj':r'^\[(\d+)\]','ikmal':r'^\d+ - \((\d+)\)','sindimajah':r'^(\d+) - ','zurqani':r'^(\d+) ?[-–]','mirqat':r'^(\d+) - ','fayd':r'^(\d+) - ','tibi':r'^\[?(\d+)\]?[ -]','nayl':r'^(\d+) - ','fath':r'^\[(\d+)\]'}
B={'nawawi':'muslim','dibaj':'muslim','ikmal':'muslim','awn':'abudawud','raslan':'abudawud','badhl':'abudawud','tuhfa':'tirmidhi','qut':'tirmidhi','sindinasai':'nasai','suyutinasai':'nasai','sindimajah':'ibnmajah','zurqani':'malik','fath':'bukhari'}
for k,r in R.items():
    P=load(k); n=[int(m.group(1)) for o in P for m in [re.match(r,o[1])] if m]
    s=set(n); msg=''
    if k in B:
        nums={int(float(re.match(r'\d+',(h[2] if B[k]=='muslim' else h[1]) or '0').group())) for h in hadiths(B[k])}
        msg='book nums %d, covered %d'%(len(nums),len(nums&s))
    print(k,'paras',len(P),'marks',len(n),'uniq',len(s),'max',max(n or [0]),msg)
