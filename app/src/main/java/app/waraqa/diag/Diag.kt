package app.waraqa.diag

import android.app.Application
import android.os.Build
import android.util.Log
import app.waraqa.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.UUID

/**
 * Diagnostics for the developer, who has no phone to test on (the owner asked for them): events as
 * JSON lines, posted every ten seconds to a ntfy.sh topic and read back through
 * .github/workflows/diag.yml. What the Recite mode hears and does, the model and native library,
 * playback and download errors, crashes, and how the run before ended ([LastRun]). Never audio,
 * location or progress. Sent only once the person agreed, asked at the first start (the owner, 22
 * Dec) and changed in Settings → Reciting aloud: until they answer, lines wait in memory.
 */
object Diag {
    const val URL = "https://ntfy.sh/hfd-diag-6641caac476110c0b784"
    private const val TAG = "Diag"
    /**
     * ntfy.sh keeps messages up to 4 KB (UTF-8 bytes) as text; a longer one becomes an attachment,
     * kept 3 h only.
     */
    private const val MAX_BYTES = 3_500
    private const val MAX_RECORDINGS = 6
    /**
     * ntfy.sh takes attachments up to 2 MB from us (413 above, measured by ntfyprobe.yml): a
     * recording goes in parts of a minute at most (1.92 MB), which diag.yml joins.
     */
    private const val PART_SAMPLES = 60 * 16_000

    /** This run of the app, to tell runs apart in the log. */
    val session: String = UUID.randomUUID().toString().take(6)
    private val lines = ArrayList<String>()
    @Volatile private var http: OkHttpClient? = null
    /** Whether they agreed; null: not answered yet. */
    @Volatile private var agreed: () -> Boolean? = { false }

    /** What a run that crashed hadn't sent, kept for the next one. */
    @Volatile private var unsent: File? = null

