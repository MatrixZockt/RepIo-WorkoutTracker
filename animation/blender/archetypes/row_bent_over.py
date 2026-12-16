"""Bent-over row family: barbell / EZ / reverse grip / Pendlay rows, dumbbell and kettlebell rows
(two arms or one arm, free hand on the knee). Torso hinged and held still, knees soft, back flat.
a = 0 arms long, a = 1 load at the lower ribs / navel.

Physics (plan/biomechanics.md): the body is shifted so the shoulders sit over the mid-foot and the
load hangs at arm's length under them; it rows close to the thighs to the stomach (it touches, it
never passes into it - checked by clip_mm). Pendlay: torso ~parallel, each rep from the floor.
Spec params: lean, drop, grip_half, foot, toe_out, knee_pole, elbow_pole, wrist_ext.
"""
import math

from mathutils import Matrix, Vector

import exlib as X

V = Vector
DEFAULTS = dict(lean=None, drop=None, grip_half=None, foot=[0.11, 0.03, 0.078], toe_out=5.0,
                knee_pole=[0.17, -0.80, 0.50], elbow_pole=[0.55, 0.65, 1.55], wrist_ext=0.0, thumb="wrapped")
ECCENTRIC_UP = False          # a rising 0 -> 1 is the lowering (slow) part
RG = 0.16
CAMERA = dict(target=[0, 0.0, 0.78], azimuth=-70, elevation=10, distance=3.8, lens=55)


def _p(spec):
    P = {**DEFAULTS, **spec.get("params", {})}
    i = spec["id"]
    kind = X.load_kind(spec)
    P["pendlay"] = "pendlay" in i
    P["reverse"] = "reverse-grip" in i
    P["neutral"] = kind in ("dumbbell", "kettlebell")
    P["single"] = "one-arm" in i or "single-arm" in i
    P["rear"] = "rear-delt" in i                      # elbows wide, pull toward the chest
    if P["lean"] is None:
        P["lean"] = 80.0 if P["pendlay"] else 52.0
    if P["drop"] is None:
        P["drop"] = 0.10 if P["pendlay"] else 0.07
    if P["grip_half"] is None:
        P["grip_half"] = 0.30 if P["pendlay"] else (RG if P["reverse"] else 0.26) if kind in ("barbell", "ez_bar") else 0.19
    if P["rear"]:
        P["grip_half"] = max(P["grip_half"], 0.30)
    return P


def build(spec, rig):
    P = _p(spec)
    X.update()
    kind = X.load_kind(spec)
    n = 0 if kind is None else (1 if kind in ("barbell", "ez_bar") or P["single"] else 2)
    loads = X.spawn_load(kind, n) if n else []
    T = X.add_ik(rig)
    rest_foot = {s: rig.data.bones[f"foot.{s}"].matrix_local.to_3x3() for s in "LR"}
    for s, sx in (("L", 1), ("R", -1)):
        m = (Matrix.Rotation(math.radians(P["toe_out"] * sx), 3, "Z") @ rest_foot[s]).to_4x4()
        f, k, e = P["foot"], P["knee_pole"], P["elbow_pole"]
        m.translation = V((sx * f[0], f[1], f[2]))
        T[f"foot.{s}"].matrix_world = m
        T[f"knee.{s}"].location = V((sx * k[0], k[1], k[2]))
        T[f"elbow.{s}"].location = V((sx * (e[0] + (0.35 if P["rear"] else 0.0)), e[1], e[2]))
    st = {"rig": rig, "T": T, "P": P, "kind": kind, "loads": loads,
          "pelvis_rest": rig.data.bones["pelvis"].matrix_local.copy(),
          "arm": rig.data.bones["upperarm.L"].length + rig.data.bones["forearm.L"].length,
          "mid_y": P["foot"][1] - 0.06}
    if P["pendlay"] and kind:                        # drop so the plates rest on the floor at a = 0
        lo, hi = 0.0, 0.45
        for _ in range(16):
            P["drop"] = (lo + hi) / 2
            _body(st, 0.0)
            if min(c.z for c, _a in st["grip"].values()) > 0.225:
                lo = P["drop"]
            else:
                hi = P["drop"]
    import hitbox
    for _ in range(12):                              # belly must not fold into the thighs
        _body(st, 1.0)
        X.settle(rig)
        if hitbox.hip_fold(rig) >= 72.0:
            break
        P["drop"] = max(0.0, P["drop"] * 0.75 - 0.01)
    _body(st, 0.5)
    X.calibrate_poles(rig, T)
    _body(st, 0.5)
    st["grips"] = {}
    for s in st["grip"]:
        c, axis = st["grip"][s]
        st["grips"].update(X.fit_fingers(rig, s, c, axis, X.GRIP_R.get(kind, 0.0145), P["thumb"]))
    return st


