package app.waraqa.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import app.waraqa.ui.components.Light
import app.waraqa.ui.components.LocalFoot
import app.waraqa.ui.components.Make
import app.waraqa.ui.components.PartLine
import app.waraqa.ui.components.ReadingFrame
import app.waraqa.ui.components.RoundBtn
import app.waraqa.ui.components.ScreenBack
import app.waraqa.ui.components.TextTitle
import app.waraqa.ui.components.displaySheet
import app.waraqa.ui.components.glass
import app.waraqa.ui.components.icon
import app.waraqa.ui.components.label
import app.waraqa.ui.components.readerTop
import app.waraqa.ui.components.scrolledPx
import app.waraqa.ui.components.textFoot
import app.waraqa.ui.components.textTop
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.core.fadail.AyahRange
import app.waraqa.core.fadail.Fadila
import app.waraqa.core.fadail.Localized
import app.waraqa.core.playback.QuranListening
import app.waraqa.core.quran.AyahRef
import app.waraqa.core.quran.Parts
import app.waraqa.core.quran.SuraMeta
import app.waraqa.data.Content
import app.waraqa.data.QuranLayout
import app.waraqa.ui.components.AyatParagraph
import app.waraqa.ui.components.AyatRun
import app.waraqa.ui.components.Basmala
import app.waraqa.ui.components.Ic
import app.waraqa.ui.components.KeepScreenOn
import app.waraqa.ui.components.Loader
import app.waraqa.ui.components.LocalSheets
import app.waraqa.ui.components.MushafPage
import app.waraqa.ui.components.PageText
import app.waraqa.ui.components.PillButton
import app.waraqa.ui.components.PlayingChip
import app.waraqa.ui.components.PlayingPill
import app.waraqa.ui.components.SheetAction
import app.waraqa.ui.components.SheetSpec
import app.waraqa.ui.components.ayahTajweedSheet
import app.waraqa.ui.components.ayatRun
import app.waraqa.ui.components.pageText
import app.waraqa.ui.components.readingIndex
import app.waraqa.ui.components.readingItems
import app.waraqa.ui.components.rememberFollow
import app.waraqa.ui.components.rememberPlayingWord
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import app.waraqa.ui.uiLanguage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The sūra as the reading view shows a passage: one range, the whole of it. */
private fun asPassage(s: SuraMeta): Fadila =
    Fadila(QuranListening.id(s.index), Localized(ar = s.name, fr = s.tname, en = s.tname), listOf(AyahRange(s.index, 1, s.ayas)))

/**
 * A sūra of the Qur'an section, to read. Over the text, always there, a pill of glass says where one is
 * (the sūra, the āya at the top, its juzʾ, ḥizb and page) and, touched, opens the way anywhere
 * else ([QuranBrowser]: the search and the lists, [onGo]); beside it, how the text is shown
 * ([displaySheet]: an āya at a time, the muṣḥaf's pages, or the text running on; its size, its
 * translation). A page can be read [alone], without the bars. The text opens
 * where it was asked to ([target]: a search result, a juzʾ, a favourite), else at the āya being
 * recited, else where it was last read ([app.waraqa.data.ReadingPlace]): the app comes back as it was
 * left. It follows the recitation while the āya recited is in view and never pulls the reader back
 * from elsewhere ([app.waraqa.ui.components.Follow]). Listening and reciting are the bar's, under
 * every screen ([app.waraqa.ui.components.TextBar]). A tap on an āya doesn't play it: it offers to
 * keep it, to listen or to recite from there ([onRecite]). When the sūra ends the next one follows,
 * and this screen with it ([onOpen]; with the pages, [onOpen] names the sūra of the page shown).
 */
