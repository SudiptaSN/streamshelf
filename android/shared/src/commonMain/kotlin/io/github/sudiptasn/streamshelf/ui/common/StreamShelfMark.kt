package io.github.sudiptasn.streamshelf.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure vector StreamShelf brand mark styled in the Rosey AMOLED palette,
 * matching `ic_launcher_foreground.xml` and `docs/images/logo.svg`.
 */
@Composable
fun StreamShelfMark(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    withTile: Boolean = true,
) {
    Canvas(modifier.size(size)) {
        val scale = this.size.minDimension / 108f
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            if (withTile) {
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF24141D), Color(0xFF090508), Color(0xFF000000)),
                        center = Offset(54f, 46f),
                        radius = 72f,
                    ),
                    size = Size(108f, 108f),
                    cornerRadius = CornerRadius(24f, 24f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x40FF8CB3), Color(0x243B1525), Color.Transparent),
                        center = Offset(54f, 52f),
                        radius = 36f,
                    ),
                    radius = 36f,
                    center = Offset(54f, 54f),
                )
            }

            // Back upper shelf bar
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0x57B58FFF), Color(0x57FF8CB3)),
                    start = Offset(28f, 31f),
                    end = Offset(80f, 43f),
                ),
                topLeft = Offset(28f, 31f),
                size = Size(52f, 12f),
                cornerRadius = CornerRadius(4f, 4f),
            )

            // Left media spine resting on shelf
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xE6D8B4FF), Color(0xE6B58FFF)),
                    start = Offset(28f, 45f),
                    end = Offset(40f, 65f),
                ),
                topLeft = Offset(28f, 45f),
                size = Size(12f, 20f),
                cornerRadius = CornerRadius(2.5f, 2.5f),
            )

            // Crisp rounded play glyph resting on the shelf
            val playPath = Path().apply {
                moveTo(46.5f, 38.8f)
                cubicTo(46.5f, 36.2f, 49.35f, 34.6f, 51.57f, 35.96f)
                lineTo(70.97f, 47.86f)
                cubicTo(73.09f, 49.16f, 73.09f, 52.24f, 70.97f, 53.54f)
                lineTo(51.57f, 65.44f)
                cubicTo(49.35f, 66.8f, 46.5f, 65.2f, 46.5f, 62.6f)
                close()
            }
            drawPath(
                path = playPath,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White, Color(0xFFFFE6EF), Color(0xFFFF99B8)),
                    start = Offset(46f, 35f),
                    end = Offset(72f, 66f),
                ),
            )

            // Main shelf tray bar
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFF7BA3), Color(0xFFFF8CB3), Color(0xFFFFB3CC)),
                    start = Offset(23f, 72f),
                    end = Offset(85f, 72f),
                ),
                topLeft = Offset(23f, 67f),
                size = Size(62f, 11f),
                cornerRadius = CornerRadius(5f, 5f),
            )

            // Lower shelf accent bar
            drawRoundRect(
                color = Color(0x7AFF8CB3),
                topLeft = Offset(36f, 81f),
                size = Size(36f, 4.5f),
                cornerRadius = CornerRadius(2f, 2f),
            )
        }
    }
}
