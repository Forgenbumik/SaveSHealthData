package com.example.saveshealthdata.features.sync

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.saveshealthdata.core.database.AppDatabase
import com.example.saveshealthdata.features.sync.data.RoomHevySyncRepository
import com.example.saveshealthdata.features.sync.domain.HevySaveResult
import com.example.saveshealthdata.features.workouts.domain.model.*
import com.example.saveshealthdata.features.workouts.domain.repository.WorkoutDetailsRepository
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomHevySyncRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: RoomHevySyncRepository
    private var calls = 0
    private var failNetwork = false
    private var reps = 5
    private val id = "123e4567-e89b-12d3-a456-426614174000"
    private val short = "https://hevy.com/workout/short123"
    private val uuid = "https://hevy.com/workout/$id"

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).build()
        val loader = object : WorkoutDetailsRepository {
            override suspend fun load(url: String): HevyWorkoutParseResult {
                calls++
                if (failNetwork) throw IOException("network")
                val set = HevySet(
                    order = 1,
                    type = HevySetType(HevySetType.Kind.NORMAL, "normal"),
                    repetitions = reps,
                    weight = HevyWeight("32.5", "kg"),
                )
                val date = WorkoutDate(
                    rawValue = "2026-10-23",
                    instant = null,
                    localDate = LocalDate.parse("2026-10-23"),
                    zoneOffset = null,
                )
                val workout = HevyWorkoutDetails(
                    sourceUrl = url,
                    title = "Example",
                    date = date,
                    exercises = listOf(
                        HevyExercise(1, "Press", listOf(set), "template"),
                    ),
                    canonicalId = id,
                    shortId = "short123",
                )
                return HevyWorkoutParseResult(workout, "JSON", emptyList(), emptyList())
            }
        }
        repository = RoomHevySyncRepository(
            db,
            loader,
            Clock.fixed(
                Instant.parse("2026-10-24T00:00:00Z"),
                ZoneOffset.UTC,
            ),
        )
    }

    @After fun close() = db.close()

    @Test fun aliasesRefreshAndNetworkErrorPreserveData() = runBlocking {
        assertEquals(
            HevySaveResult.ADDED,
            repository.sync(short, healthConnectId = "health-record"),
        )
        assertEquals(HevySaveResult.ALREADY_KNOWN, repository.sync(short))
        assertEquals(1, calls)
        assertEquals(
            HevySaveResult.ALREADY_KNOWN,
            repository.sync(uuid, healthConnectId = "health-record"),
        )
        assertEquals(1, calls)
        assertEquals(1, db.trainingDao().observeSessions().first().size)
        assertEquals(HevySaveResult.UNCHANGED, repository.sync(uuid, refresh = true))
        reps = 8
        assertEquals(HevySaveResult.UPDATED, repository.sync(short, refresh = true))
        val session = db.trainingDao().sessionByHevyId(id)!!
        val performance = db.trainingDao().performancesForSession(session.id).single()
        assertTrue(performance.setsJson.contains("\"reps\":8"))
        assertTrue(performance.setsJson.contains("\"weightGrams\":32500"))
        failNetwork = true
        try {
            repository.sync(short, refresh = true)
            fail("Expected network error")
        } catch (_: IOException) {
            // Expected: the previous snapshot must remain intact.
        }
        assertEquals(performance, db.trainingDao().performancesForSession(session.id).single())
        assertEquals(1, db.trainingDao().observeExercises().first().size)
    }

    @Test fun deletedSourceCannotReturnThroughOtherAlias() = runBlocking {
        repository.sync(short)
        val session = db.trainingDao().sessionByHevyId(id)!!
        db.trainingDao().deleteLocalSession(session.id)
        assertEquals(HevySaveResult.SUPPRESSED, repository.sync(short))
        assertEquals(HevySaveResult.SUPPRESSED, repository.sync(uuid))
        assertTrue(db.trainingDao().performancesForSession(session.id).isEmpty())
    }
}
