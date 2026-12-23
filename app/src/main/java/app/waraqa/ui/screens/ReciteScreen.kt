package app.waraqa.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.core.playback.QuranListening
import app.waraqa.core.quran.QuranSearch
import app.waraqa.core.recite.Arabic
import app.waraqa.core.recite.ReciteTarget
import app.waraqa.core.recite.WordStatus
import app.waraqa.core.tajweed.Rule
import app.waraqa.core.tajweed.TajweedCheck
import app.waraqa.recite.ModelState
import app.waraqa.recite.ModelStore
import app.waraqa.recite.ReciteEngine
import app.waraqa.recite.ReciteLevel
import app.waraqa.recite.ReciteSession
import app.waraqa.recite.ReciteUi
import app.waraqa.ui.ayahEnd
import app.waraqa.ui.components.FillStar
import app.waraqa.ui.components.Ic
import app.waraqa.ui.components.KeepScreenOn
import app.waraqa.ui.components.Light
import app.waraqa.ui.components.LitScreen
import app.waraqa.ui.components.LocalSheets
import app.waraqa.ui.components.Make
import app.waraqa.ui.components.PillButton
import app.waraqa.ui.components.RoundBtn
import app.waraqa.ui.components.ScreenBack
import app.waraqa.ui.components.SectionLabel
import app.waraqa.ui.components.SeekBar
import app.waraqa.ui.components.SheetSpec
import app.waraqa.ui.components.TopLine
import app.waraqa.ui.components.Veil
import app.waraqa.ui.components.frostedLetters
import app.waraqa.ui.components.glass
import app.waraqa.ui.components.lamp
import app.waraqa.ui.components.levelName
import app.waraqa.ui.components.reciteLevelSheet
import app.waraqa.ui.components.ruleName
import app.waraqa.ui.components.screenLocale
import app.waraqa.ui.components.softEdges
import app.waraqa.ui.components.starPath
import app.waraqa.ui.components.tajweedColor
import app.waraqa.ui.components.voicePanes
import app.waraqa.ui.text
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import kotlinx.coroutines.flow.StateFlow

/** Āyāt away past which a place found is shown at once (not scrolled to). */
private const val FAR_AYAT = 6

/**
 * Reciting aloud: words light up as they are recited, mistakes in red. A passage given, or
 * anywhere in the Qur'an: the screen then listens for what is being said, shows what it hears
 * while it looks for it, and becomes that place's sūra once it is found, followed from there
 * ([ReciteSession.Anywhere]). Opened by the microphone, it listens at once.
 */
