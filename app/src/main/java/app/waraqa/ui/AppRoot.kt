package app.waraqa.ui

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.updateTransition
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.core.playback.QuranListening
import app.waraqa.core.progress.Stats
import app.waraqa.core.quran.AyahRef
import app.waraqa.data.QuranLayout
import app.waraqa.diag.Frames
import app.waraqa.ui.components.BAR_HEIGHT
import app.waraqa.ui.components.DockHint
import app.waraqa.ui.components.DockKey
import app.waraqa.ui.components.DockMenu
import app.waraqa.ui.components.Ic
import app.waraqa.ui.components.LocalBackdrop
import app.waraqa.ui.components.LocalFoot
import app.waraqa.ui.components.LocalLights
import app.waraqa.ui.components.LocalSheetOpen
import app.waraqa.ui.components.LocalSheets
import app.waraqa.ui.components.ProvideTajweed
import app.waraqa.ui.components.ScreenBack
import app.waraqa.ui.components.SheetAction
import app.waraqa.ui.components.SheetHost
import app.waraqa.ui.components.SheetSpec
import app.waraqa.ui.components.Star
import app.waraqa.ui.components.TabsBar
import app.waraqa.ui.components.TextBar
import app.waraqa.ui.components.Veil
import app.waraqa.ui.components.behindGlass
import app.waraqa.ui.components.dock
import app.waraqa.ui.components.glass
import app.waraqa.ui.components.rememberBackdrop
import app.waraqa.ui.screens.FadailScreen
import app.waraqa.ui.screens.FadilaScreen
import app.waraqa.ui.screens.HomeScreen
import app.waraqa.ui.screens.LearnScreen
import app.waraqa.ui.screens.QuranScreen
import app.waraqa.ui.screens.ReciteScreen
import app.waraqa.ui.screens.ReviewScreen
import app.waraqa.ui.screens.SettingsScreen
import app.waraqa.ui.screens.StatsScreen
import app.waraqa.ui.screens.SuraScreen
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import app.waraqa.update.UpdateState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

