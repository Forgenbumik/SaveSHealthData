package com.example.saveshealthdata.features.workouts.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

data class HevyWorkoutDetails(val sourceUrl: String, val title: String?, val date: WorkoutDate, val exercises: List<HevyExercise>, val canonicalId: String? = null, val shortId: String? = null)
data class HevyExercise(val order: Int, val title: String, val sets: List<HevySet>, val templateId: String? = null)
data class HevySet(val order: Int, val type: HevySetType, val repetitions: Int?, val weight: HevyWeight?, val durationSeconds: Long? = null, val distanceMeters: String? = null)
data class HevyWeight(val rawValue: String, val rawUnit: String?)
data class WorkoutDate(val rawValue: String, val instant: Instant?, val localDate: LocalDate?, val zoneOffset: ZoneOffset?)
data class HevySetType(val canonical: Kind, val rawValue: String?) {
    enum class Kind { NORMAL, WARM_UP, DROP_SET, FAILURE, UNKNOWN }
}
data class HevyWorkoutParseResult(
    val workout: HevyWorkoutDetails,
    val strategy: String,
    val missingFields: List<String>,
    val warnings: List<String>,
)
