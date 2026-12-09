import bpy, sys, math
argv = sys.argv[sys.argv.index('--') + 1:]
blend, tex, out = argv[0], argv[1], argv[2]; azs = [float(a) for a in argv[3].split(',')] if len(argv) > 3 else [0]
bpy.ops.wm.open_mainfile(filepath=blend)
exec(open('/workspace/kira-ai/art3d/pose_arms.py').read()) if len(argv) > 4 else None
h = bpy.data.objects['Kira']
mat = bpy.data.materials.new('KiraSkin'); mat.use_nodes = True; nt = mat.node_tree
bsdf = nt.nodes['Principled BSDF']; ti = nt.nodes.new('ShaderNodeTexImage'); ti.image = bpy.data.images.load(tex)
nt.links.new(ti.outputs['Color'], bsdf.inputs['Base Color']); bsdf.inputs['Roughness'].default_value = 0.55
h.data.materials.clear(); h.data.materials.append(mat)
sc = bpy.context.scene; sc.render.engine = 'CYCLES'; sc.cycles.samples = 12; sc.cycles.device = 'CPU'
sc.render.resolution_x, sc.render.resolution_y = 400, 720
w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True; w.node_tree.nodes['Background'].inputs[0].default_value = (0.05, 0.02, 0.08, 1); w.node_tree.nodes['Background'].inputs[1].default_value = 1.0
for i, (loc, e) in enumerate([((2, -3, 3), 600), ((-3, -2, 2), 300), ((0, 3, 3), 400)]):
    L = bpy.data.lights.new(f'l{i}', 'AREA'); L.energy = e; L.size = 3; o = bpy.data.objects.new(f'l{i}', L); o.location = loc; sc.collection.objects.link(o)
    o.rotation_euler = (0, 0, 0); c = o.constraints.new('TRACK_TO'); c.target = h; c.track_axis = 'TRACK_NEGATIVE_Z'
cam = bpy.data.cameras.new('c'); cam.type = 'ORTHO'; cam.ortho_scale = 1.0; co = bpy.data.objects.new('c', cam); sc.collection.objects.link(co); sc.camera = co
for az in azs:
    a = math.radians(az); co.location = (3 * math.sin(a), -3 * math.cos(a), 1.2); co.rotation_euler = (math.radians(90), 0, a)
    sc.render.filepath = out.replace('.png', f'_{int(az)}.png'); bpy.ops.render.render(write_still=True)
