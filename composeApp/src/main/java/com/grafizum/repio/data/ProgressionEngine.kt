package com.grafizum.repio.data

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * The level-up system: the single source of truth for starting prescriptions
 * (Easy / Medium / Hard), rep progression inside a level, and level-ups —
 * including the rep reset the CSV prescribes when the next available load is
 * a large jump.
 *
 * Everything here reads the generated [ExerciseProgression] table (imported
 * from the v5 progression database, with all sequences pre-parsed by the
 * pipeline). The UI never sees a Roman numeral, a JSON sequence or a
 * validation flag; it sees [StartingPrescription] and [LevelProgression] only.
 *
 * Data-error contract: when a stored row is internally inconsistent (a stage
 * whose pattern row is missing, an empty sequence), the lookup helpers return
 * null and the callers fall back to a safe default — no auto-progress on bad
 * data, no crash, no Roman numerals on screen.
 */
object ProgressionEngine {

    /** The three difficulties a user picks in setup, mapped to the CSV columns. */
    enum class Difficulty { EASY, MEDIUM, HARD }

    // ------------------------------------------------------------------
    // WHO IS LIFTING - the owner's 2026-11-11 ask: "show a section for female or
    // male or not given and also for the body weight so that the user can input
    // personal details for the exercise to change".
    //
    // Every load top in the data is the Advanced tier for an 80 kg MAN, and
    // HumanCeiling.femaleLoad carries the same tier for a 65 kg WOMAN
    // (tools/exercise-db/strength_standards.py). The profile only chooses which
    // top a ladder climbs to and scales it for bodyweight; start levels, the hard
    // cap and the tier colours are all shares of that top, so they follow.
    //
    // "Not given" is the reference lifter - exactly what the app did before.
    // ------------------------------------------------------------------

    enum class Sex(val id: String) {
        FEMALE("female"), MALE("male"), NOT_GIVEN("");

        companion object {
            fun fromId(id: String?): Sex = entries.firstOrNull { it.id == id && id.isNotEmpty() } ?: NOT_GIVEN
        }
    }

    data class LifterProfile(val sex: Sex = Sex.NOT_GIVEN, val bodyweightKg: Double? = null) {
        companion object {
            /** The lifter the data is authored for: no sex given, no bodyweight. */
            val REFERENCE = LifterProfile()
        }
    }

    /**
     * The active lifter. Set by the view model from the user's settings; tests that
     * change it put [LifterProfile.REFERENCE] back afterwards.
     */
    @Volatile
    var profile: LifterProfile = LifterProfile.REFERENCE

    /** The bodyweight Strength Level's tables are read at: 80 kg men, 65 kg women. */
    const val REFERENCE_BODYWEIGHT_MALE_KG = 80.0
    const val REFERENCE_BODYWEIGHT_FEMALE_KG = 65.0

    /**
     * Strength scales with bodyweight to the power 2/3, not linearly - muscle
     * cross-section grows as mass^(2/3) (allometric scaling; Jaric 2002, and the
     * same shape Strength Level's own per-bodyweight tables follow: its advanced
     * male deadlift is 153 / 196 / 232 kg at 60 / 80 / 100 kg, against 162 / 196 /
     * 227 kg predicted). Clamped, because a bodyweight far outside the tables' range
     * is not something a power law should extrapolate.
     */
    private const val BODYWEIGHT_EXPONENT = 2.0 / 3.0
    private const val BODYWEIGHT_FACTOR_MIN = 0.75
    private const val BODYWEIGHT_FACTOR_MAX = 1.35

    /** The bodyweights the settings accept, in kilograms; anything outside is a typo. */
    val BODYWEIGHT_RANGE_KG: ClosedFloatingPointRange<Double> = 30.0..250.0

    /** The women's Olympic bar: 15 kg (IWF), where the men's is 20 kg. */
    private const val WOMENS_BAR_KG = 15.0
    private const val MENS_BAR_KG = 20.0

    fun bodyweightFactor(p: LifterProfile = profile): Double {
        val bw = p.bodyweightKg ?: return 1.0
        if (bw <= 0.0) return 1.0
        val ref = if (p.sex == Sex.FEMALE) REFERENCE_BODYWEIGHT_FEMALE_KG else REFERENCE_BODYWEIGHT_MALE_KG
        return Math.pow(bw / ref, BODYWEIGHT_EXPONENT).coerceIn(BODYWEIGHT_FACTOR_MIN, BODYWEIGHT_FACTOR_MAX)
    }

    private fun isKilogramLoad(entry: ProgressionEntry): Boolean =
        entry.unit.startsWith("kg") && entry.unit != "kg_total_load"

    /**
     * The ladder's first rung for the active lifter: the row's own floor, except
     * that a woman's empty Olympic bar weighs 15 kg, not 20.
     */
    fun floorLoad(entry: ProgressionEntry): Double? {
        val base = entry.level1 ?: return null
        if (profile.sex == Sex.FEMALE && entry.unit == "kg_total_barbell" && base == MENS_BAR_KG) {
            return WOMENS_BAR_KG
        }
        return base
    }

    /**
     * The ladder's max for the active lifter, in the row's own unit: the female
     * Advanced top for a woman, scaled for bodyweight when one is given, and put
     * back on the row's own grid (floor + k x step, never fewer than four rungs).
     * Pin stacks, bands, seconds and added-load rows are the machine's or the
     * clock's, not the lifter's, so they keep the authored top.
     */
    fun ceilingLoad(entry: ProgressionEntry): Double? {
        val authored = entry.ceiling?.load ?: return null
        if (!isKilogramLoad(entry)) return authored
        val p = profile
        val sexed = if (p.sex == Sex.FEMALE) entry.ceiling.femaleLoad ?: authored else authored
        val factor = bodyweightFactor(p)
        if (p.sex != Sex.FEMALE && factor == 1.0) return authored
        val floor = floorLoad(entry) ?: return sexed
        val step = rawStep(entry) ?: return sexed * factor
        val raw = sexed * factor
        val k = kotlin.math.floor((raw - floor) / step + 1e-9).coerceAtLeast(3.0)
        return floor + k * step
    }

    /** The ladder's own step before half-kilo quantisation; see [constantStepLadder]. */
    private fun rawStep(entry: ProgressionEntry): Double? {
        val declared = entry.increment?.takeIf { it > 0.0 }
        val finestAuthored = entry.levelValues.zipWithNext { a, b -> b - a }.filter { it > 0.0 }.minOrNull()
        val raw = listOfNotNull(declared, finestAuthored).minOrNull() ?: return null
        return if (entry.unit.contains("kg")) ((raw / 0.5).roundToInt() * 0.5).coerceAtLeast(0.5) else raw
    }

    // ------------------------------------------------------------------
    // STRENGTH TIERS - the colour of each level in the level list (owner,
    // 2026-11-11: "split up into the categories ... beginner novice middle hard
    // or also elite exactly as ... strengthlevel.com").
    //
    // The max rung IS the Advanced tier (its load is Strength Level's Advanced
    // 1RM as a 12-rep load), so every other tier is a fraction of it, read off the
    // exercise's own page in [StrengthTiers] - or the median over every lift the
    // site publishes for an exercise it does not list. Elite starts where the
    // site's Elite tier is, and the last rung the ladder lists (the hard cap) is
    // always Elite.
    // ------------------------------------------------------------------

    enum class StrengthTier { BEGINNER, NOVICE, INTERMEDIATE, ADVANCED, ELITE }

    /**
     * The band a rung belongs to when the engine has no value to compare - a rep ladder or a timed
     * row, where [strengthTierAt] answers null.
     *
     * Owner, 2026-11-21: *"make it for every level showing the group, beginner, intermediate,
     * expert, advanced etc."*. A level list drawn from [strengthTierAt] alone left some rungs
     * bandless, so the headers appeared for part of the ladder and not the rest. This is the
     * positional rule the level sheet already falls back to: the listed rungs cut into five equal
     * bands, which is what the guide's own strip draws. It never overrides a researched answer -
     * it only fills the hole.
     */
    fun strengthTierByPosition(level: Int, maxLevel: Int): StrengthTier {
        if (maxLevel <= 1) return StrengthTier.BEGINNER
        val fraction = ((level - 1).toFloat() / (maxLevel - 1)).coerceIn(0f, 1f)
        val bands = StrengthTier.entries
        return bands[(fraction * bands.size).toInt().coerceIn(0, bands.lastIndex)]
    }

    /** [novice, intermediate, elite] as fractions of advanced, for the active lifter. */
    fun tierFractions(entry: ProgressionEntry): FloatArray {
        val row = StrengthTiers.BY_SLUG[entry.slug]
        val female = profile.sex == Sex.FEMALE
        val own = if (female) row?.female ?: row?.male else row?.male
        if (own != null) return own
        val reps = isRepLadder(entry)
        return when {
            reps && female -> StrengthTiers.REP_DEFAULT_FEMALE
            reps -> StrengthTiers.REP_DEFAULT_MALE
            female -> StrengthTiers.LOAD_DEFAULT_FEMALE
            else -> StrengthTiers.LOAD_DEFAULT_MALE
        }
    }

    /** True when the tier comes from the exercise's own Strength Level page. */
    fun hasOwnTierStandard(entry: ProgressionEntry): Boolean = StrengthTiers.BY_SLUG[entry.slug]?.male != null

    private fun tierValue(entry: ProgressionEntry, level: Int, unit: WeightUnit): Double? =
        if (isRepLadder(entry)) repsAtLevel(entry, level).toDouble()
        else valueAtLevelWithCeiling(entry, level, unit)

    /** The strength tier [level] of [entry] reaches, or null outside the level system. */
    fun strengthTierAt(entry: ProgressionEntry, level: Int, unit: WeightUnit = WeightUnit.KG): StrengthTier? {
        if (!isProgressionReady(entry)) return null
        val max = effectiveMaxLevel(entry, unit).coerceAtLeast(1)
        val value = tierValue(entry, level, unit) ?: return null
        val top = tierValue(entry, max, unit) ?: return null
        if (top <= 0.0) return null
        val (novice, intermediate, elite) = tierFractions(entry).let { Triple(it[0], it[1], it[2]) }
        if (level >= max) {
            val cap = hardCapLevel(entry, unit)
            if (cap <= max) return StrengthTier.ADVANCED
            val atCap = tierValue(entry, cap, unit) ?: return StrengthTier.ADVANCED
            val eliteFrom = minOf(top * elite, atCap) - 1e-6
            return if (level > max && value >= eliteFrom) StrengthTier.ELITE else StrengthTier.ADVANCED
        }
        return when {
            value >= top * intermediate - 1e-6 -> StrengthTier.INTERMEDIATE
            value >= top * novice - 1e-6 -> StrengthTier.NOVICE
            else -> StrengthTier.BEGINNER
        }
    }

    /**
     * One exercise's state in the level system, persisted by the app
     * (WorkoutViewModel stores these as "level,stage" per exercise).
     */
    data class ProgressionState(
        val level: Int,          // main level (1-based)
        val stage: Int           // Roman stage index (1 = "I", 13 = "XIII")
    )

    /** What the setup flow turns the chosen difficulty into for one exercise. */
    data class StartingPrescription(
        val level: Int,
        val value: Double?,      // load in the exercise's unit (kg, stack step, …)
        val unit: String,
        val reps: List<Int>,     // per-set target reps, e.g. [8, 8, 8]
        val stage: Int,
        val setCount: Int,
        val restSeconds: Int
    )

    /** The next workout's suggestion after a stage advance or a level-up. */
    data class LevelProgression(
        val leveledUp: Boolean,
        val newState: ProgressionState,
        val value: Double?,      // the new level's load, null for bodyweight/duration
        val unit: String,
        val reps: List<Int>,     // the new stage's per-set targets
        val stage: Int
    )

    /** The progression entry for an exercise name, or null outside the pool. */
    fun entryFor(exerciseName: String): ProgressionEntry? =
        ExerciseProgression.forName(exerciseName)

    /**
     * Whether the exercise participates in the level system at all. Rows that
     * failed validation are excluded: the app falls back to the legacy
     * behavior for them instead of progressing on broken data.
     *
     * `requiresCoachReview` rows DO participate (owner decision 2026-09-24:
     * "Some exercises have no levels like pushups. Why?"). The flag's own
     * source note is only that the bodyweight variation ladder ORDERING is
     * heuristic — nothing unsafe hides in the numbers — and the 106-exercise
     * family it locked out (Push-Up, Chin-Ups, Dips, all the core holds and
     * stretches) was the entire visible gap in the level system. The CSV's
     * Easy/Medium/Hard start rungs are NOT trusted for these rows though:
     * [startingPrescription] falls back to Level 1 for them, so a fresh
     * exercise begins at its easiest variation rather than at the CSV's
     * guessed Hard entry point.
     */
    fun isProgressionReady(entry: ProgressionEntry?): Boolean {
        if (entry == null) return false
        if (entry.validationStatus != "valid" &&
            entry.validationStatus != "valid_but_review_recommended"
        ) return false
        return entry.levelValues.isNotEmpty() || entry.level1 != null
    }

    /**
     * True when [entry] passed validation but its ladder ordering is still
     * flagged for coach review (the bodyweight_variation family). The UI
     * treats these as fully level-managed; only the first-session start
     * derivation differs — see the comment on [isProgressionReady].
     */
    fun isCoachReviewed(entry: ProgressionEntry): Boolean = entry.requiresCoachReview

    /** Beginner premade builds only pick from this pool. */
    fun isBeginnerBuildEligible(exerciseName: String): Boolean =
        entryFor(exerciseName)?.beginnerBuildEligible == true

    // ------------------------------------------------------------------
    // Roman stages
    // ------------------------------------------------------------------

    private val ROMAN = listOf(
        "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII", "XIII"
    )

    /** Subtraction pairs for stages past XIII, longest first. */
    private val ROMAN_SUBTRACTIVE = listOf(
        1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
        100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
        10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I"
    )

    /**
     * The Roman numeral of [stage] (1-based).
     *
     * The first thirteen numerals are the table above, unchanged. PAST XIII the numeral is
     * BUILT rather than looked up: a four-set row walks seventeen stages (see [stageLadder]),
     * and a table that stopped at XIII returned an empty string for XIV-XVII - the "the 12th
     * rep level's Roman number is missing from the edit box" report. Every host (the stepper,
     * the editor's stage boxes, the level sheet) goes through this one function, so the fix
     * reaches all of them.
     */
    fun stageName(stage: Int): String {
        if (stage < 1) return ""
        ROMAN.getOrNull(stage - 1)?.let { return it }
        var remaining = stage
        val numeral = StringBuilder()
        for ((value, symbol) in ROMAN_SUBTRACTIVE) {
            while (remaining >= value) {
                numeral.append(symbol)
                remaining -= value
            }
        }
        return numeral.toString()
    }

    /**
     * The per-set reps the Roman pattern prescribes at [stage] (1-based), or
     * null when the pattern has no row there — the data-error fallback the
     * callers treat as "do not auto-progress".
     *
     * This is the STAGE's own row and nothing else. For an exercise with no
     * external load there is no other way to progress, so the level has to
     * carry reps too — see [prescribedReps], which is what the UI should
     * call. Kept as the raw lookup for the tests that assert the pattern
     * itself, and as [prescribedReps]'s own starting point.
     */
    fun romanStageReps(entry: ProgressionEntry, stage: Int): List<Int>? =
        entry.romanStages.getOrNull(stage - 1)?.takeIf { it.isNotEmpty() }

    /**
     * True when the exercise progresses by reps rather than by an external
     * load: bodyweight work (a variation ladder), holds and cardio. These are
     * the rows where "level 6" has to MEAN more work than "level 1", because
     * there is no weight on the bar to make it mean anything.
     */
    fun isRepProgressed(entry: ProgressionEntry): Boolean =
        isProgressionReady(entry) && valueKindOf(entry) != ValueKind.LOAD

    // ------------------------------------------------------------------
    // Rep ladders — the LEVEL is the rep count
    //
    // Owner ruling 2026-10-03: "changing the position of exercise i want
    // removed, instead increase the reps". A bodyweight row used to walk a
    // ladder of SUBSTITUTION MOVEMENTS — level 2 was a different exercise —
    // so the level said nothing about how much work the user was asked to do,
    // and the exercise changed without the user ever choosing to change it.
    //
    // Now the movement is fixed and the level counts reps, one per level, and
    // the row's variation ladder survives only as the BRANCH data the
    // progression offer draws from. That is the same thing the owner asked
    // for in the other direction: the exercise becomes something else only
    // when an offer is made and accepted.
    //
    // A REP LADDER is exactly a progression-ready row whose value is a
    // variation — the rows with no barbell and no clock. Duration rows (a
    // hold, a plank timed in seconds) keep their own ladder: their level
    // already means "longer hold", which is the same idea in another unit.
    // ------------------------------------------------------------------

