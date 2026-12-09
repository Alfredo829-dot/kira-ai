# Pelo de Kira en pose de descanso: casco, fleco, mechones de la cara, 2 coletas (tarjetas) y 2 trenzas (tubos) + cadenas de huesos.
import numpy as np, json
from scipy.interpolate import CubicSpline
rng = np.random.default_rng(7)
d = np.load('posed.npz'); V = d['V']; TOR = V[(d['ARMW'] < 0.5) & (d['HEADW'] < 0.5)]
def surf_front(x, z, r=0.018):
    s = TOR[(np.abs(TOR[:, 0] - x) < r) & (np.abs(TOR[:, 2] - z) < r)]
    return s[:, 1].min() if len(s) else 9.0
def surf_back(x, z, r=0.018):
    s = TOR[(np.abs(TOR[:, 0] - x) < r) & (np.abs(TOR[:, 2] - z) < r)]
    return s[:, 1].max() if len(s) else -9.0
def spline(pts, n):
    pts = np.array(pts, float); L = np.r_[0, np.cumsum(np.linalg.norm(np.diff(pts, axis=0), axis=1))]
    cs = CubicSpline(L, pts, bc_type='natural'); t = np.linspace(0, L[-1], n); return cs(t), t / L[-1]
meshes = []; chains = {}
def add_chain(name, pts, nb):
    P, _ = spline(pts, 200); L = np.r_[0, np.cumsum(np.linalg.norm(np.diff(P, axis=0), axis=1))]
    idx = [np.searchsorted(L, L[-1] * k / nb) for k in range(nb + 1)]; idx[-1] = len(P) - 1
    chains[name] = [P[i].tolist() for i in idx]
def weights_for(chain, tt):
    nb = len(chains[chain]) - 1; f = np.clip(tt * nb - 0.5, 0, nb - 1)
    i0 = np.floor(f).astype(int); a = f - i0; i1 = np.minimum(i0 + 1, nb - 1)
    return np.stack([i0, i1], 1), np.stack([1 - a, a], 1)
def card(center, tt, normal_fn, width, u0, u1, chain, mat, taper=0.35):
    n = len(center); T = np.gradient(center, axis=0); T /= np.linalg.norm(T, axis=1, keepdims=True)
    Nn = np.array([normal_fn(c) for c in center]); S = np.cross(T, Nn); S /= np.linalg.norm(S, axis=1, keepdims=True) + 1e-9
    w = width * (1 - taper * tt ** 1.5)[:, None]
    vL = center - S * w / 2; vR = center + S * w / 2
    Vv = np.empty((2 * n, 3)); Vv[0::2] = vL; Vv[1::2] = vR
    UVv = np.empty((2 * n, 2)); UVv[0::2, 0] = u0; UVv[1::2, 0] = u1; UVv[0::2, 1] = 1 - tt; UVv[1::2, 1] = 1 - tt
    F = []
    for i in range(n - 1): a, b, c, e = 2 * i, 2 * i + 1, 2 * i + 2, 2 * i + 3; F += [[a, b, e], [a, e, c]]
    bi, bw = weights_for(chain, np.repeat(tt, 2)) if chain else (None, None)
    meshes.append(dict(V=Vv, UV=UVv, F=np.array(F), chain=chain, bi=bi, bw=bw, mat=mat))
