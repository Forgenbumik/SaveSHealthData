package com.example.saveshealthdata.features.legacyimport

import com.example.saveshealthdata.features.legacyimport.data.CsvHistoricalFileRepository
import com.example.saveshealthdata.features.legacyimport.data.HistoricalCsvParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class HistoricalCsvParserTest {
    private val parser = HistoricalCsvParser()
    private val repository = CsvHistoricalFileRepository(parser)
    private val header =
        "Date,Workout Name,Duration,Exercise Name,Set Order,Weight," +
            "Reps,Distance,Seconds,Notes,Workout Notes,RPE\n"

    @Test
    fun `repository invokes parser and returns typed candidate`() {
        val content = header +
            "2026-10-23 12:00:00,Training,1h,\"Press, seated\",1," +
            "\"32,5\",12,0,0,,,\n"

        val entry = repository.read(content).entries.single()

        assertEquals("Press, seated", entry.exerciseName)
        assertEquals(32_500L, entry.weightGrams)
        assertEquals(12L, entry.reps)
    }

    @Test
    fun `parser preserves blank values as nullable`() {
        val content = header +
            ",Training,1h,Press,1,,12,,0,,,\n"

        val entry = parser.parse(content).entries.single()

        assertNull(entry.startedAt)
        assertNull(entry.weightGrams)
        assertNull(entry.distance)
    }

    @Test
    fun `parser rejects a missing technical column`() {
        val invalidHeader = header.replace("Weight,", "")
        val content = invalidHeader +
            "2026-10-23 12:00:00,Training,1h,Press,1,12,0,0,,,\n"

        assertThrows(IllegalArgumentException::class.java) {
            parser.parse(content)
        }
    }

    @Test
    fun `parser rejects malformed typed values`() {
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse(header + row(date = "not-a-date"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse(header + row(weight = "not-a-number"))
        }
    }

    @Test
    fun `parser allows a technically valid empty file`() {
        assertEquals(emptyList<Any>(), parser.parse(header).entries)
    }

    private fun row(
        date: String = "2026-10-23 12:00:00",
        weight: String = "32.5",
    ) = "$date,Training,1h,Press,1,$weight,12,0,0,,,\n"
}
