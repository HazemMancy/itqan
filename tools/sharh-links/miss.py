import sqlite3,random
d='/home/claude/w/dl/'
h=sqlite3.connect(d+'hadith-v3.db')
B={'bukhari':'fath-v4','muslim':'nawawi-v4','abudawud':'awn-v4','tirmidhi':'tuhfa-v4','nasai':'sindinasai-v4','malik':'baji-v4','ibnmajah':'sindimajah-v4'}
random.seed(1)
for b,k in h.execute("select id,key from book").fetchall():
    if k not in B: continue
    s=sqlite3.connect(d+'sharh-%s.db'%B[k]); have={r[0] for r in s.execute("select hadith from entry union select hadith from variant")}
    miss=[r for r in h.execute("select id,num,arabic_num,text from hadith where book=? order by id",(b,)) if r[0] not in have]
    print('==',k,len(miss)); 
    for r in sorted(random.sample(miss,8)): print(r[0],r[1],r[2],r[3][:170])
