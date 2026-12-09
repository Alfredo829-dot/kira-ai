import sys
from rembg import remove, new_session
from PIL import Image
im=Image.open('art/v15/kira-redesign.jpg').convert('RGB')
for m in sys.argv[1:]:
    try:
        s=new_session(m); out=remove(im,session=s,alpha_matting=False,only_mask=True)
        out.save(f'art/v15/mask-{m}.png'); print('ok',m,flush=True)
    except Exception as e: print('fail',m,e,flush=True)
