package com.example.saveshealthdata.features.sync.domain

enum class HevySaveResult { ADDED, UPDATED, UNCHANGED, ALREADY_KNOWN, SUPPRESSED }

interface HevySyncRepository {
    suspend fun sync(url: String, refresh: Boolean = false): HevySaveResult
}

class SyncHevyWorkout(private val repository: HevySyncRepository) {
    suspend operator fun invoke(url: String, refresh: Boolean = false): HevySaveResult = repository.sync(url, refresh)
}
