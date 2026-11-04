package com.example.saveshealthdata.features.legacyimport.data

import com.example.saveshealthdata.features.legacyimport.domain.*
import org.apache.commons.csv.CSVFormat
import java.io.StringReader
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/** Adapter for the supplied historical_file.csv; weight values are kilograms. */
class HistoricalCsvParser : HistoricalFileParser {
    override fun parse(content: String): HistoricalPreview {
        val format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).setIgnoreEmptyLines(false).build()
        val sessions = mutableListOf<HistoricalSession>()
        val seenSessions = mutableSetOf<Pair<LocalDateTime, String>>()
        var sessionKey: Pair<LocalDateTime, String>? = null
        var exercises = mutableListOf<HistoricalExercise>()
        var name: String? = null
        var sets = mutableListOf<HistoricalSet>()
        var rows = 0

        fun finishExercise() {
            name?.let { exercises.add(HistoricalExercise(it, sets.toList())) }
            name = null
            sets = mutableListOf()
        }
        fun finishSession() {
            finishExercise()
            sessionKey?.let { sessions.add(HistoricalSession(it.first, it.second, exercises.toList())) }
            exercises = mutableListOf()
        }

        format.parse(StringReader(content.removePrefix("\uFEFF"))).use { csv ->
            require(csv.headerNames == HEADERS) { "Unexpected CSV header" }
            for (row in csv) {
                require(row.size() == HEADERS.size) { "Invalid column count at row ${row.recordNumber}" }
                rows++
                val date = try { LocalDateTime.parse(row.get("Date").trim(), DATE_FORMAT) }
                    catch (_: Exception) { throw IllegalArgumentException("Invalid date at row ${row.recordNumber}") }
                val title = row.get("Workout Name").trim()
                val exercise = row.get("Exercise Name").trim()
                require(title.isNotEmpty() && exercise.isNotEmpty()) { "Missing name at row ${row.recordNumber}" }
                val key = date to title
                if (key != sessionKey) {
                    finishSession()
                    require(seenSessions.add(key)) { "Non-contiguous workout at row ${row.recordNumber}" }
                    sessionKey = key
                }
                val order = row.get("Set Order").trim().toIntOrNull()
                require(order != null && order > 0) { "Invalid set order at row ${row.recordNumber}" }
                if (name != exercise || (sets.isNotEmpty() && order <= sets.last().order + 1)) {
                    finishExercise()
                    require(order == 1) { "Exercise does not start at set 1 at row ${row.recordNumber}" }
                    name = exercise
                }
                require(order == sets.size + 1) { "Missing or reordered set at row ${row.recordNumber}" }
                val weight = parseWeight(row.get("Weight"), row.recordNumber)
                val reps = parseNonNegative(row.get("Reps"), row.recordNumber, "reps")?.let {
                    require(it <= Int.MAX_VALUE) { "Repetitions too large at row ${row.recordNumber}" }; it.toInt()
                }
                val seconds = parseNonNegative(row.get("Seconds"), row.recordNumber, "seconds")
                val distance = row.get("Distance").trim().ifEmpty { null }
                sets.add(HistoricalSet(order - 1, weight, reps, distance, seconds))
            }
        }
        finishSession()
        require(rows > 0) { "CSV contains no workout rows" }
        return HistoricalPreview(sessions.toList(), rows)
    }

    private fun parseWeight(raw: String, row: Long): Long? {
        if (raw.isBlank()) return null
        return try {
            val kilograms = BigDecimal(raw.trim().replace(',', '.'))
            require(kilograms.signum() >= 0)
            kilograms.movePointRight(3).longValueExact()
        } catch (_: Exception) { throw IllegalArgumentException("Invalid weight at row $row") }
    }

    private fun parseNonNegative(raw: String, row: Long, field: String): Long? {
        if (raw.isBlank()) return null
        return raw.trim().toLongOrNull()?.takeIf { it >= 0 }
            ?: throw IllegalArgumentException("Invalid $field at row $row")
    }

    companion object {
        private val DATE_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT)
        private val HEADERS = listOf("Date", "Workout Name", "Duration", "Exercise Name", "Set Order", "Weight", "Reps", "Distance", "Seconds", "Notes", "Workout Notes", "RPE")
    }
}
