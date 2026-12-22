package app.waraqa.ui.screens

import app.waraqa.ui.components.Light
import app.waraqa.ui.components.LitScreen
import app.waraqa.ui.components.Make
import app.waraqa.ui.components.QueueBar
import app.waraqa.ui.components.ReciteCard
import app.waraqa.ui.components.ScreenBack
import app.waraqa.ui.components.TopLine
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.waraqa.core.progress.Hiding
import app.waraqa.ui.ayahEnd
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.core.fadail.Fadila
import app.waraqa.core.playback.GapMode
import app.waraqa.core.progress.Event
import app.waraqa.core.progress.Mode
import app.waraqa.core.progress.Stats
import app.waraqa.core.quran.AyahRef
import app.waraqa.core.srs.Rating
import app.waraqa.data.AppMode
import app.waraqa.data.Content
import app.waraqa.data.TestState
import app.waraqa.playback.PlaySession
import app.waraqa.ui.components.KeepScreenOn
import app.waraqa.ui.components.Loader
import app.waraqa.ui.components.EmptyState
import app.waraqa.ui.components.Ic
import app.waraqa.ui.components.PillButton
import app.waraqa.ui.components.RatingButtons
import app.waraqa.ui.components.ReciteAyah
import app.waraqa.ui.components.rememberPlayingWord
import app.waraqa.ui.components.Visibility
import app.waraqa.ui.components.softEdges
import app.waraqa.ui.text
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import app.waraqa.ui.uiLanguage

/** Opens a full test of [f]: every āya in order, hidden, recite, reveal, rate. */
fun startTest(f: Fadila) {
    val saved = Graph.sessions.session.value?.test
    val test = if (saved != null && saved.fadilaId == f.id && saved.index < f.size) saved else TestState(f.id)
    Graph.sessions.update { it.copy(mode = AppMode.TEST, fadilaId = f.id, test = test) }
}

/**
 * Review: the āyāt due today across all faḍāʾil (muṣḥaf order), or with [testOf] a full test of
 * one faḍīla. Text hidden → recite → reveal (the āya plays) → rate, which updates FSRS.
 */
@Composable
fun ReviewScreen(testOf: String?, only: List<AyahRef>?, onClose: () -> Unit) {
    KeepScreenOn()
    val content by Graph.content.content.collectAsStateWithLifecycle()
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val progress by Graph.progress.state.collectAsStateWithLifecycle()
    val session by Graph.sessions.session.collectAsStateWithLifecycle()
    val translations by Graph.content.translations.collectAsStateWithLifecycle()
    val lang = settings.translationFor(uiLanguage)
    LaunchedEffect(settings.showTranslation, lang) { if (settings.showTranslation) Graph.content.ensureTranslation(lang) }
    val close = {
        Graph.player.pause()
        onClose()
    }
    ScreenBack(onBack = close)

    val c = content
    val test = testOf?.let { c?.fadila(it) }
    // The review queue is fixed when the screen opens (rating an āya makes it not due any more).
    // (Once the progress is read: opened by the reminder on a cold start, nothing was due yet.)
    val loaded by Graph.progress.loaded.collectAsStateWithLifecycle()
    val queue: List<AyahRef>? = remember(c, testOf, only, loaded) {
        when {
            c == null || !loaded -> null
            // A passage that no longer exists (saved before the list changed): nothing to test.
            testOf != null -> c.fadila(testOf)?.ayat ?: emptyList()
            only != null -> only
            else -> Stats.due(Graph.progress.state.value, System.currentTimeMillis(), Graph.progress.zone, c.shownAyat)
        }
    }
    // The place in the queue lives as long as that queue: made again (the screen recreated), what
    // is still due is gone through from its start, where a kept index skipped as many āyāt.
    var reviewIndex by remember(queue) { mutableIntStateOf(0) }
    var reviewGood by remember(queue) { mutableIntStateOf(0) }
    val testState = session?.test?.takeIf { it.fadilaId == testOf }
    val index = if (testOf != null) testState?.index ?: 0 else reviewIndex
    val good = if (testOf != null) testState?.good ?: 0 else reviewGood

    LitScreen(Light.TITLE) {
        if (c == null || queue == null) {
            Loader(Modifier.align(Alignment.Center))
            return@LitScreen
        }
        if (queue.isEmpty()) {
            EmptyState(stringResource(R.string.review_empty), stringResource(R.string.review_empty_body), Modifier.align(Alignment.Center), lit = true) {
                PillButton(stringResource(R.string.close), close)
            }
            return@LitScreen
        }
        if (index >= queue.size) {
            val summary = if (test != null) stringResource(R.string.test_summary, good, queue.size)
            else stringResource(R.string.review_summary, queue.size, good)
            EmptyState(stringResource(R.string.done), summary, Modifier.align(Alignment.Center), lit = true) {
                PillButton(stringResource(R.string.done), close, make = Make.Lamp)
            }
            return@LitScreen
        }
        ReviewCard(
            c = c,
            ref = queue[index],
            position = index,
            total = queue.size,
            arabicSize = settings.arabicSize,
            translation = if (settings.showTranslation) translations[lang]?.text(queue[index]) else null,
            card = progress[queue[index].key].card,
            test = test,
            onClose = close,
            onRated = { rating ->
                val ok = rating != Rating.AGAIN
                if (test != null) {
                    val next = TestState(test.id, index + 1, good + if (ok) 1 else 0)
                    if (next.index >= queue.size) {
                        Graph.progress.record(Event.Test(System.currentTimeMillis(), test.id, queue.size, next.good))
                    }
                    Graph.sessions.update { it.copy(mode = AppMode.TEST, fadilaId = test.id, test = next) }
                } else {
                    reviewIndex = index + 1
                    if (ok) reviewGood = good + 1
                    Graph.sessions.update { it.copy(mode = AppMode.REVIEW) }
                }
            },
        )
    }
}

