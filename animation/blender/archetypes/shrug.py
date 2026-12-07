"""Shrugs (dumbbells / kettlebells at the sides, barbell or EZ bar in front or behind the back).
Standing tall, arms long and straight; only the shoulder girdle moves: straight up toward the ears,
no rolling. a = 0 shoulders down, a = 1 shoulders up.
Spec params: raise_deg.
"""
import math

from mathutils import Vector

import exlib as X

V = Vector
DEFAULTS = dict(raise_deg=24.0, thumb="wrapped")
ECCENTRIC_UP = False          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, 0.0, 1.05], azimuth=-32, elevation=8, distance=3.9, lens=55)


def build(spec, rig):
    P = {**DEFAULTS, **spec.get("params", {})}
    X.update()
    kind = X.load_kind(spec)
    bar = kind in ("barbell", "ez_bar")
    st = {"rig": rig, "P": P, "kind": kind, "bar": bar, "behind": "behind-the-back" in spec["id"],
          "loads": X.spawn_load(kind, 1 if bar else 2) if kind else [],
          "arm": rig.data.bones["upperarm.L"].length + rig.data.bones["forearm.L"].length}
    st["T"] = X.add_ik(rig)
    X.plant_feet(rig, st["T"])
    for s, sx in (("L", 1), ("R", -1)):
        st["T"][f"elbow.{s}"].location = V((sx * 0.45, 0.35, 1.0))
    _body(st, 0.5)
    X.calibrate_poles(rig, st["T"])
    _body(st, 0.5)
    st["grips"] = {}
    for s in st["grip"]:
        c, axis = st["grip"][s]
        st["grips"].update(X.fit_fingers(rig, s, c, axis, X.GRIP_R.get(kind, 0.0145), P["thumb"]))
    return st


def _body(st, a):
    rig, T, P = st["rig"], st["T"], st["P"]
    for pb in rig.pose.bones:
        if not pb.name.startswith(("index", "middle", "ring", "pinky", "thumb")):
            pb.rotation_quaternion = (1, 0, 0, 0)
    deg = P["raise_deg"] * X.ease(a)
    rig["clav_raise"] = deg                              # applied by X.settle (shoulders up)
    X.update()
    rise = 0.15 * math.sin(math.radians(deg))
    r = X.GRIP_R.get(st["kind"], 0.0145)
    st["grip"] = {}
    for s, sx in (("L", 1), ("R", -1)):
        if st["bar"]:
            y = 0.11 if st["behind"] else -0.10
            c, hm = X.hang_at_side(rig, s, sx, st["arm"], r, out=0.06, rise=rise, y=y, axis=(-sx, 0, 0))
            st["grip"][s] = (c, V((1, 0, 0)))
        else:
            c, hm = X.hang_at_side(rig, s, sx, st["arm"], r, out=0.10, rise=rise)
            st["grip"][s] = (c, V((0, 1, 0)))
        X.set_hand(T, s, hm)
    if st["loads"]:
        if st["bar"]:
            X.place_load(st["loads"][0], (st["grip"]["L"][0] + st["grip"]["R"][0]) / 2, (1, 0, 0))
        else:
            for o, s in zip(st["loads"], ("L", "R")):
                X.place_load(o, st["grip"][s][0], st["grip"][s][1])
    X.update()


def pose(st, a):
    _body(st, a)
    X.apply_fingers(st["rig"], st["grips"])
    X.update()
