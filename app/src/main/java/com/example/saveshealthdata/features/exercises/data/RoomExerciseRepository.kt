package com.example.saveshealthdata.features.exercises.data

import com.example.saveshealthdata.core.database.dao.ExercisePerformanceRow
import com.example.saveshealthdata.core.database.dao.TrainingDao
import com.example.saveshealthdata.core.database.entity.ExerciseEntity
import com.example.saveshealthdata.core.database.entity.SourceType
import com.example.saveshealthdata.features.exercises.domain.model.Exercise
import com.example.saveshealthdata.features.exercises.domain.model.ExercisePerformance
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSet
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSetType
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSource
import com.example.saveshealthdata.features.exercises.domain.repository.ExerciseRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class RoomExerciseRepository(
    private val dao: TrainingDao,
) : ExerciseRepository {
    private val json = Json { ignoreUnknownKeys = true }

    override fun observeExercises(): Flow<List<Exercise>> = combine(
        dao.observeExercises(),
        dao.observeActivePerformanceRows(),
    ) { exercises, rows ->
        val rowsByExercise = rows.groupBy { it.exerciseId }
        exercises.map { exercise ->
            exercise.toDomain(rowsByExercise[exercise.id].orEmpty())
        }
    }

    override fun observeExercise(exerciseId: String): Flow<Exercise?> = combine(
        dao.observeExercises(),
        dao.observeActivePerformanceRows(exerciseId),
    ) { exercises, rows ->
        exercises.firstOrNull { it.id == exerciseId }?.toDomain(rows)
    }

    private fun ExerciseEntity.toDomain(
        rows: List<ExercisePerformanceRow>,
    ) = Exercise(
        id = id,
        name = name,
        equipment = equipment,
        movementPattern = movementPattern,
        loadMode = loadMode,
        performances = rows.map(::performance),
    )

    private fun performance(row: ExercisePerformanceRow): ExercisePerformance {
        require(row.setsSchemaVersion == SETS_SCHEMA_VERSION)
        val sets = json.decodeFromString<List<StoredSet>>(row.setsJson)
        return ExercisePerformance(
            id = row.performanceId,
            sourceSessionId = row.sourceSessionId,
            sourceOrdinal = row.sourceOrdinal,
            originalName = row.originalName,
            performedOn = LocalDate.parse(row.performedOn),
            startedAtEpochMs = row.startedAtEpochMs,
            sourceType = when (row.sourceType) {
                SourceType.HEVY -> PerformanceSource.HEVY
                SourceType.IMPORTED -> PerformanceSource.IMPORTED
            },
            hevyUrl = row.hevyUrl,
            sets = sets.map { set ->
                PerformanceSet(
                    order = set.order,
                    type = set.type.toDomain(),
                    weightGrams = set.weightGrams,
                    reps = set.reps,
                    seconds = set.seconds,
                    distance = set.distanceMeters ?: set.rawDistance,
                )
            },
        )
    }

    private fun String.toDomain(): PerformanceSetType = when (this) {
        "WARMUP" -> PerformanceSetType.WARMUP
        "WORKING" -> PerformanceSetType.WORKING
        "FAILURE" -> PerformanceSetType.FAILURE
        else -> PerformanceSetType.UNKNOWN
    }

    private companion object {
        const val SETS_SCHEMA_VERSION = 1
    }
}

@Serializable
private data class StoredSet(
    val order: Int,
    val type: String,
    val weightGrams: Long? = null,
    val reps: Int? = null,
    val seconds: Long? = null,
    val distanceMeters: String? = null,
    val rawDistance: String? = null,
)
