import numpy as np, sys
from PIL import Image
from raster import render
d = np.load('posed.npz'); V, F = d['V'], d['F']
img, az, s, cx, cy, out = sys.argv[1], float(sys.argv[2]), float(sys.argv[3]), float(sys.argv[4]), float(sys.argv[5]), sys.argv[6]
im = Image.open(img).convert('RGB'); W, H = im.size
depth, fid, P = render(V, F, az, W, H, s, cx, cy)
a = np.asarray(im).astype(np.float32)
m = fid >= 0
edge = m ^ np.roll(m, 1, 0) | m ^ np.roll(m, 1, 1)
a[m] = a[m] * 0.6 + np.array([0, 255, 120]) * 0.4
a[edge] = [255, 255, 0]
Image.fromarray(a.astype(np.uint8)).resize((W // 2, H // 2)).save(out)
