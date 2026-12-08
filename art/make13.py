# Kira 1.3 (rig v2: + torso, cadera, hombros, brazos; malla más fina): "rig" tipo Live2D sobre su recorte (sin redibujarla).
# Saca: app/res/raw/kira_rig.bin (pesos por vértice de la malla) y los párpados
# app/res/drawable-nodpi/kira_lid_{l,r}{1,2,3}.webp (mismos colores de su máscara).
import numpy as np, struct, sys
from PIL import Image
from scipy import ndimage as nd

LAYER = 'app/res/drawable-nodpi/kira_layer.webp'
im = np.array(Image.open(LAYER).convert('RGBA')).astype(np.float32)
H, W = im.shape[:2]                      # 1898 x 1080
r, g, b, a = [im[..., i] for i in range(4)]
COLS, ROWS = 72, 126                     # celdas de la malla (~15 px)
PIV = (540.0, 690.0)                     # cuello (gargantilla)

def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1); return t * t * (3 - 2 * t)

yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)

# ---------- cabeza: rígida (cara/máscara nunca se deforma) ----------
ell = ((xx - 540) / 330) ** 2 + ((yy - 330) / 365) ** 2
head = smooth(1.18, 0.92, ell) * smooth(745, 655, yy)
# ---------- pelo: coletas y trenzas (por color, solo a los lados) ----------
lum = (r + g + b) / 3
skin = (r > 140) & (r > g) & (g > b) & (r - b > 25) & ~((b > g + 20) & (b > r * 0.8))
purple = (b > g + 30) & (b > r * 0.75)
white = (lum > 185) & (np.abs(r - b) < 45)
dark = lum < 70
zoneL = xx < 330; zoneR = xx > 752
side = (zoneL | zoneR) & (yy > 60) & (yy < 1545) & ~((xx > 735) & (xx < 875) & (yy > 930) & (yy < 1080))
outer = (xx < 125) | (xx > 955)
low = yy > 760
hair = side & (a > 40) & ~skin & ((purple | white) | (dark & (~low | outer)))
hair = nd.binary_opening(hair, iterations=1); hair = nd.binary_closing(hair, iterations=3)
hairw = nd.gaussian_filter(hair.astype(np.float32), 7); hairw = np.clip(hairw * 1.7, 0, 1)
hairw *= (1 - head)
# ---------- respiración: hombros/pecho suben; cadera y piernas quietas ----------
rise = smooth(1320, 800, yy)
chest = np.exp(-((yy - 1010) / 170) ** 2) * smooth(150, 260, xx) * smooth(930, 820, xx)
# ---------- quijada: dientes de abajo + barbilla (boca se abre tantito) ----------
yc = 550 - 0.001 * (xx - 545) ** 2
jaw = smooth(yc - 10, yc + 14, yy) * smooth(668, 632, yy) * smooth(375, 405, xx) * smooth(718, 690, xx)
# largo de pelo (péndulo): 0 en la raíz, 1 en las puntas
hlen = np.clip((yy - 230) / 1250, 0, 1)
# torso (se ladea desde la cadera; brazos van con los hombros) y cadera (se recarga de lado)
torso = smooth(1520, 1240, yy)
hip = smooth(1240, 1520, yy)
# hombros (encogerse): todo lo de arriba sube, se desvanece hacia el pecho/codos
shrug = smooth(1060, 780, yy)
# brazos: piel/guante a los lados, de codo a mano (movimiento secundario chiquito)
armzone = (((xx < 205) & (yy < 1550)) | ((xx < 128) & (yy >= 1550)) | ((xx > 858) & (yy < 1550)) | ((xx > 915) & (yy >= 1550))) & (yy > 900)
arm = (armzone & (a > 60) & (skin | (lum < 60))).astype(np.float32)
arm = nd.gaussian_filter(arm, 6) * np.clip((yy - 950) / 750, 0, 1) * (1 - hairw)

vx = np.linspace(0, W - 1, COLS + 1); vy = np.linspace(0, H - 1, ROWS + 1)
def samp(m):
    return m[np.round(vy).astype(int)][:, np.round(vx).astype(int)]
chans = [samp(m) for m in (head, hairw, rise, chest, jaw, hlen, torso, hip, shrug, arm)]
out = bytearray(struct.pack('<4i', COLS, ROWS, int(PIV[0]), int(PIV[1])))
q = np.stack([np.clip(np.round(c * 255), 0, 255).astype(np.uint8) for c in chans], -1)
out += q.tobytes()

# ---------- párpados (máscara negra brillante, con línea de pestaña morada) ----------
EYES = {
 'l': {'up': [(387,402),(400,390),(415,379),(435,374),(455,373),(475,378),(495,388),(505,400),(515,416),(520,428)],
       'lo': [(387,402),(400,416),(415,430),(435,438),(455,441),(475,439),(495,435),(505,432),(520,428)]},
 'r': {'up': [(603,419),(612,395),(620,377),(630,364),(640,357),(660,352),(680,353),(700,359),(714,368),(719,380)],
       'lo': [(603,419),(620,419),(640,418),(660,418),(680,417),(690,415),(700,409),(710,399),(716,390),(719,380)]},
}
def curve(pts, xs):
    p = np.array(sorted(pts)); return np.interp(xs, p[:, 0], p[:, 1])
