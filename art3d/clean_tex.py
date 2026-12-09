# v1.5: limpia la textura del cuerpo: tirantes/arnés nítidos (sin manchas) + piel con sombreado suave.
import numpy as np
from PIL import Image
from scipy import ndimage as ndi
a = np.asarray(Image.open('body_tex_raw.png').convert('RGB')).astype(np.float32); H, W = a.shape[:2]; s = W / 1024
SKIN = np.array([167., 111, 90])
def eq(c): return np.all(np.abs(a - np.array(c)) < 1.5, -1)
flat = eq(SKIN) | eq((0, 0, 0)) | eq((24, 21, 28)) | eq((26, 24, 29)) | eq((14, 13, 16)) | eq((226, 224, 230))
yy, xx = np.mgrid[0:H, 0:W]
reg = (yy > 40 * s) & (yy < 520 * s) & (xx < 660 * s) & ~((xx > 620 * s) & (yy > 180 * s))
proj = reg & ~flat
lum = a.mean(-1)
dark = proj & (lum < 100)
dark = ndi.median_filter(dark.astype(np.uint8), size=5).astype(bool)
dark = ndi.binary_opening(dark, iterations=1)
lab, n = ndi.label(dark); sz = ndi.sum(dark, lab, range(1, n + 1))
dark = np.isin(lab, np.nonzero(sz >= 260 * s * s)[0] + 1)
dark = ndi.binary_closing(dark, iterations=2)
# zonas gruesas (copas, gargantilla) se quedan como área; tirantes delgados -> esqueleto con ancho parejo
from skimage.morphology import skeletonize, remove_small_objects, remove_small_holes
dark = remove_small_holes(dark, int(400 * s * s))
dt = ndi.distance_transform_edt(dark)
thick = ndi.binary_opening(dt > 5.5 * s / 2, iterations=int(3 * s))
thick = ndi.binary_dilation(thick, iterations=int(3 * s)) & dark
thin = dark & ~thick
sk = skeletonize(thin)
sk = remove_small_objects(sk, max_size=int(18 * s), connectivity=2)
lines = ndi.distance_transform_edt(~sk) <= 2.3 * s
thick = remove_small_holes(ndi.binary_closing(thick, iterations=int(2 * s)), int(900 * s * s))
thick = ndi.binary_opening(thick, iterations=int(2 * s))
dark = (thick | lines) & reg
# borde suave (antialias) pero nítido
soft = ndi.gaussian_filter(dark.astype(np.float32), 0.6 * s)
soft = np.clip((soft - 0.5) * 2.2 + 0.5, 0, 1)
# color del tirante: negro satinado conservando un poco del volumen original (copas)
L = ndi.gaussian_filter(np.where(dark, np.clip(lum, 15, 60), 30), 5.0 * s)
strap = np.stack([L * 0.55 + 12, L * 0.52 + 11, L * 0.6 + 15], -1).clip(10, 70)
# orilla interior un poco más clara = costura/brillo
edge = dark & ~ndi.binary_erosion(dark, iterations=max(1, int(1.5 * s)))
strap[edge] += 10
# piel: donde había proyección no oscura -> piel lisa
out = a.copy()
out[proj] = SKIN
# variación muy sutil de piel (no plana) en todo lo que es piel
skin = eq(SKIN) | proj
rng = np.random.default_rng(5)
nz = ndi.gaussian_filter(rng.standard_normal((H, W)).astype(np.float32), 18 * s); nz /= nz.std() + 1e-6
tone = 1 + 0.025 * nz
out[skin] = (SKIN * tone[skin, None])
# leve rubor en zona alta (pecho/clavícula) y más cálido
warm = np.exp(-((yy - 150 * s) / (90 * s)) ** 2) * reg
out[skin] += (np.array([8., -2, -4]) * warm[skin, None])
# sombra de contacto alrededor del tirante (oclusión) para que se vea encima de la piel
ao = ndi.gaussian_filter(dark.astype(np.float32), 2.5 * s)
out[skin] *= (1 - 0.22 * ao[skin, None])
out = out * (1 - soft[..., None]) + strap * soft[..., None]
Image.fromarray(out.clip(0, 255).astype(np.uint8)).save('body_tex.png')
Image.fromarray(out.clip(0, 255).astype(np.uint8)).save('body_tex.jpg', quality=92)
print('ok', dark.sum())
