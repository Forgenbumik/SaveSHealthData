package com.example.saveshealthdata.features.history.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.saveshealthdata.features.history.domain.HistoryDay
import com.example.saveshealthdata.features.history.domain.ObserveHistory
import com.example.saveshealthdata.features.sync.domain.DeleteLocalHevySession
import com.example.saveshealthdata.features.sync.domain.HevySaveResult
import com.example.saveshealthdata.features.sync.domain.RefreshHevySession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HistoryUiState(
    val days: List<HistoryDay> = emptyList(),
    val loading: Boolean = true,
    val error: Boolean = false,
    val busySessionId: String? = null,
    val deleteCandidateId: String? = null,
    val message: String? = null,
)

class HistoryViewModel(
    observeHistory: ObserveHistory,
    private val refreshHevySession: RefreshHevySession,
    private val deleteLocalHevySession: DeleteLocalHevySession,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HistoryUiState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            observeHistory()
                .catch { error ->
                    if (error is CancellationException) throw error
                    mutableState.update {
                        it.copy(loading = false, error = true)
                    }
                }
                .collect { days ->
                    mutableState.update {
                        it.copy(days = days, loading = false, error = false)
                    }
                }
        }
    }

    fun refresh(sessionId: String) {
        if (mutableState.value.busySessionId != null) return
        mutableState.update {
            it.copy(busySessionId = sessionId, message = null, error = false)
        }
        viewModelScope.launch {
            runAction {
                when (refreshHevySession(sessionId)) {
                    HevySaveResult.UPDATED -> "Тренировка обновлена."
                    HevySaveResult.UNCHANGED -> "Изменений нет."
                    else -> "Источник проверен."
                }
            }
        }
    }

    fun requestDelete(sessionId: String) {
        mutableState.update { it.copy(deleteCandidateId = sessionId) }
    }

    fun cancelDelete() {
        mutableState.update { it.copy(deleteCandidateId = null) }
    }

    fun confirmDelete() {
        val sessionId = mutableState.value.deleteCandidateId ?: return
        if (mutableState.value.busySessionId != null) return
        mutableState.update {
            it.copy(
                busySessionId = sessionId,
                deleteCandidateId = null,
                message = null,
                error = false,
            )
        }
        viewModelScope.launch {
            runAction {
                deleteLocalHevySession(sessionId)
                "Локальные выполнения удалены. Повторный автоимпорт отключён."
            }
        }
    }

    private suspend fun runAction(action: suspend () -> String) {
        try {
            val message = withContext(Dispatchers.IO) { action() }
            mutableState.update {
                it.copy(busySessionId = null, message = message)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutableState.update {
                it.copy(
                    busySessionId = null,
                    message = "Операция не выполнена. Старые данные сохранены.",
                    error = true,
                )
            }
        }
    }
}