    /** True when [entry]'s level counts reps rather than load, variation or seconds. */
    fun isRepLadder(entry: ProgressionEntry): Boolean =
        isProgressionReady(entry) && valueKindOf(entry) == ValueKind.VARIATION

    /**
     * The rep counts at which a rep ladder offers to become a harder movement.
     *
     * Grounded rather than picked: 8-12 is the range the hypertrophy
     * literature actually supports (Schoenfeld et al. 2021, the source of the
     * "8-12 hypertrophy zone"), so 12 is the first rung past which MORE REPS
     * stop being the best lever and a harder movement is the better one.
     * Above it ACSM's progression model puts local muscular endurance at high
     * repetitions - 15-25 - which is the second rung, and 50 is the ceiling
     * for work that has no load to raise at all.
     */
    val REP_CHECKPOINTS: List<Int> = listOf(12, 25, 50)
    /**
     * FALLBACK ceiling for a CORE rep ladder with no entry in [RepCeilings].
     * Every row the table covers has its own authored number; see
     * [repCeilingFor] for why the fallback still exists.
     */
    const val CORE_REP_CEILING = 50

    /**
     * FALLBACK ceiling for any other rep ladder with no entry in [RepCeilings].
     */
    const val STANDARD_REP_CEILING = 25

    /** Roughly how many rungs a rep ladder should have. See [repStepFor]. */
    private const val REP_LADDER_RUNGS = 10

    /**
     * A rung never adds fewer than this many reps ONCE THE LADDER HAS ROOM to
     * do it. See [repStepFor].
     */
    private const val MIN_REPS_PER_STEP = 2

    /**
     * The fewest rungs a rep ladder may be cut into. Below this it stops reading
     * as a ladder, which is why [repStepFor] will shrink a step rather than let
     * a thin row collapse to two rungs. See [repStepFor] and [repStepCeiling].
     */
    private const val MIN_REP_RUNGS = 4

    /**
     * Below this span a one-rep step is allowed, because there is no room for
     * anything else. A handstand push-up's authored ceiling is 12 against a
     * floor of 8: four reps of span cannot produce a five-rung ladder that also
     * steps by two. See [repStepFor].
     */
    private const val MIN_SPAN_FOR_A_BIGGER_STEP = MIN_REPS_PER_STEP * 3

    /**
     * THE FIRST RUNGS OF EVERY REP LADDER - the owner's ruling of 2026-10-16.
     *
     * Owner, 2026-10-16: *"Rep floor: start at 1 (4 for the hard variations), climb 4 to 8, then
     * 8-12"*.
     *
     * WHAT WAS WRONG, as a number: every rep ladder in the pool started at EIGHT. 430 rows carry
     * `rep_min = 8` in the CSV and the rest fell back to a constant that was also 8 - and 8 is the
     * BOTTOM OF THE HYPERTROPHY WINDOW, which is where a *working weight* lives, not where a
     * bodyweight ladder begins. A beginner arriving at a push-up ladder was told to do 8 reps at
     * level 1: for leverage work that is not a starting point, it is a target they may not reach,
     * and the ladder had nowhere left to climb below it.
     *
     * So the ladder now starts at the bottom of the movement and WARMS UP INTO the window:
     *
     *   1 -> 4 -> 8 -> 12, then the row's own step
     *
     * and a HARD VARIATION starts at 4 rather than 1, because one rep of a handstand push-up or a
     * one-arm row is not a prescription any more than eight were: the owner's own carve-out, and
     * the reason this is a list rather than a formula (the first rung of a ramp is a decision).
     *
     * The ramp's top is 12 for both - the top of the hypertrophy window, which is the number the
     * old floor was trying to express - so every ladder still arrives exactly where it used to
     * start, and every rung above it is unchanged in KIND (the row's own step, [repStepFor]).
     */
    private val ORDINARY_REP_RAMP = listOf(1, 4, 8, 12)
    private val HARD_VARIATION_REP_RAMP = listOf(4, 8, 12)

    /**
     * The ceiling at or below which a movement is a HARD VARIATION for the ramp above.
     *
     * Read off the row's OWN authored ceiling in [RepCeilings], never its name: a movement whose
     * ladder never leaves the hypertrophy window (12-15) is one whose difficulty is leverage rather
     * than load - a handstand push-up, a pistol squat, a one-arm row - and those are exactly the
     * rows where a single prescribed rep is meaningless. A row with room above 15 climbs like
     * ordinary work, so it starts from one.
     */
    private const val HARD_VARIATION_CEILING = 15

    fun isHardVariation(entry: ProgressionEntry): Boolean =
        repCeilingFor(entry) <= HARD_VARIATION_CEILING

    // ------------------------------------------------------------------
    // Step-counted ladders
    //
    // Owner, 2026-10-24 (dashboard task_5u1n4l5m063l3m203045583y): "Some exercises like heel
    // to toes walk have reps instead of steps."
    //
    // A walked drill is not counted in reps. What one rep of a heel-to-toe walk covers depends
    // on the room, and "12 reps" of it describes nothing a user can execute or count; the
    // balance drill is written and coached in STEPS. So these rows carry their OWN ladder, in the
    // same authored spirit as [RepCeilings]: a floor, a ceiling and a step, and the rungs are
    // linear because a step is a step (unlike a rep ladder, which warms up through
    // [ORDINARY_REP_RAMP] to reach the first real prescription).
    //
    // Only the rows whose work IS that count belong here. A walking lunge and a step-up are
    // prescribed per leg in reps and are NOT step counts; a row moves into this table when its
    // own movement is measured that way, never because its name says "walk".
    private data class StepLadder(val first: Int, val last: Int, val step: Int)

    private val STEP_LADDERS: Map<String, StepLadder> = mapOf(
        // 10 steps is the short end of a balance drill; 100 is past the point where the walking
        // stops being the practice. 10 a rung gives a ten-rung ladder that lands on 100 exactly.
        "heel_to_toe_walk" to StepLadder(first = 10, last = 100, step = 10),
        // A crawl travels in strides of a few paces: 5 is one short pass, 50 a long one.
        "bear_crawl" to StepLadder(first = 5, last = 50, step = 5),
    )

    private fun stepLadder(entry: ProgressionEntry): StepLadder? = STEP_LADDERS[entry.slug]

    /**
     * True when [entry]'s repeated work is counted in STEPS rather than reps.
     *
     * The display layer asks this through [repUnitKeyFor] so a walked drill says "10 / 10 / 10
     * steps" and never "Reps" - the word is a property of the exercise, and it is read here
     * rather than from a name so a rename cannot re-word a prescription.
     */
    fun countsInSteps(entry: ProgressionEntry): Boolean = stepLadder(entry) != null

    /** The string key for how [entry]'s repeated work is counted: "steps" or "reps". */
    fun repUnitKey(entry: ProgressionEntry): String = if (countsInSteps(entry)) "steps" else "reps"

    /** [repUnitKey] for a name, defaulting to reps for anything outside the pool. */
    fun repUnitKeyFor(exerciseName: String): String =
        entryFor(exerciseName)?.let { repUnitKey(it) } ?: "reps"

    /** The ladder's opening rungs, warm-up included: see [ORDINARY_REP_RAMP]. */
    fun repRamp(entry: ProgressionEntry): List<Int> =
        if (isHardVariation(entry)) HARD_VARIATION_REP_RAMP else ORDINARY_REP_RAMP

    /** The top of the ramp - where the stepped part of the ladder takes over. */
    private fun repRampTop(entry: ProgressionEntry): Int = repRamp(entry).last()

    /**
     * The rep count the ladder STARTS at: the first rung of the ramp.
     *
     * The row's declared `rep_min` is deliberately not consulted here any more. It is 8 wherever it
     * is set at all - the bottom of the hypertrophy window - so as a FLOOR it described the wrong
     * end of a beginner's ladder, which is the whole finding above. Nothing else read it: the
     * range-based rows ([prescribedReps]' non-ladder half) still walk `repMin` to `repMax`
     * themselves, and are untouched by this.
     */
    fun repFloorOf(entry: ProgressionEntry): Int = stepLadder(entry)?.first ?: repRamp(entry).first()

    /**
     * True when [entry] is core work, by the CATALOG's own primary muscle
     * through the app's existing broad-topic mapping, never by the name. "Plank"
     * and "Dead Bug" say nothing about the mover; the catalog does.
     */
    private fun isCoreRepRow(entry: ProgressionEntry): Boolean {
        val muscle = ExerciseCatalog.entryForId(entry.id)?.muscle ?: return false
        return WorkoutTemplates.getTopicForMuscle(muscle) == "Core"
    }

    /**
     * The most reps this exercise's ladder will ever ask for, and it is NOT the
     * same number for every row.
     *
     * [RepCeilings] carries an authored number for every one of the 116
     * bodyweight rep ladders, because a flat cap was wrong at both ends: it sent
     * a glute bridge to 25 reps when ordinary programming is 30-50, and a
     * handstand push-up to the same 25 when the movement itself ends near 12.
     *
     * The muscle fallback behind it is only a FALLBACK now - for a row added to
     * the pool after the table was written, or a user's own custom exercise,
     * which has no catalog row to ask. It keeps the old core/non-core split:
     * high-rep core work is how core training is ordinarily written, while 25
     * strict pull-ups is already an elite bodyweight standard. A row that falls
     * through is a row nobody authored a ceiling for, so the coverage test
     * fails the build rather than letting one ship silently.
     */
    fun repCeilingFor(entry: ProgressionEntry): Int {
        stepLadder(entry)?.let { return it.last }
        val authored = RepCeilings.forSlug(entry.slug)
            ?: if (isCoreRepRow(entry)) CORE_REP_CEILING else STANDARD_REP_CEILING
        if (profile.sex != Sex.FEMALE) return authored
        // A WOMAN'S CEILING (2026-11-11): the authored number is the 80 kg man's,
        // so it is scaled by Strength Level's own female/male ratio for the same
        // movement (push-ups 31 / 60, sit-ups 73 / 84), or by the family median
        // where the site does not list it - upper-body pushing and pulling ~0.6,
        // core and legs ~0.8. Never below 12 (the first progression checkpoint),
        // and a ceiling already under 12 stays where it is.
        val factor = StrengthTiers.BY_SLUG[entry.slug]?.femaleRepFactor
            ?: if (ExerciseCatalog.entryForId(entry.id)?.muscle in StrengthTiers.UPPER_BODY_MUSCLES)
                StrengthTiers.FEMALE_REP_FACTOR_UPPER else StrengthTiers.FEMALE_REP_FACTOR_LOWER
        return (authored * factor).roundToInt().coerceAtLeast(minOf(authored, REP_CHECKPOINTS.first()))
    }

    /**
     * True when [entry]'s ceiling came from the authored table rather than the
     * muscle fallback. Exposed so the coverage test can name the rows that
     * would silently get the flat cap.
     */
    fun hasAuthoredRepCeiling(entry: ProgressionEntry): Boolean =
        RepCeilings.forSlug(entry.slug) != null || countsInSteps(entry)

    /**
     * How many reps one level adds, which is not one for every row either.
     *
     * The rule is about the RUNG rather than the rep: the rung is what the user
     * sees, counts and navigates, and a ladder of 43 rungs that each add a
     * single rep is the defect that started this ("1 rep is basically
     * nothing"). So every rep ladder is built to roughly [REP_LADDER_RUNGS]
     * rungs and the step is whatever reaches the row's own ceiling in that
     * many: 2 for an ordinary 12-to-25 span, 4 for core's 12-to-50. A ladder
     * with no room for that rule - a skill row whose whole range is four reps
     * wide - steps by one rather than collapsing to three rungs. It is derived
     * from the row's own floor and its authored ceiling, never from its name.
     */
    /**
     * How many reps the exercise's Roman pattern adds WITHIN one level: the
     * largest climb any stage asks for over its stage-I row, across the sets.
     *
     * A property of the published pattern, never of the name. Crunches' pattern
     * runs [8,8,8] ... [12,12,12], so its climb is 4. It is the number that
     * decides whether a level's own band can hold the stage climb - see
     * [repStepFor] - which is what stops a level-up from demoting the reps.
     */
    fun stageClimb(entry: ProgressionEntry): Int {
        val first = romanStageReps(entry, 1) ?: return 0
        var climb = 0
        for (stage in 1..patternLength(entry)) {
            val row = romanStageReps(entry, stage) ?: continue
            row.forEachIndexed { i, reps ->
                val delta = reps - (first.getOrNull(i) ?: reps)
                if (delta > climb) climb = delta
            }
        }
        return climb
    }

    /**
     * The most reps a level may add and still leave a walkable ladder: one that
     * cuts the span into at least [MIN_REP_RUNGS] rungs. See [repStepFor].
     */
    private fun repStepCeiling(span: Int): Int =
        (span / (MIN_REP_RUNGS - 1)).coerceAtLeast(1)

    /**
     * How many reps one level adds, and it is not one number for every row.
     *
     * Two things set it now, and the first is the one that was missing.
     *
     * 1. **A level's band must hold the whole Roman climb** ([stageClimb]). The
     *    stage resets to I when the level advances, so a level that added fewer
     *    reps than its own pattern climbs would hand the user back FEWER reps on
     *    the level-up - a demotion at the exact moment they earned a level.
     *    Owner report 2026-10-06: a rep-only row finishing level 3 at its top
     *    stage dropped on level 4 "as if the weight would have been increased".
     *    The pattern is a climb of 4 for most rep rows, so a roomy ladder now
     *    steps by 5 - "1 level is 5 reps", the owner's own number.
     * 2. **The span still decides the rest**, rounded rather than floored so the
     *    ordinary 17-rep span does not become a step of 1 (17 / 10 == 1), which
     *    was the ladder of near-identical rungs this replaced.
     *
     * Where those two disagree - a four-rep-wide skill row cannot hold a
     * five-rep step AND four rungs - the step wins the ladder and the climb is
     * SCALED into the band instead; see [prescribedReps]. Every value here is
     * derived from the row's own floor, ceiling and pattern, never its name.
     */
    fun repStepFor(entry: ProgressionEntry): Int {
        // A STEP LADDER's rung is its own authored number and nothing else: a walk climbs by
        // steps, not by a rep step rescaled through a Roman pattern.
        stepLadder(entry)?.let { return it.step }
        // MEASURED FROM THE FLOOR, and deliberately NOT from the top of the ramp: the ramp moved
        // where the ladder STARTS, and the owner's 2026-10-16 ruling changes nothing about how far
        // apart the rungs are above it. Measuring from the ramp's top instead would have silently
        // re-cut every step in the pool (a 25-rep push-up's step fell from 5 to 3, and the "one
        // level is 5 reps" rule with it), which is a different change than the one that was asked
        // for. So the span stays as it was and only the rung VALUES below it changed.
        val span = (repCeilingFor(entry) - repFloorOf(entry)).coerceAtLeast(1)
        val spanStep = (span.toDouble() / REP_LADDER_RUNGS).roundToInt().coerceAtLeast(1)
        val spanBased = if (span >= MIN_SPAN_FOR_A_BIGGER_STEP) {
            spanStep.coerceAtLeast(MIN_REPS_PER_STEP)
        } else spanStep
        val climbStep = stageClimb(entry) + 1
        return maxOf(spanBased, climbStep)
            .coerceAtMost(repStepCeiling(span))
            .coerceAtLeast(1)
    }

    /**
     * The per-set rep target a rep ladder asks for at [level]: one STEP more
     * than the level below, from the row's own floor to [repCeilingFor].
     *
     * The floor is the row's declared minimum, and a row that declares none
     * starts at 8 rather than 1: one rep is not a prescription for anything,
     * and the supported range begins at the bottom of the hypertrophy window.
     */
    fun repsAtLevel(entry: ProgressionEntry, level: Int): Int {
        // STEPS FIRST: a walked drill's rung is floor + step x (level - 1), with no ramp and no
        // Roman climb doing the arithmetic. Past the top rung the count keeps climbing, the same
        // rule the rep ladders follow - the max is a marker, not a wall.
        stepLadder(entry)?.let { ladder ->
            val raw = ladder.first + ladder.step * (level - 1)
            val rungs = (ladder.last - ladder.first) / ladder.step + 1
            return if (level <= rungs) raw.coerceIn(ladder.first, ladder.last)
            else raw.coerceAtLeast(ladder.first)
        }
        val ramp = repRamp(entry)
        val floor = ramp.first()
        val top = repCeilingFor(entry)
        // THE RAMP FIRST, verbatim: 1 / 4 / 8 / 12 (or 4 / 8 / 12 on a hard variation). These are
        // the rungs the owner named, so they are written down rather than derived - a formula that
        // happened to produce them would be one edit away from not doing so.
        if (level <= ramp.size) return ramp[level - 1].coerceAtMost(top).coerceAtLeast(1)
        val step = repStepFor(entry)
        val rungs = repRungs(entry)
        // Past the top rung the climb continues: the max is a marker, not a wall
        // (owner 2026-10-13). It continues FROM THE CEILING by one step a rung
        // (2026-11-11): continuing the raw arithmetic instead jumped a 25-rep
        // push-up straight to 32 - seven reps for one level, where every rung
        // below it was five - and left no rung inside the hard cap at all.
        if (level > rungs) return top + step * (level - rungs)
        val raw = ramp.last() + step * (level - ramp.size)
        return raw.coerceIn(floor, top)
    }

