"""Shared geometry for RepIo's hand-built glyphs (muscle groups and gym machines).

Every glyph is composed from primitives and unioned into ONE filled path with
fillType evenOdd - the construction of Material Icons Outlined (SelfImprovement,
FitnessCenter): 24x24 viewport, ~2-unit walls, no strokes, tinted at runtime.

Needs shapely (pip install shapely). Two outputs per glyph: an SVG for review
renders and the Android vector XML.
"""
from shapely.geometry import LineString, Point, Polygon, box
from shapely.ops import unary_union
from shapely import affinity

W = 2.0        # the Material wall
GAP = 0.9      # clear space that keeps two shapes apart at 22dp

def line(*pts, w=W, cap="round"):
    return LineString(pts).buffer(w / 2, quad_segs=8, cap_style=cap, join_style="round")

def spline(*pts, samples=10, closed=False):
    """A smooth Catmull-Rom curve through the points, as a dense polyline."""
    P = list(pts)
    if closed:
        P = [P[-1]] + P + [P[0], P[1]]
    else:
        P = [P[0]] + P + [P[-1]]
    out = []
    for i in range(1, len(P) - 2):
        p0, p1, p2, p3 = P[i - 1], P[i], P[i + 1], P[i + 2]
        for k in range(samples):
            t = k / samples
            t2, t3 = t * t, t * t * t
            out.append(tuple(0.5 * ((2 * p1[j]) + (-p0[j] + p2[j]) * t + (2 * p0[j] - 5 * p1[j] + 4 * p2[j] - p3[j]) * t2
                                    + (-p0[j] + 3 * p1[j] - 3 * p2[j] + p3[j]) * t3) for j in (0, 1)))
    out.append(P[-2])
    return out

def stroke(*pts, w=W, smooth_curve=True, closed=False):
    """A round-capped 2-unit line along a smooth curve through the points."""
    path = spline(*pts, closed=closed) if smooth_curve and len(pts) > 2 else list(pts)
    if closed:
        path = path + [path[0]]
    return LineString(path).buffer(w / 2, quad_segs=8, cap_style="round", join_style="round")

def rrect(x0, y0, x1, y1, r=None):
    r = min(x1 - x0, y1 - y0) / 2 if r is None else r
    return box(x0 + r, y0 + r, x1 - r, y1 - r).buffer(r, quad_segs=8) if r > 0 else box(x0, y0, x1, y1)

def disc(cx, cy, r):
    return Point(cx, cy).buffer(r, quad_segs=12)

def ellipse(cx, cy, rx, ry, rot=0.0):
    e = affinity.scale(Point(0, 0).buffer(1, quad_segs=16), rx, ry)
    return affinity.translate(affinity.rotate(e, rot, origin=(0, 0)), cx, cy)

def poly(*pts, round_r=0.0):
    p = Polygon(pts)
    if round_r > 0:
        p = p.buffer(-round_r, join_style="round").buffer(round_r, quad_segs=8)
    return p

def smooth(geom, r):
    """Round every corner of a shape by r (closing then opening)."""
    return geom.buffer(r, quad_segs=8).buffer(-2 * r, quad_segs=8).buffer(r, quad_segs=8)

def outline(shape, w=W):
    """The shape drawn as a wall of width w on its inside."""
    return shape.difference(shape.buffer(-w, quad_segs=8))

def inside(shape, w=W, gap=GAP):
    """The room inside an outline, minus the clearance a fill must keep from the wall."""
    return shape.buffer(-(w + gap), quad_segs=8)

def mirror(geom, cx=12.0):
    return affinity.scale(geom, xfact=-1, yfact=1, origin=(cx, 0))

def both(geom, cx=12.0):
    return unary_union([geom, mirror(geom, cx)])

def knockout(back, front, gap=GAP):
    """`front` drawn over `back` with a clear gap cut around it, as signage does."""
    return unary_union([back.difference(front.buffer(gap, quad_segs=8)), front])

# ---------------------------------------------------------------------------- output

def _fmt(v):
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s

def _ring(coords):
    pts = list(coords)[:-1]
    return "M" + " L".join(f"{_fmt(x)},{_fmt(y)}" for x, y in pts) + " Z"

def path_d(geom):
    geom = geom.simplify(0.03, preserve_topology=True)
    polys = [geom] if geom.geom_type == "Polygon" else [g for g in geom.geoms if g.geom_type == "Polygon"]
    parts = []
    for p in polys:
        if p.area < 0.05:
            continue
        parts.append(_ring(p.exterior.coords))
        parts += [_ring(i.coords) for i in p.interiors]
    return " ".join(parts)

# The secondary layer: the same ink at 50 %. Material Two-Tone uses 30 %, and the owner rejected
# it (2026-11-12: "I don't like the light grey color") - at 30 % of the theme colour the body
# read as a pale wash. 50 % keeps the figure a real, theme-coloured body while the full-ink
# muscles (or machine) still stand clearly in front of it.
TONE = 0.5

def layers_of(g):
    """A glyph is one geometry (all full ink) or a list of (geometry, alpha) layers."""
    return [(g, 1.0)] if not isinstance(g, list) else g

def svg(g):
    paths = "".join(
        f'<path fill-rule="evenodd" fill="#000" fill-opacity="{a}" d="{path_d(geom)}"/>'
        for geom, a in layers_of(g) if not geom.is_empty)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24">{paths}</svg>'

def vector_xml(g, comment):
    paths = ""
    for geom, a in layers_of(g):
        if geom.is_empty:
            continue
        alpha = "" if a >= 1.0 else f'\n        android:fillAlpha="{a}"'
        paths += f'''
    <path
        android:fillColor="#FF000000"{alpha}
        android:fillType="evenOdd"
        android:pathData="{path_d(geom)}" />'''
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- {comment}
     GENERATED by tools/icons/repio_glyphs.py - edit the geometry there, not this file. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">{paths}
</vector>
'''
