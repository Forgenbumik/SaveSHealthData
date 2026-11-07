package com.example.saveshealthdata.features.history.domain

import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSource
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class HistoryExercise(
    val performanceId: String,
    val exerciseId: String,
    val name: String,
)

data class HistorySession(
    val id: String,
    val title: String?,
    val performedOn: LocalDate,
    val startedAtEpochMs: Long?,
    val sourceType: PerformanceSource,
    val exercises: List<HistoryExercise>,
)

data class HistoryDay(
    val date: LocalDate,
    val sessions: List<HistorySession>,
)

interface HistoryRepository {
    fun observeSessions(): Flow<List<HistorySession>>
}

class ObserveHistory(
    private val repository: HistoryRepository,
) {
    operator fun invoke(): Flow<List<HistoryDay>> =
        repository.observeSessions().map { sessions ->
            sessions.groupBy { it.performedOn }
                .map { (date, dateSessions) ->
                    HistoryDay(
                        date = date,
                        sessions = dateSessions.sortedWith(
                            compareByDescending<HistorySession> {
                                it.startedAtEpochMs ?: Long.MIN_VALUE
                            }.thenBy { it.id },
                        ),
                    )
                }
                .sortedByDescending { it.date }
        }
}
