package app.waraqa.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.ui.Tab
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type

/** How high the bar at the foot of the screens is, and its round button. */
val BAR_HEIGHT = 66.dp

/** The room the bar takes at the foot of the screens: what scrolls ends above it. */
val LocalFoot = compositionLocalOf { 0.dp }

/** What the bar's one button does when nothing sounds: listens (the app is listening, [Graph.listening]), or recites aloud. */
internal enum class DockAct { LISTEN, RECITE }

/** What the bar is now, read by the bar, its button ([DockKey]) and the button's menu ([DockMenu]). */
internal class Dock(
    /** The text listened to or to listen to: the player's, or the open one. Null: nothing to listen to here. */
    val of: Listening?,
    val title: String?,
    /** The player holds [of] (playing or paused). */
    val loaded: Boolean,
    val playing: Boolean,
    /** [of] is the open text's own; else the player's sheet offers to open it. */
    val here: Boolean,
    val act: DockAct,
) {
    /** The app is listening to [of], playing or paused. */
    val listening get() = loaded && of != null && (playing || act == DockAct.LISTEN)
}

@Composable
internal fun dock(open: String?): Dock {
    val np by Graph.nowPlaying.collectAsStateWithLifecycle()
    val ui by Graph.player.state.collectAsStateWithLifecycle()
    val app by Graph.listening.collectAsStateWithLifecycle()
    val held = np
    val sounding = ui.playWhenReady && !ui.ended
    // The app is listening, playing or paused: the button is Play / Pause, whatever screen is
    // open and however the listening began (the bar, an āya's sheet, the notification). Else
    // (nothing played in this run, or a recitation since) it recites.
    val listens = sounding || app
    val own = open != null && held != null && held.plays(open)
    // Another text than the open one, listened to: the bar stays with it, paused too, on every
    // screen (2.8.0 kept it only on the screen it was heard on: back on a text, the microphone).
    // (An āya of the open text left by a lesson is neither: the bar offers the text.)
    val foreign = open != null && held != null && held.fadilaId != open
    val other = foreign && listens
    val loaded = held != null && (open == null || own || other)
    val id = if (loaded) held!!.fadilaId else open
    val of = id?.let { listening(it) }
    val title = if (loaded) held!!.title else of?.title
    val can = of != null && title != null
    return Dock(of.takeIf { can }, title.takeIf { can }, loaded && can, loaded && can && sounding, open != null && !other, if (loaded && can && listens) DockAct.LISTEN else DockAct.RECITE)
}

private fun listen(d: Dock) {
    if (d.loaded) { if (!d.playing) Graph.player.togglePlay() } else d.of?.let(::startListening)
}

private val Tab.icon: ImageVector
    get() = when (this) {
        Tab.HOME -> Ic.Home
        Tab.FADAIL -> Ic.Star
        Tab.QURAN -> Ic.Book
        Tab.STATS -> Ic.Chart
    }

/**
 * The tabs, in one capsule of glass at the foot of the screen; above them, in the same glass, what
 * is being listened to (a tap opens the full player).
 */
