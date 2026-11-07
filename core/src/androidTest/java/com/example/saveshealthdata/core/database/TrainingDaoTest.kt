package com.example.saveshealthdata.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.saveshealthdata.core.database.entity.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrainingDaoTest {
    private lateinit var db: AppDatabase
    private val dao get() = db.trainingDao()
    private val exercise = ExerciseEntity("e", "Press", createdAt = 1)
    private val session = SourceSessionEntity("s", null, "2026-10-23", null, null, SourceType.HEVY, "https://hevy.com/workout/a", null, SyncStatus.SYNCED, LifecycleState.ACTIVE, "hash1", 1, 1)

    private fun performance(id: String, ordinal: Int, json: String = "[]") =
        ExercisePerformanceEntity(id, "e", "s", ordinal, "Press", json, 1)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    }

    @After fun tearDown() = db.close()

    @Test fun observeExerciseFiltersByIdInRoom() = runBlocking {
        dao.saveSnapshot(
            session,
            listOf(exercise),
            listOf(performance("a", 0)),
        )

        assertEquals("e", dao.observeExercise("e").first()?.id)
        assertNull(dao.observeExercise("missing").first())
    }

    @Test fun replacementKeepsRepeatedExercisesAndRemovesOldEntries() = runBlocking {
        dao.saveSnapshot(session, listOf(exercise), listOf(performance("a", 0), performance("b", 1)))
        assertEquals(2, dao.observePerformances("e").first().size)
        dao.saveSnapshot(session.copy(contentHash = "hash2"), emptyList(), listOf(performance("c", 0, "[{\"reps\":5}]")))
        val stored = dao.observePerformances("e").first()
        assertEquals(1, stored.size)
        assertEquals("c", stored.single().id)
        assertEquals("hash2", dao.session("s")?.contentHash)
    }

    @Test fun invalidReplacementRollsBackAllChanges() = runBlocking {
        dao.saveSnapshot(session, listOf(exercise), listOf(performance("a", 0)))
        try {
            dao.saveSnapshot(session.copy(contentHash = "hash2"), emptyList(), listOf(performance("b", 0), performance("c", 0)))
            fail("Duplicate ordinals must fail")
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            assertEquals("hash1", dao.session("s")?.contentHash)
            assertEquals("a", dao.observePerformances("e").first().single().id)
        }
    }

    @Test fun unchangedSnapshotDoesNotReplacePerformances() = runBlocking {
        dao.saveSnapshot(session, listOf(exercise), listOf(performance("a", 0)))
        dao.saveSnapshot(session.copy(lastCheckedAt = 2), emptyList(), listOf(performance("b", 0)))
        assertEquals("a", dao.observePerformances("e").first().single().id)
        assertEquals(2L, dao.session("s")?.lastCheckedAt)
    }

    @Test fun deletedSourceCannotBeAutomaticallyRestored() = runBlocking {
        dao.saveSnapshot(session, listOf(exercise), listOf(performance("a", 0)))
        dao.deleteLocalSession("s")
        try {
            dao.saveSnapshot(session, emptyList(), listOf(performance("b", 0)))
            fail("Deleted source must remain deleted")
        } catch (_: IllegalArgumentException) {
            assertEquals(LifecycleState.DELETED, dao.session("s")?.lifecycleState)
            assertTrue(dao.observePerformances("e").first().isEmpty())
        }
    }

    @Test fun importMarkerAndRecordsCommitTogether() = runBlocking {
        val imported = session.copy(sourceType = SourceType.IMPORTED, hevyUrl = null)
        val marker = ImportMarkerEntity("history", 1)
        try {
            dao.importHistory(marker, listOf(exercise), listOf(imported), listOf(performance("a", 0), performance("b", 0)))
            fail("Duplicate ordinals must fail")
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            assertNull(dao.session("s"))
            assertNull(dao.importMarker("history"))
        }
        dao.importHistory(marker, listOf(exercise), listOf(imported), listOf(performance("a", 0)))
        assertNotNull(dao.importMarker("history"))
        assertEquals(SourceType.IMPORTED, dao.session("s")?.sourceType)
    }
}
