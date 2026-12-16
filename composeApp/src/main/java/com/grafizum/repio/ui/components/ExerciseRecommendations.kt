package com.grafizum.repio.ui.components

import com.grafizum.repio.data.ExerciseLocalization
import com.grafizum.repio.data.WorkoutTemplates

/**
 * Suggestions for a day in the routine editor, built from the WEEK PLAN.
 *
 * They follow the inputs the first week generation used: how many days the week trains (the
 * engine split gives each day its type), which body parts were chosen at week creation, the
 * user's equipment, the session length and the difficulty. The exercises already saved in
 * the day do not choose the muscles; they are only excluded from the suggestions.
 *
 * A day the saved week does not train is a rest day and gets no suggestions.
 */
fun recommendedExercisesForDay(
    inUseNames: Set<String>,
    allAvailableExercises: List<String>,
    equipmentCategories: List<String>,
    grantedTags: Set<String>?,
    limit: Int = 4,
    dayOfWeek: String? = null,
    selectedDays: List<String> = emptyList(),
    chosenBodyParts: List<String> = emptyList(),
    difficulty: String = ""
): List<String> {
    if (limit <= 0 || allAvailableExercises.isEmpty()) return emptyList()
    val planType = when {
        dayOfWeek != null && selectedDays.isNotEmpty() ->
            WorkoutTemplates.engineDayTypeFor(selectedDays, dayOfWeek) ?: return emptyList()
        dayOfWeek != null && selectedDays.isEmpty() -> "full_body"
        else -> WorkoutTemplates.engineSplitFor(1).firstOrNull() ?: "full_body"
    }
    val gatedTags = WorkoutTemplates.pickerGrantedTags(grantedTags, equipmentCategories)
    val inUse = inUseNames.map { ExerciseLocalization.canonicalFor(it) ?: it }.toSet()
    val easyMode = WorkoutTemplates.classifyIntensity(difficulty) == "Easy"

    val planParts = WorkoutTemplates.enginePartsForDayType(planType)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
    val chosenParts = chosenBodyParts.map { it.trim() }.filter { it.isNotEmpty() }
    val filteredPlanParts = if (chosenParts.isEmpty()) planParts else planParts.filter { part ->
        chosenParts.any { chosen -> chosenMatchesPart(chosen, part) }
    }
    // If the chosen muscles do not overlap this day type, stay inside the chosen muscles
    // instead of recommending a muscle the user turned off.
    val targetParts = filteredPlanParts.ifEmpty { chosenParts }
    if (targetParts.isEmpty()) return emptyList()

    val poolsByPart = targetParts.map { part ->
        var pool = filteredExercisesForPickers(
            allAvailableExercises,
            part,
            equipmentCategories,
            gatedTags
        ).map { ExerciseLocalization.canonicalFor(it) ?: it }.distinct()
        if (easyMode) {
            val eligible = pool.filter { WorkoutTemplates.isBeginnerBuildEligible(it) }
            if (eligible.isNotEmpty()) pool = eligible
        }
        pool
    }

    val chosen = mutableListOf<String>()
    // ONE TURN PER BROAD TOPIC FIRST, then rotate inside each topic's precise parts.
    val topicGroups = LinkedHashMap<String, MutableList<Int>>()
    targetParts.forEachIndexed { index, part ->
        val topic = WorkoutTemplates.getTopicForMuscle(part)
        topicGroups.getOrPut(topic) { mutableListOf() }.add(index)
    }
    val groupPools = topicGroups.values.map { indices -> roundRobinPools(indices.map { poolsByPart[it] }) }
    var depth = 0
    while (chosen.size < limit && groupPools.any { depth < it.size }) {
        for (pool in groupPools) {
            if (chosen.size >= limit) break
            if (depth < pool.size) {
                val candidate = pool[depth]
                if (candidate !in inUse && candidate !in chosen) chosen.add(candidate)
            }
        }
        depth++
    }
    return chosen
}

/** A broad chosen group matches its whole topic; a precise chosen muscle matches itself. */
private fun chosenMatchesPart(chosen: String, part: String): Boolean {
    if (chosen.equals(part, ignoreCase = true)) return true
    val partTopic = WorkoutTemplates.getTopicForMuscle(part)
    val chosenTopic = WorkoutTemplates.getTopicForMuscle(chosen)
    if (chosen.equals("Upper Back", ignoreCase = true)) return partTopic == "Back"
    val isBroad = chosenTopic.equals(chosen, ignoreCase = true)
    return isBroad && chosenTopic == partTopic
}

/** Interleave pools so each precise muscle gets a turn before any of them repeats. */
private fun roundRobinPools(pools: List<List<String>>): List<String> {
    val out = mutableListOf<String>()
    val seen = mutableSetOf<String>()
    var depth = 0
    while (pools.any { depth < it.size }) {
        for (pool in pools) {
            if (depth < pool.size) {
                val candidate = pool[depth]
                if (seen.add(candidate)) out.add(candidate)
            }
        }
        depth++
    }
    return out
}
