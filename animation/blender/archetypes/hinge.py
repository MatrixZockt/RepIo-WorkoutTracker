"""Hip hinge family: Romanian deadlift, deadlift, good morning (barbell, EZ bar, dumbbells,
kettlebell or bodyweight). Feet planted, knees soft, the hips push back while the torso tips
forward with a neutral spine. a = 0 standing tall, a = 1 bottom.

Physics: a hanging load hangs straight under the shoulders and stays over the middle of the foot,
so each frame the body is shifted until the shoulders sit over the mid-foot and the load is
hung at arm's length below them. Good mornings carry the bar on the upper back instead.

Modes (from the id unless params.mode is given):
  rdl       bar travels down the thighs to just below the knee (romanian, stiff-leg, single-leg)
  deadlift  hips lower more and the plates reach the floor
  back      good morning: bar on the traps, hands beside the shoulders, torso to ~parallel
Spec params: mode, grip_half, foot, toe_out, knee_pole, elbow_pole, drop, lean_max, wrist_ext.
"""
import math

from mathutils import Matrix, Vector

import exlib as X

V = Vector
DEFAULTS = dict(depth=None, grip_half=None, foot=[0.105, 0.03, 0.078], toe_out=5.0, knee_pole=[0.16, -0.80, 0.50],
                elbow_pole=[0.35, 0.60, 1.00], drop=None, lean_max=None, wrist_ext=0.0, thumb="wrapped",
                bar_back=0.11, bar_down=0.02)
MODES = {   # grip half-width, hip drop at the bottom, how far the load travels / torso tips
    "rdl": dict(grip_half=0.275, drop=0.05, bottom="below_knee", depth=1.05),
    "deadlift": dict(grip_half=0.33, drop=0.24, bottom="floor"),
    "back": dict(grip_half=0.36, drop=0.04, lean_max=78.0),
}
SQUASH = 0.0                # the buttocks keep their shape in a deep hinge (no implosion)
ECCENTRIC_UP = True          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, 0.0, 0.80], azimuth=-62, elevation=8, distance=3.9, lens=55)


def _mode(spec):
    i = spec["id"]
    if "good-morning" in i or "jefferson" in i:
        return "back"
    if any(k in i for k in ("romanian", "rdl", "stiff", "single-leg")):
        return "rdl"
    return "deadlift"


SUMO = dict(foot=[0.38, 0.03, 0.078], toe_out=23.0, grip_half=0.15, knee_pole=[0.85, -0.55, 0.45])


def _p(spec):
    P = {**DEFAULTS, **(SUMO if "sumo" in spec["id"] else {}), **spec.get("params", {})}
    mode = P.get("mode") or _mode(spec)
    P["mode"] = mode
    for k, v in MODES[mode].items():
        if P.get(k) is None:
            P[k] = v
    return P