@Composable
fun SuraScreen(
    sura: Int,
    target: AyahRef?,
    onTargetShown: () -> Unit,
    onOpen: (Int) -> Unit,
    onGo: (sura: Int, aya: Int?) -> Unit,
    onRecite: (from: AyahRef) -> Unit,
    alone: Boolean,
    onAlone: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    KeepScreenOn()
    val content by Graph.content.content.collectAsStateWithLifecycle()
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    ScreenBack(onBack = onBack)
    val c = content
    val meta = c?.suras?.getOrNull(sura - 1)
    if (c == null || meta == null) {
        Box(Modifier.fillMaxSize().background(P.background)) { Loader(Modifier.align(Alignment.Center)) }
        return
    }
    if (settings.quranLayout == QuranLayout.PAGES && c.parts.pages.size == Parts.PAGES && c.mushaf != null) {
        PagesReader(c, meta, target, onTargetShown, onOpen, onGo, onRecite, alone, onAlone, onBack)
    } else {
        // (Another layout, another list: it opens where the text was read.)
        key(settings.quranLayout) {
            SuraReader(c, meta, settings.quranLayout == QuranLayout.FLOW, target, onTargetShown, onOpen, onGo, onRecite, onBack)
        }
    }
}

/** The paragraph items' room above and below their text, in the running text. */
private val FLOW_PAD = 10.dp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SuraReader(
    c: Content,
    meta: SuraMeta,
    flow: Boolean,
    target: AyahRef?,
    onTargetShown: () -> Unit,
    onOpen: (Int) -> Unit,
    onGo: (sura: Int, aya: Int?) -> Unit,
    onRecite: (from: AyahRef) -> Unit,
    onBack: () -> Unit,
) {
    val sura = meta.index
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val translations by Graph.content.translations.collectAsStateWithLifecycle()
    val np by Graph.nowPlaying.collectAsStateWithLifecycle()
    val player by Graph.player.state.collectAsStateWithLifecycle()
    val favorites by Graph.favorites.list.collectAsStateWithLifecycle()
    val marked = remember(favorites) { favorites.map { it.ref }.toSet() }
    val sheets = LocalSheets.current
    val context = LocalContext.current
    val lang = settings.translationFor(uiLanguage)
    LaunchedEffect(settings.showTranslation, lang, flow) {
        if (settings.showTranslation && !flow) Graph.content.ensureTranslation(lang)
    }
    val f = remember(meta) { asPassage(meta) }
    val playingSura = np?.session?.sura
    val current: AyahRef? = np?.takeIf { playingSura == sura }?.item?.ref
    val playing = rememberPlayingWord()

    // The running text: the sūra page by page of the muṣḥaf, each page's part of it one paragraph.
    val chunks: List<Pair<Int, AyatRun>> = remember(meta, flow) {
        if (!flow) emptyList() else c.parts.pagesOf(sura) { c.sura(it).ayas }.map { (p, r) -> p to ayatRun(c, r) }
    }
    val layouts = remember(meta) { mutableStateMapOf<Int, TextLayoutResult>() }
    val pad = with(LocalDensity.current) { FLOW_PAD.roundToPx() }
    val basmala = c.quran.basmalaOf(sura)
    // (In the running text: the sūra's heading, its basmala, then each page's paragraph after its separator.)
    val first = 1 + (if (basmala != null) 1 else 0)
    fun chunkOf(ref: AyahRef) = chunks.indexOfFirst { ref in it.second.range }
    fun indexOf(ref: AyahRef): Int? =
        if (flow) chunkOf(ref).takeIf { it >= 0 }?.let { first + 2 * it } else readingIndex(c, f, ref, leading = 0)
    /** Where [ref] begins in its page's paragraph (pixels from the item's top), once laid out. */
    fun within(ref: AyahRef): Int? {
        if (!flow) return null
        val (page, run) = chunks.getOrNull(chunkOf(ref)) ?: return null
        val l = layouts[page] ?: return 0
        return pad + l.getLineTop(l.getLineForOffset(run.startOf(ref.aya))).toInt()
    }

    // Where the text opens: the place asked for; else the āya being recited, if the text was following
    // it when it was left; else where it was last read.
    val opensAt = remember {
        val read = Graph.reading.of(sura)
        target ?: current?.takeIf { read == null || Graph.reading.following } ?: read
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = remember { opensAt?.let { indexOf(it) } ?: 0 },
    )
    /** To [ref]: its item, then (in the running text, once its page is laid out) its line. */
    suspend fun scrollTo(ref: AyahRef) {
        val i = indexOf(ref) ?: return
        listState.scrollToItem(i)
        if (!flow) return
        val page = chunks[chunkOf(ref)].first
        snapshotFlow { layouts[page] }.first { it != null }
        within(ref)?.let { listState.scrollToItem(i, (it - pad).coerceAtLeast(0)) }
    }
    LaunchedEffect(Unit) { if (flow && target == null) opensAt?.let { scrollTo(it) } }
    // A place asked for is lit until something plays.
    var shown by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        val t = target ?: return@LaunchedEffect
        scrollTo(t)
        shown = t
        onTargetShown()
    }

    val follow = rememberFollow(listState, current?.let { indexOf(it) }, within = current?.let { within(it) })

    // The recitation went on to the next sūra while this one was followed: the screen goes with it.
    // (Reading elsewhere in the sūra, one stays there.)
    var wasPlayingHere by remember(sura) { mutableStateOf(false) }
    LaunchedEffect(playingSura, sura) {
        if (playingSura == sura) wasPlayingHere = true
        else if (playingSura != null && wasPlayingHere && follow.on) onOpen(playingSura)
    }

    // The āya at the top of the text: where one is. Kept as the reading's place (once the text is laid out),
    // with whether the recitation is followed there.
    val laidTop by remember(flow) { derivedStateOf { if (flow) topOfFlow(listState, chunks, layouts, pad) else topAya(listState) } }
    val top = laidTop ?: opensAt?.aya ?: 1
    LaunchedEffect(laidTop) { laidTop?.let { Graph.reading.set(AyahRef(sura, it)) } }
    // (Read while nothing of it is recited, or elsewhere than the āya recited: the place is the reader's alone.)
    LaunchedEffect(follow.on, current != null) { Graph.reading.following = current != null && follow.on }

    val onTap = { ref: AyahRef ->
        sheets(ayaSheet(context, c, ref, onListen = { shown = null; Graph.playSura(ref.sura, ref) }, onRecite = { onRecite(ref) }))
    }
    val caption = @Composable {
        stringResource(if (meta.type == "Medinan") R.string.sura_medinan else R.string.sura_meccan) + " · " +
            pluralStringResource(R.plurals.ayat_count, meta.ayas, meta.ayas)
    }

    ReaderFrame(
        c, meta, top, settings.quranLayout, onGo, onBack,
        light = Light.HEADING,
        scrolled = { listState.scrolledPx() },
        // The text was taken elsewhere while the sūra is recited: the way back to the āya recited.
        front = { PlayingChip(follow, player.playWhenReady, current?.let { stringResource(R.string.reader_playing_at, it.aya) }.orEmpty(), Modifier.align(Alignment.BottomCenter)) },
    ) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("reading"), state = listState,
            contentPadding = PaddingValues(top = readerTop(), bottom = LocalFoot.current + 28.dp),
        ) {
            if (!flow) {
                readingItems(
                    content = c,
                    fadila = f,
                    arabicSize = settings.arabicSize,
                    translation = if (settings.showTranslation) translations[lang] else null,
                    current = current ?: shown,
                    playing = playing,
                    title = { TextTitle(meta.name, meta.tname, caption()) },
                    marks = { ref ->
                        if (ref in marked) {
                            { Icon(Ic.Bookmark, contentDescription = stringResource(R.string.favorite_marked), tint = P.accent, modifier = Modifier.size(16.dp)) }
                        } else null
                    },
                    heading = { ref ->
                        // A juzʾ or a ḥizb begins here (a juzʾ is two aḥzāb: its first opens with it).
                        c.parts.hizbAt(ref)?.let { h -> stringResource(R.string.quran_part_mark, c.parts.juzOf(ref), h) }
                    },
                    // Reading: a tap plays nothing. It offers what can be done with the āya.
                    onTap = onTap,
                )
            } else {
                item(key = "s-$sura") { TextTitle(meta.name, meta.tname, caption()) }
                if (basmala != null) item(key = "b-$sura") { Basmala(basmala, settings.arabicSize, playing.atBasmala(sura)) }
                val style = Type.quran(settings.arabicSize).copy(textAlign = TextAlign.Justify)
                chunks.forEachIndexed { k, (page, run) ->
                    if (k > 0) item(key = "sep-$page") { PartLine(pageLabel(c, page)) }
                    item(key = "p-$page") {
                        AyatParagraph(
                            run, style, current ?: shown, playing,
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = FLOW_PAD),
                            onTap = onTap,
                            onLayout = { layouts[page] = it },
                        )
                    }
                }
            }
            item(key = "around") {
                // The sūras before and after, to read on without going back to the list.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                ) {
                    QuranListening.before(sura)?.let { n -> PillButton("← " + c.sura(n).tname, { onGo(n, 1) }, height = 46.dp) }
                    QuranListening.after(sura)?.let { n -> PillButton(c.sura(n).tname + " →", { onGo(n, 1) }, height = 46.dp) }
                }
            }
        }
    }
}

