"""Shared machinery for every exercise script.

- IK limbs: hands and feet are driven by target empties (two-bone IK + copied rotation), so feet
  stay planted and hands stay on the bar whatever the body does.
- Bar grips: a hand is placed on any cylinder (bar, handle) with the same palm/handle relation as
  the approved dumbbell curl grip, then every phalanx is contact-fitted to the cylinder.
- Production plan settings (PRODUCTION_PLAN.md): 20 fps, 2 s loops (40 frames); symmetric motions
  render only 21 unique frames and the packager mirrors them (ping-pong). GPU rendering.
"""
import math
import os
import sys

import bpy
from mathutils import Matrix, Quaternion, Vector

A = "/home/matrix/StudioProjects/RepIo/animation"
sys.path.insert(0, f"{A}/blender")
import build_character as bc  # noqa: E402  (landmarks only)
import joints  # noqa: E402
import muscles  # noqa: E402
import pose  # noqa: E402
import style  # noqa: E402

V = Vector
FPS, LOOP_FRAMES, UNIQUE = 20, 60, 31          # 3 s loops: 31 rendered frames played forward and back
pose.FINGER_SIGN = -1
FINGER_HALF = {j: h * bc.HAND_SCALE for j, h in {1: 0.0095, 2: 0.0082, 3: 0.0070}.items()}
THUMB_HALF = {j: h * bc.HAND_SCALE for j, h in {1: 0.0110, 2: 0.0095, 3: 0.0082}.items()}
# anatomical thumb ranges (deg, + = flexion toward the palm): CMC flex/abduct/rotate, MCP, IP
THUMB_RANGE = {"x1": (-40, 60), "z1": (-60, 60), "y1": (-90, 90), "x2": (-5, 45), "x3": (-10, 40)}
CLOSE_SPREAD = 0.75


# ---- specs ------------------------------------------------------------------------------------
CHARACTERS = ("male", "female")


def spec_for(spec, character):
    """Spec with its per-character overrides applied: [params.female] / [camera.female] tables
    replace the shared values for that character only."""
    global BODYWEIGHT
    BODYWEIGHT = not spec.get("equipment")           # no equipment: hands hold nothing (relaxed fingers)
    out = dict(spec)
    for key in ("params", "camera"):
        base = spec.get(key, {})
        shared = {k: v for k, v in base.items() if k not in CHARACTERS}
        out[key] = {**shared, **base.get(character, {})}
    return out


BODYWEIGHT = False


# ---- scene ------------------------------------------------------------------------------------
def scene(res=1080, samples=16, adaptive_threshold=0.05, fps=FPS, character="male"):
    """adaptive_threshold=None leaves Cycles' own adaptive-sampling defaults (the curl's setting)."""
    style.reset()
    global CHARACTER
    CHARACTER = character
    rig = pose.load_character(f"{A}/assets/character/mannequin_{character}.blend")
    joints.apply(rig)                                  # anatomical range of motion on every joint
    style.render_settings(res=res, samples=samples)
    for m in body().modifiers:                         # skin that keeps its volume (no crushed buttocks / elbows)
        if m.type == "ARMATURE":
            m.use_deform_preserve_volume = True
    cs = body().modifiers.new("CorrSmooth", "CORRECTIVE_SMOOTH")   # relaxes the skinning artefacts at bent joints
    cs.factor, cs.iterations, cs.smooth_type, cs.rest_source, cs.use_only_smooth = 0.8, 10, "LENGTH_WEIGHTED", "ORCO", False
    cs.show_viewport = False                           # heavy: applied when rendering only, never in the motion checks
    sc = bpy.context.scene
    if adaptive_threshold is not None:
        sc.cycles.use_adaptive_sampling = True
        sc.cycles.adaptive_threshold = adaptive_threshold
    sc.render.fps = fps
    style.world()
    style.lights()
    return rig


def body():
    return bpy.data.objects["Mannequin"]


def highlight(groups):
    muscles.set_highlight(body().data, groups)


def library_object(aid):
    """Append one equipment asset from its .blend."""
    with bpy.data.libraries.load(f"{A}/assets/equipment/{aid}.blend") as (src, dst):
        dst.objects = [n for n in src.objects if n == aid]
    o = dst.objects[0]
    bpy.context.collection.objects.link(o)
    return o


def update():
    bpy.context.view_layer.update()


# ---- IK limbs ---------------------------------------------------------------------------------
def _empty(name, size=0.05):
    e = bpy.data.objects.new(name, None)
    e.empty_display_size = size
    bpy.context.collection.objects.link(e)
    return e


def add_ik(rig, arms=True, legs=True):
    """Targets: hand.L/R (wrist position + hand orientation), elbow.L/R poles,
    foot.L/R (ankle position + foot orientation), knee.L/R poles. Returns the target dict."""
    T = {}
    chains = []
    if arms:
        chains += [("forearm", "hand", "elbow", s) for s in "LR"]
    if legs:
        chains += [("shin", "foot", "knee", s) for s in "LR"]
    for lower, end, pole, s in chains:
        tgt, pl = _empty(f"T_{end}.{s}"), _empty(f"P_{pole}.{s}", 0.03)
        c = rig.pose.bones[f"{lower}.{s}"].constraints.new("IK")
        c.target, c.pole_target, c.chain_count = tgt, pl, 2
        c.use_tail = True
        r = rig.pose.bones[f"{end}.{s}"].constraints.new("COPY_ROTATION")
        r.target = tgt
        T[f"{end}.{s}"], T[f"{pole}.{s}"] = tgt, pl
    joints.move_rom_last(rig)                          # joint limits after IK / copied rotation
    return T


def knee_poles(rig):
    """Knees always track over the toes: each knee aim point sits in front of its foot, along the
    foot's direction (and above the ankle). Called every frame (settle) and before calibration."""
    for s in "LR":
        t, p = bpy.data.objects.get(f"T_foot.{s}"), bpy.data.objects.get(f"P_knee.{s}")
        if t is None or p is None:
            continue
        m = t.matrix_world
        # the foot's heading from its lateral axis: unaffected by heel-up / toes-down pitch
        rest = rig.data.bones[f"foot.{s}"].matrix_local.to_3x3()
        up = V((0, 0, 1))
        y0 = V((rest.col[1].x, rest.col[1].y, 0.0))
        sgn = 1.0 if rest.col[0].cross(up).dot(y0) > 0 else -1.0
        d = (m.to_3x3().col[0].cross(up)) * sgn
        d.z = 0.0
        if d.length < 1e-3:
            continue
        # "above the foot" turns with the foot: a laces-down rear foot (Bulgarian) aims the knee down
        rel = m.to_3x3() @ rest.inverted()
        lift = rel @ up
        p.location = m.translation + d.normalized() * 0.7 + lift * 0.45


def calibrate_poles(rig, T):
    """Find each IK constraint's pole angle so the elbow/knee really points at its pole target."""
    knee_poles(rig)
    for lower, mid, pole in (("forearm", "upperarm", "elbow"), ("shin", "thigh", "knee")):
        for s in "LR":
            key = f"{pole}.{s}"
            if key not in T:
                continue
            c = rig.pose.bones[f"{lower}.{s}"].constraints["IK"]
            # bend the limb for the measurement (a straight limb has no bend direction): pull its
            # target 40% toward the hip / shoulder, then restore it
            tgt = c.target
            saved = tgt.matrix_world.copy()
            root0 = rig.matrix_world @ rig.pose.bones[f"{mid}.{s}"].head
            m = saved.copy()
            m.translation = root0.lerp(saved.translation, 0.6)
            tgt.matrix_world = m
            best = (-2.0, 0.0)
            for deg in range(-180, 180, 15):
                c.pole_angle = math.radians(deg)
                update()
                joint = rig.matrix_world @ rig.pose.bones[f"{mid}.{s}"].tail
                root = rig.matrix_world @ rig.pose.bones[f"{mid}.{s}"].head
                end = rig.matrix_world @ rig.pose.bones[f"{lower}.{s}"].tail
                axis = (end - root).normalized()
                want = (T[key].matrix_world.translation - root)
                want = (want - axis * want.dot(axis)).normalized()
                got = (joint - root)
                got = (got - axis * got.dot(axis)).normalized()
                best = max(best, (got.dot(want), deg))
            c.pole_angle = math.radians(best[1])
            tgt.matrix_world = saved
    update()


