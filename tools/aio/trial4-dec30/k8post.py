"""The judge's answer for every place of the known text (judge3.post), many clips at once, with gradients to the ear's outputs."""
import numpy as np,torch
O=5
WRONG=dict(c=((4,),1),v=((1,2),1),e=((1,2),0),g=((),1),m=((),1),Q=((),1),d=((0,1,2,3,4),0),l=((0,1,2,3,4),0),o=((0,1,2,3,4),0),A=((0,1,2,3,4),0),I=((2,),0),H=((1,),0),W=((1,),0))   # what is wrong at a place: which options, and whether leaving it out is
def table(S,nv,base):
    n=len(S);ix=np.zeros((n,4),np.int64);pr=np.zeros((n,O));on=np.zeros((n,4));wd=np.zeros(n);ep=np.array([z[3] for z in S],np.float64);g=np.zeros((n+1,nv));g[:,base]=1;bad=np.zeros((n,O));out=np.zeros(n)
    for s,(k,w,o,e,wild,ex) in enumerate(S):
        for j,(c,q) in enumerate(o.items()):ix[s,j]=c;on[s,j]=1;pr[s,j]=q
        if wild:wd[s]=1;pr[s,4]=max(0,1-e-pr[s].sum())
        for c in ex:g[s+1,c]=1
        if k in WRONG:bad[s,list(WRONG[k][0])]=1;out[s]=WRONG[k][1]
    return ix,pr,on,wd,ep,g,bad,out
def post(lp,frames,Ss,con,base,EPS=2e-3):
    """lp [K,T,V] log-probabilities (one row for each text in Ss) -> [K,N,O], how likely each option of each place was said"""
    dv=lp.device;f8=torch.float64;K,_,V=lp.shape;X=[table(S,V,base) for S in Ss];N=max(len(S) for S in Ss)
    def pad(j,sh,fill=0.):
        o=np.full((K,)+sh,fill)
        for q,x in enumerate(X):
            o[q,:len(x[j])]=x[j]
            if j==5:o[q,len(x[j]):,base]=1
        return torch.tensor(o,device=dv)
    ix=pad(0,(N,4)).long();pr,on,wd,ep,g,bad,lo=pad(1,(N,O)),pad(2,(N,4)),pad(3,(N,)),pad(4,(N,),1.),pad(5,(N+1,V)),pad(6,(N,O)),pad(7,(N,))
    T=int(frames.max());fr=frames.to(dv);P=lp[:,:T].double().exp();P=P/P.sum(2,keepdim=True);P=(1-EPS)*P+EPS/V
    q=torch.gather(P[:,:,None].expand(K,T,N,V),3,ix[:,None].expand(K,T,N,4))*on[:,None];w=(P[:,:,con].sum(2)[:,:,None]-q.sum(3)).clamp(min=1e-7)*.3*wd[:,None];em=torch.cat([q,w[...,None]],3)
    G=torch.einsum("ktv,knv->ktn",P,g);B=P[:,:,base].sum(2);lg=torch.cat([torch.zeros(K,1,device=dv,dtype=f8),torch.cumsum(ep.clamp(min=1e-12).log(),1)],1)
    SK=torch.tril((lg[:,:,None]-lg[:,None]).exp());ST=SK.transpose(1,2);fin=SK[:,N];one=torch.zeros(K,N+1,device=dv,dtype=f8);one[:,0]=1;z0=torch.zeros(K,1,device=dv,dtype=f8)
    prem=(pr[:,None]*em).unbind(1);em_,G_,B_=em.unbind(1),G.unbind(1),B.unbind(1);E=[];Z=[]
    for t in range(T):
        if t==0:rd=torch.bmm(SK,one[:,:,None])[:,:N];e=rd*prem[0];a,h,u=e,torch.zeros_like(one),one*B_[0][:,None]
        else:
            hh=H+torch.cat([z0,A.sum(2)],1);rd=torch.bmm(SK,(hh+U)[:,:,None])[:,:N];e=rd*prem[t];a=e+A*em_[t];h=hh*G_[t];u=U*B_[t][:,None]
        z=a.sum((1,2))+h.sum(1)+u.sum(1);L=t<fr;z=torch.where(L,z,torch.ones_like(z));f=L[:,None]
        if t==0:A,H,U=a/z[:,None,None],h,u/z[:,None]
        else:A,H,U=torch.where(f[...,None],a/z[:,None,None],A),torch.where(f,h/z[:,None],H),torch.where(f,u/z[:,None],U)
        E.append(e/z[:,None,None]*f[...,None]);Z.append(z)
    tot=((A.sum(2)*fin[:,1:]).sum(1)+((H+U)*fin).sum(1)).clamp(min=1e-300);bA=fin[:,1:,None].expand(K,N,O);bH=bU=fin;out=0
    for t in range(T-1,-1,-1):
        out=out+E[t]*bA
        if t==0:break
        x=torch.cat([(prem[t]*bA).sum(2),z0],1);x=torch.bmm(ST,x[:,:,None])[:,:,0];h=x+G_[t]*bH;u=x+B_[t][:,None]*bU;z=Z[t][:,None];f=(t<fr)[:,None]
        a=(em_[t]*bA+h[:,1:,None])/z[...,None];bA,bH,bU=torch.where(f[...,None],a,bA),torch.where(f,h/z,bH),torch.where(f,u/z,bU)
    return out/tot[:,None,None],bad,lo
def odds(lp,frames,Ss,con,base,eps=1e-5):
    """[K,N] log odds that each place was said wrong"""
    p,bad,lo=post(lp,frames,Ss,con,base);no=(1-p.sum(2)).clamp(0,1);w=(p*bad).sum(2)+no*lo;r=(p*(1-bad)).sum(2)+no*(1-lo);return (w.clamp(min=0)+eps).log()-(r.clamp(min=0)+eps).log()
