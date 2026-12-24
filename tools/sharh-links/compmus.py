"""Second independent check: the Musnad is arranged by Companion; al-Mizzi names the Companion of the other side."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
import io,contextlib
with contextlib.redirect_stdout(io.StringIO()): 
    from compcheck import *
S_={}
for a,b,n in sqlite3.connect(D+'hadith-more-v2.db').execute("select first,last,name_ar from section where book=11"):
    for h in range(a,b+1): S_[h]=n
def sec(h):
    t=toks(S_.get(h,'')); 
    while t and t[0] in('ومن','ومسند','مسند','حديث','بقيه','تمام','من','اول','تتمه','اخر','تابع','مسانيد','احاديث','زياده','ثاني','ثالث','رابع','خامس','ام','المومنين','السيده','زوج','النبي','رجل','الامام'): t=t[1:]
    k=' '.join(w for w in t if w not in('رضي','الله','عنه','عنها','عنهما','تعالي')) ; return ' '.join(t)
GENW={'بن','ابي','ابو','عبد','الله','النبي','عن','رضي','ام','بنت','ابن','تعالي','عنه','عنها','عنهما','محمد','الانصاري'}
def words(k): 
    w=set(k.split())-GENW; return w
EXT={'عمر':'الخطاب','بن عمر':'عمر'}
def agree(x,y):
    a=S_.get(x); 
    if not a: return None
    if y in A: b=cp(A[y])
    else: return None
    a=' '.join(toks(a)); wa,wb=words(a),words(b)
    if b in a: return True
    if not wb: return b in a
    return bool(wa&wb)
if __name__=='__main__':
    c=collections.defaultdict(collections.Counter); L=[]
    for x,v in D1.items():
        if out[x]['b']=='ahmad':
            r=agree(x,v[1]); c[v[0]][r]+=1
            if r is False: L.append((v[0],x,v[1]))
    for k in c: print(k,dict(c[k]))
    import random; random.seed(3); print(len(L))
    pr=collections.Counter((S_[x],cp(A[y])) for k,x,y in L if k!='o'); print(pr.most_common(45))
