"""Standing calf raises (bodyweight on a step, single leg, dumbbells at the sides, barbell on the
traps). Knees straight but not locked, body stays tall and rises straight up over the balls of
the feet. a = 0 heels down (on a step: below the step), a = 1 high on the toes.
Spec params: top_deg, bottom_deg.
"""
import math

from mathutils import Matrix, Vector

import exlib as X

V = Vector
DEFAULTS = dict(top_deg=34.0, bottom_deg=None, thumb="wrapped", bar_back=0.085, bar_down=0.035, grip_half=0.36)
ECCENTRIC_UP = False          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, 0.0, 0.70], azimuth=-70, elevation=6, distance=3.6, lens=55)


def build(spec, rig):
    P = {**DEFAULTS, **spec.get("params", {})}
    X.update()
    kind = X.load_kind(spec)
    i = spec["id"]
    st = {"rig": rig, "P": P, "kind": kind, "single": "single-leg" in i,
          "step": "plyo_box" in spec["equipment"], "loads": [],
          "arm": rig.data.bones["upperarm.L"].length + rig.data.bones["forearm.L"].length,
          "pelvis_rest": rig.data.bones["pelvis"].matrix_local.copy(),
          "rest_foot": {s: rig.data.bones[f"foot.{s}"].matrix_local.copy() for s in "LR"}}
    if P["bottom_deg"] is None:
        P["bottom_deg"] = -18.0 if st["step"] else 0.0
    st["base"] = 0.0
    if st["step"]:                                       # only the balls of the feet on the box edge
        box = X.library_object("plyo_box")
        X.update()
        ys = [(box.matrix_world @ v.co).y for v in box.data.vertices]
        ball_y = rig.data.bones["foot.L"].tail_local.y
        box.location.y += (ball_y + 0.035) - max(ys)
        X.update()
        st["base"] = max((box.matrix_world @ v.co).z for v in box.data.vertices)
    if kind:
        st["loads"] = X.spawn_load(kind, 1 if kind in ("barbell", "ez_bar") else 2)
    st["T"] = X.add_ik(rig)
    for s, sx in (("L", 1), ("R", -1)):
        st["T"][f"knee.{s}"].location = V((sx * 0.15, -0.8, 0.5))
        st["T"][f"elbow.{s}"].location = V((sx * 0.45, 0.35, 1.0))
    _body(st, 0.5)
    X.calibrate_poles(rig, st["T"])
    _body(st, 0.5)
    st["grips"] = {}
    for s in st["grip"]:
        c, axis = st["grip"][s]
        st["grips"].update(X.fit_fingers(rig, s, c, axis, X.GRIP_R.get(kind, 0.0145), P["thumb"]))
    return st


def _foot(st, s, ball, pitch):
    R = Matrix.Rotation(math.radians(pitch), 4, "X")
    b = st["rig"].data.bones[f"foot.{s}"]
    m = R @ st["rest_foot"][s].to_3x3().to_4x4()
    m.translation = ball - (R.to_3x3() @ (b.tail_local - b.head_local))
    st["T"][f"foot.{s}"].matrix_world = m
    return m.translation


def _body(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    pitch = P["bottom_deg"] + (P["top_deg"] - P["bottom_deg"]) * X.ease(a)
    rise = 0.0
    for s, sx in (("L", 1), ("R", -1)):
        b = rig.data.bones[f"foot.{s}"]
        ball = V((sx * 0.125, b.tail_local.y, 0.018 + st["base"]))
        if st["single"] and s == "R":                    # free leg: knee bent, foot behind
            T["foot.R"].matrix_world = Matrix.Translation(V((-0.11, 0.28, 0.35 + st["base"]))) @ \
                (Matrix.Rotation(math.radians(60), 4, "X") @ st["rest_foot"]["R"].to_3x3().to_4x4())
            continue
        ankle = _foot(st, s, ball, pitch)
        rise = ankle.z - b.head_local.z
    pr = st["pelvis_rest"]
    m = pr.copy()
    m.translation = pr.translation + V((0, 0, rise - 0.004))
    rig.pose.bones["pelvis"].matrix = m
    X.update()
    r = X.GRIP_R.get(st["kind"], 0.0145)
    st["grip"] = {}
    if st["kind"] in ("barbell", "ez_bar"):
        ch = rig.matrix_world @ rig.pose.bones["chest"].matrix
        neck = X.joint(rig, "neck")
        pt = neck - ch.to_3x3().col[2].normalized() * P["bar_back"] - ch.to_3x3().col[1].normalized() * P["bar_down"]
        for s, sx in (("L", 1), ("R", -1)):
            c = pt + V((sx * P["grip_half"], 0, 0))
            st["grip"][s] = (c, V((1, 0, 0)))
            X.set_hand(T, s, X.hand_on_bar(rig, s, c, (-sx, 0, 0), (0, -0.25, 1), radius=r))
        X.place_load(st["loads"][0], pt, (1, 0, 0))
    else:
        for i, (s, sx) in enumerate((("L", 1), ("R", -1))):
            c, hm = X.hang_at_side(rig, s, sx, st["arm"], r, out=0.10 if st["kind"] else 0.05)
            X.set_hand(T, s, hm)
            if st["kind"]:
                st["grip"][s] = (c, V((0, 1, 0)))
                X.place_load(st["loads"][i], c, (0, 1, 0))
    X.update()


def pose(st, a):
    _body(st, a)
    if st.get("grips"):
        X.apply_fingers(st["rig"], st["grips"])
    X.update()
