package app.waraqa.core.recite

import app.waraqa.core.Assets
import app.waraqa.core.quran.AyahRef
import org.junit.Assume
import org.junit.Test
import java.io.BufferedOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.random.Random

/**
 * The Recite pipeline on real recitations, as the phone runs it. Each case (tools/recite/prepare.py:
 * EveryAyah recordings of a passage, brought down to the level and noise of the owner's phone
 * microphone) is fed to [Segmenter] frame by frame on a simulated clock; each utterance goes
 * through [Level] to the app's decoding (tools/recite/decoder.c: the JNI's parameters, the same
 * model) and takes the phone's recognition time ([readingTime]: the owner's phone with the
 * encoder on its NPU); the text is followed by [Follower]. A word heard right once stays right, as on the phone's screen. As in the app, the recogniser is steered toward
 * what the reciter is expected to say ([Follower.expected], app/src/main/cpp/bias.h). Reports how
 * many words end right and how long after being said each word shows. Runs only in
 * .github/workflows/recite.yml (WARAQA_BENCH set; WARAQA_BENCH_ONLY, a regular expression, picks cases).
 */
class ReciteBench {
    @Test
    fun bench() {
        val dir = System.getenv("WARAQA_BENCH")
        Assume.assumeTrue("WARAQA_BENCH not set", dir != null)
        val only = System.getenv("WARAQA_BENCH_ONLY")?.takeIf { it.isNotBlank() }?.let(::Regex)
        // One shard of the cases ("k/n": every n-th from the k-th), so that several jobs share them.
        val shard = System.getenv("WARAQA_BENCH_SHARD")?.takeIf { it.isNotBlank() }?.split('/')?.map(String::toInt)
        val cases = File(dir, "cases.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map(Case::parse)
            .filter { only == null || only.containsMatchIn(it.id) }
            .filterIndexed { i, _ -> shard == null || i % shard[1] == shard[0] }
        val report = StringBuilder()
        val totals = Totals()
        // These cases also run decoded freely (the app before 2 Oct), to compare: degraded audio,
        // the owner's sessions, going back / skipping, and clean al-Fātiḥa (steering mustn't hurt a
        // clear voice). (Measured and not kept: priming the recogniser with the text before, 30 Sept,
        // 80 % of these words right → 38 %; equalising each utterance to a speaking voice, 1 Oct.)
        val freeTotals = Totals()
        val steeredTotals = Totals()
        val owners = ArrayList<String>()
        Decoder.open().use { decoder ->
            for (c in cases) {
                val pcm = Wav.read(File(dir, c.wav))
                val r = Simulation(c, pcm, decoder).run()
                if (!c.owner) totals += r
                report.append(r.line()).append('\n')
                if (r.detail.isNotEmpty()) report.append(r.detail)
                println(r.line())
                // As it goes: a job stopped by its time limit still says what it did.
                File(dir, "report.txt").writeText(report.toString())
                // WARAQA_BENCH_FREE=0: not (a quick local run).
                if (System.getenv("WARAQA_BENCH_FREE") != "0" && (c.owner || COMPARED.any { it in c.id } || c.id.startsWith("fatiha-") && c.id.endsWith("-flow"))) {
                    val p = Simulation(c, pcm, decoder, steer = false).run()
                    if (!c.owner) { steeredTotals += r; freeTotals += p }
                    val line = "free   " + p.line()
                    report.append(line).append('\n')
                    if (p.detail.isNotEmpty()) report.append(p.detail)
                    println(line)
                    if (c.owner) { owners += r.line(); owners += line }
                }
            }
        }
        report.append('\n').append(totals.line()).append('\n').append(totals.places()).append('\n').append(totals.marker()).append('\n')
        report.append("SUBSET steered: ").append(steeredTotals.line()).append('\n')
        report.append("SUBSET free:    ").append(freeTotals.line()).append('\n')
        for (line in owners) report.append(line).append('\n')
        File(dir, "report.txt").writeText(report.toString())
        // The counts and lags, for tools/recite/summary.py to add up the shards.
        File(dir, "totals.tsv").writeText(totals.dump("all") + steeredTotals.dump("steered") + freeTotals.dump("free"))
        println(totals.line())
    }

    companion object {
        private val COMPARED = listOf("muffled", "pocket", "noisy", "sco", "-skip", "-again")
    }
}

/**
 * A recording of [refs] (the passage), with where each āya recited lies in it (the first time,
 * when the reciter went back and said it again).
 */
class Case(
    val id: String, val refs: List<AyahRef>, val wav: String, val spans: Map<AyahRef, Pair<Double, Double>>,
    /** The owner's sessions: the words recited in them, per āya (from listening to them, tools/recite/owner.tsv), if known. */
    val recited: Map<AyahRef, IntRange>? = null,
    /** Where the app stood when the session began, āya and word (what is before was recited already). */
    val from: Pair<AyahRef, Int>? = null,
    /** When each word of an āya starts in the recording (the reciter's word timings, prepare.py), if known. */
    val wordStarts: Map<AyahRef, List<Double>> = emptyMap(),
    /** Words recited wrongly on purpose (another word's audio in their place, prepare.py): āya and word. */
    val mistakes: Set<Pair<AyahRef, Int>> = emptySet(),
    /** Āyāt said again after the reciter went on past them, and when (each time after the first). */
    val again: List<Pair<AyahRef, Pair<Double, Double>>> = emptyList(),
) {
    /** One of the owner's own sessions: when each word was said isn't known (tools/recite/owner.py). */
    val owner: Boolean get() = spans.isEmpty()

    companion object {
        /** `id  2:1-5  file.wav  2:1@0.52-2.10~0.52;0.98,2:2@2.40-8.01,…  [3:1,3:3#1-8 (owner: words recited)]` */
        fun parse(line: String): Case {
            val p = line.split('\t')
            val (s, range) = p[1].split(':')
            val (a0, a1) = if ('-' in range) range.split('-').map(String::toInt) else listOf(range.toInt(), range.toInt())
            val refs = (a0..a1).map { AyahRef(s.toInt(), it) }
            val spans = LinkedHashMap<AyahRef, Pair<Double, Double>>()
            val wordStarts = HashMap<AyahRef, List<Double>>()
            val again = ArrayList<Pair<AyahRef, Pair<Double, Double>>>()
            for (item in p.getOrElse(3) { "" }.split(',').filter { it.isNotBlank() }) {
                val (ref, times) = item.split('@')
                val (rs, ra) = ref.split(':').map(String::toInt)
                val (t0, t1) = times.substringBefore('~').split('-').map(String::toDouble)
                if (spans.putIfAbsent(AyahRef(rs, ra), t0 to t1) == null) {
                    if ('~' in times) wordStarts[AyahRef(rs, ra)] = times.substringAfter('~').split(';').map(String::toDouble)
                } else {
                    again += AyahRef(rs, ra) to (t0 to t1)
                }
            }
            val recited = p.getOrNull(4)?.takeIf { it.isNotBlank() }?.split(',')?.associate { item ->
                val (ref, words) = if ('#' in item) item.split('#').let { it[0] to it[1] } else item to null
                val (rs, ra) = ref.split(':').map(String::toInt)
                val range = words?.split('-')?.map(String::toInt)?.let { (w0, w1) -> (w0 - 1)..(w1 - 1) } ?: 0..Int.MAX_VALUE
                AyahRef(rs, ra) to range
            }
            val from = p.getOrNull(5)?.takeIf { it.isNotBlank() }?.let { item ->
                val (ref, word) = if ('#' in item) item.split('#').let { it[0] to it[1].toInt() - 1 } else item to 0
                val (s, a) = ref.split(':').map(String::toInt)
                AyahRef(s, a) to word
            }
            val mistakes = p.getOrNull(6)?.split(',')?.filter { it.isNotBlank() }?.map { item ->
                val (ref, word) = item.split('#')
                val (s, a) = ref.split(':').map(String::toInt)
                AyahRef(s, a) to word.toInt() - 1
            }?.toSet().orEmpty()
            return Case(p[0], refs, p[2], spans, recited, from, wordStarts, mistakes, again)
        }
    }
}

class Result(
    val id: String,
    /** Words recited (their āya is in the audio), and how they ended. */
    val said: Int, val ok: Int, val wrong: Int, val missed: Int, val pending: Int,
    /** Words of āyāt left out of the audio, and how many of them ended MISSED. */
    val skipped: Int, val skippedMissed: Int,
    /** Words after the last āya recited, and how many of them were marked all the same. */
    val unreached: Int, val unreachedMarked: Int,
    /** Seconds from the end of each word said to its first showing. */
    val lags: List<Double>,
    val flips: Int, val partials: Int, val finals: Int,
    val detail: String,
    /** Time the decoder took per call here (the phone's is about 1.25 s + 0.04 s per second of audio, greedy). */
    val msPerCall: Long = 0,
    /** Whole utterances after which the app pointed out a muffled microphone ([MuffledWarning]). */
    val warned: Int = 0,
    /** Each lag's word: its āya's first (0), a middle one (1) or the last (2); and whether its end is timed (else guessed). */
    val places: List<Int> = emptyList(),
    val timed: Int = 0,
    /** Whole utterances whose mistakes were read again (Follower.Check), and the words that came out right. */
    val checks: Int = 0, val rescued: Int = 0,
    /** Words recited wrongly on purpose, and how many of them ended a mistake (caught). */
    val swapped: Int = 0, val caught: Int = 0,
    /**
     * Words that ended right after being marked wrong or missed on the way (red, then white): in
     * the tracker, and as the app shows them (a partial reading's mistakes wait for the utterance's end).
     */
    val redRight: Int = 0, val redRightShown: Int = 0,
    /**
     * The marker on each timed word said: when it left the word, from the word's end, as the app
     * shows it (on the word being said while the voice goes on) and as 1.15.4 did (on the next
     * word to say); when it reached the word, from its start; and the word's place (as [places]).
     */
    val marks: List<Mark> = emptyList(),
    /** Readings while an āya was said again, and those that had the marker in it (or just after it). */
    val againIn: Int = 0, val againAll: Int = 0,
    /** Whole utterances that would hold up a reciter reciting freely, and those that moved nothing. */
    val holds: Int = 0, val strays: Int = 0,
    /**
     * In a recording that says the text once through: the times the recitation was behind the
     * reciter when an utterance began (they would have had to say words again), and the words
     * it had not followed then.
     */
    val stalls: Int = 0, val lost: Int = 0, val asWritten: Boolean = false,
    /**
     * Times the text stopped at a word while the reciter went on (a reading of an utterance still
     * being said, stopped at a word its check ruled out), and the seconds until it moved again or
     * the utterance was whole: what the reciter sees as the text lagging.
     */
    val darks: Int = 0, val darkSeconds: Double = 0.0,
    /** With an āya skipped by the reciter: whether the recitation is still in it at the end, waiting (null: none skipped). */
    val waited: Boolean? = null,
) {
    /** The reciter says the text as it is (no word swapped, no āya skipped): being held up is the app's doing. */
    val clean: Boolean get() = swapped == 0 && waited == null && !id.startsWith("owner-")

    private val warning get() = (if (warned > 0) "  MUFFLED WARNING $warned/$finals" else "") +
        (if (redRight > 0) "  red then right $redRight (shown $redRightShown)" else "") +
        (if (checks > 0) "  checks $checks (+$rescued)" else "") +
        (if (swapped > 0) "  SWAPPED WORDS CAUGHT $caught/$swapped" else "") +
        (if (againAll > 0) "  SAID AGAIN: marker in it $againIn/$againAll" else "") +
        (if (holds > 0) "  HELD UP $holds" else "") + (if (strays > 0) "  followed nothing $strays" else "") +
        (if (stalls > 0) "  STALLS $stalls ($lost words to say again)" else "") +
        (if (darks > 0) String.format(Locale.US, "  STOPPED WHILE SPEAKING %d (%.1f s)", darks, darkSeconds) else "") +
        (waited?.let { if (it) "  WAITS AT THE SKIPPED AYA" else "  WENT ON PAST THE SKIPPED AYA" } ?: "")

    fun line(): String {
        if (id.startsWith("owner-")) {
            return String.format(
                Locale.US, "%-34s OWNER'S SESSION: ok %d/%d words recited (wrong %d, missed %d, pending %d)  before them %d missed/%d  after them marked %d/%d  flips %d  calls %d+%d  %d ms/call%s",
                id, ok, said, wrong, missed, pending, skippedMissed, skipped, unreachedMarked, unreached, flips, partials, finals, msPerCall, warning,
            )
        }
        val l = lags.sorted()
        fun q(f: Double) = if (l.isEmpty()) Double.NaN else l[((l.size - 1) * f).toInt()]
        val skip = (if (skipped > 0) "  skipped $skippedMissed/$skipped missed" else "") +
            (if (unreachedMarked > 0) "  UNREACHED MARKED $unreachedMarked/$unreached" else "")
        return String.format(
            Locale.US, "%-34s ok %3d/%-3d wrong %2d missed %2d pending %2d  lag p50 %4.1f p90 %4.1f s  flips %2d  calls %d+%d  %d ms/call%s%s",
            id, ok, said, wrong, missed, pending, q(0.5), q(0.9), flips, partials, finals, msPerCall, skip, warning,
        )
    }
}

class Mark(val place: Int, val left: Double, val leftNext: Double, val reached: Double)

class Totals {
    private var said = 0
    private var ok = 0
    private var wrong = 0
    private var missed = 0
    private var pending = 0
    private val lags = ArrayList<Double>()
    private val places = ArrayList<Int>()
    private var timed = 0
    private var cases = 0
    private var swapped = 0
    private var caught = 0
    private var checks = 0
    private var rescued = 0
    private var redRight = 0
    private var redRightShown = 0
    private val marks = ArrayList<Mark>()
    private var againIn = 0
    private var againAll = 0
    private var finals = 0
    private var holds = 0
    private var strays = 0
    private var cleanFinals = 0
    private var cleanHolds = 0
    private var cleanStrays = 0
    private var skips = 0
    private var skipsWaited = 0
    private var stalls = 0
    private var lost = 0
    private var writtenCases = 0
    private var writtenStalled = 0
    private var writtenSaid = 0

