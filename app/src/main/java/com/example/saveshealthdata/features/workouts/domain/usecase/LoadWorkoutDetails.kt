package com.example.saveshealthdata.features.workouts.domain.usecase

import com.example.saveshealthdata.features.workouts.domain.repository.WorkoutDetailsRepository

class LoadWorkoutDetails(private val repository: WorkoutDetailsRepository) {
    suspend operator fun invoke(url: String) = repository.load(url)
}
