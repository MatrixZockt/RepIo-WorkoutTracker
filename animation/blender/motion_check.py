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
import os
import sys
import tomllib

import bpy

A = "/home/matrix/StudioProjects/RepIo/animation"
sys.path.insert(0, f"{A}/blender")
import exlib as X  # noqa: E402
from motion import frame_state, jumps, sample  # noqa: E402

CH = os.environ.get("CHARACTER", "male")
N = int(os.environ.get("N", "80"))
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
