#!/usr/bin/env python3
"""The MAXIMUM of every load ladder, read off published strength standards.

Owner, 2026-11-11: *"optimize the database so the minimum of reps and kilograms
and the maximum of reps and kilograms and sets are all true to the statistics
that professional companies have researched about"* - and *"it doesn't have like
300kg which is basically impossible to lift for a normal human being"*.

WHERE THE NUMBERS COME FROM

`data/strength_standards_table.py` - Strength Level's per-lift standards, fetched
2026-11-11, one-rep maxes at five tiers for an 80 kg man and a 65 kg woman. Each
pool exercise is mapped below to the Strength Level lift it IS (or, for a
variation the site does not list, the lift it is a variation of - stated per
rule). ExRx's Kilgore tables and Symmetric Strength agree with Strength Level's
Advanced tier within ~5 % on the four lifts all three publish (bench, squat,
deadlift, press), so the choice of source is not what moves these numbers.

FROM A 1RM TO A LADDER'S TOP RUNG

A level is not a one-rep max. The user takes a rung's load through the Roman
pattern - 3 x 8 at stage I up to 3 x 12 at the last stage - before the load goes
up, so the top rung must be a load an advanced lifter can do for twelve reps.
Twelve reps is ~67-70 % of 1RM (NSCA's repetition table: 12 reps = 67 %;
Brzycki 1993: 1RM = w x 36 / (37 - reps), so 12 reps = 0.694 x 1RM). So:

    top rung = Advanced 1RM x WORKING_SHARE (0.70), rounded DOWN onto the row's
               own grid (floor + k x increment)

The old maxima took a bodyweight multiple and used it AS the working load - a
1RM number stood in for a 12-rep one, which is how a "max" deadlift became 180 kg
for the reference lifter (Strength Level's own advanced 1RM is 196 kg, and an
advanced lifter's 12-rep load ~137 kg).

THE CLIMB ABOVE THE TOP RUNG is the app's: ProgressionEngine.HARD_CAP_OVER_MAX
(1.25) - Strength Level's Elite / Advanced ratio, which is 1.22-1.25 on the
compound lifts - so the last rung any exercise lists is an ELITE lifter's working
load, never more.

THE FEMALE CEILING is the same arithmetic on the 65 kg woman's Advanced 1RM. It
is carried in HumanCeiling.femaleLoad; nothing in the app reads it yet (see the
sex-setting recommendation in docs/level-system-standards-2026-11-11.md).

THE MINIMUM is untouched: it is the implement's own floor (the empty bar, the
lightest pair, the lightest bell), which is a fact rather than a statistic.
"""

from __future__ import annotations

import math
import re
import sys
import pathlib

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent / "data"))
from strength_standards_table import FETCHED, STRENGTH_LEVEL, STRENGTH_LEVEL_REPS  # noqa: E402

URL = "https://strengthlevel.com/strength-standards/{slug}/kg"

# The share of a one-rep max a lifter takes through twelve reps (see above).
WORKING_SHARE = 0.70

# The tiers, by index into each STRENGTH_LEVEL tuple.
BEGINNER, NOVICE, INTERMEDIATE, ADVANCED, ELITE = range(5)

# The heaviest bell a commercial kettlebell set stocks. A kettlebell ladder that
# climbed past it would prescribe an implement the gym does not have.
KETTLEBELL_TOP_KG = 48.0

# (regex on the CSV exercise_name, Strength Level slug, factor, note). FIRST
# match wins, so specific patterns sit above general ones. A factor other than
# 1.0 is a stated derivation and is written into the row's source.
Rule = tuple[str, str, float, str]

