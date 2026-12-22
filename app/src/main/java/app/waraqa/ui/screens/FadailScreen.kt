package app.waraqa.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.core.progress.Stats
import app.waraqa.playback.PlaySession
import app.waraqa.ui.AppViewModel
import app.waraqa.ui.components.FadilaRow
import app.waraqa.ui.components.Ic
import app.waraqa.ui.components.Light
import app.waraqa.ui.components.LitScreen
import app.waraqa.ui.components.Loader
import app.waraqa.ui.components.LocalFoot
import app.waraqa.ui.components.RoundBtn
import app.waraqa.ui.components.ScreenHeader
import app.waraqa.ui.components.paneItem
import app.waraqa.ui.components.scrolledPx
import app.waraqa.ui.uiLanguage

/** Every passage, in the reference list's order, with its progress; and all of them to listen to in a row. */
@Composable
fun FadailScreen(app: AppViewModel) {
    val content by Graph.content.content.collectAsStateWithLifecycle()
    val progress by Graph.progress.state.collectAsStateWithLifecycle()
    val np by Graph.nowPlaying.collectAsStateWithLifecycle()
    val ui by Graph.player.state.collectAsStateWithLifecycle()
    val allTitle = stringResource(R.string.play_all_title)
    val lang = uiLanguage
    val list = rememberLazyListState()
    LitScreen(Light.TITLE, scrolled = { list.scrolledPx() }) {
        val c = content
        if (c == null) {
            Loader(Modifier.align(Alignment.Center))
            return@LitScreen
        }
        val learnt = remember(progress, c) {
            val now = System.currentTimeMillis()
            c.fadail.map { Stats.fadila(progress, it, Graph.progress.fsrs, now) }
        }
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), list, contentPadding = PaddingValues(bottom = LocalFoot.current + 28.dp)) {
            item {
                val count = if (c.hidden.isEmpty()) stringResource(R.string.fadail_count, c.fadail.size) else stringResource(R.string.fadail_edit_count, c.fadail.size, c.allFadail.size)
                ScreenHeader(
                    stringResource(R.string.tab_fadail),
                    subtitle = stringResource(R.string.fadail_known, count, learnt.count { it.total > 0 && it.memorised == it.total }),
                ) {
                    val all = np?.session?.fadilaId == PlaySession.ALL
                    val playing = all && ui.playWhenReady && !ui.ended
                    RoundBtn(
                        if (playing) Ic.Pause else Ic.Queue, stringResource(if (playing) R.string.play_all_pause else R.string.play_all),
                        { if (all) Graph.player.togglePlay() else Graph.playAll(allTitle, lang) },
                    )
                    RoundBtn(Ic.Tune, stringResource(R.string.tab_settings), { app.openSettings() })
                }
                Spacer(Modifier.height(14.dp))
            }
            itemsIndexed(c.fadail, key = { _, it -> it.id }) { i, f ->
                FadilaRow(f, learnt[i].fraction, onClick = { app.openFadila(f.id) }, modifier = Modifier.paneItem(i, c.fadail.size))
            }
        }
    }
}
