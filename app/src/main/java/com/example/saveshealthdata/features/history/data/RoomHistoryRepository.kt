package com.example.saveshealthdata.features.history.data

import com.example.saveshealthdata.core.database.dao.ExercisePerformanceRow
import com.example.saveshealthdata.core.database.dao.TrainingDao
import com.example.saveshealthdata.core.database.entity.LifecycleState
import com.example.saveshealthdata.core.database.entity.SourceSessionEntity
import com.example.saveshealthdata.core.database.entity.SourceType
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSource
import com.example.saveshealthdata.features.history.domain.HistoryExercise
import com.example.saveshealthdata.features.history.domain.HistoryRepository
import com.example.saveshealthdata.features.history.domain.HistorySession
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class RoomHistoryRepository(
    private val dao: TrainingDao,
) : HistoryRepository {
    override fun observeSessions(): Flow<List<HistorySession>> = combine(
        dao.observeSessions(),
        dao.observeActivePerformanceRows(),
    ) { sessions, performances ->
        val rowsBySession = performances.groupBy { it.sourceSessionId }
        sessions.asSequence()
            .filter { it.lifecycleState == LifecycleState.ACTIVE }
            .mapNotNull { session ->
                session.toDomain(rowsBySession[session.id].orEmpty())
            }
            .toList()
    }

    private fun SourceSessionEntity.toDomain(
        rows: List<ExercisePerformanceRow>,
    ): HistorySession? {
        if (rows.isEmpty()) return null
        return HistorySession(
            id = id,
            title = title,
            performedOn = LocalDate.parse(performedOn),
            startedAtEpochMs = startedAtEpochMs,
            sourceType = when (sourceType) {
                SourceType.HEVY -> PerformanceSource.HEVY
                SourceType.IMPORTED -> PerformanceSource.IMPORTED
            },
            exercises = rows.sortedBy { it.sourceOrdinal }.map { row ->
                row.toHistoryExercise()
            },
        )
    }

    private fun ExercisePerformanceRow.toHistoryExercise() = HistoryExercise(
        performanceId = performanceId,
        exerciseId = exerciseId,
        name = originalName,
    )
}
