package com.example.saveshealthdata.features.workouts.data.dto

import kotlinx.serialization.Serializable

/** App-owned envelope. Records contain the selected Health Connect fields. */
@Serializable
data class WorkoutExportDto(
    val schemaVersion: Int = 2,
    val provider: String = "Health Connect",
    val clientLibraryVersion: String = "1.1.0",
    val recordType: String = "ExerciseSessionRecord",
    val exportedAt: String,
    val range: WorkoutExportRangeDto?,
    val records: List<WorkoutDto>,
)

@Serializable
data class WorkoutExportRangeDto(
    val firstDate: String,
    val lastDateInclusive: String,
    val zoneId: String,
    val startInclusive: String,
    val endExclusive: String,
    val selection: String = "record startTime",
)