# ---- loads held in the hands -------------------------------------------------------------------
GRIP_R = {"barbell": 0.01425, "ez_bar": 0.014, "dumbbell": 0.0155, "kettlebell": 0.017}


def load_kind(spec):
    """The hand-held load of a spec: barbell, ez_bar, dumbbell, kettlebell or None (bodyweight)."""
    return next((e for e in spec["equipment"] if e in GRIP_R), None)


CHARACTER = "male"


def spawn_load(kind, count=1):
    """count objects of a load kind; every one has its origin at the grip and the grip along local X."""
    import equipment
    out = []
    for i in range(count):
        if kind == "dumbbell":
            out.append(equipment.dumbbell(f"Dumbbell.{i}"))
        elif i == 0:
            o = library_object(kind)
            if kind == "barbell" and CHARACTER == "female":          # women's bar: 2.01 m instead of 2.2 m
                o.data = o.data.copy()
                o.data.transform(Matrix.Scale(2.01 / 2.2, 4, Vector((1, 0, 0))))
            out.append(o)
        else:
            o = out[0].copy()
            bpy.context.collection.objects.link(o)
            out.append(o)
    return out


def place_load(obj, centre, axis, up=(0, 0, 1)):
    """Put a load's grip at `centre`, grip along `axis`, its local +Z as close to `up` as possible."""
    x = V(axis).normalized()
    z = V(up) - x * V(up).dot(x)
    z = z.normalized() if z.length > 1e-6 else x.orthogonal().normalized()
    m = Matrix((x, z.cross(x), z)).transposed().to_4x4()
    m.translation = V(centre)
    obj.matrix_world = m


def _really_inside(tree, w):
    """True when point w is inside the closed body mesh: odd ray-crossing count along at least 2 of 3 axes."""
    votes = 0
    for d in ((0, 1, 0), (1, 0, 0), (0, 0, 1)):
        o, n, dv = w.copy(), 0, V(d)
        for _ in range(12):
            h = tree.ray_cast(o, dv)
            if h[0] is None:
                break
            n += 1
            o = h[0] + dv * 1e-4
        votes += n % 2
    return votes >= 2


def load_penetration(rig, loads, tol=0.008, step=3):
    """Deepest point (mm) where a hand-held load is inside the body this frame, ignoring the grip
    itself (load vertices within 6.5 cm of a palm). > 8 mm = the load passes through the body; a bar
    resting on the traps or in the palm stays under that."""
    from mathutils.bvhtree import BVHTree
    if not loads:
        return 0.0
    dg = bpy.context.evaluated_depsgraph_get()
    tree = BVHTree.FromObject(body(), dg)
    palms = []
    for s in "LR":
        pb = rig.pose.bones[f"hand.{s}"]
        palms.append(rig.matrix_world @ pb.head.lerp(pb.tail, 0.55))
    worst = 0.0
    for o in loads:
        # a kettlebell's bell legitimately rests pressed against the forearm / biceps (rack, press,
        # lockout): allow 3.5 cm of overlap with the soft tissue there
        lim = max(tol, 0.035) if o.name.startswith("kettlebell") else tol
        oe = o.evaluated_get(dg)
        mw = oe.matrix_world
        vs = oe.data.vertices
        pts = [mw @ vs[i].co for i in range(0, len(vs), step)]
        for e in oe.data.edges:                          # a long bar has vertices only at its ends: sample along every edge too
            p0, p1 = vs[e.vertices[0]].co, vs[e.vertices[1]].co
            if (p1 - p0).length > 0.04:
                n = min(40, int((p1 - p0).length / 0.02))
                pts += [mw @ p0.lerp(p1, k / (n + 1)) for k in range(1, n + 1)]
        for w in pts:
            if min((w - p).length for p in palms) < 0.065:
                continue
            loc, nrm, _idx, dist = tree.find_nearest(w, 0.12)
            if loc is None:
                continue
            depth = -(w - loc).dot(nrm)
            if depth > lim and _really_inside(tree, w):     # the face normal alone flips on double-layer skin (face): confirm by ray parity
                worst = max(worst, depth - lim + tol)       # reported against the common 8 mm limit
    return worst * 1000


def body_front_y(xs, z, tree=None):
    """Most forward point (smallest y) of the legs and trunk at height z near the x positions xs.
    Built from the thigh / shin / spine bones and their radii (smooth in every pose, and it can
    never hit the character's own hands or forearms the way a ray cast against the mesh does)."""
    rig = body().parent
    mw = rig.matrix_world
    pb = rig.pose.bones
    best = 1.0
    for x in xs:
        side = "L" if x >= 0 else "R"
        for bone, r0, r1 in ((f"thigh.{side}", 0.105, 0.080), (f"shin.{side}", 0.080, 0.050)):
            p0, p1 = mw @ pb[bone].head, mw @ pb[bone].tail
            if min(p0.z, p1.z) - 0.02 <= z <= max(p0.z, p1.z) + 0.02:
                t = min(1.0, max(0.0, (z - p0.z) / ((p1.z - p0.z) or 1e-6)))
                c = p0.lerp(p1, t)
                best = min(best, c.y - (r0 + (r1 - r0) * t))
        pelvis = mw @ pb["pelvis"].head
        chest = mw @ pb["chest"].tail
        if pelvis.z - 0.05 <= z <= chest.z:                 # trunk: belly / chest front
            t = (z - pelvis.z) / ((chest.z - pelvis.z) or 1e-6)
            c = pelvis.lerp(chest, min(1.0, max(0.0, t)))
            best = min(best, c.y - (0.115 + 0.01 * min(1.0, max(0.0, t))))
    return best


# a hanging load's half-depth in y (front-back) and how far below the grip its bulk sits
LOAD_DEPTH = {"barbell": (0.016, 0.0), "ez_bar": (0.04, 0.0), "dumbbell": (0.066, 0.0), "kettlebell": (0.13, 0.16)}


def palm_normal(rig, side, hand_world):
    """World direction the palm faces for a hand bone matrix."""
    rest = rig.data.bones[f"hand.{side}"].matrix_local
    return (hand_world.to_3x3() @ (rest.inverted().to_3x3() @ _hand_frame(side)[4])).normalized()


_TORSO_SAMPLE = {}


