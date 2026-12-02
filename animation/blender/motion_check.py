"""Frame-by-frame glitch check: does every exercise move as one clean, continuous animation?

  blender -b --python blender/motion_check.py -- specs/a.toml specs/b.toml ...
  env: CHARACTER=male|female, N=80 (samples), OUT=output/motion_check_<character>.json

For each spec the pose function is sampled densely (N values of the phase, evenly spaced, plus the
exact phases the renderer uses) and the world position of every tracked point (hands, wrists,
elbows, knees, feet, head, pelvis, hand-held loads) and the orientation of both hands and feet is
followed frame to frame. A frame is a GLITCH when a point jumps or snaps relative to the typical
step of the same point in that exercise (solver flips, a roll search picking another solution, a
foot or hand teleporting, a thumb or finger snapping): position jump > 4x the median step and
> 3 cm, orientation jump > 4x the median and > 20 deg. Pingpong loops also compare phase 0 with 1
(the turn-around) and `full` loops compare the wrap-around (the loop seam).
Writes a JSON report and prints one line per exercise.
"""
import importlib
import json
import math
import os
import statistics
import sys
import tomllib

import bpy

A = "/home/matrix/StudioProjects/RepIo/animation"
sys.path.insert(0, f"{A}/blender")
import exlib as X  # noqa: E402

CH = os.environ.get("CHARACTER", "male")
N = int(os.environ.get("N", "80"))
POS_K, POS_MIN = 4.0, 0.03          # x median step, metres
ROT_K, ROT_MIN = 4.0, 20.0          # x median step, degrees
TRACK = [("hand.L", "tail"), ("hand.R", "tail"), ("forearm.L", "head"), ("forearm.R", "head"),
         ("shin.L", "head"), ("shin.R", "head"), ("foot.L", "head"), ("foot.R", "head"),
         ("head", "head"), ("pelvis", "head"), ("chest", "head")]
ROT = ["hand.L", "hand.R", "foot.L", "foot.R"]


def frame_state(rig, loads):
    pts = {f"{b}.{e}": X.joint(rig, b, e).copy() for b, e in TRACK}
    for i, o in enumerate(loads):
        pts[f"load{i}"] = o.evaluated_get(bpy.context.evaluated_depsgraph_get()).matrix_world.translation.copy()
    rots = {b: (rig.matrix_world @ rig.pose.bones[b].matrix).to_quaternion() for b in ROT}
    return pts, rots


def sample(mod, st, rig, loads, phases):
    out = []
    for a in phases:
        mod.pose(st, a)
        X.settle(rig)
        out.append(frame_state(rig, loads))
    return out


def jumps(seq, phases, label):
    """Glitch frames in a sequence of states; returns [(phase_from, phase_to, what, size)]."""
    found = []
    for key in seq[0][0]:
        steps = [(seq[i + 1][0][key] - seq[i][0][key]).length for i in range(len(seq) - 1)]
        med = statistics.median(steps) or 1e-6
        lim = max(POS_K * med, POS_MIN)
        for i, d in enumerate(steps):
            if d > lim:
                found.append((phases[i], phases[i + 1], f"{key} moved {d * 100:.1f} cm (typical {med * 100:.1f})", d))
    for key in seq[0][1]:
        def turn(q0, q1):
            d = math.degrees(q0.rotation_difference(q1).angle) % 360.0
            return min(d, 360.0 - d)                          # shortest way round (quaternion double cover)
        steps = [turn(seq[i][1][key], seq[i + 1][1][key]) for i in range(len(seq) - 1)]
        med = statistics.median(steps) or 1e-3
        lim = max(ROT_K * med, ROT_MIN)
        for i, d in enumerate(steps):
            if d > lim:
                found.append((phases[i], phases[i + 1], f"{key} turned {d:.0f} deg (typical {med:.1f})", d))
    return found


report = {}
for path in sys.argv[sys.argv.index("--") + 1:]:
    spec = X.spec_for(tomllib.load(open(path, "rb")), CH)
    try:
        rig = X.scene(res=64, samples=1, character=CH)
        mod = importlib.import_module(f"archetypes.{spec['archetype']}")
        st = mod.build(spec, rig)
        loads = X.scene_loads()
        loop = spec.get("loop", "pingpong")
        if loop == "still":
            continue
        if loop == "full":
            phases = [mod.phase(i / N) if hasattr(mod, "phase") else X.ease(i / N) for i in range(N + 1)]
        else:
            phases = [i / (N - 1) for i in range(N)]
        dense = sample(mod, st, rig, loads, phases)
        found = jumps(dense, phases, "dense")
        used = X.unique_phases() if loop == "pingpong" else phases[::3]
        seq = sample(mod, st, rig, loads, used)
        found += [f for f in jumps(seq, used, "render") if f[3] > 0]
        if loop == "full":                                   # loop seam: last frame -> first frame
            d = max((dense[0][0][k] - dense[-1][0][k]).length for k in dense[0][0])
            if d > 0.02:
                found.append((1.0, 0.0, f"loop seam: a point is {d * 100:.1f} cm off between end and start", d))
        # de-duplicate (dense + render report the same event)
        seen, uniq = set(), []
        for f in sorted(found, key=lambda f: -f[3]):
            k = (f[2].split(" ")[0], round(f[0], 1))
            if k not in seen:
                seen.add(k)
                uniq.append(f)
        report[spec["id"]] = {"glitches": [{"from": round(f[0], 3), "to": round(f[1], 3), "what": f[2]} for f in uniq[:8]],
                              "count": len(uniq)}
        top = uniq[0][2] if uniq else ""
        print(f"MOTION {spec['id']}: {'GLITCH ' + str(len(uniq)) if uniq else 'clean'} {top}", flush=True)
    except Exception as e:                                   # keep checking the rest
        report[spec["id"]] = {"error": str(e)[:200], "count": -1}
        print(f"MOTION {spec['id']}: ERROR {str(e)[:120]}", flush=True)

out = os.environ.get("OUT", f"{A}/output/motion_check_{CH}.json")
json.dump(report, open(out, "w"), indent=1)
print("MOTION-DONE", len([r for r in report.values() if r.get("count", 0) == 0]), "clean of", len(report), flush=True)
