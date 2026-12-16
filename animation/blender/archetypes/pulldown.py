"""Pulldown (lat pulldown family): seated facing the stack, thighs under the knee roller, overhand
grip on the bar; the bar travels from arms-extended overhead to the upper chest with a slight lean
back. The machine is assembled with moving parts: the cable runs over both pulleys and the
selected plates rise exactly as far as the bar comes down (1:1 cable), the plates below the pin
stay put. a = 0 arms extended, a = 1 bar at the upper chest.

Spec params (defaults = Lat Pulldown): grip_x, bar_top, bar_bottom, lean_start, lean_add, pin_plate,
foot, toe_out, knee_pole, elbow_pole, handle_radius.
"""
import math

import bpy
from mathutils import Matrix, Vector

import equipment as EQ
import exlib as X

V = Vector
TOWER = V((0.0, -0.72, 0.0))                 # stack in front of the user (user faces -Y)
SEAT = V((0.0, 0.15, 0.47))
FRONT_PULLEY = V((0.0, 0.02, 2.30))
ROLLER = V((0.0, -0.03, 0.655))
DEFAULTS = dict(thumb="wrapped", seat="palm", wrist_ext=25.0, grip_x=0.40, bar_top=[0.0, 0.10, 1.58], bar_bottom=[0.0, 0.03, 1.13], lean_start=6.0,
                lean_add=10.0, pin_plate=5, foot=[0.15, -0.27, 0.078], toe_out=8.0,
                knee_pole=[0.20, -0.80, 0.60], elbow_pole=[0.65, 0.35, 0.80], handle_radius=0.017,
                forearm_dir=[0, 0.05, 1])
ECCENTRIC_UP = False          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, -0.20, 1.12], azimuth=148, elevation=12, distance=5.2, lens=55)


def _p(spec):
    return {**DEFAULTS, **spec.get("params", {})}


def build_machine(P):
    """Static frame + moving groups (bar, selected plates) built from the equipment kit."""
    parts = EQ.stack_tower(TOWER.x, TOWER.y, 2.2, 0.36, 0.22)
    pin_z = 0.05 + 0.05 / 2 + P["pin_plate"] * 0.05
    moving, static = [], []
    for o in parts:
        cs = [o.matrix_world @ v.co for v in o.data.vertices]
        zmin, zmax = min(c.z for c in cs), max(c.z for c in cs)
        tall = zmax - zmin > 0.2
        near_stack = all(abs(c.x - TOWER.x) < 0.3 and abs(c.y - TOWER.y) < 0.25 for c in cs)
        if not tall and near_stack and zmin >= pin_z - 0.03 and zmax < 1.4:
            moving.append(o)              # selected plates, their pin holes, top plate, pin + knob
        elif tall and zmax - zmin < 2.0 and abs(zmin - 0.82) < 0.06:
            bpy.data.objects.remove(o)    # the old lift cable: rebuilt every frame
        else:
            static.append(o)
    tower_pulley_z = 2.2 - 0.09
    static += [
        EQ.beam((0, TOWER.y, 2.2), (0, FRONT_PULLEY.y, 2.36), 0.08),               # boom
        EQ.pulley(FRONT_PULLEY, (1, 0, 0), 0.05),
        EQ.beam((0, TOWER.y, 0.05), (0, SEAT.y + 0.2, 0.05), 0.08),                  # base rail
        EQ.beam((-0.25, SEAT.y + 0.2, 0.04), (0.25, SEAT.y + 0.2, 0.04), 0.07, 0.06),
        EQ.beam((0, SEAT.y, 0.05), (0, SEAT.y, 0.43), 0.07),                         # seat post
        EQ.seat(SEAT, 0.40, 0.36),
        EQ.beam((0, ROLLER.y, 0.05), (0, ROLLER.y, ROLLER.z - 0.04), 0.05),          # roller post
        EQ.tube(ROLLER + V((-0.21, 0, 0)), ROLLER + V((0.21, 0, 0)), 0.05, "pad"),   # knee roller
        EQ.tube((0, TOWER.y + 0.05, tower_pulley_z + 0.05), FRONT_PULLEY + V((0, -0.05, 0.05)), 0.004,
                "steel"),                                                            # cable along the boom
    ]
    EQ.assemble("lat_pulldown_frame", static, origin="keep")
    stack = EQ.assemble("lat_pulldown_stack", moving, origin="keep")
    bar = EQ.att_lat_bar("lat_bar")              # origin = bar centre
    return stack, bar, tower_pulley_z


def bar_point(P, a):
    return V(P["bar_top"]).lerp(V(P["bar_bottom"]), a)


def grip_on_bar(P, centre, sx):
    """Point and direction of the bar's angled end where the hand sits (bar shape from att_lat_bar)."""
    p0, p1 = V((sx * 0.45, 0, -0.01)), V((sx * 0.6, 0, -0.06))
    t = (P["grip_x"] - 0.45) / 0.15
    return centre + p0.lerp(p1, t), (p1 - p0).normalized()


