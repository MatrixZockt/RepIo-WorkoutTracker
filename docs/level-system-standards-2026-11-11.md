# Level system — published standards, a hard cap, and levels that come down (2026-11-11)

Owner's request, 2026-11-11: analyse the exercise database and the level system, find out
online how a progression should really be built, make the minimum and maximum reps,
kilograms and sets true to published research — *"it doesn't have like 300kg which is
basically impossible to lift for a normal human being"* — make the level *decrease*
correctly, and say whether a female/male setting makes sense.

## 1. How the system works (as found)

- **601 exercises**, one row each in `tools/exercise-db/data/exercise_progression_database_v5.csv`,
  turned into `ExerciseProgression.kt` by `build_progression.py` + `emit_progression_kotlin.py`.
- **Load ladders** (233 kilogram rows, 64 pin stacks, 17 bands) start at the implement's own
  floor (empty bar 20 kg, EZ bar 10 kg, lightest pair 1-2 kg, lightest bell 4-6 kg) and climb
  **one implement step per level** (2.5 kg on a bar, 1-2 kg per dumbbell) to a researched top
  (`ProgressionEngine.constantStepLadder` / `effectiveMaxLevel`).
- **Inside a level** the Roman stages walk 3×8 → 3×12 at the same load (double progression).
  When every set of a stage meets its target the stage advances; after the last stage the level
  goes up. The level-up is held until the workout is finished.
- **Rep ladders** (123 bodyweight rows): the level IS the rep count — a 1 → 4 → 8 → 12 ramp,
  then the row's own step to an authored ceiling (`RepCeilings.kt`). Progression offers fire at
  12 / 25 / 50 reps.
- **The max rung** is a marker, not a wall (owner, 2026-10-13): at the max a progression to a
  harder exercise is offered, and the user may decline and climb on.

## 2. What was wrong (measured on the shipped data)

| Defect | Measured |
|---|---|
| The climb past the max ran to **level 500** on every row | a deadlift's last listed rung was **1,267.5 kg**; the median kilogram row listed **1,004 kg**; all 233 rows listed rungs over 300 kg |
| The "max" was a **one-rep-max** multiple used as a **12-rep working load** | reference deadlift top 180 kg; an advanced lifter's 1RM is 196 kg, so 3×12 at 180 is not an advanced load, it is impossible |
| 17 curated **elite** overrides sat beside family **intermediate** values | a 45 kg/hand dumbbell curl max next to a 24 kg/hand hammer curl |
| Every weighted row started **Medium on level 4 and Hard on level 7** | with one step per level that is the bar + 3 or + 6 steps — a 27.5 kg "medium" and 35 kg "hard" deadlift for every user |
| The CSV's start value disagreed with the ladder's rung | 50 of 233 load rows (barbell curl: 27.5 kg written, 17.5 kg shown) |
| **No level ever came down** | a missed set only reset the stage count; a user who failed for a month, or came back after two months away, kept the same load |
| Rep ladders jumped unevenly past their max | Push-Up 25 → 32 reps in one level, every rung below it was 5 |

## 3. Sources

- **Strength Level** (strengthlevel.com, fetched 2026-11-11, data to 10 March 2026): per-lift
  1RM standards at five tiers (Beginner / Novice / Intermediate / Advanced / Elite = stronger
  than 5 / 20 / 50 / 80 / 95 % of lifters who log the lift), read at **80 kg men** and **65 kg
  women**, 47 lifts. Stored verbatim in `tools/exercise-db/data/strength_standards_table.py`.
  Dumbbell figures are per dumbbell, the same unit this database uses.
- **Cross-check:** ExRx (Kilgore) and Symmetric Strength agree with Strength Level's Advanced tier
  within ~5 % on bench, squat, deadlift and press.
- **1RM → working load:** Brzycki (1993) and the NSCA repetition table — 12 reps ≈ 67-70 % 1RM.
- **Prescriptions:** ACSM Position Stand 2009 (novice 8-12 RM, 1-3 sets; progress 2-10 % when the
  target is beaten by 1-2 reps); Schoenfeld 2017 (10+ weekly sets per muscle); Schoenfeld 2021
  (hypertrophy similar from ~6 to ~30 reps if near failure).
- **Decreases:** StrongLifts failure rule (repeat a failed weight, deload ~10 % after repeated
  failure); Bell et al. 2023 deload consensus (every 4-8 weeks); Bosquet et al. 2013 detraining
  meta-analysis (strength loss grows with time away).
- **Sex differences:** Miller et al. 1993 (women ~52 % upper / ~66 % lower body absolute strength
  of men); Roberts, Nuckols & Krieger 2020 (equal relative hypertrophy, upper-body relative
  strength gains favour women); Nuzzo 2023 (difference is muscle mass and type II fibre area);
  Hunter 2014 (women less fatigable, task-specific).

