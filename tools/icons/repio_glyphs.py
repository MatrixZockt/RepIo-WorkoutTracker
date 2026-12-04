"""RepIo's muscle-group and gym-machine glyphs, built from geometry (see glyph_kit.py).

    python3 tools/icons/repio_glyphs.py --out composeApp/src/main/res/drawable --svg /tmp/glyphs

MUSCLES (owner, 2026-11-12: "use the correct muscles"): each glyph is a body region drawn as an
outline with the TARGET muscles as solid fills shaped like the real muscle - the muscle-map
convention of training apps. The anatomy:
  chest      pectoralis major, both heads as one fan from sternum to the armpit
  back       trapezius (the kite from the neck to mid-back) and latissimus dorsi (the V wings)
  shoulders  deltoid caps over the shoulder joint, front view
  arms       biceps brachii on a flexed arm
  core       rectus abdominis (three pairs of segments either side of the linea alba)
             and the external obliques at the flanks
  legs       quadriceps on both thighs, front view; calves left as outline
MACHINES (owner, 2026-11-12: "make sure that the icon truly matches the shape"): a side or
front pictogram of the machine with a figure in its working position, proportions taken from
commercial selectorized units (seat ~45 cm, frame ~210 cm, sled 45 deg) and scaled to the box.
The figure is cut free from the machine by a clear gap so the two stay readable at 22dp.
"""
import argparse, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from glyph_kit import *  # noqa

GLYPHS = {}

def glyph(name, comment):
    def deco(fn):
        GLYPHS[name] = (comment, fn)
        return fn
    return deco

# ============================================================================ MUSCLES
#
# Owner, 2026-11-12: "use the old ones that are still in the app ... and simply remake those so
# that they don't look so extremely detailed and thin with the lines. But they have the same
# thickness and design as the body weight icon". So each glyph is the OWNER'S OWN PLATE
# (evidence/muscle-icons-2026-10-13/refs/), redrawn - not traced - as a bold line icon: the
# 2-unit Material stroke with round caps, single ink, and only the lines that carry the meaning.
# The plates' hatching, double contours and small anatomy marks are dropped; a 22dp chip cannot
# show them and they are what made the traced set read as thin and busy.

FIT = 0.92   # the plates fill their whole square; this keeps a 2-unit stroke off the box edge

def plate(*segments):
    """Strokes along each segment (smooth when it has 3+ points), fitted into the box."""
    w = W / FIT   # drawn so the FITTED stroke is exactly the Material 2 units
    g = unary_union([stroke(*seg, w=w) if len(seg) > 2 else stroke(*seg, w=w, smooth_curve=False) for seg in segments])
    return affinity.scale(g, FIT, FIT, origin=(12, 12))

def sharp(*pts):
    """A polyline with SHARP corners: straight runs, no curve to overshoot the corner."""
    return [[a, b] for a, b in zip(pts, pts[1:])]

def sym(*pts):
    """A segment and its mirror across the centre line."""
    return [list(pts), [(24 - x, y) for x, y in pts]]

def torso_frame():
    """The plates' shared torso: neck stump, trapezius to the shoulder cap, the arm's edge, the
    flank down to the waistband - read off korperteil.png / body-part.png on a 24 grid."""
    return [*sharp((9.6, 4.0), (9.6, 2.0), (14.4, 2.0), (14.4, 4.0)),
            *sym((9.6, 3.2), (6.4, 4.6), (4.0, 4.8), (2.2, 6.4)),
            *sym((1.8, 14.8), (4.2, 13.6), (5.0, 18.0), (6.0, 22.0)),
            [(6.0, 22.0), (18.0, 22.0)]]

@glyph("ic_muscle_chest", "Chest: the owner's front-torso plate (korperteil.png) redrawn bold at the Material 2-unit weight - neck, trapezius, shoulder caps, the pectorals' lower line meeting at the sternum, the flanks and waist. The plate's abdominal and clavicle marks are dropped for the 22dp chip.")
def chest():
    pecs = [(5.0, 11.6), (6.8, 13.0), (10.6, 13.0), (12.0, 10.0), (13.4, 13.0), (17.2, 13.0), (19.0, 11.6)]
    return plate(*torso_frame(), pecs)

