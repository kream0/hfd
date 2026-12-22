package app.waraqa.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.data.AppSettings
import app.waraqa.ui.components.LocalSheets
import app.waraqa.ui.components.SettingLine
import app.waraqa.ui.components.Toggle
import app.waraqa.ui.components.pane
import androidx.compose.ui.semantics.Role
import app.waraqa.ui.components.SheetSpec
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import java.util.Locale

internal fun hhmm(minutes: Int) = String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60)

@Composable
fun RemindersSection(settings: AppSettings) {
    val context = LocalContext.current
    val sheets = LocalSheets.current
    // A reminder needs notifications: ask again when one is switched on (Android 13+).
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Graph.toast(R.string.notifications_denied)
    }
    fun toggle(on: Boolean, set: (AppSettings) -> AppSettings) {
        Graph.settings.update(set)
        if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    SettingLine(
        stringResource(R.string.remind_reviews), stringResource(R.string.remind_at, hhmm(settings.reviewsAt)),
        onClick = { sheets(timeSheet(context, { it.reviewsAt }, { s, m -> s.copy(reviewsAt = m) })) },
    ) { Toggle(settings.remindReviews, { on -> toggle(on) { it.copy(remindReviews = on) } }) }
}

/** Pick a time in steps of 15 minutes (and hours); [get] / [set] read and write the setting. */
fun timeSheet(context: Context, get: (AppSettings) -> Int, set: (AppSettings, Int) -> AppSettings) = SheetSpec(
    title = context.getString(R.string.time_title),
    content = {
        val settings by Graph.settings.state.collectAsStateWithLifecycle()
        val value = get(settings)
        fun pick(delta: Int) = Graph.settings.update { set(it, Math.floorMod(get(it) + delta, 24 * 60)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            TimeStep("−1h") { pick(-60) }
            TimeStep("−15") { pick(-15) }
            Text(hhmm(value), style = Type.display, color = P.text, modifier = Modifier.padding(horizontal = 8.dp))
            TimeStep("+15") { pick(15) }
            TimeStep("+1h") { pick(60) }
        }
    },
)

@Composable
private fun TimeStep(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(50.dp).pane(25.dp, high = true).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Type.labelBold, color = P.text)
    }
}
