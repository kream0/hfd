package app.waraqa.diag

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import app.waraqa.BuildConfig
import java.io.InputStream

/**
 * How the app's runs before this one ended, told at the next start: a crash in native code, a
 * screen that stopped answering or a phone short of memory end the app without a word, and the
 * uncaught exceptions [Diag] catches are only the app's own. Android keeps the reason from Android
 * 11 on ("run.ended"); before, all there is to know is that a run stopped while on screen, and how
 * far it had come ("run.lost").
 */
object LastRun {
    private const val PREFS = "waraqa_last_run"
    private const val STAGE = "stage"
    private const val VERSION = "version"
    private const val TOLD = "told"

    /** Opening: nothing drawn yet. */
    const val OPENING = "opening"
    /** On screen, its first frame drawn. */
    const val SHOWN = "shown"
    /** Left for another app (or closed): Android may end it whenever it likes. */
    const val AWAY = "away"

    @Volatile private var context: Context? = null
    @Volatile private var stage: String? = null

    /** Where this run is, kept for the next one to read. Any thread; written only when it changes. */
    fun at(now: String) {
        val c = context
        if (c == null || now == stage) return
        stage = now
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(STAGE, now).putString(VERSION, BuildConfig.VERSION_NAME).apply()
    }

    /** Before the activity: remembers how far the run before had come. */
    @Volatile private var before: Pair<String?, String?>? = null

    fun begin(app: Context) {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        before = prefs.getString(STAGE, null) to prefs.getString(VERSION, null)
        context = app
    }

    fun report(app: Context) {
        val (was, version) = before ?: return
        if (Build.VERSION.SDK_INT >= 30) {
            ended(app, was, version)
        } else if (was == OPENING || was == SHOWN) {
            Diag.log("run.lost", "stage" to was, "version" to version)
        }
    }

    @RequiresApi(30)
    private fun ended(app: Context, was: String?, version: String?) {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val told = prefs.getLong(TOLD, 0L)
        val exits = app.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 8)
            .filter { it.timestamp > told }
        if (exits.isEmpty()) return
        prefs.edit().putLong(TOLD, exits.maxOf { it.timestamp }).apply()
        exits.forEachIndexed { i, e ->
            val reason = fault(e.reason)
                ?: ended(e.reason)?.takeIf { e.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE }
                ?: return@forEachIndexed
            Diag.log(
                "run.ended", "reason" to reason, "at" to e.timestamp, "status" to e.status, "importance" to e.importance,
                "pssMb" to e.pss / 1024, "what" to e.description,
                // The newest is the run just before this one: how far it had come.
                "stage" to was.takeIf { i == 0 }, "version" to version.takeIf { i == 0 },
                "trace" to runCatching { e.traceInputStream?.use { trace(e.reason, it) } }.getOrNull(),
            )
        }
    }

    /** The app's own fault; null for the other reasons, which are Android's or the user's. */
    @RequiresApi(30)
    private fun fault(reason: Int): String? = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        ApplicationExitInfo.REASON_ANR -> "not responding"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "couldn't start"
        else -> null
    }

    /** What Android does to any app in the background: told only when this one was on screen. */
    @RequiresApi(30)
    private fun ended(reason: Int): String? = when (reason) {
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "too much used"
        ApplicationExitInfo.REASON_SIGNALED -> "killed"
        else -> null
    }

    /** The part of Android's trace that says where it was. */
    @RequiresApi(30)
    private fun trace(reason: Int, stream: InputStream): String? = when (reason) {
        ApplicationExitInfo.REASON_ANR -> mainThread(stream.bufferedReader().lineSequence())
        ApplicationExitInfo.REASON_CRASH_NATIVE -> Tombstone.summary(stream.readBytes())
        else -> null
    }

    /** The main thread's first frames, of a freeze's text trace. */
    internal fun mainThread(lines: Sequence<String>): String? =
        lines.dropWhile { !it.startsWith("\"main\"") }.drop(1).takeWhile { it.isNotBlank() }
            .map { it.trim() }.filter { it.startsWith("at ") || it.startsWith("native: #") }
            .map { it.removePrefix("at ").removePrefix("native: ").replace(Regex("\\bpc [0-9a-f]+\\s+"), "") }
            .take(14).joinToString(" < ").ifEmpty { null }
}
