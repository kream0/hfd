package app.waraqa.recite

import app.waraqa.core.ctc.CtcRecognizer
import app.waraqa.core.ctc.OrtCtcModel
import app.waraqa.diag.Diag

/**
 * The CTC recogniser on the phone: mrmuminov's Qur'an FastConformer ([SpeechModel.CTC]) run by
 * ONNX Runtime on the CPU. It reads an utterance in one pass, with no decoder: on an ARM core some
 * 30 ms per second of audio (ctcspeed.yml), and on the bench 97 % of words right against the
 * Whisper model's 94.5 %, most of all for a muffled or noisy voice. Use it from one thread.
 */
class CtcEngine private constructor(private val model: OrtCtcModel, private val threads: Int, private val boost: Boost) : AutoCloseable {
    private val recognizer = CtcRecognizer(model)
    private var closed = false

    /** How sure the model was of the last utterance read (null when it wrote nothing). */
    val sure: Float? get() = recognizer.sure

    /** As [Whisper.transcribe]: the text heard in [pcm], or [expected]'s words checked ("?\n…"); null if it failed. */
    fun transcribe(pcm: FloatArray, expected: String = ""): String? {
        check(!closed) { "closed" }
        val started = System.currentTimeMillis()
        val from = System.nanoTime()
        val text = runCatching { recognizer.transcribe(pcm, expected) }.onFailure { Diag.error("ctc.text", it) }.getOrNull()
        boost.took(System.nanoTime() - from)
        // The text and the time it took are in recite.partial / recite.heard (and ctc.selftest): a
        // line per reading here as well, three a second, used up ntfy's 250 messages a day in one
        // evening's recitation, and nothing of 2.10.0 nor 2.10.1 came through (13 Nov).
        if (text == null) Diag.log("ctc.text", "seconds" to pcm.size / Whisper.SAMPLE_RATE.toFloat(), "ms" to System.currentTimeMillis() - started, "threads" to threads, "failed" to true)
        return text
    }

    override fun close() {
        if (!closed) {
            closed = true
            boost.close()
            runCatching { model.close() }
        }
    }

    companion object {
        /** The application, set by the app (for Android's performance hints: [Boost]). */
        @Volatile var context: () -> android.content.Context? = { null }

        /**
         * How many threads read, with [pinned] fast cores to keep them on (0: not kept on any, the
         * cores are all alike or nearly, unknown, or the phone is a 32-bit one): a thread for each
         * fast core but one, which the interface wants, four at most; two at least, and two where
         * nothing is kept on fast cores, as before 3.0.4 (more threads spread over fast and slow
         * cores were never measured). On an ARM server core with the app's model and ONNX Runtime
         * (tools/ctc/tune.py, 23 Dec; ms for 2, 8 and 20 s of sound, workers spinning): two threads
         * 41, 132, 342; three 32, 97, 250; four 28, 79, 195. The phone's: recite.partial's ms.
         */
        internal fun threads(pinned: Int): Int = (if (pinned >= 5) 4 else pinned - 1).coerceIn(2, 4)

        /**
         * Null where ONNX Runtime or the model doesn't load (logged: ctc.load). Call it on the
         * thread that will read: it is kept on the phone's fast cores, and so are ONNX Runtime's
         * workers, created here (a Snapdragon 7 Gen 4's three small cores are several times slower).
         */
        fun load(path: String): CtcEngine? {
            val started = System.currentTimeMillis()
            // (One fast core alone, a Snapdragon 870's: two threads were kept on that single core. Not kept there.)
            val pinned = Whisper.bigCores >= 2 && Whisper.pinToBigCores()
            val threads = threads(if (pinned) Whisper.bigCores else 0)
            // (Its workers, created here, are asked to run fast with the thread that reads: Boost.)
            val (model, boost) = Boost.around(context(), threads - 1) {
                runCatching { OrtCtcModel(path, threads, spin = pinned) }.onFailure { Diag.error("ctc.load", it) }.getOrNull()
            }
            // Throwable too: a missing native library is an Error, not an Exception (runCatching takes both).
            Diag.log("ctc.load", "ok" to (model != null), "ms" to System.currentTimeMillis() - started, "bytes" to java.io.File(path).length(), "threads" to threads, "big" to Whisper.bigCores, "pinned" to pinned)
            if (model == null) boost.close()
            return model?.let { CtcEngine(it, threads, boost) }
        }
    }
}
