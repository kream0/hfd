package app.waraqa.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import kotlin.math.roundToInt

/** How far each passage is learnt (0..1), in the reference list's order: the light of the window's forty stars. */
val LocalLights = compositionLocalOf<List<Float>> { emptyList() }

private const val COLUMNS = 8
private const val ROWS = 5

/** The glass of each star, row by row and outwards in pairs ([app.waraqa.ui.theme.Palette.panes]). */
private val HUES = listOf(
    intArrayOf(0, 1, 2, 3), intArrayOf(2, 3, 4, 0), intArrayOf(3, 1, 0, 2), intArrayOf(4, 0, 2, 1), intArrayOf(0, 2, 3, 1),
)

/** Where each passage's star stands: from the row left clear between a screen's title and its first card, then around it. */
private val PLACES: IntArray = buildList {
    for (row in listOf(2, 3, 1, 4, 0)) for (column in listOf(3, 4, 2, 5, 1, 6, 0, 7)) add(row * COLUMNS + column)
}.toIntArray()

/**
 * The window: forty eight-pointed stars of coloured glass, one for each passage, lit as it is
 * learnt ("the lamp is in glass, the glass as a shining star", 24:35). As wide as its room; its
 * light fades from [fadeFrom] to [fadeTo] (fractions of its height).
 */