BARBELL_RULES: list[Rule] = [
    (r"reverse.*wrist curl", "reverse-wrist-curl", 1.0, ""),
    (r"wrist curl", "wrist-curl", 1.0, ""),
    (r"reverse curl", "reverse-curl", 1.0, ""),
    (r"front raise", "barbell-front-raise", 1.0, ""),
    (r"thruster", "thruster", 1.0, ""),
    (r"overhead squat", "overhead-squat", 1.0, ""),
    (r"one-arm landmine", "one-arm-landmine-press", 1.0, ""),
    (r"landmine press", "landmine-press", 1.0, ""),
    (r"calf raise", "barbell-calf-raise", 1.0, ""),
    (r"hip thrust|glute bridge|glute drive", "hip-thrust", 1.0, "bridge read on the hip-thrust standard"),
    (r"good morning", "good-morning", 1.0, ""),
    (r"shrug", "barbell-shrug", 1.0, ""),
    (r"upright row", "upright-row", 1.0, ""),
    (r"pullover", "dumbbell-pullover", 1.0, "one implement in two hands, as the dumbbell pullover"),
    (r"skull crusher|lying tricep|overhead extension|overhead tricep", "lying-tricep-extension", 1.0, ""),
    (r"preacher|spider curl", "preacher-curl", 1.0, ""),
    (r"ez.?bar curl", "ez-bar-curl", 1.0, ""),
    (r"^(barbell curl|cheat curl|drag curl|close-grip barbell curl)$", "barbell-curl", 1.0, ""),
    (r"front squat", "front-squat", 1.0, ""),
    (r"pause squat", "pause-squat", 1.0, ""),
    (r"smith machine squat", "smith-machine-squat", 1.0, ""),
    (r"split squat|lunge", "barbell-lunge", 1.0, ""),
    (r"^(barbell back squat|heel-elevated squat|sumo squat)$", "squat", 1.0, ""),
    (r"romanian|rdl", "romanian-deadlift", 1.0, ""),
    (r"stiff", "stiff-legged-deadlift", 1.0, ""),
    (r"hex bar", "hex-bar-deadlift", 1.0, ""),
    (r"sumo deadlift", "sumo-deadlift", 1.0, ""),
    (r"deadlift|rack pull", "deadlift", 1.0, ""),
    (r"close-grip.*bench", "close-grip-bench-press", 1.0, ""),
    (r"incline.*(bench|press)", "incline-bench-press", 1.0, ""),
    (r"bench press|floor press|spoto|floor ez-bar press", "bench-press", 1.0, ""),
    # Every barbell press reads the STANDING press: Strength Level's seated
    # figure (93 kg) sits above its standing one (81 kg), which reads as a
    # machine-dominated sample, so the stricter number is the honest top.
    (r"overhead press|shoulder press|behind the neck|push press", "shoulder-press", 1.0,
     "every barbell press reads the standing-press standard"),
    (r"t-bar", "t-bar-row", 1.0, ""),
    (r"pendlay", "pendlay-row", 1.0, ""),
    (r"^(bent-over barbell row|reverse grip bent over row|bench pull|smith machine bent over row|"
     r"smith machine reverse grip bent over row|chest-supported smith machine row|bent-over ez-bar row|"
     r"ez bar reverse grip row)$", "bent-over-row", 1.0, ""),
]

PER_IMPLEMENT_RULES: list[Rule] = [
    (r"reverse wrist curl", "dumbbell-reverse-wrist-curl", 1.0, ""),
    (r"wrist curl", "dumbbell-wrist-curl", 1.0, ""),
    (r"reverse curl", "dumbbell-reverse-curl", 1.0, ""),
    (r"side bend", "dumbbell-side-bend", 1.0, ""),
    (r"kickback", "dumbbell-tricep-kickback", 1.0, ""),
    (r"calf raise", "dumbbell-calf-raise", 1.0, ""),
    (r"shrug", "dumbbell-shrug", 1.0, ""),
    (r"face pull|rear delt|reverse fly", "dumbbell-lateral-raise", 1.0,
     "rear-delt work read on the lateral-raise standard (leverage-limited delt isolation)"),
    (r"lateral raise", "dumbbell-lateral-raise", 1.0, ""),
    (r"front raise|svend", "dumbbell-front-raise", 1.0,
     "a press held at arm's length is leverage-limited like a front raise"),
    (r"arnold", "arnold-press", 1.0, ""),
    (r"upright row", "upright-row", 0.5, "the barbell standard split across two hands"),
    (r"pullover", "dumbbell-pullover", 1.0, ""),
    (r"concentration", "dumbbell-concentration-curl", 1.0, ""),
    (r"hammer", "hammer-curl", 1.0, ""),
    (r"^(dumbbell bicep curl|incline dumbbell curl|seated dumbbell curl|spider curl|strict curl|"
     r"zottman curl|double kettlebell bicep curl|one arm kettlebell bicep curl)$", "dumbbell-curl", 1.0, ""),
    (r"^(dumbbell tricep extension|dumbbell skull crusher|lying tricep extension|overhead tricep extension|"
     r"seated dumbbell tricep extension|kettlebell skull crusher|kettlebell overhead tricep extension)$",
     "dumbbell-tricep-extension", 1.0, ""),
    (r"fly", "dumbbell-fly", 1.0, ""),
    (r"bulgarian|split squat", "dumbbell-bulgarian-split-squat", 1.0, ""),
    (r"lunge|pistol", "dumbbell-lunge", 1.0, "single-leg work read on the dumbbell-lunge standard"),
    (r"romanian|single.leg|kickstand|deadlift", "dumbbell-romanian-deadlift", 1.0,
     "dumbbell hinges read on the dumbbell RDL standard"),
    (r"goblet|squat", "goblet-squat", 1.0, "dumbbell and bell squats read on the goblet standard"),
    (r"shoulder press|push press|overhead press|bottoms-up press", "dumbbell-shoulder-press", 1.0, ""),
    (r"bench press|floor press|incline dumbbell press|decline bench press", "dumbbell-bench-press", 1.0, ""),
    (r"row|bench pull", "dumbbell-row", 1.0, ""),
]


