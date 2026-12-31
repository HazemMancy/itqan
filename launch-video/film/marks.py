import re,json,subprocess
M={}
for k in 'forgot iqlab ikhfa1 ikhfa2 madd1 idgham1 clean1 clean2 hide hide97 hide103'.split():
    try: s=open(f'/home/claude/lv/{k}/log.txt',errors='replace').read()
    except OSError: continue
    rec=[float(x) for x in re.findall(r'([\d.]+) +\d+ +\d+ \w screenrecord',s)]; fd=[float(x) for x in re.findall(r'([\d.]+) +\d+ +\d+ I ItqanFeed: start',s)]
    e0=re.search(r'epoch0 (\d+)',s); tp=re.search(r'^(\d+) tapped',s,re.M); r0=rec[0] if rec else None
    if r0 is None: print(k,'no rec'); continue
    M[k]=dict(feed=[round(f-r0,2) for f in fd],tap=round((int(tp[1])+int(e0[1]))/1000-r0,2) if tp and e0 else None,end=round(float(subprocess.run(['ffprobe','-v','error','-show_entries','format=duration','-of','csv=p=0',f'/home/claude/lv/{k}/take.mp4'],capture_output=True,text=True).stdout),2)); print(k,M[k])
json.dump(M,open('/tmp/w/film2/takes.json','w'))