/**
 * The muṣḥaf's 604 pages, one at a time, each whole on the screen; one turns them as a muṣḥaf's,
 * the next to the left. The sūra open is the page's (the one asked for if it is on the page, else
 * the page's first: [onSura]), so that what the bar plays is what one reads.
 */
@Composable
private fun PagesReader(
    c: Content,
    meta: SuraMeta,
    target: AyahRef?,
    onTargetShown: () -> Unit,
    onSura: (Int) -> Unit,
    onGo: (sura: Int, aya: Int?) -> Unit,
    onRecite: (from: AyahRef) -> Unit,
    alone: Boolean,
    onAlone: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val sura = meta.index
    val np by Graph.nowPlaying.collectAsStateWithLifecycle()
    val player by Graph.player.state.collectAsStateWithLifecycle()
    val sheets = LocalSheets.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playing = rememberPlayingWord()
    // What the Qur'an section recites, whichever sūra.
    val current: AyahRef? = np?.takeIf { it.session?.sura != null }?.item?.ref
    val ayas = { s: Int -> c.sura(s).ayas }
    val texts = remember(c) { HashMap<Int, PageText>() }
    fun textOf(page: Int) = texts.getOrPut(page) { pageText(c, page) }
    fun surasOn(page: Int) = textOf(page).ranges.map { it.sura }

    val opensAt = remember {
        val read = Graph.reading.of(sura)
        target ?: current?.takeIf { it.sura == sura && (read == null || Graph.reading.following) } ?: read ?: AyahRef(sura, 1)
    }
    val pager = rememberPagerState(initialPage = c.parts.pageOf(opensAt) - 1) { Parts.PAGES }
    val page by remember { derivedStateOf { pager.settledPage + 1 } }
    var shown by remember { mutableStateOf(target) }
    // A place asked for: its page. Another sūra chosen (from the bar's lists): its page, where it was read, else its first.
    LaunchedEffect(sura, target) {
        val t = target
        if (t != null) {
            pager.scrollToPage(c.parts.pageOf(t) - 1)
            shown = t
            onTargetShown()
        } else if (sura !in surasOn(pager.currentPage + 1)) {
            pager.scrollToPage(c.parts.pageOf(Graph.reading.of(sura) ?: AyahRef(sura, 1)) - 1)
        }
    }
    // The page come to rest names the sūra open (kept if it is on the page) and the place read.
    val open by rememberUpdatedState(sura)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage + 1 }.collect { p ->
            val on = textOf(p).ranges
            val range = on.firstOrNull { it.sura == open } ?: on.first()
            if (range.sura != open) onSura(range.sura)
            Graph.reading.set(AyahRef(range.sura, range.from))
        }
    }
    val top = textOf(page).ranges.firstOrNull { it.sura == sura }?.from ?: 1

    // Following the recitation: the page goes on with it while it was on the page shown.
    val playingPage = current?.let { c.parts.pageOf(it) }
    var followed by remember { mutableStateOf(playingPage != null && playingPage == page) }
    val latest by rememberUpdatedState(playingPage)
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage + 1 }.collect { followed = it == latest } }
    LaunchedEffect(playingPage) {
        val p = playingPage ?: run { followed = false; return@LaunchedEffect }
        if (p == pager.settledPage + 1) followed = true
        else if (followed) pager.animateScrollToPage(p - 1)
    }
    LaunchedEffect(followed, current != null) { Graph.reading.following = current != null && followed }

    val away = playingPage?.let { it - page } ?: 0
    ReaderFrame(
        c, meta, top, QuranLayout.PAGES, onGo, onBack,
        light = Light.CALM,
        page = page,
        alone = alone,
        onAlone = onAlone,
        front = {
            PlayingPill(
                player.playWhenReady && away != 0 && !followed,
                // (The next pages are to the left.)
                if (away > 0) "←" else "→",
                current?.let { stringResource(R.string.reader_playing_at, it.aya) }.orEmpty(),
                Modifier.align(Alignment.BottomCenter),
            ) {
                val p = playingPage ?: return@PlayingPill
                scope.launch { followed = true; pager.animateScrollToPage(p - 1) }
            }
        },
    ) {
        val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            HorizontalPager(pager, Modifier.fillMaxSize().testTag("pages"), beyondViewportPageCount = 1, key = { it }) { i ->
                Box(Modifier.fillMaxSize()) {
                    MushafPage(
                        textOf(i + 1), current ?: shown, playing,
                        onTap = { ref ->
                            if (alone) onAlone(false)
                            else sheets(ayaSheet(context, c, ref, onListen = { shown = null; Graph.playSura(ref.sura, ref) }, onRecite = { onRecite(ref) }))
                        },
                        modifier = Modifier.padding(
                            top = if (alone) status + 22.dp else readerTop(),
                            bottom = if (alone) nav + 40.dp else LocalFoot.current + 8.dp,
                        ),
                    )
                    if (alone) Text(
                        "${i + 1}", style = Type.label, color = P.textDim,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = nav + 12.dp),
                    )
                }
            }
        }
    }
}

