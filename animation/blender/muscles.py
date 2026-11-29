"""Anatomical muscle atlas: every muscle drawn at its real position, size and outline.

Muscles are drawn the way anatomy charts draw them, as outlines on the body, measured on this
mannequin (orthographic front/back/side views with a 5 cm grid, renders/anatomy/):

- Torso muscles are outlines in the front, back or side view (x/z or y/z, metres, left side;
  the right side is mirrored). A vertex belongs to the muscle when its rest position falls inside
  the outline AND its skin faces that view (so the front outline never lights the back).
- Limb muscles are outlines on the limb's unrolled surface: t = position along the bone
  (0 = proximal joint, 1 = distal joint; negative t reaches above the joint, e.g. the deltoid
  over the shoulder) and theta = angle around the bone (0 = front, +90 = outer side,
  180 = back, -90 = inner side). Only vertices bound to that limb's bones count.

Masks are diffused over the surface and re-sharpened so every outline is one clean shape, then
stored as point attributes m_<group>; an exercise picks its groups into `hl` for the shader.
"""
import math

import numpy as np

import landmarks

# rest-pose joints (left side), from build_character.J
S, E, W = np.array((0.172, 0.006, 1.352)), np.array((0.2941, 0.0, 1.0905)), np.array((0.3758, -0.0635, 0.8816))
H, K, A = np.array((0.093, -0.005, 0.885)), np.array((0.1389, 0.0173, 0.4478)), np.array((0.170, 0.038, 0.078))

ARM_BONES = ("clavicle", "upperarm", "forearm", "hand", "thumb", "index", "middle", "ring", "pinky")
LEG_BONES = ("thigh", "shin", "foot", "toe")

# ---- torso outlines: (view, polygon[(u, z)], facing vector for the left side) -------------------
# front and back view: u = x;  side view: u = y (front is negative)
TORSO = {
    "pectorals": [("front", [(0.0, 1.405), (0.06, 1.41), (0.12, 1.395), (0.155, 1.37), (0.172, 1.31),
                             (0.185, 1.25), (0.175, 1.195), (0.13, 1.172), (0.08, 1.168), (0.03, 1.178),
                             (0.0, 1.19)], (0.15, -1, 0.15))],
    "abs": [("front", [(0.0, 1.205), (0.045, 1.21), (0.078, 1.19), (0.088, 1.12), (0.086, 1.04),
                       (0.077, 0.97), (0.056, 0.928), (0.02, 0.905), (0.0, 0.9)], (0, -1, 0))],
    "obliques": [("front", [(0.086, 1.185), (0.132, 1.195), (0.158, 1.13), (0.158, 1.05), (0.145, 0.99),
                            (0.122, 0.952), (0.094, 0.968), (0.09, 1.06)], (0.75, -0.65, 0))],
    "upper_traps": [("back", [(0.0, 1.52), (0.035, 1.50), (0.07, 1.455), (0.13, 1.425), (0.185, 1.405),
                              (0.175, 1.38), (0.11, 1.365), (0.06, 1.32), (0.035, 1.26), (0.0, 1.22)],
                     (0.1, 1, 0.7))],
    # V-shaped wing: top edge rises from mid-back (T7) to the armpit, outer edge curves down to
    # the iliac crest, medial edge follows the spine; it wraps round the flank (side outline)
    "lats": [("back", [(0.035, 1.22), (0.08, 1.235), (0.13, 1.258), (0.175, 1.285), (0.195, 1.25),
                       (0.19, 1.18), (0.175, 1.11), (0.158, 1.04), (0.14, 0.995), (0.10, 0.99), (0.06, 1.01),
                       (0.04, 1.07), (0.035, 1.15)], (0.6, 1, 0)),
             ("side", [(0.095, 1.27), (0.04, 1.265), (0.0, 1.18), (-0.01, 1.10), (0.01, 1.03), (0.05, 1.02),
                       (0.09, 1.10), (0.10, 1.20)], (1, 0.4, 0))],
    "spinal_erectors": [("back", [(0.008, 1.32), (0.044, 1.30), (0.062, 1.12), (0.062, 0.98), (0.045, 0.92),
                                  (0.008, 0.915)], (0, 1, 0))],
    "glutes": [("back", [(0.004, 0.975), (0.06, 0.995), (0.12, 0.985), (0.165, 0.915), (0.175, 0.82),
                         (0.155, 0.72), (0.10, 0.678), (0.04, 0.685), (0.004, 0.74)], (0.2, 1, 0))],
    "hip_abductors": [("side", [(0.085, 0.995), (0.0, 1.005), (-0.07, 0.975), (-0.065, 0.88), (-0.025, 0.82),
                                (0.04, 0.835), (0.09, 0.915)], (1, 0, 0))],
}

