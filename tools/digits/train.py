import torch,numpy as np,time,torch.nn as nn,torch.nn.functional as F
torch.set_num_threads(4); torch.manual_seed(0)
d=np.load('tr.npz');X=torch.tensor(d['X'].astype(np.float32))[:,None];Y=torch.tensor(d['Y']).long()
e=np.load('te.npz');A=torch.tensor(e['X'].astype(np.float32))[:,None];B=torch.tensor(e['Y']).long()
m=nn.Sequential(nn.Conv2d(1,12,3),nn.ReLU(),nn.MaxPool2d(2),nn.Conv2d(12,24,4),nn.ReLU(),nn.MaxPool2d(2),nn.Flatten(),nn.Linear(24*16,64),nn.ReLU(),nn.Dropout(.2),nn.Linear(64,21))
o=torch.optim.AdamW(m.parameters(),2e-3); T=time.time(); bs=256; E=11; tot=E*(len(X)//bs); sch=torch.optim.lr_scheduler.OneCycleLR(o,5e-3,total_steps=tot+1)
w=torch.ones(21)
for ep in range(E):
    m.train(); p=torch.randperm(len(X))
    for i in range(len(X)//bs):
        b=p[i*bs:(i+1)*bs]; x=X[b]
        l=F.cross_entropy(m(x),Y[b],label_smoothing=.03); o.zero_grad(); l.backward(); o.step(); sch.step()
    m.eval()
    with torch.no_grad(): q=m(A).argmax(1); print(ep,round(l.item(),3),'held-out acc',(q==B).float().mean().item(),round(time.time()-T)); 
    if time.time()-T>75: pass
bad=[(int(b),int(a)) for a,b in zip(q,B) if a!=b]
from collections import Counter; print(Counter(bad).most_common(12))
torch.save(m.state_dict(),'m.pt')
v=np.concatenate([t.detach().numpy().ravel() for t in m.parameters()]).astype('>f2'); print(v.size); v.tofile('digits.bin')
np.savez('ref.npz',x=A[:3].numpy(),y=m(A[:3]).detach().numpy())
