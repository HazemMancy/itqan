import sys;sys.path.insert(0,'/home/claude/w/scripts')
from lib import *
import pickle
V={'حدثنا','حدثني','اخبرنا','اخبرني','انباني','وحدثنا','وحدثني','واخبرنا','واخبرني','وحدثناه','حدثناه','حدثه','حدثهم','اخبره','اخبرهم','حدثته','اخبرته','حدثاه','اخبراه','يحدث','يذكر','سمعت','سمع','عن','وعن','سمعنا','سمعه','حدثتني','اخبرتني','يبلغ','قرات','انبانا','يرويه','روي'}
Q={'قال','قالت','قالا','ان','انه','انها','يقول','تقول','انهم','قالوا','يرفعه','رفعه','كان','كانت','في','ذكر','وقال','يحدث','سالت','سال','نهي','كنا','كنت','راي','رايت','جاء','دخل','اتي','خرج','صلي','لما','اذا','يخطب','وهو','وهي','حدثهم','حدثه','حدثته','اخبره','اخبرته','اخبرهم'}
NOISE=re.compile(r"(?<= )(?:قراءه عليه (?:وانا|واخبرنا) اسمع|قراءه عليه|(?:و)?اللفظ (?:له|لفظه|لمحمد|لابن \S+|لا?بي \S+|لحديثه|ل\S+)|وهذا لفظه|في حديثه|وذكر اخر(?: وقدمه)?|وقدمه|لفظا|املاء|من كتابه|من لفظه)(?= )")
def split(t):
    "(chain tokens, companion tokens, matn tokens); honorifics already dropped"
    ws=NOISE.sub(" "," "+" ".join(toks(t))+" ").split(); last=-1
    for k,w in enumerate(ws):
        if w in V and w!='يذكر' and w!='يحدث':
            if last==-1 and k>8: break
            if last>=0 and k-last>16: break
            if last>=0 and any(x in('النبي','رسول','نبي') for x in ws[last+1:k]): break
            last=k
    if last==-1: return [],[],ws
    k=last+1; name=[]
    while k<len(ws) and k-last<=12 and ws[k] not in Q: name.append(ws[k]);k+=1
    if ws[last] in('حدثه','اخبره','حدثته','اخبرته','حدثهم','اخبرهم'): # "ان فلانا حدثه": the name stands before
        a=last-1; nm=[]
        while a>0 and ws[a]!='ان' and last-a<8: nm.insert(0,ws[a]);a-=1
        if ws[a]=='ان' and nm: name=nm; k=last+1
    return ws[:last+1],name,ws[k:]
STOP=set('قال قالت قالوا قلت ان انه انها عن في من الي علي رسول الله النبي نبي يا ثم و ما لا الا هو هي كان كانت الذي التي هذا هذه ذلك او اذا فقال فقالت لم لن قد به بها له لها لهم فيه منه عليه بن ابي ابو ام عبد حدثنا اخبرنا سمعت بهذا الاسناد نحوه مثله حديث الحديث وقال يقول كل اي مع حتي'.split())
def content(ws): return [w for w in ws if w not in STOP and len(w)>1]
def build():
    I=sqlite3.connect(D+'isnad-v9.db'); L=collections.defaultdict(list)
    for h,p,a,l,k in I.execute("select hadith,pos,at,len,kamal from link order by hadith,pos"): L[h].append((p,a,l,k))
    N=dict(I.execute("select hadith,names from chain")); kn=dict(I.execute("select id,name from kamal"))
    out={}
    BK=['bukhari','muslim','abudawud','tirmidhi','nasai','ibnmajah','malik','nawawi','qudsi','dehlawi','ahmad','darimi']
    for b in BK:
        for h in hadiths(b):
            c,n,m=split(h[3]); x=L.get(h[0]); kid=None
            if x and N.get(h[0]) and x[-1][0]==N[h[0]]-1: kid=x[-1][3]
            out[h[0]]=dict(b=b,num=h[1],an=h[2],c=c,n=n,m=m,k=kid,sec=h[4])
    # name -> person by the hadiths where the narrator link is confirmed
    cnt=collections.defaultdict(collections.Counter)
    for o in out.values():
        if o['k'] is not None and o['n']: cnt[" ".join(o['n'])][o['k']]+=1
    mp={n:c.most_common(1)[0][0] for n,c in cnt.items() if c.most_common(1)[0][1]>=3 and c.most_common(1)[0][1]/sum(c.values())>=.95 and n not in('ابيه','جده','ابي','جدي','امه','عبد الله','رجل','عمه','جدته','اخيه')}
    f=0
    for o in out.values():
        if o['k'] is None and " ".join(o['n']) in mp: o['k']=mp[" ".join(o['n'])]; f+=1
    print('hadiths',len(out),'with companion',sum(o['k'] is not None for o in out.values()),'added by name',f)
    pickle.dump((out,kn),open('/home/claude/w/matn.pkl','wb'))
    return out,kn
if __name__=='__main__':
    import random
    out,kn=build(); random.seed(2)
    for b in ('bukhari','muslim','nasai','ahmad','darimi','malik'):
        ks=[k for k,o in out.items() if o['b']==b]
        for k in random.sample(ks,6): o=out[k]; print(b,o['num'],'|',' '.join(o['n']),'|',kn.get(o['k'],'-')[:30],'|',' '.join(o['m'][:14]))