    fun start(app: Application, client: OkHttpClient, scope: CoroutineScope, agreed: () -> Boolean?) {
        http = client
        this.agreed = agreed
        // First of all: a crash in what follows is told too.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                error("crash", e, "thread" to thread.name, "cause" to e.cause?.toString())
                keep()
                // Not on the crashing thread (no network on the main thread): two seconds at most.
                Thread { flush(); if (synchronized(lines) { lines.isEmpty() }) unsent?.delete() }.apply { start(); join(2_000) }
            }
            previous?.uncaughtException(thread, e)
        }
        unsent = File(app.noBackupFilesDir, "diag-unsent.txt")
        log(
            "app.start",
            "version" to BuildConfig.VERSION_NAME, "code" to BuildConfig.VERSION_CODE,
            "device" to "${Build.MANUFACTURER} ${Build.MODEL}", "android" to Build.VERSION.SDK_INT,
            "abi" to Build.SUPPORTED_ABIS.joinToString(","), "cores" to Runtime.getRuntime().availableProcessors(),
        )
        scope.launch(Dispatchers.IO) {
            runCatching { recover() }
            runCatching { LastRun.report(app) }
            logChip()
            // At once, then every ten seconds (ntfy.sh allows a request every few seconds): an app
            // that closes as soon as it opens left nothing behind.
            while (isActive) {
                flush()
                delay(10_000)
            }
        }
    }

    /** Writes what isn't sent yet on the phone, for the next run to send. */
    private fun keep() {
        val file = unsent ?: return
        val waiting = synchronized(lines) { lines.takeLast(100) }
        if (waiting.isNotEmpty()) file.writeText(waiting.joinToString("\n"))
    }

    /** What the run before kept and couldn't send, ahead of this one's. */
    private fun recover() {
        val file = unsent?.takeIf { it.isFile } ?: return
        val ok = agreed() ?: return  // not answered yet: it waits on the phone
        val kept = file.readLines().filter { it.isNotBlank() }
        file.delete()
        if (ok) synchronized(lines) { lines.addAll(0, kept) }
    }

    /**
     * What the phone's chip offers Recite's recogniser, once a run: the SoC, each core's top speed
     * (the big ones to run on), and whether the GPU (OpenCL) and the NPU (Hexagon, through FastRPC)
     * libraries are there for an app to load (/vendor/etc/public.libraries.txt).
     */
    private fun logChip() {
        val soc = if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else null
        val khz = (0 until Runtime.getRuntime().availableProcessors()).map { cpu ->
            runCatching { File("/sys/devices/system/cpu/cpu$cpu/cpufreq/cpuinfo_max_freq").readText().trim() }.getOrDefault("?")
        }
        val public = runCatching { File("/vendor/etc/public.libraries.txt").readLines() }.getOrDefault(emptyList())
            .map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
        log(
            "chip", "soc" to soc, "maxKHz" to khz.joinToString(","),
            "openclFile" to File("/vendor/lib64/libOpenCL.so").exists(),
            "public" to public.joinToString(" "),
        )
    }

    fun log(event: String, vararg fields: Pair<String, Any?>) {
        Log.d(TAG, event + " " + fields.joinToString(" ") { "${it.first}=${it.second}" })
        if (agreed() == false) return
        val line = buildJsonObject {
            put("t", System.currentTimeMillis())
            put("s", session)
            put("e", event)
            for ((k, v) in fields) when (v) {
                null -> put(k, JsonNull)
                is Number -> put(k, v)
                is Boolean -> put(k, v)
                else -> put(k, v.toString().take(600))
            }
        }.toString()
        synchronized(lines) {
            lines += line
            if (lines.size > 400) {
                lines.removeAt(0)
                dropped++
            }
        }
    }

    /** Lines lost since the last one sent: offline, or refused (ntfy's quota: 429). Said in the log once it goes through again. */
    private var dropped = 0

    fun error(event: String, e: Throwable, vararg fields: Pair<String, Any?>) = log(
        event, *fields,
        "error" to e.toString(),
        "at" to e.stackTrace.take(8).joinToString(" < ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" },
    )

    /** Recordings sent this run (Settings → Reciting aloud → Send recordings, off by default). */
    private var attached = 0

    /**
     * Sends a recording (16 kHz mono) as WAV attachments, when the owner switched recordings on
     * to debug Recite: `<session>-<name>.wav`, or past a minute `<name>.part<i>of<n>.wav`; at
     * most [MAX_RECORDINGS] a run. Blocking; call off the main thread.
     */
    fun attach(name: String, pcm: FloatArray, allowed: Boolean) {
        val client = http ?: return
        if (!allowed || agreed() != true || attached >= MAX_RECORDINGS) return
        attached++
        val parts = (pcm.size + PART_SAMPLES - 1) / PART_SAMPLES
        for (i in 0 until parts) {
            val wav = wav(pcm.copyOfRange(i * PART_SAMPLES, minOf(pcm.size, (i + 1) * PART_SAMPLES)))
            val file = if (parts == 1) "$session-$name.wav" else "$session-$name.part${i + 1}of$parts.wav"
            var code = 0
            for (attempt in 1..2) {
                code = runCatching {
                    client.newCall(
                        Request.Builder().url(URL).put(wav.toRequestBody())
                            .header("Filename", file)
                            .header("X-Message", "rec $session $name")
                            .build(),
                    ).execute().use { it.code }
                }.getOrDefault(-1)
                // Too many requests: once more, a little later.
                if (code != 429 || attempt == 2) break
                Thread.sleep(10_000)
            }
            log("diag.recording", "name" to name, "part" to "${i + 1}/$parts", "bytes" to wav.size, "sent" to (code in 200..299), "code" to code)
        }
    }

    private fun wav(pcm: FloatArray): ByteArray {
        val data = pcm.size * 2
        val b = java.nio.ByteBuffer.allocate(44 + data).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + data).put("WAVEfmt ".toByteArray())
        b.putInt(16).putShort(1).putShort(1).putInt(16_000).putInt(32_000).putShort(2).putShort(16)
        b.put("data".toByteArray()).putInt(data)
        for (x in pcm) b.putShort((x.coerceIn(-1f, 1f) * 32767).toInt().toShort())
        return b.array()
    }

    /** Posts what's waiting (blocking; call off the main thread). */
    fun flush() {
        val client = http ?: return
        when (agreed()) {
            true -> Unit
            false -> return synchronized(lines) { lines.clear(); dropped = 0 }
            null -> return
        }
        val lost = synchronized(lines) { dropped.also { dropped = 0 } }
        if (lost > 0) log("diag.dropped", "lines" to lost)
        val batch = synchronized(lines) { lines.toList().also { lines.clear() } }
        if (batch.isEmpty()) return
        var chunk = StringBuilder()
        val chunks = mutableListOf<String>()
        // In UTF-8 bytes: Arabic takes two a letter (a 3,500-character message of readings was
        // over 4 KB, and became an attachment).
        var bytes = 0
        for (line in batch) {
            val size = line.toByteArray(Charsets.UTF_8).size + 1
            if (chunk.isNotEmpty() && bytes + size > MAX_BYTES) {
                chunks += chunk.toString()
                chunk = StringBuilder()
                bytes = 0
            }
            chunk.append(line).append('\n')
            bytes += size
        }
        if (chunk.isNotEmpty()) chunks += chunk.toString()
        for ((i, body) in chunks.withIndex()) {
            val ok = runCatching {
                client.newCall(Request.Builder().url(URL).post(body.toRequestBody()).build()).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            if (!ok) {
                // Offline: keep them for the next try (the newest first to go if it lasts).
                val rest = chunks.drop(i).flatMap { it.trimEnd().split('\n') }
                synchronized(lines) {
                    lines.addAll(0, rest)
                    while (lines.size > 400) {
                        lines.removeAt(0)
                        dropped++
                    }
                }
                return
            }
        }
    }
}