def build(spec, rig):
    P = _p(spec)
    X.update()
    kind = X.load_kind(spec)
    if "sumo" in spec["id"] and kind == "kettlebell":
        n, P["grip_half"] = 1, 0.055
    elif kind == "kettlebell" and "double" not in spec["id"] and P["mode"] != "back":
        n, P["grip_half"] = 1, 0.065                 # one kettlebell between the feet, both hands
    else:
        n = 0 if kind is None else (2 if kind in ("dumbbell", "kettlebell") else 1)
    loads = X.spawn_load(kind, n) if n else []
    if P["mode"] == "deadlift" and n != 2 and "sumo" not in spec["id"] and "foot" not in spec.get("params", {}):
        P["foot"], P["toe_out"], P["knee_pole"] = [0.15, 0.03, 0.078], 18.0, [0.45, -0.80, 0.50]   # knees out: room for the torso between the thighs
        if kind == "kettlebell":                     # one bell between the feet: a wide, toes-out stance
            P["foot"], P["toe_out"], P["knee_pole"] = [0.16, 0.03, 0.078], 18.0, [0.50, -0.75, 0.50]
    T = X.add_ik(rig)
    rest_foot = {s: rig.data.bones[f"foot.{s}"].matrix_local.to_3x3() for s in "LR"}
    for s, sx in (("L", 1), ("R", -1)):
        m = (Matrix.Rotation(math.radians(P["toe_out"] * sx), 3, "Z") @ rest_foot[s]).to_4x4()
        f, k, e = P["foot"], P["knee_pole"], P["elbow_pole"]
        m.translation = V((sx * f[0], f[1], f[2]))
        T[f"foot.{s}"].matrix_world = m
        T[f"knee.{s}"].location = V((sx * k[0], k[1], k[2]))
        T[f"elbow.{s}"].location = V((sx * e[0], e[1], e[2]))
        if P["mode"] == "back":
            T[f"elbow.{s}"].location = V((sx * 0.45, 0.22, 0.45))
    st = {"spec_id": spec["id"], "rig": rig, "T": T, "P": P, "kind": kind, "loads": loads,
          "pelvis_rest": rig.data.bones["pelvis"].matrix_local.copy(),
          "arm": (rig.data.bones["upperarm.L"].length + rig.data.bones["forearm.L"].length)}
    st["mid_y"] = P["foot"][1] - 0.06                # mid-foot (front is -Y)
    if P["mode"] == "deadlift" and n == 2:           # suitcase deadlift: sits down more, back more upright
        P["drop"] = 0.30
        for s, sx in (("L", 1), ("R", -1)):          # knees straight forward, inside the weights
            T[f"knee.{s}"].location = V((sx * 0.14, -0.85, 0.5))
    if P["mode"] == "deadlift" and n == 2:           # suitcase: squat down with a fairly upright back
        import hitbox
        P["lean_max"] = 38.0
        best = None
        for lean in (34.0, 40.0, 46.0, 52.0, 58.0, 64.0, 70.0, 76.0, 82.0, 88.0):
            P["lean_max"] = lean
            lo, hi = 0.1, 0.7
            for _ in range(16):
                P["drop"] = (lo + hi) / 2
                _body(st, 1.0)
                if _load_z(st) > _target_z(st):
                    lo = P["drop"]
                else:
                    hi = P["drop"]
            _body(st, 1.0)
            X.settle(rig)
            pen = hitbox.penetrations(rig, 0.0)
            hipflex = -min(X.joints.angles(rig.pose.bones["thigh.L"])[0], X.joints.angles(rig.pose.bones["thigh.R"])[0])
            hipflex = -min(X.joints.angles(rig.pose.bones["thigh.L"])[0], X.joints.angles(rig.pose.bones["thigh.R"])[0])
            score = (pen[0][0] if pen else 0.0) + max(0.0, 60.0 - hitbox.hip_fold(rig)) * 0.002 + max(0.0, hipflex - 125.0) * 0.004
            if best is None or score < best[0]:
                best = (score, lean, P["drop"])
            if score < 0.004:
                break
        P["lean_max"], P["drop"] = best[1], best[2]
    elif P["mode"] == "deadlift" and P.get("lean_max") is None and P.get("drop_fixed") is None:
        import hitbox                                # conventional deadlift: sit as low as the torso clears the thighs
        P["drop"], P["lean_max"] = 0.2, 80.0
        _body(st, 0.5)
        X.calibrate_poles(rig, T)               # knee aim points first, or the scan sees the wrong legs
        best = None
        for d in (0.12, 0.14, 0.16, 0.18, 0.20, 0.22, 0.26):
            P["drop"], P["lean_max"] = d, None
            P["lean_max"] = _solve_lean(st)
            if P["lean_max"] > 76.0 and d != 0.26:      # hips high = torso almost flat: a stiff-leg look, not a deadlift
                continue
            _body(st, 1.0)
            X.settle(rig)
            bad = [p for p in hitbox.penetrations(rig, 0.003)
                   if {p[1].split(".")[0], p[2].split(".")[0]} & {"chest", "spine", "pelvis", "forearm", "upperarm"}
                   and {p[1].split(".")[0], p[2].split(".")[0]} & {"thigh", "shin"}]
            score = (max((p[0] for p in bad), default=0.0), -hitbox.hip_fold(rig))
            if best is None or score < best[0]:
                best = (score, d, P["lean_max"])
            if not bad:
                break
        P["drop"], P["lean_max"] = best[1], best[2]
    elif P["mode"] != "back" and P.get("lean_max") is None:
        P["lean_max"] = _solve_lean(st)
        import hitbox
        for _ in range(10):                          # the torso must clear the thighs at the bottom
            _body(st, 1.0)
            X.settle(rig)
            bad = [p for p in hitbox.penetrations(rig, 0.003)
                   if {p[1].split(".")[0], p[2].split(".")[0]} & {"chest", "spine", "pelvis"}
                   and {p[1].split(".")[0], p[2].split(".")[0]} & {"thigh", "shin"}]
            if not bad and hitbox.hip_fold(rig) >= 72.0:     # and the belly must not fold into the thighs
                break
            P["drop"] = max(0.0, P["drop"] * 0.75 - 0.01)      # hips higher, less knee bend
            P["lean_max"] = None
            P["lean_max"] = _solve_lean(st)
    _body(st, 0.5)
    X.calibrate_poles(rig, T)
    _body(st, 0.5)
    st["grips"] = {}
    for s in "LR":
        c, axis = st["grip"][s]
        st["grips"].update(X.fit_fingers(rig, s, c, axis, X.GRIP_R.get(kind, 0.0145), P["thumb"]))
    return st


