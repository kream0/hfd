package app.waraqa.ui.components

import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.waraqa.ui.theme.P
import app.waraqa.ui.theme.Type
import java.util.Locale

data class SheetAction(
    val label: String,
    val icon: ImageVector? = null,
    val destructive: Boolean = false,
    /** Set: one of a few to choose from, lit when it is the one chosen. */
    val chosen: Boolean? = null,
    /** A line under its name. */
    val body: String? = null,
    /** When set, tapping opens this follow-up sheet (a picker, a confirmation…) instead of closing. */
    val next: (() -> SheetSpec)? = null,
    val onClick: () -> Unit = {},
)

data class SheetSpec(
    val title: String,
    val subtitle: String? = null,
    val actions: List<SheetAction> = emptyList(),
    /** Its main actions, as tiles above the others. */
    val tiles: List<SheetAction> = emptyList(),
    /** Beside the title, on its left (a star) and its right (a button, a switch). */
    val leading: (@Composable () -> Unit)? = null,
    val trailing: (@Composable () -> Unit)? = null,
    val content: (@Composable () -> Unit)? = null,
)

/** Opens a bottom sheet; provided by the root screen. */
val LocalSheets = compositionLocalOf<(SheetSpec) -> Unit> { {} }

/** Closes the open sheet; for a sheet's own [SheetSpec.content]. */
val LocalSheetClose = compositionLocalOf<() -> Unit> { {} }

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, lit: Boolean = false, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FillStar(if (lit) 1f else 0f, 60.dp)
        Spacer(Modifier.height(18.dp))
        Text(title, style = Type.displaySmall, color = P.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, style = Type.body, color = P.textDim, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            action()
        }
    }
}

/** How many [KeepScreenOn] are shown in each window (a screen of verses can open over another). */
private val screenOnHolders = java.util.WeakHashMap<View, Int>()

/**
 * Keeps the screen on while this is shown: wherever the verses are on screen (reading, Learn,
 * Review, Recite), the phone doesn't go dark while you read or recite.
 */
@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        screenOnHolders[view] = (screenOnHolders[view] ?: 0) + 1
        view.keepScreenOn = true
        onDispose {
            val left = (screenOnHolders[view] ?: 1) - 1
            if (left > 0) {
                screenOnHolders[view] = left
            } else {
                screenOnHolders.remove(view)
                view.keepScreenOn = false
            }
        }
    }
}

/** The language the screen is in, for dates and numbers. (Before Android 13 Locale.getDefault() stays the phone's when the app's is another.) */
@Composable
fun screenLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
