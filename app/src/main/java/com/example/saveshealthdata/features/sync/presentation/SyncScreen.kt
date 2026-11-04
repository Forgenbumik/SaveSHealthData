package com.example.saveshealthdata.features.sync.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel

@Composable
fun SyncScreen(onBack: () -> Unit, viewModel: SyncViewModel = koinViewModel()) {
    SyncContent(viewModel.state.collectAsStateWithLifecycle().value, viewModel::changeUrl, viewModel::add, onBack)
}

@Composable
fun SyncContent(state: SyncUiState, onUrlChange: (String) -> Unit, onAdd: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Добавить тренировку", style = MaterialTheme.typography.headlineSmall)
        Text("Вставьте публичную ссылку на тренировку Hevy.")
        OutlinedTextField(value = state.url, onValueChange = onUrlChange, enabled = !state.busy,
            label = { Text("Ссылка Hevy") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = onAdd, enabled = !state.busy && state.url.isNotBlank()) { Text("Добавить по ссылке") }
        if (state.busy) Text("Загрузка тренировки…")
        state.message?.let { Text(it, color = if (state.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
        Button(onClick = onBack, enabled = !state.busy) { Text("Назад") }
    }
}
