package com.example.saveshealthdata.features.workouts

import com.example.saveshealthdata.core.time.DateRange
import com.example.saveshealthdata.features.workouts.data.HealthConnectWorkoutRepository
import com.example.saveshealthdata.features.workouts.data.WorkoutJsonEncoder
import com.example.saveshealthdata.features.workouts.data.api.WorkoutApi
import com.example.saveshealthdata.features.workouts.data.api.WorkoutPage
import com.example.saveshealthdata.features.workouts.data.dto.ExerciseSegmentDto
import com.example.saveshealthdata.features.workouts.data.dto.WorkoutDto
import com.example.saveshealthdata.features.workouts.data.dto.WorkoutMetadataDto
import com.example.saveshealthdata.features.workouts.data.toSummary
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class WorkoutRepositoryTest {
    private val range = DateRange(LocalDate.parse("2026-10-23"), LocalDate.parse("2026-10-23"), ZoneId.of("Europe/Moscow"))
    private val encoder = WorkoutJsonEncoder(Clock.fixed(Instant.parse("2026-10-23T09:00:00Z"), ZoneOffset.UTC))

    @Test fun `reads all pages and sources deduplicates ids and enforces local day boundaries`() = runTest {
        val calls = mutableListOf<Pair<String, String?>>()
        val first = workout("first", range.start.toString())
        val last = workout("last", range.endExclusive.minusMillis(1).toString()).let {
            it.copy(metadata = it.metadata.copy(dataOriginPackageName = "com.sec.android.app.shealth"))
        }
        val api = object : WorkoutApi {
            override suspend fun readPage(range: DateRange, dataOriginPackage: String, pageToken: String?): WorkoutPage {
                calls += dataOriginPackage to pageToken
                return when (pageToken) {
                    null -> WorkoutPage(listOf(first, workout("before", range.start.minusMillis(1).toString())), "page2")
                    "page2" -> WorkoutPage(listOf(workout("no-url", range.start.plusSeconds(50).toString())), "page3")
                    else -> WorkoutPage(listOf(first, last, workout("outside", range.endExclusive.toString())), null)
                }
            }
            override suspend fun readByUid(uid: String): WorkoutDto? = null
        }
        val result = HealthConnectWorkoutRepository(api, encoder).list(range)
        assertEquals(listOf("com.hevy" to null, "com.hevy" to "page2", "com.hevy" to "page3"), calls)
        assertEquals(listOf("no-url", "first"), result.map { it.id })
        assertEquals(listOf("com.hevy", "com.hevy"), result.map { it.dataOrigin })
        assertNull(result.first().notes)
        assertNull(result.first().workoutUrl)
    }

    @Test fun `repeated page token fails instead of exporting partial success`() = runTest {
        val api = object : WorkoutApi {
            override suspend fun readPage(range: DateRange, dataOriginPackage: String, pageToken: String?) = WorkoutPage(emptyList(), "loop")
            override suspend fun readByUid(uid: String): WorkoutDto? = null
        }
        try {
            HealthConnectWorkoutRepository(api, encoder).export(range)
            fail("Expected an error")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message!!.contains("страницу"))
        }
    }

    @Test fun `later page error never becomes an empty successful result`() = runTest {
        val api = object : WorkoutApi {
            override suspend fun readPage(range: DateRange, dataOriginPackage: String, pageToken: String?): WorkoutPage =
                if (pageToken == null) WorkoutPage(listOf(workout()), "next")
                else throw SecurityException("Permission revoked")
            override suspend fun readByUid(uid: String): WorkoutDto? = null
        }
        try {
            HealthConnectWorkoutRepository(api, encoder).list(range)
            fail("Must propagate failure")
        } catch (_: SecurityException) { }
    }

    @Test fun `detail reads exact id and reports removed records`() = runTest {
        val calls = mutableListOf<String>()
        val api = object : WorkoutApi {
            override suspend fun readPage(range: DateRange, dataOriginPackage: String, pageToken: String?): WorkoutPage = error("Must read by ID")
            override suspend fun readByUid(uid: String): WorkoutDto? {
                calls += uid
                return if (uid == "known") workout(uid) else null
            }
        }
        val repository = HealthConnectWorkoutRepository(api, encoder)
        assertEquals("known", repository.get("known").summary.id)
        try {
            repository.get("removed")
            fail("Expected missing-record error")
        } catch (_: IllegalStateException) { }
        assertEquals(listOf("known", "removed"), calls)
    }

    @Test fun `detail rejects a record from another data origin`() = runTest {
        val api = object : WorkoutApi {
            override suspend fun readPage(range: DateRange, dataOriginPackage: String, pageToken: String?) = error("Must read by ID")
            override suspend fun readByUid(uid: String): WorkoutDto =
                workout(uid).copy(metadata = workout(uid).metadata.copy(dataOriginPackageName = "com.sec.android.app.shealth"))
        }
        try {
            HealthConnectWorkoutRepository(api, encoder).get("samsung-record")
            fail("Expected foreign record to be rejected")
        } catch (_: IllegalStateException) { }
    }

    @Test fun `summary preserves raw title notes id source and start time`() {
        val dto = workout().copy(title = "Hevy title", notes = "View workout: https://hevy.com/workout/id")
        val summary = dto.toSummary()
        assertEquals(dto.metadata.id, summary.id)
        assertEquals("com.hevy", summary.dataOrigin)
        assertEquals(dto.startTime, summary.startTime.toString())
        assertEquals(dto.title, summary.title)
        assertEquals(dto.notes, summary.notes)
        assertNull(summary.workoutUrl)
    }

    @Test fun `json preserves actual segments zero repetitions and nullable values`() {
        val dto = workout().copy(title = "Жим \"лёжа\"\nТест", segments = listOf(segment(0), segment(12)))
        val json = Json.parseToJsonElement(encoder.encode(listOf(dto), range)).jsonObject
        assertEquals(2, json.getValue("schemaVersion").jsonPrimitive.int)
        assertEquals("Health Connect", json.getValue("provider").jsonPrimitive.content)
        assertFalse(json.containsKey("limitations"))
        assertEquals("2026-10-23T09:00:00Z", json.getValue("exportedAt").jsonPrimitive.content)
        val exportedRange = json.getValue("range").jsonObject
        assertEquals("2026-10-22T21:00:00Z", exportedRange.getValue("startInclusive").jsonPrimitive.content)
        assertEquals("2026-10-23T21:00:00Z", exportedRange.getValue("endExclusive").jsonPrimitive.content)
        val record = json.getValue("records").jsonArray.single().jsonObject
        assertEquals(dto.title, record.getValue("title").jsonPrimitive.content)
        assertEquals(JsonNull, record.getValue("notes"))
        assertEquals(JsonNull, record.getValue("metadata").jsonObject.getValue("device"))
        val segments = record.getValue("segments").jsonArray
        assertEquals(2, segments.size)
        assertEquals(0, segments[0].jsonObject.getValue("repetitions").jsonPrimitive.int)
        assertEquals(12, segments[1].jsonObject.getValue("repetitions").jsonPrimitive.int)
        assertFalse(record.containsKey("inspection"))
    }

    @Test fun `empty segments are explicitly exported as an empty array`() {
        val json = Json.parseToJsonElement(encoder.encode(listOf(workout()))).jsonObject
        assertEquals(JsonNull, json.getValue("range"))
        val segments = json.getValue("records").jsonArray.single().jsonObject.getValue("segments").jsonArray
        assertTrue(segments.isEmpty())
    }

    private fun workout(id: String = "example", start: String = "2026-10-23T10:00:00Z") = WorkoutDto(
        metadata = WorkoutMetadataDto(id, "com.hevy", start, null, 0L, 0, null),
        startTime = start,
        endTime = Instant.parse(start).plusSeconds(60).toString(),
        startZoneOffset = "+03:00",
        endZoneOffset = "+03:00",
        exerciseType = 70,
        title = null,
        notes = null,
        segments = emptyList(),
        laps = emptyList(),
        plannedExerciseSessionId = null,
    )

    private fun segment(reps: Int) = ExerciseSegmentDto(
        "2026-10-23T10:00:00Z", "2026-10-23T10:00:30Z", 5, reps,
    )
}
