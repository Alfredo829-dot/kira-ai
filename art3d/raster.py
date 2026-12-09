import numpy as np, numba as nb, math
@nb.njit(cache=True)
def _zbuf(P, F, W, H, depth, fid):
    for f in range(F.shape[0]):
        a, b, c = F[f, 0], F[f, 1], F[f, 2]
        x0, y0, z0 = P[a, 0], P[a, 1], P[a, 2]; x1, y1, z1 = P[b, 0], P[b, 1], P[b, 2]; x2, y2, z2 = P[c, 0], P[c, 1], P[c, 2]
        mnx = max(int(math.floor(min(x0, x1, x2))), 0); mxx = min(int(math.ceil(max(x0, x1, x2))), W - 1)
        mny = max(int(math.floor(min(y0, y1, y2))), 0); mxy = min(int(math.ceil(max(y0, y1, y2))), H - 1)
        den = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
        if abs(den) < 1e-12: continue
        for y in range(mny, mxy + 1):
            for x in range(mnx, mxx + 1):
                px, py = x + 0.5, y + 0.5
                w0 = ((y1 - y2) * (px - x2) + (x2 - x1) * (py - y2)) / den
                w1 = ((y2 - y0) * (px - x2) + (x0 - x2) * (py - y2)) / den
                w2 = 1 - w0 - w1
                if w0 < 0 or w1 < 0 or w2 < 0: continue
                z = w0 * z0 + w1 * z1 + w2 * z2
                if z < depth[y, x]: depth[y, x] = z; fid[y, x] = f
def view_mat(az_deg):
    # cámara ortográfica mirando al personaje; az=0 = de frente (cámara en -Y mirando +Y)
    a = math.radians(az_deg); ca, sa = math.cos(a), math.sin(a)
    # ejes de la cámara: derecha, arriba, hacia adentro (profundidad)
    right = np.array([ca, sa, 0.0]); fwd = np.array([-sa, ca, 0.0]); up = np.array([0, 0, 1.0])
    return right, up, fwd
def project(V, az, s, cx, cy):
    r, u, f = view_mat(az)
    return np.stack([cx + s * (V @ r), cy - s * (V @ u), V @ f], 1)
def render(V, F, az, W, H, s, cx, cy):
    P = project(V, az, s, cx, cy).astype(np.float64)
    depth = np.full((H, W), 1e9); fid = np.full((H, W), -1, np.int64)
    _zbuf(P, F.astype(np.int64), W, H, depth, fid)
    return depth, fid, P
