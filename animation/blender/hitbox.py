"""Body hitbox: no body part may pass through another.

Every bone gets a capsule (its head -> tail segment plus a radius) sized from the real mesh: the
radius is the 85th percentile of the distance from the bone axis to the vertices that bone owns
(weight >= 0.6), measured once per character and cached in assets/character/hitbox_<character>.json.
penetrations(rig) measures every pair of non-neighbouring bones each frame (flesh may compress
15%), relax_arms(rig) moves the elbow aim points away from whatever an arm presses into.
"""
import json
import math
import os

import bpy
import numpy as np
from mathutils import Vector

A = "/home/matrix/StudioProjects/RepIo/animation"
V = Vector
BONES = ["head", "neck", "chest", "spine", "pelvis"] + [f"{b}.{s}" for s in "LR" for b in
                                                        ("upperarm", "forearm", "hand", "thigh", "shin", "foot")]
PARENT = {"neck": "chest", "head": "neck", "chest": "spine", "spine": "pelvis"}
for _s in "LR":
    PARENT.update({f"upperarm.{_s}": "chest", f"forearm.{_s}": f"upperarm.{_s}", f"hand.{_s}": f"forearm.{_s}",
                   f"thigh.{_s}": "pelvis", f"shin.{_s}": f"thigh.{_s}", f"foot.{_s}": f"shin.{_s}"})
COMPRESS = 0.85            # soft tissue gives a little before it counts as a collision
CHECK = ("arm", "leg", "torso")


def _hops(a, b):
    """Skeleton distance between two bones (number of joints between them)."""
    def chain(n):
        out = [n]
        while out[-1] in PARENT:
            out.append(PARENT[out[-1]])
        return out
    ca, cb = chain(a), chain(b)
    best = 99
    for i, x in enumerate(ca):
        if x in cb:
            best = min(best, i + cb.index(x))
    return best


def _kind(n):
    base = n.split(".")[0]
    return "arm" if base in ("upperarm", "forearm", "hand") else "leg" if base in ("thigh", "shin", "foot") else "torso"


def _pairs():
    out = []
    for i, a in enumerate(BONES):
        for b in BONES[i + 1:]:
            if _hops(a, b) <= 2:
                continue                       # neighbours overlap by design (shoulder, hip, knee, elbow...)
            ka, kb = _kind(a), _kind(b)
            if ka == kb == "torso":
                continue
            if "hand" in a and "hand" in b:
                continue
            if "foot" in a and "foot" in b:
                continue                       # feet together may touch
            if "chest" in (a, b) and ("hand" in a + b or "forearm" in a + b):
                continue                       # the chest capsule spans the shoulders: hands behind the head are fine
            out.append((a, b))
    return out


PAIRS = _pairs()
_RADII = {}


def radii(rig):
    key = rig.name
    if key in _RADII:
        return _RADII[key]
    body = bpy.data.objects["Mannequin"]
    ch = "female" if "female" in bpy.data.filepath else "male"
    path = f"{A}/assets/character/hitbox_{ch}.json"
    if os.path.exists(path):
        _RADII[key] = json.load(open(path))
        return _RADII[key]
    me = body.data
    n = len(me.vertices)
    co = np.empty(n * 3, np.float32)
    me.vertices.foreach_get("co", co)
    co = co.reshape(n, 3)
    names = {g.index: g.name for g in body.vertex_groups}
    own = {b: [] for b in BONES}
    for v in me.vertices:
        for g in v.groups:
            nm = names.get(g.group)
            if nm in own and g.weight >= 0.6:
                own[nm].append(v.index)
    out = {}
    for b in BONES:
        bone = rig.data.bones[b]
        a, c = np.array(bone.head_local), np.array(bone.tail_local)
        idx = own[b]
        if len(idx) < 20:
            out[b] = 0.05
            continue
        d = c - a
        t = np.clip(((co[idx] - a) @ d) / (d @ d), 0, 1)
        dist = np.linalg.norm(co[idx] - (a + t[:, None] * d), axis=1)
        out[b] = float(np.percentile(dist, 85))
    json.dump(out, open(path, "w"), indent=1)
    _RADII[key] = out
    return out


def _seg(rig, b):
    pb = rig.pose.bones[b]
    return rig.matrix_world @ pb.head, rig.matrix_world @ pb.tail