    /** How many rungs the ladder has: the ramp's, then the stepped ones up to the ceiling. */
    fun repRungs(entry: ProgressionEntry): Int {
        stepLadder(entry)?.let { return (it.last - it.first) / it.step + 1 }
        val ramp = repRamp(entry)
        val top = repCeilingFor(entry)
        // A ladder whose ceiling is INSIDE the ramp (a handstand push-up tops out at 12) is just
        // the part of the ramp that fits, and must not claim rungs above its own ceiling.
        if (top <= ramp.last()) return ramp.count { it <= top }.coerceAtLeast(1)
        val step = repStepFor(entry)
        // CEILING, not floor: a remaining span of 7 with a step of 2 is four rungs by integer
        // division, whose top rung is 14 of a declared 15 - so the ladder stopped one rep short of
        // the ceiling it was built to reach, and the ceiling itself was therefore unreachable.
        // Rounding up makes the last rung land on it, which repsAtLevel's coerceIn then holds.
        return ramp.size + ((top - ramp.last() + step - 1) / step)
    }

    /**
     * The first level whose reps reach or pass [reps].
     *
     * This is the right inverse for a checkpoint, because the rungs are a STEP
     * apart and a checkpoint usually does not land on one: with core's step of
     * 4 the 25-rep checkpoint is first reached at 28. Asking for the NEAREST
     * rung instead would hand back the level below it, 24 reps, and report
     * that the checkpoint had been passed before it was.
     */
    fun levelReachingReps(entry: ProgressionEntry, reps: Int): Int {
        // THE INVERSE IS READ OFF THE LADDER ITSELF now, one rung at a time, instead of being
        // solved arithmetically. The arithmetic assumed the whole ladder was one arithmetic
        // sequence stepping up from the floor, and with a RAMP at the bottom (1 -> 4 -> 8 -> 12,
        // then the row's step) that is no longer true: the closed form answered level 4 for a
        // checkpoint of 8 reps, which is a rung the ramp reaches at level 3. A ladder of at most a
        // dozen rungs is cheaper to walk than to describe, and it cannot disagree with [repsAtLevel]
        // because it asks it.
        if (reps <= repsAtLevel(entry, 1)) return 1
        for (level in 2..repRungs(entry)) {
            if (repsAtLevel(entry, level) >= reps) return level
        }
        return repRungs(entry)
    }

    /**
     * The checkpoint this level reaches, or null when it reaches none.
     *
     * "Reaches" means the level's reps have reached or passed the checkpoint:
     * the user who declines at 12 and climbs on is owed the next one, not told
     * the offer expired.
     *
     * AT THE TOP RUNG the next checkpoint is owed even when the rungs stop short
     * of it, because that is where the user would otherwise be stuck with
     * nothing to climb to and nothing offered: a non-core ladder tops out at
     * 24 reps with the 25 checkpoint exactly one rung above it. This is also
     * what makes the last decline final, because declining at the top records
     * the last checkpoint and there is no rung above it to re-arm at.
     */
    fun repCheckpointAtLevel(entry: ProgressionEntry, level: Int): Int? {
        if (!isRepLadder(entry)) return null
        val reps = repsAtLevel(entry, level)
        val reached = REP_CHECKPOINTS.lastOrNull { reps >= it }
        if (level < repRungs(entry)) return reached
        // AT THE TOP RUNG the final checkpoint is what is owed, even when the
        // rungs stop short of it. Reporting the last one REACHED here would be
        // the stale answer - a user on core's 48-rep top rung would be told the
        // 25 checkpoint was still pending, long after they passed it - and it
        // would make declining at the top look repeatable when there is nothing
        // above to re-arm at.
        return REP_CHECKPOINTS.last()
    }

    /** The first checkpoint strictly above [reps], where a declined offer returns. */
    fun nextRepCheckpoint(afterReps: Int): Int? =
        REP_CHECKPOINTS.firstOrNull { it > afterReps }

    /**
     * Whether [state] on [entry] is currently OWED a progression offer.
     *
     * This is the whole decline lifecycle in one pure function, and it lives
     * here rather than in the view model because the rule is the engine's: the
     * offer appears at a checkpoint, and declining at one checkpoint only
     * silences THAT one - the next checkpoint re-arms it. The owner's words:
     * "progressions dont have to only show at max level... and then if the user
     * chooses no, the exercise could go on with the level higher, lets say max
     * is 25 levels with reps 25, if the user then chooses the progression then
     * change the exercise, if he doesnt simply keep incrementing to maybe 50
     * and then a show progression again".
     *
     * [declinedAtReps] is the rep count the user last declined, or null when
     * nothing was declined. It is deliberately NOT a boolean: a boolean cannot
     * express "not yet", which is the whole point of the re-arm.
     *
     * For a LOAD row [declinedAtReps] is ignored and the answer is simply
     * [isMastered] — its ladder genuinely ends, so there is nothing to re-arm.
     */
    fun isProgressionPending(
        entry: ProgressionEntry,
        state: ProgressionState,
        declinedAtReps: Int?,
    ): Boolean {
        if (!isMastered(entry, state)) return false
        val checkpoint = repCheckpointAtLevel(entry, state.level)
            ?: return declinedAtReps == null
        return declinedAtReps == null || declinedAtReps < checkpoint
    }

    /**
     * The per-set reps to prescribe at a [level]/[stage] of [entry].
     *
     * For a LOAD row this is exactly the Roman stage's own row — the load
     * already carries the progression, so the reps stay put.
     *
     * For a REP LADDER (a bodyweight row with no barbell) the LEVEL is the rep
     * count — one more rep per level — and the Roman stage distributes that
     * count across the sets using the row's own cascade shape. See
     * [isRepLadder] for why the level stopped naming a different movement.
     *
     * For the remaining rep-progressed rows (holds, cardio, anything measured
     * in seconds) the reps rise with the level on a linear scale between
     * repMin and repMax, and the stage adds its own increment on top. Two
     * properties this guarantees, both requested by the owner and both
     * previously untrue:
     *
     *  - reps never DROP when the level changes. Stage I is the pattern's
     *    floor ([8,8,8]), so a level-up used to reset a set of 12s back to
     *    8s — a demotion the user could see on the card.
     *  - each level's ceiling is strictly higher than the level below, up to
     *    the row's own [repMax] ceiling. [repMin] is the floor at level 1.
     *
     * Returns null only for the data-error case (no pattern row at the
     * stage), matching [romanStageReps] so every caller keeps its existing
     * "do not auto-progress on bad data" behaviour.
     */
    /**
     * The stage's per-set targets for a routine row carrying [setCount] sets.
     *
     * A published pattern is often narrower than the goal template's set
     * count — the bent-over dumbbell row's pattern is [8, 8, 8] while the
     * hypertrophy template stores 4 sets — and the workout card renders BOTH:
     * the set pills and "Satz n von 4" come from the routine row, the per-set
     * targets from the pattern. Beyond the pattern's width the last set's
     * target repeats, which is the same rule the set-target resolver applies
     * when it answers "what does set N ask" — so the banner that promises
     * every set's target lists all of them instead of leaving the extra sets
     * to be guessed. A [setCount] no larger than the pattern is returned
     * untouched: a narrower row keeps its own published shape.
     */
    fun stageTargetsForSets(
        entry: ProgressionEntry,
        level: Int,
        stage: Int,
        setCount: Int
    ): List<Int> {
        if (setCount <= 0) return prescribedReps(entry, level, stage).orEmpty()
        // A ROW THAT TRAINS FEWER SETS THAN THE PATTERN IS ASKED FOR FEWER TARGETS - the
        // owner, 2026-11-20: *"when it does change, then inside the My Workout tab, make sure
        // that the sets are actually adapted for if it's 2 sets, sets that it is only showing
        // two times the repetition and not three times. It's been adapted for four sets but it
        // hasn't been adapted for two sets"*. [stageRepsForSets] shapes the rung in both
        // directions.
        //
        // AND IT IS THE ONLY LOOKUP THAT KNOWS THE STAGE IS SET-SHAPED. The old first line read
        // the RAW pattern at [stage], so a four-set row's stages 14-17 (see [stageLadder]) had
        // no row at all, returned an empty list, and the live card fell from the per-set banner
        // to the plain summary - the "this exercise has a completely different reps card"
        // report. [stageRepsForSets] maps the shaped step back to its base stage before reading
        // the pattern.
        return stageRepsForSets(entry, level, stage, setCount)
    }

    /**
     * THE REPS FALL AS THE PLATES RISE, above the working-load rung.
     *
     * The ladder climbs past the max rung to the absolute human ceiling - a 1RM-scale load (see
     * [ABSOLUTE_MAX_OVER_MAX]) - so the 8-12 target the rung carries at the max cannot be asked
     * for there: an 8-rep set at a 1RM is work nobody can do, and the last card said exactly
     * that. So from [effectiveMaxLevel] to [hardCapLevel] the target tapers, on all sets at once,
     * down to a single rep on the final rung:
     *
     *     level 39 (max, 42 kg/hand) -> 8 / 8 / 8     the researched working load
     *     level 47 (58 kg/hand)      -> 6 / 6 / 6     halfway up the climb
     *     level 53 (68 kg/hand)      -> 3 / 3 / 3     the max-effort range starts
     *     level 54 (70 kg/hand)      -> 2 / 2 / 2
     *     level 55 (74 kg/hand)      -> 1 / 1 / 1     the ceiling, and it says so
     *
     * The descent is spread over the rungs the ladder actually has, so it lands on 1 exactly at the
     * top and never below it, and it keeps every set of a stage together: the same set-to-set shape
     * the pattern already draws, only smaller. The final three rungs are pinned to 3 / 2 / 1 rather
     * than left to rounding, so the strength end of the ladder reads as one.
     *
     * Levels AT OR BELOW the max are returned untouched - that is the region the ladder is
     * trained in, and its prescription is the authored 8-12 working set.
     *
     * The alternative the owner offered - stopping the ladder at the last honest 8-12 load - is
     * what the app had before his 2026-11-21 correction, and it is what he rejected: the last rung
     * then read as the strongest WORKING set while calling itself the maximum a human can lift.
     * A ladder that reaches a real maximum has to say what that maximum asks for, and it does not
     * ask for eight reps.
     */
    /**
     * True only on a LOAD rung ABOVE the exercise's max working rung - the stretch of a ladder a
     * user can never reach by climbing normally.
     *
     * This is what earns the "(nRM)" tag on the card, and it is keyed to the RUNG, not to the rep
     * count alone. A clean's working sets are two or three reps, so a rep-count test tagged its
     * level 1 as "max effort" - the tag has to say "this rung is past the ladder's working load",
     * which only a rung above [effectiveMaxLevel] can say.
     */
    fun isMaxEffortRung(entry: ProgressionEntry, level: Int): Boolean =
        isProgressionReady(entry) &&
            valueKindOf(entry) == ValueKind.LOAD &&
            level > effectiveMaxLevel(entry)

    private fun loadRepsAtLevel(
        entry: ProgressionEntry,
        level: Int,
        base: List<Int>
    ): List<Int> {
        val max = effectiveMaxLevel(entry).coerceAtLeast(1)
        if (level <= max || base.isEmpty()) return base
        val cap = hardCapLevel(entry)
        if (cap <= max) return base
        // THE LAST THREE RUNGS ARE THE MAX-EFFORT RANGE, 3 - 2 - 1. Owner, 2026-11-21: *"id do the
        // 1-3 reps as it approaches the ceiling the last one being 1 rep and showing something
        // like (1RM)"*. Below them the target comes down from the working pattern in even steps
        // and stops at four, so the strength end of the ladder is exactly three rungs wide and
        // the card that says "max" says it with one rep.
        if (level >= cap - 2) {
            // Never MORE than the working pattern already asks: a two-rep row does not climb to
            // three just because the ladder has a strength end.
            val top = minOf(3, base.maxOrNull() ?: 3).coerceAtLeast(1)
            return List(base.size) { (cap - level + 1).coerceIn(1, top) }
        }
        val last = (cap - 3).coerceAtLeast(max + 1)
        val span = (last - max).coerceAtLeast(1)
        val t = ((level - max).toDouble() / span).coerceIn(0.0, 1.0)
        return base.map { working ->
            // A row that already trains under four reps has nothing to taper into; it keeps its
            // own target instead of being inflated toward the floor.
            val floor = minOf(4, working)
            (working - (working - floor) * t).roundToInt().coerceIn(floor, working)
        }
    }

    /**
     * The reps a STAGE row shows in the level UI, which is [prescribedReps] with
     * one exception: a DURATION row shows none.
     *
     * A timed exercise carries a Roman rep pattern like every other row - that is
     * the shape its ladder was published with - but its work is measured in
     * SECONDS, so a stage list printing "8 / 8 / 8 reps" beside a jumping jack told
     * the user the wrong unit for the exercise the level system had just learned to
     * time (owner, 2026-10-09: "it shows reps in the card yet the exercise is based
     * on time and has a timer????"). The row's own seconds live on the LEVEL
     * ([prescribedValueAtLevel]), not on the stage, so an empty list is the honest
     * answer here and the stage row shows its numeral alone.
     */
    fun stageRowReps(entry: ProgressionEntry, level: Int, stage: Int): List<Int> =
        if (isDurationBased(entry)) emptyList() else prescribedReps(entry, level, stage).orEmpty()

    fun prescribedReps(entry: ProgressionEntry, level: Int, stage: Int): List<Int>? {
        val base = romanStageReps(entry, stage) ?: return null
        if (!isProgressionReady(entry)) return base
        // A LOAD keeps its authored pattern up to the max rung and TAPERS above it: by the last
        // rung the ladder is a 1RM-scale load (see [ABSOLUTE_MAX_OVER_MAX]), and an 8-12 rep
        // target at a 1RM is work nobody can do. See [loadRepsAtLevel].
        if (valueKindOf(entry) == ValueKind.LOAD) return loadRepsAtLevel(entry, level, base)

        // A REP LADDER: the level IS the rep count, and the Roman stage
        // distributes it across the sets using the row's OWN cascade shape —
        // the extra reps walk forward, one set at a time, so the set the user
        // reaches last is the one that grows. The shape is read off the stored
        // pattern (each stage's row minus stage I's row) rather than
        // re-derived by a formula, because the pattern is the published part
        // and a formula that quietly disagreed with it would be invisible.
        //
        // This is what the owner chose between two readings of "the roman
        // number changes the reps per set": cascading forward, the shape the
        // pool already carries.
        if (isRepLadder(entry)) {
            val floorRow = romanStageReps(entry, 1) ?: return base
            val target = repsAtLevel(entry, level)
            val floor = repFloorOf(entry)
            val top = repCeilingFor(entry)
            // The pattern's climb is SCALED into the level's own band, so the
            // band always fits inside one step: the top of level L sits one rep
            // below the start of level L+1, whatever the pattern gives. The
            // SHAPE is still the pattern's own - the extra reps walk forward,
            // one set at a time - only its magnitude is normalised to the step.
            // That is what keeps [repStepFor]'s no-demotion promise true even on
            // a row whose pattern climbs more than its step: a 25-rep-ceiling
            // push-up steps by 2, so its climb of 4 is compressed to fit.
            val band = (repStepFor(entry) - 1).coerceAtLeast(0)
            val climb = stageClimb(entry)
            val scale = if (climb > 0) band.toDouble() / climb else 0.0
            // The ceiling caps the rungs inside the ladder; past the top rung the
            // climb continues, so the picker's rung above the max shows a bigger
            // number instead of repeating the ceiling (owner 2026-10-13).
            //
            // INSIDE THE LADDER THE BAND IS CAPPED BY THE NEXT RUNG, taken from the ladder itself
            // rather than from the row's step. The stage climb rides on top of the level's target,
            // so the two have to fit in the gap between this rung and the next - or a level-up
            // DEMOTES the reps, which is the one thing this whole function promises not to do. That
            // gap was always one step wide and the step-sized [band] above matched it by
            // construction; the owner's 2026-10-16 ramp (1 -> 4 -> 8 -> 12) is NOT evenly stepped,
            // so the gap is no longer the step and the band has to ask the ladder what it is. A
            // back extension's level 2 opens on 4 reps, and its level 1 could reach 5 under the old
            // band - a demotion the moment the user earned a level.
            val upper = if (level <= repRungs(entry)) {
                minOf(top, repsAtLevel(entry, level + 1) - 1).coerceAtLeast(target)
            } else Int.MAX_VALUE
            return base.indices.map { i ->
                val delta = base[i] - (floorRow.getOrNull(i) ?: base[i])
                (target + (delta * scale).roundToInt()).coerceIn(floor, upper)
            }
        }

        val min = entry.repMin ?: base.minOrNull() ?: return base
        val max = entry.repMax ?: min
        if (max <= min) return base
        val effMax = effectiveMaxLevel(entry).coerceAtLeast(1)
        val span = (effMax - 1).coerceAtLeast(1)
        // How far up the rep range this level sits, 0 at level 1 and 1 at the
        // top of the ladder.
        val progress = (level - 1).toDouble() / span
        val levelBase = min + ((max - min) * progress)
        // The stage still counts inside the level, but capped at repMax so a
        // deep stage cannot ask for more reps than the row's ceiling allows.
        val stageBonus = (base.maxOrNull() ?: min) - min
        val target = (levelBase + stageBonus).roundToInt().coerceIn(min, max)
        // Never below what the stage alone asked for, and never below the
        // row's floor: reps must not fall when the level changes.
        val floor = (base.maxOrNull() ?: min).coerceIn(min, max)
        return base.map { target.coerceAtLeast(floor) }
    }

