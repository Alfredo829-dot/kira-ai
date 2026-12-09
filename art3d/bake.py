# Pinta la textura (UV de MakeHuman) proyectando las vistas de referencia sobre el cuerpo posado.
import numpy as np, numba as nb, math, sys, json
from PIL import Image
from scipy import ndimage as ndi
from raster import render, view_mat
TS = int(sys.argv[1]) if len(sys.argv) > 1 else 2048
d = np.load('posed.npz'); V, F, UV, N = d['V'].astype(np.float64), d['F'], d['UV'], d['N'].astype(np.float64)
ARMW, HEADW, LEGW, HANDW, TIPW = d['ARMW'], d['HEADW'], d['LEGW'], d['HANDW'], d['TIPW']
VIEWS = json.load(open('views.json'))

@nb.njit(cache=True)
def uv_raster(UV, F, TS, fid, bary):
    for f in range(F.shape[0]):
        x0, y0 = UV[f, 0, 0] * TS, (1 - UV[f, 0, 1]) * TS; x1, y1 = UV[f, 1, 0] * TS, (1 - UV[f, 1, 1]) * TS; x2, y2 = UV[f, 2, 0] * TS, (1 - UV[f, 2, 1]) * TS
        den = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
        if abs(den) < 1e-12: continue
        for y in range(max(int(min(y0, y1, y2)) - 1, 0), min(int(max(y0, y1, y2)) + 2, TS)):
            for x in range(max(int(min(x0, x1, x2)) - 1, 0), min(int(max(x0, x1, x2)) + 2, TS)):
                px, py = x + .5, y + .5
                w0 = ((y1 - y2) * (px - x2) + (x2 - x1) * (py - y2)) / den; w1 = ((y2 - y0) * (px - x2) + (x0 - x2) * (py - y2)) / den; w2 = 1 - w0 - w1
                if w0 < -0.02 or w1 < -0.02 or w2 < -0.02: continue
                fid[y, x] = f; bary[y, x, 0] = w0; bary[y, x, 1] = w1; bary[y, x, 2] = w2
fid = np.full((TS, TS), -1, np.int64); bary = np.zeros((TS, TS, 3))
uv_raster(UV.astype(np.float64), F.astype(np.int64), TS, fid, bary)
m = fid >= 0; fi = fid[m]; b = bary[m]
tri = F[fi]
P = (V[tri] * b[..., None]).sum(1); Nn = (N[tri] * b[..., None]).sum(1); Nn /= np.linalg.norm(Nn, axis=1, keepdims=True) + 1e-9
arm = (ARMW[tri] * b).sum(1); head = (HEADW[tri] * b).sum(1); leg = (LEGW[tri] * b).sum(1)
print('texels', m.sum())

def knot_map(knots, z):
    ks = sorted(knots, key=lambda k: k[0]); kz = np.array([k[0] for k in ks])
    return [np.interp(z, kz, np.array([k[i] for k in ks])) for i in range(1, 4)]
def extent(z, sel_mask, u_all, zall, band=0.008):
    # ancho proyectado (u) de la malla seleccionada a la altura z
    lo, hi = [], []
    for zz in z:
        s = sel_mask & (np.abs(zall - zz) < band)
        lo.append(u_all[s].min() if s.any() else 0); hi.append(u_all[s].max() if s.any() else 0)
    return np.array(lo), np.array(hi)

acc = np.zeros((len(P), 3)); wacc = np.zeros(len(P)); best = np.zeros(len(P)); bcol = np.zeros((len(P), 3))
for vw in VIEWS:
    im = np.asarray(Image.open(vw['img']).convert('RGB')).astype(np.float32); H, W = im.shape[:2]
    if 'mask' in vw:
        mk = np.asarray(Image.open(vw['mask']).convert('L').resize((W, H))).astype(np.float32) / 255
    else: mk = np.ones((H, W), np.float32)
    az = vw['az']; r, u, f = view_mat(az)
    # visibilidad: z-buffer ortográfico isotrópico
    S = 1400; ZW, ZH = 1400, 2600
    depth, _, Pv = render(V, F, az, ZW, ZH, S, ZW / 2, ZH - 100)
    pu = P @ r; pz = P[:, 2]; pd = P @ f
    zx = (ZW / 2 + S * pu).astype(int).clip(0, ZW - 1); zy = (ZH - 100 - S * pz).astype(int).clip(0, ZH - 1)
    dmin = ndi.minimum_filter(depth, 3)[zy, zx]
    vis = pd <= dmin + 0.012
    facing = np.clip(-(Nn @ f), 0, 1) ** vw.get('pow', 2.0)
    vu = V @ r; vz = V[:, 2]
    out_x = np.zeros(len(P)); out_y = np.zeros(len(P)); ok = np.zeros(len(P), bool)
    for part, sel_t, sel_v in (('torso', (arm < .5) & (head < .5), (ARMW < .5) & (HEADW < .5)), ('head', head >= .5, HEADW >= .5), ('arm', arm >= .5, ARMW >= .5)):
        kn = vw.get(part)
        if not kn: continue
        kz = np.array(sorted(k[0] for k in kn))
        lo, hi = extent(kz, sel_v, vu, vz, 0.01 if part != 'arm' else 0.02)
        if part == 'arm':  # brazos: extremo exterior de cada brazo -> orilla de imagen
            pass
        sel = sel_t & (pz >= kz.min() - 0.02) & (pz <= kz.max() + 0.02)
        zz = pz[sel]; Lo = np.interp(zz, kz, lo); Hi = np.interp(zz, kz, hi)
        y, xl, xr = knot_map(kn, zz)
        t = (pu[sel] - Lo) / np.maximum(Hi - Lo, 1e-4)
        out_x[sel] = xl + t * (xr - xl); out_y[sel] = y; ok[sel] = True
    ix = out_x.round().astype(int); iy = out_y.round().astype(int)
    inside = ok & (ix >= 0) & (ix < W) & (iy >= 0) & (iy < H) & vis
    col = np.zeros((len(P), 3)); col[inside] = im[iy[inside], ix[inside]]
    R_, G_, B_ = col[:, 0], col[:, 1], col[:, 2]
    hairpx = ((B_ > G_ + 35) & (B_ > 80)) | ((R_ + G_ + B_ > 560) & (pz > 1.0))
    inside &= ~(hairpx & (head < .5))
    w = facing * inside * vw.get('w', 1.0) * np.where(inside, mk[iy.clip(0, H - 1), ix.clip(0, W - 1)], 0)
    acc += col * w[:, None]; wacc += w
    upd = w > best; best[upd] = w[upd]; bcol[upd] = col[upd]
    if az == 0: FRONTCOL = col.copy(); FRONTOK = inside.copy()
    print(vw['img'], 'cubre', int((w > 0.05).sum()))