@Composable
fun AppRoot(app: AppViewModel) {
    var sheet by remember { mutableStateOf<SheetSpec?>(null) }
    val openSheet: (SheetSpec) -> Unit = remember { { sheet = it } }

    // A new build finished downloading in the background: offer to install it (once per build).
    val update by Graph.updater.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? Activity
    val context = LocalContext.current
    // Whether the app may send diagnostics, asked at the first start: once the text is there, before
    // anything else is offered. Closed without an answer, nothing is sent and the next start asks again.
    var asking by rememberSaveable { mutableStateOf(!Graph.settings.current.diagnosticsAsked) }
    LaunchedEffect(update) {
        val ready = update as? UpdateState.Ready ?: return@LaunchedEffect
        if (Graph.updater.dismissedVersion == ready.remote.versionCode || activity == null) return@LaunchedEffect
        snapshotFlow { asking }.first { !it }
        Graph.updater.dismissedVersion = ready.remote.versionCode
        sheet = SheetSpec(
            title = context.getString(R.string.update_ready_title, ready.remote.versionName),
            subtitle = ready.remote.headline ?: context.getString(R.string.update_ready_subtitle),
            actions = listOf(
                SheetAction(context.getString(R.string.update_install_now), Ic.Download) { Graph.updater.install(activity) },
                SheetAction(context.getString(R.string.later), Ic.Close) {},
            ),
        )
    }

    // The app is "fully drawn" once the text is loaded: what a start is timed to (smoke.yml).
    val loaded by Graph.content.content.collectAsStateWithLifecycle()
    ReportDrawnWhen { loaded != null }
    LaunchedEffect(asking, loaded != null, app.flow == null) {
        if (asking && loaded != null && app.flow == null && sheet == null) sheet = diagnosticsQuestion(context)
    }

    // What the frames being drawn are of, for the diagnostics.
    val layout = Graph.settings.state.collectAsStateWithLifecycle().value.quranLayout
    val drawn = when {
        app.flow != null -> app.flow!!::class.java.simpleName
        app.settings.isNotEmpty() -> "Settings"
        app.fadila == null -> app.tab.name
        QuranListening.suraOf(app.fadila) != null -> "Sura-${layout.name}"
        else -> "Passage"
    }
    SideEffect {
        Frames.screen = drawn
        Frames.loaded = loaded != null
    }

    // The choice the bar's button opens when held: pills over the screen, above the button.
    var dockMenu by remember { mutableStateOf(false) }
    val open = app.fadila
    // The bar's microphone: the passage open, or anywhere in the Qur'an (the app finds what is
    // said: near the place read in the sūra open, when the text says it in several places).
    val recite = {
        val sura = QuranListening.suraOf(open)
        val passage = if (open != null && sura == null) Graph.content.content.value?.fadila(open) else null
        if (passage != null) app.recite(passage)
        else if (sura != null) app.reciteAnywhere(near = Graph.reading.of(sura) ?: AyahRef(sura, 1), show = true)
        else app.reciteAnywhere(near = Graph.reading.place.value)
    }
    // What the sheets are looked at through: everything under them, kept only while one is up.
    val underSheet = rememberBackdrop(blur = 30.dp)
    val sheetUp = remember { MutableTransitionState(false) }
    // A practice or the settings, once they cover the tabs and the text.
    val flowUp = remember { MutableTransitionState(false) }
    val settingsUp = updateTransition(app.settings.size to app.settings.lastOrNull(), label = "settings")

    CompositionLocalProvider(LocalSheets provides openSheet, LocalSheetOpen provides (sheet != null), LocalLights provides lights()) {
        ProvideTajweed {
            Box(Modifier.fillMaxSize().background(P.background)) {
                Box(Modifier.fillMaxSize().behindGlass(underSheet) { sheetUp.currentState || sheetUp.targetState || sheet != null }) {
                    Box(Modifier.fillMaxSize().unlessCovered(flowUp.settled || !settingsUp.isRunning && settingsUp.currentState.second != null)) {
                        Main(app, open, dockMenu, { dockMenu = it }, recite)
                    }
                    Box(Modifier.fillMaxSize().unlessCovered(flowUp.settled)) { SettingsOverlay(app, settingsUp) }
                    FlowOverlay(app, flowUp)
                    ToastHost(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 6.dp))
                }
                CompositionLocalProvider(LocalBackdrop provides underSheet) {
                    SheetHost(sheet, sheetUp, onShow = { sheet = it }) {
                        sheet = null
                        asking = false
                    }
                }
            }
        }
    }
}

