"""Candidate muscle-group glyphs for SHOULDERS, ABS and LEGS, for the owner to choose from.

    python3 tools/icons/fable_options.py --svg /tmp/options          # review SVGs
    python3 tools/icons/fable_options.py --xml /tmp/options_xml      # Android vector XML

Same construction as tools/icons/repio_glyphs.py (see glyph_kit.py): every option is
geometry unioned into ONE filled path with fillType evenOdd on the 24x24 Material grid,
2-unit walls with round caps and joins, ~0.5 unit of margin, no strokes, tinted at runtime.
The weight and feel to match is the arm glyph in repio_glyphs.py: an outline of the body part
with one or two inner lines that name the muscle, and nothing else. Where a solid shape is
used (a head, a muscle belly, a foot) it is the solid of Icons.Outlined.SelfImprovement.

Each option's docstring says what it depicts anatomically. Files are written as
option_<group>_<n>.svg / .xml; the XML carries the docstring as its comment.
"""
import argparse, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from glyph_kit import *  # noqa

OPTIONS = {}

def option(group, n):
    def deco(fn):
        OPTIONS[f"option_{group}_{n}"] = fn
        return fn
    return deco

# ------------------------------------------------------------------------------ helpers

def mirror_pts(pts):
    return [(24 - x, y) for x, y in pts]

def both_sides(*left_segments):
    """Each segment and its mirror across the centre line."""
    return [s for seg in left_segments for s in (seg, mirror_pts(seg))]

def strokes(*segments, w=W):
    """Smooth round-capped 2-unit strokes, one per point list (2 points = straight)."""
    return unary_union([stroke(*s, w=w) if len(s) > 2 else stroke(*s, w=w, smooth_curve=False)
                        for s in segments])

def blob(*pts, r=0.8):
    """A solid shape with its corners rounded by r (a muscle belly drawn as a fill)."""
    return poly(*pts, round_r=r)

def smooth_blob(*pts, samples=10):
    """A solid shape whose boundary is a smooth closed curve through the points."""
    return Polygon(spline(*pts, samples=samples, closed=True))

def loop(*pts, w=W):
    """A closed smooth outline (a 2-unit wall around a smooth closed curve)."""
    return stroke(*pts, w=w, closed=True)

def carve(solid, *lines, w=1.5):
    """Muscle lines cut OUT of a solid silhouette, as a negative stroke of width w."""
    cut = unary_union([LineString(spline(*l) if len(l) > 2 else list(l)).buffer(w / 2, quad_segs=8)
                       for l in lines])
    return solid.difference(cut)

# ============================================================================== SHOULDERS

HEAD = (12.0, 3.4, 2.0)

@option("shoulders", 1)
def shoulders_1():
    """Shoulders, front view, muscle-map style: a solid head disc, the trapezius sloping from the
    neck out over both shoulders, the upper arms running out of the bottom of the box, and
    each DELTOID drawn as a SOLID rounded cap over the shoulder joint - round at the top and
    outside, tapering to its insertion on the arm - standing free of the body outline by a
    clear gap, the way a training app's muscle map highlights the target muscle."""
    outline = [(12.0, 7.8), (9.2, 7.0), (6.0, 7.6), (3.2, 9.6), (1.7, 13.0), (1.5, 17.0), (1.7, 22.5)]
    armpit = [(8.4, 18.4), (8.2, 22.5)]
    body = unary_union([disc(*HEAD), strokes(*both_sides(outline, armpit))])
    cap = smooth_blob((8.2, 9.8), (5.6, 9.4), (4.0, 11.2), (3.8, 14.2), (4.9, 17.0), (7.2, 17.0), (8.3, 13.6))
    return knockout(body, unary_union([cap, mirror(cap)]), gap=1.3)

@option("shoulders", 2)
def shoulders_2():
    """Shoulders, front view, closer in and in the family of the app's chest and back glyphs:
    the figure of option 1 cropped at the neck, the neck stump running out of the top of the
    box; the trapezius slopes out to both shoulders, the upper arms run out of the bottom, and
    each DELTOID is a large SOLID cap over the shoulder joint, round above and tapering to its
    insertion on the arm, cut free of the outline by a clear gap."""
    outline = [(9.4, 1.5), (9.4, 4.2), (7.0, 5.4), (3.8, 7.4), (1.9, 10.8), (1.5, 15.4), (1.7, 22.5)]
    armpit = [(8.8, 18.6), (8.6, 22.5)]
    body = strokes(*both_sides(outline, armpit))
    cap = smooth_blob((8.6, 8.4), (5.6, 8.0), (3.9, 10.2), (3.8, 13.8), (5.0, 17.0), (7.6, 17.0), (8.8, 13.0))
    return knockout(body, unary_union([cap, mirror(cap)]), gap=1.3)

# ============================================================================== ABS

def torso_outline():
    """The trunk from the ribs to the waistband, closed: the lower edge of each pectoral as a
    shallow scallop meeting at the sternum, the flanks curving in to the waist, a straight belt."""
    pts = [(3.0, 3.0), (6.6, 4.6), (9.6, 4.8), (12.0, 3.8), (14.4, 4.8), (17.4, 4.6), (21.0, 3.0),
           (21.0, 8.0), (20.0, 13.0), (20.6, 18.0), (21.6, 22.2), (12.0, 22.2),
           (2.4, 22.2), (3.4, 18.0), (4.0, 13.0), (3.0, 8.0)]
    return loop(*pts)

