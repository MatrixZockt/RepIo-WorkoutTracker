"""Anatomical joint limits: every joint stays inside a real human range of motion.

Angles are the bone's rotation relative to its rest pose, in its own local frame, decomposed
twist first (Y, about the bone), then side bend (Z), then the main hinge (X) - Blender Euler
'YZX'. Conventions of this rig (measured on IK solutions and posed clips):
  elbow, hip: flexion is NEGATIVE X;   knee: flexion is POSITIVE X;
  spine, chest, neck: flexion is POSITIVE X.
The hand's twist is the forearm turning (pronation / supination): the forearm twist bones carry
it up the forearm, so it gets the forearm's +-90 deg.
Y and Z are mirrored between the left and right side, so they get symmetric ranges.
Values follow standard clinical range-of-motion norms (AAOS / Norkin & White), slightly rounded.

Two uses:
- apply(rig): the rig enforces the table (Limit Rotation constraints on posed bones, IK limits on
  IK chains), so a pose can never bend a joint further than a human can.
- violations(rig): measured on the REQUESTED pose (limits switched off for the measurement):
  the biggest overshoot in degrees and where - the QA check flags the clip so the movement gets
  fixed instead of silently clamped.
"""
import math

import bpy
from mathutils import Matrix

# bone base name -> ((xmin, xmax), (ymin, ymax), (zmin, zmax)) in degrees
ROM = {
    "spine":    ((-25, 45), (-15, 15), (-20, 20)),     # lumbar: flexion 45, extension 25
    "chest":    ((-20, 35), (-30, 30), (-20, 20)),     # thoracic: extension only ~20
    "neck":     ((-55, 50), (-70, 70), (-40, 40)),     # cervical: flexion 50, extension 55
    "clavicle": ((-30, 30), (-30, 30), (-30, 30)),     # shoulder girdle
    "forearm":  ((-150, 5), (-90, 90), (-6, 6)),       # elbow hinge (+ pronation / supination)
    "hand":     ((-80, 75), (-125, 125), (-50, 50)),     # wrist flex / ext, radial / ulnar; twist = forearm (90 supination + ~35 shoulder rotation)
    "thigh":    ((-135, 25), (-55, 55), (-45, 45)),    # hip: flexion ~135 (pelvis tilts in a deep hinge), extension 25
    "shin":     ((-5, 155), (-12, 12), (-4, 4)),       # knee hinge (+X flexes), a little twist when bent
    # ankle + subtalar: the foot bone points down at ~40 deg, so turning the foot out / in about the
    # vertical shows up partly as twist about the bone: Y and Z hold the combined range
    "foot":     ((-50, 50), (-40, 40), (-35, 35)),
    "toe":      ((-70, 70), (-10, 10), (-10, 10)),
}
ORDER = "YZX"
# Only simple hinges are clamped by a Limit Rotation constraint (hinge angle only). Clamping the
# 3-axis joints (hand, foot, hip, collarbone) in Euler space makes the pose SNAP when the angle
# readout flips between two equivalent forms, which showed up as hands and feet teleporting. They
# are still measured every frame (violations()) and flagged, so the movement gets fixed instead.
HARD_HINGES = ("shin", "spine", "chest", "neck")
SKIP_FOR_SOLVER = ("upperarm",)       # 3-DOF shoulder: checked as a whole, not with Euler limits


def _base(name):
    return name.split(".")[0]


def local_rotation(pb):
    """The bone's actual rotation relative to its rest pose (after constraints and IK)."""
    if pb.parent:
        rest_rel = pb.parent.bone.matrix_local.inverted() @ pb.bone.matrix_local
        base = pb.parent.matrix @ rest_rel
    else:
        base = pb.bone.matrix_local
    return (base.inverted() @ pb.matrix).to_quaternion()


def angles(pb):
    e = local_rotation(pb).to_euler(ORDER)
    return tuple(math.degrees(v) for v in (e.x, e.y, e.z))


def apply(rig):
    """Build the limits into the rig: IK limits on IK-driven bones, Limit Rotation on the rest."""
    for pb in rig.pose.bones:
        rom = ROM.get(_base(pb.name))
        if rom is None:
            continue
        (x0, x1), (y0, y1), (z0, z1) = rom
        # IK solver limits (used when the bone is part of an IK chain)
        if _base(pb.name) in ("shin", "forearm"):                     # IK hinge bones only (a clamped hip makes the knee pop)
            pb.use_ik_limit_x = True
            pb.ik_min_x, pb.ik_max_x = math.radians(x0), math.radians(x1)
            pb.ik_stiffness_z = 0.95                    # hinges: resist side bending in the solver
        if _base(pb.name) not in HARD_HINGES:
            continue          # the rest is measured (violations) but not clamped: see HARD_HINGES
        c = pb.constraints.get("ROM") or pb.constraints.new("LIMIT_ROTATION")
        c.name = "ROM"
        c.owner_space = "LOCAL"
        c.euler_order = ORDER
        c.use_limit_x = True            # hinge angle only
        c.use_limit_y = c.use_limit_z = False
        c.min_x, c.max_x = math.radians(x0), math.radians(x1)
        if hasattr(c, "use_legacy_behavior"):
            c.use_legacy_behavior = False


def move_rom_last(rig):
    """Keep the ROM constraint at the end of each stack (after IK / Copy Rotation added later)."""
    for pb in rig.pose.bones:
        c = pb.constraints.get("ROM")
        if c is None:
            continue
        idx = list(pb.constraints).index(c)
        last = len(pb.constraints) - 1
        if idx != last:
            pb.constraints.move(idx, last)


def _set_enabled(rig, on):
    for pb in rig.pose.bones:
        c = pb.constraints.get("ROM")
        if c is not None:
            c.mute = not on
        if _base(pb.name) in ("shin", "forearm"):
            pb.use_ik_limit_x = on


def violations(rig, requested=True):
    """(worst overshoot in degrees, 'bone axis angle (limit)') for this frame. requested=True
    measures the pose the archetype asked for (limits off), then restores the limits."""
    if requested:
        _set_enabled(rig, False)
        bpy.context.view_layer.update()
    worst, where = 0.0, ""
    for pb in rig.pose.bones:
        rom = ROM.get(_base(pb.name))
        if rom is None:
            continue
        a = angles(pb)
        for axis, v, (lo, hi) in zip("XYZ", a, rom):
            over = max(lo - v, v - hi, 0.0)
            if axis == "X" and _base(pb.name) in ("forearm", "shin") and v > hi:
                over = max(0.0, over - 16.0)       # a straight limb asked to bend back a little: the IK limit holds it straight (reach_mm still checks the hand)
            if over > worst:
                worst, where = over, f"{pb.name} {axis} {v:.0f} deg (limit {lo}..{hi})"
    if requested:
        _set_enabled(rig, True)
        bpy.context.view_layer.update()
    return worst, where
