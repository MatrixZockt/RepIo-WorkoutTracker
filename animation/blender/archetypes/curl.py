"""Curl family: elbows pinned at the sides, forearms flex ~130 deg with the palms supinated, a small
forward elbow drift and wrist curl at the top. Full (asymmetric) loop: the weight comes up faster
than it is lowered, with a short squeeze at the top. a = 0 arms down, a = 1 top.

The handle lies across the palm with a closed (wrapped) thumb; this family keeps its own finger fit; every phalanx
closes until it touches the handle. Spec params (defaults = Standing Dumbbell Curl): twist,
close_spread, handle_radius.
"""
import math

import bpy
from mathutils import Matrix

import build_character as bc
import equipment
import exlib as X
import pose as P_

DEFAULTS = dict(arm_out=0.27, thumb="wrapped", twist=-80.0, close_spread=0.75, handle_radius=0.0155)
CAMERA = dict(target=[0, -0.02, 0.98], azimuth=-28, elevation=9, distance=3.75, lens=60)
FINGER_HALF = X.FINGER_HALF


def _p(spec):
    return {**DEFAULTS, **spec.get("params", {})}


def _ease(t):
    return t * t * (3 - 2 * t)


def phase(t):
    """Loop phase 0..1 -> curl amount. Up 0..0.42, squeeze to 0.50, lower (slower) to 0.95, settle."""
    if t < 0.42:
        return _ease(t / 0.42)
    if t < 0.50:
        return 1.0
    if t < 0.95:
        return 1.0 - _ease((t - 0.50) / 0.45)
    return 0.0


def grip_matrix(side, R):
    """Dumbbell placement in armature rest space: handle across the palm, inside the curled fingers."""
    f = (lambda v: v) if side == "L" else bc.mirror
    ki, kp = f(bc.FINGERS["index"][0]), f(bc.FINGERS["pinky"][0])
    wrist = f(bc.J["wrist"])
    axis = (ki - kp).normalized()
    mid = (ki + kp) / 2
    down = (mid - wrist).normalized()
    palm = axis.cross(down).normalized()
    if palm.x * (1 if side == "L" else -1) > 0:
        palm = -palm
    centre = mid + palm * (R + 0.013 * bc.HAND_SCALE) + down * 0.016 * bc.HAND_SCALE
    y = down.cross(axis).normalized()
    m = Matrix((axis, y, axis.cross(y))).transposed().to_4x4()
    m.translation = centre
    return m


def _axis_dist(p, c, axis):
    d = p - c
    return (d - axis * d.dot(axis)).length


def _fit_grip(rig, side, db, P, grips):
    c = db.matrix_world.translation.copy()
    axis = db.matrix_world.to_3x3().col[0].normalized()
    sign = P_.FINGER_SIGN * (1 if side == "L" else -1)
    bpy.context.view_layer.update()
    mid = rig.pose.bones[f"middle1.{side}"]
    mdir = (mid.tail - mid.head).normalized()
    spread = {}
    for f in ("index", "ring", "pinky"):
        pb = rig.pose.bones[f"{f}1.{side}"]
        ang = math.degrees((pb.tail - pb.head).normalized().angle(mdir)) * P["close_spread"]
        best = (1e9, 0.0)
        for sgn in (1, -1):
            P_.set_local(pb, ("Z", sgn * ang))
            best = min(best, (math.degrees((pb.tail - pb.head).normalized().angle(mdir)), sgn * ang))
        spread[f] = best[1]
        P_.set_local(pb, ("Z", best[1]))
    for f in ("index", "middle", "ring", "pinky"):
        for j in (1, 2, 3):
            pb = rig.pose.bones[f"{f}{j}.{side}"]
            pre = [("Z", spread[f])] if j == 1 and f in spread else []
            target = P["handle_radius"] + FINGER_HALF[j]
            best, best_err = 0.0, 1e9
            for a in range(0, 101, 2):
                P_.set_local(pb, *pre, ("X", sign * a))
                dist = _axis_dist(rig.matrix_world @ pb.tail, c, axis)
                if abs(dist - target) < best_err:
                    best, best_err = a, abs(dist - target)
                if dist <= target:
                    best = a
                    break
            P_.set_local(pb, *pre, ("X", sign * best))
            grips[pb.name] = pre + [("X", sign * best)]
    grips.update(X.fit_thumb(rig, side, c, axis, P["handle_radius"], P["thumb"]))


def build(spec, rig):
    P = _p(spec)
    grips = {}
    implement = spec["equipment"][0]
    for side in ("L", "R"):
        db = equipment.dumbbell(f"Dumbbell.{side}") if implement == "dumbbell" else X.library_object(implement)
        db.parent = rig
        db.parent_type = "BONE"
        db.parent_bone = f"hand.{side}"
        bpy.context.view_layer.update()
        db.matrix_world = rig.matrix_world @ X._dumbbell_grip_matrix(side, True, P["handle_radius"])   # handle across the palm
        if implement != "dumbbell":
            break                                     # one two-handed implement
    body = X.body()
    for m in body.modifiers:
        m.show_viewport = False                       # armature-only evaluation while fitting
    for side in ("L", "R"):
        _fit_grip(rig, side, bpy.data.objects[f"Dumbbell.{side}"], P, grips)
    for m in body.modifiers:
        m.show_viewport = True
    return {"rig": rig, "P": P, "grips": grips}


def pose(st, a):
    rig, P = st["rig"], st["P"]
    P_.reset(rig)
    P_.set_local(rig.pose.bones["spine"], ("X", 2.0 * a))           # tiny lean back as the weight comes up
    P_.set_local(rig.pose.bones["neck"], ("X", -1.5 * a))
    for side, s in (("L", 1), ("R", -1)):
        fwd = 0.02 + 0.17 * a                                       # elbows drift ~10 deg forward at the top
        # arms a little out at the bottom so the plates clear the thighs (they can't pass through)
        P_.aim(rig, f"upperarm.{side}", (s * (P["arm_out"] - (P["arm_out"] - 0.07) * a), -fwd, -1))
        P_.set_local(rig.pose.bones[f"forearm.{side}"], ("X", -(10 + 120 * a)), ("Y", P["twist"] * s))
        P_.set_local(rig.pose.bones[f"hand.{side}"], ("X", -8 * a), ("Z", 4 * s))
        for name, ang in st["grips"].items():
            if name.endswith(side):
                P_.set_local(rig.pose.bones[name], *ang)
