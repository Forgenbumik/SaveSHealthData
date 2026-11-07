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

/** Source-independent, technically parsed data awaiting business validation. */
data class HistoricalImportCandidate(
    val entries: List<HistoricalImportEntryCandidate>,
)

data class HistoricalImportEntryCandidate(
    val position: Long,
    val startedAt: LocalDateTime?,
    val workoutTitle: String?,
    val exerciseName: String?,
    val setOrder: Int?,
    val weightGrams: Long?,
    val reps: Long?,
    val distance: String?,
    val seconds: Long?,
)

interface HistoricalFileRepository {
    fun read(content: String): HistoricalImportCandidate
}

interface HistoricalImportRepository {
    suspend fun import(preview: HistoricalPreview)

    suspend fun isImported(): Boolean
}

class PreviewHistoricalImport(
    private val fileRepository: HistoricalFileRepository,
) {
    operator fun invoke(content: String): HistoricalPreview {
        val candidate = fileRepository.read(content)
        require(candidate.entries.isNotEmpty()) {
            "Historical file contains no workout rows"
        }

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

        candidate.entries.forEach { entry ->
            val date = requireNotNull(entry.startedAt) {
                "Date is required at position ${entry.position}"
            }
            val title = entry.workoutTitle.requiredText(
                "workout title",
                entry.position,
            )
            val name = entry.exerciseName.requiredText(
                "exercise name",
                entry.position,
            )
            val key = date to title
            if (key != sessionKey) {
                finishSession()
                require(seenSessions.add(key)) {
                    "Non-contiguous workout at position ${entry.position}"
                }
                sessionKey = key
            }

            val order = requireNotNull(entry.setOrder) {
                "Set order is required at position ${entry.position}"
            }
            require(order > 0) {
                "Invalid set order at position ${entry.position}"
            }
            if (exerciseName != name || sets.isNotEmpty() && order <= sets.size) {
                finishExercise()
                require(order == 1) {
                    "Exercise does not start at set 1 at position ${entry.position}"
                }
                exerciseName = name
            }
            require(order == sets.size + 1) {
                "Missing or reordered set at position ${entry.position}"
            }
            sets += HistoricalSet(
                order = order - 1,
                weightGrams = entry.weightGrams.nonNegative(
                    "weight",
                    entry.position,
                ),
                reps = entry.reps.nonNegativeInt("reps", entry.position),
                distance = entry.distance,
                seconds = entry.seconds.nonNegative(
                    "seconds",
                    entry.position,
                ),
            )
        }
        finishSession()
        return HistoricalPreview(sessions, candidate.entries.size)
    }

    private fun String?.requiredText(field: String, position: Long): String =
        this?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException(
                "$field is required at position $position",
            )

    private fun Long?.nonNegative(field: String, position: Long): Long? {
        require(this == null || this >= 0) {
            "Invalid $field at position $position"
        }
        return this
    }

    private fun Long?.nonNegativeInt(field: String, position: Long): Int? {
        val value = nonNegative(field, position) ?: return null
        require(value <= Int.MAX_VALUE) {
            "$field is too large at position $position"
        }
        return value.toInt()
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
