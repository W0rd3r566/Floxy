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

internal enum class Icon { DASHBOARD, POWER, SERVERS, SETTINGS, PLUS, MORE, LEFT, RIGHT, DOWN, UP, QR, CAMERA, CHECK, STAR, PALETTE, ROUTE, REFRESH }

@Composable
internal fun Glyph(icon: Icon, size: Dp = 24.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val unit = this.size.width / 24f
        scale(unit, unit, pivot = Offset.Zero) {
            val stroke = Stroke(1.8f, cap = StrokeCap.Round)
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(color, Offset(x1, y1), Offset(x2, y2), 1.8f, StrokeCap.Round)
            when (icon) {
                Icon.DASHBOARD -> {
                    drawRoundRect(color, Offset(3f, 4f), Size(18f, 16f), CornerRadius(3f), style = stroke)
                    line(6f, 13f, 9f, 13f)
                    line(9f, 13f, 11f, 9f)
                    line(11f, 9f, 14f, 15f)
                    line(14f, 15f, 16f, 12f)
                    line(16f, 12f, 18f, 12f)
                }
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
                Icon.LEFT, Icon.RIGHT -> {
                    val center = if (icon == Icon.RIGHT) 15f else 9f
                    val outer = 24f - center
                    line(outer, 6f, center, 12f)
                    line(center, 12f, outer, 18f)
                }
                Icon.CHECK -> {
                    line(5f, 12f, 10f, 17f)
                    line(10f, 17f, 19f, 7f)
                }
                Icon.STAR -> {
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(12f, 2.5f)
                        lineTo(15f, 9f)
                        lineTo(22f, 10f)
                        lineTo(17f, 15f)
                        lineTo(18f, 22f)
                        lineTo(12f, 18.5f)
                        lineTo(6f, 22f)
                        lineTo(7f, 15f)
                        lineTo(2f, 10f)
                        lineTo(9f, 9f)
                        close()
                    }
                    drawPath(path, color, style = stroke)
                }
                Icon.PALETTE -> {
                    drawCircle(color, 9f, Offset(12f, 12f), style = stroke)
                    for ((x, y) in listOf(8f to 9f, 15f to 7f, 16f to 15f)) drawCircle(color, 1.5f, Offset(x, y))
                }
                Icon.ROUTE -> {
                    drawCircle(color, 2f, Offset(6f, 6f), style = stroke)
                    drawCircle(color, 2f, Offset(18f, 6f), style = stroke)
                    drawCircle(color, 2f, Offset(12f, 18f), style = stroke)
                    line(6f, 10f, 6f, 12f)
                    line(18f, 10f, 18f, 12f)
                    line(6f, 12f, 18f, 12f)
                    line(12f, 12f, 12f, 16f)
                }
                Icon.REFRESH -> {
                    drawArc(color, 0f, 308f, false, Offset(4f, 4f), Size(16f, 16f), style = stroke)
                    line(20f, 3f, 20f, 9f)
                    line(20f, 9f, 14f, 9f)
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