def snap_to_bar(st, P):
    """Offset from the formula grip point to the real handle axis of the bar mesh, found by fitting
    a circle to the bar's vertices around the hand (the bar only translates, so one offset per
    hand holds for every frame). Also stores the measured handle radius."""
    X.update()
    bar = st["bar"]
    be = bar.evaluated_get(bpy.context.evaluated_depsgraph_get())
    mw = be.matrix_world
    verts = [mw @ v.co for v in be.data.vertices]
    fix = {}
    for s, sx in (("L", 1), ("R", -1)):
        p, axis = grip_on_bar(P, bar_point(P, 0.5), sx)
        ring = [v for v in verts if abs((v - p).dot(axis)) < 0.02 and ((v - p) - axis * (v - p).dot(axis)).length < 0.05]
        ring = [v - axis * (v - p).dot(axis) for v in ring]              # into the plane through p
        centre = sum(ring, V((0, 0, 0))) / len(ring)
        radius = max((v - centre).length for v in ring)                 # outer skin (the foam grip)
        fix[s] = centre - p
        P["handle_radius"] = radius
        print(f"GRIP SNAP {s}: {fix[s].length * 1000:.1f} mm, handle radius {radius * 1000:.1f} mm ({len(ring)} verts)", flush=True)
    return fix


def build(spec, rig):
    P = _p(spec)
    stack, bar, tpz = build_machine(P)
    T = X.add_ik(rig)
    rest_foot = {s: rig.data.bones[f"foot.{s}"].matrix_local.to_3x3() for s in "LR"}
    for s, sx in (("L", 1), ("R", -1)):
        m = (Matrix.Rotation(math.radians(P["toe_out"] * sx), 3, "Z") @ rest_foot[s]).to_4x4()
        f, k, e = P["foot"], P["knee_pole"], P["elbow_pole"]
        m.translation = V((sx * f[0], f[1], f[2]))
        T[f"foot.{s}"].matrix_world = m
        T[f"knee.{s}"].location = V((sx * k[0], k[1], k[2]))
        T[f"elbow.{s}"].location = V((sx * e[0], e[1], e[2]))   # elbows out, down and back
    st = {"rig": rig, "T": T, "bar": bar, "stack": stack, "tpz": tpz, "cables": [], "P": P,
          "pelvis_rest": rig.data.bones["pelvis"].matrix_local.copy()}
    st["fix"] = {}
    _body(st, 0.5)
    st["fix"] = snap_to_bar(st, P)
    _body(st, 0.5)
    X.calibrate_poles(rig, T)
    _body(st, 0.5)
    st["grips"] = {}
    for s, sx in (("L", 1), ("R", -1)):
        p, axis = grip_on_bar(P, bar_point(P, 0.5), sx)
        p = p + st["fix"][s]
        st["grips"].update(X.fit_fingers(rig, s, p, axis, P["handle_radius"], P["thumb"]))
    return st


def _body(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    pr = st["pelvis_rest"]
    lean = math.radians(-(P["lean_start"] + P["lean_add"] * a))      # lean back while pulling
    m = Matrix.Rotation(lean, 4, "X") @ pr.to_3x3().to_4x4()
    m.translation = pr.translation + V((0, 0.175, -0.285))           # seated: hips on the seat
    rig.pose.bones["pelvis"].matrix = m
    X.update()
    X.pose.set_local(rig.pose.bones["chest"], ("X", -4 * a))         # chest up into the bar
    X.pose.set_local(rig.pose.bones["neck"], ("X", 10 + 6 * a))       # head back out of the bar's path
    X.update()
    c = bar_point(P, a)
    st["bar"].location = c
    for s, sx in (("L", 1), ("R", -1)):
        p, axis = grip_on_bar(P, c, sx)
        p = p + st["fix"].get(s, V((0, 0, 0)))
        fdir = V(P["forearm_dir"])
        if a > 0.05:                                          # the real slope of the forearm (elbows flare), not straight up
            fdir = (p - X.joint(rig, f"forearm.{s}")).normalized()
        hm = X.hand_on_bar(rig, s, p, -axis, fdir, seat=P["seat"], ext=P["wrist_ext"],
                           radius=P["handle_radius"])        # index finger toward the centre
        X.set_hand(T, s, hm)
    # physics: the cable is inextensible - whatever the bar comes down, the selected plates go up
    lift = (bar_point(P, 0.0) - c).length
    st["stack"].location = (0, 0, lift)
    for o in st["cables"]:
        bpy.data.objects.remove(o)
    top_plate_z = 0.05 + 14 * 0.05 + 0.03 + lift
    st["cables"] = [
        EQ.tube((0, TOWER.y, top_plate_z), (0, TOWER.y, st["tpz"] - 0.045), 0.0035, "steel"),  # stack -> pulley
        EQ.tube(FRONT_PULLEY + V((0, 0.0, -0.05)), c + V((0, 0, 0.05)), 0.004, "steel"),     # pulley -> bar
    ]
    X.update()


def pose(st, a):
    _body(st, a)
    X.apply_fingers(st["rig"], st["grips"])
    X.update()