/** What a separator of the running text says: the page that begins, and the juzʾ if one begins on it. */
@Composable
private fun pageLabel(c: Content, page: Int): String {
    val juz = c.parts.juz.indexOfFirst { c.parts.pageOf(it) == page }.takeIf { it >= 0 }?.plus(1)
    return if (juz != null) stringResource(R.string.reader_page_juz, page, juz) else stringResource(R.string.reader_page, page)
}

/** What can be done with an āya touched: listen or recite from it, keep it, see its rules of tajwīd. */
private fun ayaSheet(context: Context, c: Content, ref: AyahRef, onListen: () -> Unit, onRecite: () -> Unit): SheetSpec {
    val name = context.getString(R.string.quran_at, c.sura(ref.sura).tname, ref.aya)
    return SheetSpec(
        title = name,
        subtitle = context.getString(R.string.aya_page, c.parts.pageOf(ref)),
        trailing = {
            val favorites by Graph.favorites.list.collectAsStateWithLifecycle()
            val kept = favorites.any { it.ref == ref }
            RoundBtn(
                if (kept) Ic.Bookmark else Ic.BookmarkBorder, stringResource(if (kept) R.string.favorite_remove else R.string.favorite_add),
                { Graph.favorites.toggle(ref) }, make = Make.Flat, tint = if (kept) P.accent else P.text,
            )
        },
        tiles = listOf(
            SheetAction(context.getString(R.string.aya_listen_from), Ic.Sound, onClick = onListen),
            SheetAction(context.getString(R.string.aya_recite_from), Ic.Mic, onClick = onRecite),
        ),
        actions = listOf(SheetAction(context.getString(R.string.tajweed_of_aya), Ic.Palette, next = { ayahTajweedSheet(context, name, c.text(ref)) })),
    )
}

