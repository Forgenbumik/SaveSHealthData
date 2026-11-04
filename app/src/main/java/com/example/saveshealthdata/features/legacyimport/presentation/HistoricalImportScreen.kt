package com.example.saveshealthdata.features.legacyimport.presentation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

@Composable
fun HistoricalImportScreen(onBack: () -> Unit, viewModel: HistoricalImportViewModel = koinViewModel()) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    resolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readNBytes(10 * 1024 * 1024 + 1)
                        require(bytes.size <= 10 * 1024 * 1024)
                        bytes.toString(Charsets.UTF_8)
                    } ?: error("Cannot open file")
                }.getOrNull()
            }
            if (content == null) viewModel.fileError() else viewModel.prepare(content)
        }
    }
    HistoricalImportContent(state, onBack, { picker.launch(arrayOf("text/*", "application/csv", "application/octet-stream")) }, viewModel::confirm)
}

@Composable
fun HistoricalImportContent(state: HistoricalImportUiState, onBack: () -> Unit, onChoose: () -> Unit, onImport: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Импорт истории", style = MaterialTheme.typography.headlineSmall)
        when {
            state.busy -> Text("Обработка…")
            state.imported -> Text("История уже импортирована.")
            else -> {
                Text("Выберите окончательный исторический CSV. Вес в файле указан в килограммах.")
                Button(onClick = onChoose) { Text("Выбрать файл") }
                state.preview?.let { preview ->
                    Text("Тренировок: ${preview.sessions.size}; выполнений упражнений: ${preview.exerciseCount}; подходов: ${preview.rowCount}.")
                    Button(onClick = onImport) { Text("Импортировать") }
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = onBack) { Text("Назад") }
    }
}
