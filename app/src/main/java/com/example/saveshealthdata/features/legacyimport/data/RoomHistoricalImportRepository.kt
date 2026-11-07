package com.example.saveshealthdata.features.legacyimport.data

import com.example.saveshealthdata.core.database.dao.TrainingDao
import com.example.saveshealthdata.core.database.entity.ExerciseEntity
import com.example.saveshealthdata.core.database.entity.ExercisePerformanceEntity
import com.example.saveshealthdata.core.database.entity.ImportMarkerEntity
import com.example.saveshealthdata.core.database.entity.LifecycleState
import com.example.saveshealthdata.core.database.entity.SourceSessionEntity
import com.example.saveshealthdata.core.database.entity.SourceType
import com.example.saveshealthdata.core.database.entity.SyncStatus
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalImportRepository
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalPreview
import java.time.Clock
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RoomHistoricalImportRepository(
    private val dao: TrainingDao,
    private val clock: Clock,
) : HistoricalImportRepository {
    override suspend fun isImported(): Boolean =
        dao.importMarker(IMPORT_KEY) != null

    override suspend fun import(preview: HistoricalPreview) {
        val now = clock.millis()
        val exercises = linkedMapOf<String, ExerciseEntity>()
        val sessions = mutableListOf<SourceSessionEntity>()
        val performances = mutableListOf<ExercisePerformanceEntity>()

        preview.sessions.forEach { workout ->
            val sessionId = UUID.randomUUID().toString()
            sessions += SourceSessionEntity(
                id = sessionId,
                title = workout.title,
                performedOn = workout.startedAt.toLocalDate().toString(),
                startedAtEpochMs = null,
                timeZoneId = null,
                sourceType = SourceType.IMPORTED,
                hevyUrl = null,
                healthConnectId = null,
                syncStatus = SyncStatus.SYNCED,
                lifecycleState = LifecycleState.ACTIVE,
                contentHash = null,
                lastCheckedAt = null,
                lastSuccessfulSyncAt = null,
            )
            workout.exercises.forEachIndexed { ordinal, exercise ->
                val definition = exercises.getOrPut(exercise.name) {
                    ExerciseEntity(
                        id = UUID.randomUUID().toString(),
                        name = exercise.name,
                        createdAt = now,
                    )
                }
                val sets = exercise.sets.map { set ->
                    ImportedSet(
                        order = set.order,
                        type = "UNKNOWN",
                        weightGrams = set.weightGrams,
                        reps = set.reps,
                        rawDistance = set.distance,
                        seconds = set.seconds,
                    )
                }
                performances += ExercisePerformanceEntity(
                    id = UUID.randomUUID().toString(),
                    exerciseId = definition.id,
                    sourceSessionId = sessionId,
                    sourceOrdinal = ordinal,
                    originalName = exercise.name,
                    setsJson = Json.encodeToString(sets),
                    setsSchemaVersion = SETS_SCHEMA_VERSION,
                )
            }
        }
        dao.importHistory(
            marker = ImportMarkerEntity(IMPORT_KEY, now),
            exercises = exercises.values.toList(),
            sessions = sessions,
            performances = performances,
        )
    }

    private companion object {
        const val IMPORT_KEY = "historical-file-v1"
        const val SETS_SCHEMA_VERSION = 1
    }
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