def six_pack(columns, rows, height, r=0.9):
    """Six solid segments: rows = [(centre y, width)], columns = the two centre x."""
    return unary_union([rrect(cx - pw / 2, cy - height / 2, cx + pw / 2, cy + height / 2, r)
                        for cy, pw in rows for cx in columns])

@option("abs", 1)
def abs_1():
    """Abs, front view, muscle-map style: the trunk outlined from the lower edge of the chest
    (two shallow scallops meeting at the sternum) down the flanks to the belt, and the RECTUS
    ABDOMINIS as six SOLID segments - three pairs either side of the linea alba, the lower pair
    a touch narrower as the muscle tapers toward the pelvis."""
    pads = six_pack((9.3, 14.7), [(8.8, 3.9), (13.2, 3.8), (17.6, 3.5)], 3.0)
    return unary_union([torso_outline(), pads])

@option("abs", 2)
def abs_2():
    """Abs, front view, cropped: only the flanks of the trunk (the external obliques' edge,
    curving in to the waist) and the RECTUS ABDOMINIS as six large SOLID segments, with no
    chest line and no belt - the six-pack fills the box."""
    flank = [(3.2, 1.8), (4.6, 8.0), (4.2, 15.0), (2.8, 22.2)]
    pads = six_pack((9.1, 14.9), [(6.0, 4.2), (12.0, 4.2), (18.0, 3.8)], 4.4, r=1.3)
    return unary_union([strokes(flank, mirror_pts(flank)), pads])

# ============================================================================== LEGS

def bent_leg_contours():
    """The owner's bein pose: a thick thigh level from the left, the knee at the right, the
    shin down, the calf bulging behind it. Returns (front contour, back contour) point lists."""
    front = [(1.5, 3.0), (7.0, 2.4), (13.0, 2.6), (16.6, 4.0), (18.8, 6.6), (19.4, 10.0),
             (19.0, 14.0), (18.4, 17.6), (18.6, 20.4)]
    back = [(1.5, 11.6), (7.0, 11.8), (12.2, 11.4), (14.4, 10.8), (12.4, 12.4), (11.0, 14.8),
            (11.6, 17.6), (12.8, 19.6), (13.2, 20.6)]
    return front, back

FOOT = ((12.4, 19.8), (18.8, 19.6), (22.4, 21.8), (22.6, 22.6), (13.0, 22.6))

@option("legs", 1)
def legs_1():
    """Leg, side view, knee bent (the owner's bein plate, made full), line style like the arm
    glyph: a THICK thigh coming in level from the left with the QUADRICEPS drawn as a sweep
    ending in the teardrop above the knee, the kneecap, a lower leg with the CALF as a full
    belly behind the shin and the crease under that belly marked, and a solid foot."""
    front, back = bent_leg_contours()
    quad = [(3.6, 7.2), (8.4, 6.6), (12.8, 7.0), (15.4, 8.4), (16.0, 10.2)]
    calf = [(11.8, 17.0), (13.6, 18.2), (15.2, 17.6)]
    return unary_union([strokes(front, back, quad, calf), blob(*FOOT, r=0.5)])

@option("legs", 2)
def legs_2():
    """Leg, side view, knee bent, muscle-map style (the family of the shoulders and abs options):
    the same THICK outline as option 1 with the target muscles as SOLID bellies inside it - the
    QUADRICEPS as a long belly along the thigh that swells into the teardrop above the knee,
    and the CALF as a belly behind the shin - each standing free of the outline by a clear gap."""
    front, back = bent_leg_contours()
    quad = smooth_blob((3.8, 5.2), (9.0, 4.8), (13.6, 5.6), (16.2, 7.4), (16.0, 9.2), (13.2, 9.4), (8.6, 9.2), (3.8, 8.8))
    calf = smooth_blob((14.4, 13.2), (16.2, 14.6), (16.0, 17.2), (14.6, 18.2), (13.4, 16.6), (13.4, 14.2))
    outline = unary_union([strokes(front, back), blob(*FOOT, r=0.5)])
    return knockout(outline, unary_union([quad, calf]), gap=1.3)

# ============================================================================== main

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--svg", help="dir for review SVGs, one per option")
    ap.add_argument("--xml", help="dir for Android vector XML, one per option")
    ap.add_argument("--only", default="")
    a = ap.parse_args()
    for name, fn in OPTIONS.items():
        if a.only and a.only not in name:
            continue
        g = fn()
        comment = " ".join(fn.__doc__.split())
        if a.svg:
            os.makedirs(a.svg, exist_ok=True)
            open(os.path.join(a.svg, name + ".svg"), "w").write(svg(g))
        if a.xml:
            os.makedirs(a.xml, exist_ok=True)
            open(os.path.join(a.xml, name + ".xml"), "w").write(vector_xml(g, comment))
    print(len(OPTIONS), "options")

if __name__ == "__main__":
    main()