@Composable
private fun ReviewCard(
    c: Content,
    ref: AyahRef,
    position: Int,
    total: Int,
    arabicSize: Int,
    translation: String?,
    card: app.waraqa.core.srs.SrsCard,
    test: Fadila?,
    onClose: () -> Unit,
    onRated: (Rating) -> Unit,
) {
    var revealed by remember(ref, position) { mutableStateOf(false) }
    var hint by remember(ref, position) { mutableStateOf(false) }
    val startedAt = remember(ref, position) { mutableLongStateOf(System.currentTimeMillis()) }
    val playing = rememberPlayingWord()
    val sura = c.sura(ref.sura)
    val fadila = test ?: c.fadail.firstOrNull { f -> f.ranges.any { ref in it } }
    val playTitle = fadila?.title?.text ?: sura.tname

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopLine(Ic.Close, stringResource(R.string.close), onClose, if (test != null) stringResource(R.string.test_title, test.title.text) else stringResource(R.string.review_title), subtitle = {
            Text(stringResource(R.string.review_position, position + 1, total), style = Type.label, color = P.textDim)
        })
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
            QueueBar(total, position)
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.quran_at, sura.tname, ref.aya), style = Type.name.copy(fontSize = 21.sp, lineHeight = 27.sp), color = P.text)
            Text(stringResource(if (revealed) R.string.learn_step_revealed else R.string.review_recite), style = Type.label.copy(fontSize = 15.sp), color = P.textDim)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().softEdges(0.dp, 22.dp).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 40.dp),
        ) {
            val visibility = when {
                revealed -> Visibility.FULL
                hint -> Visibility.FIRST_WORD
                else -> Visibility.HIDDEN
            }
            // What comes just before, as the cue: the end of the āya before it (the joins between
            // āyāt are what a memoriser loses first). Not for a sūra's first āya.
            if (ref.aya > 1) {
                val before = remember(ref) { Hiding.lastWords(c.text(AyahRef(ref.sura, ref.aya - 1)), CUE_WORDS) }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        "… " + before + ayahEnd(ref.aya - 1),
                        style = Type.quran((arabicSize * 0.72f).toInt()),
                        color = P.textDim,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
            ReciteCard { ReciteAyah(ref, c.text(ref), visibility, arabicSize, translation, word = playing.at(ref)) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp)) {
            if (!revealed) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(stringResource(R.string.hint), { hint = !hint }, icon = Ic.Hint, make = Make.Glass)
                    PillButton(stringResource(R.string.reveal), {
                        revealed = true
                        Graph.player.play(
                            PlaySession(fadila?.id ?: "review", playTitle, listOf(ref), 0, 0, repeatEach = 1, repeatRange = 1, gap = GapMode.NONE, basmala = false, tag = "review:$ref"),
                        )
                    }, Modifier.weight(1f), make = Make.Lamp)
                }
            } else {
                RatingButtons(card, onRate = { rating ->
                    val now = System.currentTimeMillis()
                    val mode = if (test != null) Mode.TEST else Mode.REVIEW
                    Graph.progress.record(Event.Rate(now, ref.key, rating, mode, now - startedAt.longValue))
                    onRated(rating)
                })
            }
        }
    }
}

/** Words of the āya before shown as the cue to an āya to recall. */
private const val CUE_WORDS = 3
