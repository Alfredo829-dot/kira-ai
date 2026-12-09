import numpy as np
from PIL import Image
from scipy import ndimage as ndi
rng = np.random.default_rng(3)
S = 1024
def strands(w, h, base, hi, streak=None, streak_frac=(0.3, 0.7), n=2200):
    img = np.zeros((h, w, 3)); a = np.zeros((h, w)); yy = np.arange(h)[:, None] / h
    acc = np.zeros((h, w)); colacc = np.zeros((h, w, 3)); xs = np.arange(w)[None, :]
    for _ in range(n):
        x0 = rng.uniform(0, w); wav = rng.uniform(0, 6) ; ph = rng.uniform(0, 6.3)
        x = x0 + wav * np.sin(yy[:, 0] * rng.uniform(4, 9) + ph)
        end = rng.uniform(0.75, 1.0)          # largo del pelo (puntas desparejas)
        width = rng.uniform(0.45, 1.1)
        prof = np.exp(-((xs - x[:, None]) / width) ** 2) * (yy < end)
        fx = x0 / w
        if streak is not None and streak_frac[0] < fx < streak_frac[1] and rng.random() < 0.85: c = np.array(streak) * rng.uniform(0.75, 1.15)
        else: c = np.array(base) + (np.array(hi) - np.array(base)) * rng.random() ** 3
        acc += prof; colacc += prof[..., None] * c
    col = colacc / np.maximum(acc, 1e-6)[..., None]
    alpha = np.clip(acc * 0.9, 0, 1)
    # orillas de la tarjeta más ralas
    edge = np.minimum(xs, w - 1 - xs) / (w * 0.12); alpha *= np.clip(edge, 0, 1) ** 0.7
    # brillo anisotrópico (banda de luz)
    band = 1 + 0.18 * np.exp(-((yy - 0.22) / 0.05) ** 2)
    col = col * band[..., None] if col.ndim == 3 else col
    return np.clip(col, 0, 255), alpha
cols = []
for kind in ('k', 'p', 'w'):
    w = S // 3 + (1 if kind == 'w' else 0)
    if kind == 'k': c, a = strands(w, S, (14, 12, 18), (70, 62, 84))
    elif kind == 'p': c, a = strands(w, S, (14, 12, 18), (60, 55, 75), streak=(150, 80, 225), streak_frac=(0.25, 0.75))
    else: c, a = strands(w, S, (200, 175, 235), (240, 236, 250), streak=(160, 100, 235), streak_frac=(0.0, 0.35))
    cols.append(np.dstack([c, a * 255]))
atlas = np.concatenate(cols, 1)[:, :S]
Image.fromarray(atlas.astype(np.uint8), 'RGBA').save('hair_atlas.png')
# ---------- trenza: textura de lóbulo (mitad morada, mitad blanca), hebras a lo largo ----------
B = 256; yy, xx = np.mgrid[0:B, 0:B] / B
PUR, WHT = np.array([150., 82, 228]), np.array([236., 230, 248])
col = np.where((xx < 0.5)[..., None], PUR, WHT)
lu = (xx % 0.5) / 0.5
ph = rng.uniform(0, 6.28, 40)
lines = 0.78 + 0.22 * np.sin(yy * 2 * np.pi * 23 + 0.6 * np.sin(lu * 9)) * np.cos(yy * 2 * np.pi * 7 + 1.3)
ends = np.sin(np.pi * np.clip(lu * 1.08 - 0.04, 0, 1)) ** 0.45
img = col * (lines * (0.4 + 0.65 * ends))[..., None]
Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)).save('braid_tex.png')
print('ok')
