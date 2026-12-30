import sys;sys.path[:0]=["s"];import libs as L,re,numpy as np,torch,collections
V=L.V;ix={c:i for i,c in enumerate(V)};O=L.O;T=L.T
def ll(l,s):
    s=[ix[c] for c in s];return -torch.nn.functional.ctc_loss(torch.tensor(l.astype(np.float32))[:,None].log_softmax(-1),torch.tensor([s]),torch.tensor([len(l)]),torch.tensor([len(s)]),reduction="sum").item()
ref="وَيلُللِلمُطَففِفِۦۦنَءَللَذِۦۦنَءِذَكتَاالُۥۥعَلَنننَااسِيَستَوفُۥۥنَوَءِذَااكَاالُۥۥهُمءَووَزَنُۥۥهُميُخسِرُۥۥن"
f0=next(iter(T))
# best-matching own reading as frame: put variants into each clip's own greedy text at the opening
R=[];un=[]
for f,t in T.items():
    m=re.search(r"و[َ]?ي?[َُِ]?ل[َُِۥ]*[ںن]*ل*[َُِ]?ل*م[ُ]?[طتقك]",t)
    if not m:un.append((f,t[:60]));continue
    a,b=m.start(),m.end();c=t[b-1];l=O[f][2]
    g=lambda s:ll(l,t[:a]+s+c+t[b:])
    ok=max(g("وَيلُللِلمُ"),g("وَيلُلِلمُ"));no=max(g("وَيلُنلِلمُ"),g("وَيلُننلِلمُ"),g("وَيلُنللِلمُ"),g("وَيلُںںںلِلمُ"))
    oth=max(g("وَيلِللِلمُ"),g("وَيللِلمُ"),g("وَيلَللِلمُ"));R.append((no-ok,oth-ok,f,m.group(0)))
R.sort(reverse=True);print(len(R),"unmatched",len(un))
for r in un[:12]:print(r)
a=np.array([r[0] for r in R]);print("noon>0",(a>0).sum(),"noon>-4",(a>-4).sum(),"people noon>0",len({L.who[r[2]] for r in R if r[0]>0}),"of",len({L.who[f] for f in T}))
for r in R[:25]:print("%.1f %.1f"%r[:2],r[2],r[3])
# shadda of waw (idgham mithlayn) and any letter swaps
print("one waw / extra vowel",collections.Counter(m.group(0) for t in T.values() for m in re.finditer(r"هُمۥ*[ءَاُ]*و+[َُ]?ز",t)).most_common(12))
print("khaa",collections.Counter(m.group(1) for t in T.values() for m in re.finditer(r"ي[ُ]?(.)[ِسصَ]{1,3}ر",t)).most_common(8));print("sad for seen",sum("يُخص" in t for t in T.values()));print("taa",collections.Counter(m.group(1) for t in T.values() for m in re.finditer(r"لِ?لم[ُ]?(.)",t)).most_common(8));print("kalanu for kalu",sum("كَاانُ" in t for t in T.values()))
