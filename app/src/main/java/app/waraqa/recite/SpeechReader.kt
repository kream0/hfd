package app.waraqa.recite

import app.waraqa.BuildConfig
import app.waraqa.core.recite.Arabic
import app.waraqa.diag.Diag
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The recogniser a listener reads with (a Recite session, the search by reciting), loaded at its
 * first use and kept until [close]: the CTC model when it is on the phone and reads the reference
 * clip right, else Whisper (its encoder on the NPU where there is a build for the phone). Use it
 * from one thread, the one that reads.
 */
class SpeechReader(private val models: () -> ReciteModels) {
    private var whisper: Whisper? = null
    private var ctc: CtcEngine? = null
    /** The CTC model didn't load or misread the reference clip: Whisper reads. */
    @Volatile private var ctcFailed = false

    /** The models' files as they were when one was loaded (the CTC model's, Whisper's); null until then. What [Readers] keeps it for. */
    @Volatile var readsWith: List<String?>? = null
        internal set

    /** Freed for good ([close]): a session still holding it reads nothing more with it (and loads nothing again). */
    private var closed = false

    /** The CTC model was there and did not read (it didn't load, or misread the reference clip): not kept for the next session, which tries it again ([Readers]). */
    val failed: Boolean get() = ctcFailed

    /** Whether a model is loaded (any thread: for a "loading" line). */
    @Volatile var loaded = false
        private set

    /**
     * What reads an utterance: its sound, and what the follower expects or wants checked (empty
     * for a free reading); null where no model is on the phone or none loads.
     */
    /** Whether the model reading places letters in time (the CTC one does): the long vowels can then be timed. */
    val timing: Boolean get() = ctc != null

    /** How sure the CTC model was of the last utterance it read; null with Whisper, or when it wrote nothing. Read it on the reading thread. */
    val sure: Float? get() = ctc?.sure

    /**
     * Whisper reads: it mishears a word in forty of a clean recitation (the bench: 47 of 2,052
     * left wrong or missed, the CTC model 4), too many to hold a reciter up at each ([ReciteLevel.FREE]).
     */
    val rough: Boolean get() = ctc == null && whisper != null

    fun reader(): ((FloatArray, String) -> String?)? {
        if (closed) return null
        ctc?.let { return it::transcribe }
        whisper?.let { w -> return { pcm, expected -> w.transcribe(pcm, expected) } }
        val m = models()
        if (m.ctc != null && !ctcFailed) {
            val engine = CtcEngine.load(m.ctc.path)
            if (engine != null && ctcReads(engine)) {
                ctc = engine
                readsWith = Readers.key(m)
                loaded = true
                return engine::transcribe
            }
            engine?.close()
            ctcFailed = true
        }
        val file = m.whisper ?: return null
        val w = Whisper.load(file.path)?.also { whisper = it; npuOn(it) } ?: return null
        readsWith = Readers.key(m)
        loaded = true
        return { pcm, expected -> w.transcribe(pcm, expected) }
    }

    /** The CTC model on the reference clip (al-Ikhlāṣ 112:1): used only if it reads it as it is. */
    private fun ctcReads(engine: CtcEngine): Boolean {
        val pcm = ReciteSession.referenceClip() ?: return true
        val started = System.currentTimeMillis()
        val text = engine.transcribe(pcm)
        val right = text != null && Arabic.skeleton(text) == Arabic.skeleton(REFERENCE_TEXT)
        Diag.log("ctc.selftest", "text" to text, "right" to right, "ms" to System.currentTimeMillis() - started)
        return right
    }

    /**
     * The encoder on the NPU if this phone has a build of it ([NpuEncoder]), used once it reads the
     * reference clip (al-Ikhlāṣ 112:1) as it is: QNN set up, then one reading (some 150 ms).
     */
    private fun npuOn(w: Whisper) {
        val encoder = ReciteSession.npuEncoder() ?: return
        val binary = encoder.file ?: return
        val pcm = ReciteSession.referenceClip() ?: return
        if (!encoder.trying(BuildConfig.VERSION_CODE)) return
        try {
            if (w.setUpNpu(binary) != null) return
            val started = System.currentTimeMillis()
            val text = w.transcribe(pcm, onNpu = true)
            val right = text != null && Arabic.skeleton(text) == Arabic.skeleton(REFERENCE_TEXT)
            w.npu = right
            Diag.log("npu.selftest", "text" to text, "right" to right, "ms" to System.currentTimeMillis() - started)
            // Read wrong: its encoder output against the CPU's on the same clip tells a layout, a
            // scale or a precision fault apart (the CPU reading takes some 500 ms, once).
            if (!right) {
                w.transcribe(pcm, onNpu = false)
                Diag.log("npu.compare", "when" to "selftest", "result" to w.npuCompare())
            }
        } finally {
            encoder.tried()
        }
    }

