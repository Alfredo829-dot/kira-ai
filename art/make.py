import numpy as np
from PIL import Image, ImageDraw, ImageFilter
c=np.asarray(Image.open('art/cut-birefnet-general.png').convert('RGBA')).astype(np.float32)
a=c[...,3:4]/255.0
rgb=c[...,:3]
# defringe: quitar blanco del fondo en bordes semitransparentes
m=(a>0.02)&(a<0.98)
un=np.clip((rgb-(1-a)*255)/np.maximum(a,1e-3),0,255)
rgb=np.where(m,un,rgb)
cut=Image.fromarray(np.concatenate([rgb,a*255],axis=2).astype(np.uint8),'RGBA')
cut.save('art/kira-cut.png')
def grad(W,H):
    y,x=np.mgrid[0:H,0:W].astype(np.float32)
    cx,cy=W/2,H*0.42
    d=np.sqrt(((x-cx)/(W*0.75))**2+((y-cy)/(H*0.6))**2)
    t=np.clip(d,0,1)**1.3
    c0=np.array([58,28,72]); c1=np.array([10,6,14])
    g=c0*(1-t[...,None])+c1*t[...,None]
    return Image.fromarray(g.astype(np.uint8),'RGB').convert('RGBA')
W,H=1080,2340
bg=grad(W,H)
h=1900; s=cut.resize((h,h),Image.LANCZOS)
# fundido suave abajo (corte en muslos)
al=np.asarray(s.split()[3]).astype(np.float32)
f=150; ramp=np.ones(h,np.float32); ramp[h-f:]=np.linspace(1,0,f)**1.2
s.putalpha(Image.fromarray((al*ramp[:,None]).astype(np.uint8)))
top=170
bg.alpha_composite(s,((W-h)//2,top))
bg.convert('RGB').save('app/res/drawable-nodpi/kira_bg.jpg',quality=90)
# avatar (cara con máscara)
def face(size,box=(395,110,655,370),pad_bg=True):
    g=grad(600,600).resize((box[2]-box[0],box[3]-box[1]))
    g.alpha_composite(cut.crop(box))
    return g.resize((size,size),Image.LANCZOS)
av=face(192); mask=Image.new('L',(192,192),0); ImageDraw.Draw(mask).ellipse((0,0,191,191),fill=255)
out=Image.new('RGBA',(192,192),(0,0,0,0)); out.paste(av,(0,0),mask); out.save('app/res/drawable-nodpi/kira_avatar.png')
for d,px in dict(mdpi=48,hdpi=72,xhdpi=96,xxhdpi=144,xxxhdpi=192).items():
    big=face(512,(375,90,675,390)); mk=Image.new('L',(512,512),0); ImageDraw.Draw(mk).ellipse((8,8,503,503),fill=255)
    o=Image.new('RGBA',(512,512),(0,0,0,0)); o.paste(big,(0,0),mk)
    o.resize((px,px),Image.LANCZOS).save(f'app/res/mipmap-{d}/ic_launcher.png')
    if d=='xxxhdpi': o.save('art/icon-512.png')
print('ok')
