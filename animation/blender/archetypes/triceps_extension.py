"""Triceps extension family: overhead (EZ bar, barbell, one dumbbell or kettlebell in both hands,
one arm), lying / skull crusher on a flat bench (barbell, EZ bar, dumbbells, kettlebells) and
bent-over kickbacks (dumbbells, one-arm kettlebell). Only the elbows move.
a = 0 arms straight (extended), a = 1 elbows bent (stretch).

Physics (plan/biomechanics.md): the upper arm stays still - vertical by the ears overhead,
vertical tilted ~12 deg toward the head lying, along the torso for kickbacks - and the forearm
swings about the elbow; overhead the load lowers behind the head, lying it lowers toward the
forehead, never through it (clip_mm).
Spec params: mode, flex, grip_half.
"""
import math

from mathutils import Matrix, Vector

import exlib as X

V = Vector
DEFAULTS = dict(mode=None, roll=None, flex=None, grip_half=None, thumb="wrapped", foot=[0.105, 0.03, 0.078], toe_out=5.0)
ECCENTRIC_UP = True          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, 0.0, 1.15], azimuth=-55, elevation=8, distance=3.8, lens=55)
ARM_K = 0.96     # a little slack: the shoulder girdle moves after the pose is set, the arm must not be pulled straight past its limit
LYING = dict(pad_top=0.47, rig_drop=0.118, rig_y=-1.10, foot=[0.25, -0.74, 0.078], knee_pole=[0.30, -0.62, 1.30])


def _p(spec):
    P = {**DEFAULTS, **spec.get("params", {})}
    i = spec["id"]
    if P["mode"] is None:
        P["mode"] = ("lying" if ("skull" in i or "lying" in i) else "kickback" if "kickback" in i else "overhead")
    if P["flex"] is None:
        P["flex"] = {"overhead": 122.0, "lying": 105.0, "kickback": 92.0}[P["mode"]]
    if P.get("roll") is None:
        P["roll"] = 20.0 if P["mode"] == "overhead" else 0.0     # elbows turn a little in the shoulder: less wrist twist
    P["single"] = "single-arm" in i or "one-arm" in i
    return P


def camera_for(P):
    if P["mode"] == "lying":
        return dict(target=[0, -0.35, 0.85], azimuth=-40, elevation=28, distance=3.6, lens=55)
    if P["mode"] == "kickback":
        return dict(target=[0, 0.0, 0.85], azimuth=-80, elevation=8, distance=3.6, lens=55)
    return CAMERA


def build(spec, rig):
    P = _p(spec)
    globals()["CAMERA"] = camera_for(P)               # the renderer reads mod.CAMERA after build
    X.update()
    kind = X.load_kind(spec)
    shared = P["mode"] == "overhead" and kind in ("dumbbell", "kettlebell") and not P["single"]
    n = 0 if kind is None else (1 if kind in ("barbell", "ez_bar") or shared or P["single"] else 2)
    st = {"rig": rig, "P": P, "kind": kind, "shared": shared, "loads": X.spawn_load(kind, n) if n else [],
          "lu": rig.data.bones["upperarm.L"].length, "lf": rig.data.bones["forearm.L"].length * ARM_K}
    if P["grip_half"] is None:
        P["grip_half"] = 0.04 if shared else 0.12 if kind in ("barbell", "ez_bar") else 0.16
    if P["mode"] == "lying":
        rig.rotation_euler = (math.radians(-90), 0, 0)
        rig.location = V((0.0, LYING["rig_y"], LYING["pad_top"] + LYING["rig_drop"]))
        X.update()
        X.library_object("flat_bench")
    T = st["T"] = X.add_ik(rig)
    rest_foot = {s: rig.data.bones[f"foot.{s}"].matrix_local.to_3x3() for s in "LR"}
    for s, sx in (("L", 1), ("R", -1)):
        if P["mode"] == "lying":
            m = (Matrix.Rotation(math.radians(-14 * sx), 3, "Z") @ rest_foot[s]).to_4x4()
            f, k = LYING["foot"], LYING["knee_pole"]
        else:
            m = (Matrix.Rotation(math.radians(P["toe_out"] * sx), 3, "Z") @ rest_foot[s]).to_4x4()
            f, k = P["foot"], [0.16, -0.80, 0.50]
        m.translation = V((sx * f[0], f[1], f[2]))
        T[f"foot.{s}"].matrix_world = m
        T[f"knee.{s}"].location = V((sx * k[0], k[1], k[2]))
    st["pelvis_rest"] = rig.data.bones["pelvis"].matrix_local.copy()
    _body(st, 0.5)
    X.calibrate_poles(rig, T)
    _body(st, 0.5)
    st["grips"] = {}
    for s in st["grip"]:
        c, axis = st["grip"][s]
        st["grips"].update(X.fit_fingers(rig, s, c, axis, X.GRIP_R.get(kind, 0.0145), P["thumb"]))
    return st