    /** Its counts ("<name> counts said ok …") and lags ("<name> lags place:lag …"), a line each. */
    fun dump(name: String): String =
        "$name counts said=$said ok=$ok wrong=$wrong missed=$missed pending=$pending cases=$cases timed=$timed " +
            "swapped=$swapped caught=$caught checks=$checks rescued=$rescued redRight=$redRight redRightShown=$redRightShown " +
            "againIn=$againIn againAll=$againAll finals=$finals holds=$holds strays=$strays cleanFinals=$cleanFinals cleanHolds=$cleanHolds cleanStrays=$cleanStrays " +
            "skips=$skips skipsWaited=$skipsWaited stalls=$stalls lost=$lost writtenCases=$writtenCases writtenStalled=$writtenStalled writtenSaid=$writtenSaid\n" +
            "$name lags " + lags.indices.joinToString(" ") { String.format(Locale.US, "%d:%.2f", places.getOrElse(it) { 1 }, lags[it]) } + "\n" +
            "$name marks " + marks.joinToString(" ") { String.format(Locale.US, "%d:%.2f:%.2f:%.2f", it.place, it.left, it.leftNext, it.reached) } + "\n"

    operator fun plusAssign(r: Result) {
        said += r.said; ok += r.ok; wrong += r.wrong; missed += r.missed; pending += r.pending
        lags += r.lags
        places += r.places
        timed += r.timed
        swapped += r.swapped; caught += r.caught
        checks += r.checks; rescued += r.rescued
        redRight += r.redRight; redRightShown += r.redRightShown
        marks += r.marks
        againIn += r.againIn; againAll += r.againAll
        finals += r.finals; holds += r.holds; strays += r.strays
        if (r.clean) { cleanFinals += r.finals; cleanHolds += r.holds; cleanStrays += r.strays }
        if (r.waited != null) { skips++; if (r.waited) skipsWaited++ }
        stalls += r.stalls; lost += r.lost
        if (r.asWritten) { writtenCases++; writtenSaid += r.said; if (r.stalls > 0) writtenStalled++ }
        cases++
    }