def _place_pelvis(st, back):
    rig, P = st["rig"], st["P"]
    pr = st["pelvis_rest"]
    m = Matrix.Rotation(math.radians(P["lean"]), 4, "X") @ pr.to_3x3().to_4x4()
    m.translation = pr.translation + V((0, back, -P["drop"]))
    rig.pose.bones["pelvis"].matrix = m
    X.update()


def _body(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    _place_pelvis(st, 0.0)
    X.pose.set_local(rig.pose.bones["neck"], ("X", -P["lean"] * 0.35))       # neck neutral, eyes ahead-down
    X.update()
    sh = (X.joint(rig, "upperarm.L") + X.joint(rig, "upperarm.R")) / 2
    _place_pelvis(st, st["mid_y"] + 0.01 - sh.y)
    sh = {s: X.joint(rig, f"upperarm.{s}") for s in "LR"}
    # contact point on the stomach (rear-delt rows: lower chest), just outside the skin
    ch = rig.matrix_world @ rig.pose.bones["spine"].matrix
    fwd = ch.to_3x3().col[2].normalized()            # bone Z points to the body's front
    up = ch.to_3x3().col[1].normalized()
    base = X.joint(rig, "spine", "tail") if P["rear"] else X.joint(rig, "spine", "head").lerp(X.joint(rig, "spine", "tail"), 0.75 if P["pendlay"] else 0.0)
    r = X.GRIP_R.get(st["kind"], 0.0145)
    st["grip"] = {}
    sides = (("L", 1),) if P["single"] else (("L", 1), ("R", -1))
    for s, sx in sides:
        if P["neutral"]:
            axis, bar_axis = V((0, 1, 0)), V((0, -1, 0))
        else:
            axis, bar_axis = V((1, 0, 0)), V((sx if P["reverse"] else -sx, 0, 0))
        # hanging (a = 0): wrist at arm's length below the shoulder
        lo, hi = sh[s].z - st["arm"] - 0.25, sh[s].z
        for _ in range(16):
            z = (lo + hi) / 2
            c0 = V((sx * P["grip_half"], st["mid_y"], z))
            hm = X.hand_on_bar(rig, s, c0, bar_axis, (0, 0, -1), ext=P["wrist_ext"], radius=r)
            if (hm.translation - sh[s]).length > st["arm"] * 0.985:
                lo = z
            else:
                hi = z
        # top (a = 1): against the stomach, 2.5 cm outside the skin surface of the trunk
        depth = (0.115 if not P["rear"] else 0.125) + (0.0)
        c1 = base + fwd * (depth + r + 0.012) + up * 0.02
        c1.x = sx * (P["grip_half"] if not P["neutral"] else 0.27)     # dumbbells finish beside the trunk
        e = X.ease(a)
        c = c0.lerp(c1, e)
        c.y -= 0.03 * math.sin(math.pi * e)          # stays close to the thighs on the way
        st["grip"][s] = (c, axis)
        X.set_hand(T, s, X.hand_on_bar(rig, s, c, bar_axis, (c - X.joint(rig, f"forearm.{s}")) if a > 0.05 else (0, 0, -1),
                                       ext=P["wrist_ext"], radius=r))
    if P["single"]:                                  # free hand braced on the knee
        knee = X.joint(rig, "shin.R")
        tgt = knee + V((-0.03, -0.14, 0.24))
        shd = X.joint(rig, "upperarm.R")
        if (tgt - shd).length > st["arm"] * 0.96:       # the free hand rests where the arm can reach
            tgt = shd + (tgt - shd).normalized() * st["arm"] * 0.96
        T["hand.R"].matrix_world = Matrix.Translation(tgt) @ \
            (rig.matrix_world @ rig.data.bones["hand.R"].matrix_local).to_3x3().to_4x4()     # relaxed hand, palm to the knee
    if st["loads"]:
        if len(st["loads"]) == 1 and not P["single"]:
            cl, cr = st["grip"]["L"][0], st["grip"]["R"][0]
            X.place_load(st["loads"][0], (cl + cr) / 2, (1, 0, 0))
        else:
            for o, s in zip(st["loads"], st["grip"]):
                X.place_load(o, st["grip"][s][0], st["grip"][s][1])
    X.update()


def pose(st, a):
    _body(st, a)
    X.apply_fingers(st["rig"], st["grips"])
    X.update()
