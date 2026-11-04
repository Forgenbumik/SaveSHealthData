package com.example.saveshealthdata.features.workouts.domain.usecase

import com.example.saveshealthdata.core.time.DateRange
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutDetail
import com.example.saveshealthdata.features.workouts.domain.repository.WorkoutRepository

class ListHevyWorkouts(
    private val repository: WorkoutRepository,
    private val extractWorkoutUrl: ExtractWorkoutUrl,
) {
    suspend operator fun invoke(range: DateRange) = repository.list(range).map { workout ->
        workout.copy(workoutUrl = extractWorkoutUrl(workout.notes))
    }
}

class GetWorkout(private val repository: WorkoutRepository) {
    suspend operator fun invoke(uid: String): WorkoutDetail {
        require(uid.isNotBlank())
        return repository.get(uid)
    }
}

class ExportWorkouts(private val repository: WorkoutRepository) {
    suspend operator fun invoke(range: DateRange) = repository.export(range)
    suspend operator fun invoke(uid: String) = repository.export(uid)
}
