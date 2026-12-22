package app.waraqa.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.waraqa.R
import app.waraqa.core.fadail.Fadila
import app.waraqa.core.quran.AyahRef
import app.waraqa.core.quran.QuranText
import app.waraqa.data.Content
import app.waraqa.ui.ayahEnd
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type

/** Where the text shows in a list, in its items' offsets: between the room left for what floats over its top and its foot. */
internal val LazyListLayoutInfo.textTop: Int get() = viewportStartOffset + beforeContentPadding
internal val LazyListLayoutInfo.textFoot: Int get() = viewportEndOffset - afterContentPadding

/** Key of the list item showing [ref], for scrolling the reading view to it. */
fun ayahKey(ref: AyahRef): String = "a-${ref.key}"

/** Index in the list of [ref]'s block, given [leading] items before the reading items. */
fun readingIndex(content: Content, fadila: Fadila, ref: AyahRef, leading: Int): Int? {
    var i = leading
    for (range in fadila.ranges) {
        i++ // sūra header
        if (range.from == 1 && content.quran.basmalaOf(range.sura) != null) i++
        if (ref in range) return i + (ref.aya - range.from)
        i += range.size
    }
    return null
}

/**
 * The reading view of a faḍīla: per range a sūra header, the basmala when the range starts a
 * sūra (except al-Fātiḥa, where it is āya 1, and at-Tawba), then one block per āya. The text is
 * shown exactly as Tanzil writes it; [current] gets a calm highlight, nothing moves in the text.
 * With [playing], the word being recited is lit too.
 */
fun LazyListScope.readingItems(
    content: Content,
    fadila: Fadila,
    arabicSize: Int,
    translation: QuranText?,
    current: AyahRef? = null,
    playing: PlayingWord? = null,
    marks: (AyahRef) -> (@Composable () -> Unit)? = { null },
    /** The text's own title, in the first sūra heading's place (a whole sūra's; a passage's is its introduction's, over the list). */
    title: (@Composable () -> Unit)? = null,
    /** A line over an āya (a juzʾ or a ḥizb begins there), or null. */
    heading: @Composable (AyahRef) -> String? = { null },
    onTap: ((AyahRef) -> Unit)? = null,
) {
    fadila.ranges.forEachIndexed { i, range ->
        val sura = content.sura(range.sura)
        item(key = "s-$i-${range.sura}-${range.from}") {
            if (title != null) title() else if (fadila.ranges.size > 1) SuraHeader(sura.name, stringResource(R.string.sura_header, range.sura, sura.tname, range.toString()))
        }
        val basmala = if (range.from == 1) content.quran.basmalaOf(range.sura) else null
        if (basmala != null) {
            item(key = "b-$i-${range.sura}") { Basmala(basmala, arabicSize, playing?.atBasmala(range.sura)) }
        }
        for (ref in range.ayat()) {
            item(key = ayahKey(ref)) {
                heading(ref)?.let { PartLine(it, Modifier.padding(top = 14.dp, bottom = 6.dp)) }
                AyahBlock(
                    ref = ref,
                    text = content.text(ref),
                    translation = translation?.text(ref),
                    arabicSize = arabicSize,
                    highlighted = ref == current,
                    word = playing?.at(ref),
                    mark = marks(ref),
                    onTap = onTap?.let { tap -> { tap(ref) } },
                )
            }
        }
    }
}

/** A sūra's heading within a passage made of several: its name between two stars, and which of its āyāt. */
@Composable
internal fun SuraHeader(arabic: String, caption: String) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Star(Modifier.size(11.dp), P.star.copy(alpha = 0.6f))
            Text("سورة $arabic", style = Type.arabicTitle, color = P.text)
            Star(Modifier.size(11.dp), P.star.copy(alpha = 0.6f))
        }
        Text(caption, style = Type.label, color = P.textDim, textAlign = TextAlign.Center)
    }
}

