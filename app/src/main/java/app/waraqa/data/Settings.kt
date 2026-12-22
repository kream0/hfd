package app.waraqa.data

import android.content.Context
import app.waraqa.core.playback.GapMode
import app.waraqa.core.playback.PlanSpec
import app.waraqa.core.playback.QuranListening
import app.waraqa.core.playback.Reciter
import app.waraqa.core.playback.Reciters
import app.waraqa.core.progress.LearnOrder
import app.waraqa.core.reminders.ReminderConfig
import app.waraqa.recite.ReciteEngine
import app.waraqa.recite.ReciteLevel
import kotlinx.serialization.Serializable
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The app's language ([AppLocale]); SYSTEM follows the phone's. French by default. */
@Serializable
enum class AppLanguage(val tag: String) { FR("fr"), EN("en"), SYSTEM("") }

/** Black or paper. SYSTEM follows the phone's dark mode. */
@Serializable
enum class ThemeMode { SYSTEM, DARK, PAPER }

/**
 * How a sūra of the Qur'an section is laid out: an āya at a time (with its translation), the
 * muṣḥaf's pages one at a time (each fitted to the screen), or the text running on at the size
 * chosen, its pages marked by a fine line.
 */
@Serializable
enum class QuranLayout { AYAT, PAGES, FLOW }

/** Which translation of meanings shows under each āya. AUTO follows the app language. */
@Serializable
enum class TranslationChoice { AUTO, FR, EN }

@Serializable
data class AppSettings(
    val autoUpdate: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.FR,
    /** Translation of meanings under each āya. */
    val showTranslation: Boolean = true,
    val translation: TranslationChoice = TranslationChoice.AUTO,
    /** Qur'an text size, in sp. */
    val arabicSize: Int = 28,
    /** How the Qur'an section lays a sūra out. */
    val quranLayout: QuranLayout = QuranLayout.AYAT,
    /** everyayah.com recitation (see [Reciters]). */
    val reciter: String = Reciters.DEFAULT.id,
    /** The Qur'an section's reciter; null: the passages' one ([QuranListening.choice]). */
    val quranReciter: String? = null,
    /** Times each āya is recited in a row; [PlanSpec.INFINITE] = until skipped. Once by default: the passage plays through. */
    val repeatEach: Int = 1,
    /** Times the whole range is played; [PlanSpec.INFINITE] = loop. */
    val repeatRange: Int = 1,
    val gap: GapMode = GapMode.NONE,
    val speed: Float = 1f,
    /** Basmala before āya 1 of a sūra (other than al-Fātiḥa and at-Tawba). */
    val basmala: Boolean = true,
    /** Minutes of practice a day (listening + reciting from memory) that count for the streak. */
    val dailyGoalMin: Int = 15,
    /** Recitations heard in the Learn steps "listen" and "repeat". */
    val learnRepeats: Int = 3,
    /** The order Home offers the passages to learn in. */
    val learnOrder: LearnOrder = LearnOrder.SHORTEST,
    /** Send diagnostics to the developer ([app.waraqa.diag.Diag]): only once the person said yes. */
    val sendDiagnostics: Boolean = false,
    /** They answered that question, asked at the first start (3.0.3). Until then nothing leaves the phone. */
    val diagnosticsAsked: Boolean = false,
    /** Also a few Recite recordings, to debug recognition (off; the owner switches it on). */
    val sendRecordings: Boolean = false,
    /** Recite shows the text (words light up as they are recited); off, it stays hidden until recited. */
    val reciteShowText: Boolean = true,
    /** Recite listens with connected earbuds' microphone (off: the phone's). */
    val reciteHeadset: Boolean = true,
    /** Recite's recogniser: the CTC model once downloaded, or Tarteel's Whisper kept. */
    val reciteEngine: ReciteEngine = ReciteEngine.BEST,
    /** The review reminder; its time in minutes after midnight. */
    val remindReviews: Boolean = false,
    val reviewsAt: Int = 19 * 60,
    /** Passages of the reference list the owner doesn't want shown (ids; [app.waraqa.data.Content.hidden]). */
    val hiddenFadail: Set<String> = emptySet(),
    /** The Qur'an's letters in the colours of the rules of tajwīd. */
    val tajweed: Boolean = true,
    /** The colours switched off ([app.waraqa.core.tajweed.Family] names): the heavy rāʾ, until asked for. */
    val tajweedOff: Set<String> = setOf("TAFKHIM"),
    /**
     * What Recite does with a mistake: waits for the word (free), marks it and goes on (strict),
     * or also times the long vowels against their rule (tajwīd).
     */
    val reciteLevel: ReciteLevel = ReciteLevel.FREE,
    /** Unused since 2.10.3: the bar's button follows the player ([app.waraqa.Graph.listening]), not the last choice. Kept so old preferences still read. */
    val barListen: Boolean = false,
    /** The bar's button was held once (its choice was seen): the line saying it can be is gone. */
    val barMenuSeen: Boolean = false,
) {
    val reminders: ReminderConfig
        get() = ReminderConfig(reviews = remindReviews, reviewsAt = LocalTime.of(reviewsAt / 60, reviewsAt % 60))

    val reciterInfo: Reciter get() = Reciters.byId(reciter)

    /** The reciter chosen for the Qur'an section (a whole-sūra recitation doesn't have every sūra: [app.waraqa.Graph.quranReciter]). */
    val quranChoice: Reciter get() = QuranListening.choice(quranReciter, reciter)

    fun translationFor(uiLanguage: String): TranslationLang = when (translation) {
        TranslationChoice.FR -> TranslationLang.FR
        TranslationChoice.EN -> TranslationLang.EN
        TranslationChoice.AUTO -> if (uiLanguage == "fr") TranslationLang.FR else TranslationLang.EN
    }

    companion object {
        val ARABIC_SIZES = 20..48
        /** Choices offered in Settings (S, M, L, XL). */
        val ARABIC_PRESETS = listOf(24, 28, 32, 38)
        val REPEAT_EACH = listOf(1, 3, 5, 7, 10, PlanSpec.INFINITE)
        val REPEAT_RANGE = listOf(1, 2, 3, 5, 10, PlanSpec.INFINITE)
        val SPEEDS = listOf(0.75f, 0.9f, 1f, 1.1f, 1.25f)
        val GOALS = listOf(5, 10, 15, 20, 30, 45)
        val LEARN_REPEATS = listOf(2, 3, 5, 7)
    }
}

