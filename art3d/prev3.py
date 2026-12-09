import bpy, sys, math
argv = sys.argv[sys.argv.index('--') + 1:]
out = argv[0]; azs = [float(a) for a in argv[1].split(',')]; mid = len(argv) > 2
bpy.ops.wm.open_mainfile(filepath='/workspace/kira-ai/art3d/kira3d.blend')
exec(open('/workspace/kira-ai/art3d/pose_arms.py').read())
h = bpy.data.objects['Kira']
sc = bpy.context.scene; sc.render.engine = 'CYCLES'; sc.cycles.samples = 16; sc.cycles.device = 'CPU'
sc.render.resolution_x, sc.render.resolution_y = 400, 720; sc.render.film_transparent = False
w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True; w.node_tree.nodes['Background'].inputs[0].default_value = (0.05, 0.02, 0.08, 1)
for i, (loc, e) in enumerate([((2, -3, 3), 600), ((-3, -2, 2), 300), ((0, 3, 3), 400)]):
    L = bpy.data.lights.new(f'l{i}', 'AREA'); L.energy = e; L.size = 3; o = bpy.data.objects.new(f'l{i}', L); o.location = loc; sc.collection.objects.link(o)
    c = o.constraints.new('TRACK_TO'); c.target = h; c.track_axis = 'TRACK_NEGATIVE_Z'
cam = bpy.data.cameras.new('c'); cam.type = 'ORTHO'; cam.ortho_scale = 0.85 if mid else 1.9; co = bpy.data.objects.new('c', cam); sc.collection.objects.link(co); sc.camera = co
zc = 1.28 if mid else 0.95
for az in azs:
    a = math.radians(az); co.location = (3 * math.sin(a), -3 * math.cos(a), zc); co.rotation_euler = (math.radians(90), 0, a)
    sc.render.filepath = out.replace('.png', f'_{int(az)}.png'); bpy.ops.render.render(write_still=True)
