"""Glute bridge (shoulders on the floor) and hip thrust (upper back on a bench edge), bodyweight,
barbell across the hips, dumbbell / kettlebell held on the hips, single leg.
a = 0 hips down, a = 1 hips up (straight line knees - hips - shoulders, shins vertical).

Physics: feet flat, shoulder blades stay on their support (floor / bench edge) and act as the
pivot; the hips drive straight up until the torso lines up with the thighs; chin tucked, ribs
down; a bar or weight rides in the hip crease.
Spec params: bench, hip_low, foot_dist, width.
"""
import math

from mathutils import Matrix, Vector

import exlib as X

V = Vector
DEFAULTS = dict(bench=None, hip_low=None, foot_dist=0.40, width=0.12, thumb="wrapped")
ECCENTRIC_UP = False          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, -0.40, 0.35], azimuth=-80, elevation=12, distance=3.6, lens=55)
BENCH_TOP = 0.47


def _p(spec):
    P = {**DEFAULTS, **spec.get("params", {})}
    if P["bench"] is None:
        P["bench"] = "flat_bench" in spec["equipment"] or "hip-thrust" in spec["id"] and "kneeling" not in spec["id"]
    P["single"] = "single-leg" in spec["id"]
    return P


FREE_PITCH = -56.0
FREE_YAW = 28.0


def build(spec, rig):
    P = _p(spec)
    kind = X.load_kind(spec)
    bar = kind in ("barbell", "ez_bar")
    # supine: head toward +Y, front up; the upper back rests at the support line y = 0
    rig.rotation_euler = (math.radians(-90), 0, 0)
    sup_z = (BENCH_TOP if P["bench"] else 0.0)
    st = {"rig": rig, "P": P, "kind": kind, "bar": bar, "sup_z": sup_z,
          "loads": X.spawn_load(kind, 1) if kind else []}
    if P["bench"]:
        b = X.library_object("flat_bench")
        b.rotation_euler = (0, 0, math.radians(90))           # bench across, its edge under the shoulder blades
        b.location = (0, 0.15 + 0.15, 0)
    X.update()
    # place the rig so the shoulder blades sit on the support at the start
    rest = rig.data.bones
    st["L_t"] = (rest["upperarm.L"].head_local.z + rest["upperarm.R"].head_local.z) / 2 - rest["thigh.L"].head_local.z
    st["back"] = 0.11                                          # body thickness behind the joints (back)
    T = st["T"] = X.add_ik(rig, arms=bool(kind), legs=True)
    st["kind_arms"] = bool(kind)
    st["hip_y"] = -st["L_t"] * (0.75 if P["bench"] else 0.97)
    for s, sx in (("L", 1), ("R", -1)):
        T[f"knee.{s}"].location = V((sx * 0.18, st["hip_y"] - 0.30, 1.2))
    if kind:
        for s, sx in (("L", 1), ("R", -1)):
            T[f"elbow.{s}"].location = V((sx * 0.55, 0.0, 0.6))
    _body(st, 0.5)
    X.calibrate_poles(rig, T)
    _body(st, 0.5)
    st["grips"] = {}
    for s in st.get("grip", {}):
        c, axis = st["grip"][s]
        st["grips"].update(X.fit_fingers(rig, s, c, axis, X.GRIP_R.get(kind, 0.0145), P["thumb"]))
    return st


