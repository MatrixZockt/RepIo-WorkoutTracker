"""Close-ups of the left hand on the bar for every bar exercise (grip check)."""
import os, sys, bpy
A = "/home/matrix/StudioProjects/RepIo/animation"
sys.path.insert(0, f"{A}/blender")
name = os.environ["EX"]
src = open(f"{A}/blender/ex_{name}.py").read().replace("\nmain()\n", "\n")
g = {"__name__": "ex"}; exec(compile(src, name, "exec"), g)
X = g["X"]
st = g["build"]()
for a in (0.0, 1.0):
    g["set_pose"](st, a)
    hp = X.joint(st["rig"], "hand.L", "tail")
    for az, t in ((-30, "a"), (150, "b")):
        X.camera(target=tuple(hp), azimuth=az, elevation=20, distance=0.55, lens=60)
        bpy.context.scene.render.filepath = f"{A}/renders/tests/grip_{name}_{a}_{t}.png"
        bpy.ops.render.render(write_still=True)