def torso_deformation(rig, step=40):
    """How far (mm) the torso skin (ribs, flanks, abs, lower back) is pushed off the shape the
    spine alone gives it - i.e. how much an arm or leg is deforming the torso this frame. Sample:
    rest-pose vertices inside the torso box (between the hip crease and the armpits, inside the
    shoulder width). Expected position = skinning by the torso bones only."""
    import numpy as np
    b = body()
    key = (b.name, len(b.data.vertices))
    if key not in _TORSO_SAMPLE:
        bones = rig.data.bones
        sx = abs(bones["upperarm.L"].head_local.x)
        hip_z = bones["thigh.L"].head_local.z
        arm_z = bones["upperarm.L"].head_local.z - 0.20         # rib cage, below the armpit fold
        tb = [n for n in ("pelvis", "spine", "chest") if n in b.vertex_groups]
        tg = {b.vertex_groups[n].index: n for n in tb}
        idx, wts, rest = [], [], []
        for v in b.data.vertices:
            if v.index % step:
                continue
            p = v.co
            if not (hip_z + 0.13 < p.z < arm_z and abs(p.x) < sx * 0.80):
                continue
            w = {tg[g.group]: g.weight for g in v.groups if g.group in tg}
            t = sum(w.values())
            if t < 0.2:
                continue
            idx.append(v.index)
            wts.append({k: x / t for k, x in w.items()})
            rest.append(p.copy())
        _TORSO_SAMPLE[key] = (idx, wts, rest, sx)
    idx, wts, rest, sx = _TORSO_SAMPLE[key]
    if not idx:
        return 0.0, ""
    dg = bpy.context.evaluated_depsgraph_get()
    be = b.evaluated_get(dg)
    mw = be.matrix_world
    defm = {n: rig.matrix_world @ rig.pose.bones[n].matrix @ rig.data.bones[n].matrix_local.inverted()
            for n in ("pelvis", "spine", "chest")}
    vs = be.data.vertices
    worst, where = 0.0, ""
    for i, w, p in zip(idx, wts, rest):
        exp = sum(((defm[n] @ p) * x for n, x in w.items()), V((0, 0, 0)))
        got = mw @ vs[i].co
        d = (got - exp).length
        if d > worst:
            region = ("flank" if abs(p.x) > sx * 0.55 else "abs" if p.y < 0 else "back")
            side = "L" if p.x > 0 else "R"
            worst, where = d, f"torso {region} {side} at z {p.z:.2f}"
    return worst * 1000, where


def scene_loads():
    """Objects that are hand-held loads in the current scene (barbell, dumbbells, ...)."""
    names = ("barbell", "ez_bar", "kettlebell", "Dumbbell", "pull_up_bar")
    return [o for o in bpy.data.objects if o.type == "MESH" and o.name.split(".")[0] in names]


def plant_feet(rig, T, foot=(0.105, 0.03, 0.078), toe_out=5.0, knee_pole=(0.16, -0.80, 0.50)):
    """Standing: both feet on the floor at +-foot.x (toes out), knees pointing over the toes."""
    for s, sx in (("L", 1), ("R", -1)):
        rest = rig.data.bones[f"foot.{s}"].matrix_local.to_3x3()
        m = (Matrix.Rotation(math.radians(toe_out * sx), 3, "Z") @ rest).to_4x4()
        m.translation = V((sx * foot[0], foot[1], foot[2]))
        T[f"foot.{s}"].matrix_world = m
        T[f"knee.{s}"].location = V((sx * knee_pole[0], knee_pole[1], knee_pole[2]))


def hang_at_side(rig, s, sx, arm, radius, out=0.10, rise=0.0, y=None, axis=(0, -1, 0)):
    """Grip point and hand matrix for a load (or empty hand) hanging at arm's length beside the
    thigh, neutral grip (index finger forward). rise lifts it (shrugs)."""
    sh = joint(rig, f"upperarm.{s}")
    lo, hi = sh.z - arm - 0.25, sh.z
    for _ in range(16):
        z = (lo + hi) / 2
        c = V((sh.x + sx * out, sh.y if y is None else y, z))
        hm = hand_on_bar(rig, s, c, axis, (0, 0, -1), radius=radius)
        if (hm.translation - sh).length > arm * 0.985:
            lo = z
        else:
            hi = z
    c = c + V((0, 0, rise))
    return c, hand_on_bar(rig, s, c, axis, (0, 0, -1), radius=radius)


def lie_supine(rig, hip_y=0.0, back=0.118):
    """Lying on the back on the floor: head toward +Y, front up, the hips at y = hip_y."""
    rig.rotation_euler = (math.radians(-90), 0, 0)
    hip_z = rig.data.bones["thigh.L"].head_local.z
    rig.location = V((0.0, hip_y - hip_z, back))
    update()


SMOOTH_ITERS = 250
MEDIAL_X = 0.20
ARMPIT_R0 = 0.20
ARMPIT_R1 = 0.40


def _in_group(v, g):
    return any(x.group == g for x in v.groups)


def reweight_armpit(iters=300, alpha=0.8):
    """The skin weights jump from 'trunk' to 'arm' across a single edge in the armpit web, so a raised
    arm tears that edge apart (a sharp wedge). Spread the transition over many edges: the weights of the
    skin around each armpit are blurred over the mesh (this exercise only)."""
    import numpy as np
    b = body()
    me = b.data
    n = len(me.vertices)
    arm = [o for o in bpy.data.objects if o.type == "ARMATURE"][0]
    names = [g.name for g in b.vertex_groups]
    mov = [i for i, nm in enumerate(names) if nm.startswith(("chest", "spine", "upperarm", "clavicle"))]
    W = np.zeros((n, len(mov)), np.float32)
    col = {g: c for c, g in enumerate(mov)}
    for v in me.vertices:
        for g in v.groups:
            c = col.get(g.group)
            if c is not None:
                W[v.index, c] = g.weight
    # the inner face of the upper arm (the sheet that touches the ribs) belongs to the trunk, otherwise the
    # arm drags it away and the groove between arm and ribs opens into a sharp lip
    cc = [col[i] for i in mov if names[i] == "chest"][0]
    arm_cols = [col[i] for i in mov if names[i].startswith("upperarm")]
    vx = np.empty(n * 3, np.float32)
    me.vertices.foreach_get("co", vx)
    vx = vx.reshape(n, 3)
    shz = max(arm.data.bones["upperarm.L"].head_local.z, arm.data.bones["upperarm.R"].head_local.z)
    ax = np.abs(vx[:, 0])
    k = np.clip((MEDIAL_X - ax) / 0.05, 0.0, 1.0) * (vx[:, 2] < shz + 0.02) * (ax > 0.05)
    moved = W[:, arm_cols].sum(axis=1) * k
    W[:, arm_cols] *= (1.0 - k)[:, None]
    W[:, cc] += moved
    total0 = W.sum(axis=1)
    co = np.empty(n * 3, np.float32)
    me.vertices.foreach_get("co", co)
    co = co.reshape(n, 3)
    ed = np.empty(len(me.edges) * 2, dtype=np.int32)
    me.edges.foreach_get("vertices", ed)
    ed = ed.reshape(-1, 2)
    sh = np.array([arm.data.bones[f"upperarm.{s}"].head_local for s in "LR"], np.float32)
    d = np.minimum(np.linalg.norm(co - sh[0], axis=1), np.linalg.norm(co - sh[1], axis=1))
    reg = np.clip(1.0 - (d - ARMPIT_R0) / (ARMPIT_R1 - ARMPIT_R0), 0.0, 1.0).astype(np.float32)
    sel = np.nonzero(reg > 0.001)[0]                       # only the skin around the armpits is blurred
    loc = -np.ones(n, np.int64)
    loc[sel] = np.arange(len(sel))
    e_in = (loc[ed[:, 0]] >= 0) & (loc[ed[:, 1]] >= 0)
    e0, e1 = loc[ed[e_in, 0]], loc[ed[e_in, 1]]
    m = len(sel)
    deg = np.maximum(np.bincount(e0, minlength=m) + np.bincount(e1, minlength=m), 1).astype(np.float32)
    Wl = W[sel].copy()
    rl = (alpha * reg[sel])[:, None]
    for _ in range(iters):
        acc = np.empty_like(Wl)
        for c in range(Wl.shape[1]):
            acc[:, c] = np.bincount(e0, Wl[e1, c], minlength=m) + np.bincount(e1, Wl[e0, c], minlength=m)
        Wl += rl * (acc / deg[:, None] - Wl)
    W[sel] = Wl
    tot = W.sum(axis=1)
    keep = np.nonzero(reg > 0.01)[0]
    scale = np.where(tot > 1e-6, total0 / np.maximum(tot, 1e-6), 1.0)
    for vi in keep.tolist():
        for c, g in enumerate(mov):
            w = float(W[vi, c] * scale[vi])
            if w > 1e-4:
                b.vertex_groups[g].add([vi], w, "REPLACE")
            elif _in_group(me.vertices[vi], g):
                b.vertex_groups[g].remove([vi])
    sm = b.vertex_groups.get("armpit_smooth") or b.vertex_groups.new(name="armpit_smooth")
    w = reg.copy()
    idx = np.nonzero(w > 0.01)[0].tolist()
    for lvl in (1.0, 0.75, 0.5, 0.25):
        sel = [i for i in idx if lvl - 0.13 < w[i] <= lvl + 0.13] if lvl < 1.0 else [i for i in idx if w[i] > 0.87]
        if sel:
            sm.add(sel, lvl, "REPLACE")
    m = b.modifiers.get("ArmpitSmooth") or b.modifiers.new("ArmpitSmooth", "SMOOTH")
    m.vertex_group, m.factor, m.iterations = "armpit_smooth", 1.0, SMOOTH_ITERS
    m.show_viewport, m.show_render = False, True


