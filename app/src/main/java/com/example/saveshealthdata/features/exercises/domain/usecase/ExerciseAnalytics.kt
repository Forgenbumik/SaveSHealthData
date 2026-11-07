package com.example.saveshealthdata.features.exercises.domain.usecase

import com.example.saveshealthdata.features.exercises.domain.model.Exercise
import com.example.saveshealthdata.features.exercises.domain.model.ExercisePerformance
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSet
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSetType
import com.example.saveshealthdata.features.exercises.domain.repository.ExerciseRepository
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class ExerciseSummary(
    val id: String,
    val name: String,
    val lastPerformedOn: LocalDate,
    val performanceCount: Int,
    val latestResult: ExerciseResult,
)

data class ExerciseResult(
    val maxWeightGrams: Long?,
    val repsAtMaxWeight: Int?,
    val totalReps: Int?,
    val setCount: Int,
)

enum class ExerciseMetric {
    MAX_WEIGHT,
    VOLUME,
    REPS,
    SETS,
}

enum class ExercisePeriod {
    THIRTY_DAYS,
    NINETY_DAYS,
    ONE_YEAR,
    ALL,
}

data class ExerciseMetricPoint(
    val performanceId: String,
    val performedOn: LocalDate,
    val startedAtEpochMs: Long?,
    val value: Double,
)

data class ExerciseAnalytics(
    val exercise: Exercise,
    val metric: ExerciseMetric,
    val period: ExercisePeriod,
    val points: List<ExerciseMetricPoint>,
)

class ObserveExerciseSummaries(
    private val repository: ExerciseRepository,
) {
    operator fun invoke(): Flow<List<ExerciseSummary>> =
        repository.observeExercises().map { exercises ->
            exercises.mapNotNull(::summary).sortedBy { it.name.lowercase() }
        }

    private fun summary(exercise: Exercise): ExerciseSummary? {
        val latest = exercise.performances.maxWithOrNull(performanceComparator)
            ?: return null
        return ExerciseSummary(
            id = exercise.id,
            name = exercise.name,
            lastPerformedOn = latest.performedOn,
            performanceCount = exercise.performances.size,
            latestResult = latest.result(),
        )
    }
}

class ObserveExercise(
    private val repository: ExerciseRepository,
) {
    operator fun invoke(exerciseId: String): Flow<Exercise?> =
        repository.observeExercise(exerciseId)
}

class BuildExerciseAnalytics(
    private val clock: Clock,
) {
    operator fun invoke(
        exercise: Exercise,
        metric: ExerciseMetric,
        period: ExercisePeriod,
    ): ExerciseAnalytics {
        val firstDate = period.firstDate(LocalDate.now(clock))
        val points = exercise.performances
            .asSequence()
            .filter { firstDate == null || !it.performedOn.isBefore(firstDate) }
            .mapNotNull { performance -> performance.metricPoint(metric) }
            .sortedWith(
                compareBy<ExerciseMetricPoint> { it.performedOn }
                    .thenBy { it.startedAtEpochMs ?: Long.MIN_VALUE },
            )
            .toList()
        return ExerciseAnalytics(exercise, metric, period, points)
    }
}

private val performanceComparator =
    compareBy<ExercisePerformance> { it.performedOn }
        .thenBy { it.startedAtEpochMs ?: Long.MIN_VALUE }
        .thenBy { it.sourceOrdinal }

private fun ExercisePerformance.result(): ExerciseResult {
    val sets = analyticalSets()
    val maxSet = sets.filter { it.weightGrams != null }
        .maxByOrNull { it.weightGrams ?: Long.MIN_VALUE }
    val reps = sets.mapNotNull { it.reps }
    return ExerciseResult(
        maxWeightGrams = maxSet?.weightGrams,
        repsAtMaxWeight = maxSet?.reps,
        totalReps = reps.takeIf { it.isNotEmpty() }?.sum(),
        setCount = sets.size,
    )
}

private fun ExercisePerformance.metricPoint(
    metric: ExerciseMetric,
): ExerciseMetricPoint? {
    val sets = analyticalSets()
    val value = when (metric) {
        ExerciseMetric.MAX_WEIGHT -> sets.mapNotNull { it.weightGrams }
            .maxOrNull()
            ?.div(1_000.0)
        ExerciseMetric.VOLUME -> sets.filter { it.weightGrams != null && it.reps != null }
            .takeIf { it.isNotEmpty() }
            ?.sumOf { set ->
                requireNotNull(set.weightGrams) * requireNotNull(set.reps) / 1_000.0
            }
        ExerciseMetric.REPS -> sets.mapNotNull { it.reps }
            .takeIf { it.isNotEmpty() }
            ?.sum()
            ?.toDouble()
        ExerciseMetric.SETS -> sets.size.toDouble()
    } ?: return null
    return ExerciseMetricPoint(id, performedOn, startedAtEpochMs, value)
}

private fun ExercisePerformance.analyticalSets(): List<PerformanceSet> =
    sets.filter { it.type != PerformanceSetType.WARMUP }

private fun ExercisePeriod.firstDate(today: LocalDate): LocalDate? = when (this) {
    ExercisePeriod.THIRTY_DAYS -> today.minusDays(29)
    ExercisePeriod.NINETY_DAYS -> today.minusDays(89)
    ExercisePeriod.ONE_YEAR -> today.minusYears(1).plusDays(1)
    ExercisePeriod.ALL -> null
}
