package app.waraqa.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.data.Content
import app.waraqa.ui.components.Toggle
import app.waraqa.ui.components.paneItem
import app.waraqa.ui.components.name
import app.waraqa.ui.components.whereLabel
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type

/**
 * Which passages of the reference list the app shows: each with a switch. One switched off is
 * neither listed, offered to learn, reviewed nor played with the others ([Graph.hideFadila]); what
 * was learnt of it is kept, and comes back with it.
 */
fun LazyListScope.passagesShown(c: Content) {
    item(key = "body") {
        Text(stringResource(R.string.fadail_edit_body), style = Type.label, color = P.textDim, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 14.dp))
    }
    itemsIndexed(c.allFadail, key = { _, f -> f.id }) { i, f ->
        val shown = f.id !in c.hidden
        Row(
            Modifier
                .fillMaxWidth()
                .paneItem(i, c.allFadail.size)
                .toggleable(shown, role = Role.Switch) { show ->
                    // The last one shown stays: a list of none would leave nothing to learn.
                    if (!show && c.fadail.size <= 1) Graph.toast(R.string.fadail_edit_last) else Graph.hideFadila(f.id, hide = !show)
                }
                .heightIn(min = 64.dp)
                .padding(horizontal = 18.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Text(f.name, style = Type.name, color = if (shown) P.text else P.textDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(whereLabel(f), style = Type.label, color = P.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // The row is the switch (one target, a whole line): this one only shows it.
            Toggle(shown, onCheckedChange = null)
        }
    }
}
