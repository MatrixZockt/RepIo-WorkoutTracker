"""Horizontal press (bench press family): supine on a bench, feet planted, overhand grip; the bar
travels in a slight J from lockout over the shoulders to the lower chest, elbows ~45 deg.
a = 0 lockout, a = 1 bar on the chest.

Spec params (defaults = Barbell Bench Press): pad_top, rig_loc, grip_half, bar_top, bar_bottom,
j_drift, foot, knee_pole, elbow_pole, toe_out, bar_radius.
"""
import math

from mathutils import Matrix, Vector

import exlib as X

V = Vector
DEFAULTS = dict(thumb="wrapped", seat="palm", wrist_ext=12.0, pad_top=0.47, rig_drop=0.118, rig_y=-1.10, grip_half=0.41,
                bar_top=[0.0, 0.245, 1.075], bar_bottom=[0.0, 0.095, 0.742], j_drift=0.02,
                foot=[0.25, -0.74, 0.078], knee_pole=[0.30, -0.62, 1.30], elbow_pole=[0.45, -0.30, 0.30],
                toe_out=14.0, bar_radius=0.01425, forearm_dir=[0, 0.15, 1])
ECCENTRIC_UP = True          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, -0.10, 0.72], azimuth=-35, elevation=30, distance=4.4, lens=55)


def _p(spec):
    return {**DEFAULTS, **spec.get("params", {})}


def bar_point(P, a):
    p = V(P["bar_top"]).lerp(V(P["bar_bottom"]), a)
    p.y += P["j_drift"] * math.sin(math.pi * a)          # the J: drifts a touch toward the face mid-rep
    return p


def build(spec, rig):
    P = _p(spec)
    rig.rotation_euler = (math.radians(-90), 0, 0)       # supine, head toward +Y
    rig.location = V((0.0, P["rig_y"], P["pad_top"] + P["rig_drop"]))
    X.update()
    bench, implement = spec["equipment"][0], spec["equipment"][1]
    X.library_object(bench)
    bar = X.library_object(implement)
    T = X.add_ik(rig)
    rest_foot = {s: rig.data.bones[f"foot.{s}"].matrix_local.to_3x3() for s in "LR"}
    for s, sx in (("L", 1), ("R", -1)):
        m = (Matrix.Rotation(math.radians(-P["toe_out"] * sx), 3, "Z") @ rest_foot[s]).to_4x4()
        f = P["foot"]
        m.translation = V((sx * f[0], f[1], f[2]))
        T[f"foot.{s}"].matrix_world = m
        k, e = P["knee_pole"], P["elbow_pole"]
        T[f"knee.{s}"].location = V((sx * k[0], k[1], k[2]))
        T[f"elbow.{s}"].location = V((sx * e[0], e[1], e[2]))
    st = {"rig": rig, "T": T, "bar": bar, "P": P}
    _arms(st, 0.5)
    X.calibrate_poles(rig, T)
    _arms(st, 0.5)
    X.update()
    pt = bar_point(P, 0.5)
    st["grips"] = {}
    for s, sx in (("L", 1), ("R", -1)):
        st["grips"].update(X.fit_fingers(rig, s, pt + V((sx * P["grip_half"], 0, 0)), (1, 0, 0), P["bar_radius"], P["thumb"]))
    return st


def _arms(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    pt = bar_point(P, a)
    st["bar"].location = pt
    for s, sx in (("L", 1), ("R", -1)):
        hm = X.hand_on_bar(rig, s, pt + V((sx * P["grip_half"], 0, 0)), (-sx, 0, 0), P["forearm_dir"],
                           seat=P["seat"], ext=P["wrist_ext"], radius=P["bar_radius"])
        X.set_hand(T, s, hm)
    X.update()


def pose(st, a):
    rig = st["rig"]
    for pb in rig.pose.bones:
        if pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    _arms(st, a)
    X.apply_fingers(rig, st["grips"])
    X.update()
