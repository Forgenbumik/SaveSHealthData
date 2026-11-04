package com.example.saveshealthdata.features.workouts.domain.model

import java.time.Instant

data class WorkoutSummary(
    val id: String,
    val dataOrigin: String,
    val startTime: Instant,
    val title: String?,
    val notes: String?,
    val workoutUrl: String?,
)

data class WorkoutDetail(
    val summary: WorkoutSummary,
    val notes: String?,
    val segments: List<WorkoutSegment>,
)

data class WorkoutSegment(
    val start: Instant,
    val end: Instant,
    val type: Int,
    val repetitions: Int,
)

data class WorkoutExport(val fileName: String, val json: String)
