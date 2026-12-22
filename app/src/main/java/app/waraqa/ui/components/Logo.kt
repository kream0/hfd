package app.waraqa.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import app.waraqa.ui.theme.P

/** The logo's two pages, in a box of 72 (the launcher's icon draws the same: tools/logo). */
private const val PAGE_LEFT = "M38.5,55C31,49.6 21.5,48.2 12.5,50V26.5C21.5,24.7 31,26.1 38.5,31.5z"
private const val PAGE_RIGHT = "M33.5,55C41,49.6 50.5,48.2 59.5,50V26.5C50.5,24.7 41,26.1 33.5,31.5z"

/** Cobalt and turquoise glass, as the voice's two panes in Recite are too. */
internal val COBALT = listOf(Color(0xFFA6C8FF), Color(0xFF2F6FE8), Color(0xFF113D9C))
internal val TURQUOISE = listOf(Color(0xFFD9FFFA), Color(0xFF4FD3C8), Color(0xFF138A84))

/** The app's mark: an open book of two glass pages, lit where they cross, the star risen above. */
@Composable
fun BookMark(size: Dp, modifier: Modifier = Modifier) {
    val dark = P.isDark
    val left = remember { PathParser().parsePathString(PAGE_LEFT).toPath() }
    val right = remember { PathParser().parsePathString(PAGE_RIGHT).toPath() }
    Canvas(modifier.size(size)) {
        // (The mark fills more of its room than in the icon, which keeps a margin around it.)
        scale(this.size.minDimension / 54f, pivot = Offset.Zero) {
            drawContext.transform.translate(-9f, -10.5f)
            book(left, right, dark)
        }
    }
}

private fun DrawScope.book(left: androidx.compose.ui.graphics.Path, right: androidx.compose.ui.graphics.Path, dark: Boolean) {
    val rim = Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.95f), 0.42f to Color.White.copy(alpha = 0.10f), 1f to Color.White.copy(alpha = 0.40f),
        start = Offset(12f, 25f), end = Offset(60f, 55f),
    )
    drawCircle(
        Brush.radialGradient(0f to Color.White.copy(alpha = 0.95f), 0.5f to Color(0x61DFFDF8), 1f to Color(0x00A9F3EA), center = Offset(36f, 24f), radius = 19f),
        19f, Offset(36f, 24f), alpha = 0.7f,
    )
    drawPath(left, Brush.linearGradient(0f to COBALT[0], 0.42f to COBALT[1], 1f to COBALT[2], start = Offset(12.5f, 25f), end = Offset(38.5f, 55f)), alpha = 0.94f)
    drawPath(right, Brush.linearGradient(0f to TURQUOISE[0], 0.48f to TURQUOISE[1], 1f to TURQUOISE[2], start = Offset(33.5f, 25f), end = Offset(59.5f, 55f)), alpha = 0.90f)
    clipPath(left) { drawPath(right, TURQUOISE[0], alpha = 0.75f) }
    drawPath(left, rim, style = Stroke(0.8f))
    drawPath(right, rim, style = Stroke(0.8f))
    drawPath(starPath(Offset(36f, 18.5f), 7f), if (dark) Color.White else TURQUOISE[2])
}

/** The voice while reciting aloud: the logo's two panes of glass, turning against each other. */
internal fun DrawScope.voicePanes(half: Float, turn: Float, alpha: Float) {
    fun pane(angle: Float, from: Color, to: Color) {
        drawContext.canvas.save()
        drawContext.transform.rotate(angle, center)
        drawRoundRect(
            Brush.linearGradient(listOf(from, to), start = Offset(center.x - half, center.y - half), end = Offset(center.x + half, center.y + half)),
            topLeft = Offset(center.x - half, center.y - half), size = Size(half * 2, half * 2),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(half * 0.26f), alpha = alpha,
        )
        drawRoundRect(
            Color.White.copy(alpha = 0.22f * alpha), topLeft = Offset(center.x - half, center.y - half), size = Size(half * 2, half * 2),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(half * 0.26f), style = Stroke(1f * density),
        )
        drawContext.canvas.restore()
    }
    pane(8f + turn, Color(0xFFA6C8FF), Color(0xFF1A4BB0))
    pane(52f - turn, Color(0xFFD6FFF8), Color(0xFF17918A))
}
