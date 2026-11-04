package com.example.saveshealthdata.features.workouts.data

import com.example.saveshealthdata.features.workouts.data.dto.WorkoutDto
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutDetail
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutSegment
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutSummary
import java.time.Instant

fun WorkoutDto.toSummary() = WorkoutSummary(
    id = metadata.id,
    dataOrigin = metadata.dataOriginPackageName,
    startTime = Instant.parse(startTime),
    title = title,
    notes = notes,
    workoutUrl = null,
)

fun WorkoutDto.toDomain() = WorkoutDetail(
    summary = toSummary(),
    notes = notes,
    segments = segments.map {
        WorkoutSegment(Instant.parse(it.startTime), Instant.parse(it.endTime), it.segmentType, it.repetitions)
    },
)