    /** How many stages the exercise's Roman pattern defines. */
    fun patternLength(entry: ProgressionEntry): Int =
        entry.romanStages.count { it.isNotEmpty() }.coerceAtLeast(1)

    /** How many Roman stages a row that trains [setCount] sets climbs through. */
    fun patternLength(entry: ProgressionEntry, setCount: Int): Int =
        if (setCount <= 0) patternLength(entry) else stageLadder(entry, setCount).size

    /** One rung of a set-shaped ladder: the pattern stage it reads, and its per-set reps. */
    data class StageRung(val baseStage: Int, val reps: List<Int>)

    /**
     * The stage ladder of [entry] shaped to a row that trains [setCount] sets.
     *
     * ONE ROMAN NUMBER IS ONE STEP OF ONE SET. A published pattern is a cascade -
     * I [8,8,8], II [9,8,8], III [9,9,8], IV [9,9,9], ... - so its thirteen rows are
     * twelve steps, four per set, and a level climbed twelve Roman steps on a
     * three-set row. Owner, 2026-11-20: *"The amount of Roman number levels or stages
     * as you call in between each state, each level should be increased then if the
     * exercise has three or more or less sets. So if the exercise has two sets for
     * example it wouldn't 12 Roman steps but only 8."* So the climb is counted in
     * SET-STEPs: two sets walk 9 numerals (8 steps), three sets 13 (12 steps), four
     * sets 17 (16 steps) - the same pattern, read at the width the row actually
     * trains.
     *
     * FEWER SETS THAN THE PATTERN: each row keeps its first [setCount] values and the
     * rungs that no longer differ are folded, so two sets walk [8,8] - [9,8] - [9,9] -
     * [10,9] ... instead of repeating a third value the row never trains.
     *
     * MORE SETS THAN THE PATTERN: the same cascade carries on onto the extra sets, one
     * set at a time, from the pattern's first row to its last - so four sets climb
     * [8,8,8,8] - [9,8,8,8] - [9,9,8,8] ... - [12,12,12,12] in sixteen steps instead of
     * twelve.
     *
     * Every rung remembers the PATTERN stage it reads ([StageRung.baseStage]) so the
     * level's own prescription - a rep ladder's per-level target, the level-up maths -
     * keeps being read from the row that was published, never from a number this
     * reshaping invented.
     */
    fun stageLadder(entry: ProgressionEntry, setCount: Int): List<StageRung> {
        val base = entry.romanStages.withIndex().filter { it.value.isNotEmpty() }
        if (base.isEmpty()) return listOf(StageRung(1, emptyList()))
        val rows = base.map { it.value }
        val width = rows.maxOf { it.size }
        if (setCount <= 0 || setCount == width) {
            return base.map { StageRung(it.index + 1, it.value) }
        }
        val out = ArrayList<StageRung>(rows.size + 4)
        var previous: List<Int>? = null
        fun add(baseStage: Int, reps: List<Int>) {
            if (reps == previous) return
            out += StageRung(baseStage.coerceIn(1, rows.size), reps)
            previous = reps
        }
        if (setCount < width) {
            base.forEach { add(it.index + 1, it.value.take(setCount)) }
            return out
        }
        val first = rows.first()
        val last = rows.last()
        fun at(row: List<Int>, index: Int) = row.getOrElse(index) { row.last() }
        val steps = ((rows.size - 1).toDouble() * setCount / width).roundToInt().coerceAtLeast(1)
        for (step in 0..steps) {
            val reps = (0 until setCount).map { index ->
                val from = at(first, index)
                val climb = (at(last, index) - from).coerceAtLeast(0)
                val raised = (step + setCount - 1 - index) / setCount
                from + raised.coerceIn(0, climb)
            }
            add(1 + (step.toDouble() * (rows.size - 1) / steps).roundToInt(), reps)
        }
        return out
    }

    /**
     * The per-set reps [stage] asks for on a row that trains [setCount] sets.
     *
     * The stage is read through [stageLadder], so the numeral the user sees and the
     * reps beside it always describe the same rung; the level's own scaling is still
     * [prescribedReps], read at the rung's underlying pattern stage.
     */
    fun stageRepsForSets(
        entry: ProgressionEntry,
        level: Int,
        stage: Int,
        setCount: Int
    ): List<Int> {
        if (setCount <= 0) return stageRowReps(entry, level, stage)
        if (isDurationBased(entry)) return emptyList()
        val ladder = stageLadder(entry, setCount)
        val rung = ladder.getOrNull(stage - 1) ?: ladder.lastOrNull() ?: return emptyList()
        val reps = prescribedReps(entry, level, rung.baseStage) ?: rung.reps
        if (reps.isEmpty()) return emptyList()
        return if (reps.size >= setCount) {
            reps.take(setCount)
        } else {
            reps + List(setCount - reps.size) { reps.last() }
        }
    }

    /**
     * The stage of the [toSetCount] ladder that asks for the SAME reps [stage] asked
     * for on [fromSetCount].
     *
     * CHANGING THE SET COUNT MUST NOT CHANGE THE WORK. Owner, 2026-12-02: *"When
     * changing sets, the amount of reps should not differ because the roman number
     * stays the same, instead switch the roman numbers when switching sets so that
     * the reps stay the same."* The ladder is set-shaped ([stageLadder]), so numeral
     * IV of a three-set row is [9,9,9] while numeral IV of a two-set row is [9,9,9]
     * read at two sets - and numeral III is the row that actually says [9,9]. Keeping
     * the numeral therefore MOVES the prescription, which is the report; keeping the
     * prescription and moving the numeral is the answer.
     *
     * The search is on the rung's per-set targets, exact first and in ladder order, so
     * a two-set row lands on the EARLIEST numeral that asks for that shape - the user
     * has just changed one input and should not also be silently walked up two
     * numerals past their own work. When no rung matches (the two ladders do not share
     * a row), the nearest rung by total volume is used, ties going to the lower numeral.
     *
     * NUMERALS THAT DISAPPEAR: a two-set row cannot express [9,9,9] at all, so its
     * closest rung is [9,9] and the stage comes back lower. That is the second report
     * this fixes - *"the roman reps number is not selectable anymore"* - a stage picked
     * on one set count being written back against a ladder that no longer has it.
     * Callers that CLAMP the result must clamp to the ladder they just asked about, not
     * to the stored row's old set count; see [WorkoutViewModel.setExerciseStateFromEditor].
     */
    fun stagePreservingReps(
        entry: ProgressionEntry,
        level: Int,
        stage: Int,
        fromSetCount: Int,
        toSetCount: Int
    ): Int {
        val fromLadder = stageLadder(entry, fromSetCount)
        if (toSetCount <= 0 || fromLadder.isEmpty()) return stage.coerceAtLeast(1)
        if (toSetCount == fromSetCount) return stage.coerceIn(1, fromLadder.size)
        val wanted = stageRepsForSets(entry, level, stage, fromSetCount)
        val target = stageLadder(entry, toSetCount)
        if (target.isEmpty()) return stage.coerceAtLeast(1)
        if (wanted.isEmpty()) return stage.coerceIn(1, target.size)
        // THE SAME REPS READ AT THE NEW WIDTH. A rung is always exactly [toSetCount] values
        // wide, so a three-set [9,9,9] cannot be compared with a two-set rung at all - the
        // shape the user is keeping is "nine a set", which at two sets is [9,9]. Going the
        // other way pads the way [stageRepsForSets] does, by repeating the last set.
        val expected = if (wanted.size >= toSetCount) {
            wanted.take(toSetCount)
        } else {
            wanted + List(toSetCount - wanted.size) { wanted.last() }
        }
        val repsAt = { s: Int -> stageRepsForSets(entry, level, s, toSetCount) }
        target.indices.firstOrNull { repsAt(it + 1) == expected }?.let { return it + 1 }
        // No rung says exactly that (a ladder whose ends differ from this one's). Nearest by per-set
        // volume, ties to the lower numeral.
        val expectedTotal = expected.sum()
        return target.indices
            .minByOrNull { abs(repsAt(it + 1).sum() - expectedTotal) }
            ?.plus(1)
            ?: stage.coerceIn(1, target.size)
    }

    // ------------------------------------------------------------------
    // Starting prescriptions
    // ------------------------------------------------------------------

    /**
     * The starting prescription for an exercise at a difficulty, or null when
     * the exercise is not progression-ready (the caller falls back to the
     * legacy equipment-based estimate).
     */
    /**
     * WHERE A REP LADDER STARTS: the ramp rung its difficulty names - Easy 4, Medium 8, Hard 12.
     *
     * A rep ladder's level IS its rep count, so "which level do you start on" and "how many reps do
     * you start with" are one question - and the CSV answers it with a guessed ladder POSITION
     * (Push-Up: easy 1 / medium 6 / hard 12; Crunches 1 / 3 / 6; Glute Bridge 1 / 2 / 2) whose rep
     * targets are `[8,8,8]` at EVERY difficulty. That was harmless while level 1 WAS eight reps: any
     * start level landed the user on the bottom of the hypertrophy window.
     *
     * It stopped being harmless on 2026-10-16, when the owner put a warm-up ramp under every rep
     * ladder (*"Rep floor: start at 1 (4 for the hard variations), climb 4 to 8, then 8-12"*). Level
     * 2 of the ramp is four reps and level 1 is ONE, so a row that starts on its CSV rung would hand
     * a fresh user a 1-rep or 4-rep prescription on every bodyweight movement in their week - a
     * worse mistake than the one the old "trust the level, not the reps" rule was avoiding.
     *
     * So the difficulty picks the RUNG, and the three rungs it picks are the ramp's own working
     * rungs - the owner's own climb, read as a starting choice: 4 for Easy, 8 for Medium, 12 for
     * Hard. MEDIUM IS UNCHANGED WORK for every user: it lands on 8 reps, exactly where these rows
     * started before the ramp existed, because the ramp put rungs underneath the number that used to
     * BE level 1. What moved is the level INDEX (1 -> 3 on a standard ladder), and that the two
     * rungs below it now exist for a user who needs them.
     *
     * This used to apply to coach-reviewed rows only, on the reading that their CSV positions were
     * the untrustworthy ones. The measurement above says otherwise: EVERY rep row's difficulty
     * column is a guessed position over an identical `[8,8,8]`, so the rule is the ladder's, not the
     * review flag's.
     */
    fun repLadderStartLevel(entry: ProgressionEntry, difficulty: Difficulty): Int {
        val wanted = when (difficulty) {
            Difficulty.EASY -> EASY_START_REPS
            Difficulty.MEDIUM -> MEDIUM_START_REPS
            Difficulty.HARD -> HARD_START_REPS
        }
        val ramp = repRamp(entry)
        // The first rung that reaches the difficulty's own number. A hard variation's ramp is
        // [4, 8, 12], so its Easy start is 4 and its Hard start is 12 - the same three numbers, one
        // rung apart, which is why the ramp's last three rungs are the difficulty ladder.
        val index = ramp.indexOfFirst { it >= wanted }

        return (if (index >= 0) index + 1 else ramp.size).coerceAtLeast(1)
    }

    /** The reps each difficulty opens a bodyweight ramp on. See [repLadderStartLevel]. */
    private const val EASY_START_REPS = 4
    private const val MEDIUM_START_REPS = 8
    private const val HARD_START_REPS = 12

    /**
     * WHERE A LOAD LADDER STARTS: a share of the way from the implement floor to
     * the max rung, read off the published standards rather than the CSV.
     *
     * The CSV put EVERY weighted row's Medium start on level 4 and Hard on level 7
     * - which, now that a ladder walks one implement step per level, is the bar
     * plus three steps: a 27.5 kg "medium" deadlift and a 35 kg "hard" one, for
     * every user whatever they said about themselves.
     *
     * The shares are Strength Level's own tiers, measured: taking every lift it
     * publishes as a 12-rep working load (x 0.70, the same conversion as the max),
     * the BEGINNER load (~1 month of training) sits a median 0.23 of the way from
     * the implement floor to the ADVANCED load, and the NOVICE load (~6 months)
     * 0.43. So Medium opens a quarter of the way up and Hard just under half - for
     * the reference lifter a 47.5 / 72.5 kg deadlift, a 45 / 65 kg squat, a
     * 37.5 / 50 kg bench. Easy stays on the floor: the empty bar, the lightest pair, the first
     * pin, which is where a never-trained user learns the movement.
     *
     * A share rather than a kilogram figure, so the same three choices land
     * correctly on every implement (a pin stack, a band ladder, a kettlebell)
     * and follow a ceiling the moment it is re-sourced (or made sex-specific).
     */
    private val LOAD_START_SHARE: Map<Difficulty, Double> = mapOf(
        Difficulty.EASY to 0.0,
        Difficulty.MEDIUM to 0.25,
        Difficulty.HARD to 0.45,
    )

    /** The rung a LOAD ladder opens on for [difficulty]; see [LOAD_START_SHARE]. */
    fun loadLadderStartLevel(entry: ProgressionEntry, difficulty: Difficulty): Int {
        val max = effectiveMaxLevel(entry).coerceAtLeast(1)
        val share = LOAD_START_SHARE[difficulty] ?: 0.0
        return (1 + (max - 1) * share).roundToInt().coerceIn(1, max)
    }

    /**
     * THE STRENGTH TIER A DIFFICULTY MAY START IN: Easy in Beginner, Medium no higher than Novice,
     * Hard no higher than Intermediate - the same five tiers the level list colours.
     *
     * Owner, 2026-11-12: the user must not "start at 60 kilograms which is hard even though he
     * put easy". The audit that followed found the start rules disagreeing with the tiers on
     * whole families: every timed row (stretches, holds, cardio) opened Hard on its TOP level -
     * the Advanced tier - and Easy one tier up, and the 3-rung skill ladders did the same. So
     * whatever rule picks a start, it is capped here by the tiers the user can see.
     */
    private val START_TIER_LIMIT: Map<Difficulty, StrengthTier> = mapOf(
        Difficulty.EASY to StrengthTier.BEGINNER,
        Difficulty.MEDIUM to StrengthTier.NOVICE,
        Difficulty.HARD to StrengthTier.INTERMEDIATE,
    )

    /**
     * The highest level [difficulty] may start on (see [START_TIER_LIMIT]); level 1 when even
     * the floor is above it, because nothing lighter exists, and unbounded for a row with no tiers.
     */
    fun startTierCap(entry: ProgressionEntry, difficulty: Difficulty): Int {
        val limit = START_TIER_LIMIT.getValue(difficulty)
        val max = effectiveMaxLevel(entry).coerceAtLeast(1)
        if (strengthTierAt(entry, 1) == null) return Int.MAX_VALUE
        return (1..max).lastOrNull { level ->
            val tier = strengthTierAt(entry, level) ?: return@lastOrNull false
            tier.ordinal <= limit.ordinal
        } ?: 1
    }

    fun startingPrescription(exerciseName: String, difficulty: Difficulty): StartingPrescription? {
        val entry = entryFor(exerciseName) ?: return null
        return startingPrescription(entry, difficulty)
    }