@glyph("ic_muscle_back", "Back: the owner's rear-torso plate (body-part.png) redrawn bold at the Material 2-unit weight - neck, trapezius, shoulder caps, the inner edge of each shoulder blade, the dashed spine, the flanks and waist.")
def back():
    blades = sym((10.2, 8.0), (9.4, 10.0), (7.4, 11.0))
    spine = [[(12.0, 11.2), (12.0, 14.2)], [(12.0, 17.0), (12.0, 22.0)]]
    return plate(*torso_frame(), *blades, *spine)

@glyph("ic_muscle_core", "Core: the owner's abdomen plate (abs.png) redrawn bold at the Material 2-unit weight - the trunk from the ribs to the hips, the line under the chest, the linea alba and two rows of the six-pack.")
def core():
    sides = sym((1.4, 1.0), (2.8, 4.6), (3.4, 10.0), (3.0, 17.0), (2.2, 22.6))
    ribs = sym((2.8, 4.6), (5.6, 6.4), (10.4, 6.0), (12.0, 4.6))
    rows = [[(5.4, 9.0), (7.2, 11.6), (10.4, 11.4), (12.0, 10.8), (13.6, 11.4), (16.8, 11.6), (18.6, 9.0)],
            [(5.8, 13.4), (7.6, 16.2), (10.4, 16.0), (12.0, 15.4), (13.6, 16.0), (16.4, 16.2), (18.2, 13.4)]]
    return plate(*sides, *ribs, [(2.2, 22.6), (21.8, 22.6)], [(12.0, 7.8), (12.0, 20.6)], *rows)

@glyph("ic_muscle_arms", "Arms: the owner's flexed-arm plate (muskel.png) redrawn bold at the Material 2-unit weight - the arm's outer line from the fist over the shoulder and under the arm, the forearm and fist, the top of the biceps and the crease beneath it.")
def arms():
    outer = [(15.4, 0.9), (10.4, 1.4), (8.4, 2.8), (5.8, 7.0), (2.6, 12.6), (0.9, 17.4), (1.2, 19.6),
             (4.0, 20.6), (7.4, 21.2), (11.6, 22.8), (15.8, 23.0), (20.0, 22.0), (22.4, 20.8)]
    fist = [(10.4, 10.6), (11.6, 4.4), (15.0, 5.4), (16.6, 4.4), (16.4, 1.8), (15.4, 0.9)]
    biceps = [(8.2, 16.4), (10.8, 13.2), (14.4, 11.8), (18.4, 13.4), (20.6, 12.4), (23.0, 12.0)]
    crease = [(13.2, 19.8), (16.4, 20.2), (19.6, 18.6)]
    return plate(outer, fist, biceps, crease)

@glyph("ic_muscle_legs", "Legs: the owner's leg plate (bein.png) redrawn bold at the Material 2-unit weight - the thigh coming in level, the knee, the shin down to the foot, the calf back up to the knee and the thigh's underside.")
def legs():
    # Owner, 2026-11-12: the same design, the leg itself "slightly thicker" - and then "the shape
    # needs to stay the same", because straightening the lines to thicken it made a block. So the
    # plate's curves are kept and only filled out: the shin front still bows and tapers to the
    # ankle, the calf still swells high and narrows into the Achilles, the thigh's underside still
    # curves up into the back of the knee. The line weight is unchanged.
    front = [(1.0, 1.4), (13.8, 1.4), (16.2, 2.8), (17.2, 5.2), (17.4, 9.4), (17.0, 13.6), (16.6, 17.2),
             (17.6, 18.9), (20.8, 20.2), (22.6, 20.8), (22.4, 22.4), (17.0, 22.4), (13.6, 22.6),
             (12.4, 21.4), (12.6, 18.6), (12.0, 15.6), (10.8, 12.8), (10.6, 10.4), (11.4, 8.2)]
    under = [(11.4, 8.2), (7.0, 9.4), (1.0, 9.8)]
    return plate(front, under)

