package app.waraqa.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The open sheet: a pane of thick glass risen over the screen, a little off its edges. Its heading
 * stays while what it holds scrolls; pulled down, touched beside or Back, it goes. [onShow] swaps
 * in a follow-up sheet. [visible]: also true while it leaves (what lies behind it is then frosted).
 */
@Composable
fun SheetHost(spec: SheetSpec?, visible: MutableTransitionState<Boolean>, onShow: (SheetSpec) -> Unit, onDismiss: () -> Unit) {
    var last by remember { mutableStateOf<SheetSpec?>(null) }
    if (spec != null) last = spec
    LaunchedEffect(spec != null) { visible.targetState = spec != null }
    val still = remember { MutableInteractionSource() }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(P.scrim).clickable(still, indication = null, onClick = onDismiss))
        }
        AnimatedVisibility(visible, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            val shown = last ?: return@AnimatedVisibility
            val pulled = remember(shown) { Animatable(0f) }
            val scope = rememberCoroutineScope()
            val far = with(LocalDensity.current) { 90.dp.toPx() }
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .offset { IntOffset(0, pulled.value.roundToInt()) }
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp, top = 40.dp)
                    .fillMaxWidth()
                    .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.88f)
                    .glass(36.dp, sheet = true)
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = {}),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .draggable(
                            rememberDraggableState { d -> scope.launch { pulled.snapTo((pulled.value + d).coerceAtLeast(0f)) } },
                            Orientation.Vertical,
                            onDragStopped = { v -> if (pulled.value > far || v > 1800f) onDismiss() else pulled.animateTo(0f) },
                        )
                        .padding(start = 22.dp, end = 22.dp, top = 12.dp),
                ) {
                    Box(Modifier.align(Alignment.CenterHorizontally).size(width = 38.dp, height = 4.dp).clip(CircleShape).background(P.textFaint.copy(alpha = 0.6f)))
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        shown.leading?.let {
                            it()
                            Spacer(Modifier.width(14.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(shown.title, style = Type.displaySmall, color = P.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (!shown.subtitle.isNullOrBlank()) {
                                Text(shown.subtitle, style = Type.label.copy(fontSize = 15.sp, lineHeight = 21.sp), color = P.textDim, modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                        shown.trailing?.let {
                            Spacer(Modifier.width(12.dp))
                            CompositionLocalProvider(LocalSheetClose provides onDismiss) { it() }
                        }
                    }
                }
                key(shown) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 20.dp)) {
                        val press = { action: SheetAction ->
                            val follow = action.next?.invoke()
                            if (follow != null) onShow(follow) else {
                                onDismiss()
                                action.onClick()
                            }
                        }
                        if (shown.tiles.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                shown.tiles.forEach { a -> ActionTile(a, Modifier.weight(1f)) { press(a) } }
                            }
                        }
                        shown.content?.let { content -> CompositionLocalProvider(LocalSheetClose provides onDismiss) { content() } }
                        shown.actions.forEach { a -> ActionRow(a) { press(a) } }
                    }
                }
            }
        }
    }
    // Back is the sheet's while it is open: the screens' own wait (ScreenBack).
    if (spec != null) BackHandler(onBack = onDismiss)
}

/** Whether a sheet is open over the screens. */
val LocalSheetOpen = compositionLocalOf { false }

/**
 * Back for a screen. The last handler composed is asked first, and a choice made in a sheet can
 * compose the screen under it anew (the text's layout): so a screen's waits while a sheet is open.
 */
@Composable
fun ScreenBack(onBack: () -> Unit) = BackHandler(enabled = !LocalSheetOpen.current, onBack = onBack)

/** One of a sheet's two or three main actions: a tall tile, its icon above its name. */
@Composable
private fun ActionTile(action: SheetAction, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(108.dp).pane(26.dp, high = true).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        if (action.icon != null) Icon(action.icon, contentDescription = null, tint = P.accent, modifier = Modifier.size(24.dp))
        Text(action.label, style = Type.title.copy(lineHeight = 19.sp), color = P.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ActionRow(action: SheetAction, onClick: () -> Unit) {
    if (action.chosen != null) {
        ChoiceRow(action.label, action.body, action.chosen, onClick)
        return
    }
    Row(
        Modifier.fillMaxWidth().pane(16.dp, transparent = true).clickable(onClick = onClick).heightIn(min = 54.dp).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (action.destructive) P.error else P.text
        if (action.icon != null) {
            Icon(action.icon, contentDescription = null, tint = ink, modifier = Modifier.size(23.dp))
            Spacer(Modifier.width(15.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(action.label, style = Type.title, color = ink)
            if (action.body != null) Text(action.body, style = Type.label, color = P.textDim)
        }
    }
}