    /**
     * Once a run, when the session closes (not at its start, where it held up the first readings):
     * the model on a reference recitation (al-Ikhlāṣ 112:1, Alafasy), to tell a recognition
     * problem on the phone from a problem with what the microphone hears. (Threads, measured on
     * the owner's phone on 2 Oct: 4 take 1.38 s a reading, 6 take 1.47 s, 8 take 1.62 s.)
     */
    private fun selfTest(w: Whisper) {
        if (selfTested) return
        selfTested = true
        val pcm = ReciteSession.referenceClip() ?: return
        val started = System.currentTimeMillis()
        val text = w.transcribe(pcm, onNpu = false)
        Diag.log("whisper.selftest", "expected" to REFERENCE_TEXT, "text" to text, "ms" to System.currentTimeMillis() - started)
        // The NPU's reading of the same clip against the CPU's, how close its encoder comes.
        if (w.npu) {
            val npuText = w.transcribe(pcm, onNpu = true)
            Diag.log("npu.compare", "when" to "close", "text" to npuText, "result" to w.npuCompare())
        }
    }

    /** Frees the models, after Whisper's once-a-run reading of the reference clip. On the reading thread. */
    fun close() {
        closed = true
        whisper?.let(::selfTest)
        whisper?.close()
        whisper = null
        ctc?.close()
        ctc = null
        readsWith = null
        loaded = false
    }

    companion object {
        @Volatile private var selfTested = false
        /** What the reference clip says (al-Ikhlāṣ 112:1). */
        private const val REFERENCE_TEXT = "قُلْ هُوَ ٱللَّهُ أَحَدٌ"
    }
}

/**
 * The reading thread and the recogniser, kept between Recite sessions: each session used to load
 * the model again and try it on the reference clip before its first reading (the owner's phone,
 * 11 Nov: ctc.load 978 ms, then the clip's reading), and going through a lesson's passages opens a
 * session for each. Now the model stays loaded for [keepMs] after the last session closed, and
 * is freed at once when Android asks for memory or the app leaves the screen ([trim]): it holds
 * some 200 MB. One thread reads for every session: it is the one kept on the fast cores, and the
 * one Android's performance hints know ([Boost]).
 */
object Readers {
    private val executor = Executors.newSingleThreadScheduledExecutor { run -> Thread(run, "recite-reader").apply { isDaemon = true } }

    /** The thread every reading is made on, one at a time. Never closed. */
    val thread: ExecutorCoroutineDispatcher = executor.asCoroutineDispatcher()

    private val lock = Any()
    private var kept: SpeechReader? = null
    private var users = 0
    /** Counts what happened since a freeing was planned: a session opened meanwhile calls it off. */
    private var changes = 0

    /** What a recogniser is kept for: the models' files. */
    fun key(models: ReciteModels): List<String?> = listOf(models.ctc?.path, models.whisper?.path)

    /**
     * The recogniser for a session that reads with [models]: the one kept, if what it loaded is
     * what this session would load (not after another choice in Settings, nor a model downloaded
     * since), and the CTC model did not fail in it (the next session tries it again).
     */
    fun take(models: () -> ReciteModels): SpeechReader = synchronized(lock) {
        changes++
        val have = kept
        if (have != null && !have.failed && have.readsWith == key(models())) {
            users++
            return have
        }
        // The old one goes once its readings are over (on the reading thread).
        have?.let { old -> executor.execute { free(old) } }
        SpeechReader(models).also { kept = it; users = 1 }
    }

    /** A session is over: its recogniser is kept a while for the next one. */
    fun release(reader: SpeechReader) {
        synchronized(lock) {
            if (reader !== kept) return
            users = (users - 1).coerceAtLeast(0)
            if (users > 0) return
            val planned = ++changes
            // (Nothing loaded, or the CTC model failed: nothing to keep.)
            executor.schedule({ free(planned) }, if (reader.failed || reader.readsWith == null) 0 else keepMs, TimeUnit.MILLISECONDS)
        }
    }

    /** Android is short of memory, or the app is out of sight: the model goes now unless a session is reading. */
    fun trim() {
        val planned = synchronized(lock) { if (users > 0 || kept == null) return else ++changes }
        executor.execute { free(planned) }
    }

    /** On the reading thread. */
    private fun free(planned: Int) {
        val reader = synchronized(lock) {
            if (changes != planned || users > 0) return
            kept.also { kept = null }
        } ?: return
        free(reader)
    }

    /** On the reading thread. */
    private fun free(reader: SpeechReader) {
        val loaded = reader.loaded
        reader.close()
        if (loaded) Diag.log("recite.freed")
    }

    /**
     * How long the model stays loaded after a session: the time to go from one passage to the
     * next, and to come back to one. Set by the app ([roomFor]): since Android 14 an app in front
     * is no longer told that memory runs short, so on a phone with little of it the model only
     * stays the time to start again.
     */
    @Volatile var keepMs = KEEP_MS

    /** [keepMs] for a phone with [totalBytes] of memory. */
    fun roomFor(totalBytes: Long, lowRam: Boolean): Long = if (lowRam || totalBytes < ROOMY_BYTES) KEEP_SHORT_MS else KEEP_MS

    private const val KEEP_MS = 120_000L
    private const val KEEP_SHORT_MS = 10_000L
    /** A phone sold as having 6 GB says a little under. */
    private const val ROOMY_BYTES = 5_000_000_000L
}
