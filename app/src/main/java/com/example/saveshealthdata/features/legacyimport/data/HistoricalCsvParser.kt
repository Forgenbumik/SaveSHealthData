package com.example.saveshealthdata.features.legacyimport.data

import com.example.saveshealthdata.features.legacyimport.domain.HistoricalImportCandidate
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalImportEntryCandidate
import java.io.StringReader
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVRecord

/** Technical adapter for the supplied historical_file.csv format. */
class HistoricalCsvParser {
    fun parse(content: String): HistoricalImportCandidate {
        val format = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(false)
            .build()
        return format.parse(StringReader(content.removePrefix("\uFEFF"))).use { csv ->
            require(csv.headerNames == HEADERS) { "Unexpected CSV header" }
            HistoricalImportCandidate(
                entries = csv.map { row ->
                    require(row.size() == HEADERS.size) {
                        "Invalid column count at row ${row.recordNumber}"
                    }
                    row.toCandidate()
                },
            )
        }
    }

    private fun CSVRecord.toCandidate() = HistoricalImportEntryCandidate(
        position = recordNumber,
        startedAt = value("Date").parseOptional("date", recordNumber) { raw ->
            LocalDateTime.parse(raw, DATE_FORMAT)
        },
        workoutTitle = value("Workout Name").optionalText(),
        exerciseName = value("Exercise Name").optionalText(),
        setOrder = value("Set Order").parseOptional(
            "set order",
            recordNumber,
            String::toInt,
        ),
        weightGrams = value("Weight").parseOptional(
            "weight",
            recordNumber,
        ) { raw ->
            BigDecimal(raw.replace(',', '.'))
                .movePointRight(3)
                .longValueExact()
        },
        reps = value("Reps").parseOptional(
            "reps",
            recordNumber,
            String::toLong,
        ),
        distance = value("Distance").optionalText(),
        seconds = value("Seconds").parseOptional(
            "seconds",
            recordNumber,
            String::toLong,
        ),
    )

    private fun CSVRecord.value(header: String): String = get(header)

    private fun String.optionalText(): String? =
        trim().takeIf { it.isNotEmpty() }

    private fun <T> String.parseOptional(
        field: String,
        row: Long,
        transform: (String) -> T,
    ): T? {
        val normalized = optionalText() ?: return null
        return runCatching { transform(normalized) }.getOrElse {
            throw IllegalArgumentException("Invalid $field at row $row", it)
        }
    }

    private companion object {
        val DATE_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
                .withResolverStyle(ResolverStyle.STRICT)

        val HEADERS = listOf(
            "Date",
            "Duration",
            "Workout Name",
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
