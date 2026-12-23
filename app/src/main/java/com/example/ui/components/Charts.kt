package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ChartAmber
import com.example.ui.theme.ChartEmerald
import com.example.ui.theme.ChartIndigo
import java.util.Locale
import com.example.ui.theme.ChartRose
import com.example.ui.theme.ChartSky
import com.example.ui.theme.ChartViolet
import com.example.ui.theme.MainText
import com.example.ui.theme.PrimaryIndigoSoft
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SurfaceSubtle
import com.example.utils.Formatters
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sqrt

data class ChartSlice(
    val label: String,
    val amount: Double,
    val color: Color
)

val TravelChartPalette = listOf(
    ChartIndigo,
    ChartEmerald,
    ChartAmber,
    ChartSky,
    ChartRose,
    ChartViolet
)

@Composable
fun InteractiveDonutChart(
    slices: List<ChartSlice>,
    modifier: Modifier = Modifier
) {
    val nonZero = remember(slices) { slices.filter { it.amount > 0.0 } }
    val total = remember(nonZero) { nonZero.sumOf { it.amount } }
    var selectedIndex by remember(nonZero) { mutableIntStateOf(-1) }

    if (nonZero.isEmpty() || total <= 0.0) {
        Text(
            text = "No approved expenses yet to chart.",
            style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText),
            modifier = Modifier.padding(vertical = 12.dp)
        )
        return
    }

    val selected = nonZero.getOrNull(selectedIndex)
    val sweepAngles = remember(nonZero, total) {
        nonZero.map { ((it.amount / total) * 360.0).toFloat() }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(200.dp)
                .semantics { contentDescription = "Expense category distribution chart" },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(190.dp)
                    .pointerInput(sweepAngles) {
                        detectTapGestures { offset ->
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val dx = offset.x - center.x
                            val dy = offset.y - center.y
                            val distance = sqrt(dx * dx + dy * dy)
                            val outerRadius = min(size.width, size.height) / 2f
                            if (distance in (outerRadius * 0.42f)..outerRadius) {
                                var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                                if (angle < 0f) angle += 360f
                                var cursor = 0f
                                var tapped = -1
                                sweepAngles.forEachIndexed { idx, sweep ->
                                    if (angle >= cursor && angle < cursor + sweep) {
                                        tapped = idx
                                    }
                                    cursor += sweep
                                }
                                selectedIndex = if (selectedIndex == tapped) -1 else tapped
                            } else {
                                selectedIndex = -1
                            }
                        }
                    }
            ) {
                val baseStroke = 26.dp.toPx()
                val selectedStroke = 32.dp.toPx()
                val pad = selectedStroke / 2f + 4.dp.toPx()
                val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                val topLeft = Offset(pad, pad)

                var startAngle = -90f
                nonZero.forEachIndexed { index, slice ->
                    val sweep = sweepAngles[index]
                    val isSelected = index == selectedIndex
                    val strokeW = if (isSelected) selectedStroke else baseStroke
                    drawArc(
                        color = if (selectedIndex == -1 || isSelected) slice.color else slice.color.copy(alpha = 0.35f),
                        startAngle = startAngle,
                        sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                    )
                    startAngle += sweep
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = selected?.label ?: "Total Spend",
                    style = MaterialTheme.typography.labelSmall.copy(color = SecondaryText),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = Formatters.formatCompactAmount(selected?.amount ?: total),
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = MainText,
                        fontWeight = FontWeight.Bold
                    )
                )
                if (selected != null) {
                    val pct = (selected.amount / total) * 100.0
                    Text(
                        text = String.format(Locale.getDefault(), "%.1f%%", pct),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = selected.color,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            nonZero.forEachIndexed { index, slice ->
                val pct = (slice.amount / total) * 100.0
                val isSelected = index == selectedIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) PrimaryIndigoSoft else Color.Transparent)
                        .clickable {
                            selectedIndex = if (isSelected) -1 else index
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(slice.color)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MainText,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${Formatters.formatCurrency(slice.amount)} (${String.format(Locale.getDefault(), "%.0f%%", pct)})",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (isSelected) slice.color else SecondaryText,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun InteractiveHorizontalBarChart(
    items: List<ChartSlice>,
    modifier: Modifier = Modifier
) {
    val maxVal = remember(items) { items.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0 }
    if (items.isEmpty()) {
        Text(
            text = "No member spending data available yet.",
            style = MaterialTheme.typography.bodyMedium.copy(color = SecondaryText),
            modifier = Modifier.padding(vertical = 8.dp)
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items.forEach { item ->
            val targetFraction = (item.amount / maxVal).toFloat().coerceIn(0f, 1f)
            val animatedFraction by animateFloatAsState(
                targetValue = targetFraction,
                animationSpec = tween(durationMillis = 450),
                label = "bar_fraction_${item.label}"
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MainText,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = Formatters.formatCurrency(item.amount),
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = MainText,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(SurfaceSubtle)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedFraction.coerceAtLeast(0.03f))
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(item.color)
                    )
                }
            }
        }
    }
}
