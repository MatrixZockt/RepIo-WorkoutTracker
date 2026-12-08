"""Squat (barbell back squat family): feet planted shoulder-width, toes out; bar on the upper traps,
hands just outside the shoulders; hips sit down and back to parallel, torso leans with a neutral
spine, knees track over the toes. a = 0 standing, a = 1 bottom.

Spec params (defaults = Barbell Back Squat): grip_half, drop, back, lean, foot, toe_out,
knee_pole, elbow_pole, bar_back, bar_down, bar_radius.
"""
import math

from mathutils import Matrix, Vector

import exlib as X

V = Vector
DEFAULTS = dict(thumb="wrapped", seat="palm", wrist_ext=12.0, grip_half=0.40, drop=0.33, back=0.22, lean=40.0, foot=[0.125, 0.035, 0.078], toe_out=10.0,
                knee_pole=[0.40, -0.70, 0.50], elbow_pole=[0.45, 0.22, 0.45], bar_back=0.085, bar_down=0.035,
                bar_radius=0.01425, forearm_dir=[0, -0.25, 1])
ECCENTRIC_UP = True          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, 0.0, 0.92], azimuth=-38, elevation=8, distance=3.9, lens=55)


def _p(spec):
    return {**DEFAULTS, **spec.get("params", {})}


def bar_point(st):
    """High bar: on the traps, a little below and behind the base of the neck."""
    rig, P = st["rig"], st["P"]
    ch = rig.matrix_world @ rig.pose.bones["chest"].matrix
    neck = X.joint(rig, "neck")
    back = -ch.to_3x3().col[2].normalized()          # bone Z points to the front
    up = ch.to_3x3().col[1].normalized()
    return neck + back * P["bar_back"] - up * P["bar_down"]


def build(spec, rig):
    P = _p(spec)
    X.update()
    bar = X.library_object(spec["equipment"][0])
    T = X.add_ik(rig)
    rest_foot = {s: rig.data.bones[f"foot.{s}"].matrix_local.to_3x3() for s in "LR"}
    for s, sx in (("L", 1), ("R", -1)):
        m = (Matrix.Rotation(math.radians(P["toe_out"] * sx), 3, "Z") @ rest_foot[s]).to_4x4()
        f, k, e = P["foot"], P["knee_pole"], P["elbow_pole"]
        m.translation = V((sx * f[0], f[1], f[2]))
        T[f"foot.{s}"].matrix_world = m
        T[f"knee.{s}"].location = V((sx * k[0], k[1], k[2]))       # knees out over the toes
        T[f"elbow.{s}"].location = V((sx * e[0], e[1], e[2]))      # elbows down and back
    st = {"rig": rig, "T": T, "bar": bar, "P": P, "pelvis_rest": rig.data.bones["pelvis"].matrix_local.copy()}
    _body(st, 0.5)
    X.calibrate_poles(rig, T)
    _body(st, 0.5)
    pt = bar_point(st)
    st["grips"] = {}
    for s, sx in (("L", 1), ("R", -1)):
        st["grips"].update(X.fit_fingers(rig, s, pt + V((sx * P["grip_half"], 0, 0)), (1, 0, 0), P["bar_radius"], P["thumb"]))
    return st


def _body(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    pr = st["pelvis_rest"]
    m = Matrix.Rotation(math.radians(P["lean"] * a), 4, "X") @ pr.to_3x3().to_4x4()
    m.translation = pr.translation + V((0, P["back"] * a, -P["drop"] * a))
    rig.pose.bones["pelvis"].matrix = m
    X.update()
    # neutral spine, a little extra chest-up, gaze stays forward
    for name, k in (("spine", -0.10), ("chest", -0.06)):
        X.pose.set_local(rig.pose.bones[name], ("X", -P["lean"] * k * a))
    # neutral neck: the head follows the torso, eyes on the floor a couple of metres ahead
    X.pose.set_local(rig.pose.bones["neck"], ("X", -P["lean"] * 0.22 * a))
    X.update()
    pt = bar_point(st)
    st["bar"].location = pt
    for s, sx in (("L", 1), ("R", -1)):
        hm = X.hand_on_bar(rig, s, pt + V((sx * P["grip_half"], 0, 0)), (-sx, 0, 0), P["forearm_dir"],
                           seat=P["seat"], ext=P["wrist_ext"], radius=P["bar_radius"])
        X.set_hand(T, s, hm)
    X.update()


def pose(st, a):
    _body(st, a)
    X.apply_fingers(st["rig"], st["grips"])
    X.update()
