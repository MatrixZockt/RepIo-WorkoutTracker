package com.grafizum.repio.ui.components

import com.grafizum.repio.data.ExerciseLocalization
import com.grafizum.repio.data.WorkoutTemplates

/**
 * Small set of exercises to suggest under the day's list in the routine editor.
 *
 * The suggestions come from the muscles the day already trains (falling back to the whole
 * pool on a rest day), are gated by the user's own kit and exclude what is already in the
 * day. Muscles are interleaved round-robin so one big group cannot fill every slot.
 */
fun recommendedExercisesForDay(
    dayMuscleGroups: List<String>,
    inUseNames: Set<String>,
    allAvailableExercises: List<String>,
    equipmentCategories: List<String>,
    grantedTags: Set<String>?,
    limit: Int = 4
): List<String> {
    if (limit <= 0 || allAvailableExercises.isEmpty()) return emptyList()
    val gatedTags = WorkoutTemplates.pickerGrantedTags(grantedTags, equipmentCategories)
    val inUse = inUseNames.map { ExerciseLocalization.canonicalFor(it) ?: it }.toSet()
    val chosen = mutableListOf<String>()

    fun takeFrom(muscle: String?) {
        val pool = filteredExercisesForPickers(
            allAvailableExercises,
            muscle,
            equipmentCategories,
            gatedTags
        )
        for (name in pool) {
            if (chosen.size >= limit) return
            val canonical = ExerciseLocalization.canonicalFor(name) ?: name
            if (canonical in inUse || chosen.contains(canonical)) continue
            chosen.add(canonical)
        }
    }

    val muscles = dayMuscleGroups.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (muscles.isEmpty()) {
        takeFrom(null)
        return chosen
    }

    // Round-robin across the day's muscles so each gets a turn before any repeats.
    val pools = muscles.map { muscle ->
        filteredExercisesForPickers(allAvailableExercises, muscle, equipmentCategories, gatedTags)
            .map { ExerciseLocalization.canonicalFor(it) ?: it }
            .distinct()
    }
    var depth = 0
    while (chosen.size < limit && pools.any { depth < it.size }) {
        for (pool in pools) {
            if (chosen.size >= limit) break
            if (depth < pool.size) {
                val candidate = pool[depth]
                if (candidate !in inUse && candidate !in chosen) chosen.add(candidate)
            }
        }
        depth++
    }

    // A day whose muscle filter yields nothing falls back to any allowed movement.
    if (chosen.isEmpty()) takeFrom(null)
    return chosen
}
