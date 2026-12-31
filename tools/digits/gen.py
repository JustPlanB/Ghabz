import numpy as np, glob, random, io, sys, os
from PIL import Image, ImageDraw, ImageFont, ImageFilter, features
from scipy import ndimage as nd
from multiprocessing import Pool
N=24
def otsu(g):
    h=np.bincount(g.ravel(),minlength=256).astype(float); c=np.cumsum(h); m=np.cumsum(h*np.arange(256)); t=c[-1]; M=m[-1]
    with np.errstate(all='ignore'): v=(M*c/t-m)**2/(c*(t-c))
    return int(np.nanargmax(np.where(np.isfinite(v),v,-1)))
def crops(g):
    """g: uint8 luminance -> list of (cx, crop NxN) ; dark or light ink = minority"""
    t=otsu(g); d=g<=t; ink=d if d.mean()<.5 else ~d
    lo=g[ink].mean(); hi=g[~ink].mean(); soft=np.clip((g-hi)/(lo-hi),0,1)
    lab,n=nd.label(ink,np.ones((3,3))); sl=nd.find_objects(lab); H=max((s[0].stop-s[0].start for s in sl),default=0)
    if H<8: return []
    ok=[(i+1,s) for i,s in enumerate(sl) if (s[0].stop-s[0].start)>=.12*H and (s[1].stop-s[1].start)*(s[0].stop-s[0].start)>=.012*H*H]
    if not ok: return []
    y0=min(s[0].start for _,s in ok); y1=max(s[0].stop for _,s in ok)
    return [((s[1].start+s[1].stop)/2,norm(soft,lab,i,s[1].start,s[1].stop,y0,y1)) for i,s in ok]
def norm(soft,lab,i,x0,x1,y0,y1):
    H=y1-y0; sc=H/20.; cx=(x0+x1)/2.; img=np.where((lab==0)|(lab==i),soft,0)
    out=np.zeros((N,N),np.float32); k=3
    # 3x3 supersampled nearest: identical and simple in Kotlin
    o=(np.arange(N*k)+.5)/k-N/2.
    xs=np.floor(cx+o*sc).astype(int); ys=np.floor((y0+y1)/2.+o*sc).astype(int)
    pad=1
    vx=(xs>=max(0,x0-pad))&(xs<min(img.shape[1],x1+pad)); vy=(ys>=max(0,y0-pad))&(ys<min(img.shape[0],y1+pad))
    b=np.zeros((N*k,N*k),np.float32); b[np.ix_(vy,vx)]=img[np.ix_(ys[vy],xs[vx])]
    return b.reshape(N,k,N,k).mean((1,3))
S={'la':0x30,'fa':0x6f0,'ar':0x660}
LET='بپتثجچحخدرزسشصطعغفقکگلمنوهیءئ'
WORDS='واحد آب برق گاز کد پستی تلفن مشاع مشاعات شناسه قبوض قبض پرداخت اشتراک مبلغ مهلت ریال نام طبقه همکف پارکینگ'.split()
def aug(im,rng):
    if rng.random()<.5: im=im.rotate(rng.uniform(-3,3),resample=Image.BICUBIC,fillcolor=im.getpixel((0,0)))
    if rng.random()<.7: im=im.filter(ImageFilter.GaussianBlur(rng.uniform(0,.045)*im.height*.5))
    if rng.random()<.4:
        f=rng.uniform(.5,1); w,h=im.size; im=im.resize((max(8,int(w*f)),max(8,int(h*f))),Image.BILINEAR).resize((w,h),Image.BILINEAR)
    a=np.asarray(im,np.float32)
    if rng.random()<.5: a=a+np.linspace(0,rng.uniform(-30,30),a.shape[1])[None]
    if rng.random()<.6: a=a+np.random.normal(0,rng.uniform(1,9),a.shape)
    im=Image.fromarray(np.clip(a,0,255).astype(np.uint8))
    if rng.random()<.5: b=io.BytesIO(); im.save(b,'JPEG',quality=rng.randint(30,90)); im=Image.open(b)
    return np.asarray(im.convert('L'))
def work(a):
    seed,fonts,cnt=a; rng=random.Random(seed); np.random.seed(seed); X=[];Y=[]
    for _ in range(cnt):
        kinds,path=rng.choice(fonts); size=int(rng.triangular(14,70,28)); f=ImageFont.truetype(path,size)
        neg=rng.random()<.16 and 'la' not in kinds; k=rng.choice(kinds)
        if neg: s=rng.choice(WORDS) if rng.random()<.6 else ''.join(rng.choice(LET) for _ in range(rng.randint(1,5)))
        else:
            n=rng.choice([1,2,2,5,8,10,11,13]); ds=[rng.randint(0,9) for _ in range(n)]
            if not any(ds): continue
            if 'la' not in kinds or k!='la': pass
            s=''.join(chr(S[k]+d) for d in ds)
        sp=rng.choice([0,0,0,.05,.12])*size
        if neg: w=f.getlength(s)
        else:
            adv=[f.getlength(c)+sp for c in s]; w=sum(adv)
        bg=rng.randint(0,255); fg=bg
        while abs(fg-bg)<55: fg=rng.randint(0,255)
        im=Image.new('L',(int(w)+size*2,size*3),bg); d=ImageDraw.Draw(im); x=size; cs=[]
        sw=rng.choice([0,0,0,1]) if size>30 else 0
        if neg: d.text((x,size*.7),s,font=f,fill=fg)
        else:
            for c,A in zip(s,adv): d.text((x,size*.7),c,font=f,fill=fg,stroke_width=sw); cs.append(x+(A-sp)/2); x+=A
        try: r=crops(aug(im,rng))
        except Exception: continue
        if neg:
            for c,z in r: 
                if z.sum()>25 and (z.sum(0)>.5).sum()>7: X.append(z); Y.append(20)
        else:
            if len(r)!=len(cs): continue
            r.sort(key=lambda q:q[0])
            for (c,z),e,dg in zip(r,cs,ds):
                if abs(c-e)>size*.35: break
                X.append(z); Y.append(dg+(0 if k=='la' else 10))
    return np.array(X,np.float16),np.array(Y,np.uint8)
def fonts():
    r=[]
    for p in glob.glob('ttf/*.ttf'):
        ks=os.path.basename(p).split('__')[0].split('_')
        r.append((ks,p))
    ara=[x for x in r if 'la' not in x[0]]; la=[x for x in r if 'la' in x[0]]
    return ara*3+la   # weight to Persian
if __name__=='__main__':
    print('raqm',features.check('raqm')); F=fonts()
    names=['none']; hold=set(); 
    key=lambda x:x[1].split('__')[1]; hold={k for k in map(key,F) if k.startswith(('amiri','rakkas','sahel','lora'))}; print('held out',hold)
    tr=[x for x in F if key(x) not in hold or '--all' in sys.argv]; te=[x for x in F if key(x) in hold]
    with Pool(4) as p:
        for nm,fs,j,c in (('tr',tr,130,900),('te',te,4,600)):
            R=p.map(work,[(i+(0 if nm=='tr' else 999),fs,c) for i in range(j)],1)
            X=np.concatenate([r[0] for r in R]);Y=np.concatenate([r[1] for r in R]); print(nm,X.shape,np.bincount(Y)); np.savez(nm+'.npz',X=X,Y=Y)
