package app.waraqa.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.core.fadail.Fadila
import app.waraqa.core.playback.GapMode
import app.waraqa.core.playback.PlanItem
import app.waraqa.core.playback.PlanSpec
import app.waraqa.core.playback.QuranListening
import app.waraqa.core.playback.Reciter
import app.waraqa.core.playback.Reciters
import app.waraqa.core.quran.AyahRef
import app.waraqa.data.AppSettings
import app.waraqa.data.SubRange
import app.waraqa.download.DlStatus
import app.waraqa.playback.NowPlaying
import app.waraqa.playback.PlaySession
import app.waraqa.playback.Sleep
import app.waraqa.ui.text
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type

fun timesLabel(n: Int): String = if (n == PlanSpec.INFINITE) "∞" else n.toString()

fun gapLabel(g: GapMode): String = when (g) {
    GapMode.NONE -> "0"
    GapMode.HALF -> "× ½"
    GapMode.ONE -> "× 1"
    GapMode.ONE_HALF -> "× 1½"
}

fun speedLabel(s: Float): String = if (s == 1f) "× 1" else "× ${"%.2f".format(java.util.Locale.US, s).trimEnd('0').trimEnd('.')}"

/** "2:255, reading 3 of 5" for the playing item. */
@Composable
fun itemLabel(item: PlanItem?): String = when (item) {
    null -> ""
    is PlanItem.Basmala -> stringResource(R.string.basmala_label)
    is PlanItem.Ayah -> when (item.of) {
        1 -> item.ref.toString()
        PlanSpec.INFINITE -> stringResource(R.string.player_reading_nth, item.ref.toString(), item.rep)
        else -> stringResource(R.string.player_reading_of, item.ref.toString(), item.rep, item.of)
    }
    is PlanItem.Gap -> stringResource(R.string.player_silence, item.ref.toString())
}

/** "18:1–10", "2:255", or "All" for the whole faḍīla. */
@Composable
fun rangeLabel(f: Fadila, r: SubRange): String {
    val ayat = f.ayat
    if (r.from == 0 && r.to == ayat.lastIndex) return stringResource(R.string.chip_all)
    val a = ayat[r.from]
    val b = ayat[r.to]
    return when {
        a == b -> a.toString()
        a.sura == b.sura -> "$a–${b.aya}"
        else -> "$a–$b"
    }
}

fun sessionFor(f: Fadila, title: String, r: SubRange): PlaySession =
    PlaySession(f.id, title, f.ayat.subList(r.from, r.to + 1), r.from, r.to)

/**
 * Whether [refs], as [reciter] recites them, are on the phone, as a line among the player's
 * settings: what is missing is saved at a tap. Nothing to say, nothing shown: a passage is saved
 * by itself when opened ([optional] false), and says so only while it isn't whole. A sūra of the
 * Qur'an section streams unless asked ([optional]): its line offers to save it, then says it is.
 */
@Composable
private fun OfflineLine(reciter: Reciter, refs: List<AyahRef>, optional: Boolean) {
    val files by Graph.audio.files.collectAsStateWithLifecycle()
    val tasks by Graph.downloads.tasks.collectAsStateWithLifecycle()
    val progress = Graph.downloads.progress(reciter, refs, files, tasks)
    val keys = refs.map { Graph.audio.key(reciter, it) }
    val failed = keys.any { tasks[it]?.status == DlStatus.FAILED }
    val waiting = keys.any { tasks[it]?.status == DlStatus.WAITING_NETWORK }
    val active = keys.any { tasks[it] != null }
    val saved = progress >= 1f
    if (saved && !optional) return
    // (Under a hundredth: the basmala alone may be there, saved with a passage.)
    val offer = optional && progress < 0.01f && !active
    val value = when {
        saved -> stringResource(R.string.offline_saved)
        offer -> stringResource(R.string.offline_save)
        failed -> stringResource(R.string.offline_failed)
        waiting -> stringResource(R.string.offline_waiting)
        active -> stringResource(R.string.offline_saving, (progress * 100).toInt())
        else -> stringResource(R.string.offline_partial, (progress * 100).toInt())
    }
    SheetLine(Ic.Download, stringResource(R.string.offline), value, lit = failed, enabled = !saved, arrow = false) { Graph.downloads.ensure(reciter, refs) }
}

