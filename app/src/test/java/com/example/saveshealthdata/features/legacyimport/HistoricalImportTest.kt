package com.example.saveshealthdata.features.legacyimport

import com.example.saveshealthdata.features.legacyimport.domain.HistoricalExercise
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalFileRepository
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalImportCandidate
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalImportEntryCandidate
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
    @Test
    fun `use case preserves repeated exercise occurrences`() {
        val preview = preview(
            entry(position = 1, setOrder = 1),
            entry(position = 2, setOrder = 2),
            entry(position = 3, setOrder = 1, weightGrams = 10_250),
        )

        assertEquals(1, preview.sessions.size)
        assertEquals(2, preview.exerciseCount)
        assertEquals(
            listOf(0, 1),
            preview.sessions.single().exercises.first().sets.map { it.order },
        )
        assertEquals(
            10_250L,
            preview.sessions.single().exercises.last().sets.single().weightGrams,
        )
    }

    @Test
    fun `use case decides that date and names are required`() {
        assertThrows(IllegalArgumentException::class.java) {
            preview(entry(position = 1, startedAt = null))
        }
        assertThrows(IllegalArgumentException::class.java) {
            preview(entry(position = 1, workoutTitle = null))
        }
        assertThrows(IllegalArgumentException::class.java) {
            preview(entry(position = 1, exerciseName = null))
        }
    }

    @Test
    fun `use case accepts nullable optional measurements`() {
        val result = preview(
            entry(
                position = 1,
                weightGrams = null,
                reps = null,
                seconds = null,
            ),
        )

        val set = result.sessions.single().exercises.single().sets.single()
        assertNull(set.weightGrams)
        assertNull(set.reps)
        assertNull(set.seconds)
    }

    @Test
    fun `use case rejects invalid sequence and business values`() {
        assertThrows(IllegalArgumentException::class.java) {
            preview(
                entry(position = 1, setOrder = 1),
                entry(position = 2, setOrder = 3),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            preview(entry(position = 1, weightGrams = -1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            preview(entry(position = 1, reps = Int.MAX_VALUE.toLong() + 1))
        }
    }

    @Test
    fun `use case rejects non-contiguous source session`() {
        val first = LocalDateTime.parse("2026-10-23T12:00:00")
        val second = LocalDateTime.parse("2026-10-24T12:00:00")

        assertThrows(IllegalArgumentException::class.java) {
            preview(
                entry(position = 1, startedAt = first),
                entry(position = 2, startedAt = second),
                entry(position = 3, startedAt = first),
            )
        }
    }

    @Test
    fun `import use case validates preview before repository`() {
        val repository = FakeImportRepository()
        val useCase = ImportHistoricalData(repository)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { useCase(HistoricalPreview(emptyList(), 0)) }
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

    private fun preview(
        vararg entries: HistoricalImportEntryCandidate,
    ): HistoricalPreview {
        val repository = object : HistoricalFileRepository {
            override fun read(content: String) = HistoricalImportCandidate(
                entries.toList(),
            )
        }
        return PreviewHistoricalImport(repository)("unused")
    }

    private fun entry(
        position: Long,
        startedAt: LocalDateTime? = LocalDateTime.parse(
            "2026-10-23T12:00:00",
        ),
        workoutTitle: String? = "Training",
        exerciseName: String? = "Press",
        setOrder: Int? = 1,
        weightGrams: Long? = 32_500,
        reps: Long? = 12,
        seconds: Long? = 0,
    ) = HistoricalImportEntryCandidate(
        position = position,
        startedAt = startedAt,
        workoutTitle = workoutTitle,
        exerciseName = exerciseName,
        setOrder = setOrder,
        weightGrams = weightGrams,
        reps = reps,
        distance = null,
        seconds = seconds,
    )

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
