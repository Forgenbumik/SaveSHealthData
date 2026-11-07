package com.example.saveshealthdata.features.exercises.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.saveshealthdata.features.exercises.domain.model.ExercisePerformance
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSet
import com.example.saveshealthdata.features.exercises.domain.model.PerformanceSetType
import com.example.saveshealthdata.features.exercises.domain.usecase.ExerciseAnalytics
import com.example.saveshealthdata.features.exercises.domain.usecase.ExerciseMetric
import com.example.saveshealthdata.features.exercises.domain.usecase.ExercisePeriod
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import org.koin.androidx.compose.koinViewModel

@Composable
fun ExerciseDetailsScreen(
    onBack: () -> Unit,
    viewModel: ExerciseDetailsViewModel = koinViewModel(),
) {
    ExerciseDetailsContent(
        state = viewModel.state.collectAsStateWithLifecycle().value,
        onMetricChange = viewModel::selectMetric,
        onPeriodChange = viewModel::selectPeriod,
        onPerformanceClick = viewModel::selectPerformance,
        onBack = onBack,
    )
}

@Composable
fun ExerciseDetailsContent(
    state: ExerciseDetailsUiState,
    onMetricChange: (ExerciseMetric) -> Unit,
    onPeriodChange: (ExercisePeriod) -> Unit,
    onPerformanceClick: (String) -> Unit,
    onBack: () -> Unit,
) {
    when {
        state.loading -> StatusContent("Загрузка…", onBack)
        state.error -> StatusContent("Не удалось прочитать локальные данные.", onBack)
        state.notFound -> StatusContent("Упражнение не найдено.", onBack)
        state.analytics != null -> ExerciseDetails(
            analytics = state.analytics,
            selectedPerformance = state.selectedPerformance,
            onMetricChange = onMetricChange,
            onPeriodChange = onPeriodChange,
            onPerformanceClick = onPerformanceClick,
            onBack = onBack,
        )
    }
}

@Composable
private fun StatusContent(message: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(message)
        Button(onClick = onBack) { Text("Назад") }
    }
}

@Composable
private fun ExerciseDetails(
    analytics: ExerciseAnalytics,
    selectedPerformance: ExercisePerformance?,
    onMetricChange: (ExerciseMetric) -> Unit,
    onPeriodChange: (ExercisePeriod) -> Unit,
    onPerformanceClick: (String) -> Unit,
    onBack: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Button(onClick = onBack) { Text("Назад") }
        }
        item {
            Text(
                analytics.exercise.name,
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        item {
            MetricSelector(analytics.metric, onMetricChange)
        }
        item {
            PeriodSelector(analytics.period, onPeriodChange)
        }
        item {
            Text(
                "Разминочные подходы исключены. Рабочие, отказные и " +
                    "исторические подходы неизвестного типа учитываются.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        item {
            MetricChart(analytics)
        }
        item {
            Text("Последние выполнения", style = MaterialTheme.typography.titleLarge)
        }
        items(
            analytics.exercise.performances.take(20),
            key = { it.id },
        ) { performance ->
            PerformanceCard(
                performance = performance,
                selected = performance.id == selectedPerformance?.id,
                onClick = { onPerformanceClick(performance.id) },
            )
        }
        selectedPerformance?.let { performance ->
            item {
                Text("Подходы выбранного выполнения")
            }
            items(performance.sets, key = { it.order }) { set ->
                SetCard(set)
            }
        }
    }
}

@Composable
private fun MetricSelector(
    selected: ExerciseMetric,
    onChange: (ExerciseMetric) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ExerciseMetric.entries) { metric ->
            FilterChip(
                selected = selected == metric,
                onClick = { onChange(metric) },
                label = { Text(metric.label()) },
            )
        }
    }
}

@Composable
private fun PeriodSelector(
    selected: ExercisePeriod,
    onChange: (ExercisePeriod) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ExercisePeriod.entries) { period ->
            FilterChip(
                selected = selected == period,
                onClick = { onChange(period) },
                label = { Text(period.label()) },
            )
        }
    }
}

@Composable
private fun MetricChart(analytics: ExerciseAnalytics) {
    val points = analytics.points
    if (points.isEmpty()) {
        Text("За выбранный период нет данных для этой метрики.")
        return
    }
    val color = MaterialTheme.colorScheme.primary
    val min = points.minOf { it.value }
    val max = points.maxOf { it.value }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${analytics.metric.label()}: ${formatValue(min)} — ${formatValue(max)}")
        Canvas(
            modifier = Modifier.fillMaxWidth().height(220.dp),
        ) {
            val horizontalPadding = 16.dp.toPx()
            val verticalPadding = 16.dp.toPx()
            val chartWidth = size.width - horizontalPadding * 2
            val chartHeight = size.height - verticalPadding * 2
            val valueRange = (max - min).takeIf { it > 0.0 } ?: 1.0
            val offsets = points.mapIndexed { index, point ->
                val xRatio = if (points.size == 1) {
                    0.5f
                } else {
                    index.toFloat() / points.lastIndex
                }
                val yRatio = ((point.value - min) / valueRange).toFloat()
                Offset(
                    x = horizontalPadding + chartWidth * xRatio,
                    y = verticalPadding + chartHeight * (1f - yRatio),
                )
            }
            offsets.zipWithNext().forEach { (start, end) ->
                drawLine(
                    color = color,
                    start = start,
                    end = end,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            offsets.forEach { point ->
                drawCircle(color = color, radius = 5.dp.toPx(), center = point)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(points.first().performedOn.format(DATE_FORMATTER))
            Text(points.last().performedOn.format(DATE_FORMATTER))
        }
    }
}

@Composable
private fun PerformanceCard(
    performance: ExercisePerformance,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = if (selected) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            )
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(performance.performedOn.format(DATE_FORMATTER))
            Text("Подходов: ${performance.sets.size}")
        }
    }
}

@Composable
private fun SetCard(set: PerformanceSet) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = buildString {
                append("№${set.order + 1} · ${set.type.label()}")
                set.weightGrams?.let { append(" · ${formatWeight(it)} кг") }
                set.reps?.let { append(" · $it повт.") }
                set.seconds?.let { append(" · $it сек.") }
                set.distance?.let { append(" · $it") }
            },
            modifier = Modifier.padding(12.dp),
        )
    }
}

private fun ExerciseMetric.label(): String = when (this) {
    ExerciseMetric.MAX_WEIGHT -> "Макс. вес, кг"
    ExerciseMetric.VOLUME -> "Объём, кг·повт."
    ExerciseMetric.REPS -> "Повторения"
    ExerciseMetric.SETS -> "Подходы"
}

private fun ExercisePeriod.label(): String = when (this) {
    ExercisePeriod.THIRTY_DAYS -> "30 дней"
    ExercisePeriod.NINETY_DAYS -> "90 дней"
    ExercisePeriod.ONE_YEAR -> "Год"
    ExercisePeriod.ALL -> "Всё время"
}

private fun PerformanceSetType.label(): String = when (this) {
    PerformanceSetType.WARMUP -> "разминка"
    PerformanceSetType.WORKING -> "рабочий"
    PerformanceSetType.FAILURE -> "отказ"
    PerformanceSetType.UNKNOWN -> "тип неизвестен"
}

private fun formatWeight(grams: Long): String =
    BigDecimal.valueOf(grams, 3).stripTrailingZeros().toPlainString()

private fun formatValue(value: Double): String =
    BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()

private val DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy")