# ---- limb outlines: (segment, bones, polygon[(t, theta_deg)]) ------------------------------------
LIMB = {
    "front_delts": [("arm", ("upperarm", "clavicle"),
                     [(-0.17, -22), (-0.17, 42), (0.10, 66), (0.46, 86), (0.40, 56), (0.16, 4), (-0.02, -28)])],
    "lateral_delts": [("arm", ("upperarm", "clavicle"),
                       [(-0.19, 40), (-0.19, 142), (0.10, 120), (0.47, 96), (0.47, 80), (0.10, 62)])],
    "rear_delts": [("arm", ("upperarm", "clavicle"),
                    [(-0.17, 140), (-0.17, 208), (0.02, 218), (0.40, 112), (0.46, 100), (0.10, 122)])],
    # fusiform: two heads emerge under the deltoid, full belly mid-arm, tapers into the tendon
    "biceps": [("arm", ("upperarm",),
                [(0.20, -28), (0.32, -55), (0.50, -66), (0.68, -62), (0.84, -46), (0.95, -24), (0.97, -12),
                 (0.95, -2), (0.84, 18), (0.68, 34), (0.50, 38), (0.32, 30), (0.20, 6)])],
    "triceps": [("arm", ("upperarm",),
                 [(0.14, 108), (0.35, 94), (0.70, 100), (0.93, 145), (0.93, 215), (0.70, 256), (0.35, 262),
                  (0.14, 244)])],
    "forearms": [("forearm", ("forearm",),
                  [(0.03, -105), (0.03, 245), (0.40, 240), (0.72, 205), (0.74, -60), (0.40, -95)])],
    "quadriceps": [("thigh", ("thigh",),
                    # narrow at the hip, vastus lateralis wraps the outer thigh, vastus medialis'
                    # teardrop sits low on the inside above the knee; the groin is left to the adductors
                    [(0.06, -8), (0.30, -35), (0.55, -48), (0.75, -78), (0.90, -80), (0.965, -40), (0.97, -5),
                     (0.92, 25), (0.80, 90), (0.55, 122), (0.25, 110), (0.06, 45)])],
    "hamstrings": [("thigh", ("thigh",),
                    [(0.14, 146), (0.50, 128), (0.85, 134), (0.97, 146), (0.97, 214), (0.85, 226),
                     (0.50, 234), (0.14, 214)])],
    "hip_adductors": [("thigh", ("thigh",),
                       [(0.0, -40), (0.0, -156), (0.30, -156), (0.62, -116), (0.68, -92), (0.40, -58)])],
    "calves": [("shin", ("shin",),
                [(0.04, 125), (0.22, 110), (0.45, 112), (0.72, 140), (0.80, 180), (0.72, 220), (0.45, 248),
                 (0.22, 250), (0.04, 235)])],
}
SEGMENTS = {"arm": (S, E), "forearm": (E, W), "thigh": (H, K), "shin": (K, A)}

APP_MUSCLE = {
    "Quadriceps": "quadriceps", "Lats": "lats", "Pectorals": "pectorals", "Glutes": "glutes", "Abs": "abs",
    "Front Deltoids": "front_delts", "Hamstrings": "hamstrings", "Biceps": "biceps", "Triceps": "triceps",
    "Spinal Erectors": "spinal_erectors", "Calves": "calves", "Forearms": "forearms", "Lateral Deltoids": "lateral_delts",
    "Hip Adductors": "hip_adductors", "Rear Deltoids": "rear_delts", "Obliques": "obliques", "Upper Traps": "upper_traps",
    "Hip Abductors": "hip_abductors",
}
GROUPS = list(TORSO) + [g for g in LIMB if g not in TORSO]


def _inside(px, py, poly):
    """Vectorised even-odd point-in-polygon."""
    poly = np.asarray(poly, np.float64)
    x0, y0 = poly[:, 0], poly[:, 1]
    x1, y1 = np.roll(x0, -1), np.roll(y0, -1)
    inside = np.zeros(px.shape, bool)
    for a, b, c, d in zip(x0, y0, x1, y1):
        cond = ((b > py) != (d > py)) & (px < (c - a) * (py - b) / (d - b + 1e-12) + a)
        inside ^= cond
    return inside


def _weights(obj, names, n):
    """Summed vertex weight of all groups whose name starts with any of `names`."""
    idx = {g.index for g in obj.vertex_groups if g.name.startswith(names)}
    w = np.zeros(n, np.float32)
    for v in obj.data.vertices:
        s = 0.0
        for e in v.groups:
            if e.group in idx:
                s += e.weight
        if s:
            w[v.index] = s
    return w


