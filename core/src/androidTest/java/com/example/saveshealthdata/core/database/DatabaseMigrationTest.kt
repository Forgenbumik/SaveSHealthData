package com.example.saveshealthdata.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test fun migrationPreservesExistingHistory() = runBlocking {
        val name = "migration-test.db"
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO exercises (id, name, equipment, movementPattern, loadMode, createdAt) VALUES ('exercise', 'Example', NULL, NULL, NULL, 1)")
            execSQL("INSERT INTO source_sessions (id, title, performedOn, startedAtEpochMs, timeZoneId, sourceType, hevyUrl, healthConnectId, syncStatus, lifecycleState, contentHash, lastCheckedAt, lastSuccessfulSyncAt) VALUES ('session', 'History', '2026-10-23', NULL, NULL, 'IMPORTED', NULL, NULL, 'SYNCED', 'ACTIVE', NULL, NULL, NULL)")
            execSQL("INSERT INTO exercise_performances (id, exerciseId, sourceSessionId, sourceOrdinal, originalName, setsJson, setsSchemaVersion) VALUES ('performance', 'exercise', 'session', 0, 'Example', '[]', 1)")
            close()
        }
        helper.runMigrationsAndValidate(name, 2, true, AppDatabase.MIGRATION_1_2).close()
        val db = Room.databaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_1_2).build()
        try {
            assertEquals("IMPORTED", db.trainingDao().session("session")?.sourceType?.name)
            assertNull(db.trainingDao().session("session")?.hevyWorkoutId)
            assertEquals("performance", db.trainingDao().performancesForSession("session").single().id)
        } finally { db.close() }
    }
}
