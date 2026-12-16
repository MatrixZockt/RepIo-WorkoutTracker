"""Lateral and front raises (dumbbells, barbell / EZ front raise, bodyweight). Standing tall,
knees soft. a = 0 arms down, a = 1 arms at shoulder height.

Physics (plan/biomechanics.md): lateral raise in the scapular plane (arms ~15 deg forward of the
side), elbows softly bent, palms down at the top, arm stops at shoulder height; front raise
straight forward to shoulder height, palms down. No swing, torso still.
Spec params: top_deg, scap_deg, bend.
"""
import math

from mathutils import Vector

import exlib as X

V = Vector
DEFAULTS = dict(top_deg=86.0, scap_deg=18.0, bend=0.95, thumb="wrapped")
ECCENTRIC_UP = False          # a rising 0 -> 1 is the lowering (slow) part
CAMERA = dict(target=[0, 0.0, 1.10], azimuth=-28, elevation=8, distance=4.2, lens=55)


def _p(spec):
    P = {**DEFAULTS, **spec.get("params", {})}
    P["front"] = "front-raise" in spec["id"]
    return P


def build(spec, rig):
    P = _p(spec)
    X.update()
    kind = X.load_kind(spec)
    bar = kind in ("barbell", "ez_bar")
    st = {"rig": rig, "P": P, "kind": kind, "bar": bar,
          "loads": X.spawn_load(kind, 1 if bar else 2) if kind else [],
          "arm": rig.data.bones["upperarm.L"].length + rig.data.bones["forearm.L"].length}
    st["T"] = X.add_ik(rig)
    X.plant_feet(rig, st["T"])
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
    X.update()
    start = 18.0 if P["front"] else 13.0                 # loads start just clear of the thighs
    th = math.radians(start + (P["top_deg"] - start) * X.ease(a))
    r = X.GRIP_R.get(st["kind"], 0.0145)
    st["grip"] = {}
    for s, sx in (("L", 1), ("R", -1)):
        sh = X.joint(rig, f"upperarm.{s}")
        if P["front"]:
            half = 0.20 if st["bar"] else 0.0
            d = V((sx * (0.30 if not st["bar"] else 0.05), -math.sin(th) - (0.30 * max(0.0, 1.0 - math.degrees(th) / 25.0) if st["bar"] else 0.0), -math.cos(th))).normalized()   # hanging bar rests in front of the thighs
            axis, idx = V((1, 0, 0)), V((-sx, 0, 0))     # palms down
        else:
            ps = math.radians(P["scap_deg"])
            d = V((sx * math.sin(th) * math.cos(ps), -math.sin(th) * math.sin(ps) - 0.05, -math.cos(th))).normalized()
            axis, idx = V((0, 1, 0)), V((0, -1, 0))      # neutral at the bottom, palms down at the top
        c = sh + d * st["arm"] * P["bend"]
        if P["front"] and st["bar"]:
            c.x = sx * 0.20
        hm = X.hand_on_bar(rig, s, c, idx, d, radius=r)
        for _ in range(2):                               # wrist on the arm line
            c = c + ((sh + d * st["arm"] * P["bend"]) - hm.translation)
            hm = X.hand_on_bar(rig, s, c, idx, d, radius=r)
        X.set_hand(T, s, hm)
        # soft bend: lateral raise elbow up and back, front raise elbow out to the side
        T[f"elbow.{s}"].location = sh + d * 0.30 + (V((sx * 0.30, 0.0, 0.0)) if P["front"] else V((0, 0.12, 0.25)))
        st["grip"][s] = (c, axis)
    if st["loads"]:
        if st["bar"]:
            X.place_load(st["loads"][0], (st["grip"]["L"][0] + st["grip"]["R"][0]) / 2, (1, 0, 0))
        else:
            for o, s in zip(st["loads"], ("L", "R")):
                X.place_load(o, st["grip"][s][0], st["grip"][s][1])
    X.update()


def pose(st, a):
    _body(st, a)
    if st.get("grips"):
        X.apply_fingers(st["rig"], st["grips"])
    X.update()