/** The āya files a faḍīla needs with the current settings (its āyāt, plus the basmala). */
fun neededAudio(f: Fadila, s: AppSettings): List<AyahRef> {
    val needsBasmala = s.basmala && f.ranges.any { it.from == 1 && it.sura != 1 && it.sura != 9 }
    return if (needsBasmala) f.ayat + app.waraqa.core.playback.EveryAyah.BASMALA else f.ayat
}

/**
 * What opening a faḍīla downloads by itself: everything, except for long sūras (al-Baqara is
 * ~90 MB), where only the chosen range, or the first [LONG_PREFETCH] āyāt, are fetched.
 */
fun autoAudio(f: Fadila, s: AppSettings): List<AyahRef> {
    val all = neededAudio(f, s)
    if (!f.isLong) return all
    val r = Graph.ranges.get(f.id, f.size)
    val whole = r.from == 0 && r.to == f.ayat.lastIndex
    val part = if (whole) f.ayat.take(LONG_PREFETCH) else f.ayat.subList(r.from, r.to + 1)
    return part + all.filter { it == app.waraqa.core.playback.EveryAyah.BASMALA }
}

private const val LONG_PREFETCH = 10

/** Whether the player holds [id] as its own screen plays it: not one āya of it a lesson or a review last played (their sessions carry a tag). */
fun NowPlaying.plays(id: String): Boolean = fadilaId == id && session.tag == null

/** What listening to a text is, for the bar and the full player: a passage, or a sūra of the Qur'an section. */
internal class Listening(val id: String, val title: String, val fadila: Fadila?, val sura: Int?, val ayat: List<AyahRef>)

@Composable
internal fun listening(id: String): Listening? {
    val content by Graph.content.content.collectAsStateWithLifecycle()
    val c = content ?: return null
    val sura = QuranListening.suraOf(id)
    if (sura != null) {
        val meta = c.suras.getOrNull(sura - 1) ?: return null
        return remember(sura, meta) { Listening(id, meta.tname, null, sura, QuranListening.ayat(sura, meta.ayas)) }
    }
    val f = c.fadila(id) ?: return null
    val title = f.title.text
    return remember(f, title) { Listening(id, title, f, null, f.ayat) }
}

/** Starts listening to [l] as its screen does: a sūra from the āya at the top of its text (where it is being read), a passage's chosen range. */
internal fun startListening(l: Listening) {
    val f = l.fadila
    if (f != null) Graph.player.play(sessionFor(f, l.title, Graph.ranges.get(f.id, f.size)))
    else l.sura?.let { n -> Graph.playSura(n, Graph.reading.of(n)?.takeIf { it.aya > 1 }) }
}

/** The app listening to [l], as [l] says it: the āya and which reading of it; a sūra's āya. */
@Composable
internal fun nowReading(np: NowPlaying?, sura: Boolean): String {
    val item = np?.item
    return if (sura && item is PlanItem.Ayah) stringResource(R.string.player_aya, item.ref.aya) else itemLabel(item)
}

/**
 * The full player, behind the bar: where the listening is, the transport, and how it is listened
 * to. [strict]: opened from the text's own screen, where an āya of it left by a lesson isn't the
 * text being listened to (Play then starts the text). [onShow]: opened elsewhere, a button that
 * opens the text.
 */
fun playerSheet(id: String, title: String, strict: Boolean, onShow: (() -> Unit)? = null): SheetSpec = SheetSpec(
    title = title,
    trailing = onShow?.let { show ->
        {
            val close = LocalSheetClose.current
            RoundBtn(Ic.Book, stringResource(R.string.player_show), {
                close()
                show()
            }, make = Make.Flat)
        }
    },
    content = { FullPlayer(id, title, strict, onShow) },
)

/** The settings chosen on the player itself: a tile shows each, pressed it opens its choices under the tiles. */
private enum class Tile { EACH, WHOLE, GAP, SPEED }