@Composable
fun TabsBar(tab: Tab, onTab: (Tab) -> Unit, onShow: () -> Unit, modifier: Modifier = Modifier) {
    val d = dock(null)
    Column(modifier.glass(BAR_HEIGHT / 2).padding(5.dp)) {
        if (d.listening) NowLine(d, onShow)
        Row(Modifier.height(BAR_HEIGHT - 10.dp)) {
            Tab.entries.forEach { t ->
                val on = t == tab
                val ink = if (on) P.onSelected else P.textDim
                Column(
                    Modifier.weight(1f).height(BAR_HEIGHT - 10.dp).chosen(28.dp, on).selectable(on, role = Role.Tab) { onTab(t) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(t.icon, contentDescription = null, tint = ink, modifier = Modifier.size(23.dp))
                    Text(
                        stringResource(t.label), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = Type.label.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                    )
                }
            }
        }
    }
}

/** What is being listened to, over the tabs: its name, where it is, how far the āya is. */
@Composable
private fun NowLine(d: Dock, onShow: () -> Unit) {
    val sheets = LocalSheets.current
    val np by Graph.nowPlaying.collectAsStateWithLifecycle()
    val ui by Graph.player.state.collectAsStateWithLifecycle()
    val of = d.of ?: return
    val title = d.title ?: return
    val opens = stringResource(R.string.player_open)
    Column(
        Modifier
            .fillMaxWidth()
            .pane(26.dp, transparent = true)
            .clickable(onClickLabel = opens) { sheets(playerSheet(of.id, title, strict = false, onShow = onShow)) }
            .semantics { contentDescription = opens }
            .testTag("player-open")
            .padding(start = 15.dp, end = 15.dp, top = 8.dp, bottom = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = Type.name.copy(fontSize = 16.sp), color = P.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            Text(nowReading(np, of.sura != null), style = Type.label, color = P.textDim, maxLines = 1)
        }
        ReadingProgress(ui.durationMs, Modifier.padding(top = 2.dp))
    }
}

/**
 * A text's bar, in the tabs' place while it is open: its name and what the button beside it would
 * do or what is heard of it (a tap opens the full player, [playerSheet]). Listening to something
 * else, it stays with that.
 */
@Composable
fun TextBar(open: String, onShow: () -> Unit, modifier: Modifier = Modifier) {
    val sheets = LocalSheets.current
    val ui by Graph.player.state.collectAsStateWithLifecycle()
    val np by Graph.nowPlaying.collectAsStateWithLifecycle()
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val d = dock(open)
    val of = d.of
    val title = d.title
    if (of == null || title == null) return
    val status =
        if (d.listening) listOf(nowReading(np, of.sura != null), np?.reciter?.short.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
        else stringResource(if (settings.reciteShowText) R.string.recite_way_reading_do else R.string.recite_way_memory_do)
    val opens = stringResource(R.string.player_open)
    Column(
        modifier
            .height(BAR_HEIGHT)
            .glass(BAR_HEIGHT / 2)
            .clickable(onClickLabel = opens) { sheets(playerSheet(of.id, title, strict = open == of.id, onShow = onShow.takeIf { !d.here })) }
            .semantics { contentDescription = opens }
            .testTag("player-open")
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = Type.name.copy(fontSize = 17.sp, lineHeight = 21.sp), color = P.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(status, style = Type.label.copy(lineHeight = 17.sp), color = P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (d.listening) ReadingProgress(ui.durationMs, Modifier.padding(top = 1.dp))
    }
}

/** The āya's progress, a thin line (read on its own: it moves ten times a second). */
@Composable
private fun ReadingProgress(durationMs: Long, modifier: Modifier) {
    val progress by Graph.player.progress.collectAsStateWithLifecycle()
    SeekBar(progress = if (durationMs > 0) progress.positionMs.toFloat() / durationMs else 0f, modifier = modifier, height = 8.dp, thickness = 3.dp, showHead = false)
}

/**
 * The lamp beside the bar, the app's one button: it pauses what sounds, else listens on (the app is
 * listening) or recites aloud; its icon says which. Held, it opens the choice ([DockMenu]);
 * [menu]: that choice is open, and it closes it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DockKey(open: String?, menu: Boolean, onRecite: () -> Unit, onMenu: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val d = dock(open)
    val icon = if (menu) Ic.Close else if (d.playing) Ic.Pause else if (d.act == DockAct.LISTEN) Ic.Play else Ic.Mic
    val label = stringResource(if (menu) R.string.close else if (d.playing) R.string.player_pause else if (d.act == DockAct.LISTEN) R.string.player_listen else R.string.recite)
    val hold = stringResource(R.string.dock_hold)
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    Box(
        modifier
            .graphicsLayer {
                scaleX = if (pressed) 0.95f else 1f
                scaleY = scaleX
            }
            .size(BAR_HEIGHT)
            .lamp(BAR_HEIGHT / 2)
            .combinedClickable(
                touch, ripple(), role = Role.Button, onClickLabel = label, onLongClickLabel = hold,
                onClick = { if (menu) onMenu(false) else if (d.playing) Graph.player.togglePlay() else if (d.act == DockAct.LISTEN) listen(d) else onRecite() },
                onLongClick = {
                    Graph.settings.update { it.copy(barMenuSeen = true) }
                    onMenu(true)
                },
            )
            .semantics { contentDescription = label }
            .testTag("dock-button"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = P.onPrimary, modifier = Modifier.size(27.dp))
    }
}

/** Until the button has been held once: a word over it saying it can be. */
@Composable
fun DockHint(modifier: Modifier = Modifier) {
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    if (settings.barMenuSeen) return
    Text(
        stringResource(R.string.dock_hold), style = Type.label.copy(fontSize = 13.sp), color = P.text, maxLines = 1,
        modifier = modifier.glass(16.dp).padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

/**
 * The choice the bar's button opens when held: listen (to the text open, or what the player
 * holds), recite reading (the text shown, followed by the voice) or recite from memory (the text
 * under frosted glass, each word clearing as it is said). Choosing one does it, and the button
 * does the same from then on. Pills of glass over the screen, above the button.
 */
@Composable
fun DockMenu(open: String?, onRecite: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val d = dock(open)
    @Composable
    fun item(icon: ImageVector, label: Int, detail: String, chosen: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
        Row(
            Modifier
                .alpha(if (enabled) 1f else 0.6f)
                .height(60.dp)
                .glass(30.dp)
                .clickable(enabled = enabled) {
                    onClose()
                    onClick()
                }
                .padding(start = 7.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(46.dp).then(if (chosen) Modifier.lamp(23.dp) else Modifier.pane(23.dp, high = true)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = if (chosen) P.onPrimary else P.text, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(stringResource(label), style = Type.title, color = P.text, maxLines = 1)
                Text(detail, style = Type.label.copy(fontSize = 13.sp, lineHeight = 17.sp), color = P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Column(modifier.testTag("dock-menu"), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val reciting = d.act == DockAct.RECITE
        item(Ic.Sound, R.string.player_listen, d.title ?: stringResource(R.string.dock_listen_none), chosen = !reciting, enabled = d.of != null) { listen(d) }
        item(Ic.Visible, R.string.recite_way_reading_do, stringResource(R.string.recite_way_reading_body), chosen = reciting && settings.reciteShowText) {
            Graph.settings.update { it.copy(reciteShowText = true) }
            onRecite()
        }
        item(Ic.Hidden, R.string.recite_way_memory_do, stringResource(R.string.recite_way_memory_body), chosen = reciting && !settings.reciteShowText) {
            Graph.settings.update { it.copy(reciteShowText = false) }
            onRecite()
        }
    }
}

/** The text fading into the ground behind the bars. */
@Composable
fun Veil(height: Dp, modifier: Modifier = Modifier) {
    val ground = P.background
    Box(modifier.fillMaxWidth().height(height).background(Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.86f to ground)))
}
