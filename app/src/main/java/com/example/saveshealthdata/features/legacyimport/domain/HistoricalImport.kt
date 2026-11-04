package com.example.saveshealthdata.features.legacyimport.domain

import java.time.LocalDateTime

data class HistoricalSet(val order: Int, val weightGrams: Long?, val reps: Int?, val distance: String?, val seconds: Long?)
data class HistoricalExercise(val name: String, val sets: List<HistoricalSet>)
data class HistoricalSession(val startedAt: LocalDateTime, val title: String, val exercises: List<HistoricalExercise>)
data class HistoricalPreview(val sessions: List<HistoricalSession>, val rowCount: Int) {
    val exerciseCount: Int get() = sessions.sumOf { it.exercises.size }
}

interface HistoricalFileParser {
    fun parse(content: String): HistoricalPreview
}

interface HistoricalImportRepository {
    suspend fun import(preview: HistoricalPreview)
    suspend fun isImported(): Boolean
}

class PreviewHistoricalImport(private val parser: HistoricalFileParser) {
    operator fun invoke(content: String): HistoricalPreview = parser.parse(content)
}

class ImportHistoricalData(private val repository: HistoricalImportRepository) {
    suspend operator fun invoke(preview: HistoricalPreview) = repository.import(preview)
}

class CheckHistoricalImport(private val repository: HistoricalImportRepository) {
    suspend operator fun invoke(): Boolean = repository.isImported()
}