@Composable
private fun FullPlayer(id: String, title: String, strict: Boolean, onShow: (() -> Unit)?) {
    val sheets = LocalSheets.current
    val context = LocalContext.current
    val np by Graph.nowPlaying.collectAsStateWithLifecycle()
    val ui by Graph.player.state.collectAsStateWithLifecycle()
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val ranges by Graph.ranges.ranges.collectAsStateWithLifecycle()
    val place by Graph.reading.place.collectAsStateWithLifecycle()
    val of = listening(id)
    val f = of?.fadila
    val sura = of?.sura
    val held = np
    val loaded = held != null && held.fadilaId == id && (!strict || held.session.tag == null)
    val playing = loaded && ui.playWhenReady && !ui.ended
    val range = remember(ranges, f) { f?.let { Graph.ranges.get(it.id, it.size) } }
    val resumeAt = place?.takeIf { it.sura == sura && it.aya > 1 }
    // A sūra: the reciter chosen for the section, or the one who takes over where that one has no āyāt.
    val choice = settings.quranChoice
    val reciter = if (of != null && sura != null) remember(choice, of.ayat) { Graph.quranReciter(of.ayat, settings) } else settings.reciterInfo
    // A setting's own sheet comes back here once chosen.
    val back = { playerSheet(id, title, strict, onShow) }
    var tile by rememberSaveable { mutableStateOf<Tile?>(null) }

    Column(Modifier.fillMaxWidth()) {
        // Where the recitation is; before it, where it would begin.
        val where = if (loaded) nowReading(held, sura != null)
            else resumeAt?.let { stringResource(R.string.player_from_aya, it.aya) } ?: range?.let { r -> f?.let { rangeLabel(it, r) } }
        if (where != null) Text(
            where, style = Type.label.copy(fontSize = 15.sp), color = P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp),
        )
        if (loaded) PositionBar(ui.durationMs) else Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundBtn(Ic.Previous, stringResource(R.string.player_previous), { Graph.player.previousAyah() }, make = Make.Bare, iconSize = 28.dp, enabled = loaded)
            RoundBtn(
                if (playing) Ic.Pause else Ic.Play, stringResource(if (playing) R.string.player_pause else R.string.player_listen),
                { if (loaded) Graph.player.togglePlay() else of?.let(::startListening) }, make = Make.Lamp, size = 78.dp, iconSize = 34.dp,
            )
            RoundBtn(Ic.Next, stringResource(R.string.player_next), { Graph.player.nextAyah() }, make = Make.Bare, iconSize = 28.dp, enabled = loaded)
        }
        @Composable
        fun tile(which: Tile, icon: ImageVector, label: Int, value: String, modifier: Modifier) =
            SettingTile(icon, stringResource(label), value, tile == which, modifier) { tile = if (tile == which) null else which }
        // A sūra plays through, then the next: the repeats and the pauses are the passages'.
        if (f != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tile(Tile.EACH, Ic.Repeat, R.string.repeat_each_short, "× " + timesLabel(settings.repeatEach), Modifier.weight(1f))
                tile(Tile.WHOLE, Ic.Range, R.string.repeat_range_short, "× " + timesLabel(settings.repeatRange), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (f != null) tile(Tile.GAP, Ic.Gap, R.string.gap_short, if (settings.gap == GapMode.NONE) stringResource(R.string.gap_none) else gapLabel(settings.gap), Modifier.weight(1f))
            tile(Tile.SPEED, Ic.Speed, R.string.speed, speedLabel(settings.speed), Modifier.weight(1f))
        }
        AnimatedVisibility(tile != null) {
            val shown = remember { mutableStateOf(tile) }.also { if (tile != null) it.value = tile }.value
            Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                val note = when (shown) {
                    Tile.EACH -> R.string.repeat_each_body
                    Tile.WHOLE -> R.string.repeat_range_body
                    Tile.GAP -> R.string.gap_body
                    else -> null
                }
                if (note != null) Text(stringResource(note), style = Type.label, color = P.textDim, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp))
                when (shown) {
                    Tile.EACH -> AppSettings.REPEAT_EACH.let { v -> Segmented(v.map { timesLabel(it) }, v.indexOf(settings.repeatEach).coerceAtLeast(0), { i -> Graph.settings.update { it.copy(repeatEach = v[i]) } }) }
                    Tile.WHOLE -> AppSettings.REPEAT_RANGE.let { v -> Segmented(v.map { timesLabel(it) }, v.indexOf(settings.repeatRange).coerceAtLeast(0), { i -> Graph.settings.update { it.copy(repeatRange = v[i]) } }) }
                    Tile.GAP -> Segmented(
                        GapMode.entries.map { if (it == GapMode.NONE) stringResource(R.string.gap_none) else gapLabel(it) }, settings.gap.ordinal,
                        { i -> Graph.settings.update { it.copy(gap = GapMode.entries[i]) } },
                    )
                    Tile.SPEED -> AppSettings.SPEEDS.let { v -> Segmented(v.map { speedLabel(it).removePrefix("× ") }, v.indexOf(settings.speed).let { if (it < 0) v.indexOf(1f) else it }, { i -> Graph.settings.update { it.copy(speed = v[i]) } }) }
                    null -> Unit
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (sura != null) {
            SheetLine(
                Ic.Person, stringResource(R.string.reciter),
                if (reciter.id == choice.id) reciter.name else stringResource(R.string.quran_reciter_instead, reciter.short, choice.short),
            ) { sheets(quranReciterSheet(context, choice.id).thenBack(back)) }
        } else {
            SheetLine(Ic.Person, stringResource(R.string.reciter), settings.reciterInfo.name) { sheets(reciterSheet(context, settings.reciter).thenBack(back)) }
        }
        if (f != null && range != null) {
            SheetLine(Ic.Range, stringResource(R.string.range), rangeLabel(f, range), lit = range.from != 0 || range.to != f.ayat.lastIndex) { sheets(rangeSheet(context, f, title)) }
        }
        val sleep = if (loaded) held?.sleep else null
        SheetLine(Ic.Moon, stringResource(R.string.sleep), sleepLabel(sleep).ifEmpty { stringResource(R.string.sleep_off) }, lit = sleep != null) {
            sheets((if (sura != null) sleepSheet(context, sleep, context.getString(R.string.sleep_end_sura)) else sleepSheet(context, sleep)).thenBack(back))
        }
        if (f != null) OfflineLine(settings.reciterInfo, neededAudio(f, settings), optional = false)
        else if (of != null && sura != null) {
            OfflineLine(reciter, remember(of.ayat) { if (sura != 1 && sura != 9) of.ayat + app.waraqa.core.playback.EveryAyah.BASMALA else of.ayat }, optional = true)
        }
    }
}

