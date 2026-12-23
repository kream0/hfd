package app.waraqa.recite

import android.content.Context
import android.os.Build
import android.os.PerformanceHintManager
import android.os.Process
import androidx.annotation.RequiresApi
import app.waraqa.diag.Diag
import java.io.File

/**
 * The recogniser's threads asked to run as fast as the phone can: a reading is a burst of work
 * every third of a second with the cores at rest in between, and a core at rest has slowed down;
 * its first tens of milliseconds are then read at a fraction of the speed. Android's performance
 * hints (12 and later; the phone's maker decides what they do) are told how long each reading took
 * against a target no reading meets, so the cores are brought up to speed when one is reported;
 * nothing is reported between recitations, and the hints end when the model is freed ([close]).
 * Until then the threads also come before the app's background work
 * ([Process.THREAD_PRIORITY_DISPLAY]; the interface's own threads stay ahead).
 */
class Boost private constructor(private val session: Any?, private val raised: Boolean) : AutoCloseable {
    /** A reading took [nanos]. */
    fun took(nanos: Long) {
        val hints = session ?: return
        // (Under the target: not a reading but a question about one already made, answered from
        // its kept frames. Reported, it would say the work is on time.)
        if (nanos <= TARGET_NANOS || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        runCatching { Hints.took(hints, nanos) }
    }

    /** On the reading thread, as [around]: it gets its ordinary priority back. */
    override fun close() {
        runCatching { (session as? AutoCloseable)?.close() }
        if (raised) runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT) }
    }

    /** Android 12's own classes, apart: an older Android never loads them. */
    @RequiresApi(Build.VERSION_CODES.S)
    private object Hints {
        fun open(context: Context, tids: IntArray): Pair<Any?, Long?> {
            val manager = context.getSystemService(PerformanceHintManager::class.java) ?: return null to null
            return manager.createHintSession(tids, TARGET_NANOS) to manager.preferredUpdateRateNanos
        }

        fun took(session: Any, nanos: Long) = (session as PerformanceHintManager.Session).reportActualWorkDuration(nanos)
    }

    companion object {
        /** No reading is this short: each one reported asks for more speed ([took] leaves out what is shorter). */
        private const val TARGET_NANOS = 5_000_000L

        private fun threads(): Set<Int> =
            runCatching { File("/proc/self/task").list()?.mapNotNull { it.toIntOrNull() }?.toSet() }.getOrNull().orEmpty()

        private fun name(tid: Int): String? = runCatching { File("/proc/self/task/$tid/comm").readText().trim() }.getOrNull()

        /**
         * Runs [load] on the calling thread, the one that will read, and takes that thread and the
         * [workers] threads [load] creates from it (ONNX Runtime's, which it doesn't name: they
         * keep their creator's name, and other threads born meanwhile, the microphone's for one,
         * are told apart by theirs) as those to keep fast.
         */
        fun <T> around(context: Context?, workers: Int, load: () -> T): Pair<T, Boost> {
            val raised = runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY) }.isSuccess
            val me = Process.myTid()
            val before = threads()
            val loaded = load()
            val own = name(me)
            val born = (threads() - before - me).filter { own != null && name(it) == own }.sorted().take(workers)
            val tids = (born + me).toIntArray()
            var session: Any? = null
            var rate: Long? = null
            if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { Hints.open(context, tids) }
                    .onSuccess { session = it.first; rate = it.second }
                    .onFailure { Diag.error("recite.boost", it) }
            }
            Diag.log("recite.boost", "priority" to raised, "threads" to tids.size, "workers" to workers, "hints" to (session != null), "rateMs" to rate?.let { it / 1_000_000 })
            return loaded to Boost(session, raised)
        }
    }
}
