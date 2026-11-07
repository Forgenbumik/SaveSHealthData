package com.example.saveshealthdata.features.legacyimport.data

import com.example.saveshealthdata.features.legacyimport.domain.HistoricalFileRepository
import com.example.saveshealthdata.features.legacyimport.domain.ParsedHistoricalFile
import com.example.saveshealthdata.features.legacyimport.domain.ParsedHistoricalRow
import com.example.saveshealthdata.features.legacyimport.domain.ParsedValue
import java.io.StringReader
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVRecord

/** Reads the concrete historical_file.csv structure without applying business rules. */
class CsvHistoricalFileRepository : HistoricalFileRepository {
    override fun read(content: String): ParsedHistoricalFile {
        val format = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(false)
            .build()
        return format.parse(StringReader(content.removePrefix("\uFEFF"))).use { csv ->
            val indices = csv.headerMap
            ParsedHistoricalFile(
                headers = csv.headerNames.toList(),
                rows = csv.map { row -> row.toDomain(indices) },
            )
        }
    }

    private fun CSVRecord.toDomain(indices: Map<String, Int>) =
        ParsedHistoricalRow(
            number = recordNumber,
            columnCount = size(),
            date = value(indices["Date"]).parsed { raw ->
                LocalDateTime.parse(raw, DATE_FORMAT)
            },
            workoutName = value(indices["Workout Name"]),
            exerciseName = value(indices["Exercise Name"]),
            setOrder = value(indices["Set Order"]).parsed(String::toInt),
            weightGrams = value(indices["Weight"]).parsed { raw ->
                BigDecimal(raw.replace(',', '.'))
                    .movePointRight(3)
                    .longValueExact()
            },
            reps = value(indices["Reps"]).parsed(String::toLong),
            distance = value(indices["Distance"]),
            seconds = value(indices["Seconds"]).parsed(String::toLong),
        )

    private fun CSVRecord.value(index: Int?): String? =
        index?.takeIf { it in 0 until size() }?.let(::get)

    private fun <T> String?.parsed(transform: (String) -> T): ParsedValue<T> {
        val normalized = this?.trim()?.takeIf { it.isNotEmpty() }
        return ParsedValue(
            raw = this,
            value = normalized?.let { raw ->
                runCatching { transform(raw) }.getOrNull()
            },
        )
    }

    private companion object {
        val DATE_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
                .withResolverStyle(ResolverStyle.STRICT)
    }
}