/** App settings in SharedPreferences (`hfd_settings.xml`, its name from before the app was Waraqa; included in Auto Backup). */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state.asStateFlow()
    val current: AppSettings get() = _state.value

    init {
        // Store what load() migrated, so a later choice isn't mistaken for an old default.
        if (prefs.getInt("defaults", 0) < DEFAULTS) save(_state.value)
    }

    fun update(block: (AppSettings) -> AppSettings) {
        val next = block(_state.value)
        _state.value = next
        save(next)
    }

    /**
     * Settings from outside (a backup file read back) in place of the current ones, each value
     * checked as when they are read at start: one out of range falls back to its default. What may
     * be sent to the developer stays as answered on this phone: the file may be someone else's.
     */
    fun restore(s: AppSettings) {
        val here = current
        save(s.copy(sendDiagnostics = here.sendDiagnostics, diagnosticsAsked = here.diagnosticsAsked, sendRecordings = here.sendRecordings))
        _state.value = load()
    }

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            autoUpdate = prefs.getBoolean("autoUpdate", d.autoUpdate),
            showTranslation = prefs.getBoolean("showTranslation", d.showTranslation),
            translation = enumOr(prefs.getString("translation", null), d.translation),
            theme = enumOr(prefs.getString("theme", null), d.theme),
            language = enumOr(prefs.getString("language", null), d.language),
            arabicSize = prefs.getInt("arabicSize", d.arabicSize).coerceIn(AppSettings.ARABIC_SIZES),
            quranLayout = enumOr(prefs.getString("quranLayout", null), d.quranLayout),
            reciter = Reciters.byId(prefs.getString("reciter", null)).id
                // Until 1.3.1 Alafasy was the default (saved with every other setting): move to the new one.
                .takeUnless { prefs.getInt("defaults", 0) < 2 && it == "alafasy" } ?: d.reciter,
            quranReciter = prefs.getString("quranReciter", null)?.takeIf { id -> Reciters.ALL.any { it.id == id } },
            repeatEach = prefs.getInt("repeatEach", d.repeatEach).takeIf { it in AppSettings.REPEAT_EACH }
                // Until 1.3.0 each āya played ×3 by default (saved with every other setting): back to the new default.
                ?.takeUnless { prefs.getInt("defaults", 0) < 1 && it == 3 } ?: d.repeatEach,
            repeatRange = prefs.getInt("repeatRange", d.repeatRange).takeIf { it in AppSettings.REPEAT_RANGE } ?: d.repeatRange,
            gap = enumOr(prefs.getString("gap", null), d.gap),
            speed = prefs.getFloat("speed", d.speed).coerceIn(0.5f, 2f),
            basmala = prefs.getBoolean("basmala", d.basmala),
            dailyGoalMin = prefs.getInt("dailyGoalMin", d.dailyGoalMin).takeIf { it in AppSettings.GOALS } ?: d.dailyGoalMin,
            learnRepeats = prefs.getInt("learnRepeats", d.learnRepeats).takeIf { it in AppSettings.LEARN_REPEATS } ?: d.learnRepeats,
            learnOrder = enumOr(prefs.getString("learnOrder", null), d.learnOrder),
            // (Until 3.0.2 it was on without a word, and saved so with every other setting: an answer only counts once asked for.)
            sendDiagnostics = prefs.getBoolean("diagnosticsAsked", false) && prefs.getBoolean("sendDiagnostics", d.sendDiagnostics),
            diagnosticsAsked = prefs.getBoolean("diagnosticsAsked", d.diagnosticsAsked),
            sendRecordings = prefs.getBoolean("sendRecordings", d.sendRecordings),
            reciteShowText = prefs.getBoolean("reciteShowText", d.reciteShowText),
            reciteHeadset = prefs.getBoolean("reciteHeadset", d.reciteHeadset),
            reciteEngine = enumOr(prefs.getString("reciteEngine", null), d.reciteEngine),
            remindReviews = prefs.getBoolean("remindReviews", d.remindReviews),
            reviewsAt = prefs.getInt("reviewsAt", d.reviewsAt).coerceIn(0, 24 * 60 - 1),
            hiddenFadail = prefs.getStringSet("hiddenFadail", null)?.toSet() ?: d.hiddenFadail,
            tajweed = prefs.getBoolean("tajweed", d.tajweed),
            tajweedOff = prefs.getStringSet("tajweedOff", null)?.toSet() ?: d.tajweedOff,
            // (Before 2.9.0 mistakes were always marked, and timing the long vowels was a switch.)
            reciteLevel = prefs.getString("reciteLevel", null)?.let { v -> ReciteLevel.entries.firstOrNull { it.name == v } }
                ?: if (prefs.getBoolean("reciteTajweed", false)) ReciteLevel.TAJWEED else d.reciteLevel,
            barListen = prefs.getBoolean("barListen", d.barListen),
            barMenuSeen = prefs.getBoolean("barMenuSeen", d.barMenuSeen),
        )
    }

    private fun save(s: AppSettings) {
        prefs.edit()
            .putBoolean("autoUpdate", s.autoUpdate)
            .putBoolean("showTranslation", s.showTranslation)
            .putString("translation", s.translation.name)
            .putString("theme", s.theme.name)
            .putString("language", s.language.name)
            .putInt("arabicSize", s.arabicSize)
            .putString("quranLayout", s.quranLayout.name)
            .putString("reciter", s.reciter)
            .putString("quranReciter", s.quranReciter)
            .putInt("repeatEach", s.repeatEach)
            .putInt("repeatRange", s.repeatRange)
            .putString("gap", s.gap.name)
            .putFloat("speed", s.speed)
            .putBoolean("basmala", s.basmala)
            .putInt("dailyGoalMin", s.dailyGoalMin)
            .putInt("learnRepeats", s.learnRepeats)
            .putString("learnOrder", s.learnOrder.name)
            .putBoolean("sendDiagnostics", s.sendDiagnostics)
            .putBoolean("diagnosticsAsked", s.diagnosticsAsked)
            .putBoolean("sendRecordings", s.sendRecordings)
            .putBoolean("reciteShowText", s.reciteShowText)
            .putBoolean("reciteHeadset", s.reciteHeadset)
            .putString("reciteEngine", s.reciteEngine.name)
            .putBoolean("remindReviews", s.remindReviews)
            .putInt("reviewsAt", s.reviewsAt)
            .putStringSet("hiddenFadail", s.hiddenFadail)
            .putBoolean("tajweed", s.tajweed)
            .putStringSet("tajweedOff", s.tajweedOff)
            .putString("reciteLevel", s.reciteLevel.name)
            .putBoolean("barListen", s.barListen)
            .putBoolean("barMenuSeen", s.barMenuSeen)
            // Settings of removed features (1.6.0: passage reminders, the location they needed).
            .remove("showWeak").remove("remindKursi").remove("remindMulk").remove("mulkAt")
            .remove("remindKahf").remove("kahfAt").remove("latitude").remove("longitude").remove("prayerMethod")
            // 1.9.0's microphone source (Recite now uses the earbuds when connected).
            .remove("reciteMic")
            .putInt("defaults", DEFAULTS)
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    companion object {
        const val PREFS = "hfd_settings"
        /**
         * Version of the defaults the stored settings were saved under (1: an āya plays once;
         * 2: Maher al-Muʿayqilī; 3: removed features' settings, the location among them, cleared).
         */
        private const val DEFAULTS = 3
    }
}