/** How it is listened to, one tile a setting: its name, what is chosen; lit while its choices are open. */
@Composable
private fun SettingTile(icon: ImageVector, label: String, value: String, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.then(if (open) Modifier.chosen(24.dp) else Modifier.pane(24.dp, high = true)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = P.textDim, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = Type.label.copy(fontWeight = FontWeight.Medium), color = P.textDim, maxLines = 1)
        }
        Spacer(Modifier.height(5.dp))
        Text(value, style = Type.figure.copy(fontSize = 23.sp, lineHeight = 28.sp), color = if (open) P.onSelected else P.text, maxLines = 1)
    }
}

/** A sheet whose choices come back to [back] (the full player) once made, where they closed everything. */
private fun SheetSpec.thenBack(back: () -> SheetSpec): SheetSpec =
    copy(actions = actions.map { a -> if (a.next != null) a else a.copy(next = { a.onClick(); back() }) })

/**
 * Where the āya playing is, to drag. On its own: the position changes ten times a second, and
 * read in a panel it had the whole panel drawn again each time.
 */
@Composable
private fun PositionBar(durationMs: Long) {
    val progress by Graph.player.progress.collectAsStateWithLifecycle()
    val fraction = if (durationMs > 0) progress.positionMs.toFloat() / durationMs else 0f
    SeekBar(
        progress = fraction,
        onSeek = { p -> if (durationMs > 0) Graph.player.seekTo((p * durationMs).toLong()) },
        modifier = Modifier.padding(top = 6.dp),
        height = 24.dp,
    )
}

@Composable
private fun sleepLabel(sleep: Sleep?): String = when (sleep) {
    null -> ""
    Sleep.EndOfFadila -> stringResource(R.string.sleep_chip_end)
    is Sleep.At -> stringResource(R.string.sleep_minutes, ((sleep.endsAtMs - System.currentTimeMillis()) / 60_000 + 1).coerceAtLeast(1).toInt())
}

// ---------------------------------------------------------------------- sheets

fun reciterSheet(context: android.content.Context, current: String) = SheetSpec(
    title = context.getString(R.string.reciter),
    actions = Reciters.ALL.map { r ->
        SheetAction(
            label = r.name, body = r.style, chosen = r.id == current,
        ) { Graph.settings.update { it.copy(reciter = r.id) } }
    },
)

