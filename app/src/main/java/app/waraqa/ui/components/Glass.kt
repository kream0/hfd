package app.waraqa.ui.components

import androidx.compose.ui.draw.DrawModifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import android.graphics.BlurMaskFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Whether this phone frosts what lies behind the glass. (RenderEffect came with Android 12; there
 * a layer drawn inside another isn't always drawn again when it changes, mended in 12L.) Elsewhere
 * the glass is tinted instead.
 */
private val frosts = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2

/** How many times smaller than the screen what lies behind the glass is drawn to be frosted. */
private const val FROST = 4f

/**
 * What some glass is looked through at: the content behind it, kept as it is drawn, and the same
 * frosted, once for all the glass over it (a blur is several passes of the GPU: one for each pane
 * took a third more time a frame than none, on the smoke test's emulator).
 */
class Backdrop internal constructor(internal val layer: GraphicsLayer, internal val frost: GraphicsLayer, private val blur: Dp) {
    internal var origin by mutableStateOf(Offset.Zero)
    internal var ground by mutableStateOf(Color.Unspecified)
    private var radius = 0f

    /** Draws [content] into both. (The frosted one small, to be enlarged: no detail is left to lose.) */
    internal fun keep(scope: ContentDrawScope) = with(scope) {
        layer.record { this@with.drawContent() }
        val px = blur.toPx() / FROST
        if (px != radius) {
            radius = px
            frost.renderEffect = frosted(px)
        }
        frost.record(IntSize(ceil(size.width / FROST).toInt(), ceil(size.height / FROST).toInt())) {
            drawRect(ground)
            scale(1f / FROST, pivot = Offset.Zero) { drawLayer(layer) }
        }
    }
}

/** What lies behind the glass drawn here; null: nothing but the plain ground. */
val LocalBackdrop = compositionLocalOf<Backdrop?> { null }

@Composable
fun rememberBackdrop(blur: Dp = 18.dp): Backdrop {
    val layer = rememberGraphicsLayer()
    val frost = rememberGraphicsLayer()
    val ground = P.background
    return remember(layer, frost) { Backdrop(layer, frost, blur) }.also { SideEffect { it.ground = ground } }
}

/** Keeps this content, as it is drawn, for the glass over it. Not kept (nor drawn twice) while [active] is false. */
fun Modifier.behindGlass(b: Backdrop, active: () -> Boolean = { true }): Modifier =
    onGloballyPositioned { b.origin = it.positionInRoot() }
        .drawWithContent {
            if (!frosts || !active()) {
                drawContent()
            } else {
                b.keep(this)
                drawLayer(b.layer)
            }
        }

/** [content], and over it [front], whose glass frosts the content. */
@Composable
fun UnderGlass(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit, front: @Composable BoxScope.() -> Unit) {
    val behind = rememberBackdrop()
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().behindGlass(behind), content = content)
        CompositionLocalProvider(LocalBackdrop provides behind) { front() }
    }
}

/**
 * Glass: what lies behind it frosted, a sheen from the upper left, the light pooled at its foot, a
 * lit edge that fades (never an outline all round), and its shadow. [sheet]: thicker, for what
 * covers a screen. For the controls and the cards that act; the Qur'an's text stands on the ground.
 */
@Composable
fun Modifier.glass(radius: Dp = 999.dp, sheet: Boolean = false, shadow: Boolean = true): Modifier {
    val p = P
    val behind = LocalBackdrop.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { origin = it.positionInRoot() }
        .drawWithCache {
            val shape = Rounded(size, radius.toPx())
            val sheen = if (sheet) null else slanted(155f, size, 0f to p.glassTop, 0.62f to p.glassEnd)
            val rim = rim(p, size)
            val cast = Cast(shape, p.shadow, 14.dp.toPx(), 34.dp.toPx())
            onDrawBehind {
                if (shadow) cast.draw(this)
                if (behind != null && frosts) {
                    clipPath(shape.path) {
                        translate(behind.origin.x - origin.x, behind.origin.y - origin.y) {
                            scale(FROST, pivot = Offset.Zero) { drawLayer(behind.frost) }
                        }
                    }
                } else if (behind != null) {
                    // (A sheet is read: nothing of the text under it, which isn't blurred here, may show through.)
                    drawPath(shape.path, p.background.copy(alpha = if (sheet) 1f else 0.86f))
                }
                if (sheen != null) drawPath(shape.path, sheen) else drawPath(shape.path, p.sheet)
                foot(shape, p.pool.copy(alpha = p.pool.alpha * 0.55f), min(size.height / 2, 24.dp.toPx()))
                edge(shape, rim)
            }
        }
        .clip(RoundedCornerShape(radius))
}

/** The lamp: the screen's main action, lit from the upper left, casting its glow. Dimmed when it can't be pressed. */
@Composable
fun Modifier.lamp(radius: Dp = 999.dp, enabled: Boolean = true): Modifier {
    val p = P
    val a = if (enabled) 1f else 0.4f
    return drawWithCache {
        val shape = Rounded(size, radius.toPx())
        val light = LampBrush(listOf(p.lampLight, p.lamp, p.lampEdge))
        val rim = rim(p, size)
        val cast = Cast(shape, p.lampGlow, 8.dp.toPx(), 26.dp.toPx())
        onDrawBehind {
            if (enabled) cast.draw(this)
            drawPath(shape.path, light, alpha = a)
            foot(shape, Color.Black.copy(alpha = 0.10f * a), min(size.height / 3, 12.dp.toPx()))
            edge(shape, rim)
        }
    }.clip(RoundedCornerShape(radius))
}

