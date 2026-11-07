package com.example.saveshealthdata.features.exercises.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.saveshealthdata.features.exercises.domain.usecase.ExerciseSummary
import com.example.saveshealthdata.features.exercises.domain.usecase.ObserveExerciseSummaries
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExercisesUiState(
    val query: String = "",
    val exercises: List<ExerciseSummary> = emptyList(),
    val loading: Boolean = true,
    val error: Boolean = false,
)

class ExercisesViewModel(
    private val observeExerciseSummaries: ObserveExerciseSummaries,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ExercisesUiState())
    val state = mutableState.asStateFlow()

    private var allExercises = emptyList<ExerciseSummary>()

    init {
        viewModelScope.launch {
            observeExerciseSummaries()
                .catch { error ->
                    if (error is CancellationException) throw error
                    mutableState.update {
                        it.copy(loading = false, error = true)
                    }
                }
                .collectLatest { exercises ->
                    allExercises = exercises
                    mutableState.update { state ->
                        state.copy(
                            exercises = exercises.filtered(state.query),
                            loading = false,
                            error = false,
                        )
                    }
                }
        }
    }

    fun changeQuery(query: String) {
        mutableState.update {
            it.copy(
                query = query,
                exercises = allExercises.filtered(query),
            )
        }
    }

    private fun List<ExerciseSummary>.filtered(query: String): List<ExerciseSummary> {
        val value = query.trim()
        return if (value.isEmpty()) this else filter {
            it.name.contains(value, ignoreCase = true)
        }
    }
}