/**
 * The Qur'an section's reciter. A whole-sūra recitation says how many sūras it is cut into āyāt
 * for: it recites those, and [QuranListening.FALLBACK] the others.
 */
fun quranReciterSheet(context: android.content.Context, current: String): SheetSpec {
    val sizes = Graph.content.content.value?.suras?.map { it.ayas }.orEmpty()
    // How many sūras a whole-sūra recitation is cut into āyāt for: said only while some are missing.
    val cut = Reciters.ALL.filter { it.timings != null }.associateWith { r ->
        val t = Graph.timings.of(r)
        sizes.indices.count { i -> QuranListening.has(r, t, QuranListening.ayat(i + 1, sizes[i])) }
    }.filterValues { it < sizes.size }
    return SheetSpec(
        title = context.getString(R.string.reciter),
        subtitle = if (cut.isEmpty()) context.getString(R.string.quran_reciter_body_all)
        else context.getString(R.string.quran_reciter_body, QuranListening.FALLBACK.short),
        actions = Reciters.ALL.map { r ->
            val partial = cut[r]?.let { " · " + context.getString(R.string.quran_reciter_suras, it, sizes.size) }.orEmpty()
            SheetAction(
                label = r.name, body = r.style + partial, chosen = r.id == current,
            ) { Graph.settings.update { it.copy(quranReciter = r.id) } }
        },
    )
}

/** The timer; [end]: what "at the end" stops after (the faḍīla, or the sūra in the Qur'an section). */
fun sleepSheet(context: android.content.Context, now: Sleep?, end: String = context.getString(R.string.sleep_end)) = SheetSpec(
    title = context.getString(R.string.sleep),
    actions = listOf(
        SheetAction(context.getString(R.string.sleep_off), chosen = now == null) { Graph.player.cancelSleep() },
        SheetAction(end, chosen = now == Sleep.EndOfFadila) { Graph.player.sleepAtEnd() },
        SheetAction(context.getString(R.string.sleep_minutes, 15), chosen = false) { Graph.player.sleepAfter(15) },
        SheetAction(context.getString(R.string.sleep_minutes, 30), chosen = false) { Graph.player.sleepAfter(30) },
        SheetAction(context.getString(R.string.sleep_minutes, 60), chosen = false) { Graph.player.sleepAfter(60) },
    ),
)

fun rangeSheet(context: android.content.Context, f: Fadila, title: String) = SheetSpec(
    title = context.getString(R.string.range),
    subtitle = context.getString(R.string.range_body),
    content = {
        val ranges by Graph.ranges.ranges.collectAsStateWithLifecycle()
        val r = remember(ranges) { Graph.ranges.get(f.id, f.size) }
        val ayat = f.ayat
        val close = LocalSheetClose.current
        Column {
            RangeStepper(context.getString(R.string.range_from), ayat[r.from], r.from > 0, r.from < r.to,
                onMinus = { Graph.ranges.set(f.id, r.copy(from = r.from - 1)) },
                onPlus = { Graph.ranges.set(f.id, r.copy(from = r.from + 1)) })
            Spacer(Modifier.height(8.dp))
            RangeStepper(context.getString(R.string.range_to), ayat[r.to], r.to > r.from, r.to < ayat.lastIndex,
                onMinus = { Graph.ranges.set(f.id, r.copy(to = r.to - 1)) },
                onPlus = { Graph.ranges.set(f.id, r.copy(to = r.to + 1)) })
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(context.getString(R.string.range_whole), { Graph.ranges.set(f.id, null) }, Modifier.weight(1f))
                PillButton(context.getString(R.string.player_listen), {
                    Graph.player.play(sessionFor(f, title, Graph.ranges.get(f.id, f.size)))
                    close()
                }, Modifier.weight(1f), make = Make.Lamp)
            }
        }
    },
)

@Composable
private fun RangeStepper(label: String, ref: AyahRef, canMinus: Boolean, canPlus: Boolean, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.title, color = P.textDim, modifier = Modifier.weight(1f))
        StepButton("−", label, canMinus, onMinus)
        Text(ref.toString(), style = Type.figure.copy(fontSize = 25.sp), color = P.text, modifier = Modifier.width(104.dp), maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        StepButton("+", label, canPlus, onPlus)
    }
}