    /** Where the lag lies: by the word's place in its āya (an utterance usually is one). */
    fun places(): String {
        fun of(place: Int): String {
            val l = lags.indices.filter { places.getOrNull(it) == place }.map { lags[it] }.sorted()
            if (l.isEmpty()) return "none"
            fun q(f: Double) = l[((l.size - 1) * f).toInt()]
            return String.format(Locale.US, "p50 %.1f p90 %.1f s, %d of %d over 1 s", q(0.5), q(0.9), l.count { it > 1.0 }, l.size)
        }
        return "LAG BY PLACE ($timed of ${lags.size} words timed): āya's first word ${of(0)}; middle ${of(1)}; last ${of(2)}"
    }

    /** When the marker leaves a word (from its end) and reaches it (from its start), by place. */
    fun marker(): String {
        fun of(place: Int): String {
            val m = marks.filter { it.place == place }
            if (m.isEmpty()) return "none"
            fun q(l: List<Double>, f: Double) = l.sorted().let { it[((it.size - 1) * f).toInt()] }
            val left = m.map { it.left }
            val next = m.map { it.leftNext }
            val reached = m.map { it.reached }
            return String.format(
                Locale.US, "leaves p10 %.1f p50 %.1f s (1.15.4: p10 %.1f p50 %.1f s), reaches p50 %.1f p90 %.1f s (%d)",
                q(left, 0.1), q(left, 0.5), q(next, 0.1), q(next, 0.5), q(reached, 0.5), q(reached, 0.9), m.size,
            )
        }
        return "MARKER: āya's first word ${of(0)}; middle ${of(1)}; last ${of(2)}"
    }

