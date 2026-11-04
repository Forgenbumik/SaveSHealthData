package com.example.saveshealthdata.features.workouts.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.saveshealthdata.core.time.DateRange
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutExport
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutSummary
import com.example.saveshealthdata.features.workouts.domain.model.HevyWorkoutParseResult
import com.example.saveshealthdata.features.workouts.domain.usecase.ExportWorkouts
import com.example.saveshealthdata.features.workouts.domain.usecase.ListHevyWorkouts
import com.example.saveshealthdata.features.workouts.domain.usecase.LoadWorkoutDetails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeParseException

data class WorkoutsState(
    val firstDate: String,
    val lastDate: String,
    val zoneId: String,
    val busy: Boolean = false,
    val connected: Boolean = false,
    val loadedRange: DateRange? = null,
    val workouts: List<WorkoutSummary> = emptyList(),
    val details: Map<String, WorkoutDetailsState> = emptyMap(),
    val pendingExport: WorkoutExport? = null,
    val message: String? = null,
)

sealed interface WorkoutDetailsState {
    data object NotLoaded : WorkoutDetailsState
    data object Loading : WorkoutDetailsState
    data class Loaded(val result: HevyWorkoutParseResult) : WorkoutDetailsState
    data class Failed(val message: String) : WorkoutDetailsState
}

class WorkoutsViewModel(
    private val savedState: SavedStateHandle,
    private val listHevyWorkouts: ListHevyWorkouts,
    private val exportWorkouts: ExportWorkouts,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val loadWorkoutDetails: LoadWorkoutDetails? = null,
) : ViewModel() {
    private val today = LocalDate.now(clock)
    private val mutableState = MutableStateFlow(WorkoutsState(
        firstDate = savedState["healthConnect.firstDate"] ?: today.minusDays(29).toString(),
        lastDate = savedState["healthConnect.lastDate"] ?: today.toString(),
        zoneId = clock.zone.id,
    ))
    val state = mutableState.asStateFlow()

    fun changeDates(first: String, last: String) {
        if (state.value.busy || state.value.pendingExport != null) return
        savedState["healthConnect.firstDate"] = first
        savedState["healthConnect.lastDate"] = last
        mutableState.update { it.copy(firstDate = first, lastDate = last, loadedRange = null, workouts = emptyList(), message = null) }
    }

    fun connecting() { mutableState.update { it.copy(busy = true, message = null) } }

    fun connectionResult(granted: Boolean, error: String? = null, showDenial: Boolean = true) {
        mutableState.update { it.copy(
            busy = false,
            connected = granted,
            workouts = if (granted) it.workouts else emptyList(),
            details = if (granted) it.details else emptyMap(),
            loadedRange = if (granted) it.loadedRange else null,
            pendingExport = if (granted) it.pendingExport else null,
            message = error ?: if (!granted && showDenial) "Health Connect workout read permission was not granted." else null,
        ) }
        if (granted) load()
    }

    fun load() = runOperation {
        val range = parseRange()
        mutableState.update { it.copy(workouts = emptyList(), details = emptyMap(), loadedRange = null) }
        val workouts = listHevyWorkouts(range)
        mutableState.update { it.copy(workouts = workouts, loadedRange = range) }
        loadWorkoutDetails?.let { loader ->
            loadDetailsFor(workouts, loader)
        }
    }

    fun prepareExport() = runOperation {
        val export = exportWorkouts(parseRange())
        mutableState.update { it.copy(pendingExport = export) }
    }

    fun loadDetails(workout: WorkoutSummary) {
        val loader = loadWorkoutDetails ?: return
        val url = workout.workoutUrl ?: return
        if (state.value.details[workout.id] is WorkoutDetailsState.Loading) return
        mutableState.update { it.copy(details = it.details + (workout.id to WorkoutDetailsState.Loading)) }
        viewModelScope.launch {
            loadDetailsNow(workout, loader)
        }
    }

    fun loadAllDetails() {
        val loader = loadWorkoutDetails ?: return
        viewModelScope.launch {
            loadDetailsFor(state.value.workouts, loader)
        }
    }

    private suspend fun loadDetailsFor(workouts: List<WorkoutSummary>, loader: LoadWorkoutDetails) = coroutineScope {
        val semaphore = Semaphore(2)
        workouts
            .filter { it.workoutUrl != null && state.value.details[it.id] !is WorkoutDetailsState.Loading }
            .map { workout ->
                mutableState.update { it.copy(details = it.details + (workout.id to WorkoutDetailsState.Loading)) }
                async { semaphore.withPermit { loadDetailsNow(workout, loader) } }
            }
            .awaitAll()
    }

    private suspend fun loadDetailsNow(workout: WorkoutSummary, loader: LoadWorkoutDetails) {
        try {
            val parsed = loader(workout.workoutUrl!!)
            mutableState.update { it.copy(details = it.details + (workout.id to WorkoutDetailsState.Loaded(parsed))) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            mutableState.update { it.copy(details = it.details + (workout.id to WorkoutDetailsState.Failed(error.message ?: "Could not load workout"))) }
        }
    }

    // The composable owns the document picker. Keep the payload through rotation, not process death.
    fun takeExport(): WorkoutExport? {
        val export = state.value.pendingExport
        mutableState.update { it.copy(pendingExport = null) }
        return export
    }

    fun reportMessage(message: String) { mutableState.update { it.copy(message = message) } }

    fun saveExport(writer: suspend (String) -> Unit) {
        val export = takeExport()
        if (export == null) {
            reportMessage("Export data was lost after restart. Please export again.")
            return
        }
        runOperation {
            writer(export.json)
            reportMessage("JSON saved")
        }
    }

    private fun parseRange(): DateRange {
        try {
            return DateRange(LocalDate.parse(state.value.firstDate), LocalDate.parse(state.value.lastDate), clock.zone)
        } catch (_: DateTimeParseException) {
            error("Enter dates in YYYY-MM-DD format")
        }
    }

    private fun runOperation(block: suspend () -> Unit) {
        if (state.value.busy || state.value.pendingExport != null) return
        mutableState.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: SecurityException) {
                mutableState.update { it.copy(
                    connected = false,
                    workouts = emptyList(),
                    loadedRange = null,
                    pendingExport = null,
                    message = error.message ?: "Allow Health Connect to read workout sessions.",
                ) }
            } catch (error: Exception) {
                mutableState.update { it.copy(message = error.message ?: "Request failed") }
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }
}
