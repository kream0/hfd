package app.waraqa.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.data.AppSettings
import app.waraqa.data.QuranLayout
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type

/** The room a reading screen's round buttons take at its top, the status bar's included: where its text begins. */
@Composable
fun readerTop(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 66.dp

/**
 * A text to read, under the glass of its few buttons ([top]: at its left, middle and right): the
 * window's [light] over its beginning, moving up as it is [scrolled]; then the lines pass behind
 * the buttons, fading into the ground. [bars] false: the text alone. [front]: what else floats over it.
 */
@Composable
fun ReadingFrame(
    light: Light,
    scrolled: () -> Int,
    top: @Composable RowScope.() -> Unit,
    bars: Boolean = true,
    front: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    UnderGlass(
        content = { LitScreen(light, scrolled = scrolled, content = content) },
        front = {
            if (bars) {
                val ground = P.background
                Box(
                    Modifier.fillMaxWidth().height(readerTop() + 18.dp).drawBehind {
                        val a = (scrolled() / 90.dp.toPx()).coerceIn(0f, 1f)
                        if (a > 0f) drawRect(Brush.verticalGradient(0f to ground.copy(alpha = 0.96f * a), 0.5f to ground.copy(alpha = 0.72f * a), 1f to ground.copy(alpha = 0f)))
                    },
                )
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    content = top,
                )
            }
            front()
        },
    )
}

val QuranLayout.icon
    get() = when (this) {
        QuranLayout.AYAT -> Ic.Ayat
        QuranLayout.PAGES -> Ic.Page
        QuranLayout.FLOW -> Ic.Flow
    }

val QuranLayout.label: Int
    get() = when (this) {
        QuranLayout.AYAT -> R.string.layout_ayat
        QuranLayout.PAGES -> R.string.layout_pages
        QuranLayout.FLOW -> R.string.layout_flow
    }

/**
 * How a text is shown, all in one place: how it is laid out ([layouts]: the Qur'an section's
 * three ways; a passage has only one), its size, its translation, the colours of tajwīd.
 * [onAlone]: a muṣḥaf's page can be read alone, without the bars.
 */
fun displaySheet(context: Context, layouts: Boolean, onAlone: (() -> Unit)? = null): SheetSpec =
    SheetSpec(title = context.getString(R.string.reader_layout), content = { Display(context, layouts, onAlone) })

@Composable
private fun Display(context: Context, layouts: Boolean, onAlone: (() -> Unit)?) {
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val sheets = LocalSheets.current
    val close = LocalSheetClose.current
    val layout = if (layouts) settings.quranLayout else QuranLayout.AYAT
    Column(Modifier.fillMaxWidth()) {
        if (layouts) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuranLayout.entries.forEach { l -> LayoutCard(l, l == layout, Modifier.weight(1f)) { Graph.settings.update { it.copy(quranLayout = l) } } }
            }
        }
        // (A page of the muṣḥaf fills the screen at one size, without a translation.)
        if (layout != QuranLayout.PAGES) {
            Line(stringResource(R.string.reader_text_size)) {
                val sizes = AppSettings.ARABIC_PRESETS
                Segmented(
                    listOf("S", "M", "L", "XL"), sizes.indices.minBy { kotlin.math.abs(sizes[it] - settings.arabicSize) },
                    { i -> Graph.settings.update { it.copy(arabicSize = sizes[i]) } }, Modifier.width(208.dp),
                )
            }
        }
        if (layout == QuranLayout.AYAT) {
            Switch(stringResource(R.string.reader_translation), settings.showTranslation) { on -> Graph.settings.update { it.copy(showTranslation = on) } }
        }
        Switch(stringResource(R.string.settings_tajweed), settings.tajweed) { on -> Graph.settings.update { it.copy(tajweed = on) } }
        if (settings.tajweed) SheetLine(Ic.Palette, stringResource(R.string.settings_tajweed_choose)) { sheets(tajweedSheet(context)) }
        if (layout == QuranLayout.PAGES && onAlone != null) {
            SheetLine(Ic.Visible, stringResource(R.string.reader_alone)) {
                close()
                onAlone()
            }
        }
    }
}

@Composable
private fun Line(label: String, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.title, color = P.text, modifier = Modifier.weight(1f))
        control()
    }
}

@Composable
private fun Switch(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = Type.title, color = P.text, modifier = Modifier.weight(1f))
        Toggle(on, null)
    }
}

/** One way to lay the text out: a small page drawn that way, over its name. */
@Composable
private fun LayoutCard(layout: QuranLayout, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = if (on) P.onSelected else P.textDim
    Column(
        modifier
            .then(if (on) Modifier.chosen(24.dp) else Modifier.pane(24.dp, high = true))
            .selectable(on, role = Role.RadioButton, onClick = onClick)
            .padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(width = 74.dp, height = 100.dp).clip(RoundedCornerShape(14.dp)).background(P.background).drawBehind { sketch(layout, ink) })
        Spacer(Modifier.height(10.dp))
        Text(stringResource(layout.label), style = Type.labelBold.copy(fontSize = 15.sp), color = if (on) P.onSelected else P.text, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
    }
}

/** The lines of a small page: an āya then its translation, a page's even lines, or the running text and its separator. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.sketch(layout: QuranLayout, ink: Color) {
    val left = 10.dp.toPx()
    val width = size.width - 2 * left
    var y = 12.dp.toPx()
    fun line(part: Float, thick: Dp, alpha: Float, fromLeft: Boolean = false, gap: Dp = 5.dp) {
        val w = width * part
        val h = thick.toPx()
        drawRoundRect(ink.copy(alpha = alpha), Offset(if (fromLeft) left else left + width - w, y), Size(w, h), CornerRadius(h / 2))
        y += h + gap.toPx()
    }
    when (layout) {
        QuranLayout.AYAT -> repeat(2) {
            line(1f, 4.dp, 0.8f)
            line(0.65f, 4.dp, 0.8f)
            line(0.9f, 2.5.dp, 0.4f, fromLeft = true)
            line(0.6f, 2.5.dp, 0.4f, fromLeft = true, gap = 11.dp)
        }
        QuranLayout.PAGES -> repeat(10) { line(1f, 3.dp, 0.8f, gap = 4.8.dp) }
        QuranLayout.FLOW -> {
            repeat(2) { line(1f, 5.dp, 0.8f) }
            line(0.45f, 5.dp, 0.8f)
            line(1f, 1.dp, 0.5f)
            repeat(3) { line(1f, 5.dp, 0.8f) }
        }
    }
}
