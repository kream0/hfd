package app.waraqa.ui.components

import app.waraqa.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Shadow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.core.playback.EveryAyah
import app.waraqa.core.playback.PlanItem
import app.waraqa.core.playback.WordTimings
import app.waraqa.core.quran.AyahRef
import app.waraqa.core.recite.Arabic
import app.waraqa.playback.NowPlaying
import app.waraqa.playback.PlayerProgress
import app.waraqa.ui.theme.P
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The word being recited while listening, from what is playing, the player's position and the
 * reciter's word timings. [at] is read by each āya's block: only the playing one follows the
 * position, and it recomposes when the word changes, not at each tick.
 */
class PlayingWord(
    private val np: State<NowPlaying?>,
    private val timings: State<WordTimings?>,
    private val progress: State<PlayerProgress>,
) {
    private fun of(ref: AyahRef, basmala: Boolean): Int? {
        preview.value?.let { (r, w) -> return if (!basmala && r == ref) w else null }
        val now = np.value ?: return null
        val item = now.item
        val playing = if (basmala) item is PlanItem.Basmala && item.ref.sura == ref.sura else item is PlanItem.Ayah && item.ref == ref
        if (!playing) return null
        val t = timings.value?.takeIf { it.reciter == now.reciter.id } ?: return null
        // The position of this very item: at a change of āya (or repetition) the player's position
        // can still be the previous item's end for a moment, which would light a word far in.
        val p = progress.value.takeIf { it.mediaId == item?.mediaId } ?: return null
        return t.wordAt(if (basmala) EveryAyah.BASMALA else ref, p.positionMs)
    }

    /** The word of [ref] being recited, or null when it isn't playing (or has no timings). */
    @Composable
    fun at(ref: AyahRef): Int? = remember(this, ref) { derivedStateOf { of(ref, basmala = false) } }.value

    companion object {
        /** A word shown as being recited, without playing (the screenshot test). */
        val preview = mutableStateOf<Pair<AyahRef, Int>?>(null)
    }

    /** The word of [sura]'s basmala being recited (it plays as al-Fātiḥa's first āya). */
    @Composable
    fun atBasmala(sura: Int): Int? = remember(this, sura) { derivedStateOf { of(AyahRef(sura, 1), basmala = true) } }.value
}

@Composable
fun rememberPlayingWord(): PlayingWord {
    val np = Graph.nowPlaying.collectAsStateWithLifecycle()
    val progress = Graph.player.progress.collectAsStateWithLifecycle()
    val reciter = np.value?.reciter
    val timings = produceState<WordTimings?>(null, reciter) {
        value = reciter?.let { withContext(Dispatchers.IO) { Graph.words.of(it) } }
    }
    return remember(np, timings, progress) { PlayingWord(np, timings, progress) }
}

/**
 * Qur'an [text] (and [end], the āya-end marker) with its [word] (counted as [Arabic.words] does) in
 * the marker's turquoise on a pill of the same colour: the word being recited while listening (red
 * stays for mistakes). The text itself is untouched.
 */
@Composable
fun QuranText(
    text: String,
    word: Int?,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    end: String = "",
    /** The words from this one on are behind frosted glass ([frostedLetters]); null: all are shown. */
    hiddenFrom: Int? = null,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val range = remember(text, word) { word?.let { Arabic.wordRanges(text).getOrNull(it) } }
    val mark = P.wordMark
    val tajweed = LocalTajweed.current
    val frosted = frostedLetters()
    val accent = P.accent
    val said = stringResource(R.string.text_hidden)
    val hidden = remember(text, hiddenFrom) { hiddenFrom?.let { w -> Arabic.wordRanges(text).getOrNull(w)?.first } ?: text.length }
    val shown = remember(text, end, range, mark, tajweed, hidden, frosted, accent) {
        // The letters' colours show over the marked word's.
        val spans = ArrayList<AnnotatedString.Range<SpanStyle>>()
        if (range != null && range.second <= hidden) spans += AnnotatedString.Range(SpanStyle(color = mark), range.first, range.second)
        if (tajweed != null) spans += tajweed.spans(text).filter { it.end <= hidden }
        if (hidden < text.length) spans += AnnotatedString.Range(frosted, hidden, text.length)
        if (end.isNotEmpty()) spans += AnnotatedString.Range(SpanStyle(color = accent), text.length, text.length + end.length)
        AnnotatedString(text + end, spans)
    }
    Text(
        shown,
        style = style,
        color = color,
        onTextLayout = { layout = it },
        // (What is hidden from the eyes isn't read out either.)
        modifier = modifier.then(if (hidden < text.length) Modifier.clearAndSetSemantics { contentDescription = (text.substring(0, hidden) + " " + said).trim() } else Modifier).drawBehind {
            val l = layout ?: return@drawBehind
            val (from, to) = range ?: return@drawBehind
            if (to > l.layoutInput.text.length) return@drawBehind
            val box = l.getPathForRange(from, to).getBounds()
            // The line box is tall (the text's generous line height): the pill hugs the letters.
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

/** Letters behind frosted glass: where they are and how long, not what they say. */
@Composable
fun frostedLetters(color: Color = P.text, amount: Float = 1f): SpanStyle {
    // (A text's shadow without the text: its radius is √3 deviations.)
    val radius = with(LocalDensity.current) { FROST.toPx() } / 0.57735f
    return remember(color, amount, radius) {
        SpanStyle(color = color.copy(alpha = color.alpha * (1f - amount)), shadow = if (amount <= 0f) null else Shadow(color.copy(alpha = 0.55f * amount), Offset.Zero, radius * (0.25f + 0.75f * amount)))
    }
}

private val FROST = 7.dp