@glyph("ic_muscle_shoulders", "Shoulders: the owner's shoulder plate (schultern.png) redrawn bold at the Material 2-unit weight - the neck and torso block, the trapezius running down from the neck into the rounded deltoid, the clavicle line across the shoulder and the base line.")
def shoulders():
    neck = sharp((15.4, 10.0), (15.4, 1.4), (22.6, 1.4), (22.6, 22.6))
    dome = [(1.2, 22.6), (1.4, 19.0), (3.4, 15.4), (6.4, 13.2), (10.2, 12.4), (15.4, 9.6)]
    clav = [(10.2, 12.4), (17.6, 13.4), (19.0, 15.0)]
    return plate(*neck, dome, clav, [(1.2, 22.6), (22.6, 22.6)])

# ============================================================================ MACHINES
#
# Scale: the box is ~2.4 m of floor-to-top, so 1 unit ~ 10 cm. Seat pads sit 45-50 cm up
# (y ~16.5 over a base at y 21.4), a backrest is ~70 cm, a pulldown/cable frame ~210 cm, a
# leg-press sled runs at 45 deg. The MACHINE is full ink; the PERSON on it is the 50 % tone,
# cut free of the machine by GAP so the two never merge.

BASE = 21.4
FW = 1.8      # frame tube
PAD = 2.2     # upholstered pad
LIMB, LEG, TRUNK, HEAD_R = 1.9, 2.2, 2.6, 1.6

def person(head, trunk, *limbs):
    """head=(x,y); trunk=(shoulder, hip); limbs=[(pts, width)]"""
    parts = [disc(head[0], head[1], HEAD_R), line(*trunk, w=TRUNK)]
    parts += [line(*pts, w=w) for pts, w in limbs]
    return unary_union(parts)

def machine_glyph(machine, figure=None):
    m = unary_union(machine)
    if figure is None:
        return [(m, 1.0)]
    m = m.difference(figure.buffer(GAP, quad_segs=8))
    return [(figure, TONE), (m, 1.0)]

def base(x0=2.6, x1=21.4):
    return line((x0, BASE), (x1, BASE), w=FW)

def stack(x0, y0, x1, y1, plates=4):
    """A selectorized weight stack: a framed column of plates."""
    parts = [rrect(x0, y0, x1, y1, 0.6).difference(rrect(x0 + FW * 0.8, y0 + FW * 0.8, x1 - FW * 0.8, y1 - FW * 0.8, 0.2))]
    step = (y1 - y0 - 2 * FW) / (plates + 1)
    for i in range(1, plates + 1):
        y = y0 + FW + step * i
        parts.append(line((x0 + 1.2, y), (x1 - 1.2, y), w=0.9))
    return unary_union(parts)

@glyph("ic_eq_chest_press", "Chest press machine, side view: upright seat and backrest, a pressing lever hung from the front column with its handle at chest height, and a seated figure pushing it forward.")
def chest_press():
    m = [base(), line((4.2, 7.4), (4.8, 15.2), w=PAD), line((5.4, 16.6), (10.6, 16.6), w=PAD),
         line((8.0, 16.6), (8.0, BASE), w=FW), line((19.6, 3.0), (19.6, BASE), w=FW),
         line((19.4, 3.4), (15.0, 8.8), w=FW), line((14.3, 7.6), (14.3, 11.6), w=FW)]
    f = person((6.6, 4.9), ((6.7, 7.4), (7.4, 14.6)),
               (((7.4, 14.8), (12.4, 14.8), (12.6, 20.2)), LEG),
               (((7.0, 8.6), (13.0, 9.4)), LIMB))
    return machine_glyph(m, f)

@glyph("ic_eq_leg_press", "45-degree leg press, side view: the sled rail at 45 degrees with the footplate square to it and a weight horn on the carriage, a reclined seat, and a figure pressing the plate with both feet.")
def leg_press():
    m = [base(), line((3.0, 11.6), (6.2, 18.4), w=PAD), line((6.6, 19.2), (10.2, 19.2), w=PAD),
         line((8.4, 19.2), (8.4, BASE), w=FW), line((11.0, BASE), (21.2, 11.2), w=FW),
         line((15.4, 9.4), (18.6, 12.6), w=PAD), line((17.4, 11.4), (18.9, 12.9), w=FW),
         # the loading horn on the carriage, its plate standing clear of the footplate
         line((18.2, 11.0), (20.0, 8.6), w=1.2),
         disc(20.3, 7.9, 1.8).difference(disc(20.3, 7.9, 0.6))]
    f = person((4.0, 8.9), ((5.6, 11.2), (8.2, 16.8)),
               (((8.2, 16.8), (11.6, 11.8), (14.6, 11.0)), LEG))
    return machine_glyph(m, f)