def drive_twist(rig, upper=0.0):
    """Spread the wrist's twist over the forearm (pronation / supination happens along the whole forearm,
    not in the hand alone): the two forearm twist bones take 1/3 and 2/3 of the hand's twist, so the
    skin winds up gradually instead of wringing at the wrist."""
    for s in "LR":
        tw = joints.angles(rig.pose.bones[f"hand.{s}"])[1]
        for name, k in ((f"forearm_twist1.{s}", 1.0 / 3.0), (f"forearm_twist2.{s}", 2.0 / 3.0)):
            pb = rig.pose.bones.get(name)
            if pb is not None:
                pose.set_local(pb, ("Y", tw * k))
    update()


def floor_snap(rig, clearance=0.002):
    """Lower or raise the lying body so its lowest skin point rests on the floor (z = 0)."""
    import numpy as np
    dg = bpy.context.evaluated_depsgraph_get()
    ev = body().evaluated_get(dg)
    me = ev.to_mesh()
    co = np.empty(len(me.vertices) * 3, np.float32)
    me.vertices.foreach_get("co", co)
    mw = np.array(ev.matrix_world)
    z = (co.reshape(-1, 3) @ mw[2, :3] + mw[2, 3]).min()
    ev.to_mesh_clear()
    rig.location.z -= float(z) - clearance
    update()


def world_aim(rig, bone, world_dir):
    """Aim a bone along a WORLD direction (pose.aim works in armature space)."""
    pose.aim(rig, bone, rig.matrix_world.inverted().to_3x3() @ V(world_dir))


# ---- shoulder rhythm --------------------------------------------------------------------------
RHYTHM, RHYTHM_MAX = 0.33, 30.0


def settle(rig):
    """Scapulohumeral rhythm: the collarbone follows about a third of the upper arm's swing away from
    its rest direction (raise, reach forward, pull back), capped at RHYTHM_MAX degrees. Call after an
    archetype has posed the body; IK hands stay on their targets."""
    knee_poles(rig)
    for s in "LR":
        rig.pose.bones[f"clavicle.{s}"].rotation_quaternion = (1, 0, 0, 0)
    update()
    chest = rig.pose.bones["chest"]
    c_rest = chest.bone.matrix_local.to_3x3()
    c_pose = chest.matrix.to_3x3()
    for s in "LR":
        ua = rig.pose.bones[f"upperarm.{s}"]
        d0 = (c_rest.inverted() @ (ua.bone.tail_local - ua.bone.head_local)).normalized()
        d = (c_pose.inverted() @ (ua.tail - ua.head)).normalized()
        q = d0.rotation_difference(d)
        k = min(RHYTHM, math.radians(RHYTHM_MAX) / max(q.angle, 1e-6))
        q = Quaternion().slerp(q, k)
        raise_deg = float(rig.get("clav_raise", 0.0))
        if raise_deg:                                  # shrug: elevate the shoulder girdle
            q = Quaternion((0, 0, 1), math.radians(raise_deg * (1 if s == "L" else -1))) @ q
        cl = rig.pose.bones[f"clavicle.{s}"]
        rc = c_rest.inverted() @ cl.bone.matrix_local.to_3x3()        # clavicle rest in chest frame
        cl.rotation_quaternion = (rc.inverted() @ q.to_matrix() @ rc).to_quaternion()
    update()
    import hitbox
    hitbox.relax_arms(rig)                               # elbows give way: no arm through a leg or the trunk


def reach_error(rig):
    """Largest distance (mm) between an IK hand and its target: > 5 mm means the hand does not
    actually hold its bar in this frame."""
    err = 0.0
    for s in "LR":
        t = bpy.data.objects.get(f"T_hand.{s}")
        if t is not None:
            got = rig.matrix_world @ rig.pose.bones[f"hand.{s}"].head
            err = max(err, (got - t.matrix_world.translation).length * 1000)
    return err


# ---- grips ------------------------------------------------------------------------------------
def _hand_frame(side):
    """Rest-space (armature) knuckle axis, wrist, knuckle midpoint, finger direction, palm normal."""
    f = (lambda v: v) if side == "L" else bc.mirror
    ki, kp = f(bc.FINGERS["index"][0]), f(bc.FINGERS["pinky"][0])
    wrist = f(bc.J["wrist"])
    axis = (ki - kp).normalized()
    mid = (ki + kp) / 2
    down = (mid - wrist).normalized()
    palm = axis.cross(down).normalized()
    if palm.x * (1 if side == "L" else -1) > 0:
        palm = -palm
    return axis, wrist, mid, down, palm


def _dumbbell_grip_matrix(side, press=False, radius=0.0145):
    """Handle placement in armature REST space for this hand.
    press=True  ("palm" seat): the bar lies low in the palm over the wrist, so the forearm bones
                carry the load (presses, squats, push-type moves).
    press=False ("fingers" seat): the bar sits at the base of the fingers (curls, pulls, hangs)."""
    axis, wrist, mid, down, palm = _hand_frame(side)
    if press:
        centre = wrist.lerp(mid, 0.72) + palm * (radius + 0.007 * bc.HAND_SCALE)   # mid-palm, clear of the thumb root
    else:
        centre = mid + palm * (radius + 0.013 * bc.HAND_SCALE) + down * 0.016 * bc.HAND_SCALE
    y = down.cross(axis).normalized()
    m = Matrix((axis, y, axis.cross(y))).transposed().to_4x4()
    m.translation = centre
    return m


def grip_offset(rig, side, press=True, radius=0.0145):
    """G: handle frame expressed in the hand bone's REST frame (constant for every grip)."""
    hand_rest = rig.data.bones[f"hand.{side}"].matrix_local
    return hand_rest.inverted() @ _dumbbell_grip_matrix(side, press, radius)


_LAST_HAND = {}                  # (rig, side) -> last hand orientation: keeps the roll continuous