    fun line(): String {
        val l = lags.sorted()
        fun q(f: Double) = if (l.isEmpty()) Double.NaN else l[((l.size - 1) * f).toInt()]
        return String.format(
            Locale.US, "ALL %d cases: ok %d/%d (%.1f %%), wrong %d, missed %d, pending %d; lag p50 %.1f s, p90 %.1f s; mistakes caught %d/%d; checks %d (+%d); red then right %d (shown %d); said again: marker in it %d/%d; " +
                "of %d utterances: held up %d, followed nothing %d (said as the text is: %d and %d of %d); skipped aya waited at %d/%d; " +
                "said once through as written (%d recitations, %d words): %d stalls in %d of them, %d words to say again",
            cases, ok, said, 100.0 * ok / maxOf(1, said), wrong, missed, pending, q(0.5), q(0.9), caught, swapped, checks, rescued, redRight, redRightShown, againIn, againAll,
            finals, holds, strays, cleanHolds, cleanStrays, cleanFinals, skipsWaited, skips,
            writtenCases, writtenSaid, stalls, writtenStalled, lost,
        )
    }
}

private class Simulation(val case: Case, val pcm: FloatArray, val decoder: Decoder, val steer: Boolean = true) {
    private val targets = case.refs.map { ReciteTarget(it, Arabic.words(Assets.quran.text(it).orEmpty())) }
    private val follower = Follower(targets, holdsEdges = HOLD_EDGE, keepsGoingBack = KEEP_BACK, steersPrevious = STEER_PREVIOUS, ayaStartTies = AYA_START_TIES, finalRules = FINAL_RULES, skip = SKIP)
    private val tracker = follower.tracker.also { it.strict = STRICT; follower.waits = STRICT }
    private val n = tracker.size
    private val shownAt = DoubleArray(n) { Double.NaN }
    /** Words right once a whole utterance was read: they stay so (ReciteSession.wasRight). */
    private val everOk = BooleanArray(n)
    /** Words a whole utterance's reading decided (ReciteSession.decided), and those ever shown red. */
    private val decided = BooleanArray(n)
    private val red = BooleanArray(n)
    private val redShown = BooleanArray(n)
    private var last = Array(n) { WordStatus.PENDING }
    /** When the marker first went past each word, as the app shows it and on the next word to say (1.15.4), and first reached it. */
    private val markerLeft = DoubleArray(n) { Double.NaN }
    private val nextLeft = DoubleArray(n) { Double.NaN }
    private val markerReached = DoubleArray(n) { Double.NaN }
    private var againIn = 0
    private var againAll = 0
    private var flips = 0
    private var partials = 0
    private var finals = 0
    private val muffledWarning = MuffledWarning()
    private var warned = 0
    private val stall = Stall(STALL_AFTER)
    private var segmenter: Segmenter? = null
    private var splits = 0
    private val queue = ArrayDeque<Utterance>()
    private var inFlight: Triple<Utterance, String, Double>? = null
    private val resumed = HashSet<Int>()
    /** How sure the recogniser was of the reading in flight (the CTC one says). */
    private var inFlightSure: Float? = null
    /** A whole utterance's mistakes being read again (Follower.Check), and when that reading ends. */
    private var checking: Triple<Follower.Check, String, Double>? = null
    /** What an utterance ended on, for the next one (Carry); the whole utterance last read, as the recogniser heard it. */
    private val carry = Carry()
    private var whole: FloatArray? = null
    private var wholeRaw: FloatArray? = null
    /** When the whole utterance last read ended, and when the sound kept of it begins, in the recording. */
    private var wholeEnd = 0.0
    private var keptAt = 0.0
    private var carried = 0
    /** The sound of the reading in flight (a word not right is checked on it at once). */
    private var flightSound: FloatArray? = null
    private var darks = 0
    private var darkSeconds = 0.0
    private var darkSince: Double? = null
    private var checks = 0
    private var rescued = 0
    /**
     * Whole utterances that would hold up a reciter reciting freely (a word left wrong or missed
     * after the check at the free tolerance: the recitation waits there, ReciteLevel.FREE), and
     * those that said something and moved nothing (the recitation waits where it is).
     */
    private var holds = 0
    private var strays = 0
    private var decodeNanos = 0L
    private val readings = StringBuilder()

    fun run(): Result {
        // Where the app stood when the owner's session began: the āyāt before it done.
        case.from?.let { (from, word) ->
            val at = targets.indexOfFirst { it.ref == from }
            if (at >= 0 && (at > 0 || word > 0)) {
                val position = tracker.startOf(at) + word
                tracker.reset(Tracker.Mark(position, Array(n) { if (it < position) WordStatus.OK else WordStatus.PENDING }))
                last = tracker.status.copyOf()
            }
        }
        val seg = Segmenter(
            System.getenv("WARAQA_PARTIAL_FRAMES")?.toIntOrNull() ?: Segmenter.PARTIAL_FRAMES,
            System.getenv("WARAQA_PAUSE_FRAMES")?.toIntOrNull() ?: Segmenter.PAUSE_FRAMES,
        )
        segmenter = seg
        val frame = Segmenter.FRAME
        var t = 0.0
        var i = 0
        while (i + frame <= pcm.size) {
            t = (i + frame) / RATE
            now = t
            seg.feed(pcm.copyOfRange(i, i + frame)).forEach(::offer)
            step(t)
            i += frame
        }
        // The reciter stops, and presses stop a second later.
        val rnd = Random(1)
        repeat(50) {
            t += frame / RATE
            now = t
            seg.feed(FloatArray(frame) { (rnd.nextFloat() - 0.5f) * 0.0005f }).forEach(::offer)
            step(t)
        }
        seg.end()?.let(::offer)
        while (inFlight != null || checking != null || queue.isNotEmpty()) {
            t = maxOf(t, checking?.third ?: inFlight?.third ?: t)
            step(t)
        }
        return result()
    }

