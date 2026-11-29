package dev.floxy.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class Icon { POWER, SERVERS, SETTINGS, PLUS, MORE, RIGHT, DOWN, UP, QR, CAMERA }

@Composable
internal fun Glyph(icon: Icon, size: Dp = 24.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val unit = this.size.width / 24f
        scale(unit, unit, pivot = Offset.Zero) {
            val stroke = Stroke(1.8f, cap = StrokeCap.Round)
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(color, Offset(x1, y1), Offset(x2, y2), 1.8f, StrokeCap.Round)
            when (icon) {
                Icon.POWER -> {
                    drawArc(color, -47f, 274f, false, Offset(4f, 4f), Size(16f, 16f), style = stroke)
                    line(12f, 2f, 12f, 11f)
                }
                Icon.SERVERS -> {
                    for (y in listOf(4f, 13f)) {
                        drawRoundRect(color, Offset(3f, y), Size(18f, 7f), CornerRadius(2f), style = stroke)
                        drawCircle(color, 1.1f, Offset(7f, y + 3.5f))
                        line(12f, y + 3.5f, 17f, y + 3.5f)
                    }
                }
                Icon.SETTINGS -> {
                    line(3f, 6f, 21f, 6f)
                    line(3f, 12f, 21f, 12f)
                    line(3f, 18f, 21f, 18f)
                    for ((x, y) in listOf(8f to 6f, 16f to 12f, 10f to 18f)) {
                        line(x, y - 2.6f, x, y + 2.6f)
                    }
                }
                Icon.PLUS -> {
                    line(12f, 5f, 12f, 19f)
                    line(5f, 12f, 19f, 12f)
                }
                Icon.MORE -> for (y in listOf(5f, 12f, 19f)) drawCircle(color, 1.5f, Offset(12f, y))
                Icon.RIGHT -> {
                    line(9f, 6f, 15f, 12f)
                    line(15f, 12f, 9f, 18f)
                }
                Icon.UP, Icon.DOWN -> {
                    val y = if (icon == Icon.UP) 5f else 19f
                    val inner = if (icon == Icon.UP) 10f else 14f
                    line(12f, 5f, 12f, 19f)
                    line(7f, inner, 12f, y)
                    line(17f, inner, 12f, y)
                }
                Icon.QR -> {
                    for ((x, y) in listOf(3f to 3f, 15f to 3f, 3f to 15f)) {
                        drawRoundRect(color, Offset(x, y), Size(6f, 6f), CornerRadius(1f), style = stroke)
                    }
                    line(15f, 15f, 18f, 15f)
                    line(15f, 15f, 15f, 18f)
                    line(19f, 21f, 21f, 21f)
                    line(21f, 19f, 21f, 21f)
                }
                Icon.CAMERA -> {
                    drawRoundRect(color, Offset(3f, 6f), Size(18f, 14f), CornerRadius(2f), style = stroke)
                    drawCircle(color, 3.3f, Offset(12f, 13f), style = stroke)
                    line(8f, 4f, 15f, 4f)
                }
            }
        }
    }
}