def _body(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    rest = rig.data.bones
    hip_rest = (rest["thigh.L"].head_local + rest["thigh.R"].head_local) / 2
    sh_rest = (rest["upperarm.L"].head_local + rest["upperarm.R"].head_local) / 2
    S = V((0.0, 0.0, st["sup_z"] + st["back"]))             # shoulder joint line on the support
    knee_z = 0.50
    top = S.z + (knee_z - S.z) * 0.15                       # hips in line with knees and shoulders
    low = (0.16 if not P["bench"] else 0.24)
    hz = low + (top + (0.0 if P["bench"] else 0.0) - low) * X.ease(a)
    if not P["bench"]:
        hz = 0.12 + 0.20 * X.ease(a)                    # top: knees - hips - shoulders in a line
    H = V((0.0, st["hip_y"], hz))

    def place(ang):
        """Torso tilted `ang` rad above horizontal from the hips; the upper back (chest) bends back
        by the same amount so it lies flat on its support; head in line (chin slightly tucked)."""
        for n in ("spine", "chest", "neck"):
            rig.pose.bones[n].rotation_quaternion = (1, 0, 0, 0)
        rig.rotation_euler = Matrix.Rotation(-math.pi / 2 + ang, 4, "X").to_euler()
        rig.location = V((0, 0, 0))
        X.update()
        rig.location = H - (rig.matrix_world @ hip_rest)
        X.update()
        # torso stays straight (the thoracic spine barely extends); the neck flexes (chin tucked)
        # so the head rests on the floor / stays neutral on the bench
        X.pose.set_local(rig.pose.bones["neck"], ("X", min(40.0, max(0.0, -math.degrees(ang))) + 4.0))
        X.update()
        sh = (X.joint(rig, "upperarm.L") + X.joint(rig, "upperarm.R")) / 2
        return sh.z

    lo, hi = math.radians(-65), math.radians(70)            # tilt so the shoulders rest on the support
    for _ in range(18):
        mid = (lo + hi) / 2
        if place(mid) > S.z:
            hi = mid
        else:
            lo = mid
    place((lo + hi) / 2)
    if not st["kind"]:                                      # arms lie on the floor beside the body
        for s, sx in (("L", 1), ("R", -1)):
            w = V((sx * 0.35, -1.0, -0.10))                # world: toward the feet, flat on the floor
            X.pose.aim(rig, f"upperarm.{s}", rig.matrix_world.inverted().to_3x3() @ w)
            X.pose.set_local(rig.pose.bones[f"forearm.{s}"], ("X", -5))
    # feet flat on the floor, shins vertical at the top
    for s, sx in (("L", 1), ("R", -1)):
        rf = rest[f"foot.{s}"].matrix_local.to_3x3().to_4x4()
        rf.translation = V((sx * P["width"], st["hip_y"] - P["foot_dist"], rest[f"foot.{s}"].head_local.z))
        if P["single"] and s == "R":                        # free leg straight, in line with the thigh
            rf.translation = V((sx * P["width"], st["hip_y"] - 0.85, hz + 0.05))
            rf = Matrix.Translation(rf.translation) @ Matrix.Rotation(math.radians(FREE_YAW + 2.5 * max(0.0, a - 0.5)), 4, "Z") @ Matrix.Rotation(math.radians(FREE_PITCH), 4, "X") @ rf.to_3x3().to_4x4()
        T[f"foot.{s}"].matrix_world = rf
    X.update()
    st["grip"] = {}
    if st["kind"]:
        hip_w = rig.matrix_world @ hip_rest
        front = (rig.matrix_world.to_3x3() @ V((0, -1, 0))).normalized()
        c = hip_w + front * (0.12 if st["bar"] else 0.23) + V((0, -0.05, 0))   # bar in the hip crease, weight on top of the hips
        r = X.GRIP_R.get(st["kind"], 0.0145)
        for s, sx in (("L", 1), ("R", -1)):
            g = c + V((sx * (0.31 if st["bar"] else 0.07), 0, 0))   # hands outside the thighs
            st["grip"][s] = (g, V((1, 0, 0)))
            fd = (g - X.joint(rig, f"upperarm.{s}")).normalized()     # forearm roughly shoulder -> bar
            X.set_hand(T, s, X.hand_on_bar(rig, s, g, (-sx, 0, 0), fd, radius=r))
        up = (0, 0, 1) if st["kind"] != "kettlebell" else (0, 0.3, 1)
        X.place_load(st["loads"][0], c, (1, 0, 0), up)
    X.update()


def pose(st, a):
    _body(st, a)
    if st.get("grips"):
        X.apply_fingers(st["rig"], st["grips"])
    X.update()