## 4. What changed

1. **The max rung is a 12-rep load of the Advanced tier** (`tools/exercise-db/strength_standards.py`,
   written by `apply_strength_standards.py`): Advanced 1RM × 0.70, rounded down onto the row's own
   grid. 188 of the 228 kilogram rows map onto a Strength Level lift (each mapping is one
   regex in the file, with a note wherever it is a variation read on its parent). Every covered
   row's `HumanCeiling.basis` names the lift, the tier, the arithmetic and the URL.
   `rebuild_maxima.py` (the old 1RM multiples) now refuses to run.
2. **A hard cap**: the climb above the max ends at **1.25 × the max** (`ProgressionEngine.HARD_CAP_OVER_MAX`),
   Strength Level's own Elite / Advanced ratio (1.22-1.25 on every compound). The list, the
   level-up, the picker clamp and the extension grid all stop there. Pin stacks and bands end
   on their own top.
3. **Start levels from the standards**: Easy = the implement floor, Medium = 0.25, Hard = 0.45 of
   the way to the max — Strength Level's Beginner and Novice working loads sit a median 0.23 and
   0.43 of the way there. The start value is always the load of the rung it names.
4. **Levels come down** (`ProgressionEngine.levelDown`, applied with the day-end level-ups):
   - two consecutive sessions with a missed set on the same exercise → **one level down**
     (one implement step), stage I. A level-up clears the streak.
   - not trained for **21+ days** → one level down, plus one per further 28 days, at most three,
     applied once per absence. Locked exercises are never touched.
5. **A female ceiling on every kilogram row** (`HumanCeiling.femaleLoad`, 250 rows): the 65 kg
   woman's Advanced 1RM × 0.70 for the same lift, or Strength Level's own female/male ratio
   (lower body 0.62, upper 0.55) where no lift covers the row. The app reads it since the
   second pass the same day (section 7).
6. Rep ladders past their max continue from the ceiling by one step a rung.

### Key lifts, reference lifter (80 kg man), kilograms

| Exercise | Before: medium / hard / max / last listed rung | After: medium / hard / max / last listed rung | Female max |
|---|---|---|---|
| Deadlift | 27.5 / 35 / 180 / 1267.5 | 50 / 72.5 / 135 / 167.5 | 82.5 |
| Back squat | 27.5 / 35 / 140 / 1267.5 | 45 / 65 / 117.5 / 145 | 72.5 |
| Bench press | 27.5 / 35 / 100 / 1267.5 | 37.5 / 50 / 85 / 105 | 47.5 |
| Overhead press | 27.5 / 35 / 55 / 1267.5 | 30 / 35 / 55 / 67.5 | 30 |
| Barbell row | 27.5 / 35 / 80 / 1267.5 | 35 / 45 / 77.5 / 95 | 42.5 |
| Romanian deadlift | 27.5 / 35 / 140 / 1267.5 | 42.5 / 62.5 / 112.5 / 140 | 65 |
| Hip thrust | 27.5 / 35 / 160 / 1267.5 | 52.5 / 77.5 / 147.5 / 182.5 | 105 |
| Dumbbell bench (per hand) | 10 / 16 / 36 / 1002 | 12 / 18 / 36 / 44 | 20 |
| Dumbbell curl (per hand) | 5 / 8 / 45 / 501 | 7 / 11 / 22 / 27 | 12 |
| Lateral raise (per hand) | 5 / 8 / 25 / 501 | 6 / 9 / 17 / 21 | 9 |
| Goblet squat | 12 / 18 / 36 / 1004 | 14 / 22 / 40 / 50 | 26 |

Pool-wide: the heaviest last listed rung is now **190 kg** (sumo deadlift's elite working load);
no row lists anything at or above 300 kg.

### Reps and sets, checked against ACSM/NSCA

The Roman pattern (3 sets, 8 → 12 reps, 60-90 s rest) is the ACSM novice/intermediate hypertrophy
prescription and was left as is. The goal templates (strength 5×4-6 / 120 s, hypertrophy
4×8-12 / 90 s, endurance 3×15-20 / 30 s) match the ACSM/NSCA bands.

## 5. Should the app ask for female / male?

**Yes, for the loads — no, for the exercise choice.**

- The research supports **different load standards**: women's absolute strength is ~52 % (upper)
  and ~66 % (lower) of men's, and every standards site publishes separate tables. With one table,
  the 80 kg-man numbers are what a woman is prescribed: a "hard" start that is too heavy and a max
  most women will never reach, so the progression offer never fires.
- It does **not** support different exercises: the same movements produce the same relative
  hypertrophy (Roberts 2020), and the strength difference is muscle mass, not a different response.
- Reps and rest change at most **modestly**: women are less fatigable on some tasks and tolerate
  shorter rest, but the evidence is task-specific. A slightly higher rep tolerance is defensible;
  a separate program is not.
- **Bodyweight matters more than sex** for the absolute numbers: standards are bodyweight
  multiples. The best version asks for **sex and bodyweight** (optional) and scales the table.

How to build it with what is now in the data: a `sex` preference that makes the engine read
`ceiling.femaleLoad` instead of `ceiling.load` as the ladder's top. Start levels and the hard cap
are shares of the top, so they follow automatically. The floor should also change for women:
the women's Olympic bar is 15 kg. The rep ceilings need a female table too (Strength Level: an
advanced 65 kg woman does 31 push-ups and 11 pull-ups where an 80 kg man does 60 and 21).

