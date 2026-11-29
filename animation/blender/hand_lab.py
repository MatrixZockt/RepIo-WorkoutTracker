"""Hand lab: the left hand in its rest frame holding a bar, for tuning grips by eye.

  blender -b --python blender/hand_lab.py -- <json>
json: {"seat": "palm"|"fingers", "radius": 0.0143, "thumb": "wrapped"|"thumbless"|null,
       "variants": [{"name": "...", "thumb1": [["X", 10], ...], "thumb2": [...], "thumb3": [...]}, ...]}
Each variant -> renders/lab/<name>_<view>.png (two views). thumb=null skips the solver.
"""
import json
import os
import sys

import bpy
from mathutils import Vector

A = "/home/matrix/StudioProjects/RepIo/animation"
sys.path.insert(0, f"{A}/blender")
import exlib as X  # noqa: E402

cfg = json.loads(sys.argv[sys.argv.index("--") + 1])
rig = X.scene(res=420, samples=8, character=os.environ.get("CHARACTER", "male"))
r = cfg.get("radius", 0.0143)
m = rig.matrix_world @ X._dumbbell_grip_matrix("L", cfg.get("seat", "palm") == "palm", r)
bpy.ops.mesh.primitive_cylinder_add(radius=r, depth=0.30, vertices=48)
bar = bpy.context.active_object
bar.matrix_world = m @ __import__("mathutils").Matrix.Rotation(1.5708, 4, "Y")
bar.data.materials.append(bpy.data.materials.get("Equipment") or bpy.data.materials.new("bar"))
c, axis = m.translation, m.to_3x3().col[0]
grips = X.fit_fingers(rig, "L", c, axis, r, cfg.get("thumb") or "wrapped")
os.makedirs(f"{A}/renders/lab", exist_ok=True)
hp = X.joint(rig, "hand.L", "tail")
for v in cfg.get("variants", [{"name": "solver"}]):
    X.apply_fingers(rig, grips)
    for k in ("thumb1", "thumb2", "thumb3"):
        if k in v:
            X.pose.set_local(rig.pose.bones[f"{k}.L"], *[tuple(x) for x in v[k]])
    # views in the bar's frame: end-on from the thumb side, from the finger side, from the back of the hand
    X.update()
    rm = rig.matrix_world
    fs = (rm @ rig.pose.bones["index1.L"].head.lerp(rig.pose.bones["index1.L"].tail, 0.5)) - c
    fs = (fs - axis * fs.dot(axis)).normalized()
    ts = axis if ((rm @ rig.pose.bones["index1.L"].head) - (rm @ rig.pose.bones["pinky1.L"].head)).dot(axis) > 0 else -axis
    for d, view in ((ts * 0.9 + fs * 0.25, "end"), (fs + ts * 0.35, "fingers"), (-fs + ts * 0.35, "back")):
        X.camera(target=tuple(c), azimuth=0, elevation=0, distance=0.4, lens=60)
        cam = bpy.context.scene.camera
        pos = c + d.normalized() * 0.32
        cam.matrix_world = __import__("mathutils").Matrix.Translation(pos) @ (c - pos).to_track_quat("-Z", "Z").to_matrix().to_4x4()
        bpy.context.scene.render.filepath = f"{A}/renders/lab/{v['name']}_{view}.png"
        bpy.ops.render.render(write_still=True)