@Composable
fun ReciteScreen(onClose: () -> Unit) {
    val session by Graph.recite.collectAsStateWithLifecycle()
    val s = session
    if (s == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val ui by s.ui.collectAsStateWithLifecycle()
    val content by Graph.content.content.collectAsStateWithLifecycle()
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val whisperModel by Graph.speech.state.collectAsStateWithLifecycle()
    val ctcModel by Graph.speechCtc.state.collectAsStateWithLifecycle()
    // The CTC model is the one to have unless the owner keeps to Whisper; Whisper reads until it is there.
    val best = settings.reciteEngine == ReciteEngine.BEST
    // (Tilawa fetches its own model when it first listens: ReciteUi.download.)
    val tilawa = settings.reciteEngine == ReciteEngine.TILAWA
    val ready = tilawa || whisperModel is ModelState.Ready || (best && ctcModel is ModelState.Ready)
    val speaking by s.speaking.collectAsStateWithLifecycle()
    val listeningWith by s.mic.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val sheets = LocalSheets.current
    val showText = settings.reciteShowText
    // (Said in the screen's own line of notices, not over the text: no toast.)
    var denied by remember(s) { mutableStateOf(false) }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) s.start()
    }
    fun listen() {
        denied = false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) s.start()
        else mic.launch(Manifest.permission.RECORD_AUDIO)
    }
    ScreenBack(onBack = onClose)
    // The microphone opened this: it listens without another tap, once the model is on the phone.
    var began by remember(s) { mutableStateOf(false) }
    LaunchedEffect(s, ready) {
        if (ready && !began && !ui.listening && !ui.done && ReciteSession.listensAtOnce) {
            began = true
            listen()
        }
    }

    // The screen stays on while the verses are shown (listening or not).
    KeepScreenOn()

    // A passage; or a sūra of the Qur'an section, with the āya the recitation is at.
    val sura = QuranListening.suraOf(ui.id)
    val name = when {
        ui.locating -> sura?.let { content?.suras?.getOrNull(it - 1)?.tname }
        sura != null -> content?.suras?.getOrNull(sura - 1)?.tname?.let { n -> ui.targets.getOrNull(ui.next?.first ?: 0)?.ref?.let { stringResource(R.string.reader_place, n, it.aya) } ?: n }
        else -> content?.fadila(ui.id)?.title?.text
    }
    LitScreen(Light.TITLE) { Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopLine(
            Ic.Close, stringResource(R.string.close), onClose, name ?: stringResource(R.string.recite),
            subtitle = { StatusLine(ui) },
            // What a mistake does (free: the recitation waits; strict: it is marked; tajwīd).
            trailing = { PillButton(stringResource(levelName(settings.reciteLevel)), { sheets(reciteLevelSheet(context)) }, Modifier.testTag("recite-level"), make = Make.Glass, height = 48.dp) },
        )
        if (ui.done && ui.results.isNotEmpty()) {
            Summary(ui, tajweed = settings.reciteLevel == ReciteLevel.TAJWEED, settings.arabicSize, onAgain = { Graph.openRecite(ui.id, ui.targets.map { t -> t.ref }) }, onClose, Modifier.weight(1f))
            return@Column
        }
        // (How far through a passage; a sūra recited from anywhere has no such end.)
        if (sura == null && !ui.locating) ProgressLine(ui, Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp))
        when {
            tilawa -> {}
            !best -> ModelCard(Graph.speech, whisperModel, R.string.recite_model_needed)
            whisperModel is ModelState.Ready -> ModelCard(Graph.speechCtc, ctcModel, R.string.recite_model_upgrade, keepOld = true)
            else -> ModelCard(Graph.speechCtc, ctcModel, R.string.recite_model_ctc_needed)
        }

        val list = rememberLazyListState()
        // The āya being recited comes into view when it isn't (its word then keeps itself there,
        // AyahWords: a long āya runs over more lines than the screen holds).
        LaunchedEffect(ui.id, ui.next?.first ?: ui.view) {
            val a = ui.next?.first ?: ui.view ?: return@LaunchedEffect
            val seen = list.layoutInfo.visibleItemsInfo
            // (A place found far into a sūra is shown at once, not scrolled to through the sūra.)
            if (seen.none { it.index == a }) {
                if (seen.isEmpty() || kotlin.math.abs(a - list.firstVisibleItemIndex) > FAR_AYAT) list.scrollToItem(a) else list.animateScrollToItem(a)
            }
        }
        // Where each āya's words begin among all the words (the long vowels not held are named by word).
        val firstWord = remember(ui.targets) { ui.targets.runningFold(0) { n, t -> n + t.words.size } }
        // No place yet. Nothing to show meanwhile: what to do. A page was open: it stays, to read from.
        if (ui.locating && ui.targets.isEmpty()) Locating(ui, content, onChoose = { s.choose(it) }, Modifier.weight(1f))
        else Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize().softEdges(22.dp, 22.dp), state = list, contentPadding = PaddingValues(top = 22.dp, bottom = 40.dp)) {
            itemsIndexed(ui.targets) { a, t ->
                // (Kept while the findings are the same: a new map each time would have every āya drawn again.)
                val faults = remember(ui.tajweed, t, a) { if (ui.tajweed.isEmpty()) emptyMap() else t.words.indices.mapNotNull { w -> ui.tajweed[firstWord[a] + w]?.let { w to it } }.toMap() }
                val unclear = remember(ui.unclear, t, a) { if (ui.unclear.isEmpty()) emptyMap() else t.words.indices.mapNotNull { w -> ui.unclear[firstWord[a] + w]?.let { w to it } }.toMap() }
                AyahWords(
                    t, ui.status.getOrNull(a).orEmpty(), current = ui.next?.takeIf { it.first == a }?.second, showText, settings.arabicSize, Modifier.padding(horizontal = 16.dp),
                    faults = faults, onFault = { w, f -> sheets(faultSheet(context, t.words[w], f)) },
                    unclear = unclear, onUnclear = { w, at -> sheets(unclearSheet(t.words[w], at)) },
                )
            }
            }
            Veil(36.dp, Modifier.align(Alignment.BottomCenter))
        }

        // Looked for under the page: what is heard, and the places that say it when there are several.
        if (ui.locating && ui.targets.isNotEmpty()) {
            ui.heard?.let {
                Text(it, style = Type.arabicTitle.copy(fontSize = 18.sp, lineHeight = 30.sp, textAlign = TextAlign.Center), color = P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            }
            if (ui.candidates.isNotEmpty() && content != null) {
                Text(stringResource(R.string.recite_places), style = Type.label, color = P.textDim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                    ui.candidates.forEach { hit -> PillButton(stringResource(R.string.quran_at, content!!.sura(hit.ref.sura).tname, hit.ref.aya), { s.choose(hit) }, make = Make.Glass, height = 44.dp) }
                }
            }
        }
        // One line of notices between the text and the microphone, always there (nothing moves
        // when one comes, nothing is covered): the one that matters most, in one form.
        val live = ui.listening && !ui.done
        val there = ui.elsewhere
        val notice = when {
            ui.error == ReciteSession.ERROR_MODEL -> Notice(stringResource(R.string.recite_unavailable), Tone.ERROR)
            ui.error == ReciteSession.ERROR_MIC || denied -> Notice(stringResource(R.string.recite_mic_denied), Tone.ERROR)
            // Another place of the Qur'an says what is recited: offered, never gone to unasked.
            live && there != null && content != null -> Notice(
                stringResource(R.string.recite_elsewhere), Tone.INFO,
                action = stringResource(R.string.quran_at, content!!.sura(there.sura).tname, there.aya), onClick = { s.goElsewhere() },
            )
            // What was said isn't the text from the marker: the recitation waits there (said at
            // once for a word of the text said differently, after two phrases of something else).
            live && ui.lost -> Notice(stringResource(if (showText) R.string.recite_lost else R.string.recite_lost_hidden), Tone.INFO)
            live && ui.waiting -> Notice(stringResource(if (showText) R.string.recite_wait else R.string.recite_wait_hidden), Tone.INFO)
            live && ui.muffled -> Notice(stringResource(R.string.recite_muffled), Tone.WARN)
            // Which microphone listens, when there is a choice: with earbuds connected, a tap switches (listening goes on).
            else -> listeningWith?.takeIf { it.headset || it.headsetAvailable }?.let { m ->
                Notice(
                    if (m.headset) stringResource(R.string.recite_mic_headset, m.name ?: stringResource(R.string.recite_mic_earbuds)) else stringResource(R.string.recite_mic_phone_switch),
                    Tone.QUIET,
                    onClick = {
                        Graph.settings.update { it.copy(reciteHeadset = !m.headset) }
                        s.restartListening()
                    },
                )
            }
        }
        NoticeLine(notice)
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // The next word, asked for: from memory only (reading, it is on the screen).
            if (!showText && !ui.locating) RoundBtn(Ic.Hint, stringResource(R.string.recite_hint), { s.hint() })
            else Spacer(Modifier.size(48.dp))
            MicButton(listening = ui.listening, speaking = speaking, level = s.level, enabled = ready && !ui.done) {
                if (ui.listening) s.stop() else listen()
            }
            RoundBtn(
                if (showText) Ic.Hidden else Ic.Visible, stringResource(if (showText) R.string.recite_hide_text else R.string.recite_show_text),
                { Graph.settings.update { it.copy(reciteShowText = !it.reciteShowText) } },
            )
        }
    } }
}

