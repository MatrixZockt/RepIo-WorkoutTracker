"""Lunge / split squat family: split squat, Bulgarian split squat (rear foot on a bench), reverse
lunge, forward / walking lunge. The left leg leads. a = 0 standing, a = 1 bottom.

Physics (plan/biomechanics.md): torso upright (a few degrees forward, Bulgarian 10-15), the hips go
straight down until the front knee is ~90 deg and the rear knee hovers 3-4 cm above the floor;
front shin near vertical, rear heel up (on the ball of the foot). Reverse / forward lunges first
step the moving foot back / forward (lifted a few cm), then drop. Loads: dumbbells or kettlebells
hanging at the sides, a barbell on the traps, a kettlebell goblet at the chest, or hands on hips.
Spec params: mode, stride, width, lean, knee_gap.
"""
import math

import bpy
from mathutils import Matrix, Vector

import exlib as X

V = Vector
DEFAULTS = dict(mode=None, stride=None, width=0.10, lean=None, knee_gap=0.135, thumb="wrapped",
                bar_back=0.085, bar_down=0.035, grip_half=0.36)
ECCENTRIC_UP = True          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, 0.0, 0.80], azimuth=-80, elevation=8, distance=4.0, lens=55)


def _p(spec):
    P = {**DEFAULTS, **spec.get("params", {})}
    i = spec["id"]
    if P["mode"] is None:
        P["mode"] = ("bulgarian" if "bulgarian" in i else "reverse" if "reverse" in i
                     else "forward" if ("lunge" in i and "split" not in i) else "split")
    if P["stride"] is None:
        P["stride"] = 0.60 if P["mode"] == "bulgarian" else 0.66
    if P["lean"] is None:
        P["lean"] = 12.0 if P["mode"] == "bulgarian" else 4.0
    P["goblet"] = "goblet" in i
    return P


def build(spec, rig):
    P = _p(spec)
    X.update()
    kind = X.load_kind(spec)
    if P["goblet"]:
        kind = "kettlebell"
    n = 0 if kind is None else (1 if kind in ("barbell", "ez_bar") or P["goblet"] else 2)
    st = {"rig": rig, "P": P, "kind": kind, "loads": X.spawn_load(kind, n) if n else [],
          "pelvis_rest": rig.data.bones["pelvis"].matrix_local.copy(),
          "arm": rig.data.bones["upperarm.L"].length + rig.data.bones["forearm.L"].length,
          "rest_foot": {s: rig.data.bones[f"foot.{s}"].matrix_local.copy() for s in "LR"},
          "ankle_z": rig.data.bones["foot.L"].head_local.z}
    T = st["T"] = X.add_ik(rig)
    for s, sx in (("L", 1), ("R", -1)):
        T[f"knee.{s}"].location = V((sx * 0.12, -0.9, 0.5))       # knees track straight over the toes
        T[f"elbow.{s}"].location = V((sx * 0.45, 0.35, 0.9))
    if P["mode"] == "bulgarian":
        b = X.library_object("flat_bench")
        b.rotation_euler = (0, 0, math.radians(90))
        b.location = (0, P["stride"] * 0.5 + 0.20, 0)
        st["bench_top"] = 0.47
    # knees must know which way they bend before the depth search
    st["drop"] = 0.25
    _body(st, 0.6)
    X.calibrate_poles(rig, T)
    # depth: hips drop until the rear knee hovers knee_gap above the floor
    lo, hi = 0.0, 0.6
    for _ in range(16):
        st["drop"] = (lo + hi) / 2
        _body(st, 1.0)
        kz = X.joint(rig, "shin.R").z
        target = P["knee_gap"] + (st.get("bench_top", 0) * 0)
        if kz > target:
            lo = st["drop"]
        else:
            hi = st["drop"]
    if P["mode"] == "bulgarian":                     # front knee ~90 deg instead (rear knee is high)
        st["drop"] = min(st["drop"], 0.30)
    _body(st, 0.5)
    X.calibrate_poles(rig, T)
    _body(st, 0.5)
    st["grips"] = {}
    for s in st["grip"]:
        c, axis = st["grip"][s]
        st["grips"].update(X.fit_fingers(rig, s, c, axis, X.GRIP_R.get(kind, 0.0145), P["thumb"]))
    return st


def _foot(st, s, pos, pitch=0.0, on_ball=False):
    """Foot target rotated `pitch` deg about world X (positive = heel up). on_ball: `pos` is where the
    ball of the foot rests (the ankle is placed from it), otherwise `pos` is the ankle."""
    R = Matrix.Rotation(math.radians(pitch), 4, "X")
    m = R @ st["rest_foot"][s].to_3x3().to_4x4()
    if on_ball:
        b = st["rig"].data.bones[f"foot.{s}"]
        pos = pos - (R.to_3x3() @ (b.tail_local - b.head_local))
    m.translation = pos
    st["T"][f"foot.{s}"].matrix_world = m