# ---------------------------------------------------------------------------
# Bodyweight REP ladders: pool slug -> the Strength Level page for the SAME
# movement. Only exact movements; a variation is never read on its parent here.
# Used for the tier colours of the level list and the female rep factor; it does
# not write any ceiling except the push-up family (see REP_CEILING_OVERRIDES).
# ---------------------------------------------------------------------------
REP_RULES: dict[str, str] = {
    "crunches": "crunches", "reverse_crunches": "reverse-crunches",
    "bicycle_crunch": "bicycle-crunch", "decline_crunch": "decline-crunch",
    "flutter_kicks": "flutter-kicks", "scissor_kicks": "scissor-kicks", "sit_ups": "sit-ups",
    "hanging_knee_raise": "hanging-knee-raise", "lying_leg_raise": "lying-leg-raise",
    "hanging_leg_raise": "hanging-leg-raise", "toes_to_bar": "toes-to-bar",
    "incline_push_up": "incline-push-up", "push_up": "push-ups",
    "close_grip_push_ups": "close-grip-push-up", "decline_push_up": "decline-push-up",
    "diamond_push_ups": "diamond-push-ups", "archer_push_ups": "archer-push-ups",
    "ring_dips": "ring-dips", "chest_dips": "dips", "straight_bar_dips": "dips",
    "bench_dips": "bench-dips", "chin_ups": "chin-ups",
    "neutral_grip_pull_ups": "neutral-grip-pull-ups", "pull_up": "pull-ups",
    "muscle_ups": "muscle-ups", "ring_muscle_up": "ring-muscle-ups",
    "rings_inverted_row": "inverted-row",
    "bodyweight_squat": "bodyweight-squat", "bodyweight_reverse_lunge": "reverse-lunge",
    "side_lunge": "side-lunge", "lunge": "lunge", "pistol_squat": "pistol-squat",
    "jump_squat": "jump-squat", "glute_bridge": "glute-bridge", "glute_kickback": "glute-kickback",
    "pike_push_ups": "pike-push-up", "handstand_push_ups": "handstand-push-ups",
    "superman": "superman", "back_extension": "back-extension",
    "bodyweight_calf_raise": "bodyweight-calf-raise", "donkey_calf_raise": "donkey-calf-raise",
    "russian_twist": "russian-twist", "nordic_hamstring_curl": "nordic-hamstring-curl",
}

# The push-up's top, re-sourced on the owner's word (2026-11-11: "change the push
# up rep maximum based on the same strength level information"): Strength Level's
# Advanced push-up set for an 80 kg man is 60 reps; as a working set (x 0.70, the
# share every load ladder uses) that is 42. The three EASIER push-ups stay above
# it, inside the 12..50 band every rep ladder keeps (wall 50, incline 48, knee
# 45), because a lever that is easier must still allow more reps - Strength
# Level's own incline figure (52) sits BELOW its push-up (60), which reads as a
# weaker population logging the easier movement, not an easier movement being
# harder. RepCeilingCoverageTest.leverageIsStillOrderedWithinAFamily pins it.
REP_CEILING_OVERRIDES: dict[str, int] = {
    "push_up": 42,
    "wall_push_ups": 50,
    "incline_push_up": 48,
    "knee_push_ups": 45,
}