def _target_z(st):
    P = st["P"]
    if P["bottom"] == "floor":
        r = {"barbell": 0.225, "ez_bar": 0.16, "dumbbell": 0.064, "kettlebell": 0.25}.get(st["kind"], 0.30)
        return r                                    # the plates / bell reach the floor
    knee = st["rig"].data.bones["shin.L"].head_local.z
    return knee * (st["P"].get("depth") or 0.86)         # how far down the load travels (fraction of knee height)


def _solve_lean(st):
    lo, hi = 20.0, 95.0
    for _ in range(18):
        mid = (lo + hi) / 2
        st["P"]["lean_max"] = mid
        _body(st, 1.0)
        if _load_z(st) > _target_z(st):
            lo = mid
        else:
            hi = mid
    return (lo + hi) / 2


def _load_z(st):
    return min(c.z for c, _a in st["grip"].values())


def _place_pelvis(st, a, back):
    rig, P = st["rig"], st["P"]
    pr = st["pelvis_rest"]
    m = Matrix.Rotation(math.radians(P["lean_max"] * a), 4, "X") @ pr.to_3x3().to_4x4()
    m.translation = pr.translation + V((0, back, -P["drop"] * a))
    rig.pose.bones["pelvis"].matrix = m
    X.update()


def _body(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    _place_pelvis(st, a, 0.0)
    X.pose.set_local(rig.pose.bones["neck"], ("X", -P["lean_max"] * 0.30 * a))   # neutral neck, eyes ahead-down
    X.update()
    st["grip"] = {}
    if P["mode"] == "back":                         # good morning: bar on the traps like the squat
        ch = rig.matrix_world @ rig.pose.bones["chest"].matrix
        neck = X.joint(rig, "neck")
        pt = neck - ch.to_3x3().col[2].normalized() * P["bar_back"] - ch.to_3x3().col[1].normalized() * P["bar_down"]
        if X.BODYWEIGHT:                            # no bar: hands rest behind the head, elbows out
            up, back = ch.to_3x3().col[1].normalized(), ch.to_3x3().col[2].normalized()
            for s, sx in (("L", 1), ("R", -1)):
                c = neck + up * 0.09 - back * 0.085 + V((sx * 0.085, 0, 0))
                st["grip"][s] = (c, V((0, 1, 0)))
                X.set_hand(T, s, X.hand_on_bar(rig, s, c, V((-sx * 0.3, 0, 0)) + back * 0.9 + up * 0.3, back * 0.3 + up, radius=0.02))
                T[f"elbow.{s}"].location = neck + V((sx * 0.55, 0, 0)) + up * 0.05      # elbows out to the sides, following the torso
            X.update()
            return
        for s, sx in (("L", 1), ("R", -1)):
            st["grip"][s] = (pt + V((sx * P["grip_half"], 0, 0)), V((1, 0, 0)))
        if st["loads"]:
            X.place_load(st["loads"][0], pt, (1, 0, 0))
        for s, sx in (("L", 1), ("R", -1)):
            c, _ax = st["grip"][s]
            X.set_hand(T, s, X.hand_on_bar(rig, s, c, (-sx, 0, 0), (0, -0.25, 1), radius=X.GRIP_R.get(st["kind"], 0.0145)))
        X.update()
        return
    # hanging load: shoulders over the mid-foot, load at arm's length under them
    sh = (X.joint(rig, "upperarm.L") + X.joint(rig, "upperarm.R")) / 2
    _place_pelvis(st, a, st["mid_y"] + 0.01 - sh.y)
    sh = {s: X.joint(rig, f"upperarm.{s}") for s in "LR"}
    r = X.GRIP_R.get(st["kind"], 0.0145)
    reach = st["arm"] * 0.985
    from mathutils.bvhtree import BVHTree
    tree = BVHTree.FromObject(X.body(), X.bpy.context.evaluated_depsgraph_get()) if st["kind"] else None
    depth, below = X.LOAD_DEPTH.get(st["kind"], (0.0, 0.0))
    single = len(st["loads"]) == 1 and st["kind"] in ("dumbbell", "kettlebell")
    SUMO_LINE = "sumo" in st["spec_id"] if "spec_id" in st else False
    sides = P["mode"] == "deadlift" and len(st["loads"]) == 2       # suitcase: weights at the sides
    for s, sx in (("L", 1), ("R", -1)):
        if sides:
            lo, hi = sh[s].z - reach - 0.25, sh[s].z
            for _ in range(16):
                z = (lo + hi) / 2
                c = V((sh[s].x + sx * 0.27, sh[s].y, z))     # beside the legs, clear of the thighs and knees
                hm = X.hand_on_bar(rig, s, c, (0, -1, 0), (0, 0, -1), radius=r, freeze=True)
                if (hm.translation - sh[s]).length > reach:
                    lo = z
                else:
                    hi = z
            st["grip"][s] = (c, V((0, 1, 0)))
            X.set_hand(T, s, hm)
            continue
        lo, hi = sh[s].z - reach - 0.25, sh[s].z
        for _ in range(16):                         # load z so the wrist is at arm's length
            z = (lo + hi) / 2
            y = st["mid_y"] - (0.14 if SUMO_LINE else 0.0)
            if tree is not None and not SUMO_LINE:  # the load slides down the front of the legs (sumo: the bar hangs between the knees over mid-foot)
                if SUMO_LINE:
                    xs = [i * 0.02 for i in range(-3, 4)]            # between the knees only
                elif st["kind"] in ("barbell", "ez_bar") or single:
                    xs = [i * 0.03 for i in range(-6, 7)]
                else:
                    xs = [sx * P["grip_half"] + i * 0.025 for i in range(-4, 5)]
                zs = [0.10 + 0.09 * i for i in range(11)] if SUMO_LINE else ((z, z - below) if below else (z,))
                for zz in zs:                       # sumo: the bar rises on one vertical line (a z-dependent y made the hands jump)
                    y = min(y, X.body_front_y(xs, zz, tree) - depth - 0.006)
                    if st["kind"] in ("barbell", "ez_bar"):          # the real skin (hips, thighs, belly), not just the capsules
                        for xx in (-0.12, -0.06, 0.0, 0.06, 0.12):
                            hit = tree.ray_cast(V((xx, -1.0, zz)), V((0, 1, 0)))
                            if hit[0] is not None:
                                y = min(y, hit[0].y - depth - 0.006)
            c = V((sx * P["grip_half"], y, z))
            fdir = (c - sh[s]).normalized() if single else V((0, 0, -1))    # the real forearm slope, not straight down
            hm = X.hand_on_bar(rig, s, c, (-sx, 0, 0), fdir, ext=P["wrist_ext"], radius=r, freeze=True)
            if (hm.translation - sh[s]).length > reach:
                lo = z
            else:
                hi = z
        hm = X.hand_on_bar(rig, s, c, (-sx, 0, 0), fdir, ext=P["wrist_ext"], radius=r)
        st["grip"][s] = (c, V((1, 0, 0)))
        X.set_hand(T, s, hm)
    cl, cr = st["grip"]["L"][0], st["grip"]["R"][0]
    if st["loads"]:
        if len(st["loads"]) == 1:
            X.place_load(st["loads"][0], (cl + cr) / 2, (1, 0, 0))
        else:
            X.place_load(st["loads"][0], cl, st["grip"]["L"][1])
            X.place_load(st["loads"][1], cr, st["grip"]["R"][1])
    X.update()


def pose(st, a):
    _body(st, a)
    X.apply_fingers(st["rig"], st["grips"])
    X.update()
