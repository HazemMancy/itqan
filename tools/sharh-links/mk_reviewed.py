import json,glob
r={}
for f in sorted(glob.glob('/home/claude/w/scripts/reviewed_*.txt')):
    for l in open(f):
        w=l.split()
        if not w: continue
        if w[1]=='ref': r[int(w[0])]=['ref',int(w[2])]
        else: r[int(w[0])]=['o' if len(w)>2 else 'r',int(w[1])]
json.dump(r,open('/home/claude/w/scripts/reviewed.json','w')); print(len(r))
