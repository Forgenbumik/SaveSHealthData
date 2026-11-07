package com.example.saveshealthdata.features.sync.domain

enum class HevySaveResult {
    ADDED,
    UPDATED,
    UNCHANGED,
    ALREADY_KNOWN,
    SUPPRESSED,
}

interface HevySyncRepository {
    suspend fun sync(
        url: String,
        refresh: Boolean = false,
        healthConnectId: String? = null,
    ): HevySaveResult

    suspend fun lastHealthConnectSyncAt(): Long?

    suspend fun markHealthConnectSyncSuccessful(epochMs: Long)

    suspend fun refresh(sourceSessionId: String): HevySaveResult

    suspend fun deleteLocal(sourceSessionId: String)
}

class SyncHevyWorkout(
    private val repository: HevySyncRepository,
) {
    suspend operator fun invoke(
        url: String,
        refresh: Boolean = false,
        healthConnectId: String? = null,
    ): HevySaveResult = repository.sync(url, refresh, healthConnectId)
}

class GetLastHealthConnectSync(
    private val repository: HevySyncRepository,
) {
    suspend operator fun invoke(): Long? = repository.lastHealthConnectSyncAt()
}

class RefreshHevySession(
    private val repository: HevySyncRepository,
) {
    suspend operator fun invoke(sourceSessionId: String): HevySaveResult =
        repository.refresh(sourceSessionId)
}

class DeleteLocalHevySession(
    private val repository: HevySyncRepository,
) {
    suspend operator fun invoke(sourceSessionId: String) {
        repository.deleteLocal(sourceSessionId)
    }
}