    fun startingPrescription(entry: ProgressionEntry, difficulty: Difficulty): StartingPrescription? {
        if (!isProgressionReady(entry)) return null

        val (level, value, stage, reps) = when (difficulty) {
            Difficulty.EASY ->
                Prescription(entry.easyLevel, entry.easyValue, entry.easyStage, entry.easyReps)
            Difficulty.MEDIUM ->
                Prescription(entry.mediumLevel, entry.mediumValue, entry.mediumStage, entry.mediumReps)
            Difficulty.HARD ->
                Prescription(entry.hardLevel, entry.hardValue, entry.hardStage, entry.hardReps)
        }

        // A BODYWEIGHT REP LADDER starts on the RAMP, at the rung the difficulty names: Easy 4,
        // Medium 8, Hard 12 - see [repLadderStartLevel] for the measurement that made its CSV rung
        // the wrong answer. Every other method (load, stack, resistance, variation) keeps the CSV's
        // own Easy/Medium/Hard level, where a level is a LOAD and the start is a real choice.
        // A LOAD ladder takes the load rule whether or not a coach reviewed the row. It used to
        // be `LOAD && !coachReviewed`, which sent 33 weighted lifts (paused presses, cleans,
        // weighted pull-ups) down the bodyweight rep-ramp rule, so their Easy opened on level 2
        // instead of the lightest weight (audit 2026-11-12).
        val isLoadLadder = valueKindOf(entry) == ValueKind.LOAD
        val uncapped = when {
            // A LOAD ladder opens on the standards' rung, not the CSV's "level 4"
            // - see [loadLadderStartLevel].
            isLoadLadder -> loadLadderStartLevel(entry, difficulty)
            isRepLadder(entry) || isCoachReviewed(entry) -> repLadderStartLevel(entry, difficulty)
            else -> level ?: 1
        }
        val startLevel = minOf(uncapped, startTierCap(entry, difficulty))

        // The reps MUST be read at the level this prescription actually starts
        // on. They used to be read at the CSV's own rung, which for a
        // coach-reviewed row is NOT the level reported below — so Crunches came
        // back as "Level 1, 11 reps" while the level system prescribed 8 at
        // level 1. The routine was written with the higher number and the card
        // showed the lower one, which is exactly the demotion the owner
        // reported as "switching level reduces the reps". Read them together or
        // the pair is a lie.
        //
        // WHICH STAGE A FRESH PRESCRIPTION OPENS ON.
        //
        // A REP LADDER opens on stage I, and it has to: its level IS its rep count, so the
        // rung's number is the whole prescription and the Roman stage only spreads it across
        // the sets. The CSV's start stage is a guessed position (medium is stage II and hard
        // stage III on 74 rows), and pairing that stage with the ramp's rung produced a number
        // the level list never shows for the same level - measured 2026-11-02: Ball Pike level
        // 2 opened the add form on 9 / 9 / 9 while its level-list row read 8 / 8 / 8, and 73
        // rows disagreed the same way. That is the owner's report (dashboard,
        // task_2r6p1p3j2e405v701f2c186y: "If the exercise has 2 or 4 reps then it should show
        // the same amount in the level list"): one level, two numbers, one of them invented by
        // the stage.
        //
        // Every other method keeps the CSV's stage: on a LOAD row a stage is a documented part
        // of the ladder (a post-jump reset can genuinely restart mid-pattern), not a rep count.
        val startStage = if (isRepLadder(entry)) 1 else stage.coerceAtLeast(1)

        // The CSV pairs each start stage with target reps; when they disagree
        // (a data error), prefer the stage's own pattern row so the UI can
        // never display a mismatched pair.
        val stageReps = prescribedReps(entry, startLevel, startStage) ?: reps

        // A DURATION ROW HAS NO REP PATTERN, and demanding one refused its whole
        // prescription — which is how every timed exercise ended up looking like
        // a custom exercise with a rep range on it (owner, 2026-10-09: "Jumping
        // jacks is one of many exercises that doesnt show the level style and it
        // shows reps in the card yet the exercise is based on time and has a
        // timer????"). Measured over the real catalog: 147 of the 601 rows are
        // duration rows (planks, holds, carries, all the cardio machines, every
        // stretch) and NONE of them could resolve a state, because their ladder
        // lives in seconds and `prescribedReps` answers null for them. Without a
        // state [WorkoutViewModel.currentProgressionState] returns null, so the
        // card's `inSystem` was false and it fell to the plain custom summary,
        // printing the routine's stored rep string under a timer.
        //
        // An empty rep list is the TRUTHFUL answer for a duration row: the
        // prescription's number is its seconds, which
        // [prescribedValueAtLevel] already carries as a DURATION value, and
        // the card headlines with that. Only a row that has neither reps NOR
        // the duration ladder is genuinely undescribable.
        if (stageReps.isEmpty() && !isDurationBased(entry)) return null

        // The value is read at the level the prescription starts on - for a LOAD
        // ladder too. The CSV's own medium/hard value disagreed with the ladder's
        // rung on 50 of 233 load rows (a barbell curl said 27.5 kg while level 4
        // of its ladder is 17.5 kg), so the routine was written with one number
        // and the card showed another.
        // The value is ALWAYS the start level's own: once the tier cap can move a start, a
        // CSV value read beside it would describe a level the user is not on.
        val startValue = if (isCoachReviewed(entry) || isLoadLadder || startLevel != level)
            valueAtLevelWithCeiling(entry, startLevel) ?: value
        else value

        return StartingPrescription(
            level = startLevel,
            value = startValue,
            unit = entry.unit,
            reps = stageReps,
            stage = startStage,
            // A duration row's set count is its routine row's, not its rep
            // pattern's: `stageReps` is empty there and 0 sets would be a
            // promise the card cannot keep. One set is the floor that says
            // "this prescription is one set of work" without inventing more.
            setCount = stageReps.size.coerceAtLeast(1),
            restSeconds = entry.restSeconds ?: 60
        )
    }

    /**
     * The starting level most exercises get at [difficulty].
     *
     * The CSV gives every exercise its own start rung, so there is no single
     * number: 304 of the 370 strength rows start at 1 / 4 / 7, but a few
     * variation ladders start at 1 / 5 / 9 and some never move at all. The
     * modal value is therefore described as "most exercises", and the picker
     * shows it instead of the old RPE label, which described a scale this app
     * does not use to choose a start.
     */
    fun typicalStartingLevel(difficulty: Difficulty): Int =
        startingLevels(difficulty).groupingBy { it }.eachCount()
            .maxByOrNull { it.value }?.key ?: 1

    /**
     * The distinct starting levels [difficulty] maps to across the pool, so the
     * "most exercises" claim above can be phrased as a range when the pool is
     * not uniform (e.g. 1..5 for Medium).
     */
    fun startingLevelRange(difficulty: Difficulty): IntRange {
        val levels = startingLevels(difficulty)
        if (levels.isEmpty()) return 1..1
        return levels.min()..levels.max()
    }

    /**
     * The level each progression-ready strength exercise starts at - the one
     * [startingPrescription] really opens on, so the guide's "most exercises
     * start at level N" describes the app and not the CSV's retired columns.
     */
    private fun startingLevels(difficulty: Difficulty): List<Int> =
        ExerciseProgression.ENTRIES
            .filter { includeInStrength(it) }
            .mapNotNull { entry -> startingPrescription(entry, difficulty)?.level }

    /**
     * The level [exerciseName] would start at under [difficulty], regardless of
     * anything stored — i.e. the entry the difficulty picker is choosing. Null
     * for exercises outside the level system.
     */
    fun startingLevel(exerciseName: String, difficulty: Difficulty): Int? =
        startingPrescription(exerciseName, difficulty)?.level

    /**
     * Whether [entry] is part of the level system's strength pool: the same
     * filter [OverallLevelCalculator] uses, so "the exercises that count"
     * means one thing app-wide.
     */
    private fun includeInStrength(entry: ProgressionEntry): Boolean =
        isProgressionReady(entry) && entry.includeInStrengthV1

    private data class Prescription(
        val level: Int?, val value: Double?, val stage: Int, val reps: List<Int>
    )

    // ------------------------------------------------------------------
    // Level ladders
    // ------------------------------------------------------------------

    /**
     * The starting load of a LOAD ladder and the ONE step it repeats from there,
     * or null for every other row (a variation, a duration, or a row with no
     * increment to walk).
     *
     * OWNER REPORT, 2026-10-13 (board task_4j6j3m5f49730n5c4b0g3g6l): *"And
     * progressive increase makes absolute no sense, the increase of the weight
     * should always be the same (add more levels since the max will be the same
     * but the steps in between will be more)"*.
     *
     * He is reading the AUTHORED ladders, and 295 of the 454 load ladders grow
     * their step. The bench is the pattern: 20, 22.5, 25, 27.5, 30, 35, 40, 45,
     * 50, 60 - 2.5 kg four times, then 5 kg four times, then 10 kg - so the user
     * meets a 2.5 kg level-up and, ten levels later, a 10 kg one it did not ask
     * for. A ladder now walks ONE step from its starting load to its researched
     * top, so the increase is identical at every rung and the top does not move;
     * what grows is the number of levels it takes to reach it (the bench goes
     * from 58 rungs to 65 at a constant 2.5 kg). That is also exactly what the
     * POUND ladder has always done, so the two units now state one rule.
     *
     * The step is the SMALLEST the row itself declares - its own increment, or
     * the finest authored step when that is finer - so a constant ladder can
     * never be coarser than the one it replaces and never drops a load the row
     * used to be able to reach (a dumbbell authored 4, 5, 6, 8 ... with a 2 kg
     * declared increment keeps a 1 kg step). Kilogram rows are quantised to a
     * half-kilo, exactly as [loadGridStep] already does, so a rung is always a
     * weight the gym can set; pin and band counts stay whole.
     */
    fun constantStepLadder(entry: ProgressionEntry): Pair<Double, Double>? {
        if (valueKindOf(entry) != ValueKind.LOAD) return null
        val base = floorLoad(entry) ?: entry.levelValues.firstOrNull() ?: return null
        if (base <= 0.0) return null
        val declared = entry.increment?.takeIf { it > 0.0 }
        val finestAuthored = entry.levelValues
            .zipWithNext { a, b -> b - a }
            .filter { it > 0.0 }
            .minOrNull()
        val raw = listOfNotNull(declared, finestAuthored).minOrNull() ?: return null
        val step = if (entry.unit.contains("kg")) {
            ((raw / 0.5).roundToInt() * 0.5).coerceAtLeast(0.5)
        } else {
            raw
        }
        return base to step
    }

    /**
     * The VALUE a LOAD ladder climbs to, when the row declares one: the
     * researched human ceiling, else the row's own maximum progression value.
     * Null for a row with neither, which is the signal to keep the declared rung
     * count rather than invent a top.
     */
    private fun ladderTopValue(entry: ProgressionEntry): Double? =
        ceilingLoad(entry)?.takeIf { it > 0.0 }
            ?: entry.maxValue?.takeIf { it > 0.0 }

    /** The load at a main level of an exercise, or null when the ladder is absent. */
    fun valueAtLevel(
        entry: ProgressionEntry,
        level: Int,
        unit: WeightUnit = WeightUnit.KG
    ): Double? {
        if (unit == WeightUnit.LBS) poundLadder(entry)?.let { return it.at(level) }
        // A plate ladder walks ONE step from level 1 (see [constantStepLadder]).
        constantStepLadder(entry)?.let { (base, step) ->
            return base + step * (level - 1)
        }
        if (entry.levelValues.isNotEmpty()) {
            val n = entry.levelValues.size
            if (level <= n) {
                val clamped = level.coerceIn(1, n)
                return entry.levelValues[clamped - 1]
            }
            // The generated data ships only ~10 explicit values per row while
            // declaring a max of 30-40 (the sequence's own steps also grow:
            // bench 20→22.5→…→50→60). Clamping here made every level past the
            // sequence read the SAME load — level 11 looked identical to the
            // top rung. Instead, continue the ladder from the last explicit
            // value by the row's declared increment (or by the sequence's own
            // final step when no increment is declared). The seam stays
            // continuous: level n still reads exactly levelValues[n - 1].
            val last = entry.levelValues[n - 1]
            val step = entry.increment
                ?: entry.levelValues.takeLast(2).let { if (it.size == 2) it[1] - it[0] else null }
                ?: return last
            return last + step * (level - n)
        }
        // No explicit sequence: linear ladder from level_1_value by the increment.
        val base = floorLoad(entry) ?: return null
        val inc = entry.increment ?: return base
        return base + inc * (level - 1)
    }

    /** The number of main levels the exercise supports. */
    fun maxLevel(entry: ProgressionEntry): Int =
        entry.maxLevel
            ?: entry.levelValues.size.takeIf { it > 0 }
            ?: 1

    /** The lowest selectable level (the ladder's first rung). */
    fun minLevel(entry: ProgressionEntry): Int = 1

    /** Clamps a user-chosen level into the exercise's (ceiling-aware) range. */
    fun clampLevel(entry: ProgressionEntry, level: Int, unit: WeightUnit = WeightUnit.KG): Int =
        // The max is a marker, not a wall: levels keep going past it - but only as
        // far as the HARD CAP, the elite end of the same standards the max came
        // from (see [hardCapLevel]). Beyond that a rung is not a level, it is a
        // load no human lifts.
        level.coerceIn(minLevel(entry), hardCapLevel(entry, unit))

    /**
     * The ABSOLUTE bound on any level list - a sanity limit, not a prescription.
     * Every real bound is [hardCapLevel]; this only stops a degenerate row (no
     * step, no ceiling) from listing forever.
     */
    const val PICKER_LEVEL_LIMIT = 500

    /**
     * HOW FAR PAST THE MAX A LADDER MAY RUN, as a multiple of the max rung's own
     * number.
     *
     * The max rung is the ADVANCED tier (top 20 % of lifters who log the lift) of
     * Strength Level's standards, taken as a 12-rep working load - see
     * `tools/exercise-db/strength_standards.py`. The tables carry exactly one tier
     * above it, ELITE (top 5 %), and Strength Level's own Elite / Advanced ratio is
     * 1.22-1.25 on every compound lift it publishes (80 kg man: squat 206 / 168,
     * deadlift 239 / 196, bench 151 / 124, press 101 / 81). So the last rung any
     * ladder lists is an elite lifter's working load - a ~170 kg deadlift, a
     * ~105 kg bench for the reference lifter - and nothing past it.
     *
     * Owner, 2026-11-11: *"it doesn't have like 300kg which is basically
     * impossible to lift for a normal human being"* - the 2026-10-13 "marker, not
     * a wall" ruling had let the climb continue to level 500, which read 1,267 kg
     * on a deadlift. The marker stays a marker and the climb past it stays
     * selectable; it simply ends where the standards end.
     */
    const val HARD_CAP_OVER_MAX = 1.25

    /**
     * WHERE A **LOAD** LADDER ENDS: the absolute human ceiling for that lift.
     *
     * [HARD_CAP_OVER_MAX] is the Elite tier's *working* load - 1.25 x the Advanced 12-rep load
     * the max rung carries. That is the strongest set a top-5 % lifter would train with, and it
     * was being labelled "max": the owner read it and said no (2026-11-21): *"having 44kg should
     * not even be the maximum for a human can possibly lift ... there is something definitely
     * wrong. We need to adjust the maximum definition for the maximum level."*
     *
     * He is right, and the same two published ratios the rest of this system already uses say by
     * how much. The max rung is a 12-rep load, and the 12-rep load is 0.70 of a 1RM (NSCA /
     * Brzycki - the factor `tools/exercise-db/strength_standards.py` multiplies BY to get every
     * ceiling in the app). Undoing it gives the Elite 1RM:
     *
     *     1.25 (Elite over Advanced) / 0.70 (12-rep load over 1RM) = 1.786
     *
     * On the reference 80 kg lifter that reads 152 kg on a bench - Strength Level's own Elite
     * 1RM for that lifter is 151 (the number quoted in [HARD_CAP_OVER_MAX]'s note) - and 64 kg
     * per dumbbell on a dumbbell deadlift instead of the 44 kg that made the owner stop. So the
     * last rung is a one-rep human limit rather than a hard working set, which is what the chip
     * on it claims to be.
     *
     * It applies to LOADS only. A rep ladder's ceiling is already a rep count, and a hold's is
     * seconds; there is no 1RM hidden in either, so those keep [HARD_CAP_OVER_MAX].
     */
    const val ABSOLUTE_MAX_OVER_MAX = 1.25 / 0.70