/** May the app tell the developer what goes wrong? What is sent and who could read it; yes and no alike. */
private fun diagnosticsQuestion(context: Context): SheetSpec {
    fun answer(yes: Boolean) = Graph.settings.update { it.copy(sendDiagnostics = yes, diagnosticsAsked = true) }
    return SheetSpec(
        title = context.getString(R.string.diagnostics_ask),
        content = {
            Column(Modifier.padding(horizontal = 2.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(R.string.diagnostics_ask_what, R.string.diagnostics_ask_never, R.string.diagnostics_ask_who).forEach {
                    Text(stringResource(it), style = Type.body, color = P.textDim)
                }
            }
            Spacer(Modifier.height(10.dp))
        },
        actions = listOf(
            SheetAction(context.getString(R.string.diagnostics_yes), Ic.Check) { answer(true) },
            SheetAction(context.getString(R.string.diagnostics_no), Ic.Close) { answer(false) },
        ),
    )
}

/** Whether what comes over the screen is there, whole, its entrance over. */
private val MutableTransitionState<Boolean>.settled get() = isIdle && currentState

/** A screen another one covers whole is neither drawn nor read out. */
private fun Modifier.unlessCovered(covered: Boolean): Modifier =
    if (covered) clearAndSetSemantics {}.drawWithContent {} else this

/** How far each of the reference list's passages is learnt: the light of the window's stars. */
@Composable
private fun lights(): List<Float> {
    val content by Graph.content.content.collectAsStateWithLifecycle()
    val progress by Graph.progress.state.collectAsStateWithLifecycle()
    return remember(content, progress) {
        val now = System.currentTimeMillis()
        content?.allFadail.orEmpty().map { Stats.fadila(progress, it, Graph.progress.fsrs, now).fraction }
    }
}

/**
 * The tabs and the text open over them, under the bar of glass at their foot: the tabs, or the
 * open text's bar, and beside it the lamp ([DockKey]). Held, the lamp opens its choice, over the
 * screen frosted.
 */
@Composable
private fun Main(app: AppViewModel, open: String?, menu: Boolean, onMenu: (Boolean) -> Unit, recite: () -> Unit) {
    val behind = rememberBackdrop()
    val foot = maxOf(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 2.dp, 14.dp)
    val frost by animateFloatAsState(if (menu) 1f else 0f, label = "menu")
    // A muṣḥaf's page can be read alone, without the bars over it.
    val bars = open == null || !app.pageAlone
    val pages = QuranListening.suraOf(open) != null && Graph.settings.state.collectAsStateWithLifecycle().value.quranLayout == QuranLayout.PAGES
    val listening = open == null && dock(null).listening
    val textUp = remember { MutableTransitionState(false) }
    CompositionLocalProvider(LocalFoot provides foot + BAR_HEIGHT + (if (listening) 50.dp else 0.dp)) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().frosted(frost)) {
                Box(Modifier.fillMaxSize().behindGlass(behind)) {
                    Box(Modifier.fillMaxSize().unlessCovered(textUp.settled)) {
                        when (app.tab) {
                            Tab.HOME -> HomeScreen(app)
                            Tab.FADAIL -> FadailScreen(app)
                            Tab.QURAN -> QuranScreen(app)
                            Tab.STATS -> StatsScreen(app)
                        }
                    }
                    FadilaOverlay(app, textUp)
                }
                CompositionLocalProvider(LocalBackdrop provides behind) {
                    AnimatedVisibility(bars, Modifier.align(Alignment.BottomCenter), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
                        Box {
                            if (!pages) Veil(foot + if (listening) 180.dp else 124.dp, Modifier.align(Alignment.BottomCenter))
                            // (The room on the right is the lamp's, which stays clear when the menu frosts the rest.)
                            val room = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 12.dp, end = 12.dp + BAR_HEIGHT + 10.dp, bottom = foot)
                            if (open != null) TextBar(open, onShow = app::openPlaying, room)
                            else TabsBar(app.tab, app::selectTab, onShow = app::openPlaying, room)
                        }
                    }
                }
            }
            if (menu) {
                ScreenBack { onMenu(false) }
            }
            AnimatedVisibility(menu, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(P.scrim).clickable(remember { MutableInteractionSource() }, indication = null) { onMenu(false) })
            }
            CompositionLocalProvider(LocalBackdrop provides behind) {
                AnimatedVisibility(
                    menu,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = foot + BAR_HEIGHT + 16.dp),
                    enter = fadeIn() + slideInVertically { it / 5 },
                    exit = fadeOut() + slideOutVertically { it / 5 },
                ) {
                    DockMenu(open, onRecite = recite, onClose = { onMenu(false) })
                }
                if (open == null && !menu) DockHint(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = foot + BAR_HEIGHT + (if (listening) 58.dp else 8.dp)))
            }
            AnimatedVisibility(bars, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = foot), enter = fadeIn(), exit = fadeOut()) {
                DockKey(open, menu, onRecite = recite, onMenu = onMenu)
            }
        }
    }
}

/** Frosts everything drawn here, as far as [amount] (0..1): under the button's menu. */
private fun Modifier.frosted(amount: Float): Modifier = graphicsLayer {
    if (amount > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val r = 8.dp.toPx() * amount
        renderEffect = BlurEffect(r, r, TileMode.Clamp)
    }
}

