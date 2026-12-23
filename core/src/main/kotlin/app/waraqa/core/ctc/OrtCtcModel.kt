package app.waraqa.core.ctc

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * The CTC model run by ONNX Runtime (the same Java API on the phone and on a JVM: the app brings
 * `onnxruntime-android`, the bench `onnxruntime`). Inputs "features" [1, 80, frames] and "lengths"
 * [1]; outputs the log-probabilities [1, out frames, symbols] and how many frames count.
 */
class OrtCtcModel(path: String, threads: Int, spin: Boolean = false) : CtcRecognizer.CtcModel, AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession = OrtSession.SessionOptions().use { options ->
        options.setIntraOpNumThreads(threads)
        // Idle threads sleep between readings instead of spinning (a phone's battery). With [spin],
        // a worker with nothing to do looks for work a millisecond longer before it sleeps, so the
        // next piece of the same reading finds it awake, and stops when the reading returns (the
        // next one is a third of a second away). ONNX Runtime's own spinning has no set time (a
        // million iterations, whatever the core): not used. On an ARM server core (tools/ctc/
        // tune.py, 23 Dec, the app's model and this ONNX Runtime, readings 0.25 s apart; ms for 2,
        // 8 and 20 s of sound): 2 threads asleep 45, 137, 352; spinning 41, 132, 342; 4 threads
        // asleep 35, 90, 229; spinning 28, 79, 195. What is read is the same symbol for symbol.
        options.addConfigEntry("session.intra_op.allow_spinning", if (spin) "1" else "0")
        if (spin) {
            options.addConfigEntry("session.intra_op.spin_duration_us", "1000")
            options.addConfigEntry("session.force_spinning_stop", "1")
        }
        env.createSession(path, options)
    }

    override fun run(features: Mel.Features): CtcOutput {
        val shape = longArrayOf(1, Mel.MELS.toLong(), features.frames.toLong())
        OnnxTensor.createTensor(env, FloatBuffer.wrap(features.data), shape).use { sound ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(features.length.toLong())), longArrayOf(1)).use { length ->
                session.run(mapOf("features" to sound, "lengths" to length)).use { result ->
                    val probabilities = result.get(0) as OnnxTensor
                    val symbols = probabilities.info.shape[2].toInt()
                    val frames = (result.get(1) as OnnxTensor).longBuffer.get(0).toInt()
                    val values = FloatArray(frames * symbols)
                    probabilities.floatBuffer.get(values)
                    return CtcOutput(values, frames, symbols)
                }
            }
        }
    }

    override fun close() {
        session.close()
    }
}
