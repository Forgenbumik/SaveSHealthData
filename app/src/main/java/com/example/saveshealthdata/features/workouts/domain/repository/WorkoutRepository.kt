package com.example.saveshealthdata.features.workouts.domain.repository

import com.example.saveshealthdata.core.time.DateRange
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutDetail
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutExport
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutSummary

interface WorkoutRepository {
    suspend fun list(range: DateRange): List<WorkoutSummary>
    suspend fun get(uid: String): WorkoutDetail
    suspend fun export(range: DateRange): WorkoutExport
    suspend fun export(uid: String): WorkoutExport
}
