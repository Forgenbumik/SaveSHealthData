package com.example.saveshealthdata.features.workouts.data

import com.example.saveshealthdata.core.time.DateRange
import com.example.saveshealthdata.features.workouts.data.api.WorkoutApi
import com.example.saveshealthdata.features.workouts.data.dto.WorkoutDto
import com.example.saveshealthdata.features.workouts.domain.model.WorkoutExport
import com.example.saveshealthdata.features.workouts.domain.repository.WorkoutRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

class HealthConnectWorkoutRepository(
    private val api: WorkoutApi,
    private val encoder: WorkoutJsonEncoder,
) : WorkoutRepository {
    override suspend fun list(range: DateRange) = readAll(range).map { it.toSummary() }

    override suspend fun get(uid: String) = requireWorkout(uid).toDomain()

    override suspend fun export(range: DateRange): WorkoutExport {
        val workouts = readAll(range)
        return withContext(Dispatchers.Default) {
            WorkoutExport("health_connect_workouts_${range.first}_${range.last}.json", encoder.encode(workouts, range))
        }
    }

    override suspend fun export(uid: String): WorkoutExport {
        val workout = requireWorkout(uid)
        return withContext(Dispatchers.Default) {
            WorkoutExport("health_connect_workout_${workout.startTime.take(10)}.json", encoder.encode(listOf(workout)))
        }
    }

    private suspend fun requireWorkout(uid: String) = api.readByUid(uid)
        ?.takeIf { it.metadata.dataOriginPackageName == HEVY_PACKAGE_NAME }
        ?: error("Workout is unavailable from Hevy in Health Connect. Refresh the list.")

    private suspend fun readAll(range: DateRange): List<WorkoutDto> {
        val byId = linkedMapOf<String, WorkoutDto>()
        val seenTokens = mutableSetOf<String>()
        var token: String? = null
        do {
            val page = api.readPage(range, HEVY_PACKAGE_NAME, token)
            page.workouts.forEach { workout ->
                val start = Instant.parse(workout.startTime)
                if (workout.metadata.dataOriginPackageName == HEVY_PACKAGE_NAME && start >= range.start && start < range.endExclusive) byId[workout.metadata.id] = workout
            }
            token = page.nextPageToken?.takeIf { it.isNotEmpty() }
            check(token == null || seenTokens.add(token)) {
                "Health Connect повторил страницу ответа. Загрузка остановлена."
            }
        } while (token != null)
        return byId.values.sortedByDescending { Instant.parse(it.startTime) }
    }
}
