package app.waraqa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.sp
import app.waraqa.data.Content
import app.waraqa.ui.components.FillStar
import app.waraqa.ui.components.Light
import app.waraqa.ui.components.LocalFoot
import app.waraqa.ui.components.Make
import app.waraqa.ui.components.ReadingFrame
import app.waraqa.ui.components.RoundBtn
import app.waraqa.ui.components.ScreenBack
import app.waraqa.ui.components.TextTitle
import app.waraqa.ui.components.displaySheet
import app.waraqa.ui.components.glass
import app.waraqa.ui.components.pane
import app.waraqa.ui.components.readerTop
import app.waraqa.ui.components.scrolledPx
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import app.waraqa.core.progress.Event
import app.waraqa.core.progress.Mode
import app.waraqa.core.progress.Stats
import app.waraqa.core.srs.Rating
import app.waraqa.ui.AppViewModel
import app.waraqa.ui.components.KeepScreenOn
import app.waraqa.ui.components.PillButton
import app.waraqa.ui.components.formatInterval
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.core.fadail.Fadila
import app.waraqa.core.quran.AyahRef
import app.waraqa.data.SubRange
import app.waraqa.ui.components.Loader
import app.waraqa.ui.components.Ic
import app.waraqa.ui.components.LocalSheets
import app.waraqa.ui.components.SheetAction
import app.waraqa.ui.components.SheetSpec
import app.waraqa.ui.components.autoAudio
import app.waraqa.ui.components.ayahTajweedSheet
import app.waraqa.ui.components.rangesLabel
import app.waraqa.ui.components.readingIndex
import app.waraqa.ui.components.PlayingChip
import app.waraqa.ui.components.readingItems
import app.waraqa.ui.components.rememberFollow
import app.waraqa.ui.components.rememberPlayingWord
import app.waraqa.ui.components.sessionFor
import app.waraqa.ui.text
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import app.waraqa.ui.uiLanguage

@Composable
fun FadilaScreen(id: String, app: AppViewModel, onBack: () -> Unit) {
    KeepScreenOn()
    val content by Graph.content.content.collectAsStateWithLifecycle()
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val translations by Graph.content.translations.collectAsStateWithLifecycle()
    val np by Graph.nowPlaying.collectAsStateWithLifecycle()
    val player by Graph.player.state.collectAsStateWithLifecycle()
    val progress by Graph.progress.state.collectAsStateWithLifecycle()
    val sheets = LocalSheets.current
    val context = LocalContext.current
    val lang = settings.translationFor(uiLanguage)
    val listState = rememberLazyListState()
    LaunchedEffect(settings.showTranslation, lang) {
        if (settings.showTranslation) Graph.content.ensureTranslation(lang)
    }
    ScreenBack(onBack = onBack)

    val c = content
    val f = c?.fadila(id)

    // Opening a faḍīla downloads its āyāt for the chosen reciter (small files; then fully offline).
    // Long sūras only get the chosen range (or their first āyāt): the rest streams and is cached,
    // and a tap on the offline chip saves everything.
    val ranges by Graph.ranges.ranges.collectAsStateWithLifecycle()
    LaunchedEffect(f, settings.reciter, settings.basmala, ranges[id]) {
        if (f != null) Graph.downloads.ensure(settings.reciterInfo, autoAudio(f, settings))
    }

    val current: AyahRef? = np?.takeIf { it.fadilaId == id }?.item?.ref
    val playing = rememberPlayingWord()

    // Reopened on a passage that no longer exists (saved before the list changed): go back.
    LaunchedEffect(c, f) { if (c != null && f == null) onBack() }
    // The text follows the āya recited while it is in view; taken elsewhere, it stays there (Follow).
    val follow = rememberFollow(listState, if (current != null && c != null && f != null) readingIndex(c, f, current, leading = 1) else null, fromStart = true)

    if (c == null || f == null) {
        Box(Modifier.fillMaxSize().background(P.background)) { Loader(Modifier.align(Alignment.Center)) }
        return
    }
    val title = f.title.text
    ReadingFrame(
        Light.HEADING, { listState.scrolledPx() },
        top = {
            RoundBtn(Ic.Back, stringResource(R.string.detail_back), onBack)
            Spacer(Modifier.weight(1f))
            RoundBtn(Ic.Ayat, stringResource(R.string.reader_layout), { sheets(displaySheet(context, layouts = false)) }, Modifier.testTag("layout"))
        },
        front = { PlayingChip(follow, player.playWhenReady, current?.let { stringResource(R.string.passage_playing_at, it.toString()) }.orEmpty(), Modifier.align(Alignment.BottomCenter)) },
    ) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("reading"), state = listState,
            contentPadding = PaddingValues(top = readerTop() - 8.dp, bottom = LocalFoot.current + 28.dp),
        ) {
            item(key = "intro") { Intro(f, c, app) { ref -> sheets(ayahActions(context, app, c, f, title, ref)) } }
            readingItems(
                content = c,
                fadila = f,
                arabicSize = settings.arabicSize,
                translation = if (settings.showTranslation) translations[lang] else null,
                current = current,
                playing = playing,
                onTap = { ref -> sheets(ayahActions(context, app, c, f, title, ref)) },
            )
        }
    }
}

/** Plays from [ref], within the chosen range if it's in there. */
private fun playFrom(f: Fadila, title: String, ref: AyahRef) {
    val ayat = f.ayat
    val index = ayat.indexOf(ref)
    var range = Graph.ranges.get(f.id, f.size)
    if (index !in range.from..range.to) {
        Graph.ranges.set(f.id, null)
        range = SubRange(0, ayat.lastIndex)
    }
    Graph.player.play(sessionFor(f, title, range), start = ref)
}