    /**
     * The last level an exercise lists, levels up into, or accepts from the
     * picker: the rung past [effectiveMaxLevel] where the prescription reaches the
     * exercise's ceiling - [ABSOLUTE_MAX_OVER_MAX] times the max rung's load, or
     * [HARD_CAP_OVER_MAX] times its rep count / seconds - bounded by
     * [PICKER_LEVEL_LIMIT].
     *
     * Always at least the max itself, so a row whose ladder cannot climb past
     * its max (no step to climb by) simply ends there.
     */
    fun hardCapLevel(entry: ProgressionEntry, unit: WeightUnit = WeightUnit.KG): Int {
        if (!isProgressionReady(entry)) return 1
        val max = effectiveMaxLevel(entry, unit).coerceAtLeast(1)
        if (isRepLadder(entry)) {
            val cap = (repsAtLevel(entry, max) * HARD_CAP_OVER_MAX).toInt()
            var level = max
            while (level < PICKER_LEVEL_LIMIT && repsAtLevel(entry, level + 1) <= cap) level++
            return level
        }
        // A selectorized stack and a band ladder END at their top: pin 13 of a
        // 12-pin stack is not a heavier load, it is a pin that does not exist.
        if (entry.unit == "stack_step" || entry.unit == "resistance_step") return max
        val atMax = valueAtLevelWithCeiling(entry, max, unit) ?: return max
        if (atMax <= 0.0) return max
        // A LOAD climbs to the absolute human ceiling; seconds and variation steps do not have
        // a 1RM to undo, so they keep the Elite working-load multiple. See
        // [ABSOLUTE_MAX_OVER_MAX].
        val multiple = if (valueKindOf(entry) == ValueKind.LOAD) ABSOLUTE_MAX_OVER_MAX
                       else HARD_CAP_OVER_MAX
        val cap = atMax * multiple + 1e-9
        var level = max
        var current = atMax
        while (level < PICKER_LEVEL_LIMIT) {
            val next = valueAtLevelWithCeiling(entry, level + 1, unit) ?: break
            // A rung that does not climb is not a level; stop rather than list it.
            if (next <= current || next > cap) break
            level++
            current = next
        }
        return level
    }

    /**
     * The level list starts at the first [EXTENSION_CHUNK] levels and grows by
     * one chunk per "extend" tap (50 → 100 → … 500). The picker shows a chunk
     * at a time so the list stays scannable instead of wall-of-rows.
     */
    const val EXTENSION_CHUNK = 50

    /**
     * One row of the level picker. Every rung carries a real prescription.
     *
     * TWO MARKS, owner 2026-11-12: *"the progression level in which the exercise would
     * automatically update is realistic and the Max would be the absolute Max a person would
     * possibly be able to do"*. [isProgression] marks the rung(s) where a harder movement is
     * offered ([progressionOfferLevels]: the Advanced working load, or a rep ladder's
     * checkpoints); [isMax] marks the absolute top, the Elite end ([hardCapLevel]) where the
     * list stops. Before this the "max" chip sat on the Advanced rung, with Elite levels
     * listed above a level called the max.
     */
    data class LadderRung(
        val level: Int,
        val prescribed: PrescribedValue?,
        val stageReps: List<Int>,
        /** True on [hardCapLevel]'s rung - the absolute top - so the UI can label it "max". */
        val isMax: Boolean,
        /** True where a progression is offered, so the UI can label it "progression". */
        val isProgression: Boolean = false
    )

    /**
     * True when [entry] has something to progress INTO: a branch whose target is itself in
     * the level system ([evolutionOffer] returns null for any other target).
     */
    fun hasProgressionTarget(entry: ProgressionEntry): Boolean =
        entry.branches.any { branch -> entryFor(branch.entry)?.let { isProgressionReady(it) } == true }

    /**
     * THE LEVELS WHERE A PROGRESSION IS OFFERED - the rungs labelled "progression". A loaded
     * row offers it on its max rung ([effectiveMaxLevel], the Advanced 12-rep load, see
     * [isMastered]); a rep ladder at the FIRST level of each checkpoint it reaches
     * ([repCheckpointAtLevel]: 12 / 25 / 50 reps), because declining one re-arms the next.
     * Empty when the exercise has no progression to offer at all, so the label never
     * promises a harder movement that does not exist.
     */
    fun progressionOfferLevels(entry: ProgressionEntry, unit: WeightUnit = WeightUnit.KG): Set<Int> {
        if (!isProgressionReady(entry) || !hasProgressionTarget(entry)) return emptySet()
        if (isRepLadder(entry)) {
            val top = hardCapLevel(entry, unit)
            return (1..top).filter { level ->
                val here = repCheckpointAtLevel(entry, level) ?: return@filter false
                level == 1 || repCheckpointAtLevel(entry, level - 1) != here
            }.toSet()
        }
        return setOf(effectiveMaxLevel(entry, unit))
    }

    /**
     * THE ONE RUNG A LIST IS ALLOWED TO MARK as this exercise's progression.
     *
     * Owner, 2026-11-21: *"one exercise should have one progression level … it will ask the
     * user once at the end of the exercise"*. [progressionOfferLevels] marks EVERY checkpoint a
     * rep ladder reaches (12 / 25 / 50 reps), which is right for the engine - a declined
     * checkpoint re-arms at the next one - and wrong for a sheet: the level list wore two or
     * three "progression" chips at once and read as several decisions. This narrows that set to
     * what a list may draw: the next offer at or above [level], and nothing once all of them have
     * been climbed past. The offer itself does not depend on this - the arrow beside the level
     * stays reachable after the rung is surpassed (see WorkoutViewModel.canReopenProgression).
     */
    fun nextProgressionOfferLevel(
        entry: ProgressionEntry,
        level: Int,
        unit: WeightUnit = WeightUnit.KG
    ): Int? = progressionOfferLevels(entry, unit).filter { it >= level }.minOrNull()

    /**
     * The picker's rows: the exercise's own rungs 1..[maxLevel], then reference
     * rows up to [listLength]. Empty for an entry outside the level system,
     * exactly like every other helper here.
     *
     * [listLength] is a floor, not a cap: an exercise whose own program is longer
     * than it keeps every one of its rungs. Truncating the real ladder to fit a
     * display number would hide levels the data does support.
     */
    fun ladderRungs(entry: ProgressionEntry, listLength: Int = PICKER_LEVEL_LIMIT): List<LadderRung> {
        if (!isProgressionReady(entry)) return emptyList()
        val max = effectiveMaxLevel(entry)
        // The list never runs past the hard cap, whatever length was asked for:
        // a rung above it is a load nobody lifts (see [hardCapLevel]).
        val cap = hardCapLevel(entry)
        val last = listLength.coerceAtLeast(max).coerceAtMost(cap)
        val offers = progressionOfferLevels(entry)
        return (1..last).map { level ->
            LadderRung(
                level = level,
                prescribed = prescribedValueAtLevel(entry, level),
                // Level-aware: a rep-progressed row shows MORE reps on a
                // higher rung, so the picker says what each level asks for
                // rather than repeating stage I on every row.
                stageReps = prescribedReps(entry, level, 1).orEmpty(),
                isMax = level == cap,
                isProgression = level in offers
            )
        }
    }

    // ------------------------------------------------------------------
    // Rep progression inside a level, and level-ups
    // ------------------------------------------------------------------

    /**
     * Called when the user completes every set of the current stage at the
     * required load (the CSV's `meet_or_exceed_every_set_at_required_load`).
     *
     * Within the pattern the stage advances (I [8,8,8] -> II [9,8,8] -> …);
     * at the top stage the level goes up, the load moves to the new level's
     * sequence value, and the reps reset per the CSV: small/moderate jumps
     * restart the pattern at stage I, large/very-large jumps use the row's
     * post-jump reps (also stage I in the standard pattern, but the explicit
     * data row is authoritative and may differ).
     *
     * Returns null when the ladder is complete (top level at top stage) or
     * when the data is inconsistent — never auto-progress on bad data.
     */
    fun levelUp(
        entry: ProgressionEntry,
        state: ProgressionState,
        setCount: Int = 0
    ): LevelProgression? {
        if (!isProgressionReady(entry)) return null

        val maxStage = patternLength(entry, setCount)

        return if (state.stage < maxStage) {
            // Simple stage progression, load unchanged.
            val nextStage = state.stage + 1
            val nextReps = if (setCount > 0) {
                stageRepsForSets(entry, state.level, nextStage, setCount)
            } else {
                prescribedReps(entry, state.level, nextStage)
            } ?: return null
            LevelProgression(
                leveledUp = false,
                newState = ProgressionState(state.level, nextStage),
                value = valueAtLevelWithCeiling(entry, state.level),
                unit = entry.unit,
                reps = nextReps,
                stage = nextStage
            )
        } else {
            // Level-up: advance the load, reset reps per the CSV. The ladder
            // does NOT end at the ceiling-aware max: that rung is a MARKER, and
            // the levels after it keep climbing (owner 2026-10-13: "add more
            // levels after it ... past-max levels must be selectable"). The only
            // bound left is the picker's own limit, which is also what
            // [clampLevel] writes to - so a level the app can list is a level it
            // can level up into. That bound is the HARD CAP - the elite end of the
            // standards (see [hardCapLevel]) - and nothing levels up past it.
            val newLevel = state.level + 1
            if (newLevel > hardCapLevel(entry)) return null
            // A rep-progressed row (bodyweight/hold/cardio) must NOT reset to
            // the pattern floor here: there is no heavier load to compensate,
            // so a reset would silently DROP the user's reps at the moment
            // they earned a level. prescribedReps scales them up with the new
            // level instead, and never below what the level below prescribed.
            val resetReps = if (isRepProgressed(entry)) {
                // Scale up with the level, but never BELOW the reps the user
                // just completed. Scaling alone is not enough: the user earns
                // this level from the LAST stage of the one below, which asks
                // for more reps than that same level's stage I does. Without
                // the floor, archer-pull-ups went 12 reps at L1's final stage
                // -> 9 at L2 — a rep DROP at the moment a level was earned,
                // which is the exact thing the owner asked to stop.
                val scaled = prescribedReps(entry, newLevel, 1)
                val floor = prescribedReps(entry, state.level, state.stage)
                when {
                    scaled == null -> floor
                    floor == null -> scaled
                    else -> scaled.map { maxOf(it, floor.max()) }
                }
            } else {
                val jumpClass = jumpClassForTransition(entry, state.level)
                if (jumpClass == "large" || jumpClass == "very_large") {
                    entry.postJumpReps.takeIf { it.isNotEmpty() }
                } else {
                    null
                } ?: romanStageReps(entry, 1)
            } ?: return null
            LevelProgression(
                leveledUp = true,
                newState = ProgressionState(newLevel, 1),
                value = valueAtLevelWithCeiling(entry, newLevel),
                unit = entry.unit,
                reps = resetReps,
                stage = 1
            )
        }
    }

    // ------------------------------------------------------------------
    // Level-DOWNS: the half of the system that did not exist.
    //
    // Owner, 2026-11-11: *"a exercise leveling system that actually makes
    // sense and decreases correctly"*. Until now a level only ever went UP: a
    // missed set reset the stage's set count and nothing else, so a user who
    // failed the same prescription for a month stayed on it, and a user who
    // came back from eight weeks away was handed the load they left on.
    //
    // Two rules, both the ones the published progression models use:
    //
    //  1. DELOAD AFTER REPEATED FAILURE. Linear-progression programs (StrongLifts
    //     5x5, Starting Strength) deload ~10% after failing the same weight on
    //     2-3 consecutive sessions; the NSCA's "2-for-2" rule is the same idea
    //     in the other direction. One level is one implement step (2.5 kg on a
    //     bar, 1-2 kg per hand, one pin, one band, one rep rung), i.e. the
    //     smallest honest decrease, and the stage resets to I because a fresh
    //     rung starts at the pattern's floor like every other level change.
    //  2. DETRAINING AFTER ABSENCE. Strength is held for ~2-3 weeks of complete
    //     rest and then declines slowly (reviews of detraining: Mujika & Padilla
    //     2000; Bosquet et al. 2013 report ~5-10% after 4+ weeks). So nothing
    //     moves inside three weeks, then one level per further four weeks,
    //     capped at three: the user is handed a load they can still lift, not
    //     sent back to the empty bar.
    // ------------------------------------------------------------------

    /** Consecutive sessions a prescription must be missed before one level comes off. */
    const val DELOAD_AFTER_FAILED_SESSIONS = 2

    /** Days away from an exercise before any level comes off. */
    const val DETRAINING_GRACE_DAYS = 21

    /** Each further span of this many days away costs one more level. */
    const val DETRAINING_DAYS_PER_LEVEL = 28

    /** The most levels an absence may take, however long it was. */
    const val DETRAINING_MAX_DROP = 3

    /**
     * The state one rung below [state], on stage I; null on level 1, which has
     * nothing below it (the implement floor, the first rep rung).
     */
    fun levelDown(entry: ProgressionEntry, state: ProgressionState, levels: Int = 1): ProgressionState? {
        if (!isProgressionReady(entry) || levels <= 0) return null
        if (state.level <= minLevel(entry)) return null
        return ProgressionState((state.level - levels).coerceAtLeast(minLevel(entry)), 1)
    }

    /**
     * Whether [failedSessions] consecutive missed sessions are enough for a
     * deload. Pure so the rule is one number in one place.
     */
    fun deloadIsDue(failedSessions: Int): Boolean = failedSessions >= DELOAD_AFTER_FAILED_SESSIONS

    /**
     * How many levels [daysSinceLastSet] days away from an exercise cost: 0 inside
     * [DETRAINING_GRACE_DAYS], then one per [DETRAINING_DAYS_PER_LEVEL], at most
     * [DETRAINING_MAX_DROP].
     */
    fun detrainingLevelDrop(daysSinceLastSet: Long): Int {
        if (daysSinceLastSet < DETRAINING_GRACE_DAYS) return 0
        val beyond = daysSinceLastSet - DETRAINING_GRACE_DAYS
        return (1 + beyond / DETRAINING_DAYS_PER_LEVEL).toInt().coerceAtMost(DETRAINING_MAX_DROP)
    }

    /**
     * The jump class ("small"/"moderate"/"large"/"very_large") of the
     * level -> level+1 transition, derived from the ladder's own values so the
     * classification always agrees with the loads the app will actually use.
     *
     * The boundaries mirror the v5 CSV's own jump-class sequence, which the
     * import measured across the pool: small < 10%, moderate 10-30%, large
     * 30-75%, very_large beyond (a 2x step or bigger).
     */
    fun jumpClassForTransition(entry: ProgressionEntry, fromLevel: Int): String {
        val current = valueAtLevel(entry, fromLevel)
        val next = valueAtLevel(entry, fromLevel + 1)
        if (current == null || next == null || current <= 0.0) return "moderate"
        val ratio = (next - current) / current
        return when {
            ratio >= 0.75 -> "very_large"
            ratio >= 0.30 -> "large"
            ratio >= 0.10 -> "moderate"
            else -> "small"
        }
    }

    // ------------------------------------------------------------------
    // Persistence helpers (state <-> "level,stage" for SharedPreferences)
    // ------------------------------------------------------------------

    fun serialize(state: ProgressionState): String = "${state.level},${state.stage}"

