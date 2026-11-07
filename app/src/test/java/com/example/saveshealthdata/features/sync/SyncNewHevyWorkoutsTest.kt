package com.example.saveshealthdata.features.sync

import com.example.saveshealthdata.core.time.DateRange
import com.example.saveshealthdata.features.sync.domain.HevySaveResult
import com.example.saveshealthdata.features.sync.domain.HevySyncRepository
import com.example.saveshealthdata.features.sync.domain.SyncHevyWorkout
import com.example.saveshealthdata.features.sync.domain.SyncNewHevyWorkouts
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutDetail
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutExport
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutSummary
import com.example.saveshealthdata.features.workouts.domain.repository.WorkoutRepository
import com.example.saveshealthdata.features.workouts.domain.usecase.ExtractWorkoutUrl
import com.example.saveshealthdata.features.workouts.domain.usecase.ListHevyWorkouts
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncNewHevyWorkoutsTest {
    private val zone = ZoneId.of("Europe/Moscow")
    private val clock = Clock.fixed(
        Instant.parse("2026-11-07T09:00:00Z"),
        zone,
    )

    @Test
    fun `reads urls from Health Connect and reports partial failure`() = runBlocking {
        val workouts = listOf(
            workout("one", "https://hevy.com/workout/one"),
            workout("without-url", null),
            workout("known", "https://hevy.com/workout/known"),
            workout("failed", "https://hevy.com/workout/failed"),
        )
        val workoutRepository = FakeWorkoutRepository(workouts)
        val syncRepository = FakeSyncRepository(
            mapOf(
                "https://hevy.com/workout/one" to HevySaveResult.ADDED,
                "https://hevy.com/workout/known" to HevySaveResult.ALREADY_KNOWN,
            ),
        )
        val useCase = useCase(workoutRepository, syncRepository)

        val result = useCase()

        assertEquals(4, result.scanned)
        assertEquals(3, result.linksFound)
        assertEquals(1, result.added)
        assertEquals(2, result.skipped)
        assertEquals(1, result.failed)
        assertNull(result.completedAtEpochMs)
        assertNull(syncRepository.markedAt)
        assertEquals("one", syncRepository.healthIds.first())
        assertEquals(LocalDate.parse("2026-10-09"), workoutRepository.range?.first)
        assertEquals(LocalDate.parse("2026-11-07"), workoutRepository.range?.last)
    }

    @Test
    fun `records completion when every candidate succeeds`() = runBlocking {
        val workoutRepository = FakeWorkoutRepository(
            listOf(workout("one", "https://hevy.com/workout/one")),
        )
        val syncRepository = FakeSyncRepository(
            mapOf("https://hevy.com/workout/one" to HevySaveResult.ADDED),
        )

        val result = useCase(workoutRepository, syncRepository)()

        assertEquals(clock.millis(), result.completedAtEpochMs)
        assertEquals(clock.millis(), syncRepository.markedAt)
    }

    private fun useCase(
        workouts: WorkoutRepository,
        syncRepository: HevySyncRepository,
    ) = SyncNewHevyWorkouts(
        listHevyWorkouts = ListHevyWorkouts(workouts, ExtractWorkoutUrl()),
        syncHevyWorkout = SyncHevyWorkout(syncRepository),
        repository = syncRepository,
        clock = clock,
    )

    private fun workout(id: String, url: String?): WorkoutSummary = WorkoutSummary(
        id = id,
        dataOrigin = "com.hevy",
        startTime = clock.instant(),
        title = null,
        notes = url,
        workoutUrl = null,
    )

    private class FakeWorkoutRepository(
        private val workouts: List<WorkoutSummary>,
    ) : WorkoutRepository {
        var range: DateRange? = null

        override suspend fun list(range: DateRange): List<WorkoutSummary> {
            this.range = range
            return workouts
        }

        override suspend fun get(uid: String): WorkoutDetail = error("Not used")

        override suspend fun export(range: DateRange): WorkoutExport = error("Not used")

        override suspend fun export(uid: String): WorkoutExport = error("Not used")
    }

    private class FakeSyncRepository(
        private val results: Map<String, HevySaveResult>,
    ) : HevySyncRepository {
        val healthIds = mutableListOf<String>()
        var markedAt: Long? = null

        override suspend fun sync(
            url: String,
            refresh: Boolean,
            healthConnectId: String?,
        ): HevySaveResult {
            healthConnectId?.let(healthIds::add)
            return results[url] ?: throw IOException("network")
        }

        override suspend fun lastHealthConnectSyncAt(): Long? = markedAt

        override suspend fun markHealthConnectSyncSuccessful(epochMs: Long) {
            markedAt = epochMs
        }

        override suspend fun refresh(sourceSessionId: String): HevySaveResult =
            error("Not used")

        override suspend fun deleteLocal(sourceSessionId: String) {
            error("Not used")
        }
    }
}
