package com.example.saveshealthdata.features.workouts.domain.repository

import com.example.saveshealthdata.features.workouts.domain.model.HevyWorkoutParseResult

interface WorkoutDetailsRepository {
    suspend fun load(url: String): HevyWorkoutParseResult
}