def hand_on_bar(rig, side, point, bar_axis, forearm_dir, seat="palm", ext=0.0, radius=0.0145, freeze=False):
    """World matrix for hand.<side> holding a bar at `point`. bar_axis points toward the index
    finger side. seat "palm" or "fingers" (see _dumbbell_grip_matrix). The roll around the bar is
    chosen so the hand meets the forearm (forearm_dir, elbow -> wrist) at `ext` degrees of wrist
    extension (back of the hand tilting back, as under a loaded bar); 0 = straight wrist."""
    G = grip_offset(rig, side, seat == "palm", radius)
    Ginv = G.inverted()
    hand_rest = rig.data.bones[f"hand.{side}"].matrix_local
    palm_local = hand_rest.inverted().to_3x3() @ _hand_frame(side)[4]
    a = V(bar_axis).normalized()
    ref = V((0, 0, 1)) if abs(a.z) < 0.9 else V((0, 1, 0))
    y0 = (ref - a * ref.dot(a)).normalized()
    fd = V(forearm_dir).normalized()
    best = None
    prev = _LAST_HAND.get((rig.name, side))
    for deg in range(0, 360, 2):
        y = Quaternion(a, math.radians(deg)) @ y0
        frame = Matrix((a, y, a.cross(y))).transposed().to_4x4()
        frame.translation = V(point)
        hm = frame @ Ginv                                    # hand bone matrix (world)
        r = hm.to_3x3()
        hy = r.col[1].normalized()
        back = -(r @ palm_local)
        back = (back - fd * back.dot(fd)).normalized()
        e = math.degrees(math.atan2(hy.dot(back), hy.dot(fd)))   # + = wrist extension
        score = -abs(e - ext)
        q = r.to_quaternion()
        if prev is not None:                                 # continuity: stay near last frame's roll
            turn = math.degrees(prev.rotation_difference(q).angle) % 360.0
            score -= 0.12 * min(turn, 360.0 - turn)
        if best is None or score > best[0]:
            best = (score, hm, q)
    if not freeze:                                           # bisection trials must not rewrite the roll memory (history-dependent jumps)
        _LAST_HAND[(rig.name, side)] = best[2]
    return best[1]


def set_hand(T, side, hand_world):
    T[f"hand.{side}"].matrix_world = hand_world


def _axis_dist(p, c, axis):
    d = p - c
    return (d - axis * d.dot(axis)).length


def fit_fingers(rig, side, centre, axis, radius, thumb="wrapped"):
    """Contact-fit the fingers around a cylinder (rest of the pose must already be set), then the
    thumb (fit_thumb, `thumb` = "wrapped" or "thumbless"). Returns {bone: [(axis, deg), ...]}."""
    out = {}
    sign = pose.FINGER_SIGN * (1 if side == "L" else -1)
    if BODYWEIGHT:                                      # nothing to hold: relaxed hand, fingers together, slightly curled
        update()
        mid = rig.pose.bones[f"middle1.{side}"]
        mdir = (mid.tail - mid.head).normalized()
        for f, cur in (("index", (14, 18, 12)), ("middle", (16, 20, 14)), ("ring", (20, 22, 14)), ("pinky", (24, 24, 16))):
            pre = []
            if f != "middle":                           # close the splay: fingers lie against their neighbour
                pb = rig.pose.bones[f"{f}1.{side}"]
                ang = math.degrees((pb.tail - pb.head).normalized().angle(mdir)) * 0.85
                best = (1e9, 0.0)
                for sg in (1, -1):
                    pose.set_local(pb, ("Z", sg * ang))
                    best = min(best, (math.degrees((pb.tail - pb.head).normalized().angle(mdir)), sg * ang))
                pre = [("Z", best[1])]
            for j in (1, 2, 3):
                pb = rig.pose.bones[f"{f}{j}.{side}"]
                out[pb.name] = (pre if j == 1 else []) + [("X", sign * cur[j - 1])]
                pose.set_local(pb, *out[pb.name])
        for j, a in ((1, 8), (2, 10), (3, 8)):
            pb = rig.pose.bones.get(f"thumb{j}.{side}")
            if pb is not None:
                out[pb.name] = [("X", sign * a)]
                pose.set_local(pb, *out[pb.name])
        return out
    axis = V(axis).normalized()
    update()
    mid = rig.pose.bones[f"middle1.{side}"]
    mdir = (mid.tail - mid.head).normalized()
    spread = {}
    for f in ("index", "ring", "pinky"):
        pb = rig.pose.bones[f"{f}1.{side}"]
        ang = math.degrees((pb.tail - pb.head).normalized().angle(mdir)) * CLOSE_SPREAD
        best = (1e9, 0.0)
        for sg in (1, -1):
            pose.set_local(pb, ("Z", sg * ang))
            best = min(best, (math.degrees((pb.tail - pb.head).normalized().angle(mdir)), sg * ang))
        spread[f] = best[1]
        pose.set_local(pb, ("Z", best[1]))
    for f in ("index", "middle", "ring", "pinky"):
        for j in (1, 2, 3):
            pb = rig.pose.bones[f"{f}{j}.{side}"]
            pre = [("Z", spread[f])] if j == 1 and f in spread else []
            target = radius + FINGER_HALF[j]
            best, err_best = 0, 1e9
            for a in range(0, 101, 2):
                pose.set_local(pb, *pre, ("X", sign * a))
                dist = _axis_dist(rig.matrix_world @ pb.tail, V(centre), axis)
                if abs(dist - target) < err_best:
                    best, err_best = a, abs(dist - target)
                if dist <= target:
                    best = a
                    break
            pose.set_local(pb, *pre, ("X", sign * best))
            out[pb.name] = pre + [("X", sign * best)]
    out.update(fit_thumb(rig, side, centre, axis, radius, thumb))
    return out


def _rot(rots):
    q = Quaternion()
    for ax, deg in rots:
        q = q @ Quaternion({"X": (1, 0, 0), "Y": (0, 1, 0), "Z": (0, 0, 1)}[ax], math.radians(deg))
    return q.to_matrix().to_4x4()


