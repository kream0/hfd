package app.hfd.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hfd.ui.theme.P
import app.hfd.ui.theme.Type

/**
 * [Filled] and [Accent]: the screen's main action; [Outline]: the others, drawn as a tonal pill
 * (no line around it: surfaces are told apart by their tone, as Android's own apps do).
 */
enum class PillStyle { Filled, Accent, Outline }

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: PillStyle = PillStyle.Outline,
    enabled: Boolean = true,
) {
    val (bg, fg) = when (style) {
        PillStyle.Filled, PillStyle.Accent -> P.primary to P.onPrimary
        PillStyle.Outline -> P.surfaceHigh to P.text
    }
    Row(
        modifier
            .height(46.dp)
            .clip(CircleShape)
            .background(if (enabled) bg else bg.copy(alpha = bg.alpha * 0.4f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Type.button, color = if (enabled) fg else fg.copy(alpha = 0.5f), maxLines = 1)
    }
}

@Composable
fun IconBtn(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = P.text,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    bordered: Boolean = false,
    contentDescription: String? = null,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .then(if (bordered) Modifier.background(P.surfaceHigh) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/**
 * A connected button group (Material 3's): one tonal button per option, a few dp apart, the
 * group's ends round, the inner corners tight; the chosen one turns into a full pill in the
 * selected tone.
 */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEachIndexed { i, label ->
            val isSelected = i == selected
            val inner by animateDpAsState(if (isSelected) 24.dp else 8.dp, label = "segment")
            val shape = RoundedCornerShape(
                topStart = if (i == 0) 24.dp else inner, bottomStart = if (i == 0) 24.dp else inner,
                topEnd = if (i == options.lastIndex) 24.dp else inner, bottomEnd = if (i == options.lastIndex) 24.dp else inner,
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(shape)
                    .background(if (isSelected) P.selected else P.surfaceHigh)
                    .selectable(isSelected, role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = Type.button.copy(fontSize = 14.sp),
                    color = if (isSelected) P.onSelected else P.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A switch: a tonal track, filled when on, the thumb growing as it does. Without [onCheckedChange] it only shows (its row is the switch). */
@Composable
fun Toggle(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val thumb by animateDpAsState(if (checked) 22.dp else 16.dp, label = "thumb")
    val x by animateDpAsState(if (checked) 52.dp - 22.dp - 5.dp else 7.dp, label = "switch")
    Box(
        modifier
            .size(width = 52.dp, height = 32.dp)
            .clip(CircleShape)
            .background(if (checked) P.primary else P.surfaceHighest)
            .then(if (onCheckedChange != null) Modifier.toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange) else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = x)
                .size(thumb)
                .clip(CircleShape)
                .background(if (checked) P.onPrimary else P.textDim),
        )
    }
}

@Composable
fun Stepper(value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", enabled = value > range.first) { onChange(value - 1) }
        Text(
            value.toString(),
            style = Type.clock,
            color = P.text,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        StepButton("+", enabled = value < range.last) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(P.surfaceHigh)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Type.title, color = if (enabled) P.text else P.textFaint)
    }
}

/** A card: a tonal surface, round-cornered, with no line around it. */
@Composable
fun Modifier.card(radius: Dp = 28.dp): Modifier =
    clip(RoundedCornerShape(radius)).background(P.surface)

/**
 * Item [index] of [count] in a grouped list (Android's own lists since 16): each item its own
 * tonal tile, a couple of dp apart, the group's outer corners round and the inner ones tight.
 */
@Composable
fun Modifier.groupItem(index: Int, count: Int, outer: Dp = 24.dp, inner: Dp = 6.dp): Modifier {
    val shape = RoundedCornerShape(
        topStart = if (index == 0) outer else inner, topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner, bottomEnd = if (index == count - 1) outer else inner,
    )
    return padding(horizontal = 12.dp).padding(bottom = if (index == count - 1) 0.dp else 2.dp).clip(shape).background(P.surfaceLow)
}

/** A section's heading: a short title in the accent, as Android's settings set theirs. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = P.accent) {
    Text(text, style = Type.labelBold.copy(fontSize = 14.sp, lineHeight = 20.sp), color = color, modifier = modifier)
}

@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = Type.display, color = P.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}
