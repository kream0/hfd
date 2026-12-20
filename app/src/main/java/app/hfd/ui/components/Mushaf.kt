package app.hfd.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hfd.core.fadail.AyahRange
import app.hfd.core.quran.AyahRef
import app.hfd.core.recite.Arabic
import app.hfd.data.Content
import app.hfd.ui.ayahEnd
import app.hfd.ui.theme.P
import app.hfd.ui.theme.Type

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
    val lit = P.selected.copy(alpha = if (P.isDark) 0.55f else 0.6f)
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
                    drawPath(l.getPathForRange(run.startOf(current.aya), run.endOf(current.aya)), lit)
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

/** Where a page of the muṣḥaf begins in the running text: a fine line, its number in the middle (and the juzʾ it opens). */
@Composable
fun PageSeparator(label: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(P.outlineVariant))
        Text(label, style = Type.label.copy(fontSize = 11.sp), color = P.textFaint, modifier = Modifier.padding(horizontal = 10.dp), maxLines = 1)
        Box(Modifier.weight(1f).height(1.dp).background(P.outlineVariant))
    }
}

private val BANNER = 40.dp
private val GAP = 6.dp

/** A sūra's name where it begins on a page: the cartouche, at a fixed height (the page is fitted around it). */
@Composable
private fun PageBanner(name: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(BANNER)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(P.accent.copy(alpha = if (P.isDark) 0.10f else 0.12f), P.accent.copy(alpha = if (P.isDark) 0.20f else 0.22f), P.accent.copy(alpha = if (P.isDark) 0.10f else 0.12f)),
                ),
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Star(Modifier.size(12.dp))
        Text("سورة $name", style = Type.arabicTitle.copy(fontSize = 19.sp, lineHeight = 28.sp), color = P.text, textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1)
        Star(Modifier.size(12.dp))
    }
}

/** The Qur'an's text on a page, at [size] sp: lines a little closer than in the running text, justified. */
fun pageStyle(size: Float): TextStyle = Type.quran(28).copy(fontSize = size.sp, lineHeight = (size * PAGE_LINE).sp, textAlign = TextAlign.Justify)

private const val PAGE_LINE = 1.8f
private const val MIN_SIZE = 12f

/** What a page holds, sūra by sūra: its name and basmala where one begins, then its āyāt. */
class PageText(val page: Int, val runs: List<AyatRun>, val names: Map<Int, String>, val basmalas: Map<Int, String>)

fun pageText(content: Content, page: Int): PageText {
    val ranges = content.parts.page(page) { content.sura(it).ayas }
    return PageText(
        page,
        ranges.map { ayatRun(content, it) },
        ranges.filter { it.from == 1 }.associate { it.sura to content.sura(it.sura).name },
        ranges.filter { it.from == 1 }.mapNotNull { r -> content.quran.basmalaOf(r.sura)?.let { r.sura to it } }.toMap(),
    )
}

/**
 * Page [page] of the muṣḥaf whole on the screen: its text at the largest size that fits (at the
 * smallest, the page scrolls), never larger than [cap] for its room (so that a page holding less,
 * a sūra's first, keeps the size of the pages around it). [sizes] keeps what was found.
 */
@Composable
fun MushafPage(
    page: PageText,
    cap: (w: Int, h: Int) -> Float,
    current: AyahRef?,
    playing: PlayingWord?,
    sizes: MutableMap<Triple<Int, Int, Int>, Float>,
    onTap: (AyahRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp)) {
        val measurer = rememberTextMeasurer(cacheSize = 0)
        val density = LocalDensity.current
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val size = remember(page.page, w, h, density) {
            sizes[Triple(page.page, w, h)] ?: run {
                val gap = with(density) { GAP.roundToPx() }
                val banner = with(density) { BANNER.roundToPx() } + gap
                fun height(f: Float): Int = page.runs.sumOf { run ->
                    val s = run.range.sura
                    (if (s in page.names) banner else 0) +
                        (page.basmalas[s]?.let { measurer.measure(it, pageStyle(f).copy(textAlign = TextAlign.Center), constraints = Constraints(maxWidth = w)).size.height + gap } ?: 0) +
                        measurer.measure(run.text, pageStyle(f), constraints = Constraints(maxWidth = w)).size.height + gap
                }
                val f = fitted(MIN_SIZE, cap(w, h)) { height(it) <= h }
                sizes[Triple(page.page, w, h)] = f
                f
            }
        }
        val style = remember(size) { pageStyle(size) }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(GAP, Alignment.CenterVertically),
        ) {
            for (run in page.runs) {
                val s = run.range.sura
                page.names[s]?.let { PageBanner(it) }
                page.basmalas[s]?.let { b ->
                    QuranText(b, playing?.atBasmala(s), style = style.copy(textAlign = TextAlign.Center), color = P.text, modifier = Modifier.fillMaxWidth())
                }
                AyatParagraph(run, style, current, playing, Modifier.fillMaxWidth(), onTap = onTap)
            }
        }
    }
}

/**
 * The largest size in [min]…[max] for which [fits] holds (to a quarter of a point), else [min].
 * A page's height grows with the square of its size, so the first guess is close.
 */
fun fitted(min: Float, max: Float, fits: (Float) -> Boolean): Float {
    if (fits(max)) return max
    if (!fits(min)) return min
    var lo = min
    var hi = max
    while (hi - lo > 0.25f) {
        val mid = (lo + hi) / 2
        if (fits(mid)) lo = mid else hi = mid
    }
    return lo
}

/** The size page [typical] (a page of median length, none of a sūra's first) fits at: no page is set larger. */
@Composable
fun rememberPageCap(content: Content, typical: Int = TYPICAL_PAGE, max: Float = MAX_SIZE): (w: Int, h: Int) -> Float {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val cache = remember(density) { HashMap<Pair<Int, Int>, Float>() }
    val page = remember(content) { pageText(content, typical) }
    return { w, h ->
        cache.getOrPut(w to h) {
            val gap = with(density) { GAP.roundToPx() }
            fitted(MIN_SIZE, max) { f -> page.runs.sumOf { measurer.measure(it.text, pageStyle(f), constraints = Constraints(maxWidth = w)).size.height + gap } <= h }
        }
    }
}

/** Page 10 holds 1,201 letters, the median of the pages without a sūra's beginning (p10 1,085, p90 1,320, most 1,503). */
const val TYPICAL_PAGE = 10
private const val MAX_SIZE = 34f