lids = []
for name, e in EYES.items():
    allp = np.array(e['up'] + e['lo']); x0, x1 = allp[:, 0].min(), allp[:, 0].max()
    # para el ojo derecho la orilla derecha es redonda: usamos arriba = mínimo y, abajo = máximo de los puntos
    X = np.arange(x0 - 8, x1 + 9)
    up_pts = e['up']; lo_pts = e['lo']
    T = curve(up_pts, X); B = curve(lo_pts, X)
    inside = (X >= x0) & (X <= x1)
    bx0, by0, bx1, by1 = int(x0 - 14), int(min(T) - 14), int(x1 + 15), int(max(B) + 16)
    sub = im[by0:by1, bx0:bx1].copy(); h, w = sub.shape[:2]
    Ys = np.arange(by0, by1)[:, None]; Xs = np.arange(bx0, bx1)[None, :]
    Ti = np.interp(Xs, X, T); Bi = np.interp(Xs, X, B)
    inX = (Xs >= x0 - 1) & (Xs <= x1 + 1)
    alm = inX & (Ys >= Ti - 3.2) & (Ys <= Bi + 3.2)
    alm = nd.binary_dilation(alm, iterations=1)
    sr, sg, sb = sub[..., 0], sub[..., 1], sub[..., 2]
    bright = (sb > 85) & (sb > sg + 25)
    unknown = alm | (nd.binary_dilation(bright, iterations=2) & nd.binary_dilation(alm, iterations=10))
    fill = sub[..., :3].copy(); known = ~unknown
    base = fill[known].mean(0); fill[unknown] = base
    for _ in range(2500):      # relleno armónico: piel de la máscara con su brillo
        avg = (np.roll(fill, 1, 0) + np.roll(fill, -1, 0) + np.roll(fill, 1, 1) + np.roll(fill, -1, 1)) / 4
        fill[unknown] = avg[unknown]
    fill[unknown] *= 0.82
    outline = sub[..., :3][alm & bright].reshape(-1, 3)
    lash = np.percentile(outline, 80, axis=0) if len(outline) else np.array([200, 120, 255])
    for k, c in enumerate((0.36, 0.7, 1.0), 1):
        E = Ti + c * (Bi - Ti)            # orilla del párpado de arriba
        Lb = Bi - c * 0.0 * (Bi - Ti)
        cover = inX & (Ys >= Ti - 3.4) & (Ys <= E + 1.0)
        if c >= 1: cover = alm
        rgba = np.zeros((h, w, 4), np.float32)
        rgba[..., :3] = fill; rgba[..., 3] = cover * 255.0
        # suavizar orilla
        rgba[..., 3] = nd.gaussian_filter(rgba[..., 3], 0.7) * (nd.binary_dilation(cover, iterations=2))
        # sombra bajo el párpado (sobre el ojo que sigue abierto)
        d = Ys - E
        sh = inX & (d > 0) & (d < 6) & (Ys <= Bi + 2) & ~cover
        rgba[..., :3][sh] = (sub[..., :3][sh] * 0.55)
        rgba[..., 3][sh] = 255 * (1 - (d[sh] / 6)) * 0.9
        # línea de pestaña morada brillante en la orilla
        dist = np.abs(Ys - E); ln = inX & (dist < 4.5) & (Xs >= x0 + 1) & (Xs <= x1 - 1)
        wgt = np.clip(1.6 - dist / 2.2, 0, 1) * ln
        wgt *= np.clip(np.minimum(Xs - x0, x1 - Xs) / 6, 0.25, 1)
        glow = nd.gaussian_filter(wgt, 2.2) * 0.55
        tot = np.clip(np.maximum(wgt, glow), 0, 1)
        col = rgba[..., :3] * (1 - tot[..., None]) + lash[None, None, :] * tot[..., None]
        rgba[..., :3] = col
        rgba[..., 3] = np.maximum(rgba[..., 3], tot * 255 * (rgba[..., 3] > 0) + tot * 255 * 0.9 * (rgba[..., 3] == 0))
        Image.fromarray(np.clip(rgba, 0, 255).astype(np.uint8), 'RGBA').save(f'app/res/drawable-nodpi/kira_lid_{name}{k}.webp', lossless=True)
    lids.append((bx0, by0))
    print(name, 'lid box', bx0, by0, bx1, by1, 'lash', lash.astype(int))
for (x, y) in lids: out += struct.pack('<2i', x, y)
open('app/res/raw/kira_rig.bin', 'wb').write(out)
print('rig', len(out), 'bytes')
# vista previa de pesos
if len(sys.argv) > 1:
    vis = im[..., :3] * 0.45
    vis[..., 0] += head * 140; vis[..., 1] += hairw * 160; vis[..., 2] += jaw * 200
    vis[..., 0] += chest * 60
    vis[..., 1] += arm * 120; vis[..., 2] += arm * 120
    Image.fromarray(np.clip(vis, 0, 255).astype(np.uint8)).resize((540, 949)).save(sys.argv[1])