@glyph("ic_eq_leg_extension", "Leg extension machine, side view: upright seat, the lever pivoting at the knee with its roller on the front of the ankle, and a seated figure straightening the leg.")
def leg_extension():
    m = [line((2.8, BASE), (16.0, BASE), w=FW), line((4.2, 7.4), (4.8, 15.2), w=PAD),
         line((5.4, 16.6), (11.6, 16.6), w=PAD), line((8.4, 16.6), (8.4, BASE), w=FW),
         line((12.8, 17.4), (17.2, 10.6), w=FW), disc(12.8, 17.6, 1.2),
         disc(17.8, 9.0, 1.7)]
    f = person((6.6, 4.9), ((6.7, 7.4), (7.2, 14.6)),
               (((7.2, 14.8), (12.2, 14.8), (16.4, 11.6)), LEG),
               (((6.9, 8.6), (8.8, 13.6)), LIMB))
    return machine_glyph(m, f)

@glyph("ic_eq_leg_curl", "Lying leg curl, side view: a flat bench on two legs, the lever pivoting at the knee with its roller behind the ankles, and a figure lying face down curling the heels up.")
def leg_curl():
    m = [line((2.6, BASE), (17.4, BASE), w=FW), line((2.8, 14.4), (15.6, 14.4), w=PAD),
         line((5.0, 14.4), (5.0, BASE), w=FW), line((13.8, 14.4), (13.8, BASE), w=FW),
         line((17.4, 15.4), (16.0, 8.2), w=FW), disc(17.6, 15.6, 1.2), disc(15.6, 6.4, 1.7)]
    f = person((3.2, 10.6), ((5.6, 11.6), (11.6, 11.8)),
               (((11.6, 11.8), (16.4, 11.8), (18.6, 6.2)), LEG))
    return machine_glyph(m, f)

@glyph("ic_eq_lat_pulldown", "Lat pulldown, front view: tall frame with the top pulley, the cable down to the wide bar with its angled grips, a seat, and a seated figure pulling the bar down in a V.")
def lat_pulldown():
    m = [base(), line((2.8, BASE), (2.8, 2.4), (21.2, 2.4), (21.2, BASE), w=FW),
         disc(12.0, 4.4, 1.3), line((12.0, 4.6), (12.0, 7.4), w=1.1),
         line((3.8, 9.0), (5.6, 7.6), (18.4, 7.6), (20.2, 9.0), w=FW),
         line((7.6, 19.4), (16.4, 19.4), w=PAD), line((12.0, 19.4), (12.0, BASE), w=FW)]
    f = unary_union([disc(12.0, 10.8, HEAD_R), rrect(9.5, 12.6, 14.5, 18.2, 1.2),
                     line((10.2, 13.2), (6.6, 8.6), w=LIMB), line((13.8, 13.2), (17.4, 8.6), w=LIMB)])
    return machine_glyph(m, f)

@glyph("ic_eq_seated_row", "Seated cable row, side view: a long low bench, an angled footplate, the low pulley on the tower and the cable to the handle, and an upright figure pulling it to the waist with the elbows back.")
def seated_row():
    m = [base(), line((3.0, 17.4), (10.8, 17.4), w=PAD), line((5.0, 17.4), (5.0, BASE), w=FW),
         line((15.2, 14.8), (16.0, 19.6), w=PAD), line((16.0, 19.6), (16.6, BASE), w=FW),
         line((20.8, 3.0), (20.8, BASE), w=FW), disc(19.0, 13.2, 1.3),
         line((10.6, 11.6), (18.4, 13.0), w=1.1), line((10.4, 10.4), (10.4, 12.8), w=FW)]
    f = person((6.4, 5.6), ((6.4, 8.0), (6.8, 15.8)),
               (((6.8, 15.8), (11.6, 14.2), (14.2, 17.2)), LEG),
               (((6.6, 9.0), (4.4, 11.8), (9.2, 11.8)), LIMB))
    return machine_glyph(m, f)

