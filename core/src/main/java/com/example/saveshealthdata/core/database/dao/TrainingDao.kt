package com.example.saveshealthdata.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.saveshealthdata.core.database.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
abstract class TrainingDao {
    @Query("SELECT * FROM exercises ORDER BY name")
    abstract fun observeExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE id = :exerciseId")
    abstract fun observeExercise(exerciseId: String): Flow<ExerciseEntity?>

    @Query(
        """SELECT ep.id AS performanceId,
            ep.exerciseId AS exerciseId,
            ep.sourceSessionId AS sourceSessionId,
            ep.sourceOrdinal AS sourceOrdinal,
            ep.originalName AS originalName,
            ep.setsJson AS setsJson,
            ep.setsSchemaVersion AS setsSchemaVersion,
            ss.performedOn AS performedOn,
            ss.startedAtEpochMs AS startedAtEpochMs,
            ss.sourceType AS sourceType,
            ss.hevyUrl AS hevyUrl
            FROM exercise_performances ep
            INNER JOIN source_sessions ss ON ss.id = ep.sourceSessionId
            WHERE ss.lifecycleState = 'ACTIVE'
            ORDER BY ss.performedOn DESC,
                COALESCE(ss.startedAtEpochMs, 0) DESC,
                ep.sourceOrdinal DESC
        """,
    )
    abstract fun observeActivePerformanceRows(): Flow<List<ExercisePerformanceRow>>

    @Query(
        """SELECT ep.id AS performanceId,
            ep.exerciseId AS exerciseId,
            ep.sourceSessionId AS sourceSessionId,
            ep.sourceOrdinal AS sourceOrdinal,
            ep.originalName AS originalName,
            ep.setsJson AS setsJson,
            ep.setsSchemaVersion AS setsSchemaVersion,
            ss.performedOn AS performedOn,
            ss.startedAtEpochMs AS startedAtEpochMs,
            ss.sourceType AS sourceType,
            ss.hevyUrl AS hevyUrl
            FROM exercise_performances ep
            INNER JOIN source_sessions ss ON ss.id = ep.sourceSessionId
            WHERE ep.exerciseId = :exerciseId
                AND ss.lifecycleState = 'ACTIVE'
            ORDER BY ss.performedOn DESC,
                COALESCE(ss.startedAtEpochMs, 0) DESC,
                ep.sourceOrdinal DESC
        """,
    )
    abstract fun observeActivePerformanceRows(
        exerciseId: String,
    ): Flow<List<ExercisePerformanceRow>>

    @Query("SELECT * FROM source_sessions ORDER BY performedOn DESC")
    abstract fun observeSessions(): Flow<List<SourceSessionEntity>>

    @Query(
        """SELECT * FROM exercise_performances
            WHERE exerciseId = :exerciseId
            ORDER BY sourceSessionId, sourceOrdinal
        """,
    )
    abstract fun observePerformances(exerciseId: String): Flow<List<ExercisePerformanceEntity>>

    @Query("SELECT * FROM source_sessions WHERE id = :id")
    abstract suspend fun session(id: String): SourceSessionEntity?

    @Query("SELECT * FROM source_sessions WHERE hevyUrl = :url")
    abstract suspend fun sessionByUrl(url: String): SourceSessionEntity?

    @Query("SELECT * FROM source_sessions WHERE hevyWorkoutId = :id")
    abstract suspend fun sessionByHevyId(id: String): SourceSessionEntity?

    @Query("SELECT * FROM source_sessions WHERE healthConnectId = :id")
    abstract suspend fun sessionByHealthConnectId(id: String): SourceSessionEntity?

    @Query("SELECT * FROM exercises WHERE hevyTemplateId = :id")
    abstract suspend fun exerciseByHevyTemplateId(id: String): ExerciseEntity?

    @Query("SELECT * FROM exercise_performances WHERE sourceSessionId = :id ORDER BY sourceOrdinal")
    abstract suspend fun performancesForSession(id: String): List<ExercisePerformanceEntity>