/**
 * The reading screen around its text: the glass over its top (back, where one is, how the text is
 * shown) and, the pill touched, the search and the lists over the text. [alone]: the text without
 * them; Back brings them back.
 */
@Composable
private fun ReaderFrame(
    c: Content,
    meta: SuraMeta,
    aya: Int,
    layout: QuranLayout,
    onGo: (sura: Int, aya: Int?) -> Unit,
    onBack: () -> Unit,
    light: Light,
    scrolled: () -> Int = { 0 },
    page: Int? = null,
    alone: Boolean = false,
    onAlone: ((Boolean) -> Unit)? = null,
    front: @Composable BoxScope.() -> Unit = {},
    text: @Composable BoxScope.() -> Unit,
) {
    val sura = meta.index
    val sheets = LocalSheets.current
    val context = LocalContext.current
    var going by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        ReadingFrame(
            light, scrolled, bars = !alone, front = { if (!alone) front() }, content = text,
            top = {
                RoundBtn(Ic.Back, stringResource(R.string.detail_back), onBack)
                PlaceBar(c, meta, aya, page, Modifier.weight(1f)) { going = true }
                RoundBtn(
                    layout.icon, stringResource(R.string.reader_layout_now, stringResource(layout.label)),
                    {
                        sheets(displaySheet(context, layouts = true, onAlone = onAlone?.let { set ->
                            {
                                set(true)
                                Graph.toast(R.string.reader_alone_hint)
                            }
                        }))
                    },
                    Modifier.testTag("layout"),
                )
            },
        )
        if (alone) ScreenBack { onAlone?.invoke(false) }
        // Going elsewhere, from here: the search and the lists over the text.
        AnimatedVisibility(going, enter = fadeIn() + slideInVertically { -it / 10 }, exit = fadeOut() + slideOutVertically { -it / 10 }) {
            ScreenBack { going = false }
            QuranBrowser(
                onOpen = { s, a ->
                    going = false
                    // (This sūra chosen in the list: its beginning.)
                    onGo(s, a ?: if (s == sura) 1 else null)
                },
                onClose = { going = false },
            )
        }
    }
}