    /** A newer reading of the utterance waiting replaces it (the app's queue does the same). */
    /** The stream's time, and when each utterance began in it. */
    private var now = 0.0
    private val began = HashMap<Int, Double>()

    /**
     * When each word is begun (NaN: its āya isn't in the recording), and whether the recording
     * says the text once through as it is: only then can the bench stand in for a reciter who,
     * held up, takes the text up again. A recording doesn't: so at each utterance's beginning the
     * recitation is put at the word then being begun, and what it had not followed before it is
     * lost (pending), a stall.
     */
    private val beginsAt = DoubleArray(n) { Double.NaN }.also { b ->
        var flat = 0
        for (t in targets) {
            val span = case.spans[t.ref]
            if (span != null) {
                val starts = case.wordStarts[t.ref]?.takeIf { it.size == t.words.size }
                val weights = t.words.map { Arabic.skeleton(it).length + 1.0 }
                val total = weights.sum()
                var acc = 0.0
                for (w in t.words.indices) {
                    b[flat + w] = starts?.get(w) ?: (span.first + (span.second - span.first) * acc / total)
                    acc += weights[w]
                }
            }
            flat += t.words.size
        }
    }
    private val asWritten = !case.owner && case.mistakes.isEmpty() && case.again.isEmpty() &&
        targets.indices.none { a -> targets[a].ref !in case.spans && (a + 1..targets.lastIndex).any { targets[it].ref in case.spans } }
    private var stalls = 0
    private var lost = 0

    private fun resume(u: Utterance) {
        if (!STRICT || !asWritten) return
        val t0 = began[u.id] ?: return
        // The word the utterance begins with. With what the utterance before ended on in front of
        // it (Carry): the word that sound begins in.
        val joined = CARRY && carry.seconds > 0f
        val at = (
            if (joined) (0 until n).lastOrNull { !beginsAt[it].isNaN() && beginsAt[it] <= keptAt + RESUME_SLACK }
            else (0 until n).firstOrNull { !beginsAt[it].isNaN() && beginsAt[it] >= t0 - RESUME_SLACK }
            ) ?: return
        if (tracker.position < at) {
            stalls++
            lost += at - tracker.position
            readings.append(String.format(Locale.US, "      %6.1f s  #%d STALL: at word %d, the reciter at %d\n", t0, u.id, tracker.position, at))
            tracker.startAt(at)
        }
    }

    /** The utterance's sound for the recogniser: after what the one before ended on, if it was cut inside a word. */
    private fun sound(u: Utterance): FloatArray {
        val raw = if (CARRY) carry.join(u.id, u.pcm, tracker.position) else u.pcm
        val pcm = Clarity.prepare(raw)
        if (u.final) {
            whole = pcm
            wholeRaw = raw
            wholeEnd = (began[u.id] ?: 0.0) + u.seconds
        }
        return pcm
    }

    /** As the app, once a whole utterance is settled: what it ended on after its last word read right is kept for the next. */
    private fun carryOn(id: Int, at: Double) {
        if (!CARRY) return
        val pcm = whole
        val raw = wholeRaw
        val edge = follower.edge(id)
        if (pcm == null || raw == null || edge == null) return carry.clear()
        val written = decoder.transcribe(pcm, expected = app.waraqa.core.ctc.CtcRecognizer.WRITTEN)
        val times = app.waraqa.core.ctc.CtcRecognizer.times(written) ?: return carry.clear()
        carry.keep(raw, written.substringBefore('\t'), times.second, times.first, edge, tracker.position)
        if (carry.seconds > 0f) {
            carried++
            keptAt = wholeEnd - carry.seconds
            readings.append(String.format(Locale.US, "      %6.1f s  #%d kept %.2f s for the next, at word %d\n", at, id, carry.seconds, tracker.position))
        }
    }

    private fun offer(u: Utterance) {
        began.putIfAbsent(u.id, now - u.seconds)
        if (queue.lastOrNull()?.let { !it.final && it.id == u.id } == true) queue.removeLast()
        queue.addLast(u)
    }

