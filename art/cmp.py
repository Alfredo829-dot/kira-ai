from PIL import Image
for m in ['isnet-anime','birefnet-general']:
    c=Image.open(f'art/cut-{m}.png')
    bg=Image.new('RGBA',c.size,(40,20,50,255)); bg.alpha_composite(c); bg.convert('RGB').save(f'art/cmp-{m}.jpg')
    bg.crop((150,0,650,500)).convert('RGB').save(f'art/cmpz-{m}.jpg')