/** The āya at the top of the text: the first one that begins under the bar, else the one that fills the screen. */
private fun topAya(state: LazyListState): Int? {
    val info = state.layoutInfo
    // (Behind the glass over the text's top, an āya is laid out but no longer read.)
    val ayat = info.visibleItemsInfo.filter { (it.key as? String)?.startsWith("a-") == true && it.offset + it.size > info.textTop }
    val first = ayat.firstOrNull { it.offset >= info.textTop } ?: ayat.lastOrNull() ?: return null
    // A long āya that began above and still fills most of the screen is where one is.
    val before = ayat.firstOrNull()
    val at = if (before != null && before !== first && first.offset > (info.textTop + info.textFoot) / 2) before else first
    return AyahRef.parse((at.key as String).removePrefix("a-"))?.aya
}

/**
 * In the running text, the āya at the top: as with an āya at a time, the first that begins in view
 * (from the first line in full view), else the one that fills the screen.
 */
private fun topOfFlow(state: LazyListState, chunks: List<Pair<Int, AyatRun>>, layouts: Map<Int, TextLayoutResult>, pad: Int): Int? {
    val info = state.layoutInfo
    for (item in info.visibleItemsInfo) {
        val page = (item.key as? String)?.takeIf { it.startsWith("p-") }?.removePrefix("p-")?.toIntOrNull() ?: continue
        if (item.offset + item.size <= info.textTop) continue
        val run = chunks.firstOrNull { it.first == page }?.second ?: continue
        val l = layouts[page] ?: return run.range.from
        val y = info.textTop - item.offset - pad
        if (y <= 0) return run.range.from
        var line = l.getLineForVerticalPosition(y.toFloat())
        if (l.getLineTop(line) < y - 2) line++
        if (line >= l.lineCount) continue
        val start = l.getLineStart(line)
        val containing = run.ayaAt(start).aya
        if (run.startOf(containing) == start) return containing
        // (An āya that begins further down the screen's upper half is where one is; lower, the one before still fills it.)
        val next = (containing + 1..run.range.to).firstOrNull() ?: return containing
        val below = l.getLineTop(l.getLineForOffset(run.startOf(next))) - y
        return if (below > (info.textFoot - info.textTop) / 2) containing else next
    }
    return null
}

/**
 * Where one is, as a pill of glass one can touch: the sūra and the āya at the top of the text,
 * under them the juzʾ, the ḥizb and the page. Touched, it opens the search and the lists.
 */
@Composable
private fun PlaceBar(c: Content, meta: SuraMeta, aya: Int, page: Int?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ref = AyahRef(meta.index, aya.coerceIn(1, meta.ayas))
    val label = stringResource(R.string.reader_go)
    Column(
        modifier.height(48.dp).glass(24.dp).clickable(onClickLabel = label, onClick = onClick).semantics { contentDescription = label }.padding(horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.reader_place, meta.tname, ref.aya), style = Type.name.copy(fontSize = 16.sp, lineHeight = 20.sp), color = P.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            stringResource(R.string.reader_parts, c.parts.juzOf(ref), c.parts.hizbOf(ref), page ?: c.parts.pageOf(ref)),
            style = Type.label.copy(fontSize = 13.sp, lineHeight = 16.sp), color = P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
