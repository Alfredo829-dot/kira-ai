import sys
from PIL import Image, ImageDraw
im = Image.open(sys.argv[1]).convert('RGB'); W, H = im.size; st = int(sys.argv[3]) if len(sys.argv) > 3 else 100
d = ImageDraw.Draw(im)
for x in range(0, W, st): d.line([(x, 0), (x, H)], fill=(0, 255, 0) if x % (st*5) else (255, 255, 0), width=1); d.text((x + 2, 2), str(x), fill=(255, 255, 0))
for y in range(0, H, st): d.line([(0, y), (W, y)], fill=(0, 255, 0) if y % (st*5) else (255, 255, 0), width=1); d.text((2, y + 2), str(y), fill=(255, 255, 0))
im.resize((W * 900 // H, 900)).save(sys.argv[2])