    private fun step(t: Double) {
        checking?.let { (c, text, at) ->
            if (t < at) return
            val costs = Follower.Check.costs(text)
            val right = costs?.let { follower.checked(c, it, CHECK_TOLERANCE) } ?: 0
            // (Held to the text to its end, and each mistake within the free tolerance: not held up.)
            val held = costs == null || costs.size != c.opening + c.to - c.from || costs.any { it >= Follower.CHECK_FAILED }
            val bad = if (held) c.words else c.words.filter { costs!![c.opening + it - c.from] > Follower.CHECK_TOLERANCE }
            // (Not the words the utterance ends on with none right after them: only not said yet, Follower.atEdge.)
            if (!STRICT && bad.isNotEmpty() && (bad.first() until c.to).any { tracker.status[it] == WordStatus.OK }) holds++
            if (follower.settle(c.id) != null && !follower.atEdge) holds++
            carryOn(c.id, at)
            checks++
            rescued += right
            // (Each mistake checked: n(early) or u(nheard), and its cost in nats.)
            val each = if (costs == null || held) "" else c.words.joinToString(" ") { w ->
                String.format(Locale.US, "%s%.1f", if (w in c.unheard) "u" else "n", costs[c.opening + w - c.from] / app.waraqa.core.ctc.CtcRecognizer.COST_SCALE)
            }
            readings.append(String.format(Locale.US, "      %6.1f s  #%d check   %d of %d right [%s]: %s\n", at, c.id, right, c.words.size, each, text.replace('\t', ' ')))
            observe(at, final = true)
            checking = null
        }
        inFlight?.let { (u, text, at) ->
            if (t >= at) {
                // As the app: a word not right in an utterance still being said is checked at once (the
                // same sound: the recogniser has it), before anything waits for it.
                val now = flightSound.takeIf { PARTIAL_CHECK && !u.final && steer && CHECK_TOLERANCE > 0 }
                val moved = follower.heard(u.id, text, u.final, hold = now == null)
                if (now != null) {
                    follower.toCheck(u.id, partial = true)?.let { c ->
                        val again = decoder.transcribe(now, expected = c.expected)
                        val costs = Follower.Check.costs(again)
                        val right = costs?.let { follower.checked(c, it, CHECK_TOLERANCE) } ?: 0
                        checks++
                        rescued += right
                        readings.append(String.format(Locale.US, "      %6.1f s  #%d check   %d of %d right, still speaking: %s\n", at, u.id, right, c.words.size, again.substringAfterLast('\t')))
                    }
                    val went = tracker.position
                    follower.hold(u.id)
                    // (Stopped at a word while the reciter goes on: until a reading isn't, or the utterance is whole.)
                    if (tracker.position < went) {
                        if (darkSince == null) { darkSince = at; darks++ }
                    } else darkSince?.let { darkSeconds += at - it; darkSince = null }
                } else if (u.final) darkSince?.let { darkSeconds += at - it; darkSince = null }
                // As the app: an utterance the readings stall in is ended at its pause (Stall).
                stall.heard(u, tracker.position)?.let { sample ->
                    segmenter?.splitAt(u.id, sample)?.let { split ->
                        splits++
                        offer(split)
                    }
                }
                if (u.final && muffledWarning.heard(Clarity.isMuffled(u.pcm), u.seconds, moved, text.count { !it.isWhitespace() }, inFlightSure)) warned++
                if (u.final && moved == 0 && follower.voice == null && !tracker.done && Arabic.skeleton(follower.withoutOpening(text)).length >= 6) strays++
                readings.append(String.format(Locale.US, "      %6.1f s  #%d %s %4.1f s: %s\n", at, u.id, if (u.final) "final  " else "partial", u.seconds, text))
                inFlight = null
                // As the app: a whole utterance's mistakes are read again held to the text, before they show.
                val c = if (u.final && steer && CHECK_TOLERANCE > 0) follower.toCheck(u.id) else null
                if (c == null && u.final) {
                    if (!STRICT) follower.toCheck(u.id)?.let { left -> if ((left.words.first() until left.to).any { tracker.status[it] == WordStatus.OK }) holds++ }
                    if (follower.settle(u.id) != null && !follower.atEdge) holds++
                    carryOn(u.id, at)
                }
                if (c != null) {
                    val again = decoder.transcribe(whole ?: Clarity.prepare(u.pcm), expected = c.expected)
                    checking = Triple(c, again, at + readingTime(u.seconds))
                    return
                }
                observe(at, u.final)
            }
        }
        if (inFlight == null) {
            val u = queue.removeFirstOrNull() ?: return
            if (resumed.add(u.id)) resume(u)
            if (u.final) finals++ else partials++
            val started = System.nanoTime()
            val heard = sound(u)
            flightSound = heard
            val text = decoder.transcribe(heard, expected = if (steer) follower.expected(u.id) else "")
            inFlightSure = decoder.sure
            decodeNanos += System.nanoTime() - started
            inFlight = Triple(u, text, t + readingTime(u.seconds))
        }
    }

    private fun observe(t: Double, final: Boolean) {
        val now = tracker.status
        if (final) for (w in 0 until n) if (now[w] == WordStatus.OK) everOk[w] = true
        for (w in tracker.position until n) decided[w] = false
        if (final) for (w in 0 until tracker.position) decided[w] = true
        for (w in 0 until n) if (!everOk[w] && (now[w] == WordStatus.WRONG || now[w] == WordStatus.MISSED)) {
            red[w] = true
            if (decided[w]) redShown[w] = true
        }
        for (w in 0 until n) {
            if (now[w] != WordStatus.PENDING && shownAt[w].isNaN()) shownAt[w] = t
            else if (!shownAt[w].isNaN() && now[w] != last[w]) flips++
        }
        last = now.copyOf()
        val marker = follower.voice ?: tracker.position
        // An āya said again: while it is, the marker belongs in it (or on the word after it).
        for ((ref, span) in case.again) {
            if (t < span.first || t > span.second) continue
            val a = targets.indexOfFirst { it.ref == ref }
            if (a < 0) continue
            againAll++
            if (marker in tracker.startOf(a)..tracker.startOf(a) + targets[a].words.size) againIn++
        }
        for (w in 0 until n) {
            if (marker > w && markerLeft[w].isNaN()) markerLeft[w] = t
            if (tracker.position > w && nextLeft[w].isNaN()) nextLeft[w] = t
            if (marker >= w && markerReached[w].isNaN()) markerReached[w] = t
        }
    }

