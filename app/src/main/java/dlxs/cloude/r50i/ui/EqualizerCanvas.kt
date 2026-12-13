package dlxs.cloude.r50i.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dlxs.cloude.r50i.data.EqPresetStore
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive 8-band EQ curve + vertical drag sliders (-60..+60 tenths of dB).
 */
@Composable
fun EqualizerCanvas(
    gains: List<Byte>,
    enabled: Boolean,
    onGainsPreview: (List<Byte>) -> Unit,
    onGainsCommit: (List<Byte>) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSoundcorePalette.current
    val currentGains by rememberUpdatedState(
        if (gains.size == 8) gains else List(8) { gains.getOrElse(it) { 0 } }
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "+6.0 dB",
                style = TabularMonoStyle.copy(fontSize = 10.sp),
                color = palette.textSecondary
            )
            Text(
                text = "0.0 dB",
                style = TabularMonoStyle.copy(fontSize = 10.sp),
                color = palette.textSecondary
            )
            Text(
                text = "-6.0 dB",
                style = TabularMonoStyle.copy(fontSize = 10.sp),
                color = palette.textSecondary
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val bandIdx = ((offset.x / size.width) * 8f)
                            .toInt()
                            .coerceIn(0, 7)
                        val padY = 14.dp.toPx()
                        val usableH = (size.height - padY * 2).coerceAtLeast(1f)
                        val norm = (1f - ((offset.y - padY) / usableH)).coerceIn(0f, 1f)
                        val newGain = (((norm * 120f) - 60f) / 5f).roundToInt() * 5
                        val updated = currentGains.toMutableList()
                        updated[bandIdx] = newGain.coerceIn(-60, 60).toByte()
                        onGainsPreview(updated)
                        onGainsCommit(updated)
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    var activeBand = -1
                    detectDragGestures(
                        onDragStart = { start ->
                            activeBand = ((start.x / size.width) * 8f)
                                .toInt()
                                .coerceIn(0, 7)
                        },
                        onDragEnd = {
                            if (activeBand in 0..7) {
                                onGainsCommit(currentGains)
                            }
                            activeBand = -1
                        },
                        onDragCancel = {
                            activeBand = -1
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val bandIdx = if (activeBand in 0..7) activeBand else {
                                ((change.position.x / size.width) * 8f).toInt().coerceIn(0, 7)
                            }
                            val padY = 14.dp.toPx()
                            val usableH = (size.height - padY * 2).coerceAtLeast(1f)
                            val norm = (1f - ((change.position.y - padY) / usableH)).coerceIn(0f, 1f)
                            val newGain = (((norm * 120f) - 60f)).roundToInt().coerceIn(-60, 60)
                            val updated = currentGains.toMutableList()
                            updated[bandIdx] = newGain.toByte()
                            onGainsPreview(updated)
                        }
                    )
                }
        ) {
            val padY = 14.dp.toPx()
            val usableH = size.height - padY * 2
            val zeroY = padY + usableH * 0.5f
            val colW = size.width / 8f

            // Reference gridlines (+6, 0, -6 dB)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            drawLine(
                color = palette.border,
                start = Offset(0f, padY),
                end = Offset(size.width, padY),
                strokeWidth = 1f,
                pathEffect = dashEffect
            )
            drawLine(
                color = palette.border.copy(alpha = 0.9f),
                start = Offset(0f, zeroY),
                end = Offset(size.width, zeroY),
                strokeWidth = 1.5f
            )
            drawLine(
                color = palette.border,
                start = Offset(0f, size.height - padY),
                end = Offset(size.width, size.height - padY),
                strokeWidth = 1f,
                pathEffect = dashEffect
            )

            val points = currentGains.mapIndexed { idx, gain ->
                val x = colW * idx + colW / 2f
                val norm = (gain.toFloat() + 60f) / 120f
                val y = padY + usableH * (1f - norm)
                Offset(x, y)
            }

            // Vertical slider rails & active bars
            points.forEach { pt ->
                drawLine(
                    color = palette.border,
                    start = Offset(pt.x, padY),
                    end = Offset(pt.x, size.height - padY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = palette.accent.copy(alpha = if (enabled) 0.45f else 0.25f),
                    start = Offset(pt.x, zeroY),
                    end = pt,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Smooth cubic curve through all 8 band points
            if (points.size == 8) {
                val curvePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 0 until points.lastIndex) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val midX = (p0.x + p1.x) / 2f
                        cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(curvePath)
                    lineTo(points.last().x, zeroY)
                    lineTo(points.first().x, zeroY)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            palette.accent.copy(alpha = 0.16f),
                            palette.accent.copy(alpha = 0.02f)
                        ),
                        startY = padY,
                        endY = size.height - padY
                    )
                )

                drawPath(
                    path = curvePath,
                    color = palette.accent.copy(alpha = if (enabled) 1f else 0.45f),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Band thumb nodes
            points.forEach { pt ->
                drawCircle(
                    color = palette.surfaceElevated,
                    radius = 5.5.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = palette.accent.copy(alpha = if (enabled) 1f else 0.45f),
                    radius = 4.dp.toPx(),
                    center = pt
                )
            }
        }

        // Band gain & frequency labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            EqPresetStore.bandLabels.forEachIndexed { idx, freq ->
                val gainDb = currentGains.getOrElse(idx) { 0 }.toFloat() / 10f
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = String.format(Locale.US, "%+.1f", gainDb),
                        style = TabularMonoStyle.copy(fontSize = 10.sp),
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = freq,
                        style = TabularMonoStyle.copy(fontSize = 9.sp),
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
