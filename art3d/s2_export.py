# Posa los brazos como en las referencias y exporta la malla evaluada (posada) a npz.
import bpy, bmesh, sys, math, numpy as np
from mathutils import Matrix, Vector
argv = sys.argv[sys.argv.index('--') + 1:] if '--' in sys.argv else []
ARM = float(argv[0]) if argv else 12.0   # grados desde la vertical
out = argv[1] if len(argv) > 1 else '/workspace/kira-ai/art3d/posed.npz'
bpy.ops.wm.open_mainfile(filepath='/workspace/kira-ai/art3d/s1.blend')
h = bpy.data.objects['Kira']; rig = bpy.data.objects['Kira.rig']
def arm_down(side):
    pb = rig.pose.bones['upperarm_' + side]
    v = (pb.tail - pb.head).normalized()
    cur = math.degrees(math.atan2(abs(v.x), -v.z))          # ángulo desde -Z
    d = math.radians(cur - ARM)
    R = Matrix.Translation(pb.head) @ Matrix.Rotation(d if v.x > 0 else -d, 4, 'Y') @ Matrix.Translation(-pb.head)
    pb.matrix = R @ pb.matrix
    bpy.context.view_layer.update()
    v2 = (pb.tail - pb.head).normalized(); print('arm', side, round(cur, 1), '->', round(math.degrees(math.atan2(abs(v2.x), -v2.z)), 1))
bpy.context.view_layer.objects.active = rig
bpy.ops.object.mode_set(mode='POSE')
for s in 'lr': arm_down(s)
bpy.ops.object.mode_set(mode='OBJECT')
dg = bpy.context.evaluated_depsgraph_get()
ev = h.evaluated_get(dg); me = ev.to_mesh()
bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.triangulate(bm, faces=bm.faces[:]); bm.to_mesh(me); bm.free()
me.calc_loop_triangles() if hasattr(me, 'calc_loop_triangles') else None
uv = me.uv_layers.active.data
V = np.array([ (h.matrix_world @ v.co)[:] for v in me.vertices ], np.float32)
F = np.array([[l.vertex_index for l in [me.loops[i] for i in p.loop_indices]] for p in me.polygons], np.int32)
UV = np.array([[uv[i].uv[:] for i in p.loop_indices] for p in me.polygons], np.float32)
me.calc_normals_split() if hasattr(me, 'calc_normals_split') else None
N = np.array([v.normal[:] for v in me.vertices], np.float32)
vg = {g.index: g.name for g in h.vertex_groups}
GW = {}
for v in me.vertices:
    for g in v.groups:
        GW.setdefault(vg.get(g.group, '?'), {})[v.index] = g.weight
def gw(names):
    w = np.zeros(len(me.vertices), np.float32)
    for n in names:
        for i, x in GW.get(n, {}).items(): w[i] += x
    return w
ARMW = gw([n for n in GW if any(k in n for k in ('upperarm', 'lowerarm', 'hand', 'index', 'middle', 'ring', 'pinky', 'thumb'))])
HEADW = gw(['head']); LEGW = gw([n for n in GW if any(k in n for k in ('calf', 'foot', 'ball'))]); NECKW = gw(['neck_01'])
HANDW = gw([n for n in GW if any(k in n for k in ('hand', 'index', 'middle', 'ring', 'pinky', 'thumb'))]); TIPW = gw([n for n in GW if n.endswith(('_02_l','_02_r','_03_l','_03_r'))])
print('groups', sorted(GW.keys())[:70])
# grupos útiles por vértice (para máscara/pelo)
bones = {b.name: ((rig.matrix_world @ b.head)[:], (rig.matrix_world @ b.tail)[:]) for b in rig.pose.bones}
np.savez(out, ARMW=ARMW, HEADW=HEADW, LEGW=LEGW, NECKW=NECKW, HANDW=HANDW, TIPW=TIPW, V=V, F=F, UV=UV, N=N, bn=np.array(list(bones.keys())), bh=np.array([bones[k][0] for k in bones]), bt=np.array([bones[k][1] for k in bones]))
print('EXPORT', V.shape, F.shape, 'zmax', V[:, 2].max(), 'xmin/max', V[:, 0].min(), V[:, 0].max())
