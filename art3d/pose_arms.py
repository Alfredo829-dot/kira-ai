import math
from mathutils import Matrix
ARM=9.0
rig=bpy.data.objects["Kira.rig"]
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
