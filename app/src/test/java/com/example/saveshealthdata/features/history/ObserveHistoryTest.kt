package com.example.saveshealthdata.features.history

import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSource
import com.example.saveshealthdata.features.history.domain.HistoryExercise
import com.example.saveshealthdata.features.history.domain.HistoryRepository
import com.example.saveshealthdata.features.history.domain.HistorySession
import com.example.saveshealthdata.features.history.domain.ObserveHistory
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ObserveHistoryTest {
    @Test
    fun `groups by date without merging source sessions`() = runBlocking {
        val repository = FakeHistoryRepository(
            listOf(
                session("morning", "2026-11-07", 100),
                session("evening", "2026-11-07", 200),
                session("older", "2026-11-06", 300),
            ),
        )

        val days = ObserveHistory(repository)().first()

        assertEquals(
            listOf("2026-11-07", "2026-11-06"),
            days.map { it.date.toString() },
        )
        assertEquals(
            listOf("evening", "morning"),
            days.first().sessions.map { it.id },
        )
    }

    @Test
    fun `keeps repeated exercise performances in one session`() = runBlocking {
        val repeated = listOf(
            HistoryExercise("p1", "exercise", "Press"),
            HistoryExercise("p2", "exercise", "Press"),
        )
        val repository = FakeHistoryRepository(
            listOf(session("session", "2026-11-07", exercises = repeated)),
        )

        val exercises = ObserveHistory(repository)()
            .first()
            .single()
            .sessions
            .single()
            .exercises

        assertEquals(listOf("p1", "p2"), exercises.map { it.performanceId })
    }

    private fun session(
        id: String,
        date: String,
        startedAt: Long? = null,
        exercises: List<HistoryExercise> = listOf(
            HistoryExercise("performance-$id", "exercise-$id", "Press"),
        ),
    ) = HistorySession(
        id = id,
        title = id,
        performedOn = LocalDate.parse(date),
        startedAtEpochMs = startedAt,
        sourceType = PerformanceSource.HEVY,
        exercises = exercises,
    )

    private class FakeHistoryRepository(
        private val sessions: List<HistorySession>,
    ) : HistoryRepository {
        override fun observeSessions(): Flow<List<HistorySession>> =
            flowOf(sessions)
    }
}
