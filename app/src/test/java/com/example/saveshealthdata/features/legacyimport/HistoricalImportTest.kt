package com.example.saveshealthdata.features.legacyimport

import com.example.saveshealthdata.features.legacyimport.data.CsvHistoricalFileRepository
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalExercise
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalImportRepository
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalPreview
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalSession
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalSet
import com.example.saveshealthdata.features.legacyimport.domain.ImportHistoricalData
import com.example.saveshealthdata.features.legacyimport.domain.PreviewHistoricalImport
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class HistoricalImportTest {
    private val fileRepository = CsvHistoricalFileRepository()
    private val previewImport = PreviewHistoricalImport(fileRepository)
    private val header =
        "Date,Workout Name,Duration,Exercise Name,Set Order,Weight," +
            "Reps,Distance,Seconds,Notes,Workout Notes,RPE\n"

    @Test
    fun `preserves repeated exercise and fractional weights`() {
        val preview = previewImport(
            header +
                row("Press", 1) +
                row("Press", 2) +
                row("Press", 1, "10.25"),
        )

        assertEquals(1, preview.sessions.size)
        assertEquals(2, preview.exerciseCount)
        assertEquals(
            listOf(0, 1),
            preview.sessions.single().exercises.first().sets.map { it.order },
        )
        assertEquals(
            32_500L,
            preview.sessions.single().exercises.first().sets.first().weightGrams,
        )
        assertEquals(
            10_250L,
            preview.sessions.single().exercises.last().sets.single().weightGrams,
        )
    }

    @Test
    fun `repository parses quoted values without deciding validity`() {
        val invalidDate = "not-a-date"
        val content = header +
            "$invalidDate,Training,1h,\"Press, seated\",1,\"32,5\",12,0,0,,,\n"

        val parsed = fileRepository.read(content)

        assertEquals(invalidDate, parsed.rows.single().date.raw)
        assertNull(parsed.rows.single().date.value)
        assertEquals("Press, seated", parsed.rows.single().exerciseName)
        assertEquals("32,5", parsed.rows.single().weightGrams.raw)
        assertEquals(32_500L, parsed.rows.single().weightGrams.value)
        assertThrows(IllegalArgumentException::class.java) {
            previewImport(content)
        }
    }

    @Test
    fun `use case rejects missing set and non-contiguous session`() {
        assertThrows(IllegalArgumentException::class.java) {
            previewImport(header + row("Press", 1) + row("Press", 3))
        }
        assertThrows(IllegalArgumentException::class.java) {
            previewImport(
                header +
                    row("Press", 1) +
                    row("Press", 1, date = "2026-10-24 12:00:00") +
                    row("Press", 1),
            )
        }
    }

    @Test
    fun `use case rejects invalid optional value and empty file`() {
        assertThrows(IllegalArgumentException::class.java) {
            previewImport(header + row("Press", 1, "-1"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            previewImport(header)
        }
    }

    @Test
    fun `repository represents a missing column as nullable`() {
        val missingWeightHeader = header.replace("Weight,", "")
        val parsed = fileRepository.read(
            missingWeightHeader +
                "2026-10-23 12:00:00,Training,1h,Press,1,12,0,0,,,\n",
        )

        assertNull(parsed.rows.single().weightGrams.raw)
        assertNull(parsed.rows.single().weightGrams.value)
        assertThrows(IllegalArgumentException::class.java) {
            previewImport(
                missingWeightHeader +
                    "2026-10-23 12:00:00,Training,1h,Press,1,12,0,0,,,\n",
            )
        }
    }

    @Test
    fun `import use case validates preview before repository`() {
        val repository = FakeImportRepository()
        val useCase = ImportHistoricalData(repository)
        val empty = HistoricalPreview(emptyList(), 0)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { useCase(empty) }
        }
        assertNull(repository.imported)

        runBlocking { useCase(validPreview()) }
        assertEquals(1, repository.imported?.rowCount)
    }

    @Test
    fun `import use case rejects a completed one-time import`() {
        val repository = FakeImportRepository(alreadyImported = true)

        assertThrows(IllegalStateException::class.java) {
            runBlocking { ImportHistoricalData(repository)(validPreview()) }
        }
        assertNull(repository.imported)
    }

    private fun validPreview() = HistoricalPreview(
        sessions = listOf(
            HistoricalSession(
                startedAt = LocalDateTime.parse("2026-10-23T12:00:00"),
                title = "Training",
                exercises = listOf(
                    HistoricalExercise(
                        name = "Press",
                        sets = listOf(
                            HistoricalSet(0, 32_500, 12, null, null),
                        ),
                    ),
                ),
            ),
        ),
        rowCount = 1,
    )

    private fun row(
        exercise: String,
        order: Int,
        weight: String = "32.5",
        date: String = "2026-10-23 12:00:00",
    ) = "$date,Training,1h 10m,$exercise,$order,$weight,12,0,0,,,\n"

    private class FakeImportRepository(
        private val alreadyImported: Boolean = false,
    ) : HistoricalImportRepository {
        var imported: HistoricalPreview? = null

        override suspend fun import(preview: HistoricalPreview) {
            imported = preview
        }

        override suspend fun isImported(): Boolean = alreadyImported
    }
}