def _arm_dirs(st, s, sx, a):
    """Upper arm direction u (fixed) and forearm direction f for this phase, world space."""
    rig, P = st["rig"], st["P"]
    th = math.radians(1.0 + (P["flex"] - 1.0) * X.ease(a))      # a = 0: arm fully extended
    if P["mode"] == "overhead":
        u = V((sx * 0.07, -0.10, 1.0)).normalized()
        b = V((0, 1, 0)) - u * u.y                       # forearm folds back behind the head
        if st["shared"]:
            b = b + V((-sx * 0.6, 0, 0))                 # one dumbbell in both hands: the forearms converge on the handle
    elif P["mode"] == "lying":
        u = V((sx * 0.03, 0.21, 1.0)).normalized()       # tilted toward the head
        b = V((0, 1, 0)) - u * u.y                       # forearm folds toward the forehead
    else:
        sh, hip = X.joint(rig, f"upperarm.{s}"), X.joint(rig, f"thigh.{s}")
        u = (hip - sh).normalized()                      # along the torso, elbow back, beside the body
        u = (u + V((sx * 0.70, 0, 0.30))).normalized()
        b = V((0, 0, -1)) - u * u.z                      # forearm hangs down at 90 deg
        th = math.radians(P["flex"] * (1 - X.ease(a)) + 3.0 * X.ease(a))  # a = 1 straight (no lockout past 0)
        th = math.radians(P["flex"]) - th if False else th
    b.normalize()
    f = (u * math.cos(th) + b * math.sin(th)).normalized()
    if P["mode"] == "kickback":
        f = (u * math.cos(th) + b * math.sin(th)).normalized()
    return u, f, b


def _body(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    pr = st["pelvis_rest"]
    if P["mode"] == "kickback":                          # hinged forward, back flat, torso ~parallel
        m = Matrix.Rotation(math.radians(72), 4, "X") @ pr.to_3x3().to_4x4()
        m.translation = pr.translation + V((0, 0.22, -0.07))
        rig.pose.bones["pelvis"].matrix = m
        X.update()
        X.pose.set_local(rig.pose.bones["neck"], ("X", -28))
    X.update()
    r = X.GRIP_R.get(st["kind"], 0.0145)
    st["grip"] = {}
    sides = (("L", 1),) if P["single"] else (("L", 1), ("R", -1))
    for s, sx in sides:
        u, f, b = _arm_dirs(st, s, sx, a)
        sh = X.joint(rig, f"upperarm.{s}")
        elbow = sh + u * st["lu"]
        wrist = elbow + f * st["lf"]
        if st["shared"]:                                 # one dumbbell / kettlebell held in both hands
            axis, bar_axis = (V((1, 0, 0)), V((-sx, 0, 0))) if P["mode"] != "lying" else (f, f)     # overhead: both hands side by side on the one handle
        elif st["kind"] in ("barbell", "ez_bar"):
            axis, bar_axis = V((1, 0, 0)), V((-sx, 0, 0))
        elif P["mode"] == "kickback":                    # neutral grip, handle across the forearm
            ref = V((0, -1, -0.6))                       # index forward when hanging, down when extended
            bar_axis = (ref - f * ref.dot(f)).normalized()
            axis = -bar_axis
        else:
            axis, bar_axis = V((1, 0, 0)), V((-sx, 0, 0))
        EXT = 0.0 if st["shared"] else 0.0               # cupped under the plate: the wrists bend back, not 120 deg
        c = wrist + f * 0.08
        if st["shared"] and P["mode"] != "lying":
            c.x = sx * 0.05
        if P["mode"] in ("overhead", "lying") and not st["shared"]:
            c.x = sx * max(abs(c.x), P["grip_half"]) if st["kind"] in ("barbell", "ez_bar") else c.x
        for _ in range(3):                               # place the grip so the wrist lands on the arm
            hm = X.hand_on_bar(rig, s, c, bar_axis, f, ext=EXT, radius=r)
            c = c + (wrist - hm.translation)
        hm = X.hand_on_bar(rig, s, c, bar_axis, f, ext=EXT, radius=r)
        X.set_hand(T, s, hm)
        pr = -b * 0.9
        if P.get("roll"):                                # turn the elbow about the upper arm (shoulder rotation)
            pr = Matrix.Rotation(math.radians(P["roll"] * sx), 3, u) @ pr
        T[f"elbow.{s}"].location = elbow + pr             # opposite the forearm's swing (continuous)
        st["grip"][s] = (c, axis)
    if P["single"]:                                      # free hand on the hip / bench side
        T["elbow.R"].location = X.joint(rig, "upperarm.R") + V((-0.4, 0.3, -0.3))
        mm = ((rig.matrix_world @ rig.pose.bones["hand.R"].matrix).copy() if P["mode"] == "kickback" else (rig.matrix_world @ rig.data.bones["hand.R"].matrix_local).to_3x3().to_4x4())      # relaxed free hand
        mm.translation = X.joint(rig, "thigh.R") + V((-0.12, 0.0, 0.08))
        X.set_hand(T, "R", mm)
    if st["loads"]:
        if len(st["loads"]) == 1 and not P["single"]:
            cl, cr = st["grip"]["L"][0], st["grip"]["R"][0]
            mid = (cl + cr) / 2
            if st["shared"]:
                X.place_load(st["loads"][0], mid, (1, 0, 0), (0, 0, 1)) if P["mode"] != "lying" else X.place_load(st["loads"][0], mid, st["grip"]["L"][1], (0, -1, 0))
            else:
                X.place_load(st["loads"][0], mid, (1, 0, 0), (0, 0, 1))
        else:
            up = (0, 0, -1) if (st["kind"] == "kettlebell" and P["mode"] == "lying") else (0, 0, 1)   # bottoms-up: the bell never hangs through the forearm
            for o, s in zip(st["loads"], st["grip"]):
                X.place_load(o, st["grip"][s][0], st["grip"][s][1], up)
    X.update()


def pose(st, a):
    _body(st, a)
    X.apply_fingers(st["rig"], st["grips"])
    X.update()
