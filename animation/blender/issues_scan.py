"""Fresh issue list without rendering: joint range, load-through-body, hand-off-bar and torso per exercise.
  blender -b --python blender/issues_scan.py -- specs/a.toml ...     env: CHARACTER, PH=0,0.25,0.5,0.75,1
Prints one line per exercise: ISSUE <id>: joint <deg> <where> | clip <mm> | reach <mm> | torso <mm>"""
import importlib, os, sys, tomllib
A = "/home/matrix/StudioProjects/RepIo/animation"
sys.path.insert(0, f"{A}/blender")
import exlib as X
CH = os.environ.get("CHARACTER", "male")
PH = [float(x) for x in os.environ.get("PH", "0,0.25,0.5,0.75,1").split(",")]
for path in sys.argv[sys.argv.index("--") + 1:]:
    spec = X.spec_for(tomllib.load(open(path, "rb")), CH)
    try:
        rig = X.scene(res=64, samples=1, character=CH)
        mod = importlib.import_module("archetypes." + spec["archetype"])
        st = mod.build(spec, rig)
        loads = X.scene_loads()
        j = (0.0, ""); c = 0.0; r = 0.0; t = 0.0
        for a in PH:
            mod.pose(st, a); X.settle(rig)
            jd, jw = X.joints.violations(rig)
            if jd > j[0]: j = (jd, jw)
            c = max(c, X.load_penetration(rig, loads)); r = max(r, X.reach_error(rig))
            t = max(t, X.torso_deformation(rig)[0])
        print(f"ISSUE {spec['id']}: joint {j[0]:.0f} {j[1]} | clip {c:.0f} | reach {r:.0f} | torso {t:.0f}", flush=True)
    except Exception as e:
        print(f"ISSUE {spec['id']}: ERROR {str(e)[:100]}", flush=True)
