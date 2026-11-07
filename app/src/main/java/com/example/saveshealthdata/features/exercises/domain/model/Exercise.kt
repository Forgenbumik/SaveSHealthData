package com.example.saveshealthdata.features.exercises.domain.model

import java.time.LocalDate

data class Exercise(
    val id: String,
    val name: String,
    val equipment: String?,
    val movementPattern: String?,
    val loadMode: String?,
    val performances: List<ExercisePerformance>,
)

data class ExercisePerformance(
    val id: String,
    val sourceSessionId: String,
    val sourceOrdinal: Int,
    val originalName: String,
    val performedOn: LocalDate,
    val startedAtEpochMs: Long?,
    val sourceType: PerformanceSource,
    val hevyUrl: String?,
    val sets: List<PerformanceSet>,
)

data class PerformanceSet(
    val order: Int,
    val type: PerformanceSetType,
    val weightGrams: Long?,
    val reps: Int?,
    val seconds: Long?,
    val distance: String?,
)

enum class PerformanceSetType {
    WARMUP,
    WORKING,
    FAILURE,
    UNKNOWN,
}

enum class PerformanceSource {
    HEVY,
    IMPORTED,
}