@glyph("ic_eq_smith", "Smith machine, front view: two guide rails with the bar locked between them on its carriages and plates loaded, and a figure squatting under the bar.")
def smith():
    m = [base(2.0, 22.0), line((3.0, 2.4), (3.0, BASE), w=FW), line((21.0, 2.4), (21.0, BASE), w=FW),
         line((3.0, 2.4), (21.0, 2.4), w=FW), line((3.0, 8.6), (21.0, 8.6), w=1.4),
         rrect(1.9, 7.0, 4.1, 10.2, 0.6), rrect(19.9, 7.0, 22.1, 10.2, 0.6),
         rrect(5.0, 5.4, 6.8, 11.8, 0.8), rrect(17.2, 5.4, 19.0, 11.8, 0.8)]
    f = unary_union([disc(12.0, 6.4, HEAD_R), rrect(10.0, 9.4, 14.0, 15.4, 1.2),
                     line((10.4, 10.0), (8.4, 8.8), w=LIMB), line((13.6, 10.0), (15.6, 8.8), w=LIMB),
                     line((10.8, 15.0), (8.2, 17.6), (8.8, 21.0), w=LEG),
                     line((13.2, 15.0), (15.8, 17.6), (15.2, 21.0), w=LEG)])
    return machine_glyph(m, f)

@glyph("ic_eq_cable", "Cable machine, side view: the tower with its weight stack, the high pulley on its arm, the cable down to a handle, and a standing figure pulling it.")
def cable():
    m = [base(3.0, 21.6), stack(16.6, 2.4, 21.6, BASE + 0.4), line((16.6, 3.6), (14.6, 3.6), w=FW),
         disc(14.2, 4.6, 1.3), line((13.8, 5.4), (11.6, 9.8), w=1.1), line((10.8, 9.6), (12.0, 10.8), w=FW)]
    f = person((7.2, 4.2), ((7.2, 6.6), (7.4, 13.6)),
               (((7.4, 13.6), (6.2, 20.4)), LEG), (((7.4, 13.6), (9.4, 20.4)), LEG),
               (((7.6, 7.6), (10.6, 10.2)), LIMB))
    return machine_glyph(m, f)

@glyph("ic_eq_machine", "Selectorized machine (any station): the weight-stack tower with its plates and selector pin, the top pulley and cable down to a handle, the padded seat and backrest, and a seated figure pulling the handle.")
def machine():
    m = [base(2.4, 21.0), stack(2.4, 2.4, 8.4, BASE + 0.4, plates=5), disc(9.2, 15.0, 0.9),
         line((8.4, 3.2), (12.0, 3.2), w=FW), disc(12.6, 4.2, 1.3), line((12.9, 5.4), (13.4, 7.4), w=1.1),
         line((12.4, 7.8), (14.6, 7.8), w=FW),
         line((14.0, 9.0), (14.6, 15.4), w=PAD), line((15.4, 16.8), (20.8, 16.8), w=PAD),
         line((18.0, 16.8), (18.0, BASE), w=FW)]
    f = person((16.6, 6.6), ((16.6, 9.0), (17.0, 14.8)),
               (((17.0, 15.0), (20.6, 14.8), (21.0, 20.0)), LEG),
               (((16.8, 9.8), (14.4, 8.6)), LIMB))
    return machine_glyph(m, f)

# ============================================================================ main

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", help="drawable dir for the XML")
    ap.add_argument("--svg", help="dir for review SVGs")
    ap.add_argument("--only", default="")
    a = ap.parse_args()
    for name, (comment, fn) in GLYPHS.items():
        if a.only and a.only not in name:
            continue
        g = fn()
        if a.svg:
            os.makedirs(a.svg, exist_ok=True)
            open(os.path.join(a.svg, name + ".svg"), "w").write(svg(g))
        if a.out and name.startswith("ic_"):
            open(os.path.join(a.out, name + ".xml"), "w").write(vector_xml(g, comment))
    print(len(GLYPHS), "glyphs")

if __name__ == "__main__":
    main()
