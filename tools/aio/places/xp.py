# run 4 as one step of a stream: 27 mel frames (6 kept from before) -> 6 log-prob rows; the past is kept in three tensors
import sys,math,numpy as np,torch,torch.nn as nn,torch.nn.functional as F
sys.path.insert(0,__import__("os").path.join(__import__("os").path.dirname(__import__("os").path.abspath(__file__)),"../../../training"));import aio4_model as M
D,H,B,P,L=512,8,6,78,17;dk=D//H
class Step(nn.Module):
    def __init__(s,m):
        super().__init__();s.m=m;pos=torch.arange(P+B-1,-B,-1.)[:,None];dv=torch.exp(torch.arange(0,D,2)*-(math.log(1e4)/D));pe=torch.zeros(P+2*B-1,D);pe[:,0::2]=torch.sin(pos*dv);pe[:,1::2]=torch.cos(pos*dv)
        s.pp=nn.ParameterList([nn.Parameter(l.self_attn.linear_pos(pe).detach().view(-1,H,dk).permute(1,2,0).clone(),requires_grad=False) for l in m.encoder.layers])
        i=torch.arange(B)[:,None];j=torch.arange(P+B)[None];s.register_buffer("ix",((P+B-1)-(P+i-j)).long());s.register_buffer("age",torch.arange(P,0,-1.))
        s.p1=nn.ModuleList();s.p2=nn.ModuleList()
        for l in m.encoder.layers:
            for a,c in((s.p1,l.conv.pointwise_conv1),(s.p2,l.conv.pointwise_conv2)):
                q=nn.Linear(c.in_channels,c.out_channels);q.weight.data=c.weight.data[:,:,0].clone();q.bias.data=c.bias.data.clone();a.append(q)
    def forward(s,mel,kv,cv,seen):               # mel [1,27,80] kv [L,2,P,D] cv [L,8,D] seen [1]
        E=s.m.encoder;x=mel[:,None];c=E.pre_encode.conv
        x=F.relu(c[0](F.pad(x,(2,1))));x=F.relu(c[3](c[2](F.pad(x,(2,1)))));x=E.pre_encode.out(x.permute(0,2,1,3).reshape(B,-1))*math.sqrt(D)
        no=torch.cat([s.age>seen,torch.zeros(B,dtype=torch.bool)])[None,None];K=[];C=[]
        for n,l in enumerate(E.layers):
            a=l.self_attn;x=x+.5*l.feed_forward1(l.norm_feed_forward1(x));y=l.norm_self_att(x)
            q=a.linear_q(y).view(B,H,dk);k=torch.cat([kv[n,0],a.linear_k(y)]);v=torch.cat([kv[n,1],a.linear_v(y)]);K.append(torch.stack([k[B:],v[B:]]))
            ac=(q+a.pos_bias_u).transpose(0,1)@k.view(P+B,H,dk).permute(1,2,0)
            bd=(q+a.pos_bias_v).transpose(0,1)@s.pp[n];bd=torch.gather(bd,2,s.ix[None].expand(H,B,P+B))
            w=((ac+bd)/math.sqrt(dk)).masked_fill(no,-1e4).softmax(-1);x=x+a.linear_out((w@v.view(P+B,H,dk).transpose(0,1)).transpose(0,1).reshape(B,D))
            y=F.glu(s.p1[n](l.norm_conv(x)),-1);y=torch.cat([cv[n],y]);C.append(y[B:])
            y=l.conv.depthwise_conv(y.t()[None])[0].t();x=x+s.p2[n](F.silu(l.conv.batch_norm(y)))
            x=l.norm_out(x+.5*l.feed_forward2(l.norm_feed_forward2(x)))
        l=s.m.head(x).log_softmax(-1);return torch.cat([torch.logsumexp(l[:,:2],-1,keepdim=True),l[:,2:]],-1),torch.stack(K),torch.stack(C)
def zero():return np.zeros((L,2,P,D),np.float32),np.zeros((L,8,D),np.float32)
def stream(run,x):                              # run(mel,kv,cv,seen)
    m=M.mel(x).numpy().T;T=int(np.ceil(m.shape[0]/4/B))*B;m=np.concatenate([np.zeros((6,80),np.float32),m,np.zeros((T*4+8,80),np.float32)]);kv,cv=zero();o=[]
    for t in range(0,T,B):
        l,kv,cv=run(m[None,4*t:4*t+27],kv,cv,np.array([min(t,P)],np.float32));o.append(l)
    l=np.concatenate(o);k=M.LEAD//640;return l[k:k+int(np.ceil((len(x)+M.TAIL)/640))-2]
class Ort:
    def __init__(s,p,th=1):
        import onnxruntime as O;o=O.SessionOptions();o.intra_op_num_threads=th;s.s=O.InferenceSession(p,o,providers=["CPUExecutionProvider"])
    def run(s,m,k,c,n):return s.s.run(None,dict(mel=m,kv=k,cv=c,seen=n))
    def logp(s,x):return stream(s.run,x)
if __name__=="__main__":
    m=M.load("/home/user/w/ctr/fr4.pt").eval();S=Step(m).eval();kv,cv=map(torch.from_numpy,zero())
    with torch.no_grad():torch.onnx.export(S,(torch.zeros(1,27,80),kv,cv,torch.zeros(1)),"/home/user/w/x4/f.onnx",input_names=["mel","kv","cv","seen"],output_names=["lp","kv1","cv1"],opset_version=17,dynamo=False)
    from onnxruntime.quantization import quantize_dynamic,QuantType
    import onnx;g=onnx.load("/home/user/w/x4/f.onnx").graph;d3={i.name for i in g.initializer if len(i.dims)==3};d3|={n.output[0] for n in g.node if n.op_type in("Transpose","Identity") and n.input[0] in d3}
    bad=[n.name for n in g.node if n.op_type=="MatMul" and n.input[1] in d3];print("left as they are",len(bad))
    quantize_dynamic("/home/user/w/x4/f.onnx","/home/user/w/x4/q.onnx",weight_type=QuantType.QInt8,per_channel=True,nodes_to_exclude=bad,op_types_to_quantize=["MatMul","Gemm"],extra_options=dict(MatMulConstBOnly=True))
    import json;o=json.load(open("/home/user/w/wa/list.json"))
    F_,Q=Ort("/home/user/w/x4/f.onnx"),Ort("/home/user/w/x4/q.onnx")
    for e in o[3:200:60]:
        x=np.fromfile(f"/home/user/w/wa/{e['n']}.f16",np.float16).astype(np.float32);r=M.read(m,x,B);f=F_.logp(x);q=Q.logp(x);p=np.exp(r)
        print(len(r),len(f),"float: max prob diff %.4f"%abs(np.exp(f)-p).max(),"int8: mean %.5f max %.3f, same best %.3f"%(abs(np.exp(q)-p).mean(),abs(np.exp(q)-p).max(),(q.argmax(1)==r.argmax(1)).mean()))
