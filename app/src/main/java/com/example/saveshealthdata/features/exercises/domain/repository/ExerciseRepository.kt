package com.example.saveshealthdata.features.exercises.domain.repository

import com.example.saveshealthdata.features.exercises.domain.model.Exercise
import kotlinx.coroutines.flow.Flow

interface ExerciseRepository {
    fun observeExercises(): Flow<List<Exercise>>

    fun observeExercise(exerciseId: String): Flow<Exercise?>
}
