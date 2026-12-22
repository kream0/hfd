package app.waraqa.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import app.waraqa.core.fadail.AyahRange
import app.waraqa.core.quran.AyahRef
import app.waraqa.core.recite.Arabic
import app.waraqa.data.Content
import app.waraqa.ui.ayahEnd
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import kotlin.math.ceil
import app.waraqa.core.quran.MushafLine
import app.waraqa.core.quran.Mushaf

/**
 * Consecutive āyāt of one sūra as one paragraph, as a muṣḥaf sets them: each āya, then its end
 * mark, a space before the next. [starts] holds where each āya begins, and the text's length last.
 */
class AyatRun(val range: AyahRange, val text: String, private val starts: IntArray, private val marks: List<IntRange>) {
    /** Where āya [aya]'s text begins. */
    fun startOf(aya: Int): Int = starts[aya - range.from]

    /** Where āya [aya] ends, its mark included. */
    fun endOf(aya: Int): Int = marks[aya - range.from].last + 1

    /** The āya character [offset] belongs to. */
    fun ayaAt(offset: Int): AyahRef {
        var i = starts.size - 2
        while (i > 0 && starts[i] > offset) i--
        return AyahRef(range.sura, range.from + i)
    }

    /** The end marks, each as the characters it takes. */
    fun marks(): List<IntRange> = marks
}

fun ayatRun(content: Content, range: AyahRange): AyatRun {
    val b = StringBuilder()
    val starts = IntArray(range.size + 1)
    val marks = ArrayList<IntRange>(range.size)
    for ((i, aya) in (range.from..range.to).withIndex()) {
        if (i > 0) b.append(' ')
        starts[i] = b.length
        b.append(content.text(AyahRef(range.sura, aya)))
        val end = ayahEnd(aya)
        // (The mark's no-break space keeps it with the āya's last word: only the mark itself is coloured.)
        marks += (b.length + 1) until (b.length + end.length)
        b.append(end)
    }
    starts[range.size] = b.length
    return AyatRun(range, b.toString(), starts, marks)
}

/**
 * [run] as one paragraph, justified as a muṣḥaf's lines are. The āya [current] is lit, and the
 * word being recited ([playing]) as in [QuranText]; the letters keep their tajwīd colours. A tap
 * names the āya touched ([onTap]).
 */
@Composable
fun AyatParagraph(
    run: AyatRun,
    style: TextStyle,
    current: AyahRef?,
    playing: PlayingWord?,
    modifier: Modifier = Modifier,
    onTap: ((AyahRef) -> Unit)? = null,
    onLayout: (TextLayoutResult) -> Unit = {},
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // The word being recited, as a range of the paragraph. (Every āya asked, so that the calls stay the same.)
    val words = if (playing != null) run.range.ayat().map { playing.at(it) } else null
    val word: Pair<Int, Int>? = words?.withIndex()?.firstOrNull { it.value != null }?.let { (i, w) ->
        val aya = run.range.from + i
        val from = run.startOf(aya)
        Arabic.wordRanges(run.text.substring(from, run.marks()[i].first - 1)).getOrNull(w!!)?.let { (a, b) -> (a + from) to (b + from) }
    }
    val mark = P.wordMark
    val accent = P.accent
    val tajweed = LocalTajweed.current
    val shown = remember(run, word, mark, accent, tajweed) {
        val spans = ArrayList<AnnotatedString.Range<SpanStyle>>()
        word?.let { (a, b) -> spans += AnnotatedString.Range(SpanStyle(color = mark), a, b) }
        for (m in run.marks()) spans += AnnotatedString.Range(SpanStyle(color = accent), m.first, m.last + 1)
        if (tajweed != null) {
            for (ref in run.range.ayat()) {
                val from = run.startOf(ref.aya)
                val text = run.text.substring(from, run.marks()[ref.aya - run.range.from].first - 1)
                tajweed.spans(text).forEach { spans += AnnotatedString.Range(it.item, it.start + from, it.end + from) }
            }
        }
        AnnotatedString(run.text, spans)
    }
    val lit = P.accent.copy(alpha = if (P.isDark) 0.17f else 0.14f)
    val tap = onTap
    Text(
        shown,
        style = style,
        color = P.text,
        onTextLayout = { layout = it; onLayout(it) },
        modifier = modifier
            .then(
                if (tap == null) Modifier else Modifier.pointerInput(run) {
                    detectTapGestures { pos -> layout?.let { tap(run.ayaAt(it.getOffsetForPosition(pos))) } }
                },
            )
            .drawBehind {
                val l = layout ?: return@drawBehind
                if (l.layoutInput.text.length != run.text.length) return@drawBehind
                if (current != null && current in run.range) {
                    drawAya(l, run.startOf(current.aya), run.endOf(current.aya), lit)
                }
                val (from, to) = word ?: return@drawBehind
                val box = l.getPathForRange(from, to).getBounds()
                val inset = box.height * 0.12f
                val pad = 4.dp.toPx()
                drawRoundRect(
                    mark.copy(alpha = 0.16f),
                    topLeft = Offset(box.left - pad, box.top + inset),
                    size = Size(box.width + 2 * pad, box.height - 2 * inset),
                    cornerRadius = CornerRadius(10.dp.toPx()),
                )
            },
    )
}

