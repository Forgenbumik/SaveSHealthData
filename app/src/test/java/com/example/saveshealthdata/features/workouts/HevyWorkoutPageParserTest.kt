package com.example.saveshealthdata.features.workouts

import com.example.saveshealthdata.features.workouts.data.hevy.EmbeddedJson
import com.example.saveshealthdata.features.workouts.data.hevy.HevyPageInspection
import com.example.saveshealthdata.features.workouts.data.hevy.HevyWorkoutPageParser
import com.example.saveshealthdata.features.workouts.domain.model.HevySetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class HevyWorkoutPageParserTest {
    private val parser = HevyWorkoutPageParser()

    @Test fun `rejects a workout when an exercise or set is not recognized`() {
        fun parseJson(json: String) = parser.parse(HevyPageInspection("https://hevy.com/workout/id", 200, "text/html", null,
            emptyList(), listOf(EmbeddedJson("state", emptyList(), json)), emptyList(), emptyList(), ""))
        assertNull(parseJson("""{"date":"2026-10-23","exercises":[{"name":"Press","sets":[{"reps":5}]},{"sets":[{"reps":4}]}]}"""))
        assertNull(parseJson("""{"date":"2026-10-23","exercises":[{"name":"Press","sets":[{"reps":5},null]}]}"""))
        assertNull(parseJson("""{"date":"2026-10-23","exercises":[{"name":"Press","sets":[{"seconds":30}]}]}"""))
    }

    @Test fun `keeps the source local date across UTC midnight`() {
        val json = """{"date":"2026-10-23T00:30:00+03:00","exercises":[{"name":"Press","sets":[{"reps":5}]}]}"""
        val inspection = HevyPageInspection("https://hevy.com/workout/id", 200, "text/html", null,
            emptyList(), listOf(EmbeddedJson("state", emptyList(), json)), emptyList(), emptyList(), "")
        assertEquals(LocalDate.parse("2026-10-23"), parser.parse(inspection)?.workout?.date?.localDate)
    }

    @Test fun `parses public web response identifiers and duration or distance sets`() {
        val json = """{"id":"uuid-example","short_id":"short123","start_time":1791539469,"weight_unit":"lbs","exercises":[{"title":"Timed movement","sets":[{"indicator":"normal","duration_seconds":30,"distance_meters":120}]},{"title":"Press","sets":[{"indicator":"warmup","weight_kg":32.5,"reps":12}]}]}"""
        val inspection = HevyPageInspection("https://hevy.com/workout/short123", 200, "application/json", null,
            emptyList(), listOf(EmbeddedJson("response", emptyList(), json)), emptyList(), emptyList(), "")
        val workout = parser.parse(inspection)!!.workout
        assertEquals("uuid-example", workout.canonicalId)
        assertEquals("short123", workout.shortId)
        assertEquals(30L, workout.exercises.first().sets.single().durationSeconds)
        assertEquals("120", workout.exercises.first().sets.single().distanceMeters)
        assertEquals("kg", workout.exercises.last().sets.single().weight?.rawUnit)
    }

    @Test fun `extracts exercise order sets raw weights reps set types and source date`() {
        val json = """{
          "title":"Push day", "start_time":"2025-02-03T18:25:00+03:00",
          "exercises":[
            {"exercise_template":{"name":"Bench press"},"sets":[
              {"type":"warmup","reps":10,"weight_kg":0},
              {"type":"normal","reps":8,"weight_kg":42.5},
              {"type":"failure","reps":6,"weight_kg":42.5},
              {"type":"my_new_type","weight_kg":5}
            ]},
            {"name":"Incline dumbbell press","sets":[{"type":"drop_set","repetitions":12,"weight":{"value":"17.5","unit":"kg"}}]}
          ]
        }"""
        val inspection = HevyPageInspection("https://hevy.com/workout/id", 200, "application/json", null,
            emptyList(), listOf(EmbeddedJson("response", listOf("title", "start_time", "exercises"), json)), emptyList(), emptyList(), "")

        val result = parser.parse(inspection)!!
        assertEquals("Push day", result.workout.title)
        assertEquals(LocalDate.parse("2025-02-03"), result.workout.date.localDate)
        assertEquals(ZoneOffset.ofHours(3), result.workout.date.zoneOffset)
        assertEquals(listOf("Bench press", "Incline dumbbell press"), result.workout.exercises.map { it.title })
        val sets = result.workout.exercises.first().sets
        assertEquals(4, sets.size)
        assertEquals("0", sets[0].weight!!.rawValue)
        assertEquals("42.5", sets[1].weight!!.rawValue)
        assertEquals(HevySetType.Kind.WARM_UP, sets[0].type.canonical)
        assertEquals(HevySetType.Kind.FAILURE, sets[2].type.canonical)
        assertEquals(HevySetType.Kind.UNKNOWN, sets[3].type.canonical)
        assertEquals("my_new_type", sets[3].type.rawValue)
        assertNull(sets[3].repetitions)
        assertEquals("17.5", result.workout.exercises[1].sets.single().weight!!.rawValue)
    }

    @Test fun `parses the public Hevy web API schema with epoch date and indicator`() {
        val json = """{
          "id":"d471bdb0-d4f2-45e3-b23e-272dd8e81b5d",
          "name":"День 2",
          "start_time":1791539469,
          "weight_unit":"kg",
          "exercises":[{
            "index":0,
            "title":"Deadlift (Barbell)",
            "exercise_type":"weight_reps",
            "sets":[
              {"index":0,"indicator":"warmup","weight_kg":32.5,"reps":12},
              {"index":1,"indicator":"normal","weight_kg":80,"reps":4}
            ]
          }]
        }"""
        val inspection = HevyPageInspection("https://api.hevyapp.com/workout/id", 200, "application/json", null,
            emptyList(), listOf(EmbeddedJson("response", emptyList(), json)), emptyList(), emptyList(), "")

        val result = parser.parse(inspection)!!
        assertEquals("День 2", result.workout.title)
        assertEquals("2026-10-09T09:51:09Z", result.workout.date.instant.toString())
        assertNull(result.workout.date.zoneOffset)
        assertEquals(LocalDate.parse("2026-10-09"), result.workout.date.localDate)
        assertEquals(HevySetType.Kind.WARM_UP, result.workout.exercises.single().sets[0].type.canonical)
        assertEquals(HevySetType.Kind.NORMAL, result.workout.exercises.single().sets[1].type.canonical)
        assertEquals("32.5", result.workout.exercises.single().sets[0].weight!!.rawValue)
        assertEquals("kg", result.workout.exercises.single().sets[0].weight!!.rawUnit)
    }
}
