package app.waraqa.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import app.waraqa.Graph
import app.waraqa.R
import app.waraqa.core.fadail.Fadila
import app.waraqa.core.playback.QuranListening
import app.waraqa.core.progress.LearnStep
import app.waraqa.core.quran.AyahRef
import app.waraqa.ui.screens.startLearning
import app.waraqa.ui.screens.startTest

enum class Tab(@StringRes val label: Int) {
    HOME(R.string.tab_home),
    FADAIL(R.string.tab_fadail),
    QURAN(R.string.tab_quran),
    STATS(R.string.tab_stats),
}

/** The settings' pages: the first one leads to the others. */
enum class SettingsPage(@StringRes val title: Int) {
    ROOT(R.string.tab_settings),
    GOAL(R.string.settings_goal_page),
    PASSAGES(R.string.fadail_edit_title),
    RECITE(R.string.settings_recite_page),
    AUDIO(R.string.settings_audio_page),
    APP(R.string.settings_app_page),
}

/** Full-screen practice flows, over everything else. */
sealed interface PracticeFlow {
    data object Learn : PracticeFlow
    /** Review what's due, or only [only] (e.g. "test this āya"). */
    data class Review(val only: List<AyahRef>? = null) : PracticeFlow
    data class Test(val fadilaId: String) : PracticeFlow
    /** Reciting a passage aloud, checked by speech recognition (Graph.recite). */
    data class Recite(val fadilaId: String) : PracticeFlow
}

/** App-level navigation state; saved so the app reopens exactly where it was left. */
class AppViewModel : ViewModel() {
    private var _tab by mutableStateOf(Tab.HOME)
    private var _fadila by mutableStateOf<String?>(null)
    private var _flow by mutableStateOf<PracticeFlow?>(null)

    /** The settings' pages open, the last one shown; Back goes to the one before (or closes them). */
    var settings by mutableStateOf<List<SettingsPage>>(emptyList())
        private set

    fun openSettings(page: SettingsPage = SettingsPage.ROOT) {
        settings = settings + page
    }

    fun closeSettings() {
        settings = settings.dropLast(1)
    }

    /** The muṣḥaf's page alone, without the bars over it ([app.waraqa.data.QuranLayout.PAGES]). */
    var pageAlone by mutableStateOf(false)

    var tab: Tab
        get() = _tab
        set(v) {
            _tab = v
            persist()
        }

    /** Faḍīla open in the detail view, over the current tab; or a sūra of the Qur'an section ([QuranListening.id]). */
    var fadila: String?
        get() = _fadila
        set(v) {
            _fadila = v
            if (v == null) pageAlone = false
            persist()
        }

    var flow: PracticeFlow?
        get() = _flow
        set(v) {
            _flow = v
            persist()
        }

    init {
        Graph.sessions.session.value?.let { s ->
            _tab = Tab.entries.firstOrNull { it.name == s.openTab } ?: Tab.HOME
            _fadila = s.openFadila
            _flow = when {
                s.openFlow == "learn" && s.learn != null && s.learn.step != LearnStep.DONE -> PracticeFlow.Learn
                s.openFlow?.startsWith("test:") == true && s.test != null -> PracticeFlow.Test(s.openFlow!!.removePrefix("test:"))
                else -> null
            }
        }
    }

    private fun persist() {
        val flowName = when (val f = _flow) {
            PracticeFlow.Learn -> "learn"
            is PracticeFlow.Review -> "review"
            is PracticeFlow.Test -> "test:${f.fadilaId}"
            // Not resumed after a restart: a recitation starts again from its first āya.
            is PracticeFlow.Recite -> null
            null -> null
        }
        Graph.sessions.update { it.copy(openTab = _tab.name, openFadila = _fadila, openFlow = flowName) }
    }

    fun selectTab(t: Tab) {
        fadila = null
        tab = t
    }

    fun openFadila(id: String) {
        fadila = id
    }

    /** The āya a sūra was opened at (a search result, a juzʾ, a favourite): its screen goes there, then forgets it. */
    var suraTarget by mutableStateOf<AyahRef?>(null)

    /** Opens sūra [sura] in the Qur'an section's reading view, at āya [aya] if given. */
    fun openSura(sura: Int, aya: Int? = null) {
        suraTarget = aya?.let { AyahRef(sura, it) }
        fadila = QuranListening.id(sura)
    }

    fun learn(f: Fadila, fromIndex: Int? = null) {
        startLearning(f, fromIndex)
        flow = PracticeFlow.Learn
    }

    fun review(only: List<AyahRef>? = null) {
        flow = PracticeFlow.Review(only)
    }

    /** Recite passage [f] aloud (its chosen sub-range), checked by speech recognition. */
    fun recite(f: Fadila) {
        val range = Graph.ranges.get(f.id, f.size)
        Graph.openRecite(f.id, f.ayat.subList(range.from, range.to + 1))
        flow = PracticeFlow.Recite(f.id)
    }

    /**
     * Recite anywhere in the Qur'an: the app finds what is being said and follows it there.
     * [near]: where the reciter is likely to be (the sūra open; [show]: its page stays shown
     * meanwhile); [start]: an āya to begin at without looking ("recite from here").
     */
    fun reciteAnywhere(near: AyahRef? = null, start: AyahRef? = null, show: Boolean = false) {
        Graph.reciteAnywhere(near, start, show)
        flow = PracticeFlow.Recite("")
    }

    /**
     * The recitation is closed. One found (or begun) in a sūra leaves that sūra open where it was
     * reached: reciting a few words is also how a passage is found.
     */
    fun closeRecite() {
        val s = Graph.recite.value
        val ui = s?.ui?.value
        val reached = ui?.takeIf { QuranListening.suraOf(it.id) != null && !it.locating }?.let { u -> u.targets.getOrNull(u.next?.first ?: u.targets.lastIndex)?.ref }
        Graph.closeRecite()
        flow = null
        if (reached != null) openSura(reached.sura, reached.aya)
    }

    fun test(f: Fadila) {
        startTest(f)
        flow = PracticeFlow.Test(f.id)
    }

    /** From the notification: show what's playing (or what would resume). */
    fun openPlaying() {
        val id = Graph.nowPlaying.value?.fadilaId ?: return
        if (Graph.content.content.value?.fadila(id) != null || QuranListening.suraOf(id) != null) {
            flow = null
            settings = emptyList()
            fadila = id
        }
    }
}
