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
SPINE_REV = 0.0
PELVIS_REV = 0.0
PALM = lambda sx: (-0.5 * sx, 0.0, -1.0)
FDIR = lambda sx: (0.6 * sx, 0.3, 0.3)
FORCE_VOLUME = True            # volume-preserving skinning: no folded wedge at the armpit
ELB = (0.60, 0.40, 0.0)      # elbow pole: outward, away from the floor, toward the feet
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
    if _p(spec)["mode"] in ("crunch", "situp", "bicycle"):
        X.reweight_armpit()                                   # skin under the raised arms stays with the trunk
    st = {"rig": rig, "P": P}
    st["hands"] = P["mode"] in ("crunch", "situp", "bicycle")
    st["T"] = X.add_ik(rig, arms=st["hands"], legs=P["mode"] in ("crunch", "situp"))
    if P["mode"] in ("crunch", "situp"):
        rest = rig.data.bones
        for s, sx in (("L", 1), ("R", -1)):
            rf = rest[f"foot.{s}"].matrix_local.to_3x3().to_4x4()
            rf.translation = V((sx * 0.13, -0.42, rest[f"foot.{s}"].head_local.z + 0.006))
            st["T"][f"foot.{s}"].matrix_world = rf
            st["T"][f"knee.{s}"].location = V((sx * 0.18, -0.25, 1.2))
    pose(st, 0.0)
    X.floor_snap(rig)
    st["z0"] = rig.location.z
    X.floor_snap(rig)                                     # rests exactly on the floor for either body
    pose(st, 0.3)
    X.calibrate_poles(rig, st["T"])
    pose(st, 0.3)
    return st


def _hands_behind(st):
    """Hands rest lightly behind the head (fingers at the ears), elbows wide in the shoulder line -
    placed from the chest's own axes so they follow the torso as it curls up."""
    rig, T = st["rig"], st["T"]
    ch = rig.matrix_world @ rig.pose.bones["chest"].matrix
    m3 = ch.to_3x3()
    up, back, lat = m3.col[1].normalized(), m3.col[2].normalized(), m3.col[0].normalized()
    neck = X.joint(rig, "neck")
    for s, sx in (("L", 1), ("R", -1)):
        side = lat * (1 if lat.x >= 0 else -1) * sx
        c = neck + up * 0.09 + back * 0.00 + side * 0.15
        T[f"elbow.{s}"].location = neck + side * ELB[0] + back * ELB[1] - up * ELB[2]     # elbows flare out and stay clear of the floor
        X.set_hand(T, s, X.hand_on_bar(rig, s, c, m3 @ V(FDIR(sx)), m3 @ V(PALM(sx)), radius=0.02))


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
        if st["hands"]:
            _hands_behind(st)
            return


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
        _hands_behind(st)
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
            X.pose.set_local(rig.pose.bones[f"thigh.{s}"], ("X", -(50 + 42 * e)), ("Z", -sg * 6.0))  # -X = hip flexion, knees a little apart
            X.pose.set_local(rig.pose.bones[f"shin.{s}"], ("X", 95))
        pv = rig.data.bones["pelvis"].matrix_local.copy()            # curl the pelvis up off the floor, the chest stays down
        pivot = rig.data.bones["chest"].head_local.copy()
        rig.pose.bones["pelvis"].matrix = Matrix.Translation(pivot) @ Matrix.Rotation(math.radians(PELVIS_REV * e), 4, "X") @ \
            Matrix.Translation(-pivot) @ pv
        X.update()
        X.pose.set_local(rig.pose.bones["spine"], ("X", SPINE_REV * e))
        X.pose.set_local(rig.pose.bones["chest"], ("X", (-PELVIS_REV - SPINE_REV) * e))
    else:                                                # v-up: straight legs and arms meet over the hips
        for s in "LR":
            X.pose.set_local(rig.pose.bones[f"thigh.{s}"], ("X", -(5 + 60 * e)))
        X.pose.set_local(rig.pose.bones["spine"], ("X", 18 * e))
        X.pose.set_local(rig.pose.bones["chest"], ("X", 22 * e))
        X.pose.set_local(rig.pose.bones["neck"], ("X", 10 * e))
    X.update()
    _arms(st, e)
    X.update()
    if mode in ("crunch", "situp", "bicycle"):
        X.drive_twist(rig)                                   # the wrist twist is spread along the forearm
    if mode == "reverse" and "z0" in st:                 # the upper back stays on the floor for either body
        rig.location.z = st["z0"]
        X.update()
        X.floor_snap(rig)