def _closest(p0, p1, q0, q1):
    """Closest points between segments p0p1 and q0q1."""
    d1, d2, r = p1 - p0, q1 - q0, p0 - q0
    a, e, f = d1.dot(d1), d2.dot(d2), d2.dot(r)
    if a < 1e-12 and e < 1e-12:
        return p0, q0
    if a < 1e-12:
        s, t = 0.0, max(0.0, min(1.0, f / e))
    else:
        c = d1.dot(r)
        if e < 1e-12:
            t, s = 0.0, max(0.0, min(1.0, -c / a))
        else:
            b = d1.dot(d2)
            den = a * e - b * b
            s = max(0.0, min(1.0, (b * f - c * e) / den)) if den > 1e-12 else 0.0
            t = (b * s + f) / e
            if t < 0.0:
                t, s = 0.0, max(0.0, min(1.0, -c / a))
            elif t > 1.0:
                t, s = 1.0, max(0.0, min(1.0, (b - c) / a))
    return p0 + d1 * s, q0 + d2 * t


def penetrations(rig, limit=0.0):
    """[(depth_m, bone_a, bone_b, point_a, point_b)] for every colliding pair, deepest first."""
    R = radii(rig)
    seg = {b: _seg(rig, b) for b in BONES}
    out = []
    for a, b in PAIRS:
        pa, pb_ = _closest(*seg[a], *seg[b])
        soft = COMPRESS * (0.65 if "head" in (a, b) else 0.8 if {_kind(a), _kind(b)} == {"arm", "leg"} else 1.0)
        # skin against the head and arms hanging beside the thighs may touch and compress
        depth = soft * (R[a] + R[b]) - (pa - pb_).length
        if depth > limit:
            out.append((depth, a, b, pa, pb_))
    out.sort(key=lambda x: -x[0])
    return out


def worst(rig):
    """(mm, 'bone vs bone') of the deepest collision, for the QA."""
    p = penetrations(rig)
    return (p[0][0] * 1000, f"{p[0][1]} vs {p[0][2]}") if p else (0.0, "")


_BASE, _LAST = {}, {}


def relax_arms(rig, iterations=6):
    """Elbows give way: whenever an arm segment presses into a leg or the trunk, move that arm's
    elbow aim point away from it (the hands stay on their targets), until the arm is clear."""
    for side in "LR":                                  # forget last frame's push (decay toward the archetype's own aim point)
        pole = bpy.data.objects.get(f"P_elbow.{side}")
        if pole is None:
            continue
        last = _LAST.get(side)
        if last is None or (pole.location - last).length > 1e-6:
            _BASE[side] = pole.location.copy()          # the archetype set it: that is the new base
        else:
            pole.location = _BASE[side] + (pole.location - _BASE[side]) * 0.7
        _LAST[side] = pole.location.copy()
    for _ in range(iterations):
        moved = False
        for depth, a, b, pa, pb_ in penetrations(rig):
            for arm, other, pt_arm, pt_other in ((a, b, pa, pb_), (b, a, pb_, pa)):
                if _kind(arm) != "arm" or arm.startswith("hand"):
                    continue
                side = arm.split(".")[1]
                pole = bpy.data.objects.get(f"P_elbow.{side}")
                if pole is None:
                    continue
                away = pt_arm - pt_other
                if away.length < 1e-6:
                    away = V((1 if side == "L" else -1, 0, 0))
                new = pole.location + away.normalized() * (depth * 3.0 + 0.01)
                if (new - _BASE[side]).length < 0.45:     # never fling the elbow absurdly far
                    pole.location = new
                    _LAST[side] = pole.location.copy()
                moved = True
        if not moved:
            break
        bpy.context.view_layer.update()


def hip_fold(rig):
    """Smallest angle (degrees) between trunk and thigh at the hip over both sides. 180 = standing
    straight; a soft belly meets the thighs below ~85 deg, so smaller means the stomach is inside the legs."""
    mw = rig.matrix_world
    pb = rig.pose.bones
    neck = mw @ pb["chest"].tail
    best = 180.0
    for s in "LR":
        hip = mw @ pb[f"thigh.{s}"].head
        knee = mw @ pb[f"thigh.{s}"].tail
        u, v = (neck - hip).normalized(), (knee - hip).normalized()
        best = min(best, math.degrees(u.angle(v)))
    return best