## 6. Left open

- **40 kilogram rows have no published standard** (wrist curls, kettlebell swings and get-ups,
  landmine presses, thrusters, overhead squat, kickbacks, reverse curls, Olympic-style kettlebell
  work). They keep their authored maximum and get the same hard cap.
- **Rep ceilings**: Strength Level's advanced one-set maxima as a working set (× 0.70) give
  push-up ~42, pull-up ~15, chin-up ~15, dips ~22. The app has 25 / 15 / 20 / 25. Push-Up is the
  outlier, and raising it alone would put it above the easier wall (40) and incline (35)
  push-ups, so the whole push family needs one decision.
- **Stack and band rows** stay in pin and band steps: a pin has no kilogram meaning across machines.
- **Weighted pull-up / dips** keep their 35 kg tops.
- **Users' stored levels keep their numbers**, so the kilograms behind a level move (most
  barbell lifts get lighter at a given level). Overall Level moves with them.

## 7. Second pass, same day: About you, tier colours, push-up, more sources

Owner's follow-up: ask for sex and bodyweight on the welcome screen with the reason, make
them editable in Settings, colour each level by its Strength Level category, re-source the
push-up maximum, and dig for the exercises without a standard.

- **About you** (`ui/components/LifterProfileBlock.kt`): Female / Male / Not given, an
  optional bodyweight in the user's unit, and a "Why we ask" note. The same component is
  step 6 of the welcome screen and a card in Settings. Stored as `lifter_sex` and
  `lifter_bodyweight_kg`; a bodyweight outside 30-250 kg is shown as an error and not saved.
- **What it changes** (`ProgressionEngine.profile`, `floorLoad`, `ceilingLoad`):
  - Female: every kilogram ladder climbs to `HumanCeiling.femaleLoad` (the 65 kg woman's
    Advanced tier), and the empty Olympic bar is 15 kg instead of 20.
  - Bodyweight: the top scales with (bodyweight / 80 or 65)^(2/3), clamped 0.75-1.35, and is
    put back on the row's grid. Strength Level's own per-bodyweight deadlift rows follow the
    same curve within a few kilograms.
  - Rep ladders for a woman: the ceiling × Strength Level's female/male ratio for that
    movement (push-ups 31/60), or the family median (upper body 0.61, core and legs 0.82),
    never below 12.
  - Start levels, the hard cap and the tier colours are shares of the top, so they follow.
    "Not given" with no bodyweight is the app exactly as before.
- **Tier colours** (`ProgressionEngine.strengthTierAt`, `StrengthTiers.kt`,
  `ui/components/StrengthTierVisuals.kt`): every level in both level lists gets a border in
  its tier's colour, with a small heading where each tier starts. The max level is Advanced
  by construction, and Novice, Intermediate and Elite are the exercise's own Strength Level
  fractions of Advanced. 208 weighted and 43 bodyweight exercises have their own page; the
  rest use the median over everything the site publishes. The last listed level is always
  Elite.
- **Push-up**: 25 → **42** reps (Strength Level Advanced 60 × 0.70). Its easier variants go
  to wall 50, incline 48, knee 45, so an easier lever still allows more reps inside the
  12-50 band. Diamond push-ups stay at the owner's 40, which now sits correctly below it.
- **More sourced maxima**: 20 more weighted rows now have a Strength Level page (wrist curls,
  reverse curls, front raises, side bends, kickbacks, dumbbell calf raises, landmine presses,
  thruster, overhead squat). **208 of 228** kilogram rows are sourced.
- **Still without a standard (20 rows)**: kettlebell swings, get-ups, windmills, halos,
  cleans, jerks, high pulls, dumbbell/kettlebell hip thrusts, Jefferson curl, barbell ab
  rollout, barbell rear-delt row, inverted row (as a load), single-arm overhead extension.
  Strength Level has no page for them, and StrongFirst's site now redirects every
  certification and FAQ URL to the same generic page, so their published kettlebell test
  weights could not be read. They keep their authored maxima and the same 1.25 cap.