/** A sūra's or a passage's title over its text: its name in Arabic, large, the same in Latin letters, what it is. */
@Composable
internal fun TextTitle(arabic: String, name: String, caption: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (arabic.isNotEmpty()) Text(arabic, style = Type.arabicTitle.copy(fontSize = 40.sp, lineHeight = 66.sp), color = P.text, textAlign = TextAlign.Center)
        Text(name, style = Type.display.copy(fontSize = 30.sp, lineHeight = 37.sp), color = P.text, textAlign = TextAlign.Center)
        Text(caption, style = Type.label, color = P.textDim, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Where a part of the muṣḥaf begins (a juzʾ, a ḥizb, a page): its name between two small stars, on a line that fades at both ends. */
@Composable
fun PartLine(text: String, modifier: Modifier = Modifier) {
    val line = P.textFaint.copy(alpha = 0.5f)
    Row(modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, line))))
        Star(Modifier.size(9.dp), P.star.copy(alpha = 0.5f))
        Text(text, style = Type.label, color = P.textDim, maxLines = 1)
        Star(Modifier.size(9.dp), P.star.copy(alpha = 0.5f))
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(line, Color.Transparent))))
    }
}

@Composable
internal fun Basmala(text: String, arabicSize: Int, word: Int?) {
    QuranText(
        text,
        word,
        style = Type.quran(arabicSize).copy(textAlign = TextAlign.Center),
        color = P.text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
    )
}

