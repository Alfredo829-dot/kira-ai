import sys
from rembg import remove, new_session
from PIL import Image
im=Image.open('input/kira-full.jpg').convert('RGB')
for m in ['isnet-anime','birefnet-general']:
    try:
        s=new_session(m)
        out=remove(im,session=s,alpha_matting=False)
        out.save(f'art/cut-{m}.png'); print('ok',m)
    except Exception as e: print('fail',m,e)
