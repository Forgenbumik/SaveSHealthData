package com.example.saveshealthdata.features.legacyimport.data

import com.example.saveshealthdata.features.legacyimport.domain.HistoricalFileRepository
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalImportCandidate

class CsvHistoricalFileRepository(
    private val parser: HistoricalCsvParser,
) : HistoricalFileRepository {
    override fun read(content: String): HistoricalImportCandidate =
        parser.parse(content)
}