@Composable
fun Vitrail(lights: List<Float>, modifier: Modifier, opacity: Float = 1f, fadeFrom: Float = 0.62f, fadeTo: Float = 1f) {
    val p = P
    val lit = remember(lights) { FloatArray(COLUMNS * ROWS).also { a -> lights.forEachIndexed { i, v -> if (i < PLACES.size) a[PLACES[i]] = v } } }
    Box(
        modifier
            // (On a layer of its own: drawn once, then only moved; and its fading cuts nothing else.)
            .graphicsLayer {
                alpha = opacity
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithCache {
                val w = size.width / COLUMNS
                val r = w / 2
                fun hue(i: Int, j: Int) = p.panes[HUES[j][minOf(i, COLUMNS - 1 - i)]]
                fun light(i: Int, j: Int) = if (i in 0 until COLUMNS && j in 0 until ROWS) lit[j * COLUMNS + i] else 0f
                val stars = List(COLUMNS * ROWS) { n -> starPath(Offset((n % COLUMNS + 0.5f) * w, (n / COLUMNS + 0.5f) * w), r * 0.93f) }
                // The crosses between the stars: each corner of the cell gives five points of its star.
                val gaps = ArrayList<Pair<Path, Color>>()
                for (j in -1 until ROWS) for (i in -1 until COLUMNS) {
                    val cx = (i + 1) * w
                    val cy = (j + 1) * w
                    val path = Path()
                    var first = true
                    for ((dx, dy, from) in CORNERS) {
                        val around = starPoints(Offset(cx + dx * r, cy + dy * r), r)
                        for (q in 4 downTo 0) {
                            val o = around[(from + q) % 16]
                            val x = cx + (o.x - cx) * 0.94f
                            val y = cy + (o.y - cy) * 0.94f
                            if (first) path.moveTo(x, y) else path.lineTo(x, y)
                            first = false
                        }
                    }
                    path.close()
                    var best = -1f
                    var color = p.panes[0]
                    var sum = 0f
                    for (a in i..i + 1) for (b in j..j + 1) {
                        val v = light(a, b)
                        sum += v
                        if (v > best && v > 0f) { best = v; color = hue(a, b) }
                    }
                    gaps += path to color.copy(alpha = (if (p.isDark) 0.07f else 0.09f) + 0.34f * sum / 4)
                }
                val foot = if (p.isDark) Color(0xFF04100D) else Color.White
                onDrawBehind {
                    for (n in lit.indices) {
                        val v = lit[n]
                        if (v <= 0f) continue
                        val c = Offset((n % COLUMNS + 0.5f) * w, (n / COLUMNS + 0.5f) * w)
                        val h = hue(n % COLUMNS, n / COLUMNS)
                        drawCircle(
                            Brush.radialGradient(listOf(h.copy(alpha = if (p.isDark) 0.62f else 0.40f), h.copy(alpha = 0f)), c, w * 1.25f),
                            w * 1.25f, c, alpha = 0.35f + 0.65f * v,
                        )
                    }
                    for ((path, color) in gaps) drawPath(path, color)
                    for (n in lit.indices) {
                        val h = hue(n % COLUMNS, n / COLUMNS)
                        drawPath(stars[n], h.copy(alpha = if (p.isDark) 0.17f else 0.20f))
                        val v = lit[n]
                        if (v <= 0f) continue
                        val x = n % COLUMNS * w
                        val y = n / COLUMNS * w
                        drawPath(
                            stars[n],
                            Brush.linearGradient(
                                0f to lerp(h, Color.White, if (p.isDark) 0.46f else 0.52f), 0.55f to h, 1f to lerp(h, foot, 0.22f),
                                start = Offset(x + w * 0.1f, y), end = Offset(x + w * 0.8f, y + w),
                            ),
                            alpha = 0.35f + 0.65f * v,
                        )
                    }
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height * fadeFrom, endY = size.height * fadeTo),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    )
}

/** The four stars around a cross: which way each stands, and the first of its five points on it (22.5° each). */
private val CORNERS = listOf(Triple(-1f, -1f, 0), Triple(1f, -1f, 4), Triple(1f, 1f, 8), Triple(-1f, 1f, 12))

/** The window's light at the top of a screen. */
enum class Light(internal val opacity: Float, internal val whole: Boolean, internal val fadeFrom: Float, internal val fadeTo: Float) {
    /** The whole window, on the first screen. */
    WINDOW(1f, true, 0.62f, 1f),
    /** The whole window, over a sūra's name. */
    HEADING(0.8f, true, 0f, 1f),
    /** Seen closer and dimmer, behind a title. */
    TITLE(0.55f, false, 0f, 0.86f),
    /** Only a glow, behind a text. */
    CALM(0.33f, false, 0f, 0.45f),
}

/**
 * A screen on the plain ground, the window's [light] at its top, moving up as the screen's content
 * is scrolled ([scrolled], in pixels). The glass inside frosts that light.
 */
@Composable
fun LitScreen(light: Light, modifier: Modifier = Modifier, scrolled: () -> Int = { 0 }, content: @Composable BoxScope.() -> Unit) {
    val behind = rememberBackdrop()
    Box(modifier.fillMaxSize().background(P.background)) {
        Box(Modifier.fillMaxSize().clipToBounds().behindGlass(behind)) { LightAtTop(light, scrolled) }
        CompositionLocalProvider(LocalBackdrop provides behind) { content() }
    }
}

@Composable
private fun LightAtTop(light: Light, scrolled: () -> Int) {
    Vitrail(
        LocalLights.current,
        Modifier.layout { measurable, constraints ->
            val room = constraints.maxWidth
            val width = if (light.whole) room else (room * 1.59f).roundToInt()
            val height = width * ROWS / COLUMNS
            val placed = measurable.measure(Constraints.fixed(width, height))
            layout(room, constraints.maxHeight) {
                val y = -scrolled().coerceIn(0, height)
                if (light.whole) placed.place(0, y) else placed.place(-(room * 0.22f).roundToInt(), y - (room * 0.246f).roundToInt())
            }
        },
        opacity = light.opacity, fadeFrom = light.fadeFrom, fadeTo = light.fadeTo,
    )
}

/**
 * A star that fills with light from its foot: how much of a passage, an āya or a day's goal is
 * done. [text]: a number set in it.
 */
@Composable
fun FillStar(progress: Float, size: Dp, modifier: Modifier = Modifier, color: Color = P.star, text: String? = null, faint: Float = 0.17f) {
    val p = P
    val measurer = if (text != null) rememberTextMeasurer(4) else null
    val label = if (text != null && measurer != null) {
        val style = Type.labelBold.copy(fontSize = (size.value * (if (text.length > 2) 0.29f else 0.33f)).sp, color = if (progress >= 1f) p.onPrimary else p.text)
        remember(text, style, measurer) { measurer.measure(text, style) }
    } else {
        null
    }
    Canvas(modifier.size(size)) {
        val across = this.size.minDimension
        if (progress >= 1f) {
            val path = starPath(center, across * 0.44f)
            drawPath(path, color, style = Fill)
            drawPath(path, color, style = Stroke(across * 0.06f, join = StrokeJoin.Round))
        } else {
            // (As large as the full star with its rounded edge.)
            val path = starPath(center, across * 0.475f)
            drawPath(path, color.copy(alpha = faint))
            // The light rises in it, its edge soft.
            if (progress > 0f) {
                val top = center.y - across * 0.47f
                val level = top + across * 0.94f * (1f - progress)
                val soft = across * 0.09f
                drawPath(path, Brush.verticalGradient(listOf(color.copy(alpha = 0f), color), startY = level - soft, endY = level + soft))
            }
        }
        if (label != null) drawText(label, topLeft = Offset(center.x - label.size.width / 2f, center.y - label.size.height / 2f))
    }
}
