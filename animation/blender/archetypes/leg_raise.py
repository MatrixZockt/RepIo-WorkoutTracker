"""Leg raise family: lying leg raise, flutter / scissor kicks (lying), hanging leg raise, hanging
knee raise, toes-to-bar (on the pull-up bar). a = 0 legs down, a = 1 legs up.

Physics: lying - lower back pressed to the floor, legs straight together, raised to vertical;
hanging - dead hang, no swing, legs (straight) to horizontal or knees to the chest with the pelvis
curling; arms flat on the floor (lying).
Spec params: mode.
"""
import math

from mathutils import Vector

import exlib as X

V = Vector
DEFAULTS = dict(mode=None)
ECCENTRIC_UP = False          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, -0.20, 0.30], azimuth=-75, elevation=14, distance=3.4, lens=55)


def _p(spec):
    P = {**DEFAULTS, **spec.get("params", {})}
    i = spec["id"]
    if P["mode"] is None:
        P["mode"] = ("hang_knee" if "hanging-knee" in i else "hang_leg" if ("hanging-leg" in i or "hanging-pike" in i)
                     else "toes_bar" if "toes-to-bar" in i else "kicks" if ("flutter" in i or "scissor" in i) else "lying")
    return P


def build(spec, rig):
    P = _p(spec)
    st = {"rig": rig, "P": P}
    if P["mode"].startswith("hang") or P["mode"] == "toes_bar":
        import archetypes.pull_up as PU
        globals()["CAMERA"] = dict(target=[0, 0.0, 1.45], azimuth=-55, elevation=6, distance=5.2, lens=55)
        st["pu"] = PU.build({"id": "pull-up", "equipment": ["pull_up_bar"], "params": {}}, rig)
        st["PU"] = PU
    else:
        X.lie_supine(rig)
    return st


def pose(st, a):
    rig, P = st["rig"], st["P"]
    e = X.ease(a)
    if "pu" in st:
        st["PU"].pose(st["pu"], 0.0)                     # dead hang
        if P["mode"] == "hang_knee":
            th, kn = 100 * e, 110 * e
        elif P["mode"] == "toes_bar":
            th, kn = 112 * e, 28 * e
        else:
            th, kn = 92 * e, 4 * e
        for s in "LR":                                   # override the hanging legs
            X.pose.set_local(rig.pose.bones[f"thigh.{s}"], ("X", -(8 + th)))      # -X = hip flexion
            X.pose.set_local(rig.pose.bones[f"shin.{s}"], ("X", max(18 * (1 - e), kn)))   # +X flexes the knee
            X.pose.set_local(rig.pose.bones[f"foot.{s}"], ("X", -25))
        X.pose.set_local(rig.pose.bones["spine"], ("X", 14 * e))   # pelvis curls up at the top
        X.update()
        return
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    X.update()
    if P["mode"] == "kicks":                             # small alternating kicks, legs low
        k = math.sin(2 * math.pi * a)
        X.pose.set_local(rig.pose.bones["thigh.L"], ("X", -(22 + 12 * k)))
        X.pose.set_local(rig.pose.bones["thigh.R"], ("X", -(22 - 12 * k)))
    else:
        for s in "LR":
            X.pose.set_local(rig.pose.bones[f"thigh.{s}"], ("X", -(4 + 84 * e)))
    for s, sx in (("L", 1), ("R", -1)):                  # arms flat on the floor beside the hips
        X.world_aim(rig, f"upperarm.{s}", (sx * 0.30, -1.0, -0.10))
        X.pose.set_local(rig.pose.bones[f"forearm.{s}"], ("X", -5))
    X.update()