/** The lines of [l] from character [from] to [to], lit: rounded where the āya begins and where it ends. */
private fun DrawScope.drawAya(l: TextLayoutResult, from: Int, to: Int, lit: Color) {
    val out = 4.dp.toPx()
    val round = CornerRadius(14.dp.toPx())
    val first = l.getLineForOffset(from)
    val last = l.getLineForOffset(to - 1)
    val shape = Path()
    for (line in first..last) {
        val right = if (line == first) l.getHorizontalPosition(from, true) + out else size.width + out
        val left = if (line == last) l.getHorizontalPosition(to, true) - out else -out
        val begins = if (line == first) round else CornerRadius.Zero
        val ends = if (line == last) round else CornerRadius.Zero
        // (Each line down to the next one's top: lines that overlapped would show twice as bright.)
        val bottom = if (line == last) l.getLineBottom(line) else l.getLineTop(line + 1)
        shape.addRoundRect(RoundRect(left, l.getLineTop(line), right, bottom, topLeftCornerRadius = begins, topRightCornerRadius = begins, bottomRightCornerRadius = ends, bottomLeftCornerRadius = ends))
    }
    drawPath(shape, lit)
}

/**
 * A band of [light], fading at both ends. (In three parts: one gradient of four colours is another
 * shader, on which the Android emulator's software GPU crashes, and the emulator with it.)
 */
private fun DrawScope.band(light: Color) {
    val a = kotlin.math.round(size.width / 3)
    val b = kotlin.math.round(size.width * 2 / 3)
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, light), 0f, a), Offset.Zero, Size(a, size.height))
    drawRect(light, Offset(a, 0f), Size(b - a, size.height))
    drawRect(Brush.horizontalGradient(listOf(light, Color.Transparent), b, size.width), Offset(b, 0f), Size(size.width - b, size.height))
}

/** A sūra's name where it begins on a page: between two stars, on a band of light [height] high. */
@Composable
private fun PageBanner(name: String, height: Dp, size: TextUnit) {
    val light = P.accent.copy(alpha = if (P.isDark) 0.20f else 0.16f)
    Row(
        Modifier.fillMaxWidth().height(height).drawBehind { band(light) },
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Star(Modifier.size(11.dp))
        // (The font's letters sit low in their line: raised to the band's middle.)
        Text("سورة $name", style = Type.arabicTitle.copy(fontSize = size, lineHeight = size * 1.5f), color = P.text, modifier = Modifier.offset(y = -(size.value * 0.3f).dp), maxLines = 1)
        Star(Modifier.size(11.dp))
    }
}

/** One word of a line of the muṣḥaf: characters [from]…[to] (exclusive) of āya [ref]'s text and end mark; [word] is its index among [Arabic.wordRanges], -1 for the mark alone. */
class LineWord(val ref: AyahRef, val word: Int, val from: Int, val to: Int)

/** A line of a page as shown. */
sealed interface PageLine {
    class Name(val sura: Int, val name: String) : PageLine
    class Basmala(val sura: Int, val text: String) : PageLine
    class Words(val words: List<LineWord>) : PageLine
}

/** What a page holds: its āyāt (sūra by sūra) and its lines as the muṣḥaf sets them. [texts]: each āya's text with its end mark. */
class PageText(val page: Int, val ranges: List<AyahRange>, val lines: List<PageLine>, val texts: Map<AyahRef, String>) {
    val ayat: List<AyahRef> = ranges.flatMap { it.ayat() }
}

