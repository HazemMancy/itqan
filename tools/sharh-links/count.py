import sqlite3
d='/home/claude/w/dl/'
h=sqlite3.connect(d+'hadith-v3.db'); m=sqlite3.connect(d+'hadith-more-v2.db')
for c in (h,m):
    print([r[0] for r in c.execute("select sql from sqlite_master where sql is not null")])
    print(c.execute("select * from book").fetchall())
B={'bukhari':'fath-v4','muslim':'nawawi-v4','abudawud':'awn-v4','tirmidhi':'tuhfa-v4','nasai':'sindinasai-v4','ibnmajah':'sindimajah-v4','malik':'baji-v4','nawawi':'ibnrajab-v5'}
print(B)
for b,k in h.execute("select id,key from book"):
    n=h.execute("select count(*) from hadith where book=?",(b,)).fetchone()[0]
    e=v=0;hw={}
    if k in B:
        s=sqlite3.connect(d+'sharh-%s.db'%B[k]); e=s.execute("select count(*) from entry").fetchone()[0]
        try: v=s.execute("select count(*) from variant").fetchone()[0]
        except Exception: pass
        hw=s.execute("select how,count(*) from entry group by how").fetchall()
    print(k,n,'entries',e,'var',v,'missing',n-e-v,hw)