    private fun result(): Result {
        var flat = 0
        var said = 0; var ok = 0; var wrong = 0; var missed = 0; var pending = 0
        var skipped = 0; var skippedMissed = 0
        var unreached = 0; var unreachedMarked = 0
        var swapped = 0; var caught = 0
        // The owner's sessions: the words recited in them (all, if not known).
        val lastRecited = if (case.owner) targets.lastIndex else targets.indexOfLast { it.ref in case.spans }
        val recitedFlat = BooleanArray(n).also { r ->
            var at = 0
            for (t in targets) {
                for (w in t.words.indices) r[at + w] = case.owner && (case.recited?.get(t.ref)?.contains(w) ?: (case.recited == null))
                at += t.words.size
            }
        }
        val lastSaid = recitedFlat.lastIndexOf(true)
        val endsRight = (0 until n).map { everOk[it] || tracker.status[it] == WordStatus.OK }
        val redRight = (0 until n).count { red[it] && endsRight[it] }
        val redRightShown = (0 until n).count { redShown[it] && endsRight[it] }
        val lags = ArrayList<Double>()
        val places = ArrayList<Int>()
        val markerTimes = ArrayList<Mark>()
        var timed = 0
        val detail = StringBuilder()
        for ((a, t) in targets.withIndex()) {
            val span = case.spans[t.ref]
            // Each word's end: the next one's start (the āya's end for the last), from the reciter's
            // word timings; without them, spread over the āya by its letters.
            val starts = case.wordStarts[t.ref]?.takeIf { it.size == t.words.size }
            val weights = t.words.map { Arabic.skeleton(it).length + 1.0 }
            val total = weights.sum()
            var acc = 0.0
            val marks = StringBuilder()
            for ((w, word) in t.words.withIndex()) {
                val st = if (everOk[flat + w]) WordStatus.OK else tracker.status[flat + w]
                acc += weights[w]
                if (case.owner && !recitedFlat[flat + w]) {
                    if (flat + w > lastSaid) {
                        unreached++
                        if (st != WordStatus.PENDING) unreachedMarked++
                    } else {
                        skipped++
                        if (st == WordStatus.MISSED) skippedMissed++
                    }
                } else if (span != null && (t.ref to w) in case.mistakes) {
                    // Said wrongly on purpose: caught if it ends a mistake (white would hide it).
                    swapped++
                    // (Marked, or waited at: the recitation didn't go on as if it were right.)
                    if ((st != WordStatus.OK && st != WordStatus.PENDING) || follower.stumbled[flat + w] || (STRICT && st == WordStatus.PENDING && tracker.position == flat + w)) caught++
                } else if (span != null || case.owner) {
                    said++
                    when (st) {
                        WordStatus.OK -> ok++
                        WordStatus.WRONG -> wrong++
                        WordStatus.MISSED -> missed++
                        else -> pending++
                    }
                    if (span != null) {
                        val end = when {
                            starts == null -> span.first + (span.second - span.first) * acc / total
                            w + 1 < starts.size -> starts[w + 1]
                            else -> span.second
                        }
                        val place = when (w) { t.words.lastIndex -> 2; 0 -> 0; else -> 1 }
                        if (!shownAt[flat + w].isNaN()) {
                            lags += shownAt[flat + w] - end
                            places += place
                            if (starts != null) timed++
                        }
                        if (starts != null && !markerLeft[flat + w].isNaN() && !nextLeft[flat + w].isNaN() && !markerReached[flat + w].isNaN()) {
                            markerTimes += Mark(place, markerLeft[flat + w] - end, nextLeft[flat + w] - end, markerReached[flat + w] - starts[w])
                        }
                    }
                } else if (a > lastRecited) {
                    unreached++
                    if (st != WordStatus.PENDING) unreachedMarked++
                } else {
                    skipped++
                    if (st == WordStatus.MISSED) skippedMissed++
                }
                marks.append(
                    when (st) {
                        WordStatus.OK -> "✓"
                        WordStatus.WRONG -> "✗"
                        WordStatus.MISSED -> "–"
                        WordStatus.HINTED -> "?"
                        WordStatus.PENDING -> "·"
                    },
                )
                if ((span != null || recitedFlat[flat + w]) && st != WordStatus.OK) marks.append("(").append(word).append(")")
                marks.append(' ')
            }
            flat += t.words.size
            detail.append("    ${t.ref}${if (span == null && !case.owner) (if (a > lastRecited) " (not reached)" else " (not recited)") else ""}: $marks\n")
        }
        val bad = said - ok + (skipped - skippedMissed) + unreachedMarked + (swapped - caught)
        return Result(
            case.id, said, ok, wrong, missed, pending, skipped, skippedMissed, unreached, unreachedMarked, lags, flips, partials, finals,
            if (bad > 0 || case.owner) detail.toString() + readings else "",
            decodeNanos / 1_000_000 / maxOf(1, partials + finals),
            warned,
            places,
            timed,
            checks, rescued,
            swapped, caught,
            redRight, redRightShown,
            markerTimes,
            againIn, againAll,
            holds, strays,
            stalls = stalls, lost = lost, asWritten = asWritten, darks = darks, darkSeconds = darkSeconds,
            // An āya the reciter skipped: the recitation is still at its first word, nothing marked after.
            waited = targets.indices.firstOrNull { a -> a < lastRecited && targets[a].ref !in case.spans && !case.owner }?.let { a ->
                tracker.position >= tracker.startOf(a) && tracker.position < tracker.startOf(a + 1)
            },
        )
    }

