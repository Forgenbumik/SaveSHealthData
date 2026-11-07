package com.example.saveshealthdata.features.sync.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.saveshealthdata.features.sync.domain.GetLastHealthConnectSync
import com.example.saveshealthdata.features.sync.domain.HealthConnectSyncSummary
import com.example.saveshealthdata.features.sync.domain.HevySaveResult
import com.example.saveshealthdata.features.sync.domain.SyncHevyWorkout
import com.example.saveshealthdata.features.sync.domain.SyncNewHevyWorkouts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SyncUiState(
    val url: String = "",
    val busy: Boolean = false,
    val message: String? = null,
    val error: Boolean = false,
    val summary: HealthConnectSyncSummary? = null,
    val lastSuccessfulSyncAt: Long? = null,
)

class SyncViewModel(
    private val sync: SyncHevyWorkout,
    private val syncNew: SyncNewHevyWorkouts,
    private val getLastSync: GetLastHealthConnectSync,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SyncUiState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            mutableState.update {
                it.copy(lastSuccessfulSyncAt = getLastSync())
            }
        }
    }

    fun changeUrl(value: String) {
        mutableState.update {
            it.copy(url = value, message = null, error = false)
        }
    }

    fun reportAccessError(message: String) {
        mutableState.update {
            it.copy(busy = false, message = message, error = true)
        }
    }

    fun syncNew() {
        if (mutableState.value.busy) return
        mutableState.update {
            it.copy(busy = true, message = null, error = false, summary = null)
        }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { syncNew.invoke() }
                val message = if (result.failed == 0) {
                    "Синхронизация завершена."
                } else {
                    "Не удалось загрузить ${result.failed} ссылок Hevy. " +
                        "Старые данные сохранены."
                }
                mutableState.update {
                    it.copy(
                        busy = false,
                        message = message,
                        error = result.failed > 0,
                        summary = result,
                        lastSuccessfulSyncAt =
                            result.completedAtEpochMs ?: it.lastSuccessfulSyncAt,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                reportAccessError("Разрешите чтение тренировок в Health Connect.")
            } catch (_: Exception) {
                reportAccessError(
                    "Не удалось прочитать Health Connect. Сохранённые данные не изменены.",
                )
            }
        }
    }

    fun add() {
        val current = mutableState.value
        if (current.busy || current.url.isBlank()) return
        mutableState.update {
            it.copy(busy = true, message = null, error = false)
        }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { sync(current.url) }
                mutableState.update {
                    it.copy(
                        busy = false,
                        message = result.toUserMessage(),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(
                        busy = false,
                        error = true,
                        message = "Не удалось загрузить тренировку. " +
                            "Проверьте ссылку и доступность Hevy.",
                    )
                }
            }
        }
    }

    private fun HevySaveResult.toUserMessage(): String = when (this) {
        HevySaveResult.ADDED -> "Тренировка добавлена."
        HevySaveResult.ALREADY_KNOWN -> "Эта тренировка уже сохранена."
        HevySaveResult.SUPPRESSED ->
            "Источник архивирован или удалён. Повторный импорт отключён."
        HevySaveResult.UPDATED -> "Тренировка обновлена."
        HevySaveResult.UNCHANGED -> "Тренировка не изменилась."
    }
}
