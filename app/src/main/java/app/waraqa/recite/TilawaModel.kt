package app.waraqa.recite

import android.content.Context
import android.os.SystemClock
import app.waraqa.diag.Diag
import dev.tilawa.Tilawa
import dev.tilawa.TilawaOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Tilawa (github.com/yazinsai/tilawa, MIT; `dev.tilawa:tilawa-android`): a streaming phoneme model
 * and its own tracker, run on the phone (its engine in QuickJS, the model with our ONNX Runtime).
 * The reciter may choose it ([ReciteEngine.TILAWA]); the CTC model stays the default.
 *
 * Measured on the Recite bench (19 Dec): it followed every word of the 60 cases, pocket and noise
 * included, and finds a start inside a passage; but it flagged none of the five swapped words
 * (it lit «ٱلضَّآلِّينَ» said «ٱلْمَغْضُوبِ»).
 *
 * Loaded once per run of the app and kept. Its model (the v3 "lite", 25 MB), the Qur'an
 * reference (8.5 MB) and the rest, 36 MB in all, are downloaded from tilawa.dev on first use into
 * the app's no-backup files, checked against their SHA-256 by the SDK. Its usage telemetry is off.
 */
object TilawaModel {
    /** The app, set at start ([app.waraqa.Graph.init]). */
    @Volatile var context: () -> Context? = { null }

    /** Megabytes downloaded on first use: the lite model, the Qur'an reference and the rest (35.7 MB on the smoke run, 19 Dec). */
    const val MB = 36

    private val lock = Mutex()
    @Volatile private var loaded: Tilawa? = null

    /** The first download's progress (0–1) while it runs, else null. */
    private val _download = MutableStateFlow<Float?>(null)
    val download: StateFlow<Float?> = _download.asStateFlow()

    val ready: Boolean get() = loaded != null

    /** The engine, loaded (and its files downloaded) on first use; null if it can't be. */
    suspend fun load(): Tilawa? = lock.withLock {
        loaded?.let { return it }
        val app = context() ?: return null
        val started = SystemClock.elapsedRealtime()
        val got = HashMap<String, Pair<Long, Long>>()
        try {
            val t = Tilawa.create(
                app,
                TilawaOptions(
                    tier = "lite",
                    telemetry = false,
                    onProgress = { p ->
                        synchronized(got) {
                            got[p.key] = p.loaded to p.total
                            val total = got.values.sumOf { it.second }
                            if (total > 0) _download.value = got.values.sumOf { it.first }.toFloat() / total
                        }
                    },
                ),
            )
            loaded = t
            Diag.log(
                "tilawa.load", "ms" to SystemClock.elapsedRealtime() - started, "model" to t.model.id, "version" to t.model.version,
                "tier" to t.model.tier, "backend" to t.model.backend, "downloaded" to got.values.sumOf { it.second },
            )
            t
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Diag.error("tilawa.load", e)
            null
        } finally {
            _download.value = null
        }
    }
}