private enum class Tone { INFO, WARN, ERROR, QUIET }

/** What the screen has to say under the text: [text], how grave ([tone]), and what a tap does ([action] names it). */
private data class Notice(val text: String, val tone: Tone, val action: String? = null, val onClick: (() -> Unit)? = null)

/**
 * The line of notices: a place of its own, as high with nothing to say, so that a notice neither
 * moves the text nor covers it or the microphone. Each in the same form, a soft pill in the
 * colour of how grave it is; the quiet ones (which microphone listens) are plain text.
 */
@Composable
private fun NoticeLine(notice: Notice?) {
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 4.dp).testTag("recite-notice"), contentAlignment = Alignment.Center) {
        AnimatedContent(
            notice, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, contentKey = { it?.text to it?.action }, label = "notice",
        ) { n ->
            if (n == null) Spacer(Modifier.height(1.dp)) else {
                val color = when (n.tone) {
                    Tone.INFO, Tone.WARN -> P.wordMark
                    Tone.ERROR -> P.error
                    Tone.QUIET -> P.textDim
                }
                val quiet = n.tone == Tone.QUIET
                Row(
                    Modifier
                        .heightIn(min = 42.dp)
                        .then(if (quiet) Modifier.clip(RoundedCornerShape(21.dp)) else Modifier.glass(21.dp))
                        .then(if (n.onClick != null) Modifier.clickable(role = Role.Button, onClick = n.onClick) else Modifier)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!quiet) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(n.text, style = Type.label.copy(fontSize = 15.sp), color = if (quiet) color else P.text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (n.action != null) {
                        Spacer(Modifier.width(12.dp))
                        Text(n.action, style = Type.labelBold.copy(fontSize = 15.sp), color = P.accent, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Under the title: how far the recitation is and its mistakes, or what the microphone is at. */
@Composable
private fun StatusLine(ui: ReciteUi) {
    val total = remember(ui.targets) { ui.targets.sumOf { it.words.size } }
    val recited = ui.status.sumOf { a -> a.count { it != WordStatus.PENDING } }
    val mistakes = ui.status.sumOf { a -> a.count { it == WordStatus.WRONG || it == WordStatus.MISSED || it == WordStatus.HINTED } }
    val whole = QuranListening.suraOf(ui.id) != null
    val text = when {
        ui.download != null -> stringResource(R.string.recite_downloading, (ui.download * 100).toInt())
        ui.loading -> stringResource(R.string.recite_loading)
        ui.locating && ui.listening && ui.heard != null -> stringResource(R.string.recite_locating)
        ui.locating && ui.listening -> stringResource(R.string.recite_listening_anywhere)
        ui.locating -> stringResource(R.string.recite_tap)
        ui.next == null -> stringResource(R.string.recite_done)
        !ui.listening && recited == 0 -> stringResource(R.string.recite_tap)
        // (A sūra's place is in the title, and it has no end to count towards.)
        recited == 0 || whole && ui.listening && mistakes == 0 -> stringResource(if (ui.listening) R.string.recite_listening else R.string.recite_tap)
        whole && mistakes == 0 -> stringResource(R.string.recite_tap)
        mistakes > 0 -> pluralStringResource(R.plurals.recite_progress_mistakes, mistakes, recited, total, mistakes)
        else -> stringResource(R.string.recite_progress, recited, total)
    }
    Text(text, style = Type.label, color = if (mistakes > 0 && ui.next != null) P.error else P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * Before the place is found: what to do, what is heard meanwhile, and the places that say it when
 * the text says it in several (going on reciting tells them apart; one can also be chosen).
 */
@Composable
private fun Locating(ui: ReciteUi, content: app.waraqa.data.Content?, onChoose: (QuranSearch.Recited) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        // Once there are places to choose from, only them.
        if (ui.candidates.isEmpty()) {
            Text(stringResource(R.string.recite_anywhere_title), style = Type.display.copy(fontSize = 30.sp, lineHeight = 37.sp), color = P.text, textAlign = TextAlign.Center, modifier = Modifier.padding(start = 44.dp, end = 44.dp, top = 72.dp))
            Text(stringResource(R.string.recite_anywhere_body), style = Type.body.copy(lineHeight = 24.sp), color = P.textDim, textAlign = TextAlign.Center, modifier = Modifier.padding(start = 30.dp, end = 30.dp, top = 10.dp))
        }
        ui.heard?.let { heard ->
            Text(
                heard, style = Type.arabicTitle.copy(fontSize = 24.sp, lineHeight = 44.sp, textAlign = TextAlign.Center), color = P.wordMark,
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp).testTag("recite-heard"),
            )
        }
        if (ui.candidates.isNotEmpty() && content != null) {
            Text(stringResource(R.string.recite_places), style = Type.label, color = P.textDim, textAlign = TextAlign.Center, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).glass(30.dp).padding(vertical = 6.dp)) {
                ui.candidates.forEach { hit ->
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { onChoose(hit) }.heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FillStar(0f, 36.dp, text = hit.ref.sura.toString())
                        Spacer(Modifier.width(14.dp))
                        Text(stringResource(R.string.quran_at, content.sura(hit.ref.sura).tname, hit.ref.aya), style = Type.name.copy(fontSize = 17.sp), color = P.text, maxLines = 1)
                        Spacer(Modifier.width(12.dp))
                        // From the word said, as the place says it.
                        val words = remember(hit) { Arabic.words(content.text(hit.ref)).drop(hit.word).take(4).joinToString(" ") }
                        Text(
                            words, style = Type.arabicTitle.copy(fontSize = 20.sp, lineHeight = 34.sp, textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
                            color = P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Download card until [store]'s speech model is on the phone ([state]). With [keepOld] the model
 * is an upgrade (Whisper reads meanwhile): the card also offers to keep to Whisper.
 */
@Composable
private fun ModelCard(store: ModelStore, state: ModelState, text: Int, keepOld: Boolean = false) {
    if (state is ModelState.Ready) return
    val mb = (store.model.bytes / 1_000_000).toInt()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).glass(30.dp).padding(20.dp),
    ) {
        Text(stringResource(text, mb), style = Type.body, color = P.text)
        Spacer(Modifier.height(10.dp))
        if (state is ModelState.Downloading) {
            Text(stringResource(R.string.recite_downloading, (state.progress * 100).toInt()), style = Type.labelBold, color = P.accent)
            SeekBar(progress = state.progress, modifier = Modifier.padding(top = 6.dp), height = 6.dp, thickness = 4.dp, showHead = false)
        } else {
            if (state is ModelState.Failed) {
                Text(stringResource(R.string.recite_download_failed, state.message), style = Type.label, color = P.error)
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(4.dp))
            PillButton(stringResource(R.string.recite_download, mb), { store.download() }, Modifier.fillMaxWidth(), icon = Ic.Download, make = Make.Lamp)
            if (keepOld) {
                Spacer(Modifier.height(8.dp))
                PillButton(stringResource(R.string.recite_model_keep), { Graph.settings.update { it.copy(reciteEngine = ReciteEngine.WHISPER) } }, Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * An āya's words, right to left: dim until recited (without [showText]: behind frosted glass, and
 * clearing as they are said), then in full colour; mistakes in red. The word to say next is marked in gold.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun AyahWords(
    t: ReciteTarget,
    status: List<WordStatus>,
    current: Int?,
    showText: Boolean,
    size: Int,
    modifier: Modifier = Modifier,
    faults: Map<Int, TajweedCheck.Finding> = emptyMap(),
    onFault: (Int, TajweedCheck.Finding) -> Unit = { _, _ -> },
    /** Words with a letter or a short vowel not heard as written, and where in the word. */
    unclear: Map<Int, Int> = emptyMap(),
    onUnclear: (Int, Int) -> Unit = { _, _ -> },
) {
    val unclearColor = P.error
    val veiled = stringResource(R.string.text_hidden)
    val style = Type.quran(size)
    // The word to say next: turquoise on a pill of the same colour, as the word being recited
    // while listening (QuranText); hidden text keeps the pill only.
    val mark = P.wordMark
    // The marker's word stays in view with a line and a half around it, like a prompter: the
    // list scrolls as the recitation goes down a long āya (Āyat al-Kursī is ten lines).
    val inView = remember { BringIntoViewRequester() }
    // (The size of the last word marked: the lines are all as high.)
    val markSize = remember { arrayOf(IntSize.Zero) }
    LaunchedEffect(current) {
        if (current == null) return@LaunchedEffect
        val (w, h) = markSize[0].let { it.width.toFloat() to it.height.toFloat() }
        inView.bringIntoView(if (h > 0f) Rect(0f, -1.5f * h, w, 2.5f * h) else null)
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        FlowRow(
            modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        ) {
            t.words.forEachIndexed { w, word ->
                val st = status.getOrElse(w) { WordStatus.PENDING }
                // A long vowel of this word not held as its rule asks: a line under it in the rule's colour, a tap says more.
                val fault = faults[w]
                Word(
                    word, w, st,
                    // Also on a word recited before: the reciter is saying it again.
                    next = w == current, hidden = st == WordStatus.PENDING && !showText, style, mark, unclearColor, veiled, fault,
                    // Or a letter of it not heard as written: a broken line under it, in the mistakes' colour.
                    letter = unclear[w]?.takeIf { fault == null && st == WordStatus.OK },
                    inView, markSize, onFault, onUnclear,
                )
            }
            // The āya's end says how it went once all of it is recited: gold, or red with a mistake.
            val recited = status.size >= t.words.size && status.none { it == WordStatus.PENDING }
            EndMark(
                t.ref.aya, style, mark, recited,
                wrong = status.any { it == WordStatus.WRONG || it == WordStatus.MISSED }, hinted = status.any { it == WordStatus.HINTED },
            )
        }
    }
}

/**
 * A word of the text recited. On its own, so that a word lighting up (three animations, a frame
 * each for a quarter of a second) draws that word again and not every word of its āya.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Word(
    word: String,
    w: Int,
    st: WordStatus,
    next: Boolean,
    hidden: Boolean,
    style: TextStyle,
    mark: Color,
    unclearColor: Color,
    veiled: String,
    fault: TajweedCheck.Finding?,
    letter: Int?,
    inView: BringIntoViewRequester,
    markSize: Array<IntSize>,
    onFault: (Int, TajweedCheck.Finding) -> Unit,
    onUnclear: (Int, Int) -> Unit,
) {
    val color = when {
        // (The word waited at, where mistakes are marked: a mistake, under the marker.)
        next && (st == WordStatus.WRONG || st == WordStatus.MISSED) -> P.error
        next -> mark
        else -> when (st) {
            WordStatus.PENDING -> P.textFaint
            WordStatus.OK -> P.text
            WordStatus.WRONG, WordStatus.MISSED -> P.error
            WordStatus.HINTED -> mark
        }
    }
    // A word lights up (or the marker moves onto it) over a moment, not at a stroke.
    val shown by animateColorAsState(if (hidden && !next) P.text else color, tween(160), label = "word")
    // From memory, the glass over a word clears as it is said.
    val frost by animateFloatAsState(if (hidden) 1f else 0f, tween(260), label = "glass")
    val letters = frostedLetters(shown, frost)
    val marked by animateFloatAsState(if (next) 1f else 0f, tween(140), label = "marker")
    val faultColor = fault?.let { tajweedColor(it.rule.family, P.isDark) }
    Text(
        word,
        style = style.copy(textDecoration = if (st == WordStatus.MISSED) TextDecoration.LineThrough else null, shadow = letters.shadow),
        color = letters.color,
        modifier = Modifier
            .then(if (hidden) Modifier.clearAndSetSemantics { contentDescription = veiled } else Modifier)
            .then(if (next) Modifier.bringIntoViewRequester(inView).onSizeChanged { markSize[0] = it } else Modifier)
            .then(
                when {
                    fault != null -> Modifier.clip(RoundedCornerShape(8.dp)).clickable { onFault(w, fault) }
                    letter != null -> Modifier.clip(RoundedCornerShape(8.dp)).clickable { onUnclear(w, letter) }
                    else -> Modifier
                },
            )
            // Drawn as QuranText draws it: hugging the letters, a little wider than
            // the word, without moving the words around it.
            .drawBehind {
                if (faultColor != null) {
                    val y = this.size.height * 0.9f
                    drawLine(faultColor, Offset(3.dp.toPx(), y), Offset(this.size.width - 3.dp.toPx(), y), 2.5.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                } else if (letter != null) {
                    val y = this.size.height * 0.9f
                    drawLine(
                        unclearColor, Offset(3.dp.toPx(), y), Offset(this.size.width - 3.dp.toPx(), y), 2.5.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round,
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())),
                    )
                }
                if (marked <= 0f) return@drawBehind
                val box = this.size
                val inset = box.height * 0.12f
                val pad = 2.dp.toPx()
                drawRoundRect(
                    mark.copy(alpha = (if (hidden) 0.26f else 0.17f) * marked),
                    topLeft = Offset(-pad, inset),
                    size = Size(box.width + 2 * pad, box.height - 2 * inset),
                    cornerRadius = CornerRadius(14.dp.toPx()),
                )
            }
            .padding(horizontal = 2.dp),
    )
}

/** An āya's end mark, in the colour of how its recitation went. */
@Composable
private fun EndMark(aya: Int, style: TextStyle, mark: Color, recited: Boolean, wrong: Boolean, hinted: Boolean) {
    val end by animateColorAsState(
        when {
            !recited -> P.textDim
            wrong -> P.error
            hinted -> mark
            else -> P.accent
        },
        tween(300), label = "end",
    )
    Text(ayahEnd(aya), style = style, color = end)
}

/** How far the recitation is: a thin line of light, by the words recited. */
@Composable
private fun ProgressLine(ui: ReciteUi, modifier: Modifier = Modifier) {
    val total = remember(ui.targets) { ui.targets.sumOf { it.words.size } }
    val recited = ui.status.sumOf { a -> a.count { it != WordStatus.PENDING } }
    val fraction by animateFloatAsState(if (total == 0) 0f else recited.toFloat() / total, tween(250), label = "progress")
    SeekBar(progress = fraction, modifier = modifier, height = 4.dp, thickness = 4.dp, showHead = false)
}

/**
 * How it went: the words right, and for each āya with something to work on, the āya with those
 * words marked and what each asks for.
 */
@Composable
private fun Summary(ui: ReciteUi, tajweed: Boolean, size: Int, onAgain: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val sheets = LocalSheets.current
    val words = ui.results.sumOf { it.words }
    val missed = ui.results.sumOf { it.mistakes.size }
    val points = missed + if (tajweed) ui.tajweed.size + ui.unclear.size else 0
    val firstWord = remember(ui.targets) { ui.targets.runningFold(0) { n, t -> n + t.words.size } }
    fun <V> of(all: Map<Int, V>, a: Int) = all.filterKeys { it >= firstWord[a] && it < firstWord[a + 1] }.mapKeys { it.key - firstWord[a] }.toSortedMap()
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).fillMaxWidth().softEdges(0.dp, 22.dp).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.padding(top = 26.dp).size(96.dp)) {
                voicePanes(this.size.minDimension * 0.31f, 0f, 0.95f)
                drawPath(starPath(center, this.size.minDimension * 0.15f), Color.White)
            }
            Text(stringResource(R.string.recite_total, words - missed), style = Type.display.copy(fontSize = 38.sp, lineHeight = 46.sp), color = P.text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
            Text(
                if (points == 0) stringResource(R.string.recite_total_all, words) else pluralStringResource(R.plurals.recite_total_points, points, points, words),
                style = Type.body, color = P.textDim, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
            ui.targets.forEachIndexed { a, t ->
                val faults = if (tajweed) of(ui.tajweed, a) else sortedMapOf()
                val unclear = if (tajweed) of(ui.unclear, a) else sortedMapOf()
                val mistakes = ui.results.firstOrNull { it.ref == t.ref }?.mistakes.orEmpty()
                if (mistakes.isEmpty() && faults.isEmpty() && unclear.isEmpty()) return@forEachIndexed
                Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).glass(34.dp).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp)) {
                    SectionLabel(stringResource(R.string.recite_aya, t.ref.aya))
                    AyahWords(
                        t, ui.status.getOrNull(a).orEmpty(), current = null, showText = true, size,
                        faults = faults, onFault = { w, f -> sheets(faultSheet(context, t.words[w], f)) },
                        unclear = unclear, onUnclear = { w, at -> sheets(unclearSheet(t.words[w], at)) },
                    )
                    if (mistakes.isNotEmpty()) Point(P.error, stringResource(R.string.recite_mistakes), mistakes.mapNotNull { t.words.getOrNull(it) }.joinToString("، "), arabic = true)
                    faults.forEach { (_, f) -> Point(tajweedColor(f.rule.family, P.isDark), stringResource(ruleName(f.rule)), faultText(f)) }
                    if (unclear.isNotEmpty()) Point(P.error, stringResource(R.string.recite_sound), stringResource(R.string.recite_sound_short))
                }
            }
            if (tajweed && ui.timed > 0 && ui.tajweed.isEmpty()) {
                Text(pluralStringResource(R.plurals.recite_tajweed_all, ui.timed, ui.timed), style = Type.label, color = P.textDim, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(stringResource(R.string.recite_again), onAgain, Modifier.weight(1f), make = Make.Glass)
            PillButton(stringResource(R.string.recite_finish), onClose, Modifier.weight(1f), make = Make.Lamp)
        }
    }
}

/** One thing to work on in an āya: a dot in its colour, its name, what to do. */
@Composable
private fun Point(color: Color, title: String, body: String, arabic: Boolean = false) {
    Row(Modifier.padding(top = 8.dp)) {
        Box(Modifier.padding(top = 6.dp).size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = Type.title, color = P.text)
            Text(body, style = if (arabic) Type.arabicTitle.copy(fontSize = 20.sp, lineHeight = 36.sp) else Type.label.copy(fontSize = 14.5.sp, lineHeight = 20.sp), color = P.textDim)
        }
    }
}

/**
 * The microphone's button. Listening, it is alive: behind the lamp the logo's two panes of glass,
 * turning slowly one against the other, breathing in silence and swelling with the voice; on it,
 * five bars that rise and fall with what is said (a tap stops). Nothing else on the screen shows
 * the sound.
 */
@Composable
private fun MicButton(listening: Boolean, speaking: Boolean, level: StateFlow<Float>, enabled: Boolean, onClick: () -> Unit) {
    // (Read here, not by the screen: the level changes fifty times a second, and the text would be drawn again each time.)
    val level by level.collectAsStateWithLifecycle()
    // The voice's level, eased like a needle; only what counts as voice swells the star.
    val loud by animateFloatAsState(if (listening) level else 0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "loud")
    val voice by animateFloatAsState(if (listening && speaking) 1f else 0f, tween(260), label = "voice")
    val on by animateFloatAsState(if (listening) 1f else 0f, tween(320), label = "on")
    val clock = rememberInfiniteTransition(label = "mic")
    val turn by clock.animateFloat(0f, 360f, infiniteRepeatable(tween(26_000, easing = LinearEasing)), label = "turn")
    val breath by clock.animateFloat(0f, 1f, infiniteRepeatable(tween(2_400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    val beat by clock.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(1_100, easing = LinearEasing)), label = "beat")
    val ink = P.onPrimary
    Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            if (on <= 0f) return@Canvas
            val swell = 0.05f * breath + (0.08f + 0.26f * voice) * loud
            voicePanes(43.dp.toPx() * (1f + swell), turn, (0.62f + 0.28f * loud) * on)
        }
        Box(
            Modifier
                .size(84.dp)
                .graphicsLayer { val k = 1f + 0.05f * loud * voice; scaleX = k; scaleY = k }
                .lamp(42.dp, enabled || listening)
                .clickable(enabled = enabled || listening, role = Role.Button, onClickLabel = stringResource(if (listening) R.string.recite_stop else R.string.recite_start), onClick = onClick)
                .testTag("recite-mic"),
            contentAlignment = Alignment.Center,
        ) {
            if (listening) {
                val label = stringResource(R.string.recite_stop)
                Canvas(Modifier.size(width = 36.dp, height = 30.dp).semantics { contentDescription = label }) {
                    val w = 4.dp.toPx()
                    val gap = (size.width - 5 * w) / 4
                    for (i in 0 until 5) {
                        // Each bar on its own rhythm, the middle ones taller; in silence, five dots.
                        val weight = 1f - 0.22f * kotlin.math.abs(i - 2)
                        val wave = 0.55f + 0.45f * kotlin.math.sin(beat * (1 + i % 3) + i * 1.7f)
                        val h = w + (size.height - w) * (loud * (0.35f + 0.65f * voice) * weight * wave).coerceIn(0f, 1f)
                        drawRoundRect(ink, Offset(i * (w + gap), (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
                    }
                }
            } else {
                Icon(Ic.Mic, contentDescription = stringResource(R.string.recite_start), tint = ink.copy(alpha = if (enabled) 1f else 0.5f), modifier = Modifier.size(33.dp))
            }
        }
    }
}

@Composable
private fun faultText(f: TajweedCheck.Finding): String = stringResource(
    if (f.rule == Rule.MADD_LAZIM) R.string.recite_tajweed_short6 else R.string.recite_tajweed_short45,
    String.format(screenLocale(), "%.1f", f.seconds), String.format(screenLocale(), "%.1f", f.natural),
)

/** What the timing found on one word. */
private fun faultSheet(context: android.content.Context, word: String, f: TajweedCheck.Finding) = SheetSpec(
    title = word,
    content = {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(tajweedColor(f.rule.family, P.isDark)))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(ruleName(f.rule)), style = Type.title, color = P.text)
            }
            Spacer(Modifier.height(6.dp))
            Text(faultText(f), style = Type.body, color = P.text)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.recite_tajweed_how), style = Type.label, color = P.textDim)
        }
    },
)

/** The letter of [word] at [at] with its signs (a sign alone: with the letter that bears it). */
private fun letterAt(word: String, at: Int): String {
    fun sign(c: Char) = Character.getType(c) == Character.NON_SPACING_MARK.toInt()
    var from = at.coerceIn(0, word.lastIndex)
    while (from > 0 && sign(word[from])) from--
    var to = from + 1
    while (to < word.length && sign(word[to])) to++
    return word.substring(from, to)
}

/** A word read right with a letter or a short vowel the sound doesn't bear out. */
private fun unclearSheet(word: String, at: Int) = SheetSpec(
    title = word,
    content = {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(P.error))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.recite_sound), style = Type.title, color = P.text)
                Spacer(Modifier.weight(1f))
                Text(letterAt(word, at), style = Type.quran(26), color = P.error)
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.recite_sound_body), style = Type.body, color = P.text)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.recite_sound_how), style = Type.label, color = P.textDim)
        }
    },
)