def tube(center, tt, radius, chain, mat, seg=10, urep=1.0, vrep=8.0):
    n = len(center); T = np.gradient(center, axis=0); T /= np.linalg.norm(T, axis=1, keepdims=True)
    up = np.array([0, 0, 1.0]); A = np.cross(T, [1.0, 0, 0]); A /= np.linalg.norm(A, axis=1, keepdims=True); B = np.cross(T, A)
    Vv, UVv = [], []
    for i in range(n):
        for k in range(seg + 1):
            th = 2 * np.pi * k / seg; r = radius[i]
            Vv.append(center[i] + r * (np.cos(th) * A[i] + np.sin(th) * B[i])); UVv.append([urep * k / seg, vrep * (1 - tt[i])])
    F = []
    for i in range(n - 1):
        for k in range(seg):
            a = i * (seg + 1) + k; b = a + 1; c = a + seg + 1; e = c + 1; F += [[a, c, b], [b, c, e]]
    bi, bw = weights_for(chain, np.repeat(tt, seg + 1))
    meshes.append(dict(V=np.array(Vv), UV=np.array(UVv), F=np.array(F), chain=chain, bi=bi, bw=bw, mat=mat))

# atlas de pelo: u 0-.33 negro, .33-.66 negro con mechón morado, .66-1 blanco/lila
COLS = {'k': (0.0, 0.33), 'p': (0.34, 0.66), 'w': (0.67, 1.0)}
for side in (1, -1):
    sn = 'L' if side > 0 else 'R'
    # ---------- coleta ----------
    tie = np.array([0.072 * side, 0.012, 1.672])
    base = [tie, [0.11 * side, 0.035, 1.69], [0.165 * side, 0.065, 1.62], [0.215 * side, 0.095, 1.45], [0.21 * side, 0.105, 1.22], [0.195 * side, 0.115, 1.0], [0.175 * side, 0.11, 0.80]]
    add_chain('pony' + sn, base, 6)
    for c in range(16):
        off = rng.uniform(-1, 1); lat = np.array([side * 0.05 * off, 0.045 * rng.uniform(-1, 1), 0])
        L_end = rng.uniform(0.78, 0.95)
        pts = [np.array(p, float) + lat * min(1, k / 2) for k, p in enumerate(base)]
        pts[-1][2] = L_end
        P, tt = spline(pts, 60)
        ph = rng.uniform(0, 6.28); P[:, 0] += side * 0.018 * np.sin(tt * 14 + ph) * tt; P[:, 1] += 0.012 * np.cos(tt * 11 + ph) * tt
        for i in range(len(P)):   # no atravesar espalda/nalgas
            if P[i, 2] < 1.45: P[i, 1] = max(P[i, 1], surf_back(P[i, 0], P[i, 2]) + 0.03)
        col = 'p' if c in (2, 6, 11) else 'w' if c in (4, 13) else 'k'
        u0, u1 = COLS[col]; uu = rng.uniform(0, 0.08)
        out = lambda q, s=side: np.array([s * 0.8, 0.6, 0]) / 1.0
        card(P, tt, out, rng.uniform(0.04, 0.065), u0 + uu * 0.3, u1 - (0.08 - uu) * 0.3, 'pony' + sn, 'hair', taper=0.55)
    # liga
    meshes.append(None)
    # ---------- trenza ----------
    bp = [[0.078 * side, 0.03, 1.565], [0.11 * side, -0.005, 1.47], [0.145 * side, -0.045, 1.39]]
    for z in (1.32, 1.22, 1.12, 1.02, 0.95):
        x = 0.152 * side; yf = surf_front(x, z); yf = -0.06 if yf > 5 else yf
        bp.append([x, min(yf - 0.028, -0.03), z])
    add_chain('braid' + sn, bp, 5)
    P, tt = spline(bp, 400)
    Lc = np.r_[0, np.cumsum(np.linalg.norm(np.diff(P, axis=0), axis=1))]; Ltot = Lc[-1]
    nl = int(Ltot / 0.0165)
    for k in range(nl):
        a = (k + 0.5) / nl; i = min(int(a * (len(P) - 1)), len(P) - 2)
        c = P[i]; T = P[i + 1] - P[i]; T /= np.linalg.norm(T)
        A = np.cross(T, [0, 1.0, 0]); A /= np.linalg.norm(A); Bv = np.cross(T, A)
        sgn = 1 if k % 2 == 0 else -1; sc = 1 - 0.3 * a
        ctr = c + A * 0.0062 * sgn * sc
        ax = T * np.cos(0.45) + A * (-sgn) * np.sin(0.45)
        bx = np.cross(ax, Bv); bx /= np.linalg.norm(bx)
        lo_V, lo_UV, lo_F = [], [], []
        nu, nv = 10, 7; rl, rw, rd = 0.0245 * sc, 0.0138 * sc, 0.0135 * sc
        u0 = 0.03 if (k // 1) % 3 != 2 else 0.53
        for j in range(nv + 1):
            th = np.pi * j / nv
            for q in range(nu + 1):
                ph = 2 * np.pi * q / nu
                p = ctr + ax * rl * np.cos(th) + bx * rw * np.sin(th) * np.cos(ph) + Bv * rd * np.sin(th) * np.sin(ph)
                lo_V.append(p); lo_UV.append([u0 + 0.44 * j / nv, q / nu])
        for j in range(nv):
            for q in range(nu):
                aa = j * (nu + 1) + q; bb = aa + 1; cc = aa + nu + 1; ee = cc + 1; lo_F += [[aa, cc, bb], [bb, cc, ee]]
        bi, bw = weights_for('braid' + sn, np.full(len(lo_V), a))
        meshes.append(dict(V=np.array(lo_V), UV=np.array(lo_UV), F=np.array(lo_F), chain='braid' + sn, bi=bi, bw=bw, mat='braid'))
    P = P[::4]; tt = np.linspace(0, 1, len(P))
    # borla de la trenza (tarjetas)
    tip = P[-1]; T = P[-1] - P[-4]; T /= np.linalg.norm(T)
    for k in range(3):
        a = k * np.pi / 3; pts = [tip - T * 0.01, tip + T * 0.03 + 0.004 * np.array([np.cos(a), np.sin(a), 0]), tip + T * 0.07 + 0.012 * np.array([np.cos(a), np.sin(a), 0])]
        Q, qt = spline(pts, 10)
        card(Q, qt, lambda q, a=a: np.array([np.cos(a + 1.57), np.sin(a + 1.57), 0]), 0.03, *COLS['w'], 'braid' + sn, 'hair', taper=0.6)
        meshes[-1]['bi'][:] = 4; meshes[-1]['bw'][:] = [1, 0]
    # ---------- mechón que enmarca la cara ----------
    fp = [[0.03 * side, -0.085, 1.69], [0.075 * side, -0.095, 1.64], [0.093 * side, -0.09, 1.56], [0.098 * side, -0.07, 1.48], [0.11 * side, -0.05, 1.40], [0.12 * side, -0.04, 1.30]]
    add_chain('frame' + sn, fp, 3)
    for c in range(2):
        pts = [np.array(p) + np.array([side * 0.006 * c, 0.008 * c, 0]) for p in fp]
        pts[-1][2] += 0.04 * c
        P, tt = spline(pts, 40)
        card(P, tt, lambda q, s=side: np.array([s * 0.9, -0.45, 0]), 0.032, *(COLS['w'] if c != 1 else COLS['p']), 'frame' + sn, 'hair', taper=0.6) if False else card(P, tt, lambda q, s=side: np.array([s * 0.9, -0.45, 0]), 0.022, *(COLS['w'] if c == 0 else COLS['p']), 'frame' + sn, 'hair', taper=0.6)

meshes = [m for m in meshes if m is not None]
# ---------- casco (elipsoide) ----------
C = np.array([0, -0.035, 1.585]); R = np.array([0.094, 0.104, 0.113])
nu, nv = 48, 36; Vc, UVc = [], []
for j in range(nv + 1):
    th = np.pi * j / nv
    for i in range(nu + 1):
        ph = 2 * np.pi * i / nu
        p = C + R * np.array([np.sin(th) * np.cos(ph), np.sin(th) * np.sin(ph), np.cos(th)])
        Vc.append(p); UVc.append([0.02 + 0.29 * i / nu, 1 - 0.9 * j / nv])
Vc = np.array(Vc); keep = lambda p: not ((p[1] < -0.06 and p[2] < 1.64) or (abs(p[0]) > 0.05 and p[2] < 1.605 and p[1] < 0.015) or p[2] < 1.49 or (p[1] < -0.02 and p[2] < 1.55))
Fc = []
for j in range(nv):
    for i in range(nu):
        a = j * (nu + 1) + i; b = a + 1; c = a + nu + 1; e = c + 1
        if all(keep(Vc[q]) for q in (a, b, c, e)): Fc += [[a, c, b], [b, c, e]]
meshes.append(dict(V=Vc, UV=np.array(UVc), F=np.array(Fc), chain=None, bi=None, bw=None, mat='cap'))
# ---------- mechones jalados hacia las ligas (dan dirección al casco) ----------
def on_cap(p, off=0.006):
    q = (p - C) / R; q /= np.linalg.norm(q); n = q / R; n /= np.linalg.norm(n); return C + q * R + n * off
for side in (1, -1):
    tie = np.array([0.072 * side, 0.012, 1.672]); sn = 'L' if side > 0 else 'R'
    for k in range(22):
        ang = np.radians(rng.uniform(-80, 260))
        start = C + np.array([R[0] * 0.95 * np.cos(ang) * (0.5 + 0.5 * (side * np.cos(ang) > 0)), R[1] * np.sin(ang), -0.02 + rng.uniform(-0.03, 0.04)])
        if np.sign(start[0]) != side and abs(start[0]) > 0.01: start[0] *= 0.15
        if start[1] < -0.06: start[2] = max(start[2], 1.66)
        pts = [on_cap(start + (tie - start) * a, 0.004 + 0.004 * a) for a in np.linspace(0, 1, 6)]
        P, tt = spline(pts, 16)
        nfun = lambda q: (q - C) / np.linalg.norm(q - C)
        card(P, tt, nfun, 0.03, *COLS['k'], None, 'hair', taper=0.5)

# ---------- fleco (tarjetas que caen sobre la frente hasta la máscara) ----------
nx, nz = 14, 6; Vb, UVb = [], []
for j in range(nz + 1):
    for i in range(nx + 1):
        x = -0.074 + 0.148 * i / nx; z = 1.676 - (1.676 - 1.612) * j / nz
        th = np.arccos(np.clip((z - C[2]) / R[2], -1, 1)); rr = np.sin(th)
        y = C[1] - R[1] * np.sqrt(max(rr ** 2 - (x / R[0]) ** 2, 0.03)) - 0.006 - 0.004 * j / nz
        Vb.append([x * (1 + 0.04 * j / nz), y, z]); UVb.append([0.01 + 0.31 * i / nx, 0.6 - 0.6 * (j / nz)])
Fb = []
for j in range(nz):
    for i in range(nx):
        a_ = j * (nx + 1) + i; b_ = a_ + 1; c_ = a_ + nx + 1; e_ = c_ + 1; Fb += [[a_, b_, e_], [a_, e_, c_]]
meshes.append(dict(V=np.array(Vb), UV=np.array(UVb), F=np.array(Fb), chain=None, bi=None, bw=None, mat='hair'))
json.dump(chains, open('chains.json', 'w'))
out = {}
for i, m in enumerate(meshes):
    for k in ('V', 'UV', 'F', 'bi', 'bw'):
        if m[k] is not None: out[f'{i}_{k}'] = np.asarray(m[k])
    out[f'{i}_meta'] = np.array([m['mat'], m['chain'] or ''])
np.savez('hair.npz', n=len(meshes), **out)
print('meshes', len(meshes), 'tris', sum(len(m['F']) for m in meshes), 'chains', {k: len(v) - 1 for k, v in chains.items()})