/** What is chosen among others: lit glass. */
@Composable
fun Modifier.chosen(radius: Dp = 999.dp, on: Boolean = true): Modifier {
    if (!on) return clip(RoundedCornerShape(radius))
    val p = P
    return clip(RoundedCornerShape(radius)).drawBehind {
        drawRect(slanted(160f, size, 0f to p.selected, 1f to p.selectedEnd))
    }
}

/** A flat pane: a list, a group of settings. */
@Composable
fun Modifier.pane(radius: Dp = 26.dp, high: Boolean = false, transparent: Boolean = false): Modifier {
    if (transparent) return clip(RoundedCornerShape(radius))
    val color = if (high) P.surfaceHigh else P.surface
    return clip(RoundedCornerShape(radius)).drawBehind { drawRect(color) }
}

/** One row of a pane too long to be laid out whole (a [androidx.compose.foundation.lazy.LazyColumn]'s): the first and the last have its corners. */
@Composable
fun Modifier.paneItem(index: Int, count: Int, radius: Dp = 26.dp): Modifier {
    val color = P.surface
    val top = if (index == 0) radius else 0.dp
    val bottom = if (index == count - 1) radius else 0.dp
    return padding(horizontal = 12.dp)
        .clip(RoundedCornerShape(top, top, bottom, bottom))
        .drawBehind { drawRect(color) }
        .padding(top = if (index == 0) 4.dp else 0.dp, bottom = if (index == count - 1) 4.dp else 0.dp)
}

/** How far a list is scrolled, for the light at the top of its screen: past its first item it is out of sight. */
fun LazyListState.scrolledPx(): Int = if (firstVisibleItemIndex == 0) firstVisibleItemScrollOffset else 100_000

// ---------------------------------------------------------------------- how it is drawn

private class Rounded(val size: Size, radius: Float) {
    val r = min(radius, min(size.width, size.height) / 2)
    val path = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(r))) }
}

/** A soft shadow (or a glow) under a shape, never within it: the glass is seen through. */
private class Cast(private val shape: Rounded, color: Color, private val down: Float, blur: Float) {
    private val paint = Paint().apply {
        this.color = color
        // (A CSS blur of n is a deviation of n / 2; the mask's radius is √3 deviations.)
        asFrameworkPaint().maskFilter = BlurMaskFilter((blur * 0.5f / 0.57735f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
    }

    fun draw(scope: DrawScope) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        scope.drawIntoCanvas { c ->
            c.save()
            c.clipPath(shape.path, ClipOp.Difference)
            c.drawRoundRect(0f, down, shape.size.width, shape.size.height + down, shape.r, shape.r, paint)
            c.restore()
        }
    }
}

private fun DrawScope.foot(shape: Rounded, color: Color, height: Float) {
    if (color.alpha == 0f) return
    clipPath(shape.path) {
        drawRect(
            Brush.verticalGradient(listOf(color.copy(alpha = 0f), color), startY = size.height - height, endY = size.height),
            topLeft = Offset(0f, size.height - height), size = Size(size.width, height),
        )
    }
}

private fun DrawScope.edge(shape: Rounded, rim: Brush) {
    val w = 1.dp.toPx()
    drawRoundRect(
        rim, topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius((shape.r - w / 2).coerceAtLeast(0f)), style = Stroke(w),
    )
}

/** Light on the upper left edge, a little of the pooled colour on the lower right one, nothing between. */
private fun rim(p: Palette, size: Size): Brush =
    slanted(150f, size, 0f to p.rim, 0.34f to p.rimFaint, 0.58f to p.rimFaint.copy(alpha = 0f), 1f to p.pool)

/** A gradient at [degrees] as CSS counts them (0 up, clockwise), from corner to corner. */
internal fun slanted(degrees: Float, size: Size, vararg stops: Pair<Float, Color>): Brush {
    val a = degrees * PI.toFloat() / 180f
    val dx = sin(a)
    val dy = -cos(a)
    val half = (abs(size.width * dx) + abs(size.height * dy)) / 2
    val c = Offset(size.width / 2, size.height / 2)
    return Brush.linearGradient(*stops, start = Offset(c.x - dx * half, c.y - dy * half), end = Offset(c.x + dx * half, c.y + dy * half))
}

/** The lamp's light, an oval as wide as the button, centred near its upper left. */
private class LampBrush(private val colors: List<Color>) : ShaderBrush() {
    override fun createShader(size: Size): Shader =
        RadialGradientShader(Offset.Zero, 1f, colors, listOf(0f, 0.46f, 1f)).apply {
            setLocalMatrix(android.graphics.Matrix().apply {
                setScale(size.width * 1.2f, size.height * 1.2f)
                postTranslate(size.width * 0.32f, size.height * 0.18f)
            })
        }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun frosted(radius: Float): RenderEffect {
    val blur = android.graphics.RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
    val vivid = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.75f) })
    return android.graphics.RenderEffect.createColorFilterEffect(vivid, blur).asComposeRenderEffect()
}

/** What scrolls fades away over [top] and [bottom] at its edges, instead of being cut. */
fun Modifier.softEdges(top: Dp, bottom: Dp = 0.dp): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .then(SoftEdges(top, bottom))

/** (A value, equal to itself from one composition to the next: what it fades is not drawn again for nothing.) */
private data class SoftEdges(val top: Dp, val bottom: Dp) : DrawModifier {
    override fun ContentDrawScope.draw() {
        drawContent()
        if (top > 0.dp) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, top.toPx()), size = Size(size.width, top.toPx()), blendMode = BlendMode.DstIn)
        if (bottom > 0.dp) drawRect(
            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - bottom.toPx(), size.height),
            topLeft = Offset(0f, size.height - bottom.toPx()), size = Size(size.width, bottom.toPx()), blendMode = BlendMode.DstIn,
        )
    }
}