/** What can be done with an āya of a passage: learn it, test it, listen to it; how solid it is, in its star. */
private fun ayahActions(context: android.content.Context, app: AppViewModel, c: Content, f: Fadila, title: String, ref: AyahRef): SheetSpec {
    val index = f.ayat.indexOf(ref)
    val range = Graph.ranges.get(f.id, f.size)
    val p = Graph.progress.state.value[ref.key]
    val strength = if (p.started) Graph.progress.fsrs.strength(p.card, System.currentTimeMillis()).toFloat() else 0f
    val name = context.getString(R.string.quran_at, c.sura(ref.sura).tname, ref.aya)
    return SheetSpec(
        title = name,
        subtitle = if (p.started) context.getString(R.string.ayah_strength, (strength * 100).toInt()) else context.getString(R.string.ayah_state_new),
        leading = { FillStar(strength, 46.dp) },
        tiles = listOf(
            SheetAction(context.getString(R.string.ayah_learn_from), Ic.Star) { app.learn(f, index) },
            SheetAction(context.getString(R.string.ayah_test), Ic.Test) { app.review(listOf(ref)) },
        ),
        actions = listOfNotNull(
            SheetAction(context.getString(R.string.ayah_play_from), Ic.Play) { playFrom(f, title, ref) },
            SheetAction(context.getString(R.string.ayah_repeat), Ic.Repeat) {
                val single = SubRange(index, index)
                Graph.ranges.set(f.id, single)
                Graph.player.play(sessionFor(f, title, single))
            },
            if (f.size < 2) null else SheetAction(context.getString(R.string.ayah_range), Ic.Range, next = {
                SheetSpec(
                    title = context.getString(R.string.range),
                    subtitle = name,
                    actions = listOf(
                        SheetAction(context.getString(R.string.ayah_range_start), Ic.Forward) { Graph.ranges.set(f.id, SubRange(index, maxOf(index, range.to))) },
                        SheetAction(context.getString(R.string.ayah_range_end), Ic.Back) { Graph.ranges.set(f.id, SubRange(minOf(index, range.from), index)) },
                    ),
                )
            }),
            if (p.started) null else SheetAction(context.getString(R.string.ayah_mark_known), Ic.Check) {
                Graph.progress.record(Event.Rate(System.currentTimeMillis(), ref.key, Rating.EASY, Mode.LEARN))
                Graph.toast(R.string.ayah_marked)
            },
            SheetAction(context.getString(R.string.tajweed_of_aya), Ic.Palette, next = { ayahTajweedSheet(context, name, c.text(ref)) }),
        ),
    )
}

/** Over a passage's text: its name, and on glass how each of its āyāt is known, with what to do next. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Intro(f: Fadila, c: Content, app: AppViewModel, onAya: (AyahRef) -> Unit) {
    val progress by Graph.progress.state.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val p = Stats.fadila(progress, f, Graph.progress.fsrs, now)
    val lang = uiLanguage
    val single = f.ranges.singleOrNull()?.takeIf { "sura" !in f.tags }
    val where = (single?.let { c.sura(it.sura).tname + ", " } ?: "") + rangesLabel(f)
    Column(Modifier.fillMaxWidth()) {
        TextTitle(f.title.ar.orEmpty(), f.title.text, where)
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).glass(32.dp).padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 18.dp)) {
            if (f.size in 2..4) {
                Row(Modifier.fillMaxWidth()) {
                    f.ayat.forEach { ref ->
                        val a = progress[ref.key]
                        Column(
                            Modifier.weight(1f).pane(20.dp, transparent = true).clickable { onAya(ref) }.padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            FillStar(if (a.started) Graph.progress.fsrs.strength(a.card, now).toFloat() else 0f, 44.dp)
                            Text(ref.aya.toString(), style = Type.title, color = P.text, modifier = Modifier.padding(top = 5.dp))
                            Text(
                                stringResource(if (!a.started) R.string.ayah_state_new else if (a.memorised && a.card.due > now) R.string.ayah_state_known else R.string.ayah_state_due),
                                style = Type.label.copy(fontSize = 13.sp, lineHeight = 17.sp), color = P.textDim, maxLines = 1,
                            )
                        }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FillStar(p.fraction, 48.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (f.size == 1) stringResource(if (p.started == 0) R.string.ayah_state_new else if (p.memorised == 1 && (p.nextDue ?: 0) > now) R.string.ayah_state_known else R.string.ayah_state_due).replaceFirstChar { it.uppercase() }
                            else stringResource(R.string.passage_known, p.memorised, p.total),
                            style = Type.title.copy(fontSize = 17.sp), color = P.text,
                        )
                        p.nextDue?.let { d ->
                            Text(if (d <= now) stringResource(R.string.progress_due_today) else stringResource(R.string.progress_due_in, formatInterval(d - now, lang)), style = Type.label, color = P.textDim)
                        }
                    }
                }
                // (A passage of a page or two: one star an āya; a long sūra's would be a wall.)
                if (f.size in 5..24) {
                    FlowRow(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        f.ayat.forEach { ref ->
                            val a = progress[ref.key]
                            FillStar(
                                if (a.started) Graph.progress.fsrs.strength(a.card, now).toFloat() else 0f, 32.dp,
                                Modifier.pane(16.dp, transparent = true).clickable { onAya(ref) }, text = ref.aya.toString(),
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(stringResource(R.string.learn), { app.learn(f) }, Modifier.weight(1.4f), make = Make.Lamp)
                if (p.started > 0) PillButton(stringResource(R.string.test), { app.test(f) }, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
