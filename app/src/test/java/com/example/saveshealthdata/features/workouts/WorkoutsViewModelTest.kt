package com.example.saveshealthdata.features.workouts

import androidx.lifecycle.SavedStateHandle
import com.example.saveshealthdata.core.time.DateRange
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutDetail
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutExport
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutSummary
import com.example.saveshealthdata.features.workouts.domain.repository.WorkoutRepository
import com.example.saveshealthdata.features.workouts.domain.usecase.ExportWorkouts
import com.example.saveshealthdata.features.workouts.domain.usecase.ExtractWorkoutUrl
import com.example.saveshealthdata.features.workouts.domain.usecase.ListHevyWorkouts
import com.example.saveshealthdata.features.workouts.presentation.WorkoutsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun `permission grant queries the latest 30 days in phone timezone and extracts workout URL`() = runTest(dispatcher) {
        val repo = FakeRepository()
        val model = model(repo)
        model.connectionResult(true)
        advanceUntilIdle()
        assertEquals("2026-10-07", model.state.value.firstDate)
        assertEquals("2026-11-05", model.state.value.lastDate)
        assertEquals("2026-10-06T21:00:00Z", repo.lastRange!!.start.toString())
        assertEquals("2026-11-05T21:00:00Z", repo.lastRange!!.endExclusive.toString())
        assertEquals("https://hevy.com/workout/abc", model.state.value.workouts.single().workoutUrl)
        assertEquals("com.hevy", model.state.value.workouts.single().dataOrigin)
    }

    @Test fun `invalid date is shown without querying repository`() = runTest(dispatcher) {
        val repo = FakeRepository()
        val model = model(repo)
        model.changeDates("bad", "2026-10-23")
        model.load()
        advanceUntilIdle()
        assertEquals(0, repo.reads)
        assertFalse(model.state.value.busy)
        assertTrue(model.state.value.message!!.contains("YYYY-MM-DD"))
    }

    @Test fun `permission denial does not load data`() = runTest(dispatcher) {
        val repo = FakeRepository()
        val model = model(repo)
        model.connecting()
        model.connectionResult(false)
        advanceUntilIdle()
        assertFalse(model.state.value.connected)
        assertFalse(model.state.value.busy)
        assertNull(model.state.value.loadedRange)
        assertEquals(0, repo.reads)
    }

    @Test fun `revoked permission clears previous results and requests access again`() = runTest(dispatcher) {
        val repo = FakeRepository()
        val model = model(repo)
        model.connectionResult(true)
        advanceUntilIdle()
        assertEquals(1, model.state.value.workouts.size)
        repo.failure = SecurityException("Permission revoked")
        model.load()
        advanceUntilIdle()
        assertFalse(model.state.value.connected)
        assertTrue(model.state.value.workouts.isEmpty())
        assertNull(model.state.value.loadedRange)
        assertEquals("Permission revoked", model.state.value.message)
        assertFalse(model.state.value.busy)
    }

    @Test fun `provider failure is an error not a successful empty day`() = runTest(dispatcher) {
        val repo = FakeRepository().apply { failure = IllegalStateException("Service unavailable") }
        val model = model(repo)
        model.connectionResult(true)
        advanceUntilIdle()
        assertNull(model.state.value.loadedRange)
        assertEquals("Service unavailable", model.state.value.message)
        assertFalse(model.state.value.busy)
    }

    @Test fun `export reports success only after writer completes and propagates failure`() = runTest(dispatcher) {
        val model = model(FakeRepository())
        model.prepareExport()
        advanceUntilIdle()
        assertNotNull(model.state.value.pendingExport)
        model.saveExport { error("Недостаточно места") }
        advanceUntilIdle()
        assertEquals("Недостаточно места", model.state.value.message)
        assertNull(model.state.value.pendingExport)
        assertFalse(model.state.value.busy)
        model.prepareExport()
        advanceUntilIdle()
        var written: String? = null
        model.saveExport { written = it }
        advanceUntilIdle()
        assertEquals("{}", written)
        assertEquals("JSON saved", model.state.value.message)
    }

    private fun model(repository: WorkoutRepository) = WorkoutsViewModel(
        SavedStateHandle(), ListHevyWorkouts(repository, ExtractWorkoutUrl()), ExportWorkouts(repository),
        Clock.fixed(Instant.parse("2026-11-05T09:00:00Z"), ZoneId.of("Europe/Moscow")),
    )

    private class FakeRepository : WorkoutRepository {
        var reads = 0
        var lastRange: DateRange? = null
        var failure: Exception? = null
        override suspend fun list(range: DateRange): List<WorkoutSummary> {
            reads++
            lastRange = range
            failure?.let { throw it }
            return listOf(WorkoutSummary(
                id = "id",
                dataOrigin = "com.hevy",
                startTime = range.start.plusSeconds(3600),
                title = "Strength workout",
                notes = "View workout: https://hevy.com/workout/abc",
                workoutUrl = null,
            ))
        }
        override suspend fun get(uid: String): WorkoutDetail = error("No detail")
        override suspend fun export(range: DateRange) = WorkoutExport("workouts.json", "{}")
        override suspend fun export(uid: String) = WorkoutExport("workout.json", "{}")
    }
}
