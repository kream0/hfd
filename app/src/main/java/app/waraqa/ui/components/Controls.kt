package app.waraqa.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type

/**
 * What a button is made of: the [Lamp] (a screen's main action, one a screen), [Glass] (over what
 * scrolls or shines behind), [Flat] (on a card, a pane or a sheet), [Bare] (its icon alone).
 */
enum class Make { Lamp, Glass, Flat, Bare }

@Composable
private fun Modifier.made(make: Make, radius: Dp, enabled: Boolean): Modifier = when (make) {
    Make.Lamp -> lamp(radius, enabled)
    Make.Glass -> glass(radius)
    Make.Flat -> pane(radius, high = true)
    Make.Bare -> clip(CircleShape)
}

/** A button gives a little under the finger. */
@Composable
private fun Modifier.gives(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    make: Make = Make.Flat,
    enabled: Boolean = true,
    color: Color = Color.Unspecified,
    height: Dp = 52.dp,
) {
    val touch = remember { MutableInteractionSource() }
    val ink = if (make == Make.Lamp) P.onPrimary else if (color != Color.Unspecified) color else P.text
    Row(
        modifier
            .gives(touch)
            .heightIn(min = height)
            .made(make, height / 2, enabled)
            .clickable(touch, ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (height < 52.dp) 18.dp else 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = ink.copy(alpha = if (enabled) 1f else 0.5f), modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(9.dp))
        }
        Text(
            text, style = if (height < 52.dp) Type.button.copy(fontSize = 15.sp) else Type.button,
            color = ink.copy(alpha = if (enabled) 1f else 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A round button: an icon, named by [contentDescription]. */
@Composable
fun RoundBtn(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    make: Make = Make.Glass,
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp,
    tint: Color = Color.Unspecified,
    enabled: Boolean = true,
) {
    val touch = remember { MutableInteractionSource() }
    val ink = if (tint != Color.Unspecified) tint else if (make == Make.Lamp) P.onPrimary else P.text
    Box(
        modifier
            .gives(touch)
            .size(size)
            .made(make, size / 2, enabled)
            .clickable(touch, ripple(), enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = ink.copy(alpha = if (enabled) 1f else 0.35f), modifier = Modifier.size(iconSize))
    }
}

/** One of a few, side by side: the chosen one lit. [make]: glass on a screen, flat on a pane or a sheet. */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    make: Make = Make.Flat,
) {
    Row(modifier.fillMaxWidth().made(make, 24.dp, true).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .chosen(20.dp, on)
                    .selectable(on, role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = Type.button.copy(fontSize = if (options.size > 4) 14.sp else 15.sp),
                    color = if (on) P.onSelected else P.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A switch, lit as the lamp when on. Without [onCheckedChange] it only shows (its row is the switch). */
@Composable
fun Toggle(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val x by animateDpAsState(if (checked) 26.dp else 4.dp, label = "switch")
    val p = P
    Box(
        modifier
            .size(width = 54.dp, height = 32.dp)
            .clip(CircleShape)
            .drawBehind { if (checked) drawRect(slanted(160f, size, 0f to p.lamp, 1f to p.lampEdge)) else drawRect(p.surfaceHigh) }
            .then(if (onCheckedChange != null) Modifier.toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange) else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset(x = x).size(24.dp).clip(CircleShape).background(if (checked) KNOB else P.textFaint))
    }
}

private val KNOB = Color(0xFFFAFFFE)

/** A number between a minus and a plus. */
@Composable
fun Stepper(value: String, minus: Boolean, plus: Boolean, less: String, more: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        StepButton("−", less, minus, onMinus)
        Text(value, style = Type.figure.copy(fontSize = 34.sp, lineHeight = 40.sp), color = P.text, maxLines = 1)
        StepButton("+", more, plus, onPlus)
    }
}

@Composable
fun StepButton(sign: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).pane(24.dp, high = true).clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(sign, style = Type.title.copy(fontSize = 24.sp, lineHeight = 28.sp), color = if (enabled) P.text else P.textFaint)
    }
}

/** A section's heading: a short title in the accent. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = P.accent) {
    Text(text, style = Type.labelBold, color = color, modifier = modifier)
}

/** A tab's title, large, with its buttons on the right. */
@Composable
fun ScreenHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 12.dp)) {
        Row(Modifier.heightIn(min = 52.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = Type.display, color = P.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            trailing()
        }
        if (subtitle != null) Text(subtitle, style = Type.label.copy(fontSize = 15.sp), color = P.textDim, modifier = Modifier.padding(top = 2.dp))
    }
}

/** The top of a screen opened over another: its way back ([icon], [close]), its title, a line under it, and what goes on the right. */
@Composable
fun TopLine(
    icon: ImageVector,
    close: String,
    onClose: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    large: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RoundBtn(icon, close, onClose)
        Column(Modifier.weight(1f)) {
            Text(title, style = if (large) Type.displaySmall.copy(fontSize = 24.sp, lineHeight = 30.sp) else Type.name.copy(fontSize = 19.sp), color = P.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.invoke()
        }
        trailing()
    }
}
