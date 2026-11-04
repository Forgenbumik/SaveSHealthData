package com.example.saveshealthdata.features.workouts.data.api

import com.example.saveshealthdata.core.time.DateRange
import com.example.saveshealthdata.features.workouts.data.dto.WorkoutDto

interface WorkoutApi {
    suspend fun readPage(
        range: DateRange,
        dataOriginPackage: String,
        pageToken: String?,
    ): WorkoutPage
    suspend fun readByUid(uid: String): WorkoutDto?
}

data class WorkoutPage(val workouts: List<WorkoutDto>, val nextPageToken: String?)
