package app.waraqa.diag

/**
 * What Android writes of a native crash (its "tombstone", from Android 12 on), read for the signal,
 * the reason if the code gave one, and the frames of the thread that crashed. A protobuf whose
 * layout is Android's (system/core/debuggerd/proto/tombstone.proto): only those fields are read,
 * the rest (memory, files, the phone's log) is left where it is.
 */
internal object Tombstone {
    private const val TID = 6
    private const val SIGNAL = 10
    private const val ABORT = 14
    private const val THREADS = 16

    fun summary(bytes: ByteArray, frames: Int = 10): String? {
        var tid = -1L
        var signal: String? = null
        var abort: String? = null
        val threads = HashMap<Long, List<String>>()
        fields(bytes) { field, number, message ->
            when (field) {
                TID -> tid = number
                SIGNAL -> message?.let { signal = names(it, 2, 4).joinToString(" ") }
                ABORT -> message?.let { abort = String(it, Charsets.UTF_8).take(160) }
                THREADS -> message?.let { entry ->
                    var id = -1L
                    fields(entry) { f, n, m ->
                        if (f == 1) id = n
                        if (f == 2 && m != null) threads[id] = backtrace(m)
                    }
                }
            }
        }
        val stack = threads[tid].orEmpty().take(frames)
        return (listOfNotNull(signal, abort) + stack).joinToString(" < ").ifEmpty { null }
    }

    /** A thread's frames: the function, or where in the library when it has no name. */
    private fun backtrace(thread: ByteArray): List<String> {
        val out = ArrayList<String>()
        fields(thread) { field, _, message ->
            if (field == 4 && message != null) {
                var at = 0L
                var function = ""
                var file = ""
                fields(message) { f, n, m ->
                    when (f) {
                        1 -> at = n
                        4 -> function = m?.let { String(it, Charsets.UTF_8) }.orEmpty()
                        6 -> file = m?.let { String(it, Charsets.UTF_8) }.orEmpty()
                    }
                }
                out += file.substringAfterLast('/') + ":" + function.take(60).ifEmpty { "0x" + at.toString(16) }
            }
        }
        return out
    }

    private fun names(message: ByteArray, vararg of: Int): List<String> {
        val out = ArrayList<String>()
        fields(message) { f, _, m -> if (f in of && m != null) out += String(m, Charsets.UTF_8) }
        return out
    }

    /** Each field of a message: its number, and its value (a number) or its bytes. Stops at what it can't read. */
    private fun fields(bytes: ByteArray, each: (field: Int, number: Long, message: ByteArray?) -> Unit) {
        var at = 0
        fun varint(): Long {
            var value = 0L
            var shift = 0
            while (at < bytes.size && shift < 64) {
                val b = bytes[at++].toInt()
                value = value or ((b and 0x7f).toLong() shl shift)
                if (b and 0x80 == 0) return value
                shift += 7
            }
            at = bytes.size
            return value
        }
        while (at < bytes.size) {
            val key = varint()
            val field = (key ushr 3).toInt()
            when ((key and 7).toInt()) {
                0 -> each(field, varint(), null)
                1 -> at += 8
                2 -> {
                    val size = varint()
                    if (size < 0 || size > bytes.size - at) return
                    each(field, 0, bytes.copyOfRange(at, at + size.toInt()))
                    at += size.toInt()
                }
                5 -> at += 4
                else -> return
            }
        }
    }
}
