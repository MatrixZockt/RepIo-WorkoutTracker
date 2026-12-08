"""Generic renderer: any exercise spec, either character, one Blender start for many specs.

  blender -b --python blender/render_exercise.py -- specs/bench-press.toml [more.toml ...]
  env: CHARACTER=male|female (default male), OUT=<dir under output/> (default <character>/<id>),
       MODE=anim|test (test = 3 stills into renders/tests/<id>_<a>.png)

A spec names its archetype (blender/archetypes/<name>.py), equipment, target muscles, loop kind
and optional camera/params/render overrides. Loop kinds:
  pingpong  21 unique frames 0 -> 1 (eased); the packager plays them forward then back (40 @ 20 fps)
  full      `frames` frames over one cycle through the archetype's phase(t) (asymmetric motions)
  still     one frame at params.still_a (holds, stretches)
"""
import importlib
import json
import os
import sys
import time
import tomllib

import bpy

A = "/home/matrix/StudioProjects/RepIo/animation"
sys.path.insert(0, f"{A}/blender")
import exlib as X  # noqa: E402

CHARACTER = os.environ.get("CHARACTER", "male")
MODE = os.environ.get("MODE", "anim")


def load(path):
    with open(path, "rb") as f:
        return tomllib.load(f)


def render(spec):
    t0 = time.time()
    spec = X.spec_for(spec, CHARACTER)
    r = {"samples": 16, "adaptive_threshold": 0.05, "fps": X.FPS, "frames": 60, "res": 1080, **spec.get("render", {})}
    at = None if r["adaptive_threshold"] is False else r["adaptive_threshold"]   # TOML has no null
    rig = X.scene(res=r["res"], samples=r["samples"], adaptive_threshold=at, fps=r["fps"], character=CHARACTER)
    mod = importlib.import_module(f"archetypes.{spec['archetype']}")
    st = mod.build(spec, rig)
    X.highlight(spec["muscles"])
    X.auto_volume(mod, st, rig)
    X.setup_tension()
    X.setup_squash()
    X.setup_flex()
    X.setup_collision(rig)
    X.setup_elbow_smooth(rig)
    cam = {**mod.CAMERA, **spec.get("camera", {})}
    loop0 = spec.get("loop", "pingpong")
    fit_ph = ([0.0, 0.25, 0.5, 0.75, 1.0] if loop0 != "full" else
              [mod.phase(i / 10) if hasattr(mod, "phase") else X.ease(i / 10) for i in range(10)])
    if loop0 == "still":
        fit_ph = [spec.get("params", {}).get("still_a", 1.0)]
    dist = X.fit_camera(mod, st, rig, tuple(cam["target"]), cam["azimuth"], cam["elevation"],
                        cam["distance"], cam.get("lens", 55), fit_ph)
    print(f"CAMERA {spec['id']}: distance {cam['distance']:.2f} -> {dist:.2f}", flush=True)
    sc = bpy.context.scene
    if MODE == "test":
        for a in (0.0, 0.5, 1.0):
            mod.pose(st, a)
            X.settle(rig)
            print(f"CLIP {spec['id']} a={a}: {X.load_penetration(rig, X.scene_loads()):.1f} mm", flush=True)
            jd, jw = X.joints.violations(rig)
            print(f"JOINT {spec['id']} a={a}: {jd:.1f} deg {jw}", flush=True)
            td, tw = X.torso_deformation(rig)
            print(f"TORSO {spec['id']} a={a}: {td:.1f} mm {tw}", flush=True)
            sc.render.filepath = f"{A}/renders/tests/{spec['id']}_{CHARACTER}_{a}.png"
            bpy.ops.render.render(write_still=True)
        return
    out = f"{A}/output/{os.environ.get('OUT', f'{CHARACTER}/{spec['id']}')}/frames"
    loop = spec.get("loop", "pingpong")
    import motion
    mloads = X.scene_loads()
    pre = [] if loop == "still" else motion.scan(
        mod, st, rig, mloads, (mod.rep_phases(spec) if hasattr(mod, "rep_phases") else X.rep_phases(getattr(mod, "ECCENTRIC_UP", True))) if loop == "pingpong" else
        [mod.phase(i / 50) if hasattr(mod, "phase") else X.ease(i / 50) for i in range(51)], loop)
    if pre:                                                 # BEFORE animating: never render a glitching movement
        meta = {"id": spec["id"], "character": CHARACTER, "loop": loop, "fps": r["fps"], "frames": 0,
                "glitch_pre": pre[:6], "glitches": len(pre), "skipped": True, "seconds": round(time.time() - t0, 1)}
        os.makedirs(os.path.dirname(out), exist_ok=True)
        with open(f"{os.path.dirname(out)}/render.json", "w") as f:
            json.dump(meta, f)
        print("SKIPPED (glitch before rendering)", spec["id"], pre[0]["what"], flush=True)
        return
    if loop == "pingpong":
        phases = (mod.rep_phases(spec) if hasattr(mod, "rep_phases")       # one human rep, 60 frames (no mirroring)
                  else X.rep_phases(getattr(mod, "ECCENTRIC_UP", True)))
    elif loop == "full":
        n = r["frames"]
        phases = [mod.phase(i / n) if hasattr(mod, "phase") else X.ease(i / n) for i in range(n)]
    else:
        phases = [spec.get("params", {}).get("still_a", 1.0)]
    reach, clip, loads, joint, torso = 0.0, 0.0, X.scene_loads(), (0.0, ""), (0.0, "")
    selfhit = (0.0, "")
    os.makedirs(out, exist_ok=True)
    for f in os.listdir(out):
        os.remove(os.path.join(out, f))
    post = motion.scan(mod, st, rig, mloads, phases, "full" if loop == "pingpong" else loop) if loop != "still" else []   # the exact rendered frames
    for i, a in enumerate(phases, start=1):
        mod.pose(st, a)
        X.settle(rig)
        if loop != "still":
            X.humanize(rig, (i - 1) / len(phases))
            ecc = getattr(mod, "ECCENTRIC_UP", loop == "full" and False)
            X.tension(rig, X.effort(a, ecc), (i - 1) / len(phases))
            X.hip_squash(rig, getattr(mod, "SQUASH", 0.036))
            X.flex(rig)
        reach = max(reach, X.reach_error(rig))
        clip = max(clip, X.load_penetration(rig, loads))
        jd, jw = X.joints.violations(rig)
        if jd > joint[0]:
            joint = (jd, jw)
        td, tw = X.torso_deformation(rig)
        if td > torso[0]:
            torso = (td, tw)
        import hitbox
        sd, sw = hitbox.worst(rig)
        if sd > selfhit[0]:
            selfhit = (sd, sw)
        sc.render.filepath = f"{out}/{i:04d}.png"
        bpy.ops.render.render(write_still=True)
    meta = {"id": spec["id"], "character": CHARACTER, "loop": loop, "fps": r["fps"], "frames": len(phases), "reach_mm": round(reach, 1), "clip_mm": round(clip, 1),
            "glitches": len(post), "glitch_post": post[:6],
            "joint_deg": round(joint[0], 1), "joint_where": joint[1],
            "torso_mm": round(torso[0], 1), "torso_where": torso[1],
            "self_mm": round(selfhit[0], 1), "self_where": selfhit[1],
            "seconds": round(time.time() - t0, 1)}
    with open(f"{os.path.dirname(out)}/render.json", "w") as f:
        json.dump(meta, f)
    print("RENDERED", json.dumps(meta), flush=True)


paths = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
for p in paths:
    render(load(p))
