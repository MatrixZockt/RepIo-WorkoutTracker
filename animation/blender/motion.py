"""Frame-to-frame motion continuity (glitch / teleport detector), shared by the batch renderer and
blender/motion_check.py. A point that jumps much farther in one frame than in both neighbouring
frames (and more than 3 cm / 20 deg) is a glitch: solver flips, a roll search choosing another
solution, a foot or hand teleporting, a snapping thumb or finger."""
import math
import os
import sys

import bpy

sys.path.insert(0, "/home/matrix/StudioProjects/RepIo/animation/blender")
import exlib as X  # noqa: E402

POS_K, POS_MIN = 4.0, 0.03          # x median step, metres
ROT_K, ROT_MIN = 4.0, 20.0          # x median step, degrees
TRACK = [("hand.L", "tail"), ("hand.R", "tail"), ("forearm.L", "head"), ("forearm.R", "head"),
         ("shin.L", "head"), ("shin.R", "head"), ("foot.L", "head"), ("foot.R", "head"),
         ("head", "head"), ("pelvis", "head"), ("chest", "head")]
ROT = ["hand.L", "hand.R", "foot.L", "foot.R"]


def frame_state(rig, loads):
    pts = {f"{b}.{e}": X.joint(rig, b, e).copy() for b, e in TRACK}
    for i, o in enumerate(loads):
        pts[f"load{i}"] = o.evaluated_get(bpy.context.evaluated_depsgraph_get()).matrix_world.translation.copy()
    rots = {b: (rig.matrix_world @ rig.pose.bones[b].matrix).to_quaternion() for b in ROT}
    return pts, rots


def sample(mod, st, rig, loads, phases):
    out = []
    for a in phases:
        mod.pose(st, a)
        X.settle(rig)
        out.append(frame_state(rig, loads))
    return out


def _spikes(steps, k, floor):
    """Indices whose step is a spike: much bigger than BOTH neighbouring steps (a teleport) -
    a point that simply starts or stops moving, or accelerates, is not a spike."""
    out = []
    for i, d in enumerate(steps):
        nb = [steps[j] for j in (i - 1, i + 1) if 0 <= j < len(steps)]
        if d > floor and d > k * max(nb):
            out.append(i)
    return out


def jumps(seq, phases, label):
    """Glitch frames in a sequence of states; returns [(phase_from, phase_to, what, size)]."""
    found = []
    for key in seq[0][0]:
        steps = [(seq[i + 1][0][key] - seq[i][0][key]).length for i in range(len(seq) - 1)]
        for i in _spikes(steps, 2.5, POS_MIN):
            found.append((phases[i], phases[i + 1], f"{key} moved {steps[i] * 100:.1f} cm in one frame", steps[i]))
    for key in seq[0][1]:
        def turn(q0, q1):
            d = math.degrees(q0.rotation_difference(q1).angle) % 360.0
            return min(d, 360.0 - d)                          # shortest way round (quaternion double cover)
        steps = [turn(seq[i][1][key], seq[i + 1][1][key]) for i in range(len(seq) - 1)]
        for i in _spikes(steps, 2.5, ROT_MIN):
            found.append((phases[i], phases[i + 1], f"{key} turned {steps[i]:.0f} deg in one frame", steps[i]))
    return found




def scan(mod, st, rig, loads, phases, loop="pingpong"):
    """Glitches over a phase list (list of dicts). Pingpong clips also check the turn-around: the
    clip plays 0 -> 1 then 1 -> 0, so the state at 1 is simply repeated and is not a jump."""
    seq = sample(mod, st, rig, loads, phases)
    found = jumps(seq, phases, "scan")
    if loop == "full":                                      # loop seam: last frame -> first frame
        d = 0.0
        for k in seq[0][0]:                                 # the seam is one more frame step: judge it against that point's own steps
            ref = max(((seq[i + 1][0][k] - seq[i][0][k]).length for i in range(len(seq) - 1)), default=0.0)
            d = max(d, (seq[0][0][k] - seq[-1][0][k]).length - 1.5 * ref)
        if d > 0.02:
            found.append((1.0, 0.0, f"loop seam: a point is {d * 100:.1f} cm off between end and start", d))
    seen, uniq = set(), []
    for f in sorted(found, key=lambda f: -f[3]):
        k = (f[2].split(" ")[0], round(f[0], 1))
        if k not in seen:
            seen.add(k)
            uniq.append({"from": round(f[0], 3), "to": round(f[1], 3), "what": f[2]})
    return uniq
