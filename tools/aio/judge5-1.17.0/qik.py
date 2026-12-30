import sys,re;sys.path[:0]=["/home/user/w/s"];import pickle,json;W="/home/user/w/";IK=json.load(open(W+"rep/ikmeta.json"))
bare=lambda w:re.sub("[^ءبتثجحخدذرزسشصضطظعغفقكلمنهوي]","",w);QW=[{0:"قل",3:"حد"},{1:"لصمد"},{1:"يلد",3:"يولد"},{4:"حد"}]
for TAG in sys.argv[1:]:
    G=pickle.load(open(W+f"rep/{TAG}.pkl","rb"));c=[0,0,0,0]
    for r in G["ikh"]:
        o=IK[r[0]];Q=QW[o["v"]-1]
        for w,b in Q.items():
            if b=="قل":continue
            miss=b in [bare(z) for z in o["echo"]];t=any(a[1]=="Q" and a[0]==w for a in r[4]);c[2*miss]+=t;c[2*miss+1]+=1
    print(TAG,"said right and told %d of %d, missing and told %d of %d"%tuple(c))
