package com.par9uet.jm.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private data class PieSlice(
    val label: String,
    val weight: Float,
    val percentage: Float,
    val color: Color,
)

private data class PieLabelAnchor(
    val slice: PieSlice,
    val edge: Offset,
    val elbow: Offset,
    val rightSide: Boolean,
)

@Composable
fun ReadingPreferencePieChart(
    tags: List<String>,
    weights: Map<String, Float>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
) {
    val annotationRowsPerSide = ceil((tags.size + 1) / 2f).toInt().coerceAtLeast(1)
    val chartHeight: Dp = maxOf(
        300.dp,
        22.dp * annotationRowsPerSide.toFloat() + 96.dp,
    )

    Canvas(modifier = modifier.fillMaxWidth().height(chartHeight)) {
        val normalizedWeights = tags.map { tag ->
            tag to (weights.entries.firstOrNull { it.key.equals(tag, ignoreCase = true) }?.value ?: 0f)
        }
        val visibleTotal = normalizedWeights.sumOf { it.second.toDouble() }.toFloat()
        val remainder = (1f - visibleTotal).coerceAtLeast(0f)
        val minimumGeometryWeight = 0.00001f
        val rawSlices = buildList {
            normalizedWeights.forEachIndexed { index, (tag, weight) ->
                add(
                    Triple(
                        tag,
                        weight.coerceAtLeast(minimumGeometryWeight),
                        colors[index % colors.size],
                    )
                )
            }
            if (remainder > 0.00001f || tags.isEmpty()) {
                add(Triple("其他", remainder.coerceAtLeast(minimumGeometryWeight), colors[4 % colors.size]))
            }
        }.ifEmpty {
            listOf(Triple("", 1f, colors.first().copy(alpha = 0.35f)))
        }
        val geometryTotal = rawSlices.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(0.00001f)
        val slices = rawSlices.map { (label, geometryWeight, color) ->
            val actualWeight = if (label == "其他") remainder else {
                normalizedWeights.firstOrNull { it.first == label }?.second ?: 0f
            }
            PieSlice(
                label = label,
                weight = geometryWeight / geometryTotal,
                percentage = actualWeight,
                color = color,
            )
        }

        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width * 0.18f, 84.dp.toPx())
        val textSize = 9.sp.toPx()
        val sideMargin = 5.dp.toPx()
        val labelInset = 8.dp.toPx()
        val laneTop = 16.dp.toPx()
        val laneBottom = size.height - 16.dp.toPx()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = textSize
        }

        var startAngle = -90f
        val anchors = slices.map { slice ->
            val sweep = slice.weight * 360f
            val middle = Math.toRadians((startAngle + sweep / 2f).toDouble())
            val dx = cos(middle).toFloat()
            val dy = sin(middle).toFloat()
            val edge = Offset(center.x + dx * radius, center.y + dy * radius)
            val elbow = Offset(center.x + dx * (radius + labelInset), center.y + dy * (radius + labelInset))
            startAngle += sweep
            PieLabelAnchor(slice, edge, elbow, dx >= 0f)
        }

        var drawAngle = -90f
        slices.forEach { slice ->
            val sweep = slice.weight * 360f
            drawArc(
                color = slice.color,
                startAngle = drawAngle,
                sweepAngle = sweep,
                useCenter = true,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
            )
            drawAngle += sweep
        }

        val left = anchors.filterNot { it.rightSide }.sortedBy { it.elbow.y }
        val right = anchors.filter { it.rightSide }.sortedBy { it.elbow.y }
        fun drawSide(items: List<PieLabelAnchor>, rightSide: Boolean) {
            val laneSpacing = if (items.size <= 1) 0f else (laneBottom - laneTop) / (items.size - 1)
            items.forEachIndexed { index, anchor ->
                val laneY = if (items.size <= 1) center.y
                else laneTop + index * laneSpacing
                val endX = if (rightSide) size.width - sideMargin else sideMargin
                val textX = if (rightSide) endX else endX
                val maxTextWidth = if (rightSide) {
                    endX - (center.x + radius + labelInset + 4.dp.toPx())
                } else {
                    center.x - radius - labelInset - 4.dp.toPx() - endX
                }.coerceAtLeast(16.dp.toPx())
                val percentageLabel = "${(anchor.slice.percentage * 100f).toInt()}%"
                var tagLabel = anchor.slice.label
                while (tagLabel.isNotEmpty() &&
                    textPaint.measureText("$tagLabel $percentageLabel") > maxTextWidth
                ) {
                    tagLabel = tagLabel.dropLast(1)
                }
                val displayLabel = "${tagLabel.takeIf(String::isNotEmpty)?.plus("…").orEmpty()} $percentageLabel"

                drawLine(
                    color = anchor.slice.color,
                    start = anchor.edge,
                    end = anchor.elbow,
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = anchor.slice.color,
                    start = anchor.elbow,
                    end = Offset(anchor.elbow.x, laneY),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = anchor.slice.color,
                    start = Offset(anchor.elbow.x, laneY),
                    end = Offset(endX, laneY),
                    strokeWidth = 1.dp.toPx(),
                )
                drawIntoCanvas { canvas ->
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = anchor.slice.color.toArgb()
                        this.textSize = textSize
                        textAlign = if (rightSide) Paint.Align.RIGHT else Paint.Align.LEFT
                    }
                    canvas.nativeCanvas.drawText(
                        displayLabel,
                        textX,
                        laneY - paint.textSize * 0.35f,
                        paint,
                    )
                }
            }
        }

        drawSide(left, rightSide = false)
        drawSide(right, rightSide = true)
    }
}
