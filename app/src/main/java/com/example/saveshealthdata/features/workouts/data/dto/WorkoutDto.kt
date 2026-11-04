package com.example.saveshealthdata.features.workouts.data.dto

import kotlinx.serialization.Serializable

/** Explicit projection of ExerciseSessionRecord; no inferred segments or repetitions. */
@Serializable
data class WorkoutDto(
    val metadata: WorkoutMetadataDto,
    val startTime: String,
    val endTime: String,
    val startZoneOffset: String?,
    val endZoneOffset: String?,
    val exerciseType: Int,
    val title: String?,
    val notes: String?,
    val segments: List<ExerciseSegmentDto>,
    val laps: List<ExerciseLapDto>,
    val plannedExerciseSessionId: String?,
)

@Serializable
data class WorkoutMetadataDto(
    val id: String,
    /** Health Connect `metadata.dataOrigin.packageName`. */
    val dataOriginPackageName: String,
    val lastModifiedTime: String,
    val clientRecordId: String?,
    val clientRecordVersion: Long,
    val recordingMethod: Int,
    val device: WorkoutDeviceDto?,
)

@Serializable
data class WorkoutDeviceDto(val manufacturer: String?, val model: String?, val type: Int)

@Serializable
data class ExerciseSegmentDto(
    val startTime: String,
    val endTime: String,
    val segmentType: Int,
    val repetitions: Int,
)

@Serializable
data class ExerciseLapDto(val startTime: String, val endTime: String, val lengthMeters: Double?)
