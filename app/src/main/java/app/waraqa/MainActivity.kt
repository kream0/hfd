package app.waraqa

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.waraqa.data.AppLocale
import app.waraqa.data.ThemeMode
import app.waraqa.diag.Frames
import app.waraqa.diag.LastRun
import app.waraqa.ui.AppRoot
import app.waraqa.ui.AppViewModel
import app.waraqa.ui.components.sessionFor
import app.waraqa.ui.theme.DarkPalette
import app.waraqa.ui.theme.WaraqaTheme
import app.waraqa.ui.theme.LightPalette
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** The app's language comes with the activity's context ([AppLocale]). */
    override fun attachBaseContext(newBase: Context) {
        // Changed in Android's settings while the app was open: the activity comes back in it.
        AppLocale.adopt(newBase, Graph.settings.current.language)?.let { chosen -> Graph.settings.update { it.copy(language = chosen) } }
        super.attachBaseContext(AppLocale.wrap(newBase, Graph.settings.current.language))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applySystemBars(isDark(Graph.settings.current.theme, systemDark()))
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val settings by Graph.settings.state.collectAsStateWithLifecycle()
            val dark = isDark(settings.theme, isSystemInDarkTheme())
            LaunchedEffect(dark) { applySystemBars(dark) }
            WaraqaTheme(dark) {
                AppRoot(appViewModel)
            }
        }
    }

    private fun systemDark(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun isDark(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.PAPER -> false
    }

    /** Status / navigation bar icons that read on the chosen theme, and a matching window behind it. */
    private fun applySystemBars(dark: Boolean) {
        val style = if (dark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        window.setBackgroundDrawable(ColorDrawable((if (dark) DarkPalette else LightPalette).background.toArgb()))
    }

    override fun onStart() {
        super.onStart()
        LastRun.at(LastRun.OPENING)
        Graph.player.connect()
        Graph.updater.checkIfDue()
        Frames.watch(this)
    }

    override fun onStop() {
        super.onStop()
        LastRun.at(LastRun.AWAY)
        Frames.stop(this)
        Graph.player.disconnect()
        Graph.progress.flush()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_INSTALL_STATUS -> Graph.updater.onInstallStatus(this, intent)
            ACTION_OPEN_PLAYER -> appViewModel.openPlaying()
            ACTION_REVIEW -> appViewModel.review()
            ACTION_OPEN_FADILA, ACTION_LISTEN_FADILA -> {
                val id = intent.getStringExtra(EXTRA_FADILA) ?: return
                val listen = intent.action == ACTION_LISTEN_FADILA
                Graph.scope.launch {
                    val content = Graph.content.content.filterNotNull().first()
                    val f = content.fadila(id) ?: return@launch
                    appViewModel.flow = null
                    appViewModel.openFadila(id)
                    if (listen) {
                        val lang = if (resources.configuration.locales[0].language == "fr") "fr" else "en"
                        Graph.player.play(sessionFor(f, f.title.pick(lang), Graph.ranges.get(f.id, f.size)))
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "app.waraqa.INSTALL_STATUS"
        const val ACTION_OPEN_PLAYER = "app.waraqa.OPEN_PLAYER"
        const val ACTION_OPEN_FADILA = "app.waraqa.OPEN_FADILA"
        const val ACTION_LISTEN_FADILA = "app.waraqa.LISTEN_FADILA"
        const val ACTION_REVIEW = "app.waraqa.REVIEW"
        const val EXTRA_FADILA = "fadila"
    }
}
