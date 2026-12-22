package app.waraqa.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type

/** Rows that belong together, on one pane, under a heading if they have one. */
@Composable
fun Group(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) SectionLabel(title, Modifier.padding(start = 24.dp, end = 20.dp, top = 22.dp, bottom = 9.dp))
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp).pane().padding(vertical = 4.dp), content = content)
}

/** A setting: its name, what it is for, its control under them. */
@Composable
fun SettingBlock(title: String, description: String?, control: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 13.dp)) {
        Text(title, style = Type.title, color = P.text)
        if (!description.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(description, style = Type.label, color = P.textDim)
        }
        Spacer(Modifier.height(12.dp))
        control()
    }
}

/** A setting: its name, what it is for, a small control on the right (or, with [onClick], a row to press). */
@Composable
fun SettingLine(title: String, description: String?, onClick: (() -> Unit)? = null, control: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.title, color = P.text)
            if (!description.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(description, style = Type.label, color = P.textDim)
            }
        }
        Spacer(Modifier.width(14.dp))
        control()
    }
}

/** A row that opens a page of settings: its icon, its name, what is set there. */
@Composable
fun SettingLink(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 66.dp).padding(start = 14.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).pane(20.dp, high = true), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = P.accent, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.title.copy(fontSize = 16.5.sp), color = P.text)
            Text(value, style = Type.label, color = P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Ic.Forward, contentDescription = null, tint = P.textFaint, modifier = Modifier.size(18.dp))
    }
}

/** A choice in a sheet or a page: a star, lit for the one chosen, its name and what it does; [note] on the right. */
@Composable
fun ChoiceRow(title: String, body: String?, on: Boolean, onClick: () -> Unit, note: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().chosen(22.dp, on).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FillStar(if (on) 1f else 0f, 28.dp)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(title, style = Type.title.copy(fontSize = 16.5.sp), color = if (on) P.onSelected else P.text, modifier = Modifier.weight(1f))
                if (note != null) Text(note, style = Type.label, color = P.textDim)
            }
            if (body != null) Text(body, style = Type.label.copy(fontSize = 14.5.sp, lineHeight = 20.sp), color = if (on) P.text.copy(alpha = 0.86f) else P.textDim, modifier = Modifier.padding(top = 1.dp))
        }
        trailing()
    }
}

/** A line of a sheet: an icon, what it does, its value, and the arrow that opens it. */
@Composable
fun SheetLine(icon: ImageVector, label: String, value: String? = null, lit: Boolean = false, enabled: Boolean = true, arrow: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pane(16.dp, transparent = true).clickable(enabled = enabled, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = P.textDim, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, style = Type.body.copy(fontSize = 15.sp), color = P.textDim, maxLines = 1)
        Spacer(Modifier.width(12.dp))
        Text(
            value.orEmpty(), style = Type.title.copy(fontSize = 15.sp), color = if (lit) P.accent else P.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Icon(Ic.Forward, contentDescription = null, tint = if (arrow && enabled) P.textFaint else Color.Transparent, modifier = Modifier.size(16.dp))
    }
}
