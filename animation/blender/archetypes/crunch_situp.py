"""Crunch / sit-up family on the floor: crunches, sit-ups, reverse crunches, v-ups, jackknife,
cross-body and bicycle (approximated as a crunch with a twist). a = 0 lying, a = 1 top.

Physics: crunch - the lower back stays on the floor and only the shoulder blades lift (~30 deg of
spinal flexion), chin a fist from the chest; sit-up - the whole torso comes up to ~70 deg from
the floor hinging at the hips, feet stay down; reverse crunch - knees come to the chest and the
hips curl off the floor; v-up - straight legs and arms meet over the hips.
Spec params: mode.
"""
import math

from mathutils import Matrix, Vector

import exlib as X

V = Vector
DEFAULTS = dict(mode=None)
ECCENTRIC_UP = False          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, -0.10, 0.25], azimuth=-75, elevation=14, distance=3.2, lens=55)


def _p(spec):
    P = {**DEFAULTS, **spec.get("params", {})}
    i = spec["id"]
    if P["mode"] is None:
        P["mode"] = ("bicycle" if "bicycle" in i else "situp" if "sit-up" in i and "jackknife" not in i else "reverse" if "reverse" in i
                     else "vup" if ("v-up" in i or "jackknife" in i or "v-sit" in i) else "crunch")
    P["twist"] = 12.0 if "cross-body" in i else 0.0
    return P


def phase(t):
    """Bicycle crunch is a full cycle (one elbow-to-knee each way): time maps straight to the cycle."""
    return t


def build(spec, rig):
    P = _p(spec)
    X.lie_supine(rig)
    st = {"rig": rig, "P": P}
    st["T"] = X.add_ik(rig, arms=False, legs=P["mode"] in ("crunch", "situp"))
    if P["mode"] in ("crunch", "situp"):
        rest = rig.data.bones
        for s, sx in (("L", 1), ("R", -1)):
            rf = rest[f"foot.{s}"].matrix_local.to_3x3().to_4x4()
            rf.translation = V((sx * 0.13, -0.42, rest[f"foot.{s}"].head_local.z))
            st["T"][f"foot.{s}"].matrix_world = rf
            st["T"][f"knee.{s}"].location = V((sx * 0.18, -0.25, 1.2))
        pose(st, 0.3)
        X.calibrate_poles(rig, st["T"])
    return st


def _arms(st, a):
    rig, P = st["rig"], st["P"]
    for s, sx in (("L", 1), ("R", -1)):
        if P["mode"] == "vup":                           # arms reach toward the feet
            X.world_aim(rig, f"upperarm.{s}", (sx * 0.15, -math.cos(math.radians(150 * (1 - a) + 30 * a)) * 0 - 0.2 - 0.8 * a,
                                                0.9 * a + 0.1))
            continue
        if P["mode"] == "reverse":                       # arms flat on the floor beside the body
            X.world_aim(rig, f"upperarm.{s}", (sx * 0.35, -1.0, -0.10))
            X.pose.set_local(rig.pose.bones[f"forearm.{s}"], ("X", -5))
            continue
        # hands lightly behind the head, elbows wide (crossed arms collide with each other and the head)
        X.world_aim(rig, f"upperarm.{s}", (sx * 0.90, 0.55, 0.40))
        X.pose.set_local(rig.pose.bones[f"forearm.{s}"], ("X", -145))


def pose(st, a):
    rig, P = st["rig"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    X.update()
    e = X.ease(a)
    mode = P["mode"]
    if mode == "bicycle":                                # alternate elbow to the opposite knee, smooth pedalling
        s = math.sin(2 * math.pi * a)
        X.pose.set_local(rig.pose.bones["spine"], ("X", 12), ("Y", 5 * s))
        X.pose.set_local(rig.pose.bones["chest"], ("X", 20), ("Y", 10 * s))
        X.pose.set_local(rig.pose.bones["neck"], ("X", 12), ("Y", 0))
        for side, k in (("L", 1.0), ("R", -1.0)):        # the knee on the side of the rising elbow comes in
            c = 0.5 + 0.5 * k * s
            X.pose.set_local(rig.pose.bones[f"thigh.{side}"], ("X", -(22 + 78 * c)))
            X.pose.set_local(rig.pose.bones[f"shin.{side}"], ("X", 8 + 100 * c))
        for side, sx in (("L", 1), ("R", -1)):           # hands lightly behind the head, elbows wide
            X.world_aim(rig, f"upperarm.{side}", (sx * 1.0, 0.60, 0.30))
            X.pose.set_local(rig.pose.bones[f"forearm.{side}"], ("X", -145))
        X.update()
        return
    if mode == "crunch":                                 # shoulder blades lift, lower back stays down
        X.pose.set_local(rig.pose.bones["spine"], ("X", 12 * e), ("Y", P["twist"] * e))
        X.pose.set_local(rig.pose.bones["chest"], ("X", 20 * e))
        X.pose.set_local(rig.pose.bones["neck"], ("X", 14 * e))
    elif mode == "situp":                                # hinge at the hips to ~70 deg, spine slightly rounded
        m = rig.data.bones["pelvis"].matrix_local.copy()
        rig.pose.bones["pelvis"].matrix = Matrix.Translation(m.translation) @ Matrix.Rotation(math.radians(48 * e), 4, "X") @ \
            Matrix.Translation(-m.translation) @ m
        X.update()
        X.pose.set_local(rig.pose.bones["spine"], ("X", 10 * e))
        X.pose.set_local(rig.pose.bones["chest"], ("X", 12 * e))
        X.pose.set_local(rig.pose.bones["neck"], ("X", 8 * e))
    elif mode == "reverse":                              # knees to the chest, hips curl up
        for s, sg in (("L", 1), ("R", -1)):
            X.pose.set_local(rig.pose.bones[f"thigh.{s}"], ("X", -(60 + 55 * e)), ("Z", -sg * 6.0))  # -X = hip flexion, knees a little apart
            X.pose.set_local(rig.pose.bones[f"shin.{s}"], ("X", -95))
        X.pose.set_local(rig.pose.bones["spine"], ("X", -18 * e))
    else:                                                # v-up: straight legs and arms meet over the hips
        for s in "LR":
            X.pose.set_local(rig.pose.bones[f"thigh.{s}"], ("X", -(5 + 60 * e)))
        X.pose.set_local(rig.pose.bones["spine"], ("X", 18 * e))
        X.pose.set_local(rig.pose.bones["chest"], ("X", 22 * e))
        X.pose.set_local(rig.pose.bones["neck"], ("X", 10 * e))
    X.update()
    _arms(st, e)
    X.update()
