package com.example.saveshealthdata.features.workouts.data

import com.example.saveshealthdata.core.time.DateRange
import com.example.saveshealthdata.features.workouts.data.dto.WorkoutDto
import com.example.saveshealthdata.features.workouts.data.dto.WorkoutExportDto
import com.example.saveshealthdata.features.workouts.data.dto.WorkoutExportRangeDto
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Clock

class WorkoutJsonEncoder(private val clock: Clock = Clock.systemUTC()) {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    fun encode(workouts: List<WorkoutDto>, range: DateRange? = null): String = json.encodeToString(
        WorkoutExportDto(
            exportedAt = clock.instant().toString(),
            range = range?.let {
                WorkoutExportRangeDto(
                    firstDate = it.first.toString(),
                    lastDateInclusive = it.last.toString(),
                    zoneId = it.zone.id,
                    startInclusive = it.start.toString(),
                    endExclusive = it.endExclusive.toString(),
                )
            },
            records = workouts,
        ),
    )
}