def fit_thumb(rig, side, centre, axis, radius, mode="wrapped"):
    """Pose the thumb inside anatomical joint ranges (THUMB_RANGE) so that
    wrapped:   it curls round the far side of the bar and its tip rests on the index finger's
               middle phalanx (closed grip);
    thumbless: it lies along the top of the bar beside the index finger (same side as the fingers).
    The fingers must already be fitted. Solved by forward kinematics on the rest frames (fast grid
    search + local refinement); every thumb segment is kept outside the bar and the fingers."""
    update()
    c, axis = V(centre), V(axis).normalized()
    mw = rig.matrix_world
    bones = [rig.data.bones[f"thumb{j}.{side}"] for j in (1, 2, 3)]
    hand_m = mw @ rig.pose.bones[f"hand.{side}"].matrix
    rel = [bones[0].parent.matrix_local.inverted() @ bones[0].matrix_local,
           bones[0].matrix_local.inverted() @ bones[1].matrix_local,
           bones[1].matrix_local.inverted() @ bones[2].matrix_local]
    lens = [b.length for b in bones]
    # flexion sign: thumb flexion curls the tip across the palm toward the little finger
    last = {}

    def chain(r1, r2, r3):
        m1 = hand_m @ rel[0] @ _rot(r1)
        m2 = m1 @ rel[1] @ _rot(r2)
        m3 = m2 @ rel[2] @ _rot(r3)
        last["m2"], last["m3"] = m2, m3
        return [(m @ V((0, l * k, 0))) for m, l in ((m1, lens[0]), (m2, lens[1]), (m3, lens[2])) for k in (0.5, 1.0)]
    to_pinky = (mw @ rig.pose.bones[f"pinky1.{side}"].head) - (mw @ rig.pose.bones[f"index1.{side}"].head)
    tip0 = chain([], [], [])[-1]
    sg = 1 if (chain([], [], [("X", 30)])[-1] - tip0).dot(to_pinky) > 0 else -1
    sg1 = 1 if (chain([("X", 25)], [], [])[-1] - tip0).dot(to_pinky) > 0 else -1
    # obstacles: index and middle finger segments (already posed)
    obst = []
    for f in ("index", "middle"):
        for j in (1, 2, 3):
            pb = rig.pose.bones[f"{f}{j}.{side}"]
            for k in (0.25, 0.75):
                obst.append((mw @ pb.head.lerp(pb.tail, k), FINGER_HALF[j]))
    # thumb side along the bar
    ki = mw @ rig.pose.bones[f"index1.{side}"].head
    kp = mw @ rig.pose.bones[f"pinky1.{side}"].head
    tside = axis if (ki - kp).dot(axis) > 0 else -axis
    # target: a stretch of the index finger the thumb tip may rest on (B = preferred end)
    def outward(q, off):
        d = q - c
        return q + (d - axis * d.dot(axis)).normalized() * off
    i1, i2 = rig.pose.bones[f"index1.{side}"], rig.pose.bones[f"index2.{side}"]
    m2 = rig.pose.bones[f"middle2.{side}"]

    def radial(p):
        d = p - c
        return (d - axis * d.dot(axis)).normalized()
    if mode == "thumbless":
        # not wrapped: the thumb lies straight along the bar on its own side, resting on it
        root = mw @ rig.pose.bones[f"thumb1.{side}"].head
        d = root - c
        along = d.dot(axis)
        rr = (d - axis * along).normalized() * (radius + THUMB_HALF[3])
        reach = sum(lens) * 0.8
        A = c + axis * along + tside * reach * 0.6 + rr
        B = c + axis * along + tside * reach + rr
        want_dir = tside
    else:
        # closed grip: round the far side of the bar, the end of the thumb lying across the
        # middle phalanges of the index and middle fingers, pointing toward the little finger
        A = outward(mw @ i2.head.lerp(i2.tail, 0.5), FINGER_HALF[2] + THUMB_HALF[3] * 0.9)
        B = outward(mw @ m2.head.lerp(m2.tail, 0.5), FINGER_HALF[2] + THUMB_HALF[3] * 0.9)
        want_dir = -tside
    AB = B - A

    def miss(t):
        u = min(1.0, max(0.0, (t - A).dot(AB) / AB.length_squared))
        return (t - (A + AB * u)).length
    P = B
    halves = [THUMB_HALF[1], THUMB_HALF[1], THUMB_HALF[2], THUMB_HALF[2], THUMB_HALF[3], THUMB_HALF[3]]
    R = THUMB_RANGE

    def rots(x1, z1, y1, x2, x3):
        return ([("X", sg1 * x1), ("Z", z1), ("Y", y1)], [("X", sg * x2)], [("X", sg * x3)])

    def cost(v):
        pts = chain(*rots(*v))
        e = 0.0
        for i, (p, h) in enumerate(zip(pts, halves)):
            short = (radius + h * 0.92) - _axis_dist(p, c, axis)
            if short > 0:
                e += 30 * (short * 1000) ** 2
            if i >= 2:
                for o, oh in obst:
                    short = (h + oh) * 0.9 - (p - o).length
                    if short > 0:
                        e += 30 * (short * 1000) ** 2
        e += (miss(pts[-1]) * 1000) ** 2 + 0.15 * ((pts[-1] - B).length * 1000) ** 2
        d3 = (pts[5] - pts[3]).normalized()
        # the thumb's pad (the side it flexes toward) faces the bar / fingers, never its nail
        for key, p in (("m2", pts[2]), ("m3", pts[4])):
            pad = (last[key].to_3x3() @ V((0, 0, sg))).normalized()
            e += 500 * (1 - pad.dot(-radial(p)))
        e += 600 * (1 - d3.dot(want_dir))                # the thumb's last segment points the right way
        e += 0.002 * sum(a * a for a in v)          # prefer relaxed joints
        return e

    grid = lambda lo, hi, n: [lo + (hi - lo) * i / (n - 1) for i in range(n)]
    best = (1e18, None)
    for x1 in grid(*R["x1"], 7):
        for z1 in grid(*R["z1"], 7):
            for y1 in grid(*R["y1"], 9):
                for x2 in grid(*R["x2"], 5):
                    for x3 in grid(*R["x3"], 6):
                        v = (x1, z1, y1, x2, x3)
                        e = cost(v)
                        if e < best[0]:
                            best = (e, v)
    v = list(best[1])
    keys = ("x1", "z1", "y1", "x2", "x3")
    for step in (6, 3, 1.5):
        improved = True
        while improved:
            improved = False
            for i, k in enumerate(keys):
                for dv in (-step, step):
                    w = list(v)
                    w[i] = min(R[k][1], max(R[k][0], w[i] + dv))
                    e = cost(w)
                    if e < best[0] - 1e-6:
                        best, v, improved = (e, tuple(w)), w, True
    r1, r2, r3 = rots(*v)
    tip = chain(r1, r2, r3)[-1]
    print(f"THUMB {side} {mode}: x1={v[0]:.0f} z1={v[1]:.0f} y1={v[2]:.0f} x2={v[3]:.0f} x3={v[4]:.0f} "
          f"tip miss {miss(tip) * 1000:.1f} mm cost {best[0]:.1f}", flush=True)
    out = {f"thumb1.{side}": r1, f"thumb2.{side}": r2, f"thumb3.{side}": r3}
    apply_fingers(rig, out)
    update()
    if os.environ.get("THUMB_DEBUG"):
        real = mw @ rig.pose.bones[f"thumb3.{side}"].tail
        print(f"  FK check: model tip {tuple(round(x, 3) for x in tip)} real {tuple(round(x, 3) for x in real)} "
              f"target {tuple(round(x, 3) for x in P)} reach {(P - (mw @ rig.pose.bones[f'thumb1.{side}'].head)).length * 1000:.0f} mm "
              f"of {sum(lens) * 1000:.0f}", flush=True)
    return out


def apply_fingers(rig, grips):
    """Set every finger bone's rotation without a depsgraph update per bone: one update per
    pose is enough (the caller updates), and each update re-evaluates the whole skin on the CPU."""
    axes = {"X": (1, 0, 0), "Y": (0, 1, 0), "Z": (0, 0, 1)}
    for name, rots in grips.items():
        q = Quaternion()
        for axis, deg in rots:
            q = q @ Quaternion(axes[axis], math.radians(deg))
        rig.pose.bones[name].rotation_quaternion = q


def joint(rig, name, end="head"):
    pb = rig.pose.bones[name]
    return rig.matrix_world @ (pb.head if end == "head" else pb.tail)


# ---- timing -----------------------------------------------------------------------------------
def ease(t):
    return 0.5 - 0.5 * math.cos(math.pi * max(0.0, min(1.0, t)))


def unique_phases():
    """31 renders from 0 to 1 - the packager plays them forward then back (60 frames = 3 s).
    A short rest at both ends (the lifter settles before the next rep) and a smooth ease between."""
    hold = 0.07
    return [ease((i / (UNIQUE - 1) - hold) / (1 - 2 * hold)) for i in range(UNIQUE)]


def min_jerk(t):
    """Minimum-jerk profile: starts and stops with zero speed and zero acceleration, the way a human
    reaches (smoother than a cosine, peak speed in the middle)."""
    t = max(0.0, min(1.0, t))
    return t * t * t * (10 - 15 * t + 6 * t * t)


def _flow(x):
    """Movement profile: zero speed only at the very ends, smoothly peaked in between (a blend of
    minimum-jerk and a cosine: no constant-speed stretch, no abrupt start or stop)."""
    x = max(0.0, min(1.0, x))
    return 0.5 * min_jerk(x) + 0.5 * (0.5 - 0.5 * math.cos(math.pi * x))