fun pageText(content: Content, page: Int): PageText {
    val ranges = content.parts.page(page) { content.sura(it).ayas }
    val mushaf = content.mushaf ?: return PageText(page, ranges, emptyList(), emptyMap())
    val ayat = ranges.flatMap { it.ayat() }
    val text = ayat.associateWith { content.text(it) }
    val texts = ayat.associateWith { text.getValue(it) + ayahEnd(it.aya) }
    val words = ayat.associateWith { Mushaf.words(text.getValue(it)) }
    // Where each of the muṣḥaf's words begins among the words a recitation is timed by (they differ for a word without letters of its own, ءَا).
    val timed = ayat.associateWith { Arabic.wordRanges(text.getValue(it)).map { r -> r.first } }
    val lines = mushaf.page(page, { ref -> Mushaf.words(content.text(ref)).size }, { content.sura(it).ayas }).map { line ->
        when (line) {
            is MushafLine.Name -> PageLine.Name(line.sura, content.sura(line.sura).name)
            is MushafLine.Basmala -> PageLine.Basmala(line.sura, content.quran.basmalaOf(line.sura).orEmpty())
            is MushafLine.Text -> PageLine.Words(
                line.pieces.flatMap { piece ->
                    val ws = words.getValue(piece.ref)
                    val end = texts.getValue(piece.ref).length
                    val t = timed.getValue(piece.ref)
                    if (piece.from >= ws.size) {
                        // The line begins with the end mark of the āya before (as the muṣḥaf sometimes has it).
                        listOf(LineWord(piece.ref, -1, text.getValue(piece.ref).length + 1, end))
                    } else {
                        (piece.from..minOf(piece.to, ws.size - 1)).map { i ->
                            val r = ws[i]
                            val last = i == ws.size - 1 && piece.ends
                            LineWord(piece.ref, t.indexOfFirst { it in r }, r.first, if (last) end else r.last + 1)
                        }
                    }
                },
            )
        }
    }
    return PageText(page, ranges, lines, texts)
}

/**
 * The size a page's text is set at for a column [width] px wide and lines [pitch] px apart: one
 * size for every page, at which a line of median length fills the column ([LINE_EM]), unless
 * the lines are too close for it.
 */
fun pageFontPx(width: Float, pitch: Float): Float = minOf(width / LINE_EM, pitch / MIN_PITCH)

/**
 * How the muṣḥaf's line [widths] (px, in reading order) fill [width] px: the words scaled across
 * by [scale], [gap] px between them, the first (rightmost) ending at [start] px from the right.
 * What a line has too much or too little is shared: the spaces take four times what the letters
 * do when it is too short, twice when too long, within bounds; a line that would need more is
 * centred (the muṣḥaf's lines are full only with its calligraphy's stretched letters).
 */
class LineFit(val scale: Float, val gap: Float, val start: Float)

fun fitLine(widths: List<Float>, width: Float, space: Float): LineFit {
    val words = widths.sum()
    val n = widths.size
    if (n <= 1) {
        val k = if (words > width) width / words else 1f
        return LineFit(k, 0f, (width - words * k) / 2)
    }
    val gaps = (n - 1) * space
    val d = width - (words + gaps)
    if (d >= 0) {
        val k = minOf(1 + d / (words + STRETCH_GAPS * gaps), MAX_STRETCH)
        val g = minOf((width - words * k) / (n - 1), MAX_GAP * space)
        return LineFit(k, g, (width - words * k - (n - 1) * g) / 2)
    }
    var k = 1 + d / (words + SHRINK_GAPS * gaps)
    var f = 1 + SHRINK_GAPS * (k - 1)
    if (f < MIN_GAP) {
        f = MIN_GAP
        k = (width - (n - 1) * space * f) / words
    }
    return LineFit(k, space * f, 0f)
}

private fun isSign(c: Char): Boolean = c in '\u064B'..'\u065F' || c == '\u0670' || c in '\u06D6'..'\u06ED'

/**
 * [spans] with no colour beginning or ending between a lām and the alif after it: drawn alone, a
 * word whose lām-alif is split between two colours lost one of them (لَآ drawn لَ, its madd's
 * colour on the alif). The colour of either goes over both, as a paragraph draws it.
 */
