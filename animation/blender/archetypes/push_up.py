"""Push-up family: a rigid plank pivoting about the balls of the feet (toes tucked), hands planted
flat just outside the shoulders, fingers forward; elbows travel back ~45 deg while the chest lowers
to just above the floor. a = 0 arms extended, a = 1 bottom.

Spec params (defaults = Push-Up): tilt_top, tilt_bottom, ball_world, hand_out, hand_fwd, wrist_height,
elbow_pole, toe_tuck, neck.
"""
import math

from mathutils import Matrix, Vector

import build_character as bc
import exlib as X

V = Vector
BALL_REST = V((0.0, -0.06, 0.015))           # balls of the feet in the rest pose (pivot)
DEFAULTS = dict(tilt_top=22.0, tilt_bottom=6.5, ball_world=[0.0, 0.80, 0.0], hand_out=0.10, hand_fwd=0.02,
                wrist_height=0.045, elbow_pole=[0.45, 0.40, 0.75], toe_tuck=-55.0, neck=-8.0)
ECCENTRIC_UP = True          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, 0.05, 0.28], azimuth=-40, elevation=6, distance=3.4, lens=55)


def _p(spec):
    return {**DEFAULTS, **spec.get("params", {})}


def body_matrix(P, a):
    tilt = math.radians(P["tilt_top"] + (P["tilt_bottom"] - P["tilt_top"]) * a)
    return (Matrix.Translation(V(P["ball_world"])) @ Matrix.Rotation(-tilt, 4, "X")
            @ Matrix.Rotation(math.radians(90), 4, "X") @ Matrix.Translation(-BALL_REST))


def flat_hand(rig, side, wrist):
    """Hand bone world matrix: palm on the floor, fingers pointing forward (-Y)."""
    f = (lambda v: v) if side == "L" else bc.mirror
    rest = rig.data.bones[f"hand.{side}"].matrix_local.to_3x3()
    y_rest = rest.col[1].normalized()
    ki, kp = f(bc.FINGERS["index"][0]), f(bc.FINGERS["pinky"][0])
    across = (ki - kp).normalized()
    n_rest = across.cross(y_rest).normalized()
    if n_rest.x * (1 if side == "L" else -1) > 0:   # palm normal faces the midline at rest
        n_rest = -n_rest
    y_new, n_new = V((0, -1, 0)), V((0, 0, -1))
    F_rest = Matrix((y_rest, n_rest, y_rest.cross(n_rest))).transposed()
    F_new = Matrix((y_new, n_new, y_new.cross(n_new))).transposed()
    m = (F_new @ F_rest.transposed() @ rest).to_4x4()
    m.translation = wrist
    return m


def build(spec, rig):
    P = _p(spec)
    T = X.add_ik(rig, arms=True, legs=False)
    st = {"rig": rig, "T": T, "P": P}
    rig.matrix_world = body_matrix(P, 0.0)
    X.update()
    # hands: under and just outside the shoulders (measured at mid-rep), wrist ~4 cm off the floor
    rig.matrix_world = body_matrix(P, 0.5)
    X.update()
    st["hands"] = {}
    e = P["elbow_pole"]
    for s, sx in (("L", 1), ("R", -1)):
        sh = X.joint(rig, f"upperarm.{s}")
        wrist = V((sh.x + sx * P["hand_out"], sh.y + P["hand_fwd"], P["wrist_height"]))
        st["hands"][s] = flat_hand(rig, s, wrist)
        T[f"elbow.{s}"].location = V((sh.x + sx * e[0], sh.y + e[1], e[2]))   # elbows back ~45 deg
    pose(st, 0.5)
    X.calibrate_poles(rig, T)
    return st


def pose(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    rig.matrix_world = body_matrix(P, a)
    for pb in rig.pose.bones:
        pb.rotation_quaternion = (1, 0, 0, 0)
    for s in "LR":
        X.pose.set_local(rig.pose.bones[f"toe.{s}"], ("X", P["toe_tuck"]))   # toes tucked on the floor
        X.set_hand(T, s, st["hands"][s])
        for f in ("index", "middle", "ring", "pinky"):                        # relaxed flat fingers
            X.pose.set_local(rig.pose.bones[f"{f}1.{s}"], ("X", -6 * (1 if s == "L" else -1)))
    X.pose.set_local(rig.pose.bones["neck"], ("X", P["neck"]))                # head in line
    X.update()
