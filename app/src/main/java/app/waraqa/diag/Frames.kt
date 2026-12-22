package app.waraqa.diag

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window

/**
 * How smoothly the screens are drawn on the phone, which no emulator tells (its GPU is a
 * program): for each screen left, how long its frames took and how many came late ("ui.frames").
 */
object Frames {
    /** Fewer frames say nothing of a screen. */
    private const val ENOUGH = 120
    private const val MOST = 6_000
    private const val LINES = 40

    private val thread by lazy { HandlerThread("frames").apply { start() } }
    private val total = ArrayList<Float>()
    private val gpu = ArrayList<Float>()
    private var late = 0
    private var logged = 0
    private var hertz = 0f
    private var seen = 0

    /** The Qur'an's text is there: the screens are drawn whole. */
    @Volatile var loaded = false

    /** The screen drawn now: what kind it is, never what is read on it. */
    var screen: String = "start"
        @Synchronized set(value) {
            if (value == field) return
            report()
            field = value
        }

    private val listener = Window.OnFrameMetricsAvailableListener { _, m, _ -> add(m) }

    fun watch(activity: Activity) {
        @Suppress("DEPRECATION")
        hertz = (if (Build.VERSION.SDK_INT >= 30) activity.display else activity.windowManager.defaultDisplay)?.refreshRate ?: 60f
        activity.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
    }

    fun stop(activity: Activity) {
        runCatching { activity.window.removeOnFrameMetricsAvailableListener(listener) }
        synchronized(this) { report() }
    }

    private fun sinceStart() = SystemClock.uptimeMillis() - Process.getStartUptimeMillis()

    @Synchronized
    private fun add(m: FrameMetrics) {
        val took = m.getMetric(FrameMetrics.TOTAL_DURATION)
        LastRun.at(LastRun.SHOWN)
        // The first frames build what the GPU needs for each effect (kept for the next starts).
        if (seen < 3) Diag.log("ui.start", "frame" to ++seen, "ms" to took / 1_000_000, "sinceStart" to sinceStart(), "text" to loaded)
        if (total.size >= MOST || m.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return
        total += took / 1e6f
        val due = if (Build.VERSION.SDK_INT >= 31) m.getMetric(FrameMetrics.DEADLINE) else (1e9f / hertz).toLong()
        if (took > due) late++
        if (Build.VERSION.SDK_INT >= 31) gpu += m.getMetric(FrameMetrics.GPU_DURATION) / 1e6f
    }

    private fun report() {
        if (total.size >= ENOUGH && logged < LINES) {
            logged++
            total.sort()
            gpu.sort()
            fun List<Float>.at(p: Int) = if (isEmpty()) null else Math.round(this[(size - 1) * p / 100] * 10) / 10f
            Diag.log(
                "ui.frames", "screen" to screen, "n" to total.size, "hz" to Math.round(hertz), "latePct" to 100 * late / total.size,
                "p50" to total.at(50), "p90" to total.at(90), "p99" to total.at(99), "gpu50" to gpu.at(50), "gpu90" to gpu.at(90),
            )
        }
        total.clear()
        gpu.clear()
        late = 0
    }
}