def rep_phases(eccentric_up=True, n=60, hold0=1, hold1=1, concentric=26):
    """One human rep as n frames (a = 0..1 and back). The lowering (eccentric) phase is slow and
    controlled, the lifting (concentric) phase quicker. There is no frozen pause between the two:
    the movement profile itself slows into the top and the bottom and the next movement grows out
    of that, so the motion flows instead of stop-and-go (at most one still frame at each end).
    eccentric_up: True when a rising from 0 to 1 is the lowering part (squat, bench, lunge)."""
    hold0, hold1 = min(hold0, 1), min(hold1, 1)
    concentric = max(concentric, int(n * 0.43))
    slow = n - hold0 - hold1 - concentric
    t_up, t_down = (slow, concentric) if eccentric_up else (concentric, slow)
    out = [0.0] * hold0
    out += [_flow((i + 1) / t_up) for i in range(t_up)]
    out += [1.0] * hold1
    out += [1.0 - _flow((i + 1) / t_down) for i in range(t_down)]
    return out[:n]


def humanize(rig, t):
    """Small, continuous body motion no real person is without: the chest rises and falls with the
    breath (one breath per 3 s loop), the pelvis shifts weight by a few millimetres and the head
    follows. t = position in the loop, 0..1 (so the loop closes seamlessly)."""
    s = math.sin(2 * math.pi * t)
    c = math.cos(2 * math.pi * t)

    def add(name, axis, deg):
        pb = rig.pose.bones[name]
        v = {"X": (1, 0, 0), "Y": (0, 1, 0), "Z": (0, 0, 1)}[axis]
        pb.rotation_quaternion = pb.rotation_quaternion @ Quaternion(v, math.radians(deg))
    add("chest", "X", 0.7 * s)                    # breathing: ribcage
    add("spine", "X", -0.3 * s)
    add("neck", "X", 0.25 * s)
    add("chest", "Z", 0.5 * c)                    # slow weight shift through the trunk
    add("neck", "Z", -0.3 * c)
    pel = rig.pose.bones["pelvis"]
    pel.location = (0.003 * c, pel.location[1], pel.location[2])
    update()


def setup_tension(max_bulge=0.0055):
    """Muscle tension: the highlighted (working) muscle gets a displace modifier along the skin
    normal, weighted by the muscle mask. tension(amount) then swells it up to ~5 mm."""
    import numpy as np
    b = body()
    me = b.data
    n = len(me.vertices)
    hl = np.empty(n, np.float32)
    me.attributes["hl"].data.foreach_get("value", hl)
    vg = b.vertex_groups.get("tension") or b.vertex_groups.new(name="tension")
    for i in np.nonzero(hl > 0.02)[0].tolist():
        vg.add([i], float(hl[i]), "REPLACE")
    m = b.modifiers.get("Tension") or b.modifiers.new("Tension", "DISPLACE")
    m.vertex_group, m.direction, m.mid_level, m.strength = "tension", "NORMAL", 0.0, 0.0
    m.show_viewport, m.show_render = False, True     # render only (the checks stay fast)
    b["max_bulge"] = max_bulge


def setup_squash():
    """Soft-tissue correction: when the hip flexes the glutes compress and flatten instead of
    ballooning backwards. A displace modifier along the skin normal, weighted over the buttock
    region (a smooth bell), driven by hip flexion in hip_squash()."""
    import numpy as np
    b = body()
    me = b.data
    n = len(me.vertices)
    co = np.empty(n * 3, np.float32)
    me.vertices.foreach_get("co", co)
    co = co.reshape(n, 3)
    x, y, z = np.abs(co[:, 0]), co[:, 1], co[:, 2]
    w = (np.clip(1 - np.maximum(x - 0.06, 0) / 0.12, 0, 1) * np.clip((y + 0.02) / 0.06, 0, 1)
         * np.clip(1 - np.abs(z - 0.865) / 0.11, 0, 1))
    vg = b.vertex_groups.get("squash") or b.vertex_groups.new(name="squash")
    for i in np.nonzero(w > 0.02)[0].tolist():
        vg.add([i], float(w[i] ** 0.8), "REPLACE")
    # soften the buttock / hip region: relaxes the sharp creases the bent hip leaves in the skin
    sm = b.modifiers.get("SoftGlute") or b.modifiers.new("SoftGlute", "SMOOTH")
    sm.vertex_group, sm.factor, sm.iterations = "squash", 1.0, 22
    sm.show_viewport, sm.show_render = False, True
    m = b.modifiers.get("Squash") or b.modifiers.new("Squash", "DISPLACE")
    m.vertex_group, m.direction, m.mid_level, m.strength = "squash", "NORMAL", 0.0, 0.0
    m.show_viewport, m.show_render = False, True


def setup_elbow_smooth(rig, rad0=0.055, rad1=0.10, iterations=12):
    """Relax the crease where the upper arm meets the forearm when the elbow bends (the skinning leaves a
    hard step there): a Smooth modifier weighted to the skin around each elbow joint. Render only."""
    import numpy as np
    b = body()
    me = b.data
    n = len(me.vertices)
    co = np.empty(n * 3, np.float32)
    me.vertices.foreach_get("co", co)
    co = co.reshape(n, 3)
    w = np.zeros(n, np.float32)
    for s in "LR":
        e = np.array(rig.data.bones[f"forearm.{s}"].head_local, np.float32)
        d = np.linalg.norm(co - e, axis=1)
        t = np.clip((d - rad0) / (rad1 - rad0), 0, 1)
        w = np.maximum(w, 1 - t * t * (3 - 2 * t))
    vg = b.vertex_groups.get("elbow") or b.vertex_groups.new(name="elbow")
    for i in np.nonzero(w > 0.01)[0].tolist():
        vg.add([i], float(w[i]), "REPLACE")
    m = b.modifiers.get("ElbowSmooth") or b.modifiers.new("ElbowSmooth", "SMOOTH")
    m.factor, m.iterations, m.vertex_group = 1.0, iterations, "elbow"
    m.show_viewport, m.show_render = False, True


def setup_collision(rig, r0=0.100, r1=0.066):
    """Soft body against the thighs: invisible cones follow each thigh bone and a Shrinkwrap (outside
    only) pushes the belly / hip skin out of them, so a deep hinge squashes the stomach against the
    thighs instead of letting it pass through. Render-only modifiers."""
    import bmesh
    import numpy as np
    b = body()
    me = b.data
    n = len(me.vertices)
    vg = b.vertex_groups.get("belly") or b.vertex_groups.new(name="belly")
    gi = {g.name: g.index for g in b.vertex_groups}
    w = np.zeros(n, np.float32)
    for v in me.vertices:
        t = 0.0
        for g in v.groups:
            if g.group in (gi["pelvis"], gi["spine"]):
                t += g.weight
        fy = max(0.0, min(1.0, (-v.co.y - 0.02) / 0.05))          # front of the body only (belly, groin), never the buttocks
        w[v.index] = min(1.0, t) * fy
    for i in np.nonzero(w > 0.05)[0].tolist():
        vg.add([i], float(w[i]), "REPLACE")
    for s in "LR":
        bone = rig.data.bones[f"thigh.{s}"]
        L = bone.length
        bm = bmesh.new()
        bmesh.ops.create_cone(bm, cap_ends=True, segments=24, radius1=r0, radius2=r1, depth=L * 0.8)
        bmesh.ops.rotate(bm, verts=bm.verts, matrix=__import__("mathutils").Matrix.Rotation(math.pi / 2, 3, "X"), space=__import__("mathutils").Matrix())
        bmesh.ops.translate(bm, verts=bm.verts, vec=(0, L * 0.6, 0))
        mesh = bpy.data.meshes.new(f"ThighProxy.{s}")
        bm.to_mesh(mesh)
        bm.free()
        ob = bpy.data.objects.new(f"ThighProxy.{s}", mesh)
        bpy.context.collection.objects.link(ob)
        ob.parent, ob.parent_type, ob.parent_bone = rig, "BONE", f"thigh.{s}"
        ob.matrix_parent_inverse = __import__("mathutils").Matrix.Translation((0, -L, 0)) if False else ob.matrix_parent_inverse
        ob.hide_render = True
        ob.hide_viewport = True
        m = b.modifiers.get(f"Collide_{s}") or b.modifiers.new(f"Collide_{s}", "SHRINKWRAP")
        m.target, m.wrap_method, m.wrap_mode = ob, "NEAREST_SURFACEPOINT", "OUTSIDE_SURFACE"
        m.offset, m.vertex_group = 0.004, "belly"
        m.show_viewport, m.show_render = False, True


