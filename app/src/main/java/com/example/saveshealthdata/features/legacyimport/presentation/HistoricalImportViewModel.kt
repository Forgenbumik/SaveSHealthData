package com.example.saveshealthdata.features.legacyimport.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.saveshealthdata.features.legacyimport.domain.CheckHistoricalImport
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalPreview
import com.example.saveshealthdata.features.legacyimport.domain.ImportHistoricalData
import com.example.saveshealthdata.features.legacyimport.domain.PreviewHistoricalImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HistoricalImportUiState(
    val busy: Boolean = true,
    val imported: Boolean = false,
    val preview: HistoricalPreview? = null,
    val error: String? = null,
)

class HistoricalImportViewModel(
    private val check: CheckHistoricalImport,
    private val previewImport: PreviewHistoricalImport,
    private val importData: ImportHistoricalData,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HistoricalImportUiState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                mutableState.value = HistoricalImportUiState(busy = false, imported = check())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = HistoricalImportUiState(busy = false, error = "Не удалось проверить состояние импорта.")
            }
        }
    }

    fun prepare(content: String) {
        if (mutableState.value.busy || mutableState.value.imported) return
        mutableState.update { it.copy(busy = true, error = null, preview = null) }
        viewModelScope.launch {
            try {
                val preview = withContext(Dispatchers.Default) { previewImport(content) }
                mutableState.update { it.copy(busy = false, preview = preview) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update { it.copy(busy = false, error = "Файл не соответствует ожидаемому формату или содержит неполные данные.") }
            }
        }
    }

    fun fileError() { mutableState.update { it.copy(error = "Не удалось прочитать файл.") } }

    fun confirm() {
        val current = mutableState.value
        val preview = current.preview ?: return
        if (current.busy || current.imported) return
        mutableState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                importData(preview)
                mutableState.value = HistoricalImportUiState(busy = false, imported = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update { it.copy(busy = false, error = "Импорт не выполнен; сохранённые данные не изменены.") }
            }
        }
    }
}
