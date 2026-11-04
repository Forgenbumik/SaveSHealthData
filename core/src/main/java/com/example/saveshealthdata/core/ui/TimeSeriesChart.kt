package com.example.saveshealthdata.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

data class ChartPoint(val timeMillis: Long, val value: Float)

/** Scatter plot: does not invent measurements between points or connect recording gaps. */
@Composable
fun TimeSeriesChart(points: List<ChartPoint>, unit: String, modifier: Modifier = Modifier) {
    val valid = remember(points) { points.filter { it.value.isFinite() }.sortedBy { it.timeMillis } }
    if (valid.isEmpty()) {
        Text("Нет измерений для графика")
        return
    }
    val min = valid.minOf { it.value }
    val max = valid.maxOf { it.value }
    val start = valid.first().timeMillis
    val timeSpan = (valid.last().timeMillis - start).coerceAtLeast(1)
    val color = MaterialTheme.colorScheme.primary
    val axisColor = MaterialTheme.colorScheme.outline
    Column(modifier) {
        Text("${min.toInt()}–${max.toInt()} $unit • ${valid.size} измерений")
        Canvas(Modifier.fillMaxWidth().height(140.dp).semantics {
            contentDescription = "График: минимум $min, максимум $max $unit. Время по горизонтали."
        }) {
            val inset = 6.dp.toPx()
            val w = (size.width - 2 * inset).coerceAtLeast(1f)
            val h = (size.height - 2 * inset).coerceAtLeast(1f)
            drawLine(axisColor, Offset(inset, inset + h), Offset(inset + w, inset + h))
            valid.forEach { point ->
                val x = inset + ((point.timeMillis - start).toDouble() / timeSpan).toFloat() * w
                val fraction = if (max == min) 0.5f else (point.value - min) / (max - min)
                drawCircle(color, 2.dp.toPx(), Offset(x, inset + h * (1 - fraction)))
            }
        }
        Text("Время от начала журнала: 0–${timeSpan / 60_000} мин", style = MaterialTheme.typography.bodySmall)
    }
}
