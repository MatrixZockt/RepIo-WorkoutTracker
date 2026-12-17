"""Pull-up family on the pull-up bar: pull-up, wide / close grip, chin-up (underhand), pause and
negative pull-ups, behind-the-neck (head forward). The hands stay on the bar, the body moves.
a = 0 dead hang, a = 1 chin over the bar.

Physics (plan/biomechanics.md): dead hang with straight arms under the bar; the body pulls up with
a slight hollow lean back (5 -> 12 deg), chest toward the bar, chin clears it with a small head
tilt, elbows drive down and out (chin-up: down and in, forward). Legs hang together, knees
slightly bent, no swing.
Spec params: grip_half, lean_bottom, lean_top, chin_clear.
"""
import math

from mathutils import Matrix, Vector

import exlib as X

V = Vector
BAR_Z, BAR_R = 2.26, 0.016
DEFAULTS = dict(grip_half=None, lean_bottom=4.0, lean_top=13.0, chin_clear=0.03, thumb="wrapped")
ECCENTRIC_UP = False          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, 0.0, 1.55], azimuth=-35, elevation=6, distance=5.4, lens=55)


def _p(spec):
    P = {**DEFAULTS, **spec.get("params", {})}
    i = spec["id"]
    P["under"] = "chin-up" in i
    if P["grip_half"] is None:
        P["grip_half"] = 0.40 if "wide" in i else 0.09 if "close" in i else 0.17 if (P["under"] or "neutral" in i) else 0.30
    P["behind"] = "behind-the-neck" in i
    return P


def build(spec, rig):
    P = _p(spec)
    X.update()
    X.library_object("pull_up_bar")
    T = X.add_ik(rig, arms=True, legs=False)
    st = {"rig": rig, "T": T, "P": P, "pelvis_rest": rig.data.bones["pelvis"].matrix_local.copy(),
          "arm": rig.data.bones["upperarm.L"].length + rig.data.bones["forearm.L"].length}
    # solve the body height for the dead hang (a = 0) and the top (a = 1)
    st["z0"] = _solve(st, 0.0, lambda: st["hang_err"])
    st["z1"] = _solve(st, 1.0, lambda: X.joint(rig, "head").z - (BAR_Z + P["chin_clear"] + 0.04))
    _body(st, 0.5)
    X.calibrate_poles(rig, T)
    _body(st, 0.5)
    st["grips"] = {}
    for s, sx in (("L", 1), ("R", -1)):
        st["grips"].update(X.fit_fingers(rig, s, V((sx * P["grip_half"], 0, BAR_Z)), (1, 0, 0), BAR_R, P["thumb"]))
    return st


def _solve(st, a, err):
    lo, hi = -1.2, 0.8
    for _ in range(18):
        st["lift"] = (lo + hi) / 2
        _body(st, a, solving=True)
        if err() > 0:
            hi = st["lift"]
        else:
            lo = st["lift"]
    return st["lift"]


def _body(st, a, solving=False):
    rig, T, P = st["rig"], st["T"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    e = X.ease(a)
    lift = st["lift"] if solving else st["z0"] + (st["z1"] - st["z0"]) * e
    lean = P["lean_bottom"] + (P["lean_top"] - P["lean_bottom"]) * e
    pr = st["pelvis_rest"]
    m = Matrix.Rotation(math.radians(-lean), 4, "X") @ pr.to_3x3().to_4x4()   # lean back (hollow)
    back = 0.03 + 0.13 * e                       # chest comes to the bar; the face stays behind it
    m.translation = pr.translation + V((0, back, lift))
    rig.pose.bones["pelvis"].matrix = m
    X.update()
    for s in "LR":                                     # knees bent, feet crossed behind: clear of the floor
        X.pose.set_local(rig.pose.bones[f"thigh.{s}"], ("X", -(12.0 + 6 * e)))   # knees straight ahead
        X.pose.set_local(rig.pose.bones[f"shin.{s}"], ("X", 68.0 + 6 * e))      # +X flexes the knee
        X.pose.set_local(rig.pose.bones[f"foot.{s}"], ("X", -25.0))
    X.pose.set_local(rig.pose.bones["neck"], ("X", (12.0 if not P["behind"] else -25.0) * e))  # chin past the bar
    X.update()
    sh = {s: X.joint(rig, f"upperarm.{s}") for s in "LR"}
    st["hang_err"] = 0.0
    for s, sx in (("L", 1), ("R", -1)):
        c = V((sx * P["grip_half"], 0.0, BAR_Z))
        axis = (sx, 0, 0) if P["under"] else (-sx, 0, 0)
        hm = X.hand_on_bar(rig, s, c, axis, (0, 0, 1), radius=BAR_R)
        X.set_hand(T, s, hm)
        d = (hm.translation - sh[s]).length - st["arm"] * 0.985
        st["hang_err"] = max(st["hang_err"], -d) if s == "L" else max(st["hang_err"], -d)
        out = (0.18, -0.30) if P["under"] else (0.45, -0.05)
        T[f"elbow.{s}"].location = sh[s] + V((sx * out[0], out[1], -0.30))
    X.update()


def pose(st, a):
    _body(st, a)
    X.apply_fingers(st["rig"], st["grips"])
    X.update()