fun wholeLamAlif(text: String, spans: List<AnnotatedString.Range<SpanStyle>>): List<AnnotatedString.Range<SpanStyle>> {
    val pairs = ArrayList<IntRange>()
    for (i in text.indices) {
        if (text[i] != '\u0644') continue
        var j = i + 1
        while (j < text.length && isSign(text[j])) j++
        if (j < text.length && text[j] in "\u0627\u0622\u0623\u0625\u0671") {
            var e = j + 1
            while (e < text.length && isSign(text[e])) e++
            pairs += i until e
        }
    }
    if (pairs.isEmpty()) return spans
    return spans.map { r ->
        var a = r.start
        var b = r.end
        for (p in pairs) if (a < p.last + 1 && b > p.first && (a > p.first || b < p.last + 1)) {
            a = minOf(a, p.first)
            b = maxOf(b, p.last + 1)
        }
        if (a == r.start && b == r.end) r else AnnotatedString.Range(r.item, a, b)
    }
}

/** [widths] as they are, a space apart, in the middle of [width]. */
fun centred(widths: List<Float>, width: Float, space: Float): LineFit =
    LineFit(1f, space, (width - widths.sum() - (widths.size - 1) * space) / 2)

/**
 * Page [page] of the muṣḥaf whole on the screen, as the muṣḥaf sets it: its 15 lines (the first
 * two pages' 8, in the middle) evenly down the page, each filling the width ([fitLine]), at one
 * size for every page ([pageFontPx]). The āya [current] is lit, the word recited marked; a tap
 * names the āya touched.
 */
@Composable
fun MushafPage(
    page: PageText,
    current: AyahRef?,
    playing: PlayingWord?,
    onTap: (AyahRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toFloat()
        val pitch = constraints.maxHeight.toFloat() / LINES
        val px = pageFontPx(w, pitch)
        val column = minOf(w, px * LINE_EM)
        val ink = P.text
        val style = remember(px, density, ink) {
            with(density) { Type.quran(28).copy(fontSize = px.toSp(), lineHeight = TextUnit.Unspecified, textAlign = TextAlign.Start, color = ink) }
        }
        val measurer = rememberTextMeasurer(cacheSize = 320)
        val space = px * SPACE_EM
        // The first two pages are set apart, their short lines in the middle as they are.
        val justify = page.page > 2
        // The word recited, by āya (every āya of the page asked, so that the calls stay the same).
        val recited = if (playing != null) page.ayat.map { playing.at(it) } else null
        val mark = P.wordMark
        val accent = P.accent
        val tajweed = LocalTajweed.current
        val shown = remember(page, recited, mark, accent, tajweed) {
            page.ayat.withIndex().associate { (i, ref) ->
                val full = page.texts.getValue(ref)
                val markAt = full.length - ayahEnd(ref.aya).length
                val spans = ArrayList<AnnotatedString.Range<SpanStyle>>()
                tajweed?.spans(full.substring(0, markAt))?.let { spans += it }
                recited?.get(i)?.let { word -> Arabic.wordRanges(full.substring(0, markAt)).getOrNull(word)?.let { (a, b) -> spans += AnnotatedString.Range(SpanStyle(color = mark), a, b) } }
                spans += AnnotatedString.Range(SpanStyle(color = accent), markAt + 1, full.length)
                ref to AnnotatedString(full, wholeLamAlif(full, spans))
            }
        }
        val pitchDp = with(density) { pitch.toDp() }
        val lit = P.accent.copy(alpha = if (P.isDark) 0.17f else 0.14f)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            for (line in page.lines) {
                Box(Modifier.width(with(density) { column.toDp() }).height(pitchDp), contentAlignment = Alignment.Center) {
                    when (line) {
                        is PageLine.Name -> PageBanner(line.name, minOf(pitchDp * 0.86f, 44.dp), with(density) { (px * 0.9f).toSp() })
                        is PageLine.Basmala -> QuranText(line.text, playing?.atBasmala(line.sura), style = style.copy(textAlign = TextAlign.Center), color = P.text, modifier = Modifier.fillMaxWidth())
                        is PageLine.Words -> {
                            // Each word laid out in the column's width, its letters where the line says they are: measured
                            // at its own width, a word of several colours came out narrower than it is (each colour's
                            // letters measured without the others) and its last letter went to a line not shown.
                            val box = Constraints.fixedWidth(ceil(column).toInt())
                            val layouts = line.words.map { measurer.measure(shown.getValue(it.ref).subSequence(it.from, it.to), style, overflow = TextOverflow.Visible, softWrap = false, maxLines = 1, constraints = box) }
                            val widths = layouts.map { it.getLineRight(0) - it.getLineLeft(0) }
                            val said = remember(line) { line.words.joinToString(" ") { page.texts.getValue(it.ref).substring(it.from, it.to) } }
                            WordsLine(line, said, layouts, if (justify) fitLine(widths, column, space) else centred(widths, column, space), current, page.texts[current]?.length ?: 0, recited?.let { r -> page.ayat.withIndex().associate { (i, ref) -> ref to r[i] } }, lit, mark, onTap)
                        }
                    }
                }
            }
        }
    }
}

