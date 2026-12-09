import bpy, sys
from bl_ext.user_default.mpfb.services.humanservice import HumanService
from bl_ext.user_default.mpfb.services.targetservice import TargetService
for o in list(bpy.data.objects): bpy.data.objects.remove(o)
md = TargetService.get_default_macro_info_dict()
md.update(gender=0.0, age=0.5, muscle=0.5, weight=0.3, proportions=0.85, height=0.55, cupsize=0.72, firmness=0.7)
md['race'] = {'asian': 0.1, 'caucasian': 0.5, 'african': 0.4}
h = HumanService.create_human(macro_detail_dict=md)
h.name = 'Kira'
import os
TD = '/home/box/.config/blender/4.2/extensions/user_default/mpfb/data/targets/'
for t, v in [('breast/nipple-point-decr', 1.0), ('breast/nipple-size-decr', 1.0), ('torso/measure-waist-circ-decr', 0.45),
             ('hip/hip-scale-horiz-incr', 0.15), ('buttocks/buttocks-volume-incr', 0.3), ('stomach/stomach-pregnant-decr', 0.3)]:
    TargetService.load_target(h, TD + t + '.target.gz', weight=v)
rig = HumanService.add_builtin_rig(h, 'game_engine', import_weights=True)
print('RIG', rig.name, len(rig.data.bones), [b.name for b in rig.data.bones][:80])
print('VERTS', len(h.data.vertices), 'dims', tuple(round(x,3) for x in h.dimensions))
bpy.ops.wm.save_as_mainfile(filepath='/workspace/kira-ai/art3d/s1.blend')
