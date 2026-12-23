package app.waraqa

import android.app.Application
import androidx.work.Configuration
import app.waraqa.data.AppLocale
import app.waraqa.recite.Readers
import app.waraqa.reminders.OldNames
import app.waraqa.reminders.Reminders
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class WaraqaApp : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(OldNames).build()

    /** Short of memory, or out of sight: a speech model kept for the next recitation is let go ([Readers]). */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) Readers.trim()
    }

    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        // The app's language: French unless chosen otherwise (here, or in Android's settings).
        AppLocale.adopt(this, Graph.settings.current.language)?.let { chosen -> Graph.settings.update { it.copy(language = chosen) } }
        AppLocale.apply(this, Graph.settings.current.language)
        Reminders.createChannel(this)
        // Plan reminders now and whenever what they depend on changes.
        Graph.scope.launch {
            Graph.settings.state
                .map { it.reminders }
                .distinctUntilChanged()
                .collect { runCatching { Reminders.reschedule(this@WaraqaApp) } }
        }
    }
}
