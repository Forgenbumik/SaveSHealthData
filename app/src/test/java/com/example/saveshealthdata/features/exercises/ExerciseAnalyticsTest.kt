package com.example.saveshealthdata.features.exercises

import com.example.saveshealthdata.features.exercises.domain.model.Exercise
import com.example.saveshealthdata.features.exercises.domain.model.ExercisePerformance
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSet
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSetType
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSource
import com.example.saveshealthdata.features.exercises.domain.repository.ExerciseRepository
import com.example.saveshealthdata.features.exercises.domain.usecase.BuildExerciseAnalytics
import com.example.saveshealthdata.features.exercises.domain.usecase.ExerciseMetric
import com.example.saveshealthdata.features.exercises.domain.usecase.ExercisePeriod
import com.example.saveshealthdata.features.exercises.domain.usecase.ObserveExerciseSummaries
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseAnalyticsTest {
    private val clock = Clock.fixed(
        Instant.parse("2026-11-07T12:00:00Z"),
        ZoneOffset.UTC,
    )
    private val analytics = BuildExerciseAnalytics(clock)

    @Test
    fun `max weight excludes warmup and includes unknown sets`() {
        val exercise = exercise(
            performance(
                id = "one",
                date = "2026-11-07",
                sets = listOf(
                    set(PerformanceSetType.WARMUP, 100_000, 2),
                    set(PerformanceSetType.WORKING, 80_000, 5),
                    set(PerformanceSetType.UNKNOWN, 90_000, 3),
                ),
            ),
        )

        val result = analytics(
            exercise,
            ExerciseMetric.MAX_WEIGHT,
            ExercisePeriod.ALL,
        )

        assertEquals(90.0, result.points.single().value, 0.0)
    }

    @Test
    fun `volume uses complete non-warmup sets only`() {
        val exercise = exercise(
            performance(
                id = "one",
                date = "2026-11-07",
                sets = listOf(
                    set(PerformanceSetType.WARMUP, 100_000, 10),
                    set(PerformanceSetType.WORKING, 80_000, 5),
                    set(PerformanceSetType.UNKNOWN, 50_000, 10),
                    set(PerformanceSetType.WORKING, null, 8),
                ),
            ),
        )

        val result = analytics(
            exercise,
            ExerciseMetric.VOLUME,
            ExercisePeriod.ALL,
        )

        assertEquals(900.0, result.points.single().value, 0.0)
    }

    @Test
    fun `keeps separate performances from the same date`() {
        val exercise = exercise(
            performance("later", "2026-11-07", 200),
            performance("earlier", "2026-11-07", 100),
        )

        val result = analytics(
            exercise,
            ExerciseMetric.SETS,
            ExercisePeriod.ALL,
        )

        assertEquals(listOf("earlier", "later"), result.points.map { it.performanceId })
    }

    @Test
    fun `thirty day period includes its first calendar day`() {
        val exercise = exercise(
            performance("outside", "2026-10-08"),
            performance("boundary", "2026-10-09"),
            performance("today", "2026-11-07"),
        )

        val result = analytics(
            exercise,
            ExerciseMetric.SETS,
            ExercisePeriod.THIRTY_DAYS,
        )

        assertEquals(
            listOf("boundary", "today"),
            result.points.map { it.performanceId },
        )
    }

    @Test
    fun `summary uses the latest performance and unknown result`() = runBlocking {
        val older = performance("older", "2026-11-06")
        val latest = performance(
            id = "latest",
            date = "2026-11-07",
            sets = listOf(set(PerformanceSetType.UNKNOWN, 32_500, 12)),
        )
        val repository = FakeExerciseRepository(exercise(older, latest))

        val summary = ObserveExerciseSummaries(repository)().first().single()

        assertEquals(LocalDate.parse("2026-11-07"), summary.lastPerformedOn)
        assertEquals(2, summary.performanceCount)
        assertEquals(32_500L, summary.latestResult.maxWeightGrams)
        assertEquals(12, summary.latestResult.repsAtMaxWeight)
    }

    private fun exercise(vararg performances: ExercisePerformance) = Exercise(
        id = "exercise",
        name = "Press",
        equipment = null,
        movementPattern = null,
        loadMode = null,
        performances = performances.toList(),
    )

    private fun performance(
        id: String,
        date: String,
        startedAt: Long? = null,
        sets: List<PerformanceSet> = listOf(
            set(PerformanceSetType.WORKING, 80_000, 5),
        ),
    ) = ExercisePerformance(
        id = id,
        sourceSessionId = "session-$id",
        sourceOrdinal = 0,
        originalName = "Press",
        performedOn = LocalDate.parse(date),
        startedAtEpochMs = startedAt,
        sourceType = PerformanceSource.HEVY,
        hevyUrl = null,
        sets = sets,
    )

    private fun set(
        type: PerformanceSetType,
        weightGrams: Long?,
        reps: Int?,
    ) = PerformanceSet(
        order = 0,
        type = type,
        weightGrams = weightGrams,
        reps = reps,
        seconds = null,
        distance = null,
    )

    private class FakeExerciseRepository(
        private val exercise: Exercise,
    ) : ExerciseRepository {
        override fun observeExercises(): Flow<List<Exercise>> =
            flowOf(listOf(exercise))

        override fun observeExercise(exerciseId: String): Flow<Exercise?> =
            flowOf(exercise.takeIf { it.id == exerciseId })
    }
}
