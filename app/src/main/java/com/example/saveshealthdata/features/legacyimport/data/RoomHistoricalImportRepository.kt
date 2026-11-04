package com.example.saveshealthdata.features.legacyimport.data

import com.example.saveshealthdata.core.database.dao.TrainingDao
import com.example.saveshealthdata.core.database.entity.*
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalImportRepository
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalPreview
import java.time.Clock
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RoomHistoricalImportRepository(private val dao: TrainingDao, private val clock: Clock) : HistoricalImportRepository {
    override suspend fun isImported(): Boolean = dao.importMarker(IMPORT_KEY) != null

    override suspend fun import(preview: HistoricalPreview) {
        require(preview.sessions.isNotEmpty() && preview.rowCount > 0)
        val now = clock.millis()
        // Matching is limited to exact names within this single file. Existing catalog entries
        // are not merged merely because their display names happen to match.
        val exercises = linkedMapOf<String, ExerciseEntity>()
        val sessions = mutableListOf<SourceSessionEntity>()
        val performances = mutableListOf<ExercisePerformanceEntity>()
        preview.sessions.forEach { workout ->
            val sessionId = UUID.randomUUID().toString()
            sessions += SourceSessionEntity(sessionId, workout.title, workout.startedAt.toLocalDate().toString(), null, null,
                SourceType.IMPORTED, null, null, SyncStatus.SYNCED, LifecycleState.ACTIVE, null, null, null)
            workout.exercises.forEachIndexed { ordinal, exercise ->
                val definition = exercises.getOrPut(exercise.name) { ExerciseEntity(UUID.randomUUID().toString(), exercise.name, createdAt = now) }
                val sets = exercise.sets.map { ImportedSet(it.order, "UNKNOWN", it.weightGrams, it.reps, it.distance, it.seconds) }
                performances += ExercisePerformanceEntity(UUID.randomUUID().toString(), definition.id, sessionId, ordinal,
                    exercise.name, Json.encodeToString(sets), 1)
            }
        }
        dao.importHistory(ImportMarkerEntity(IMPORT_KEY, now), exercises.values.toList(), sessions, performances)
    }

    private companion object { const val IMPORT_KEY = "historical-file-v1" }
}

@Serializable
private data class ImportedSet(
    val order: Int,
    val type: String,
    val weightGrams: Long?,
    val reps: Int?,
    val rawDistance: String?,
    val seconds: Long?,
)
