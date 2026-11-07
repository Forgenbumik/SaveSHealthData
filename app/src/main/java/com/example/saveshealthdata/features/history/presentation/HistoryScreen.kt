package com.example.saveshealthdata.features.history.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSource
import com.example.saveshealthdata.features.history.domain.HistoryDay
import com.example.saveshealthdata.features.history.domain.HistorySession
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.koin.androidx.compose.koinViewModel

@Composable
fun HistoryScreen(
    onExerciseClick: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: HistoryViewModel = koinViewModel(),
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    HistoryContent(
        state = state,
        onExerciseClick = onExerciseClick,
        onRefresh = viewModel::refresh,
        onDelete = viewModel::requestDelete,
        onBack = onBack,
    )
    if (state.deleteCandidateId != null) {
        DeleteConfirmation(
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::cancelDelete,
        )
    }
}

@Composable
fun HistoryContent(
    state: HistoryUiState,
    onExerciseClick: (String) -> Unit,
    onRefresh: (String) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(onClick = onBack) { Text("Назад") }
        Text("История", style = MaterialTheme.typography.headlineMedium)
        state.message?.let { message ->
            Text(
                text = message,
                color = if (state.error) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
        when {
            state.loading -> Text("Загрузка локальной истории…")
            state.error && state.days.isEmpty() -> Text(
                "Не удалось прочитать локальную историю.",
                color = MaterialTheme.colorScheme.error,
            )
            state.days.isEmpty() -> Text("История пока пуста.")
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(state.days, key = { it.date.toString() }) { day ->
                    HistoryDayCard(
                        day = day,
                        busySessionId = state.busySessionId,
                        onExerciseClick = onExerciseClick,
                        onRefresh = onRefresh,
                        onDelete = onDelete,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryDayCard(
    day: HistoryDay,
    busySessionId: String?,
    onExerciseClick: (String) -> Unit,
    onRefresh: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            day.date.format(DATE_FORMATTER),
            style = MaterialTheme.typography.titleLarge,
        )
        day.sessions.forEach { session ->
            HistorySessionCard(
                session = session,
                busy = busySessionId != null,
                onExerciseClick = onExerciseClick,
                onRefresh = { onRefresh(session.id) },
                onDelete = { onDelete(session.id) },
            )
        }
    }
}

@Composable
private fun HistorySessionCard(
    session: HistorySession,
    busy: Boolean,
    onExerciseClick: (String) -> Unit,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                session.title ?: "Тренировка",
                style = MaterialTheme.typography.titleMedium,
            )
            session.exercises.forEach { exercise ->
                Text(
                    text = exercise.name,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable {
                        onExerciseClick(exercise.exerciseId)
                    },
                )
            }
            if (session.sourceType == PerformanceSource.HEVY) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRefresh, enabled = !busy) {
                        Text("Обновить")
                    }
                    TextButton(onClick = onDelete, enabled = !busy) {
                        Text("Удалить локально")
                    }
                }
            }
        }
    }
}

@Composable
private fun DeleteConfirmation(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Удалить локальные данные?") },
        text = {
            Text(
                "Выполнения этой тренировки будут удалены. Техническая отметка " +
                    "останется и предотвратит автоматический повторный импорт.",
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Удалить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

private val DATE_FORMATTER = DateTimeFormatter.ofPattern(
    "d MMMM yyyy",
    Locale.forLanguageTag("ru"),
)
