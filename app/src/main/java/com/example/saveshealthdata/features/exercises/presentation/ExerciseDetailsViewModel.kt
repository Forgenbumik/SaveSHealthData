package com.example.saveshealthdata.features.exercises.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.saveshealthdata.app.Destination
import com.example.saveshealthdata.features.exercises.domain.model.ExercisePerformance
import com.example.saveshealthdata.features.exercises.domain.usecase.BuildExerciseAnalytics
import com.example.saveshealthdata.features.exercises.domain.usecase.ExerciseAnalytics
import com.example.saveshealthdata.features.exercises.domain.usecase.ExerciseMetric
import com.example.saveshealthdata.features.exercises.domain.usecase.ExercisePeriod
import com.example.saveshealthdata.features.exercises.domain.usecase.ObserveExercise
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExerciseDetailsUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val notFound: Boolean = false,
    val analytics: ExerciseAnalytics? = null,
    val selectedPerformance: ExercisePerformance? = null,
)

class ExerciseDetailsViewModel(
    savedStateHandle: SavedStateHandle,
    observeExercise: ObserveExercise,
    private val buildAnalytics: BuildExerciseAnalytics,
) : ViewModel() {
    private val exerciseId =
        savedStateHandle.toRoute<Destination.ExerciseDetails>().exerciseId
    private val metric = MutableStateFlow(ExerciseMetric.MAX_WEIGHT)
    private val period = MutableStateFlow(ExercisePeriod.ALL)
    private val selectedPerformanceId = MutableStateFlow<String?>(null)
    private val mutableState = MutableStateFlow(ExerciseDetailsUiState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                observeExercise(exerciseId),
                metric,
                period,
                selectedPerformanceId,
            ) { exercise, selectedMetric, selectedPeriod, selectedId ->
                if (exercise == null) {
                    ExerciseDetailsUiState(loading = false, notFound = true)
                } else {
                    val analytics = buildAnalytics(
                        exercise,
                        selectedMetric,
                        selectedPeriod,
                    )
                    val selected = exercise.performances
                        .firstOrNull { it.id == selectedId }
                        ?: exercise.performances.firstOrNull()
                    ExerciseDetailsUiState(
                        loading = false,
                        analytics = analytics,
                        selectedPerformance = selected,
                    )
                }
            }.catch { error ->
                if (error is CancellationException) throw error
                emit(ExerciseDetailsUiState(loading = false, error = true))
            }.collect { state ->
                mutableState.value = state
            }
        }
    }

    fun selectMetric(value: ExerciseMetric) {
        metric.value = value
    }

    fun selectPeriod(value: ExercisePeriod) {
        period.value = value
    }

    fun selectPerformance(id: String) {
        selectedPerformanceId.value = id
        mutableState.update { it.copy(error = false) }
    }
}
