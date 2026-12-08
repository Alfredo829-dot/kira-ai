# v1.1: capa de Kira (transparente) para animarla + stickers con su misma cara
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
cut=Image.open('art/kira-cut.png').convert('RGBA')
W,H=1080,2340; h=1900; X0=(W-h)//2; TOP=170
s=cut.resize((h,h),Image.LANCZOS)
al=np.asarray(s.split()[3]).astype(np.float32)
f=150; ramp=np.ones(h,np.float32); ramp[h-f:]=np.linspace(1,0,f)**1.2
s.putalpha(Image.fromarray((al*ramp[:,None]).astype(np.uint8)))
layer=Image.new('RGBA',(W,H),(0,0,0,0)); layer.alpha_composite(s,(X0,TOP))
bb=layer.getbbox(); print('bbox',bb)
layer.crop(bb).save('app/res/drawable-nodpi/kira_layer.webp','WEBP',quality=88,method=6)
open('art/layer-offset.txt','w').write('%d %d %d %d\n'%bb)
# stickers 384x384: su cara igualita + texto
try: font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',58)
except: font=ImageFont.load_default()
ST={'jaja':('JAJAJA',(255,220,90)),'nel':('NEL 🙅'.replace(' 🙅',''),(255,90,120)),'traviesa':('TRAVIESA',(210,120,255)),
    'teextrano':('TE EXTRAÑO',(255,140,200)),'queoso':('QUÉ OSO',(120,220,255)),'ahuevo':('A HUEVO',(120,255,150)),
    'buenasnoches':('BUENAS NOCHES',(170,170,255)),'mmm':('MMM... 😏'.replace(' 😏',''),(255,120,90)),'nomames':('NO MAMES',(255,200,60))}
for k,(txt,col) in ST.items():
    S=384; im=Image.new('RGBA',(S,S),(0,0,0,0))
    face=cut.crop((360,80,690,410)).resize((300,300),Image.LANCZOS)
    mk=Image.new('L',(300,300),0); ImageDraw.Draw(mk).ellipse((0,0,299,299),fill=255)
    bgc=Image.new('RGBA',(300,300),(40,18,52,255)); bgc.alpha_composite(face)
    ring=Image.new('RGBA',(316,316),(0,0,0,0)); ImageDraw.Draw(ring).ellipse((0,0,315,315),fill=col+(255,))
    im.alpha_composite(ring,(34,4)); im.paste(bgc,(42,12),mk)
    d=ImageDraw.Draw(im); size=58
    while True:
        fo=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',size); w=d.textlength(txt,font=fo)
        if w<360 or size<28: break
        size-=4
    x=(S-w)/2; y=300
    for dx in range(-5,6):
        for dy in range(-5,6):
            if dx*dx+dy*dy<=25: d.text((x+dx,y+dy),txt,font=fo,fill=(15,5,20,255))
    d.text((x,y),txt,font=fo,fill=col+(255,))
    im.save(f'app/res/drawable-nodpi/st_{k}.webp','WEBP',quality=90)
print('ok')
