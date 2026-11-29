"""Grip check: close-ups of the left hand at both ends of the rep, for any spec.

  blender -b --python blender/grip_closeups.py -- specs/bench-press.toml
-> renders/tests/grip_<id>_<a>_<view>.png
   env TAG=before|after -> renders/compare/<id>_<a>_<view>_<TAG>.png (side-by-side on the live page)
   env CHARACTER=male|female
"""
import importlib
import os
import sys
import tomllib

import bpy

A = "/home/matrix/StudioProjects/RepIo/animation"
sys.path.insert(0, f"{A}/blender")
import exlib as X  # noqa: E402

for path in sys.argv[sys.argv.index("--") + 1:]:
    spec = X.spec_for(tomllib.load(open(path, "rb")), os.environ.get("CHARACTER", "male"))
    rig = X.scene(res=700, samples=16, character=os.environ.get("CHARACTER", "male"))
    mod = importlib.import_module(f"archetypes.{spec['archetype']}")
    st = mod.build(spec, rig)
    X.highlight(spec["muscles"])
    for a in (0.0, 1.0):
        mod.pose(st, a)
        X.settle(rig)
        print(f"REACH {spec['id']} a={a}: {X.reach_error(rig):.1f} mm", flush=True)
        hp = X.joint(rig, "hand.L", "tail")
        for az, view in ((-30, "a"), (150, "b")):
            X.camera(target=tuple(hp), azimuth=az, elevation=20, distance=0.55, lens=60)
            tag = os.environ.get("TAG")
            out = (f"{A}/renders/compare/{spec['id']}_{a}_{view}_{tag}.png" if tag
                   else f"{A}/renders/tests/grip_{spec['id']}_{a}_{view}.png")
            bpy.context.scene.render.filepath = out
            bpy.ops.render.render(write_still=True)