/** The settings, over everything but a practice: one page over the other. */
@Composable
private fun SettingsOverlay(app: AppViewModel, pages: Transition<Pair<Int, SettingsPage?>>) {
    pages.AnimatedContent(
        transitionSpec = {
            val on = targetState.first > initialState.first
            (slideInHorizontally { if (on) it / 3 else -it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { if (on) -it / 6 else it / 3 } + fadeOut())
        },
    ) { (_, page) ->
        if (page != null) SettingsScreen(page, onOpen = app::openSettings, onBack = app::closeSettings)
        else Box(Modifier.fillMaxSize())
    }
    if (app.settings.isNotEmpty()) ScreenBack(onBack = app::closeSettings)
}

/** Learn / Review / Test cover the whole screen. */
@Composable
private fun FlowOverlay(app: AppViewModel, up: MutableTransitionState<Boolean>) {
    var last by remember { mutableStateOf<PracticeFlow?>(null) }
    app.flow?.let { last = it }
    up.targetState = app.flow != null
    AnimatedVisibility(
        visibleState = up,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        when (val f = last) {
            PracticeFlow.Learn -> LearnScreen(onClose = { app.flow = null })
            is PracticeFlow.Review -> ReviewScreen(testOf = null, only = f.only, onClose = { app.flow = null })
            is PracticeFlow.Test -> ReviewScreen(testOf = f.fadilaId, only = null, onClose = { app.flow = null })
            is PracticeFlow.Recite -> ReciteScreen(onClose = app::closeRecite)
            null -> Unit
        }
    }
}

/** A passage (or a sūra of the Qur'an section) slides over the current tab, its own bar in the tabs' place. */
@Composable
private fun FadilaOverlay(app: AppViewModel, up: MutableTransitionState<Boolean>) {
    var last by remember { mutableStateOf<String?>(null) }
    app.fadila?.let { last = it }
    up.targetState = app.fadila != null
    AnimatedVisibility(
        visibleState = up,
        enter = slideInHorizontally { it / 3 } + fadeIn(),
        exit = slideOutHorizontally { it / 3 } + fadeOut(),
    ) {
        last?.let { id ->
            val sura = QuranListening.suraOf(id)
            val pages = Graph.settings.state.collectAsStateWithLifecycle().value.quranLayout == QuranLayout.PAGES
            // Each sūra with its own state (scroll position, what was playing): they follow one another here.
            // (The muṣḥaf's pages are one for every sūra: turning them changes the sūra open, not the screen.)
            if (sura != null) key(if (pages) "pages" else sura) {
                SuraScreen(
                    sura,
                    target = app.suraTarget?.takeIf { it.sura == sura },
                    onTargetShown = { app.suraTarget = null },
                    onOpen = { n -> app.openSura(n) },
                    onGo = { s, a -> app.openSura(s, a) },
                    onRecite = { from -> app.reciteAnywhere(start = from) },
                    alone = app.pageAlone,
                    onAlone = { app.pageAlone = it },
                    onBack = { app.fadila = null },
                )
            }
            else FadilaScreen(id, app, onBack = { app.fadila = null })
        }
    }
}

/** A word at the top of the screen, gone by itself. */
@Composable
private fun ToastHost(modifier: Modifier = Modifier) {
    var message by remember { mutableStateOf<String?>(null) }
    var last by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        Graph.messages.collectLatest {
            last = it
            message = it
            delay(2600)
            message = null
        }
    }
    AnimatedVisibility(
        visible = message != null,
        modifier = modifier,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        Row(
            Modifier.padding(horizontal = 24.dp).glass(24.dp, sheet = true).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Star(Modifier.size(12.dp), P.accent)
            Spacer(Modifier.width(10.dp))
            Text(last, style = Type.label.copy(fontSize = 15.sp), color = P.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
