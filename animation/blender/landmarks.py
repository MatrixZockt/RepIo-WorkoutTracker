"""Per-character landmarks: a smooth male <-> female space mapping.

Both CC0 bodies share the same face sets (every limb segment, finger phalanx and body region is a
face set with the same id), so every face-set centroid and every seam between two face sets is a
matching pair of points (output/facesets.json, output/facesets_female.json). Interpolating their
offsets (inverse-distance weighting over the nearest pairs) gives a smooth field that carries any
point measured on the male (joint landmarks, muscle outlines, shorts lines) onto the female, and
back. The male keeps its hand-tuned values exactly.
"""
import json
import os

import numpy as np

A = "/home/matrix/StudioProjects/RepIo/animation"
CHARACTER = os.environ.get("CHARACTER", "male")


def _pairs():
    m = json.load(open(f"{A}/output/facesets.json"))
    f = json.load(open(f"{A}/output/facesets_female.json"))
    src, dst = [], []
    for kind in ("joints", "sets"):
        for k, (p, _n) in m[kind].items():
            if k in f[kind]:
                src.append(p)
                dst.append(f[kind][k][0])
    return np.array(src, np.float64), np.array(dst, np.float64)


_M, _F = _pairs()


def _field(pts, src, dst, k=6, chunk=20000):
    pts = np.atleast_2d(np.asarray(pts, np.float64))
    out = np.empty_like(pts)
    delta = dst - src
    for i in range(0, len(pts), chunk):
        p = pts[i:i + chunk]
        d2 = ((p[:, None, :] - src[None, :, :]) ** 2).sum(-1)
        idx = np.argpartition(d2, k, axis=1)[:, :k]
        dd = np.take_along_axis(d2, idx, 1)
        w = 1.0 / (dd + 1e-6) ** 1.0              # 1/d^2 (d2 is already squared)
        w /= w.sum(1, keepdims=True)
        out[i:i + chunk] = p + (w[:, :, None] * delta[idx]).sum(1)
    return out


def to_female(pts):
    return _field(pts, _M, _F)


def to_male(pts):
    return _field(pts, _F, _M)


def female_point(v):
    """One mathutils-like (x, y, z) male point -> female tuple."""
    return tuple(to_female([tuple(v)])[0])


# the female head is lower; head-only operations run with the mesh shifted by this into male space
_hs = np.mean([_M[i] - _F[i] for i in range(len(_M)) if _M[i][2] > 1.44], axis=0)
FEMALE_HEAD_SHIFT = (0.0, float(_hs[1]), float(_hs[2]))