    @Query("SELECT valueEpochMs FROM sync_metadata WHERE `key` = :key")
    abstract suspend fun syncMetadata(key: String): Long?

    @Upsert
    abstract suspend fun upsertSyncMetadata(metadata: SyncMetadataEntity)

    @Query(
        """UPDATE source_sessions
            SET healthConnectId = :healthConnectId
            WHERE id = :sessionId AND healthConnectId IS NULL
        """,
    )
    abstract suspend fun linkHealthConnectIdIfMissing(
        sessionId: String,
        healthConnectId: String,
    ): Int

    @Query("SELECT * FROM import_markers WHERE `key` = :key")
    abstract suspend fun importMarker(key: String): ImportMarkerEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insertExercises(exercises: List<ExerciseEntity>)

    @Upsert
    protected abstract suspend fun upsertSession(session: SourceSessionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insertSessions(sessions: List<SourceSessionEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insertPerformances(performances: List<ExercisePerformanceEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insertMarker(marker: ImportMarkerEntity)

    @Query("DELETE FROM exercise_performances WHERE sourceSessionId = :sessionId")
    protected abstract suspend fun deletePerformances(sessionId: String)

    @Query("UPDATE source_sessions SET lifecycleState = :state WHERE id = :id")
    protected abstract suspend fun setLifecycle(id: String, state: LifecycleState)

    @Transaction
    open suspend fun saveSnapshot(
        session: SourceSessionEntity,
        newExercises: List<ExerciseEntity>,
        performances: List<ExercisePerformanceEntity>,
    ) {
        require(
            session.sourceType == SourceType.HEVY &&
                session.lifecycleState == LifecycleState.ACTIVE &&
                !session.hevyUrl.isNullOrBlank() &&
                !session.contentHash.isNullOrBlank(),
        )
        require(performances.isNotEmpty() && performances.all { it.sourceSessionId == session.id })
        val previous = session(session.id)
        require(
            previous == null ||
                previous.sourceType == SourceType.HEVY &&
                previous.lifecycleState == LifecycleState.ACTIVE &&
                previous.hevyUrl == session.hevyUrl,
        )
        if (previous?.contentHash == session.contentHash) {
            upsertSession(
                previous.copy(
                    lastCheckedAt = session.lastCheckedAt,
                    hevyWorkoutId = previous.hevyWorkoutId ?: session.hevyWorkoutId,
                ),
            )
            return
        }
        insertExercises(newExercises)
        upsertSession(session)
        deletePerformances(session.id)
        insertPerformances(performances)
    }

    @Transaction
    open suspend fun deleteLocalSession(id: String) {
        val existing = requireNotNull(session(id))
        require(existing.sourceType == SourceType.HEVY)
        deletePerformances(id)
        setLifecycle(id, LifecycleState.DELETED)
    }

    @Transaction
    open suspend fun importHistory(
        marker: ImportMarkerEntity,
        exercises: List<ExerciseEntity>,
        sessions: List<SourceSessionEntity>,
        performances: List<ExercisePerformanceEntity>,
    ) {
        require(importMarker(marker.key) == null)
        require(
            sessions.isNotEmpty() && sessions.all {
                it.sourceType == SourceType.IMPORTED && it.hevyUrl == null
            },
        )
        val sessionIds = sessions.map { it.id }.toSet()
        require(performances.isNotEmpty() && performances.all { it.sourceSessionId in sessionIds })
        insertExercises(exercises)
        insertSessions(sessions)
        insertPerformances(performances)
        insertMarker(marker)
    }
}

data class ExercisePerformanceRow(
    val performanceId: String,
    val exerciseId: String,
    val sourceSessionId: String,
    val sourceOrdinal: Int,
    val originalName: String,
    val setsJson: String,
    val setsSchemaVersion: Int,
    val performedOn: String,
    val startedAtEpochMs: Long?,
    val sourceType: SourceType,
    val hevyUrl: String?,
)
