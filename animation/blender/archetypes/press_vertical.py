"""Overhead press family (standing): barbell OHP / paused / behind-the-neck / push press, dumbbell
and kettlebell presses (both arms or one arm), bodyweight. a = 0 load at the shoulders,
a = 1 locked out overhead.

Physics: the load ends over the mid-foot and the shoulders; on the way up a barbell curves a
little forward around the chin, forearms stay vertical under the load. Push presses dip the knees
at the bottom and drive. One-arm presses keep the free hand at the hip.
Spec params: grip_half, grip_half_top, foot, toe_out, knee_pole, elbow_pole, wrist_ext, dip.
"""
import math

from mathutils import Matrix, Vector

import exlib as X

V = Vector
DEFAULTS = dict(grip_half=None, grip_half_top=None, foot=[0.11, 0.03, 0.078], toe_out=6.0,
                knee_pole=[0.16, -0.80, 0.50], elbow_pole=[0.55, -0.45, 1.0], wrist_ext=15.0, dip=None,
                thumb="wrapped")
ECCENTRIC_UP = False          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, 0.0, 1.10], azimuth=-38, elevation=8, distance=4.3, lens=55)


def _p(spec):
    P = {**DEFAULTS, **spec.get("params", {})}
    kind = X.load_kind(spec)
    single = "one-arm" in spec["id"] or "single-arm" in spec["id"]
    if P["grip_half"] is None:
        P["grip_half"] = 0.26 if kind in ("barbell", "ez_bar") else 0.21 if kind else 0.20
    if P["grip_half_top"] is None:
        P["grip_half_top"] = P["grip_half"] if kind in ("barbell", "ez_bar") else 0.13
    if P["dip"] is None:
        P["dip"] = 0.06 if "push-press" in spec["id"] else 0.0
    P["behind"] = "behind-the-neck" in spec["id"]
    P["single"] = single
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
        T[f"elbow.{s}"].location = V((sx * e[0], e[1], e[2]))
    st = {"rig": rig, "T": T, "P": P, "kind": kind, "loads": loads,
          "pelvis_rest": rig.data.bones["pelvis"].matrix_local.copy(),
          "arm": rig.data.bones["upperarm.L"].length + rig.data.bones["forearm.L"].length}
    if P["single"]:                                  # the free (right) arm hangs, hand on the hip
        T["elbow.R"].location = V((-0.45, 0.30, 1.0))
    _body(st, 0.5)
    X.calibrate_poles(rig, T)
    _body(st, 0.5)
    st["grips"] = {}
    for s in st["grip"]:
        c, axis = st["grip"][s]
        st["grips"].update(X.fit_fingers(rig, s, c, axis, X.GRIP_R.get(kind, 0.0145), P["thumb"]))
    return st