/** A line's words placed right to left as [fit] says, the āya [current] lit behind them, the word recited marked. */
@Composable
private fun WordsLine(
    line: PageLine.Words,
    said: String,
    layouts: List<TextLayoutResult>,
    fit: LineFit,
    current: AyahRef?,
    /** How long [current]'s text is, with its end mark. */
    length: Int,
    recited: Map<AyahRef, Int?>?,
    lit: Color,
    mark: Color,
    onTap: (AyahRef) -> Unit,
) {
    // Each word's left and right edges, from the line's right.
    val edges = remember(layouts, fit) {
        var right = 0f
        layouts.map { l ->
            val wd = (l.getLineRight(0) - l.getLineLeft(0)) * fit.scale
            val e = Triple(right, right + wd, l)
            right += wd + fit.gap
            e
        }
    }
    Spacer(
        Modifier
            .fillMaxSize()
            .semantics { contentDescription = said }
            .pointerInput(line, edges) {
                detectTapGestures { pos ->
                    val fromRight = size.width - fit.start - pos.x
                    val i = edges.indexOfFirst { (a, b, _) -> fromRight <= b + fit.gap / 2 }.let { if (it < 0) edges.size - 1 else it }
                    line.words.getOrNull(i)?.let { onTap(it.ref) }
                }
            }
            .drawBehind {
                val right = size.width - fit.start
                val pad = fit.gap / 2
                // The āya lit: one shape over its lines, its first and last corners rounded.
                if (current != null) {
                    val on = line.words.indices.filter { line.words[it].ref == current }
                    if (on.isNotEmpty()) {
                        val out = 6.dp.toPx()
                        val x1 = if (on.first() == 0) size.width + out else right - edges[on.first()].first + pad
                        val x0 = if (on.last() == edges.size - 1) -out else right - edges[on.last()].second - pad
                        val r = 14.dp.toPx()
                        val begins = line.words[on.first()].from == 0
                        val ends = line.words[on.last()].to == length
                        fun corner(round: Boolean) = if (round) CornerRadius(r) else CornerRadius.Zero
                        val shape = Path().apply {
                            addRoundRect(RoundRect(x0, 0f, x1, size.height, topLeftCornerRadius = corner(begins), topRightCornerRadius = corner(begins), bottomRightCornerRadius = corner(ends), bottomLeftCornerRadius = corner(ends)))
                        }
                        drawPath(shape, lit)
                    }
                }
                for ((i, w) in line.words.withIndex()) {
                    val (a, b, l) = edges[i]
                    val top = (size.height - l.size.height) / 2
                    if (recited != null && w.word >= 0 && recited[w.ref] == w.word) {
                        val h = size.height * 0.7f
                        drawRoundRect(mark.copy(alpha = 0.16f), Offset(right - b - 4.dp.toPx(), (size.height - h) / 2), Size(b - a + 8.dp.toPx(), h), CornerRadius(10.dp.toPx()))
                    }
                    withTransform({
                        translate(right - b - l.getLineLeft(0) * fit.scale, top)
                        scale(fit.scale, 1f, pivot = Offset.Zero)
                    }) { drawText(l) }
                }
            },
    )
}

/** Lines on a page of the muṣḥaf (its first two pages have 8, set in the middle). */
const val LINES = 15

/**
 * A line of median length, in ems of the app's Qur'an font with its end marks (8,807 lines
 * measured with HarfBuzz, tools/mushaf/measure.py: P5 14.2, P25 16.3, P50 17.9, P55 18.15, P75
 * 19.4, P95 22.0). At P55, the letters of half the lines are scaled across by 0.94–1.08 and the
 * spaces of 90 % of them are 0.7–1.8 times a space; 170 lines (1.9 %, the last pages' short āyāt
 * mostly) would need wider spaces than [MAX_GAP] and are centred.
 */
private const val LINE_EM = 18.15f
/** The font's space, in ems (HarfBuzz). */
private const val SPACE_EM = 0.292f
/** Lines at least this many sizes apart, or the size is smaller. */
private const val MIN_PITCH = 1.6f
private const val STRETCH_GAPS = 4f
private const val SHRINK_GAPS = 2f
private const val MAX_STRETCH = 1.2f
private const val MAX_GAP = 2.5f
private const val MIN_GAP = 0.5f
