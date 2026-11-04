package com.example.saveshealthdata.features.sync.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.saveshealthdata.features.sync.domain.HevySaveResult
import com.example.saveshealthdata.features.sync.domain.SyncHevyWorkout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SyncUiState(val url: String = "", val busy: Boolean = false, val message: String? = null, val error: Boolean = false)

class SyncViewModel(private val sync: SyncHevyWorkout) : ViewModel() {
    private val mutableState = MutableStateFlow(SyncUiState())
    val state = mutableState.asStateFlow()

    fun changeUrl(value: String) { mutableState.update { it.copy(url = value, message = null, error = false) } }

    fun add() {
        val current = mutableState.value
        if (current.busy || current.url.isBlank()) return
        mutableState.update { it.copy(busy = true, message = null, error = false) }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { sync(current.url) }
                val message = when (result) {
                    HevySaveResult.ADDED -> "Тренировка добавлена."
                    HevySaveResult.ALREADY_KNOWN -> "Эта тренировка уже сохранена."
                    HevySaveResult.SUPPRESSED -> "Источник архивирован или удалён; автоматическое добавление отключено."
                    HevySaveResult.UPDATED -> "Тренировка обновлена."
                    HevySaveResult.UNCHANGED -> "Тренировка не изменилась."
                }
                mutableState.update { it.copy(busy = false, message = message) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update { it.copy(busy = false, error = true, message = "Не удалось загрузить тренировку. Проверьте ссылку и доступность Hevy.") }
            }
        }
    }
}
