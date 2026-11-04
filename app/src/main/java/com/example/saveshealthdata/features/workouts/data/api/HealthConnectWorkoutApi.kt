package com.example.saveshealthdata.features.workouts.data.api

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.example.saveshealthdata.core.health.HealthConnectProvider
import com.example.saveshealthdata.core.time.DateRange
import com.example.saveshealthdata.features.workouts.data.dto.ExerciseLapDto
import com.example.saveshealthdata.features.workouts.data.dto.ExerciseSegmentDto
import com.example.saveshealthdata.features.workouts.data.dto.WorkoutDeviceDto
import com.example.saveshealthdata.features.workouts.data.dto.WorkoutDto
import com.example.saveshealthdata.features.workouts.data.dto.WorkoutMetadataDto
import com.example.saveshealthdata.features.workouts.data.HEVY_PACKAGE_NAME

class HealthConnectWorkoutApi(private val provider: HealthConnectProvider) : WorkoutApi {
    override suspend fun readPage(range: DateRange, dataOriginPackage: String, pageToken: String?): WorkoutPage {
        val response = provider.authorizedClient().readRecords(
            ReadRecordsRequest(
                recordType = ExerciseSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(range.start, range.endExclusive),
                dataOriginFilter = setOf(DataOrigin(dataOriginPackage)),
                // Keep every exercise type, including OTHER_WORKOUT.
                ascendingOrder = false,
                pageSize = 100,
                pageToken = pageToken,
            ),
        )
        return WorkoutPage(response.records.map { it.toDto() }, response.pageToken)
    }

    override suspend fun readByUid(uid: String): WorkoutDto? =
        provider.authorizedClient().readRecord(ExerciseSessionRecord::class, uid).record.toDto()
            .takeIf { it.metadata.dataOriginPackageName == HEVY_PACKAGE_NAME }
}

/** Preserve every segment, even REST/PAUSE segments or repetitions == 0. */
internal fun ExerciseSessionRecord.toDto() = WorkoutDto(
    metadata = WorkoutMetadataDto(
        id = metadata.id,
        dataOriginPackageName = metadata.dataOrigin.packageName,
        lastModifiedTime = metadata.lastModifiedTime.toString(),
        clientRecordId = metadata.clientRecordId,
        clientRecordVersion = metadata.clientRecordVersion,
        recordingMethod = metadata.recordingMethod,
        device = metadata.device?.let { WorkoutDeviceDto(it.manufacturer, it.model, it.type) },
    ),
    startTime = startTime.toString(),
    endTime = endTime.toString(),
    startZoneOffset = startZoneOffset?.toString(),
    endZoneOffset = endZoneOffset?.toString(),
    exerciseType = exerciseType,
    title = title,
    notes = notes,
    segments = segments.map {
        ExerciseSegmentDto(it.startTime.toString(), it.endTime.toString(), it.segmentType, it.repetitions)
    },
    laps = laps.map { ExerciseLapDto(it.startTime.toString(), it.endTime.toString(), it.length?.inMeters) },
    plannedExerciseSessionId = plannedExerciseSessionId,
)