def tier_ratios(table_row) -> dict[str, list[float] | None]:
    """Novice, Intermediate and Elite as fractions of Advanced, per sex."""
    _, male, female = table_row
    def r(t):
        if not t or t[ADVANCED] <= 0:
            return None
        return [round(t[NOVICE] / t[ADVANCED], 3), round(t[INTERMEDIATE] / t[ADVANCED], 3),
                round(t[ELITE] / t[ADVANCED], 3)]
    return {"male": r(male), "female": r(female)}


def load_tier_ratios(name: str, unit: str) -> dict[str, list[float] | None] | None:
    rule = rule_for(name, unit)
    if rule is None:
        return None
    return tier_ratios(STRENGTH_LEVEL[rule[1]])


def rep_tier_ratios(pool_slug: str) -> dict[str, list[float] | None] | None:
    sl = REP_RULES.get(pool_slug)
    if sl is None:
        return None
    return tier_ratios(STRENGTH_LEVEL_REPS[sl])


def female_rep_factor(pool_slug: str) -> float | None:
    """The 65 kg woman's Advanced set over the 80 kg man's, for a mapped movement."""
    sl = REP_RULES.get(pool_slug)
    if sl is None:
        return None
    _, male, female = STRENGTH_LEVEL_REPS[sl]
    if not female or male[ADVANCED] <= 0 or female[ADVANCED] <= 0:
        return None
    return round(female[ADVANCED] / male[ADVANCED], 3)


def default_ratios(table: dict) -> dict[str, list[float]]:
    """Median tier ratios over a whole table: the fallback for an unmapped row."""
    import statistics
    out = {}
    for sex in ("male", "female"):
        rows = [tier_ratios(v)[sex] for v in table.values()]
        rows = [x for x in rows if x]
        out[sex] = [round(statistics.median(x[i] for x in rows), 3) for i in range(3)]
    return out


def rule_for(name: str, unit: str) -> Rule | None:
    n = name.lower().strip()
    if unit == "kg_total_barbell":
        rules = BARBELL_RULES
    elif unit in ("kg_per_dumbbell", "kg_per_kettlebell"):
        rules = PER_IMPLEMENT_RULES
    else:
        return None
    for rule in rules:
        if re.search(rule[0], n):
            return rule
    return None


def on_grid(raw: float, floor: float, step: float, min_rungs: int = 4) -> float:
    """Round DOWN onto floor + k x step, keeping at least [min_rungs] rungs."""
    k = math.floor((raw - floor) / step + 1e-9)
    k = max(k, min_rungs - 1)
    return round(floor + k * step, 3)


def one_rm(rule: Rule, sex: str, tier: int) -> float:
    _, slug, factor, _ = rule
    _, male, female = STRENGTH_LEVEL[slug]
    row = male if sex == "male" else female
    if row is None:
        return None
    return row[tier] * factor


def working_top(name: str, unit: str, floor: float, step: float, sex: str = "male") -> tuple[float, str] | None:
    """The ladder's top rung for [name] and its citation, or None when no standard covers it."""
    rule = rule_for(name, unit)
    if rule is None:
        return None
    rm1 = one_rm(rule, sex, ADVANCED)
    if rm1 is None:
        return None
    raw = rm1 * WORKING_SHARE
    if unit == "kg_per_kettlebell":
        raw = min(raw, KETTLEBELL_TOP_KG)
    top = on_grid(raw, floor, step)
    _, slug, factor, note = rule
    who = "80 kg man" if sex == "male" else "65 kg woman"
    row = STRENGTH_LEVEL[slug][1 if sex == "male" else 2]
    if row is None:
        return None
    rm = row[ADVANCED]
    derivation = f" x {factor:g}" if factor != 1.0 else ""
    source = (
        f"Strength Level {STRENGTH_LEVEL[slug][0]} Advanced 1RM {rm:g} kg ({who}){derivation}"
        f" x {WORKING_SHARE:g} (12-rep load, NSCA/Brzycki) = {raw:.1f} -> {top:g} on the grid"
        f"{'; ' + note if note else ''}; {URL.format(slug=slug)} (fetched {FETCHED})"
    )
    return top, source
