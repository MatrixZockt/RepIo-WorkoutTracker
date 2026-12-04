package com.grafizum.repio.data

/**
 * WHICH MOVEMENTS ARE TYPICALLY TRAINED BY ONE SEX RATHER THAN THE OTHER.
 *
 * Owner, 2026-11-21: *"The generator should have sex-typical picks for every exercise, not only for
 * certain ones, so for every exercise where the Male is chosen as gender then show the exercise that
 * would be for males and not for females … I don't want to see a male trying to do yoga or some
 * shit"* — the follow-up to the 2026-11-20 card that swapped only Bench Dips.
 *
 * So the rule had to stop being a list of hand-picked rows and become a property of a movement that
 * EVERY exercise in the pool carries. That is what this file is: a small set of families, matched by
 * name, each with the reading it carries. An exercise with no family match is [Leaning.NEUTRAL] and
 * is never touched — a squat, a press, a row and a curl are trained by both sexes, and pretending
 * otherwise is how a "sex filter" starts deleting a lifter's programme.
 *
 * WHAT A LEANING DOES — A PREFERENCE, NOT A FILTER.
 *
 * Owner, 2026-11-21 (second pass): *"I don't want it to be so strict … only propose for the week
 * when creating it, exercises that mostly females would do … It shouldn't force the exercise to be
 * only for male but if there would be an exercise for female usually that a male gender sees then
 * would be covered to be a male exercise not a female one."* So a leaning never removes a movement
 * from the pool: `WorkoutTemplates.sexPreferredOrder` sorts a part's candidates
 * typical-of-this-lifter first, neutral next, opposite-typical last. The generator still picks the
 * head of that list, so a week leans the way the evidence does, while every part still trains and
 * nothing becomes impossible. A profile with no sex given ("other") is not reordered at all.
 *
 * WHERE THE TWO LISTS COME FROM (researched, not assumed):
 *
 *  - The 2023 JSCR narrative review "Sex Differences in Muscle Strengthening" (Table 4) collects
 *    surveys of exercise-mode preference: men prefer strength training (50.0% vs 20.9% in Abrantes
 *    2011; 23% vs 10% weightlifting in Busch 2016), while women prefer yoga (16% vs 2%), dance
 *    (14% vs 4%) and group aerobics.
 *  - EMD UK / YouGov's 2022 group-fitness survey: 3.43M of the 4.8M regular group-exercise
 *    participants in England are women, with yoga the top activity and Pilates close behind.
 *  - Penn State's 2020 study of college students: women report more cardio and group exercise,
 *    fewer muscle-strengthening sessions and less use of free weights.
 *
 * That is the shape of both lists: barbell and Olympic strength on one side, yoga / Pilates / barre /
 * glute-toning on the other, and everything else — squats, push-ups, rows, carries, cardio — neutral,
 * because both sexes do them.
 */
object SexTypical {

    enum class Leaning { NEUTRAL, FEMALE, MALE }

    /**
     * The families that read as female-typical, each with the label the audit prints.
     *
     * The patterns are name-based on purpose: the catalog has no sex metadata, and a name is the
     * only thing every one of the 601 rows carries. They are anchored on whole words so "Cobra"
     * does not catch a barbell row called "Cobra Grip …" by accident — a false positive here
     * silently removes a movement from half the users' plans.
     */
    private val femaleFamilies: List<Pair<String, Regex>> = listOf(
        "yoga" to Regex(
            """\b(yoga|sun salutation|warrior (pose|i{1,3}|one|two|three)|tree pose|child'?s pose|""" +
                """downward[- ]facing dog|downward dog|cat[- ]cow|pigeon pose|cobra pose|""" +
                """lotus pose|corpse pose|mountain pose|chair pose|triangle pose|bridge pose|""" +
                """half moon pose|boat pose|plank pose|namaste|salutation)\b""",
            RegexOption.IGNORE_CASE
        ),
        "pilates_barre" to Regex(
            """\b(pilates|barre|ballerina|clamshells?|donkey kicks?|fire hydrants?|""" +
                """side[- ]lying|standing side kick|hip abduction|thigh master|butt blaster)\b""",
            RegexOption.IGNORE_CASE
        ),
        // NOT a bare "kickback": the pool is full of TRICEP kickbacks, and a rule that caught
        // those would quietly delete arm work from every male plan. The family is the glute
        // movement and only the glute movement.
        "glute_toning" to Regex(
            """\b(glute kickback|kickback hold|donkey kicks?|leg lifts?|standing glute kickback)\b""",
            RegexOption.IGNORE_CASE
        ),
        // The 2026-11-20 card's own example: Bench Dips lead with the pectorals on the female-side
        // standards, and a man's arm day has better answers. Kept here so the curated swap table
        // and this rule cannot disagree about what the movement IS.
        "bench_dips" to Regex("""^bench dips?$""", RegexOption.IGNORE_CASE)
    )

    /**
     * The families that read as male-typical: barbell and Olympic strength, the movements the
     * surveys above put men in the majority for. Kept to the LOADED barbell work so a male week
     * leans towards it without turning into thirteen barbell rows a day — anything that is also a
     * normal bodyweight or dumbbell movement stays neutral.
     */
    private val maleFamilies: List<Pair<String, Regex>> = listOf(
        // NOT every barbell movement. A bench press, a barbell row and a curl are trained by both
        // sexes; tagging them male-typical made a woman's week look 48% "male" when it was mostly
        // ordinary pressing and pulling. What the surveys support is the HEAVY and the OLYMPIC end
        // (deadlift variants, the squat, the classic lifts, carries), and that is all this matches.
        "barbell_strength" to Regex(
            """\b(barbell (back squat|front squat)|back squat|front squat|deadlift|romanian deadlift|""" +
                """sumo deadlift|deficit deadlift|hex bar deadlift|rack pull|stiff[- ]leg deadlift)\b""",
            RegexOption.IGNORE_CASE
        ),
        "olympic" to Regex(
            """\b(clean and jerk|power clean|hang clean|clean pull|snatch|power snatch|""" +
                """muscle snatch|push press|push jerk|split jerk|overhead squat)\b""",
            RegexOption.IGNORE_CASE
        ),
        "strongman" to Regex(
            """\b(farmer'?s walk|farmers carry|yoke walk|sled (push|drag)|atlas stone|log press)\b""",
            RegexOption.IGNORE_CASE
        )
    )

    /** The family [exerciseName] belongs to, or null when it carries no reading. */
    fun familyOf(exerciseName: String): String? {
        val name = exerciseName.trim()
        if (name.isEmpty()) return null
        femaleFamilies.firstOrNull { (_, pattern) -> pattern.containsMatchIn(name) }?.let { return it.first }
        maleFamilies.firstOrNull { (_, pattern) -> pattern.containsMatchIn(name) }?.let { return it.first }
        return null
    }

    /** What [exerciseName] reads as. Unknown movements are neutral, never guessed at. */
    fun leaningOf(exerciseName: String): Leaning {
        val name = exerciseName.trim()
        if (name.isEmpty()) return Leaning.NEUTRAL
        if (femaleFamilies.any { (_, pattern) -> pattern.containsMatchIn(name) }) return Leaning.FEMALE
        if (maleFamilies.any { (_, pattern) -> pattern.containsMatchIn(name) }) return Leaning.MALE
        return Leaning.NEUTRAL
    }

    /** Every family label, for the audit and for the docs. */
    fun families(): List<String> = femaleFamilies.map { it.first } + maleFamilies.map { it.first }
}