    companion object {
        const val RATE = Segmenter.RATE.toDouble()
        /** Checking mistakes (Follower.Check) with this tolerance (nats); 0: not (WARAQA_CHECK_TOLERANCE). */
        val CHECK_TOLERANCE = System.getenv("WARAQA_CHECK_TOLERANCE")?.toFloatOrNull() ?: Follower.CHECK_TOLERANCE
        /** Words in a row a reading may pass over (Tracker): the app's, the recitation waits; WARAQA_SKIP_WORDS=40: it went on past a skipped āya (2.8.0). */
        val SKIP = System.getenv("WARAQA_SKIP_WORDS")?.toIntOrNull() ?: Tracker.WAIT_WORDS
        /** Letter for letter and no word passed over (Tracker.strict): the app's with the CTC recogniser; WARAQA_STRICT=0: not (2.9.1), =1: with whisper.cpp too. */
        val STRICT = System.getenv("WARAQA_STRICT")?.let { it == "1" } ?: !System.getenv("WARAQA_CTC").isNullOrBlank()
        /** What an utterance ends on after its last word read right goes before the next one's sound (Carry): the app's when letter for letter; WARAQA_CARRY=0: not. */
        val CARRY = STRICT && System.getenv("WARAQA_CARRY") != "0"
        /** A word not right in an utterance still being said is checked at once (Follower.toCheck partial): the app's when letter for letter; WARAQA_PARTIAL_CHECK=0: only once whole (2.10.0). */
        val PARTIAL_CHECK = STRICT && System.getenv("WARAQA_PARTIAL_CHECK") != "0"
        /** How long before a word's beginning an utterance that begins with it may begin (the segmenter keeps a little of the silence before). */
        const val RESUME_SLACK = 0.35
        /** The phone's time per reading relative to the app's model (a bigger model: WARAQA_PHONE_FACTOR). */
        val PHONE_FACTOR = System.getenv("WARAQA_PHONE_FACTOR")?.toDoubleOrNull() ?: 1.0
        /** Partial readings' unfinished last words wait (Follower.holdEdge); WARAQA_HOLD_EDGE=0: not (1.15.3). */
        val HOLD_EDGE = System.getenv("WARAQA_HOLD_EDGE") != "0"
        /** An utterance's going back stands when its later readings follow nothing (Follower.keepsGoingBack); WARAQA_KEEP_BACK=0: not (1.15.5). */
        val KEEP_BACK = System.getenv("WARAQA_KEEP_BACK") != "0"
        /** The āya before among the continuations steered to (Follower.steersPrevious); WARAQA_STEER_PREVIOUS=0: not (1.15.5). */
        val STEER_PREVIOUS = System.getenv("WARAQA_STEER_PREVIOUS") != "0"
        /** Going back to an āya's start on a tie (Tracker.ayaStartTies); WARAQA_AYA_START_TIES=0: the latest end (1.15.5). */
        val AYA_START_TIES = System.getenv("WARAQA_AYA_START_TIES") != "0"
        /** A word the whole utterance's reading reads differently isn't kept right by earlier readings (Follower.finalRules); WARAQA_FINAL_RULES=0: it is (2.0.1). */
        val FINAL_RULES = System.getenv("WARAQA_FINAL_RULES") == "1"
        /** Voice after a pause with no reading moving the recitation that ends the utterance there (Stall), in ms; WARAQA_STALL_MS=0: never (2.0.1). */
        val STALL_AFTER = System.getenv("WARAQA_STALL_MS")?.toIntOrNull()?.let { it * Segmenter.RATE / 1000 } ?: Stall.DEFAULT

        /**
         * The phone's time for a reading of [seconds] of audio: with the encoder on the NPU (1.15.2,
         * the owner's 240 readings of 11 Oct), 87 ms + 26 ms per second (127 ms at 0-3 s, 365 at
         * 9-12 s). On the CPU it was 570 ms + 18 ms per second (1.14.3).
         */
        fun readingTime(seconds: Float): Double = (READ_BASE + READ_PER_SECOND * seconds) * PHONE_FACTOR
        /** WARAQA_READ_MS "base,per second of audio": another recogniser's time on the phone (the CTC model on its CPU). */
        private val READ = System.getenv("WARAQA_READ_MS")?.split(',')?.mapNotNull { it.trim().toDoubleOrNull() }?.takeIf { it.size == 2 }
        private val READ_BASE = (READ?.get(0) ?: 87.0) / 1000
        private val READ_PER_SECOND = (READ?.get(1) ?: 26.4) / 1000
    }
}

/**
 * The app's decoding, as a process: 4-byte little-endian sample count, float32 samples, 4-byte
 * prompt length and its UTF-8 bytes, 4-byte length and UTF-8 bytes of the expected text → a line of text.
 */
private interface Decoder : AutoCloseable {
    fun transcribe(pcm: FloatArray, prompt: String = "", expected: String = ""): String

    /** How sure it was of the last utterance read, if it says (CtcOutput.sure). */
    val sure: Float? get() = null

    companion object {
        /** WARAQA_CTC (the CTC model's ONNX file): that recogniser, in process; else whisper.cpp's decoder (WARAQA_DECODER, WARAQA_MODEL). */
        fun open(): Decoder = System.getenv("WARAQA_CTC")?.takeIf { it.isNotBlank() }?.let(::CtcDecoder)
            ?: ProcessDecoder(System.getenv("WARAQA_DECODER"), System.getenv("WARAQA_MODEL"))
    }
}

/** The CTC recogniser as the app runs it: [app.waraqa.core.ctc.CtcRecognizer] over ONNX Runtime. */
private class CtcDecoder(model: String) : Decoder {
    private val ort = app.waraqa.core.ctc.OrtCtcModel(model, System.getenv("WARAQA_CTC_THREADS")?.toIntOrNull() ?: 4)
    private val recognizer = app.waraqa.core.ctc.CtcRecognizer(ort)
    override fun transcribe(pcm: FloatArray, prompt: String, expected: String): String = recognizer.transcribe(pcm, expected)
    override val sure: Float? get() = recognizer.sure
    override fun close() = ort.close()
}

private class ProcessDecoder(exe: String, model: String) : Decoder {
    private val process = ProcessBuilder(exe, model).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    private val out = BufferedOutputStream(process.outputStream)
    private val input = process.inputStream.bufferedReader(Charsets.UTF_8)

    override fun transcribe(pcm: FloatArray, prompt: String, expected: String): String {
        val text = prompt.toByteArray(Charsets.UTF_8)
        val exp = expected.toByteArray(Charsets.UTF_8)
        val buf = ByteBuffer.allocate(4 + 4 * pcm.size + 4 + text.size + 4 + exp.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(pcm.size)
        for (x in pcm) buf.putFloat(x)
        buf.putInt(text.size)
        buf.put(text)
        buf.putInt(exp.size)
        buf.put(exp)
        out.write(buf.array())
        out.flush()
        return input.readLine()?.trim() ?: error("decoder stopped")
    }

    override fun close() {
        runCatching { out.close() }
        process.waitFor()
    }
}

/** 16-bit PCM WAV, mono 16 kHz. */
object Wav {
    fun read(file: File): FloatArray {
        val b = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        require(String(b.array(), 0, 4) == "RIFF" && String(b.array(), 8, 4) == "WAVE") { "$file is not a WAV file" }
        var at = 12
        while (at + 8 <= b.limit()) {
            val id = String(b.array(), at, 4)
            val size = b.getInt(at + 4)
            if (id == "fmt ") {
                require(b.getShort(at + 8 + 2).toInt() == 1 && b.getInt(at + 8 + 4) == Segmenter.RATE && b.getShort(at + 8 + 14).toInt() == 16) {
                    "$file: want 16-bit mono 16 kHz"
                }
            }
            if (id == "data") {
                val n = minOf(size, b.limit() - at - 8) / 2
                return FloatArray(n) { b.getShort(at + 8 + 2 * it) / 32768f }
            }
            at += 8 + size + (size and 1)
        }
        error("$file has no data")
    }
}
