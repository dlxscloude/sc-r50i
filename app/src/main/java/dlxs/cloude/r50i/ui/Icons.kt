package dlxs.cloude.r50i.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object AppIcons {
    val Bluetooth: ImageVector by lazy {
        ImageVector.Builder(
            name = "Bluetooth",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 6.5f)
                lineTo(17.5f, 17.5f)
                lineTo(12f, 22f)
                lineTo(12f, 2f)
                lineTo(17.5f, 6.5f)
                lineTo(6.5f, 17.5f)
            }
        }.build()
    }

    val Refresh: ImageVector by lazy {
        ImageVector.Builder(
            name = "Refresh",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 12f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.6f, 6.3f)
                moveTo(20f, 4f)
                lineTo(20f, 8f)
                lineTo(16f, 8f)
            }
        }.build()
    }

    val Bell: ImageVector by lazy {
        ImageVector.Builder(
            name = "Bell",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(18f, 8f)
                arcTo(6f, 6f, 0f, isMoreThanHalf = false, isPositiveArc = false, 6f, 8f)
                curveTo(6f, 15f, 3f, 17f, 3f, 17f)
                lineTo(21f, 17f)
                curveTo(21f, 17f, 18f, 15f, 18f, 8f)
                moveTo(13.73f, 21f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 10.27f, 21f)
            }
        }.build()
    }

    val Equalizer: ImageVector by lazy {
        ImageVector.Builder(
            name = "Eq",
            defaultWidth = 18.dp,
            defaultHeight = 18.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 21f); lineTo(4f, 14f)
                moveTo(4f, 10f); lineTo(4f, 3f)
                moveTo(12f, 21f); lineTo(12f, 12f)
                moveTo(12f, 8f); lineTo(12f, 3f)
                moveTo(20f, 21f); lineTo(20f, 16f)
                moveTo(20f, 12f); lineTo(20f, 3f)
                moveTo(2f, 14f); lineTo(6f, 14f)
                moveTo(10f, 8f); lineTo(14f, 8f)
                moveTo(18f, 16f); lineTo(22f, 16f)
            }
        }.build()
    }

    val ChevronDown: ImageVector by lazy {
        ImageVector.Builder(
            name = "ChevronDown",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 9f)
                lineTo(12f, 15f)
                lineTo(18f, 9f)
            }
        }.build()
    }
}

/**
 * Monochrome R50i L/R earbud vector graphic drawn purely with Canvas primitives.
 */
@Composable
fun EarbudsGraphic(
    leftConnected: Boolean,
    rightConnected: Boolean,
    leftRinging: Boolean,
    rightRinging: Boolean,
    primaryColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokePx = 2.2f * density

        fun drawBud(cx: Float, isLeft: Boolean, active: Boolean, ringing: Boolean) {
            val ink = if (active) primaryColor else mutedColor.copy(alpha = 0.4f)
            val sign = if (isLeft) -1f else 1f
            val headCy = h * 0.34f
            val stemW = w * 0.105f
            val stemH = h * 0.42f

            // Ring indicator waves
            if (ringing) {
                val ringStroke = Stroke(width = 1.6f * density, cap = StrokeCap.Round)
                drawArc(
                    color = primaryColor,
                    startAngle = if (isLeft) 135f else -45f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(cx - w * 0.22f, headCy - w * 0.22f),
                    size = Size(w * 0.44f, w * 0.44f),
                    style = ringStroke
                )
            }

            // Stem
            val stemLeft = cx - stemW / 2f + sign * (w * 0.02f)
            val stemTop = headCy + h * 0.06f
            drawRoundRect(
                color = ink,
                topLeft = Offset(stemLeft, stemTop),
                size = Size(stemW, stemH),
                cornerRadius = CornerRadius(stemW * 0.45f, stemW * 0.45f),
                style = Stroke(width = strokePx)
            )

            // Earbud housing capsule
            val headW = w * 0.22f
            val headH = h * 0.28f
            val headCenter = Offset(cx + sign * w * 0.045f, headCy)
            rotate(degrees = sign * 24f, pivot = headCenter) {
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(headCenter.x - headW / 2f, headCenter.y - headH / 2f),
                    size = Size(headW, headH),
                    cornerRadius = CornerRadius(headW * 0.48f, headW * 0.48f),
                    style = Stroke(width = strokePx)
                )
                // Inner accent dot / mic mesh
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(
                        headCenter.x - headW * 0.14f,
                        headCenter.y - headH * 0.18f
                    ),
                    size = Size(headW * 0.28f, headH * 0.16f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }

            // Nozzle / ear tip
            val tipCenter = Offset(cx - sign * w * 0.065f, headCy + h * 0.03f)
            val tipPath = Path().apply {
                addOval(
                    androidx.compose.ui.geometry.Rect(
                        tipCenter.x - w * 0.038f,
                        tipCenter.y - h * 0.075f,
                        tipCenter.x + w * 0.038f,
                        tipCenter.y + h * 0.075f
                    )
                )
            }
            rotate(degrees = -sign * 22f, pivot = tipCenter) {
                drawPath(path = tipPath, color = ink)
            }
        }

        drawBud(cx = w * 0.30f, isLeft = true, active = leftConnected, ringing = leftRinging)
        drawBud(cx = w * 0.70f, isLeft = false, active = rightConnected, ringing = rightRinging)
    }
}