    fun deserialize(raw: String?): ProgressionState? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split(",")
        val level = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val stage = parts.getOrNull(1)?.toIntOrNull() ?: return null
        if (level < 1 || stage < 1) return null
        return ProgressionState(level, stage)
    }

    // ------------------------------------------------------------------
    // Duration methods (cardio, holds)
    // ------------------------------------------------------------------

    /** True when the exercise progresses via seconds rather than load/reps. */
    fun isDurationBased(entry: ProgressionEntry): Boolean =
        entry.method == "duration_progression" ||
            entry.method == "distance_or_interval_progression" ||
            entry.unit == "seconds"

    /** The starting seconds for a duration exercise at a difficulty. */
    fun startingSeconds(exerciseName: String, difficulty: Difficulty): Int? {
        val entry = entryFor(exerciseName) ?: return null
        if (!isProgressionReady(entry) || !isDurationBased(entry)) return null
        return when (difficulty) {
            Difficulty.EASY -> entry.easyValue?.toInt()
            Difficulty.MEDIUM -> entry.mediumValue?.toInt()
            Difficulty.HARD -> entry.hardValue?.toInt()
        }
    }

    // ------------------------------------------------------------------
    // Display helpers — the only path the UI uses to describe a
    // prescription. No raw sequences or validation flags leave this object;
    // the value comes pre-typed so the UI can localize labels itself.
    // ------------------------------------------------------------------

    /** What kind of value a prescription describes, so the UI can label it correctly. */
    enum class ValueKind { LOAD, VARIATION, DURATION }

    /** How a LOAD prescription counts — kg plate math or equipment steps. */
    enum class LoadUnit { KG_EACH, KG, STACK_STEP, RESISTANCE_STEP }

    /**
     * The prescribed value at a main level, pre-typed for display. Exactly one
     * of [variation] / [value] is populated, depending on [kind]; [loadUnit]
     * is set only for LOAD.
     */
    data class PrescribedValue(
        val kind: ValueKind,
        val value: Double?,
        val variation: String?,
        val loadUnit: LoadUnit?
    )

    /** The kind of starting value an exercise's prescription carries. */
    fun valueKindOf(entry: ProgressionEntry): ValueKind = when {
        isDurationBased(entry) -> ValueKind.DURATION
        entry.unit == "variation_step" -> ValueKind.VARIATION
        else -> ValueKind.LOAD
    }

    /**
     * Movements held in ONE hand or with ONE bell, where "each" is simply untrue.
     *
     * Owner, 2026-11-11 (board task_240k4p5w583755053t162c4b): *"For some exercises
     * (each) on weights makes no sense when its only one weight."* The word was never
     * typed by hand - it followed the row's unit (`kg_per_dumbbell` -> [LoadUnit.KG_EACH]
     * -> "25 kg each") - and a per-hand unit is only honest for a movement that really
     * holds a bell in each hand.
     *
     * AUTHORED, never read off the name. The project's rule is that a movement's
     * properties come from data, because a rename must not re-word a prescription, and
     * "Pullover" or "Svend Press" say nothing about how many bells are in it. This is
     * the list of rows whose implement count is one; every other `kg_per_dumbbell` row
     * keeps "each" because it genuinely uses a pair (bench press, fly, row, curl...).
     *
     * It changes the WORDING only. No load, rung, level or overall level moves: the
     * numbers still come from the row's own ladder, and [LoadUnit.KG] prints the same
     * weight without the suffix.
     */
    private val SINGLE_IMPLEMENT_SLUGS: Set<String> = setOf(
        "dumbbell_pullover",                                 // Dumbbell Pullover
        "dumbbell_svend_press",                              // Dumbbell Svend Press
        "single_dumbbell_svend_press",                       // Single Dumbbell Svend Press
        "concentration_curl",                                // Concentration Curl
        "dumbbell_side_bend",                                // Dumbbell Side Bend
        "dumbbell_windmill",                                 // Dumbbell Windmill
        "one_arm_dumbbell_push_press",                       // One-Arm Dumbbell Push Press
        "one_arm_dumbbell_swing",                            // One-Arm Dumbbell Swing
        "single_arm_dumbbell_row",                           // Single-Arm Dumbbell Row
        "single_arm_hammer_curl",                            // Single-Arm Hammer Curl
        "single_arm_chest_supported_dumbbell_row",           // Single-Arm Chest-Supported Dumbbell Row
        "single_arm_dumbbell_overhead_tricep_extension",     // Single-Arm Dumbbell Overhead Tricep Extension
        "one_arm_single_leg_dumbbell_romanian_deadlift",     // One-Arm Single-Leg Dumbbell RDL
        "dumbbell_pistol_squat",                             // Dumbbell Pistol Squat
        "jefferson_curl",                                    // Jefferson Curl
        "cross_body_hammer_curl",                            // Cross Body Hammer Curl
        "dumbbell_tricep_kickback",                          // Dumbbell Tricep Kickback
        // THE SQUAT FAMILY HELD IN FRONT OF THE CHEST IS ONE BELL. Owner, 2026-12-02 (board
        // task_2z5z6y4g521g372s4p33630f): *"Dumbell squat says 12 each, but the exercises is
        // usually for one dumbell."* The plain dumbbell squat, the sumo squat and the
        // somersault squat are all one weight hugged at the chest - the cell the app was
        // describing as a PAIR because its unit column says `kg_per_dumbbell`. The rows that
        // genuinely carry two (Dumbbell Front Squat at the shoulders, Dumbbell Lunge, the
        // split squats, the reverse lunge) are deliberately NOT here and keep "each".
        "dumbbell_squat",                                     // Dumbbell Squat
        "dumbbell_sumo_squat",                                // Dumbbell Sumo Squat
        "dumbbell_somersault_squat",                          // Dumbbell Somersault Squat
        // THE SNATCH IS ONE BELL. Owner, 2026-12-02 (board
        // task_1r221i0z6a2n0z2m6n5q151u): *"An exercise like dumbell snatch showed a
        // weird design for the level. Find out what I mean and fix it for every level."*
        // Beside its neighbours the odd thing was the WORD: a 4 kg goblet squat read
        // "4 kg" and the snatch read "10 kg each" - a pair's wording on a lift that is
        // pulled with one hand on ONE bell, at every level, because the label follows the
        // row's `kg_per_dumbbell` unit rather than the movement. The kind is authored
        // here for the same reason as the rest of this set: an exercise's properties come
        // from data, and a rename must not re-word a prescription.
        "dumbbell_snatch",                                    // Dumbbell Snatch
    )

    /** True when [entry] is performed with one implement, so its load is not "each". */
    fun isSingleImplement(entry: ProgressionEntry): Boolean =
        entry.slug.replace('-', '_') in SINGLE_IMPLEMENT_SLUGS

    private fun loadUnitOf(entry: ProgressionEntry): LoadUnit = when (entry.unit) {
        // A per-hand unit on a ONE-bell movement reads "25 kg each" beside a single
        // bell, so those rows answer with the plain kilogram unit instead.
        "kg_per_dumbbell" -> if (isSingleImplement(entry)) LoadUnit.KG else LoadUnit.KG_EACH
        "stack_step" -> LoadUnit.STACK_STEP
        "resistance_step" -> LoadUnit.RESISTANCE_STEP
        else -> LoadUnit.KG
    }

    /**
     * How an exercise's load is counted, or null when the exercise has no
     * progression row (a user's own custom exercise) or carries no load at all
     * (a variation or duration ladder).
     *
     * The UI needs this for the *field*, not only for the prescription text: a
     * selectorized stack and a resistance band have a number that is NOT a
     * weight, so a field labelled "kg" on those rows asks the user a question
     * they cannot answer honestly. Dashboard task "steps instead of weight".
     */
    fun loadUnitFor(exerciseName: String): LoadUnit? {
        val entry = entryFor(exerciseName) ?: return null
        if (!isProgressionReady(entry)) return null
        if (valueKindOf(entry) != ValueKind.LOAD) return null
        return loadUnitOf(entry)
    }

    /** Where a resistance step sits on the light-to-heavy band ladder. */
    enum class BandTension { VERY_LIGHT, LIGHT, MEDIUM, HEAVY, VERY_HEAVY }

    /**
     * The band a `resistance_step` value names. The ladder runs 1..10, which is
     * five real bands with two rungs each: bands are bought in colours and
     * labelled by feel, not by number, so a raw "step 4" asks the user to know
     * a numbering their gym does not use.
     *
     * Bands also LOSE tension as they stretch, so a step number is not a
     * multiple of a weight either — which is why this exists instead of a
     * conversion.
     */
    fun bandTensionOf(step: Double): BandTension = when {
        step < 3 -> BandTension.VERY_LIGHT
        step < 5 -> BandTension.LIGHT
        step < 7 -> BandTension.MEDIUM
        step < 9 -> BandTension.HEAVY
        else -> BandTension.VERY_HEAVY
    }

    /**
     * The variation name at a main level of a variation-laddered exercise.
     * Levels past the named ladder repeat the hardest variation (the CSV's
     * max_level can exceed the ladder — e.g. 6 levels over 3 variations),
     * mirroring how [valueAtLevel] clamps loads. Null when the exercise has
     * no variation ladder or the level is below 1.
     *
     * NOT a rep ladder's identity any more: a rep ladder's level counts reps
     * and the movement only changes when the user accepts a progression offer,
     * so nothing may read a variation off a level. It stays readable as the
     * row's own sequence — that is the data the offer draws its destinations
     * from.
     */
    fun variationAtLevel(entry: ProgressionEntry, level: Int): String? {
        if (entry.variations.isEmpty() || level < 1) return null
        return entry.variations[(level - 1).coerceAtMost(entry.variations.size - 1)]
    }

    /**
     * The prescribed value at the START of a level: a load (kg or step count),
     * a variation name, or a duration in seconds. Null when the exercise
     * carries no value at that level (data error for a progression-ready row).
     */
    fun prescribedValueAtLevel(
        entry: ProgressionEntry,
        level: Int,
        unit: WeightUnit = WeightUnit.KG
    ): PrescribedValue? {
        return when (valueKindOf(entry)) {
            // A rep ladder's level no longer names a movement, so it has no
            // separate value to prescribe: the reps ARE the prescription and
            // they come from [prescribedReps]. Rendering a variation here
            // would put "Dragon Flag" back next to a level that now only means
            // "one more rep", which is exactly the confusion this removed.
            ValueKind.VARIATION -> if (isRepLadder(entry)) null
                else variationAtLevel(entry, level)
                    ?.let { PrescribedValue(ValueKind.VARIATION, null, it, null) }
            ValueKind.DURATION -> valueAtLevelWithCeiling(entry, level, unit)
                ?.let { PrescribedValue(ValueKind.DURATION, it, null, null) }
            ValueKind.LOAD -> valueAtLevelWithCeiling(entry, level, unit)
                ?.let { PrescribedValue(ValueKind.LOAD, it, null, loadUnitOf(entry)) }
        }
    }

    /**
     * True when the prescribed value at [level] differs from the one at
     * [fromLevel] — the level-up actually changed the load/variation.
     *
     * A REP LADDER is measured on its REPS, not on a value: its
     * [prescribedValueAtLevel] is null at every level (the reps are the whole
     * prescription), so comparing values would report that no level-up ever
     * changed anything — which is the one answer this function must never
     * give, because the level-up did happen.
     */
    fun prescriptionChangesAt(entry: ProgressionEntry, fromLevel: Int, level: Int): Boolean {
        if (isRepLadder(entry)) {
            return prescribedReps(entry, fromLevel, 1) != prescribedReps(entry, level, 1)
        }
        val before = prescribedValueAtLevel(entry, fromLevel)
        val after = prescribedValueAtLevel(entry, level)
        return before != after
    }

    // ------------------------------------------------------------------
    // Mastery, human ceilings and progression branches
    //
    // A variation has two honest endpoints: its own ladder ends (the
    // variation sequence runs out) or its load reaches the exercise's
    // realistic human ceiling from the research sidecar. Past either the
    // exercise does NOT level up — it is mastered, and the mastery UI offers
    // the coach-curated branches instead.
    // ------------------------------------------------------------------

    /** Why an exercise has stopped progressing. */
    enum class MasteryReason { LADDER_COMPLETE, CEILING_REACHED }
    /**
     * The step a LOAD ladder walks in its stretch zone, in the row's own unit.
     *
     * This is the row's OWN declared increment — barbell 2.5 kg total, dumbbell
     * 1-2 kg per hand, one pin, one band rung — because that is the smallest
     * change the equipment can actually make. The stretch zone used to divide
     * the remaining growth by a rung count taken from a log ratio, so a bench
     * got 1.61 kg rungs and a dumbbell curl 0.45 kg ones: numbers no gym can
     * set, which is the owner's report that "40.43 kg should not exist".
     *
     * Kilograms are quantised to a half-kilo, so a rung is always x.0 or x.5.
     * That is a FLOOR, not a target: a 2.5 kg barbell row keeps 2.5, because a
     * 1 kg jump is not the lever that row progresses by. Pin and band counts
     * are left whole — a fraction of a pin position does not exist.
     */
    /**
     * The pound ladder of a row whose load is a weight, or null for every other
     * row: a pin and a band rung are counts and do not convert, and a bodyweight
     * row has no load to convert.
     *
     * Rungs are GENERATED by adding the row's own pound increment, never by
     * rounding a kilogram value onto a grid. That is the whole point, and it is
     * measured rather than assumed: an arnold press steps 1 kg at its bottom
     * (2.2 lb), so rounding put its levels 1 and 2 both on 10 lb with a 2.5 lb
     * grid — a level-up that changes nothing — and a finer 1.25 lb grid merely
     * moved the repeat to level 11. A generated rung cannot repeat, because each
     * one is the one below plus exactly one increment.
     */
    data class PoundLadder(val baseLb: Double, val stepLb: Double, val topLb: Double) {
        /** Rungs from the row's own starting load to its researched ceiling. */
        val levels: Int = maxOf(1, ((topLb - baseLb) / stepLb).roundToInt() + 1)

        /** The load at a rung. The last rung IS the ceiling, not an overshoot. */
        fun at(level: Int): Double {
            val l = level.coerceAtLeast(1)
            // Past the ladder's own end it keeps climbing (see valueAtLevelWithCeiling).
            return if (l >= levels) topLb + stepLb * (l - levels) else baseLb + stepLb * (l - 1)
        }
    }

    fun poundLadder(entry: ProgressionEntry): PoundLadder? {
        if (!entry.unit.contains("kg")) return null
        val baseKg = floorLoad(entry) ?: return null
        val ceilingKg = ceilingLoad(entry) ?: return null
        val step = WeightUnit.LBS.poundGrid(entry.increment)
        val base = WeightUnit.LBS.snapToGrid(baseKg * WeightUnit.LB_PER_KG, step)
        val top = WeightUnit.LBS.snapToGrid(ceilingKg * WeightUnit.LB_PER_KG, step)
        if (top < base) return null
        return PoundLadder(base, step, top)
    }

    fun loadGridStep(entry: ProgressionEntry): Double? {
        val declared = entry.increment?.takeIf { it > 0.0 }
        val fromSequence = entry.levelValues.takeLast(2).let {
            if (it.size == 2) (it[1] - it[0]).takeIf { step -> step > 0.0 } else null
        }
        val step = declared ?: fromSequence ?: return null
        return if (entry.unit.contains("kg")) {
            ((step / 0.5).roundToInt() * 0.5).coerceAtLeast(0.5)
        } else {
            step
        }
    }

    /**
     * The load the ceiling defines at [level]. With an explicit ladder the
     * steps are preserved below its declared top and the stretch to the
     * ceiling walks the row's own increment (see [loadGridStep]), so every rung
     * is a load the gym can set and the ceiling load lands on the final level.
     * Without a ladder the load is interpolated from level 1 to the ceiling
     * across the declared max level. The result never exceeds the ceiling.
     */
    fun valueAtLevelWithCeiling(
        entry: ProgressionEntry,
        level: Int,
        unit: WeightUnit = WeightUnit.KG
    ): Double? {
        // A pound ladder is generated, not rounded, so it does not go through
        // the ceiling-stretch arithmetic at all (see [poundLadder]).
        if (unit == WeightUnit.LBS) poundLadder(entry)?.let { return it.at(level) }
        val ceiling = ceilingLoad(entry)
        val effMax = effectiveMaxLevel(entry)
        // Above the max the ladder keeps climbing at the row's own rate, so the
        // max is a marker rather than a wall (owner 2026-10-13: "both climb like
        // usual based on the normal climbing until max level was").
        if (level > effMax) {
            val atMax = valueAtLevelWithCeiling(entry, effMax, unit) ?: return null
            val below = if (effMax > 1) valueAtLevelWithCeiling(entry, effMax - 1, unit) else null
            val step = loadGridStep(entry)
                ?: (atMax - (below ?: atMax)).takeIf { it > 0.0 }
                ?: return atMax
            return atMax + step * (level - effMax)
        }
        if (ceiling != null && level >= effMax) return ceiling
        val raw = valueAtLevel(entry, level)
        if (ceiling == null) return raw
        if (raw == null) {
            // No explicit ladder: interpolate level 1 -> ceiling over maxLevel.
            val base = floorLoad(entry) ?: return null
            val max = maxLevel(entry)
            if (max <= 1 || ceiling <= base) return ceiling
            return (base + (ceiling - base) * (level - 1) / (max - 1)).coerceAtMost(ceiling)
        }
        // A CONSTANT-STEP ladder needs no stretch zone at all: [valueAtLevel]
        // already walks the row's own step from level 1 to the top, so the
        // stretch arithmetic below would fight it. Measured before this guard
        // existed: arnold-press read 37 kg at level 32 and then 36 kg at 33, a
        // ladder that went DOWN between two rungs, because the stretch zone was
        // still re-spreading a growth that had already been spread.
        if (constantStepLadder(entry) != null) return raw.coerceAtMost(ceiling)
        val declared = maxLevel(entry)
        if (level <= declared) return raw.coerceAtMost(ceiling)
        // Stretch zone (declared < level <= effMax). A LOAD ladder grows by the
        // row's own increment so every rung stays loadable; a DURATION ladder
        // has no increment to obey and keeps its even spread over the rungs.
        val ladderTop = valueAtLevel(entry, declared) ?: return raw
        val extra = effMax - declared
        if (extra <= 0) return raw.coerceAtMost(ceiling)
        val gridStep = if (valueKindOf(entry) == ValueKind.LOAD) loadGridStep(entry) else null
        val step = gridStep ?: ((ceiling - ladderTop) / extra)
        return (ladderTop + step * (level - declared)).coerceAtMost(ceiling)
    }

    /**
     * The last meaningful level of the exercise:
     * - a LOAD ladder keeps its authored rungs and then continues by the row's
     *   OWN increment (see [loadGridStep]) until the researched ceiling, which
     *   is the final rung. A bench ladder topping at 60 kg against a 180 kg
     *   elite ceiling gains 48 rungs of 2.5 kg, so every rung is a weight the
     *   gym can set.
     * - a DURATION ladder is re-scaled so the ceiling lands on the final level,
     *   its rungs being seconds rather than plates and having no increment.
     * - rows without a ladder keep their declared max level.
     * - rows whose ceiling is a variation cap (bodyweight ladders, ceiling
     *   == the ladder's own max value) keep their declared max level.
     * - a LOAD ladder whose ceiling is reached before the declared max ends at
     *   the rung that reaches it, so no level repeats a load (see the branch
     *   below; the declared max there is a variation count, not a rung count).
     */
    fun effectiveMaxLevel(entry: ProgressionEntry, unit: WeightUnit = WeightUnit.KG): Int {
        // A pound ladder's length is its own: 5 lb rungs to the same ceiling are
        // a different number of steps than 2.5 kg ones, which is honest — a
        // pound-based programme genuinely is a different programme.
        if (unit == WeightUnit.LBS) poundLadder(entry)?.let { return it.levels }
        // A REP LADDER's length is the number of rungs its rep climb has, not the
        // CSV's declared rung count: that was the variation ladder's length,
        // which is a different thing entirely now that the level no longer
        // selects a movement.
        if (isRepLadder(entry)) return repRungs(entry)

        val declared = maxLevel(entry)
        val ceiling = ceilingLoad(entry) ?: return declared

        // A LOAD ladder grows in rungs the gym can set: continue the row's own
        // increment from its top to the researched ceiling, so the ceiling is
        // the last rung and every rung below it is loadable. The log-ratio
        // spread below is kept for DURATION ladders, whose rungs are seconds
        // rather than plates and which have no increment to obey.
        if (valueKindOf(entry) == ValueKind.LOAD) {
            // CONSTANT STEP (owner 2026-10-13, board task_4j6j3m5f49730n5c4b0g3g6l):
            // the step is the row's own, so the RUNG COUNT follows from it rather
            // than the step following from the CSV's rung count. The bench's 58
            // rungs of a growing 2.5/5/10 kg step become 65 rungs of 2.5 kg to
            // the same 180 kg ceiling, which is precisely "more levels, same max".
            constantStepLadder(entry)?.let { (base, step) ->
                val top = ladderTopValue(entry) ?: return@let
                if (top <= base) return@let
                return (((top - base) / step).roundToInt() + 1).coerceAtLeast(1)
            }
            val step = loadGridStep(entry) ?: return declared
            val ladderTop = valueAtLevel(entry, declared) ?: return declared
            if (ceiling <= ladderTop) {
                // The authored rungs already reach the ceiling within the declared
                // max, so the declared max is NOT the number of loads that exist:
                // it is the CSV's variation count (30-40) while only ~10 distinct
                // weights are authored. Trusting it repeated the ceiling for every
                // level above the last loadable rung — arnold-press walked 30
                // levels of the same 30 kg, bent-over-row 20 levels of 32 kg —
                // which is the owner's 2026-10-09 report ("from level 11 to level
                // 30 the exact same weight and reps … fix this for every
                // exercise"). The program ends at the rung that reaches the
                // ceiling: every authored load below it, then the ceiling itself.
                val loads = entry.levelValues
                if (loads.isEmpty()) return declared
                return (loads.count { it < ceiling } + 1).coerceAtLeast(1)
            }
            val extra = ((ceiling - ladderTop) / step).roundToInt()
            return declared + extra.coerceAtLeast(0)
        }

        val base = entry.levelValues.firstOrNull()
        if (base == null || base <= 0.0 || ceiling <= base) return declared
        // The ladder's own shape decides the length: its step grows with the
        // load (bench: 2.5 -> 5 -> 10 kg), so map the growth from level 1 to
        // the ceiling against the growth from level 1 to the ladder's own
        // last explicit rung — the larger stretch, not the increment tail.
        val ladderTop = entry.levelValues.last()
        if (ceiling <= ladderTop) return declared
        val growth = ladderTop / base
        val ceilingGrowth = ceiling / base
        val nExplicit = entry.levelValues.size
        val scaled = declared * (ln(ceilingGrowth) / ln(growth))
        return scaled.roundToInt().coerceAtLeast(nExplicit.coerceAtLeast(declared))
    }

    /**
     * True when [level] is the exercise's last: the ladder has run out or the
     * ceiling load has been reached. The caller (mastery flow) then shows the
     * branch/ceiling UI instead of another level-up.
     *
     * A REP LADDER is the exception, and it is the owner's ruling: it is
     * "at the offer" from the first checkpoint, not only at the top. More reps
     * stop being the better lever once the level passes the hypertrophy range,
     * so that is where a harder movement is offered — and declining it does
     * NOT end the exercise, it lets the level keep climbing to the next
     * checkpoint (see [repCheckpointAtLevel]).
     */
    fun isMastered(
        entry: ProgressionEntry,
        state: ProgressionState,
        unit: WeightUnit = WeightUnit.KG,
        setCount: Int = 0
    ): Boolean {
        if (!isProgressionReady(entry)) return false
        if (isRepLadder(entry)) return repCheckpointAtLevel(entry, state.level) != null
        val effMax = effectiveMaxLevel(entry, unit)
        // The offer is due ON the max rung, and that rung only. A level PAST it is
        // not mastery any more - the ladder keeps climbing there (owner
        // 2026-10-13: the max is a marker, not the end), so the mastery card
        // fires once where the researched evidence ends, and the user who
        // ignores it carries on training the same movement.
        // AT OR PAST the max rung, not only exactly on it.
        //
        // The equality was a hole the day the researched tops moved: a lift whose
        // top DROPPED (Romanian deadlift 180 -> 140 kg, sumo squat 180 -> 140,
        // dumbbell shoulder press 36 -> 28 per hand) left anyone already training
        // above the new top sitting on a level the engine no longer called "the
        // end", so the progression offer could never fire for them again — the
        // owner's "it was added on the earlier version, I don't know why it hasn't
        // been added today".
        //
        // Owner, 2026-11-11: "when an exercise has reached a certain level, then a
        // progression should be asked". Past the top the ladder still climbs (2026-10-13:
        // the max is a marker, not a wall), but the OFFER is due there all the same.
        if (state.level < effMax) return false
        // ON the max rung the top stage still has to be finished: arriving is not
        // mastering. Above it there is no stage left to finish.
        if (state.level == effMax) return state.stage >= patternLength(entry, setCount)
        return true
    }

    /** Why [entry] is mastered at [state]; [MasteryReason] or null if not mastered. */
    fun masteryReason(
        entry: ProgressionEntry,
        state: ProgressionState,
        unit: WeightUnit = WeightUnit.KG
    ): MasteryReason? {
        if (!isMastered(entry, state, unit)) return null
        // A rep ladder reaching a checkpoint is the ladder's own end for this
        // stretch of it — there is no load ceiling to have hit.
        if (isRepLadder(entry)) return MasteryReason.LADDER_COMPLETE
        val ceiling = ceilingLoad(entry)
        val effMax = effectiveMaxLevel(entry, unit)
        // In pounds the ladder is GENERATED to end on the ceiling, so reaching
        // its top rung is reaching the ceiling by construction; in kilograms the
        // top rung is compared against it.
        val reachedCeilingLoad = ceiling != null &&
            valueKindOf(entry) == ValueKind.LOAD &&
            (
                unit == WeightUnit.LBS ||
                    valueAtLevelWithCeiling(entry, effMax)?.let { it >= ceiling } == true
                )
        return if (reachedCeilingLoad) MasteryReason.CEILING_REACHED
        else MasteryReason.LADDER_COMPLETE
    }

    /**
     * The exercise's branches, empty when none were curated — or when none of
     * the curated ones is the SAME MOVEMENT.
     *
     * Owner, 2026-10-17: "When doing cross body crunch to max level, it offers
     * standing side bend which is a completely different movement plane. Why tf
     * is this given as progression if its more of a regression. Fix this for all
     * exercises, i cant have progression exercises be shown that arent even
     * progressing the exercise before."
     *
     * The CSV's coach-curated branches are the app's offer, and a branch can
     * name a neighbouring exercise rather than a harder version of the same
     * one — Cross-Body Crunch (a bodyweight strength rotation) was offered
     * Standing Side Bend (a mobility stretch) with the note claiming it "keeps
     * the same movement", which is exactly the lie the owner is pointing at.
     *
     * So an offer must survive [isSameMovement]. An exercise with no surviving
     * branch is not offered at all: [WorkoutNowScreen] already reads an empty
     * branch list as a ceiling card, which is the honest picture when there is
     * no harder version of this movement to hand.
     */
    fun branchesFor(entry: ProgressionEntry): List<ProgressionBranch> =
        entry.branches.filter { isSameMovement(entry, entryFor(it.entry)) }

    /**
     * Whether [target] is the same movement as [source] closely enough to be
     * called its PROGRESSION rather than a different exercise.
     *
     * Two facts decide it, both from the catalog both exercises are already in:
     *
     *  - the TRAINING FAMILY of [ExerciseCatalogEntry.type]. A strength ladder
     *    ends where a strength ladder ends, not in a stretch or a cardio row —
     *    this is the half that catches the reported case, since Cross-Body
     *    Crunch is `strength_bodyweight` and Standing Side Bend is
     *    `mobility_stretching` while both are filed under Obliques.
     *  - the PRIMARY MUSCLE. "Progression" means the same thing the exercise
     *    was doing, done harder; a branch onto a different muscle is a new
     *    exercise, which is what the evolution picker is for rather than the
     *    level ladder's end.
     *
     * An exercise the catalog does not carry is neither filtered nor judged:
     * returning true keeps the curated offer rather than deleting it on a
     * lookup miss.
     */
    fun isSameMovement(source: ProgressionEntry, target: ProgressionEntry?): Boolean {
        if (target == null) return false
        val from = ExerciseCatalog.entryForId(source.id) ?: return true
        val to = ExerciseCatalog.entryForId(target.id) ?: return true
        if (trainingFamily(from.type) != trainingFamily(to.type)) return false
        return from.muscle.equals(to.muscle, ignoreCase = true)
    }

    /**
     * The coarse class a training type belongs to, for [isSameMovement].
     *
     * `strength_weighted_or_machine` and `strength_bodyweight` are one family:
     * a barbell ladder ending in its bodyweight variation is still the same
     * movement. Public so the rule can be pinned on its own.
     */
    fun trainingFamily(type: String): String = when {
        type.startsWith("strength") -> "strength"
        type.startsWith("cardio") -> "cardio"
        type.startsWith("mobility") -> "mobility"
        type.startsWith("isometric") -> "hold"
        else -> type
    }

    // ------------------------------------------------------------------
    // The evolution offer: "what it was" and "what it can become"
    //
    // The mastery section already lists branches as buttons. The evolution
    // popup is the same decision made legible: both ladders drawn as their
    // REAL numbers, side by side, so the choice is "I am here, I could be
    // here" rather than a list of names. Everything it shows is computed
    // from the same engine the prescriptions come from, so the popup cannot
    // promise a start level the next session would not actually give.
    // ------------------------------------------------------------------

    /**
     * One side of the offer. [level] is where the user stands, [maxLevel]
     * how far this ladder runs, [reps] what the current level asks for and
     * [nodes] the future path names (only the "after" side has a future).
     */
    data class EvolutionSide(
        val exerciseName: String,
        val level: Int,
        val maxLevel: Int,
        val stageRoman: String,
        val load: Double?,
        val unit: String,
        val reps: List<Int>,
        val nodes: List<String>,
    ) {
        /**
         * How far along this side is, 0f..1f. The "before" side is always
         * 1f by construction — that is the whole premise of the offer — so
         * this is really only meaningful for the "after" side, where it is
         * what makes the arrow a gain rather than a sideways move.
         */
        val progressFraction: Float
            get() = if (maxLevel <= 1) 1f else (level.toFloat() / maxLevel).coerceIn(0f, 1f)
    }

    /** The full before/after pair the popup draws. */
    data class EvolutionOffer(
        val from: EvolutionSide,
        val to: EvolutionSide,
        val targetName: String,
        val note: String,
        val tag: String,
    )

    /**
     * Builds the offer for [sourceName] -> [targetName], or null when either
     * side is missing or the target has no progression of its own (an offer
     * to start from nothing is not an upgrade, it is a restart).
     */
    fun evolutionOffer(
        sourceName: String,
        targetName: String,
        state: ProgressionState,
    ): EvolutionOffer? {
        val sourceEntry = entryFor(sourceName) ?: return null
        val targetEntry = entryFor(targetName) ?: return null
        if (!isProgressionReady(targetEntry)) return null
        val branch = sourceEntry.branches.firstOrNull { it.entry == targetName } ?: return null
        val startLevel = branchStartLevel(sourceEntry, state, targetEntry)
        return EvolutionOffer(
            from = EvolutionSide(
                exerciseName = sourceName,
                level = state.level,
                // The "before" ladder is drawn complete: it has been climbed.
                maxLevel = effectiveMaxLevel(sourceEntry),
                stageRoman = stageName(state.stage),
                load = valueAtLevelWithCeiling(sourceEntry, state.level),
                unit = sourceEntry.unit,
                reps = prescribedReps(sourceEntry, state.level, state.stage).orEmpty(),
                nodes = emptyList(),
            ),
            to = EvolutionSide(
                exerciseName = targetName,
                level = startLevel,
                maxLevel = effectiveMaxLevel(targetEntry),
                stageRoman = stageName(1),
                load = valueAtLevelWithCeiling(targetEntry, startLevel),
                unit = targetEntry.unit,
                reps = prescribedReps(targetEntry, startLevel, 1).orEmpty(),
                nodes = branch.nodes,
            ),
            targetName = targetName,
            note = branch.note,
            tag = branch.tag,
        )
    }

    /**
     * The branch the popup opens on when the user has not picked one: the
     * "advanced" branch if the coach curated one, else the first. An evolution
     * that offers a WEAKER exercise than the one being left behind is not an
     * evolution, so a branch whose effective max is shorter than the source's
     * is skipped when a longer one exists.
     */
    fun preferredBranch(entry: ProgressionEntry): ProgressionBranch? {
        // Filtered, not raw: the caption beside the level pill quotes this
        // target, so an off-movement branch here is the same false promise the
        // owner reported — see [branchesFor].
        val branches = branchesFor(entry)
        if (branches.isEmpty()) return null
        val sourceMax = effectiveMaxLevel(entry)
        val longer = branches.filter { candidate ->
            entryFor(candidate.entry)?.let { effectiveMaxLevel(it) >= sourceMax } ?: false
        }
        val pool = longer.ifEmpty { branches }
        return pool.firstOrNull { it.tag == "advanced" } ?: pool.first()
    }

    /**
     * The starting level for a branch the user just picked: the user's
     * relative depth into their current exercise maps onto the target
     * exercise's effective range, clamped inside it.
     *
     * The one adjustment is the case the plain mapping gets wrong. The user
     * only ever gets here at 100% depth (that is what "finished" means), so a
     * target ladder that is LONGER than the source lands them partway up and
     * keeps climbing - correct. But a target ladder of the SAME length lands
     * them at its own maximum: Crunches -> Hanging Knee Raise (6 levels ->
     * 6 levels) would hand over level 6 of 6, so the swap would be instantly
     * finished too and the before/after popup would draw two identical bars.
     * A ladder the same length has no more headroom to give, so it is capped
     * at [PEER_LADDER_START_RATIO] of its range - the swap changes the
     * movement and still leaves something to climb.
     */
    fun branchStartLevel(sourceEntry: ProgressionEntry, sourceState: ProgressionState, target: ProgressionEntry): Int {
        val sourceMax = effectiveMaxLevel(sourceEntry).coerceAtLeast(1)
        val ratio = (sourceState.level.toDouble() / sourceMax).coerceIn(0.0, 1.0)
        val targetMax = effectiveMaxLevel(target)
        val mapped = (ratio * targetMax).roundToInt().coerceIn(1, targetMax)
        if (targetMax > sourceMax) return mapped
        // Same length or shorter: never hand back a maxed-out ladder.
        val capped = (targetMax * PEER_LADDER_START_RATIO).roundToInt().coerceAtLeast(1)
        return minOf(mapped, capped).coerceAtLeast(1)
    }

    /**
     * Where a swap onto an equal-length ladder starts, as a fraction of that
     * ladder. See [branchStartLevel].
     */
    private const val PEER_LADDER_START_RATIO = 0.6

    /**
     * The suggested alternatives shown on a "Human Limit Reached" card when
     * no branch exists: same primary muscle, same or simpler equipment,
     * excluding the exercise itself. Falls back to the pattern-mates when the
     * muscle pool is empty.
     */
    fun suggestedAlternatives(exerciseName: String, limit: Int = 3): List<String> {
        val entry = entryFor(exerciseName) ?: return emptyList()
        val catalogEntry = ExerciseCatalog.entryForId(entry.id) ?: return emptyList()
        val muscle = catalogEntry.muscle
        val sameMuscle = ExerciseCatalog.ENTRIES.filter { other ->
            other.id != entry.id && other.muscle == muscle
        }
        if (sameMuscle.isEmpty()) return emptyList()
        // Prefer progression-ready rows so the suggestion is usable.
        val usable = sameMuscle.filter { other ->
            isProgressionReady(ExerciseProgression.forId(other.id))
        }
        val pool = usable.ifEmpty { sameMuscle }
        return pool.take(limit).map { it.name }
    }
}