/** An āya and its meaning under it. [highlighted]: recited now, or the place asked for: on lit glass. [mark]: a small sign of its own (a favourite's). */
@Composable
fun AyahBlock(
    ref: AyahRef,
    text: String,
    translation: String?,
    arabicSize: Int,
    highlighted: Boolean,
    word: Int? = null,
    mark: (@Composable () -> Unit)? = null,
    onTap: (() -> Unit)? = null,
) {
    val lit = P.accent
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(28.dp))
            .drawBehind { if (highlighted) drawRect(Brush.verticalGradient(listOf(lit.copy(alpha = 0.15f), lit.copy(alpha = 0.05f)))) }
            .then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier)
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 14.dp),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            QuranText(text, word, style = Type.quran(arabicSize), color = P.text, modifier = Modifier.fillMaxWidth(), end = ayahEnd(ref.aya))
        }
        if (mark != null || !translation.isNullOrBlank()) {
            Row(Modifier.padding(top = 4.dp)) {
                if (mark != null) {
                    Box(Modifier.padding(top = 4.dp, end = 8.dp)) { mark() }
                }
                if (!translation.isNullOrBlank()) {
                    Text(
                        translation,
                        style = Type.translation.copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Left),
                        color = P.textDim,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * Whether a text follows the āya being recited. It does while that āya is in view: scrolled out
 * of view (by hand, or by going to another place), the text stays where the reader put it, and a
 * chip offers to come back ([PlayingChip]); scrolled back into view, or the recitation reaching
 * what is on screen, it follows again. Never a jump the reader didn't ask for.
 */
@Stable
class Follow internal constructor(private val state: LazyListState, private val fromStart: Boolean) {
    var on by mutableStateOf(false)
        internal set

    /** The list item of the āya recited, or null. */
    var index by mutableStateOf<Int?>(null)
        internal set

    /**
     * Where in its item the āya recited begins (pixels from the item's top), when an item holds
     * several āyāt (a page of the running text); null: the item is the āya.
     */
    var within by mutableStateOf<Int?>(null)
        internal set

    /** Where the āya recited is from what is shown: −1 above, 1 below, 0 in view (or nothing recited). */
    val away: Int
        get() {
            val i = index ?: return 0
            val info = state.layoutInfo
            val shown = info.visibleItemsInfo
            if (shown.isEmpty()) return 0
            val item = shown.firstOrNull { it.index == i }
            if (item != null) {
                val top = item.offset + (within ?: return if (item.offset + item.size <= info.textTop) -1 else if (item.offset >= info.textFoot) 1 else 0)
                return when {
                    top < info.textTop -> -1
                    top > info.textFoot - lowest(info.textFoot - info.textTop) -> 1
                    else -> 0
                }
            }
            return if (i < shown.first().index) -1 else 1
        }

    /** (Within an item: the āya's first line is in view above the screen's last eighth.) */
    private fun lowest(height: Int) = height / 8

    internal fun inView(i: Int): Boolean {
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == i } ?: return false
        val top = item.offset + (within ?: return item.offset + item.size > info.textTop && item.offset < info.textFoot)
        return top >= info.textTop && top <= info.textFoot - lowest(info.textFoot - info.textTop)
    }

    /** What to scroll to for item [i]: its top, or the āya's line a little under the screen's top. */
    internal fun offsetIn(): Int = within?.let { (it - TOP_ROOM).coerceAtLeast(0) } ?: 0

    /** Whether the text, where it rests, follows item [i]: it is in view (or the text is still at its very start, [fromStart]). */
    internal fun rests(i: Int) = inView(i) || (fromStart && state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0)

    /** Back to the āya recited, and following it again. */
    suspend fun resume() {
        val i = index ?: return
        on = true
        state.animateScrollToItem(i, offsetIn())
    }

    private companion object {
        const val TOP_ROOM = 24
    }
}

/**
 * [fromStart]: a text opened at its very start (a passage, under its introduction) follows what is
 * recited from there; a sūra, opened where it is read, only what is in view.
 */
@Composable
fun rememberFollow(state: LazyListState, index: Int?, fromStart: Boolean = false, within: Int? = null): Follow {
    val follow = remember(state) { Follow(state, fromStart) }
    follow.index = index
    follow.within = within
    // Whenever the text has come to rest somewhere (after the reader's scroll, or a jump to another place):
    // following is what is in view. (A jump may begin and end within a frame: the place itself is watched.)
    LaunchedEffect(state) {
        snapshotFlow { Triple(state.isScrollInProgress, state.firstVisibleItemIndex, state.layoutInfo.visibleItemsInfo.size) }.collect { (moving, _, shown) ->
            val i = follow.index
            if (!moving && shown > 0 && i != null) follow.on = follow.rests(i)
        }
    }
    // The recitation moves on: into view if followed; and followed from the moment it is in view.
    LaunchedEffect(index, within) {
        // (Nothing recited: nothing followed. What is recited next is followed if it is in view.)
        val i = index ?: run { follow.on = false; return@LaunchedEffect }
        snapshotFlow { state.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it }
        if (follow.rests(i)) follow.on = true
        if (!follow.on) return@LaunchedEffect
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == i }
        if (within != null) {
            if (follow.inView(i)) return@LaunchedEffect
        } else if (item != null && item.offset >= info.textTop && item.offset + item.size <= info.textFoot) return@LaunchedEffect
        state.animateScrollToItem(i, follow.offsetIn())
    }
    return follow
}

/** Offers to come back to the āya being recited ([playing]), when the text was taken elsewhere. */
@Composable
fun PlayingChip(follow: Follow, playing: Boolean, label: String, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val away by remember(follow) { derivedStateOf { follow.away } }
    PlayingPill(playing && away != 0 && !follow.on, if (away < 0) "↑" else "↓", label, modifier) { scope.launch { follow.resume() } }
}

/** The pill that leads back to what is recited: [arrow] says which way it is. */
@Composable
fun PlayingPill(visible: Boolean, arrow: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 2 },
        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it / 2 },
    ) {
        Row(
            Modifier
                .padding(bottom = LocalFoot.current + 12.dp)
                .height(44.dp)
                .glass(22.dp)
                .clickable(onClick = onClick)
                .padding(start = 15.dp, end = 19.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(arrow, style = Type.title, color = P.wordMark)
            Spacer(Modifier.width(9.dp))
            Text(label, style = Type.title.copy(fontSize = 15.sp), color = P.text, maxLines = 1)
        }
    }
}