def build_masks(obj):
    me = obj.data
    n = len(me.vertices)
    co = np.empty(n * 3, np.float32)
    me.vertices.foreach_get("co", co)
    co = co.reshape(n, 3).astype(np.float64)
    if landmarks.CHARACTER != "male":       # outlines are drawn on the male: test in male space
        co = landmarks.to_male(co)
    nor = np.empty(n * 3, np.float32)
    me.vertex_normals.foreach_get("vector", nor)
    nor = nor.reshape(n, 3).astype(np.float64)
    limb_w = _weights(obj, ARM_BONES + LEG_BONES, n)
    bone_w = {}
    masks = {g: np.zeros(n, np.float32) for g in GROUPS}
    for side in (1, -1):
        c = co.copy()
        c[:, 0] *= side                              # mirror the right side onto the left
        nm = nor.copy()
        nm[:, 0] *= side
        on_side = c[:, 0] >= -0.004
        for g, outlines in TORSO.items():
            for view, poly, facing in outlines:
                f = np.array(facing, np.float64)
                f /= np.linalg.norm(f)
                u = c[:, 1] if view == "side" else c[:, 0]
                half = (c[:, 1] < 0.03) if view == "front" else (c[:, 1] > -0.03) if view == "back" else True
                # the lats' relief and their armpit end need looser facing/limb limits
                face_min, limb_max = (-0.05, 0.85) if g == "lats" else (0.15, 0.6)
                hit = _inside(u, c[:, 2], poly) & ((nm @ f) > face_min) & on_side & (limb_w < limb_max) & half
                masks[g][hit] = 1.0
        for g, outlines in LIMB.items():
            for seg, bones, poly in outlines:
                a, b = SEGMENTS[seg]
                key = (bones, side)
                if key not in bone_w:
                    suffix = ".L" if side == 1 else ".R"
                    bone_w[key] = _weights(obj, tuple(bn + suffix for bn in bones), n)
                sel = (bone_w[key] > 0.35) & on_side
                d = b - a
                L2 = d @ d
                t = ((c - a) @ d) / L2
                radial = (c - a) - np.outer(t, d)
                dn = d / math.sqrt(L2)
                front = np.array((0.0, -1.0, 0.0)) - dn * (-dn[1])
                front /= np.linalg.norm(front)
                lat = np.cross(dn, front)
                if lat[0] < 0:
                    lat = -lat
                theta = np.degrees(np.arctan2(radial @ lat, radial @ front))
                hit = np.zeros(n, bool)
                for shift in (0, 360, -360):              # outlines may cross the +-180 seam
                    hit |= _inside(t, theta + shift, poly)
                masks[g][hit & sel] = 1.0
    return masks


def smooth_masks(me, masks, iterations=12, lo=0.42, hi=0.58):
    """Diffuse each mask over the surface, then re-sharpen: clean, slightly rounded outlines."""
    ed = np.empty(len(me.edges) * 2, np.int32)
    me.edges.foreach_get("vertices", ed)
    ed = ed.reshape(-1, 2)
    n = len(me.vertices)
    cnt = np.zeros(n, np.float32)
    np.add.at(cnt, ed[:, 0], 1)
    np.add.at(cnt, ed[:, 1], 1)
    cnt = np.maximum(cnt, 1)
    for g, m in masks.items():
        v = m.astype(np.float32)
        for _ in range(iterations):
            acc = np.zeros(n, np.float32)
            np.add.at(acc, ed[:, 0], v[ed[:, 1]])
            np.add.at(acc, ed[:, 1], v[ed[:, 0]])
            v = 0.5 * v + 0.5 * acc / cnt
        masks[g] = np.clip((v - lo) / (hi - lo), 0, 1).astype(np.float32)
    return masks


def write_masks(obj):
    me = obj.data
    masks = smooth_masks(me, build_masks(obj))
    for g, m in masks.items():
        a = me.attributes.get(f"m_{g}") or me.attributes.new(f"m_{g}", "FLOAT", "POINT")
        a.data.foreach_set("value", m)
    me.update()
    return masks


def set_highlight(me, groups):
    """Mix the chosen groups into the shader's `hl` attribute."""
    n = len(me.vertices)
    out = np.zeros(n, np.float32)
    buf = np.empty(n, np.float32)
    for g in groups:
        me.attributes[f"m_{g}"].data.foreach_get("value", buf)
        np.maximum(out, buf, out=out)
    me.attributes["hl"].data.foreach_set("value", out)
    me.update()