def _body(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    w, L, az = P["width"], P["stride"], st["ankle_z"]
    front_y, rear_y = -L * 0.5, L * 0.5
    mode = P["mode"]
    step = X.ease(min(1.0, a / 0.45)) if mode in ("reverse", "forward") else 1.0
    down = X.ease(max(0.0, (a - 0.45) / 0.55)) if mode in ("reverse", "forward") else X.ease(a)
    lift = 0.06 * math.sin(math.pi * step) if mode in ("reverse", "forward") else 0.0
    # feet: left leads; reverse = the right foot steps back, forward = the left foot steps forward
    if mode == "reverse":
        fl, fr = V((w, front_y, az)), V((-w, front_y + (rear_y - front_y) * step, az + lift))
        pelvis_y = front_y + (rear_y - front_y) * 0.5 * step
    elif mode == "forward":
        fl, fr = V((w, rear_y + (front_y - rear_y) * step, az + lift)), V((-w, rear_y, az))
        pelvis_y = rear_y + (front_y - rear_y) * 0.5 * step
    else:
        fl, fr = V((w, front_y, az)), V((-w, rear_y, az))
        pelvis_y = 0.0
    _foot(st, "L", fl)
    rear_pitch = 58.0 * min(1.0, step * 1.2) * (0.55 + 0.45 * down)
    if mode == "bulgarian":
        _foot(st, "R", V((-w, rear_y + 0.06, st["bench_top"] + 0.075)), 125.0)   # laces on the bench, toes back
    else:
        ball = fr + (st["rig"].data.bones["foot.R"].tail_local - st["rig"].data.bones["foot.R"].head_local)
        ball.z = 0.018 + (fr.z - az)                         # the ball stays on the floor (lifts when stepping)
        _foot(st, "R", ball, rear_pitch, on_ball=True)      # heel up, on the ball of the foot
        X.pose.set_local(rig.pose.bones["toe.R"], ("X", -rear_pitch * 0.9))   # toes flat on the floor
    pr = st["pelvis_rest"]
    m = Matrix.Rotation(math.radians(P["lean"] * (0.4 + 0.6 * down)), 4, "X") @ pr.to_3x3().to_4x4()
    m.translation = pr.translation + V((0, pelvis_y + (0.04 if mode == "bulgarian" else 0.0), -(0.03 + (st["drop"] - 0.03) * down)))   # knees never lock straight
    rig.pose.bones["pelvis"].matrix = m
    X.update()
    X.pose.set_local(rig.pose.bones["neck"], ("X", -P["lean"] * 0.5 * down))
    X.update()
    st["grip"] = {}
    r = X.GRIP_R.get(st["kind"], 0.0145)
    kind = st["kind"]
    if kind in ("barbell", "ez_bar"):                     # bar on the traps, like the squat
        ch = rig.matrix_world @ rig.pose.bones["chest"].matrix
        neck = X.joint(rig, "neck")
        pt = neck - ch.to_3x3().col[2].normalized() * P["bar_back"] - ch.to_3x3().col[1].normalized() * P["bar_down"]
        for s, sx in (("L", 1), ("R", -1)):
            c = pt + V((sx * P["grip_half"], 0, 0))
            st["grip"][s] = (c, V((1, 0, 0)))
            X.set_hand(T, s, X.hand_on_bar(rig, s, c, (-sx, 0, 0), (0, -0.25, 1), radius=r))
        X.place_load(st["loads"][0], pt, (1, 0, 0))
    elif P["goblet"]:                                    # kettlebell held by the horns at the chest
        ch = rig.matrix_world @ rig.pose.bones["chest"].matrix
        fwd = ch.to_3x3().col[2].normalized()
        # handle at the top of the sternum, a palm's width in front of the chest; bell hangs below
        c = X.joint(rig, "chest", "tail") + fwd * 0.24 - V((0, 0, 0.05))
        for s, sx in (("L", 1), ("R", -1)):
            cs = c + V((sx * 0.055, 0, -0.02))                # hands on the horns
            st["grip"][s] = (cs, V((0, 0, 1)))
            X.set_hand(T, s, X.hand_on_bar(rig, s, cs, (0, 0, 1), (sx * -0.35, -0.25, 1), radius=r))
        X.place_load(st["loads"][0], c, (1, 0, 0), (0, 0, 1))
    else:                                                # loads (or empty hands) hanging at the sides
        for i, (s, sx) in enumerate((("L", 1), ("R", -1))):
            sh = X.joint(rig, f"upperarm.{s}")
            lo, hi = sh.z - st["arm"] - 0.25, sh.z
            for _ in range(16):
                z = (lo + hi) / 2
                c = V((sh.x + sx * (0.17 if kind else 0.05), sh.y, z))   # outside the front thigh
                hm = X.hand_on_bar(rig, s, c, (0, -1, 0), (0, 0, -1), radius=r)
                if (hm.translation - sh).length > st["arm"] * 0.985:
                    lo = z
                else:
                    hi = z
            X.set_hand(T, s, hm)
            if kind:
                st["grip"][s] = (c, V((0, 1, 0)))
                X.place_load(st["loads"][i], c, (0, 1, 0))
    X.update()


def pose(st, a):
    _body(st, a)
    if st["grips"] if "grips" in st else False:
        X.apply_fingers(st["rig"], st["grips"])
    X.update()


def rep_phases(spec):
    """Stepping lunges (forward / reverse / walking): out and down, a rest, rise, a breath, then a
    calm step back - each part with its own smooth start and stop. The step back used to share one
    fast second with the rise. Split squats and Bulgarians use the default rep."""
    if _p(spec)["mode"] not in ("forward", "reverse"):
        return X.rep_phases(True)
    seg = lambda a0, a1, n: [a0 + (a1 - a0) * X.min_jerk((i + 1) / n) for i in range(n)]
    out = [0.0] * 4
    out += seg(0.0, 0.45, 12)            # step out
    out += seg(0.45, 1.0, 14)            # lower, slow and controlled
    out += [1.0] * 4
    out += seg(1.0, 0.45, 12)            # rise
    out += [0.45] * 2                    # settle over the front foot
    out += seg(0.45, 0.0, 12)            # step back, unhurried
    return out[:60]
