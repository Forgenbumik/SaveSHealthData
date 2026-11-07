package com.example.saveshealthdata.features.exercises.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.saveshealthdata.features.exercises.domain.usecase.ExerciseResult
import com.example.saveshealthdata.features.exercises.domain.usecase.ExerciseSummary
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import org.koin.androidx.compose.koinViewModel

@Composable
fun ExercisesScreen(
    onExerciseClick: (String) -> Unit,
    onHistory: () -> Unit,
    onSync: () -> Unit,
    onHistoricalImport: () -> Unit,
    onDiagnostics: () -> Unit,
    viewModel: ExercisesViewModel = koinViewModel(),
) {
    ExercisesContent(
        state = viewModel.state.collectAsStateWithLifecycle().value,
        onQueryChange = viewModel::changeQuery,
        onExerciseClick = onExerciseClick,
        onHistory = onHistory,
        onSync = onSync,
        onHistoricalImport = onHistoricalImport,
        onDiagnostics = onDiagnostics,
    )
}

@Composable
fun ExercisesContent(
    state: ExercisesUiState,
    onQueryChange: (String) -> Unit,
    onExerciseClick: (String) -> Unit,
    onHistory: () -> Unit,
    onSync: () -> Unit,
    onHistoricalImport: () -> Unit,
    onDiagnostics: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Упражнения", style = MaterialTheme.typography.headlineMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = onSync) { Text("Синхронизация") }
            Button(onClick = onHistoricalImport) { Text("Импорт") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onHistory) { Text("История") }
            Button(onClick = onDiagnostics) { Text("Диагностика") }
        }
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            label = { Text("Поиск по названию") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        when {
            state.loading -> Text("Загрузка локальных данных…")
            state.error -> Text(
                "Не удалось прочитать локальные данные.",
                color = MaterialTheme.colorScheme.error,
            )
            state.exercises.isEmpty() -> Text(
                if (state.query.isBlank()) {
                    "Упражнений пока нет. Импортируйте историю или выполните синхронизацию."
                } else {
                    "По запросу ничего не найдено."
                },
            )
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.exercises, key = { it.id }) { exercise ->
                    ExerciseCard(exercise) {
                        onExerciseClick(exercise.id)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseCard(
    exercise: ExerciseSummary,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(exercise.name, style = MaterialTheme.typography.titleMedium)
            Text(
                "Последнее выполнение: " +
                    exercise.lastPerformedOn.format(DATE_FORMATTER),
            )
            Text("Выполнений: ${exercise.performanceCount}")
            Text(exercise.latestResult.label())
        }
    }
}

private fun ExerciseResult.label(): String {
    val weight = maxWeightGrams?.let(::formatWeight)
    return when {
        weight != null && repsAtMaxWeight != null ->
            "Последний результат: $weight кг × $repsAtMaxWeight"
        weight != null -> "Последний результат: $weight кг"
        totalReps != null -> "Последний результат: $totalReps повторений"
        else -> "Последний результат: $setCount подходов"
    }
}

private fun formatWeight(grams: Long): String =
    BigDecimal.valueOf(grams, 3).stripTrailingZeros().toPlainString()

private val DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy")
