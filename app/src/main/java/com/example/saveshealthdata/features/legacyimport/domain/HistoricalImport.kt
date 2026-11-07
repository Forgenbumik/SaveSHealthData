package com.example.saveshealthdata.features.legacyimport.domain

import java.time.LocalDateTime

data class HistoricalSet(
    val order: Int,
    val weightGrams: Long?,
    val reps: Int?,
    val distance: String?,
    val seconds: Long?,
)

data class HistoricalExercise(
    val name: String,
    val sets: List<HistoricalSet>,
)

data class HistoricalSession(
    val startedAt: LocalDateTime,
    val title: String,
    val exercises: List<HistoricalExercise>,
)

data class HistoricalPreview(
    val sessions: List<HistoricalSession>,
    val rowCount: Int,
) {
    val exerciseCount: Int get() = sessions.sumOf { it.exercises.size }
}

data class ParsedHistoricalFile(
    val headers: List<String>,
    val rows: List<ParsedHistoricalRow>,
)

data class ParsedValue<T>(
    val raw: String?,
    val value: T?,
)

data class ParsedHistoricalRow(
    val number: Long,
    val columnCount: Int,
    val date: ParsedValue<LocalDateTime>,
    val workoutName: String?,
    val exerciseName: String?,
    val setOrder: ParsedValue<Int>,
    val weightGrams: ParsedValue<Long>,
    val reps: ParsedValue<Long>,
    val distance: String?,
    val seconds: ParsedValue<Long>,
)

interface HistoricalFileRepository {
    fun read(content: String): ParsedHistoricalFile
}

interface HistoricalImportRepository {
    suspend fun import(preview: HistoricalPreview)

    suspend fun isImported(): Boolean
}

class PreviewHistoricalImport(
    private val fileRepository: HistoricalFileRepository,
) {
    operator fun invoke(content: String): HistoricalPreview {
        val file = fileRepository.read(content)
        require(file.headers == HEADERS) { "Unexpected CSV header" }
        require(file.rows.isNotEmpty()) { "CSV contains no workout rows" }

        val sessions = mutableListOf<HistoricalSession>()
        val seenSessions = mutableSetOf<Pair<LocalDateTime, String>>()
        var sessionKey: Pair<LocalDateTime, String>? = null
        var exercises = mutableListOf<HistoricalExercise>()
        var exerciseName: String? = null
        var sets = mutableListOf<HistoricalSet>()

        fun finishExercise() {
            exerciseName?.let { name ->
                exercises += HistoricalExercise(name, sets.toList())
            }
            exerciseName = null
            sets = mutableListOf()
        }

        fun finishSession() {
            finishExercise()
            sessionKey?.let { key ->
                sessions += HistoricalSession(
                    startedAt = key.first,
                    title = key.second,
                    exercises = exercises.toList(),
                )
            }
            exercises = mutableListOf()
        }

        file.rows.forEach { row ->
            require(row.columnCount == HEADERS.size) {
                "Invalid column count at row ${row.number}"
            }
            val date = row.date.requiredValue("date", row.number)
            val title = row.workoutName.requiredText("workout name", row.number)
            val name = row.exerciseName.requiredText("exercise name", row.number)
            val key = date to title
            if (key != sessionKey) {
                finishSession()
                require(seenSessions.add(key)) {
                    "Non-contiguous workout at row ${row.number}"
                }
                sessionKey = key
            }

            val order = row.setOrder.requiredValue("set order", row.number)
            require(order > 0) { "Invalid set order at row ${row.number}" }
            if (exerciseName != name || sets.isNotEmpty() && order <= sets.size) {
                finishExercise()
                require(order == 1) {
                    "Exercise does not start at set 1 at row ${row.number}"
                }
                exerciseName = name
            }
            require(order == sets.size + 1) {
                "Missing or reordered set at row ${row.number}"
            }
            sets += HistoricalSet(
                order = order - 1,
                weightGrams = row.weightGrams.optionalNonNegativeLong(
                    "weight",
                    row.number,
                ),
                reps = row.reps.optionalNonNegativeInt("reps", row.number),
                distance = row.distance?.trim()?.ifEmpty { null },
                seconds = row.seconds.optionalNonNegativeLong(
                    "seconds",
                    row.number,
                ),
            )
        }
        finishSession()
        return HistoricalPreview(sessions, file.rows.size)
    }

    private fun String?.requiredText(field: String, row: Long): String =
        this?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw IllegalArgumentException("Missing $field at row $row")

    private fun <T> ParsedValue<T>.requiredValue(field: String, row: Long): T =
        raw?.takeIf { it.isNotBlank() }?.let { value }
            ?: throw IllegalArgumentException("Invalid $field at row $row")

    private fun ParsedValue<Long>.optionalNonNegativeInt(
        field: String,
        row: Long,
    ): Int? {
        val value = optionalNonNegativeLong(field, row) ?: return null
        require(value <= Int.MAX_VALUE) { "$field is too large at row $row" }
        return value.toInt()
    }

    private fun ParsedValue<Long>.optionalNonNegativeLong(
        field: String,
        row: Long,
    ): Long? {
        if (raw.isNullOrBlank()) return null
        return value?.takeIf { it >= 0 }
            ?: throw IllegalArgumentException("Invalid $field at row $row")
    }

    private companion object {
        val HEADERS = listOf(
            "Date",
            "Workout Name",
            "Duration",
            "Exercise Name",
            "Set Order",
            "Weight",
            "Reps",
            "Distance",
            "Seconds",
            "Notes",
            "Workout Notes",
            "RPE",
        )
    }
}

class ImportHistoricalData(
    private val repository: HistoricalImportRepository,
) {
    suspend operator fun invoke(preview: HistoricalPreview) {
        require(preview.sessions.isNotEmpty())
        require(preview.rowCount > 0)
        require(preview.sessions.all { session ->
            session.title.isNotBlank() &&
                session.exercises.isNotEmpty() &&
                session.exercises.all { exercise ->
                    exercise.name.isNotBlank() &&
                        exercise.sets.isNotEmpty() &&
                        exercise.sets.withIndex().all { (index, set) ->
                            set.order == index &&
                                set.weightGrams?.let { it >= 0 } != false &&
                                set.reps?.let { it >= 0 } != false &&
                                set.seconds?.let { it >= 0 } != false
                        }
                }
        })
        require(
            preview.rowCount == preview.sessions.sumOf { session ->
                session.exercises.sumOf { it.sets.size }
            },
        )
        check(!repository.isImported()) { "History is already imported" }
        repository.import(preview)
    }
}

class CheckHistoricalImport(
    private val repository: HistoricalImportRepository,
) {
    suspend operator fun invoke(): Boolean = repository.isImported()
}
