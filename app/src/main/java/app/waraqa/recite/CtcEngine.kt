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
class CtcEngine private constructor(private val model: OrtCtcModel, private val threads: Int) : AutoCloseable {
    private val recognizer = CtcRecognizer(model)
    private var closed = false

    /** How sure the model was of the last utterance read (null when it wrote nothing). */
    val sure: Float? get() = recognizer.sure

    /** As [Whisper.transcribe]: the text heard in [pcm], or [expected]'s words checked ("?\n…"); null if it failed. */
    fun transcribe(pcm: FloatArray, expected: String = ""): String? {
        check(!closed) { "closed" }
        val started = System.currentTimeMillis()
        val text = runCatching { recognizer.transcribe(pcm, expected) }.onFailure { Diag.error("ctc.text", it) }.getOrNull()
        // The text and the time it took are in recite.partial / recite.heard (and ctc.selftest): a
        // line per reading here as well, three a second, used up ntfy's 250 messages a day in one
        // evening's recitation, and nothing of 2.10.0 nor 2.10.1 came through (13 Nov).
        if (text == null) Diag.log("ctc.text", "seconds" to pcm.size / Whisper.SAMPLE_RATE.toFloat(), "ms" to System.currentTimeMillis() - started, "threads" to threads, "failed" to true)
        return text
    }

    override fun close() {
        if (!closed) {
            closed = true
            runCatching { model.close() }
        }
    }

    companion object {
        /**
         * Two threads: on an ARM server core 3 s of audio take 57 ms with two and 72–81 with four
         * (four only win past ten seconds: 20 s in 246 ms against 350). ctc.text has the phone's.
         */
        private const val THREADS = 2

        /**
         * Null where ONNX Runtime or the model doesn't load (logged: ctc.load). Call it on the
         * thread that will read: it is kept on the phone's fast cores, and so are ONNX Runtime's
         * workers, created here (a Snapdragon 7 Gen 4's three small cores are several times slower).
         */
        fun load(path: String): CtcEngine? {
            val started = System.currentTimeMillis()
            val pinned = Whisper.pinToBigCores()
            val model = runCatching { OrtCtcModel(path, THREADS) }
                .onFailure { Diag.error("ctc.load", it) }
                .getOrNull()
            // Throwable too: a missing native library is an Error, not an Exception (runCatching takes both).
            Diag.log("ctc.load", "ok" to (model != null), "ms" to System.currentTimeMillis() - started, "bytes" to java.io.File(path).length(), "threads" to THREADS, "pinned" to pinned)
            return model?.let { CtcEngine(it, THREADS) }
        }
    }
}
