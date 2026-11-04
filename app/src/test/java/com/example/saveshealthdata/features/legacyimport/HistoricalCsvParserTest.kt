package com.example.saveshealthdata.features.legacyimport

import com.example.saveshealthdata.features.legacyimport.data.HistoricalCsvParser
import org.junit.Assert.*
import org.junit.Test

class HistoricalCsvParserTest {
    private val parser = HistoricalCsvParser()
    private val header = "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE\n"
    private fun row(exercise: String, order: Int, weight: String = "32.5", date: String = "2026-10-23 12:00:00") =
        "$date,Training,1h 10m,$exercise,$order,$weight,12,0,0,,,\n"

    @Test fun preservesRepeatedExerciseAndFractionalWeights() {
        val preview = parser.parse(header + row("Press", 1) + row("Press", 2) + row("Press", 1, "10.25"))
        assertEquals(1, preview.sessions.size)
        assertEquals(2, preview.exerciseCount)
        assertEquals(listOf(0, 1), preview.sessions.single().exercises.first().sets.map { it.order })
        assertEquals(32500L, preview.sessions.single().exercises.first().sets.first().weightGrams)
        assertEquals(10250L, preview.sessions.single().exercises.last().sets.single().weightGrams)
    }

    @Test fun parsesQuotedCommasAndNewlines() {
        val text = header + "2026-10-23 12:00:00,Training,1h,\"Press, seated\",1,\"32,5\",12,0,0,\"line one\nline two\",,\n"
        val result = parser.parse(text).sessions.single().exercises.single()
        assertEquals("Press, seated", result.name)
        assertEquals(32500L, result.sets.single().weightGrams)
    }

    @Test fun rejectsMissingSetAndNonContiguousSession() {
        assertThrows(IllegalArgumentException::class.java) { parser.parse(header + row("Press", 1) + row("Press", 3)) }
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse(header + row("Press", 1) + row("Press", 1, date = "2026-10-24 12:00:00") + row("Press", 1))
        }
    }

    @Test fun rejectsInvalidWeightAndEmptyFile() {
        assertThrows(IllegalArgumentException::class.java) { parser.parse(header + row("Press", 1, "-1")) }
        assertThrows(IllegalArgumentException::class.java) { parser.parse(header) }
    }
}