def _body(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    pr = st["pelvis_rest"]
    dip = P["dip"] * (1 - X.ease(min(1.0, a / 0.35)))     # push press: dip at the bottom, drive up
    m = pr.copy()
    m.translation = pr.translation + V((0, 0.0, -dip))
    rig.pose.bones["pelvis"].matrix = m
    X.update()
    X.pose.set_local(rig.pose.bones["spine"], ("X", 3.0 * (1 - a)))        # a little lean back under the load
    X.pose.set_local(rig.pose.bones["neck"], ("X", -6.0 * math.sin(math.pi * min(1.0, a * 1.6))))  # head out of the bar path
    X.update()
    sh = {s: X.joint(rig, f"upperarm.{s}") for s in "LR"}
    neck = X.joint(rig, "neck")
    r = X.GRIP_R.get(st["kind"], 0.0145)
    bar = st["kind"] in ("barbell", "ez_bar")
    st["grip"] = {}
    sides = (("L", 1),) if P["single"] else (("L", 1), ("R", -1))
    for s, sx in sides:
        g = P["grip_half"] + (P["grip_half_top"] - P["grip_half"]) * a
        y_rack = neck.y - (0.075 if not P["behind"] else -0.10)
        z0 = sh[s].z + 0.045
        if not bar:
            if st["kind"] == "kettlebell":           # front rack: at the collarbone in front of the shoulder
                y_rack, z0, g0 = sh[s].y - 0.17, sh[s].z + 0.03, 0.16   # hands beside the chin, clear of the head
            else:                                    # beside the head: elbows out, forearms vertical
                y_rack, z0, g0 = sh[s].y - 0.05, sh[s].z + 0.20, abs(sh[s].x) + 0.24
            g = g0 + (P["grip_half_top"] - g0) * a
        y1 = sh[s].y + 0.01                          # lockout over the shoulders / mid-foot
        lo, hi = z0, sh[s].z + st["arm"] + 0.2
        top = None
        for _ in range(16):                          # lockout height: wrist at arm's length
            z = (lo + hi) / 2
            c = V((sx * P["grip_half_top"], y1, z))
            hm = X.hand_on_bar(rig, s, c, (-sx, 0, 0), (0, 0, 1), ext=P["wrist_ext"], radius=r)
            if (hm.translation - sh[s]).length > st["arm"] * 0.975:
                hi = z
            else:
                lo, top = z, z
        e = X.ease(a)
        z = z0 + ((top or z0) - z0) * e
        if bar and not P["behind"]:
            # real bar path: straight up in front of the face (head pulled back), then over the
            # head to lockout above the mid-foot once the bar is past the forehead
            head, crown = X.joint(rig, "head"), X.joint(rig, "head", "tail")
            y_face = head.y - 0.135 - r - 0.01
            zt0, zt1 = crown.z - 0.05, crown.z + 0.07
            y_low = min(y_rack, y_face)
            y = y_low + (y1 - y_low) * X.ease((z - zt0) / (zt1 - zt0))
        else:
            y = y_rack + (y1 - y_rack) * e
            if bar and P["behind"]:                  # the bar passes behind the skull, never through it
                hd, cr = X.joint(rig, "head"), X.joint(rig, "head", "tail")
                ymin = hd.y + 0.125 + r + 0.012
                t = min(1.0, max(0.0, (z - (cr.z + 0.03)) / 0.12))      # smooth hand-over: no jump of the elbows
                y = y + (max(y, ymin) - y) * (1.0 - t * t * (3 - 2 * t))
        c = V((sx * g, y, z))
        hand_axis = V((-sx, 0, 0))
        if st["kind"] == "kettlebell":
            # the bell hangs in front of / outside the forearm in the rack and behind it at lockout;
            # the handle lies across that direction and turns with the hand
            rack, mid, lock = V((sx * 0.60, -0.75, -0.20)), V((sx * 0.60, -0.75, -0.20)), V((0.0, 0.75, -0.65))
            if a < 0.5:
                bell = rack.lerp(mid, X.ease(a / 0.5))
            else:
                bell = mid.lerp(lock, X.ease(max(0.0, (a - 0.6) / 0.4)))
            bell.normalize()
            # handle axis: front-back in the rack, turning smoothly to across at lockout (no sign
            # flips - a flipped axis turned the hand 180 deg in one frame)
            hand_axis = V((-0.32 * sx, 1, 0)).normalized().lerp(V((-sx, 0, 0)), min(1.0, e * 1.6)).normalized()
            st.setdefault("bell", {})[s] = bell
        st["grip"][s] = (c, hand_axis if st["kind"] == "kettlebell" else V((1, 0, 0)))
        hm = X.hand_on_bar(rig, s, c, hand_axis, (0, 0, 1), ext=P["wrist_ext"], radius=r)
        X.set_hand(T, s, hm)
        st.setdefault("hm", {})[s] = hm
    if P["single"]:                                  # free hand resting on the hip
        hip = X.joint(rig, "thigh.R")
        mm = Matrix.Rotation(math.radians(0), 4, "Y") @ rig.data.bones["hand.R"].matrix_local.to_3x3().to_4x4()
        mm.translation = hip + V((-0.10, -0.02, 0.10))
        X.set_hand(T, "R", rig.matrix_world @ rig.data.bones["hand.R"].matrix_local if False else mm)
    if st["loads"]:
        if bar:
            cl, cr = st["grip"]["L"][0], st["grip"]["R"][0]
            X.place_load(st["loads"][0], (cl + cr) / 2, (1, 0, 0))
        else:
            for o, s in zip(st["loads"], st["grip"]):
                up = V((0, 0, 1))
                if st["kind"] == "kettlebell":       # rack: bell on the outside of the forearm; lockout: behind it
                    sx = 1 if s == "L" else -1
                    up = -st["bell"][s]
                X.place_load(o, st["grip"][s][0], st["grip"][s][1], up)
    X.update()


def pose(st, a):
    _body(st, a)
    X.apply_fingers(st["rig"], st["grips"])
    X.update()