def auto_volume(mod, st, rig):
    """Volume-preserving skin balloons the lats and ribs when an arm goes overhead: switch it off for
    clips where an upper arm rises above ~115 deg from hanging."""
    top = 0.0
    for a in (0.0, 0.25, 0.5, 0.75, 1.0):
        mod.pose(st, a)
        for s in "LR":
            u = (joint(rig, f"upperarm.{s}", "tail") - joint(rig, f"upperarm.{s}")).normalized()
            top = max(top, math.degrees(u.angle(V((0, 0, -1)))))
    on = top < 115.0
    if getattr(mod, "FORCE_VOLUME", None) is not None:
        on = bool(mod.FORCE_VOLUME)                      # an exercise can insist (the crunch armpit folds without it)
    for m in body().modifiers:
        if m.type == "ARMATURE":
            m.use_deform_preserve_volume = on
    return top


def hip_squash(rig, max_squash=0.036):
    """Flatten the glutes by up to 2 cm as the hips bend past ~20 deg of flexion (full at ~110)."""
    b = body()
    m = b.modifiers.get("Squash")
    if m is None:
        return
    flex = max(-joints.angles(rig.pose.bones["thigh.L"])[0], -joints.angles(rig.pose.bones["thigh.R"])[0], 0.0)
    m.strength = -max_squash * max(0.0, min(1.0, (flex - 20.0) / 105.0))


FLEX = {   # muscle mask -> max swelling in metres: the muscle's own joint decides how hard it works
    "biceps": 0.0075, "quadriceps": 0.0065, "hamstrings": 0.0055, "calves": 0.0050, "glutes": 0.0050}


def setup_flex():
    """Every major muscle that moves with a joint swells with that joint (not only the highlighted
    one): biceps with elbow flexion, quads with knee flexion, hamstrings with hip flexion."""
    import numpy as np
    b = body()
    me = b.data
    n = len(me.vertices)
    for g in FLEX:
        a = me.attributes.get(f"m_{g}")
        if a is None:
            continue
        w = np.empty(n, np.float32)
        a.data.foreach_get("value", w)
        vg = b.vertex_groups.get(f"flex_{g}") or b.vertex_groups.new(name=f"flex_{g}")
        for i in np.nonzero(w > 0.02)[0].tolist():
            vg.add([i], float(w[i]), "REPLACE")
        m = b.modifiers.get(f"Flex_{g}") or b.modifiers.new(f"Flex_{g}", "DISPLACE")
        m.vertex_group, m.direction, m.mid_level, m.strength = f"flex_{g}", "NORMAL", 0.0, 0.0
        m.show_viewport, m.show_render = False, True


def flex(rig):
    """Drive the swelling from the current joint angles."""
    b = body()
    clamp = lambda v: max(0.0, min(1.0, v))
    ang = lambda n: joints.angles(rig.pose.bones[n])[0]
    act = {"biceps": clamp(max(-ang("forearm.L"), -ang("forearm.R")) / 140.0),
           "quadriceps": clamp(max(ang("shin.L"), ang("shin.R")) / 110.0),
           "hamstrings": clamp((max(-ang("thigh.L"), -ang("thigh.R")) - 20.0) / 90.0),
           "calves": clamp(max(ang("shin.L"), ang("shin.R")) / 140.0 * 0.5),
           "glutes": clamp((max(-ang("thigh.L"), -ang("thigh.R")) - 20.0) / 40.0) * (1.0 - clamp((max(-ang("thigh.L"), -ang("thigh.R")) - 60.0) / 50.0)) * 0.6}
    for g, top in FLEX.items():
        m = b.modifiers.get(f"Flex_{g}")
        if m is not None:
            m.strength = top * act[g] ** 1.2



def effort(a, eccentric_up=True):
    """How hard the working muscle is working at phase a (0..1): the load is felt most where the
    muscle is stretched under it (lowering) or pushing through the middle of the lift."""
    if eccentric_up:
        return 0.25 + 0.75 * (max(0.0, min(1.0, a)) ** 1.3)
    return 0.25 + 0.75 * math.sin(math.pi * max(0.0, min(1.0, a))) ** 0.8


def tension(rig, amount, t):
    """Apply muscle tension for effort `amount` (0..1) at loop position t: swell the working muscle
    and add a faint effort tremor (a few periodic micro-oscillations) in the trunk and shoulders."""
    b = body()
    m = b.modifiers.get("Tension")
    if m is not None:
        m.strength = b.get("max_bulge", 0.0055) * (amount ** 1.2)
    k = 0.0                                                    # effort tremor removed: it read as a fake vibration
    if k > 0:
        tr = k * k
        for name, axis, deg, cyc, ph in (("chest", "X", 0.30, 7, 0.0), ("chest", "Z", 0.25, 11, 1.3),
                                         ("spine", "Z", 0.25, 9, 2.1), ("neck", "X", 0.20, 13, 0.6),
                                         ("clavicle.L", "Y", 0.35, 8, 0.9), ("clavicle.R", "Y", 0.35, 10, 2.6)):
            pb = rig.pose.bones[name]
            v = {"X": (1, 0, 0), "Y": (0, 1, 0), "Z": (0, 0, 1)}[axis]
            pb.rotation_quaternion = pb.rotation_quaternion @ Quaternion(v, math.radians(deg * tr * math.sin(2 * math.pi * (cyc * t) + ph)))
        update()


def render_unique(slug, set_pose, first=1, last=UNIQUE):
    out = f"{A}/output/{slug}/frames"
    os.makedirs(out, exist_ok=True)
    sc = bpy.context.scene
    for i, a in enumerate(unique_phases(), start=1):
        if i < first or i > last:
            continue
        set_pose(a)
        sc.render.filepath = f"{out}/{i:04d}.png"
        bpy.ops.render.render(write_still=True)


def fit_camera(mod, st, rig, target, azimuth, elevation, distance, lens, phases, margin=0.05):
    """Pull the camera back until everything in the scene (body, loads, equipment) stays inside the
    frame, with a margin, in every sampled phase - no clip is ever cropped at the frame edge."""
    from bpy_extras.object_utils import world_to_camera_view
    from mathutils import Vector as Vc
    for _ in range(14):
        cam = camera(target, azimuth, elevation, distance, lens)
        worst = 0.0
        for a in phases:
            mod.pose(st, a)
            settle(rig)
            dg = bpy.context.evaluated_depsgraph_get()
            for o in bpy.context.scene.objects:
                if o.type != "MESH" or o.hide_render:
                    continue
                oe = o.evaluated_get(dg)
                for c in oe.bound_box:
                    p = world_to_camera_view(bpy.context.scene, cam, oe.matrix_world @ Vc(c))
                    worst = max(worst, margin - p.x, p.x - (1 - margin), margin - p.y, p.y - (1 - margin))
        if worst <= 0:
            break
        distance *= 1.0 + min(0.35, worst * 1.6 + 0.03)
    return distance


def camera(target, azimuth, elevation, distance, lens=60):
    for o in [o for o in bpy.data.objects if o.type == "CAMERA"]:
        bpy.data.objects.remove(o)
    return style.camera(target=target, azimuth=azimuth, elevation=elevation, distance=distance, lens=lens)
