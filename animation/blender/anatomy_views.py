"""Orthographic front/back/side views of the rest-pose body with known scale, for drawing the
muscle atlas (renders/anatomy/<view>.png + scale json)."""
import json, sys, bpy
A = "/home/matrix/StudioProjects/RepIo/animation"
sys.path.insert(0, f"{A}/blender")
import style, pose
style.reset()
rig = pose.load_character()
me = bpy.data.objects["Mannequin"].data
me.attributes["hl"].data.foreach_set("value", [0.0] * len(me.vertices))
style.render_settings(res=1400, samples=16); style.world(); style.lights()
info = {}
for name, loc, rot in (("front", (0, -5, 0.95), (1.5708, 0, 0)), ("back", (0, 5, 0.95), (1.5708, 0, 3.14159)),
                       ("left", (5, 0, 0.95), (1.5708, 0, 1.5708))):
    for o in [o for o in bpy.data.objects if o.type == "CAMERA"]: bpy.data.objects.remove(o)
    cam = bpy.data.cameras.new("C"); cam.type = "ORTHO"; cam.ortho_scale = 1.9
    o = bpy.data.objects.new("C", cam); bpy.context.collection.objects.link(o)
    o.location, o.rotation_euler = loc, rot
    bpy.context.scene.camera = o
    bpy.context.scene.render.filepath = f"{A}/renders/anatomy/{name}.png"
    bpy.ops.render.render(write_still=True)
    info[name] = {"centre_z": 0.95, "scale": 1.9, "res": 1400}
json.dump(info, open(f"{A}/renders/anatomy/views.json", "w"))
