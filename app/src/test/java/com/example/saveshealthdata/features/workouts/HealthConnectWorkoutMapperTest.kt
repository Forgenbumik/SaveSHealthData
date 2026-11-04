package com.example.saveshealthdata.features.workouts

import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import com.example.saveshealthdata.features.workouts.data.api.toDto
import com.example.saveshealthdata.features.workouts.data.toDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class HealthConnectWorkoutMapperTest {
    private val start = Instant.parse("2026-10-23T10:00:00Z")

    @Test fun `segments are preserved without filtering rest or zero repetitions`() {
        val segments = listOf(
            ExerciseSegment(start, start.plusSeconds(30), ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS, 12),
            ExerciseSegment(start.plusSeconds(30), start.plusSeconds(60), ExerciseSegment.EXERCISE_SEGMENT_TYPE_REST, 0),
            ExerciseSegment(start.plusSeconds(60), start.plusSeconds(90), ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS, 8),
        )
        val dto = record(segments).toDto()
        assertEquals(3, dto.segments.size)
        assertEquals(listOf(12, 0, 8), dto.segments.map { it.repetitions })
        assertEquals(ExerciseSegment.EXERCISE_SEGMENT_TYPE_REST, dto.segments[1].segmentType)
        assertEquals("Strength workout", dto.title)
        assertEquals(dto.title, dto.toDomain().summary.title)
        assertEquals(segments.map { it.startTime }, dto.toDomain().segments.map { it.start })
    }

    @Test fun `metadata title notes and start time are mapped without replacing nullable values`() {
        val record = ExerciseSessionRecord(
            startTime = start,
            endTime = start.plusSeconds(120),
            startZoneOffset = ZoneOffset.ofHours(3),
            endZoneOffset = ZoneOffset.ofHours(3),
            exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            title = null,
            notes = "View workout: https://hevy.com/workout/123",
            metadata = Metadata.manualEntry(),
        )
        val dto = record.toDto()
        assertNull(dto.title)
        assertEquals(record.notes, dto.notes)
        assertEquals(record.startTime.toString(), dto.startTime)
        assertEquals(record.metadata.id, dto.metadata.id)
        assertEquals(record.metadata.dataOrigin.packageName, dto.metadata.dataOriginPackageName)
        assertEquals(dto.metadata.id, dto.toDomain().summary.id)
        assertEquals(dto.metadata.dataOriginPackageName, dto.toDomain().summary.dataOrigin)
        assertEquals(record.startTime, dto.toDomain().summary.startTime)
    }

    @Test fun `empty segments and nullable fields remain empty and null`() {
        val record = record(emptyList(), title = null, notes = null)
        val dto = record.toDto()
        assertTrue(dto.segments.isEmpty())
        assertEquals("2026-10-23T10:00:00Z", dto.startTime)
        assertEquals("+03:00", dto.startZoneOffset)
        assertNull(dto.title)
        assertNull(dto.notes)
        assertNull(dto.metadata.device)
    }

    private fun record(
        segments: List<ExerciseSegment>,
        title: String? = "Strength workout",
        notes: String? = null,
    ) = ExerciseSessionRecord(
        startTime = start,
        endTime = start.plusSeconds(120),
        startZoneOffset = ZoneOffset.ofHours(3),
        endZoneOffset = ZoneOffset.ofHours(3),
        exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
        title = title,
        notes = notes,
        metadata = Metadata.manualEntry(),
        segments = segments,
    )
}