cc = acc / np.maximum(wacc, 1e-6)[:, None]
sk = (wacc > 0.3) & (cc[:, 0] > cc[:, 1] + 25) & (cc[:, 1] > cc[:, 2]) & (cc[:, 0] > 120)
SKIN = np.median(cc[sk], 0) if sk.sum() > 100 else np.array([190., 136, 108]); SKIN = SKIN * np.array([0.93, 0.9, 0.86]); print('SKIN', SKIN)
col = np.where(wacc[:, None] > 1e-3, acc / np.maximum(wacc, 1e-6)[:, None], SKIN)
lum = bcol.sum(1)
isskin = (lum > 150) & (lum < 560) & ~((bcol[:, 2] > bcol[:, 1] + 30)) & (best > 1e-3)
shade = np.ones(len(lum))
col = np.where((best > 1e-3)[:, None], bcol, SKIN)
col[isskin] = SKIN * shade[isskin, None]
col[best <= 1e-3] = SKIN
# ---------- reglas limpias (lo que la proyección hace mal) ----------
X, Y, Z = P[:, 0], P[:, 1], P[:, 2]
HAIRC = np.array([24., 21, 28]); BLACK = np.array([26., 24, 29]); WHITE = np.array([226., 224, 230])
# 1) cabeza: solo la máscara de frente (vista frontal); lo demás lo tapa el pelo
fcol = FRONTCOL; ffront = (Nn @ np.array([0, -1., 0])) > 0.2
hsel = head >= .5
col[hsel] = HAIRC
okf = hsel & ffront & FRONTOK & (Z < 1.655)
col[okf] = fcol[okf]
# 2) brazos: piel (guantes después)
col[(arm >= .5) & (head < .5)] = SKIN
# 3) hombros: el pelo negro no es tirante
sh = (head < .5) & (arm < .5) & (Z > 1.33) & (np.abs(X) > 0.075)
col[sh] = SKIN
# 4) short procedural (negro con franjas blancas)
top = 0.93 + 0.04 * np.clip((Y + 0.06) / 0.15, 0, 1)
hem = 0.745 + 0.03 * np.clip((np.abs(X) - 0.09) / 0.08, 0, 1)
shorts = (head < .5) & (arm < .5) & (Z < top) & (Z > hem)
fly = (Y < -0.02) & (Z > 0.845) & (np.abs(X) < 0.05 * (Z - 0.845) / 0.085)
xc = np.sign(X) * 0.09; phi = np.degrees(np.arctan2(-(Y + 0.01), np.abs(X) - 0.09))
stripe = ((phi > 33) & (phi < 39)) | ((phi > 45) & (phi < 51)) | ((phi > -72) & (phi < -52) & (Z < top - 0.02))
inleg = Z < 0.86
col[shorts & ~fly] = BLACK
col[shorts & ~fly & stripe & (inleg | (phi < 0))] = WHITE
# cinturilla/costura un poco más oscura
col[shorts & ~fly & (np.abs(Z - top) < 0.006)] = [14, 13, 16]
# 5) piernas debajo del short: piel
col[(head < .5) & (arm < .5) & (Z <= hem)] = SKIN
# piernas y pies: piel; pies: botas negras
foot = leg > 0.5
col[foot & (P[:, 2] < 0.14)] = [22, 20, 26]
hand = (HANDW[tri] * b).sum(1); tip = (TIPW[tri] * b).sum(1)
col[(hand > 0.45) & (tip < 0.5)] = [20, 19, 22]   # guantes sin dedos
tex = np.zeros((TS, TS, 3), np.float32); tex[m] = col
# dilatar orillas de islas UV
filled = m.copy()
for _ in range(12):
    g = ndi.grey_dilation(tex, size=(3, 3, 1)); nm = ndi.binary_dilation(filled) & ~filled
    tex[nm] = g[nm]; filled |= nm
Image.fromarray(tex.clip(0, 255).astype(np.uint8)).save('body_tex.png'); print('ok body_tex.png')
