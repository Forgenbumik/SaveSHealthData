package com.example.saveshealthdata.features.sync.domain

import com.example.saveshealthdata.core.time.DateRange
import com.example.saveshealthdata.features.workouts.domain.usecase.ListHevyWorkouts
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

data class HealthConnectSyncSummary(
    val scanned: Int,
    val linksFound: Int,
    val added: Int,
    val skipped: Int,
    val failed: Int,
    val period: DateRange,
    val completedAtEpochMs: Long?,
)

class SyncNewHevyWorkouts(
    private val listHevyWorkouts: ListHevyWorkouts,
    private val syncHevyWorkout: SyncHevyWorkout,
    private val repository: HevySyncRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(): HealthConnectSyncSummary {
        val today = LocalDate.now(clock)
        val period = DateRange(
            first = today.minusDays(29),
            last = today,
            zone = clock.zone,
        )
        val workouts = listHevyWorkouts(period)
        var linksFound = 0
        var added = 0
        var failed = 0

        workouts.forEach { workout ->
            val url = workout.workoutUrl ?: return@forEach
            linksFound++
            try {
                when (
                    syncHevyWorkout(
                        url = url,
                        healthConnectId = workout.id,
                    )
                ) {
                    HevySaveResult.ADDED -> added++
                    else -> Unit
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed++
            }
        }

        val completedAt = if (failed == 0) clock.millis() else null
        completedAt?.let { repository.markHealthConnectSyncSuccessful(it) }
        return HealthConnectSyncSummary(
            scanned = workouts.size,
            linksFound = linksFound,
            added = added,
            skipped = workouts.size - added - failed,
            failed = failed,
            period = period,
            completedAtEpochMs = completedAt,
        )
    }
}
