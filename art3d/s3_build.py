# Arma el GLB final: cuerpo (sin ayudantes, forma aplicada) + pelo con cadenas de huesos + calcas de ojos.
import bpy, bmesh, json, math, numpy as np
from mathutils import Vector, Matrix
D = '/workspace/kira-ai/art3d/'
bpy.ops.wm.open_mainfile(filepath=D + 's1.blend')
h = bpy.data.objects['Kira']; rig = bpy.data.objects['Kira.rig']
bpy.context.view_layer.objects.active = h
if h.data.shape_keys:
    h.shape_key_add(name='mix', from_mix=True)
    for kb in list(h.data.shape_keys.key_blocks): 
        if kb.name != 'mix': h.shape_key_remove(kb)
    h.shape_key_remove(h.data.shape_keys.key_blocks['mix'])
for m in list(h.modifiers):
    if m.type == 'MASK':
        bpy.ops.object.modifier_move_to_index(modifier=m.name, index=0); bpy.ops.object.modifier_apply(modifier=m.name)
# quitar grupos de ayudantes que no son huesos
bones = set(b.name for b in rig.data.bones)
for g in list(h.vertex_groups):
    if g.name not in bones: h.vertex_groups.remove(g)
def img(path, cs='sRGB'):
    i = bpy.data.images.load(path); i.colorspace_settings.name = cs; return i
def mat(name, tex, alpha=None, rough=0.6, emit=False):
    m = bpy.data.materials.new(name); m.use_nodes = True; nt = m.node_tree; b = nt.nodes['Principled BSDF']
    t = nt.nodes.new('ShaderNodeTexImage'); t.image = img(tex)
    nt.links.new(t.outputs['Color'], b.inputs['Base Color']); b.inputs['Roughness'].default_value = rough
    if alpha:
        nt.links.new(t.outputs['Alpha'], b.inputs['Alpha']); m.blend_method = alpha
        if alpha == 'CLIP': m.alpha_threshold = 0.35
    if emit:
        nt.links.new(t.outputs['Color'], b.inputs['Emission Color']); b.inputs['Emission Strength'].default_value = 1.0
    return m
h.data.materials.clear(); h.data.materials.append(mat('Body', D + 'body_tex.jpg', rough=0.55))
# ---------- huesos del pelo ----------
chains = json.load(open(D + 'chains.json'))
bpy.context.view_layer.objects.active = rig; bpy.ops.object.mode_set(mode='EDIT')
eb = rig.data.edit_bones; inv = rig.matrix_world.inverted()
for name, pts in chains.items():
    parent = eb['head']
    for i in range(len(pts) - 1):
        b = eb.new(f'{name}_{i}'); b.head = inv @ Vector(pts[i]); b.tail = inv @ Vector(pts[i + 1]); b.parent = parent
        b.use_connect = i > 0; b.use_deform = True; parent = b
bpy.ops.object.mode_set(mode='OBJECT')
# ---------- mallas de pelo ----------
H = np.load(D + 'hair.npz', allow_pickle=True); n = int(H['n'])
groups = {}
for i in range(n):
    mt, ch = [str(x) for x in H[f'{i}_meta']]
    groups.setdefault(mt, []).append(i)
MATS = {'hair': mat('Hair', D + 'hair_atlas.png', 'CLIP', 0.45), 'braid': mat('Braid', D + 'braid_tex.png', None, 0.5), 'cap': mat('HairCap', D + 'hair_atlas.png', None, 0.5)}
for mt, idxs in groups.items():
    me = bpy.data.meshes.new('Hair_' + mt); V, F, UV, W = [], [], [], []
    for i in idxs:
        v = H[f'{i}_V']; f = H[f'{i}_F']; uv = H[f'{i}_UV']; ch = str(H[f'{i}_meta'][1])
        off = len(V); V += v.tolist(); F += (f + off).tolist(); UV += uv.tolist()
        if ch:
            bi, bw = H[f'{i}_bi'], H[f'{i}_bw']
            W += [[(f'{ch}_{bi[k, 0]}', bw[k, 0]), (f'{ch}_{bi[k, 1]}', bw[k, 1])] for k in range(len(v))]
        else: W += [[('head', 1.0)]] * len(v)
    me.from_pydata(V, [], F); me.update()
    uvl = me.uv_layers.new(name='UVMap')
    for p in me.polygons:
        for li, vi in zip(p.loop_indices, p.vertices): uvl.data[li].uv = UV[vi]
    for p in me.polygons: p.use_smooth = True
    ob = bpy.data.objects.new('Hair_' + mt, me); bpy.context.scene.collection.objects.link(ob)
    me.materials.append(MATS[mt])
    vg = {}
    for vi, ws in enumerate(W):
        for gname, w in ws:
            if w <= 0.001: continue
            if gname not in vg: vg[gname] = ob.vertex_groups.new(name=gname)
            vg[gname].add([vi], float(w), 'ADD')
    ob.parent = rig; md = ob.modifiers.new('Armature', 'ARMATURE'); md.object = rig
# ---------- calcas de ojos (pegadas a la cabeza) ----------
dg = bpy.context.evaluated_depsgraph_get()
def surf_y(x, z):
    ok, loc, nor, idx = h.evaluated_get(dg).ray_cast(Vector((x, -1.0, z)), Vector((0, 1, 0)))
    return (loc.y, nor) if ok else (-0.13, Vector((0, -1, 0)))
for name, x, tex, w, hh in (('EyeStar', -0.037, 'eye_star', 0.056, 0.042), ('EyeSpiral', 0.043, 'eye_spiral', 0.056, 0.042),
                             ('EyeSpiralCore', 0.043 + (96 / 256 - 0.5) * 0.056, 'eye_spiral_core', 0.0157, 0.0157), ('EyeStarCore', -0.037 + (120 / 256 - 0.5) * 0.056, 'eye_star_core', 0.0149, 0.0149)):
    z = 1.577 + (0.5 - (44 if 'Spiral' in name else 86) / 192) * 0.042 if 'Core' in name else 1.577
    y, nor = surf_y(x, z); y -= 0.006 if 'Core' not in name else 0.008
    me = bpy.data.meshes.new(name)
    yaw = math.atan2(nor.x, -nor.y) * 0.8
    R = Matrix.Rotation(yaw, 3, 'Z')
    corners = [R @ Vector((sx * w / 2, 0, sz * hh / 2)) for sx, sz in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
    me.from_pydata([(x + c.x, y + c.y, z + c.z) for c in corners], [], [[0, 1, 2, 3]]); me.update()
    uvl = me.uv_layers.new(name='UVMap')
    for li, uv in zip(me.polygons[0].loop_indices, ((0, 0), (1, 0), (1, 1), (0, 1))): uvl.data[li].uv = uv
    ob = bpy.data.objects.new(name, me); bpy.context.scene.collection.objects.link(ob)
    me.materials.append(mat('M_' + name, D + tex + '.png', 'BLEND', 0.5, emit=True))
    ob.vertex_groups.new(name='head').add([0, 1, 2, 3], 1.0, 'REPLACE')
    ob.parent = rig; md = ob.modifiers.new('Armature', 'ARMATURE'); md.object = rig
bpy.ops.wm.save_as_mainfile(filepath=D + 'kira3d.blend')
bpy.ops.export_scene.gltf(filepath=D + 'kira.glb', export_format='GLB', export_skins=True, export_animations=False, export_morph=False,
                          export_yup=True, export_image_format='AUTO', export_apply=False, use_visible=False)
print('GLB OK')
