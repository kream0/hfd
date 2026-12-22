package app.waraqa.core.recite

import app.waraqa.core.quran.AyahRef
import app.waraqa.core.srs.Rating

/** How one word of the text was recited. */
enum class WordStatus { PENDING, OK, WRONG, MISSED, HINTED }

/** An āya to recite, with its words as written. */
data class ReciteTarget(val ref: AyahRef, val words: List<String>)

/** One āya recited to its end: which words went wrong, and the rating that follows. */
data class AyahResult(
    val ref: AyahRef,
    val words: Int,
    /** Indices (within the āya) of words recited wrongly, skipped or shown as a hint. */
    val mistakes: List<Int>,
) {
    val accuracy: Float get() = if (words == 0) 1f else (words - mistakes.size).toFloat() / words
    val rating: Rating get() = Tracker.ratingFor(words, mistakes.size)
}

/**
 * Follows a recitation of [targets] (one or more āyāt, in order) through the successive chunks
 * of speech the recogniser returns. Each chunk is aligned, letter by letter on the skeleton,
 * against the words expected next; words it covers become OK, WRONG or MISSED, and the position
 * moves on. Letter-level alignment copes with the recogniser splitting or merging words
 * differently from the Uthmani text (يَـٰٓأَيُّهَا / يا أيها). A chunk may also start further on
 * (words the recogniser dropped, or the reciter skipped): the words passed over are MISSED, which
 * a clear match allows, so the tracker never stays stuck behind the reciter. Or a little before:
 * a reciter often says the last words again before going on, and those change nothing. Or
 * further back: the reciter starts an āya over (or the passage), and the recitation goes back
 * there with no mistake — the words after it are to be recited again.
 */
class Tracker(
    val targets: List<ReciteTarget>,
    /** A chunk said again that fits as well from an āya's start as later goes back to the āya's start ([stretch]). */
    private val ayaStartTies: Boolean = true,
    /**
     * Words in a row a chunk may pass over or say wrong and still be followed past them. With
     * [SKIP_WORDS] (as until 2.8.0) the tracker never stays behind the reciter: an āya skipped is
     * marked missed and the recitation goes on. With [WAIT_WORDS] it waits: a chunk that isn't
     * the text from the position, a few words apart, moves nothing, and the reciter takes it up
     * again there (the owner, 13 Nov: a mistake, then a match some āyāt later, turned everything
     * in between red).
     */
    private val skip: Int = SKIP_WORDS,
) {
    /** Whether the recitation waits for the reciter where they left the text ([skip]). */
    private val waits: Boolean get() = skip < SKIP_WORDS

    /**
     * Letter for letter (the app's, with the recogniser that writes what it hears: the CTC one).
     * A word is right only with every letter of it heard. One that resembles it ([nearly]: three
     * letters of four, as the recogniser's own slips are forgiven otherwise) is wrong until the
     * check has listened to it ([Follower.Check]): said a little differently, it looked right
     * (the owner, 13 Nov).
     */
    var strict = false

    private val flat: List<String> = targets.flatMap { it.words }
    private val skel: List<String> = flat.map { Arabic.skeleton(it) }
    /** Words that are disconnected letters (الٓمٓ, حمٓ, يسٓ…). */
    private val letters: BooleanArray = BooleanArray(flat.size).also { l ->
        var at = 0
        for (t in targets) {
            if (t.words.isNotEmpty() && isLetters(t.ref)) l[at] = true
            at += t.words.size
        }
    }
    /** Flat word index where each āya starts. */
    private val starts: IntArray = IntArray(targets.size + 1).also { s ->
        for (i in targets.indices) s[i + 1] = s[i] + targets[i].words.size
    }
    /** Whether a word starts an āya (or is the end of the text). */
    private val ayaStart: BooleanArray = BooleanArray(flat.size + 1).also { a -> for (i in starts) a[i] = true }

    /** A table of [cols] columns over a shared array. */
    private class Grid(val cells: IntArray, val cols: Int) {
        operator fun get(i: Int, j: Int): Int = cells[i * cols + j]
        operator fun set(i: Int, j: Int, v: Int) { cells[i * cols + j] = v }
    }

    val status: Array<WordStatus> = Array(flat.size) { WordStatus.PENDING }

    /**
     * Words most of whose letters the last chunk that reached them heard (a three-letter word may
     * have one wrong, a longer one a quarter: [OK_FRACTION]). The others the recogniser did not
     * write at all, or as something else: the check takes more convincing of those.
     */
    val nearly = BooleanArray(flat.size)

    /** First word not recited yet (flat index); [size] when done. */
    var position: Int = 0
        private set

    /**
     * How far the recitation has got: the words before it were recited ([remember]), and stay so
     * when the reciter goes back to say some of them again. From there they may take it up again
     * anywhere among those words, or where they had got to, without saying it all again (the
     * owner, 13 Nov: gone back to an āya's start from its middle, or onto an āya already
     * recited, the recitation was stuck there until everything had been said again). Never past
     * it: what lies beyond was not said.
     */
    var frontier: Int = 0
        private set

    /** What each word was when last recited ([remember]). */
    private val remembered: Array<WordStatus> = Array(flat.size) { WordStatus.PENDING }

    /**
     * The word the recitation was taken up again at, further on among the words already recited
     * (those between are as they were, not said this time); null when it went on from where it
     * was. Since the last [remember].
     */
    var resumed: Int? = null
        private set

    /**
     * What is recited up to the position is kept: the words as they are now, and how far it has
     * got ([frontier]). Called between utterances (a reading still growing may be replaced).
     */
    fun remember() {
        for (w in 0 until position) if (status[w] != WordStatus.PENDING) remembered[w] = status[w]
        if (position > frontier) frontier = position
        resumed = null
    }

    val size: Int get() = flat.size
    val done: Boolean get() = position >= flat.size

    /**
     * The recitation is at word [word] (flat index): a place found in the text by what was heard
     * ([app.waraqa.core.quran.Locator]), not reached by following. What was recited before stays as
     * it is; the words passed over are neither said nor missed.
     */
    fun startAt(word: Int) {
        position = word.coerceIn(0, flat.size)
        cut = null
    }

    /** Āya index and word index within it of flat word [i]. */
    fun locate(i: Int): Pair<Int, Int> {
        var a = 0
        while (a + 1 < targets.size && starts[a + 1] <= i) a++
        return a to (i - starts[a])
    }

    fun statusOf(aya: Int, word: Int): WordStatus = status[starts[aya] + word]

    /** Flat index of āya [aya]'s first word. */
    fun startOf(aya: Int): Int = starts[aya]

    /** Words [from] until [to] (flat indices) as written, space-separated. */
    fun text(from: Int, to: Int): String = flat.subList(from, to).joinToString(" ")

    /** Āyāt finished so far (all their words decided), as results. */
    fun finished(): List<AyahResult> = targets.indices.filter { starts[it + 1] <= position && targets[it].words.isNotEmpty() }.map(::resultOf)

    fun resultOf(aya: Int): AyahResult {
        val t = targets[aya]
        val mistakes = t.words.indices.filter { status[starts[aya] + it].let { s -> s == WordStatus.WRONG || s == WordStatus.MISSED || s == WordStatus.HINTED } }
        return AyahResult(t.ref, t.words.size, mistakes)
    }

    /** Letters the last chunk that went on matched (align). */
    private var aligned = 0

    /** Where the recitation stands, to come back to ([reset]). */
    class Mark internal constructor(internal val position: Int, internal val status: Array<WordStatus>, internal val resumed: Int? = null) {
        internal fun statusAt(w: Int): WordStatus = status[w]
    }

    fun mark(): Mark = Mark(position, status.copyOf(), resumed)

    fun reset(to: Mark) {
        position = to.position
        to.status.copyInto(status)
        resumed = to.resumed
    }

    /** The reciter asked for the next word: it counts as a mistake and the position moves on. */
    fun hint(): String? {
        if (done) return null
        status[position] = WordStatus.HINTED
        return flat[position++]
    }

    /**
     * Takes a chunk of recognised speech. Returns the number of words it moved on by (0 when the
     * chunk didn't match the text well enough to follow it: noise, or another passage; less
     * than 0 when the reciter went back).
     */
    fun feed(heard: String): Int {
        val hWords = heard.split(Regex("\\s+")).map { Arabic.skeleton(it) }.filter { it.isNotEmpty() }
        cut = null
        if (hWords.isEmpty()) return 0
        if (!done) {
            // The chunk's best match anywhere in the text so far: an āya said again further back than
            // align looks may also scrape a forward match (بسم الل read as 1:4's مالك, the owner's
            // al-Fātiḥa of 11 Oct): a clearly better match among the words recited holds it back.
            val anywhere = if (position > 0) stretch(hWords) else null
            val kept = mark()
            val moved = align(hWords)
            if (moved > 0 && anywhere != null && anywhere.lastWord < kept.position - 1 && anywhere.same >= aligned + AGAIN_MARGIN &&
                anywhere.same >= JUMP_MATCH_FRACTION * anywhere.letters) {
                reset(kept)
                return back(hWords)
            }
            if (moved > 0) return moved
            // The disconnected letters (الٓمٓ, حمٓ…) are recited as long held notes, which the model
            // doesn't hear as words (it makes up منذر, فرق…): whatever is heard while they're next
            // counts as them, and the rest of the chunk may be the words after.
            if (letters[position]) {
                status[position++] = WordStatus.OK
                if (done) return 1
                // The words after only if the chunk says them: every one it passes right, but the
                // last it reaches. (The CTC model writes ten seconds of alif lām mīm as two long
                // words of noise, which matched enough letters of ذلك الكتاب لا to take them as
                // missed, wrong and right: the bench, 10 Nov.)
                val kept = mark()
                val more = align(hWords)
                if (more > 0 && (position - more until position - 1).any { status[it] != WordStatus.OK }) {
                    reset(kept)
                    return 1
                }
                return 1 + maxOf(0, more)
            }
        }
        return back(hWords)
    }

    /**
     * The chunk starts with words already recited, said again: a phrase repeated, an āya or the
     * passage started over (and maybe on past where the recitation was). It goes back there:
     * those words take the status they have now (a correction counts), and the words after the
     * chunk are pending again, not mistakes. Takes a clear match (a scrap may be anywhere).
     */
    private fun back(hWords: List<String>): Int {
        if (position == 0) return 0
        val s = stretch(hWords) ?: return 0
        cut = s.cut
        // Starting at the position or after is going on, not back (align's to judge).
        if (s.first >= position) return 0
        // The last words said again (a correction) take less than going far back.
        val least = if (s.lastWord >= position - BACK_WORDS) JUMP_MIN_LETTERS else BACK_MIN_LETTERS
        if (s.same < least || s.same < JUMP_MATCH_FRACTION * s.letters || s.same < JUMP_MATCH_FRACTION * s.span) return 0
        val now = (s.first..s.lastWord).map { w -> statusOf(s.owner.indices.filter { s.owner[it] == w }, s.matched, s.touched, w) }
        // Waiting: said again, the chunk may go on past where the recitation was, but not over
        // more words in a row than it may pass ([align]): it stops before them. (A verse that
        // begins as the one before it: «وَٱلَّذِينَ يُؤْمِنُونَ بِمَآ أُنزِلَ» said for «ٱلَّذِينَ يُؤْمِنُونَ بِٱلْغَيْبِ»
        // took the first two words as said again and went on into the next verse, the bench, 13 Nov.)
        var last = s.lastWord
        if (waits) {
            var run = 0
            for (w in s.first..s.lastWord) {
                run = if (now[w - s.first] == WordStatus.OK) 0 else run + 1
                if (w >= position && run > skip) { last = maxOf(w - run, position - 1); break }
            }
        }
        for (w in s.first..last) {
            status[w] = now[w - s.first]
            nearly[w] = near(s.owner.indices.filter { s.owner[it] == w }, s.matched)
        }
        for (w in last + 1 until flat.size) status[w] = WordStatus.PENDING
        if (last != s.lastWord) cut = null
        val moved = last + 1 - position
        position = last + 1
        return moved
    }

    /**
     * Where the reciter's voice is when [heard] says words already recited without the recitation
     * going back (yet): still speaking, the last word it says; once [final], the word after it.
     * Going back takes a clear match (an āya said again: some five words); the marker follows the
     * voice sooner, from [VOICE_MIN_LETTERS] letters. Null when [heard] doesn't clearly say words
     * before the position.
     */
    fun voiceAt(heard: String, final: Boolean = true): Int? {
        if (position == 0) return null
        val hWords = heard.split(Regex("\\s+")).map { Arabic.skeleton(it) }.filter { it.isNotEmpty() }
        if (hWords.isEmpty()) return null
        val s = stretch(hWords) ?: return null
        // Ending after the last word recited (or on it, once said): the voice is at the position.
        if (s.lastWord >= position - (if (final) 1 else 0)) return null
        // An āya said again from its start shows from its first word (a phrase anywhere: three words).
        val least = if (ayaStart[s.first]) VOICE_START_LETTERS else VOICE_MIN_LETTERS
        if (s.same < least || s.same < JUMP_MATCH_FRACTION * s.letters || s.same < JUMP_MATCH_FRACTION * s.span) return null
        // A word still being said (the chunk ends inside it) is where the voice is.
        return s.cut ?: if (final) s.lastWord + 1 else s.lastWord
    }

    /**
     * The word the last chunk ended inside, still being said, when it took the recitation back
     * (going back counts it, as going on does): for the next-word marker. Null otherwise.
     */
    var cut: Int? = null
        private set

    /** A stretch of the text a chunk matches: its words, and its letters matched or not. */
    private class Stretch(
        val first: Int, val lastWord: Int, val same: Int, val span: Int, val letters: Int,
        val owner: List<Int>, val matched: BooleanArray, val touched: BooleanArray,
        /** The last word, if the chunk ends inside it (its last letters not reached). */
        val cut: Int?,
        /** The alignment's score. */
        val score: Int,
    )

    /**
     * The whole chunk against any stretch of the text up to a little past the position (starting
     * anywhere for free); on a tie the latest end (the nearest place to go back to), unless an
     * equal stretch starts an āya: the letters without their alifs make ٱللَّهُ لَآ (3:2's start) the
     * same as لَآ إِلَٰهَ إِلَّا after it, and the owner saying 3:2 again went back onto إِلَّا (12 Oct).
     */
    private fun stretch(hWords: List<String>): Stretch? {
        val end = minOf(flat.size, position + maxOf(MIN_WINDOW, hWords.size * 3))
        // On a long text (a whole sūra) not all of it at every reading: from the āya [LOOK_BACK]
        // words back, and the text's opening (started over from the top). The better match of the
        // two; equal, the nearer.
        val from = if (position > LOOK_BACK) starts[locate(position - LOOK_BACK).first] else 0
        val near = stretchIn(hWords, from, end)
        if (from == 0) return near
        // (Started over from the top: the stretch begins at the text's first words. A phrase further
        // into the opening is no going back there: al-Baqara recited to 2:62, «إِنَّ ٱلَّذِينَ ءَامَنُوا۟» read
        // «… ءَامَنُونَ» matched 2:3's «ٱلَّذِينَ يُؤْمِنُونَ» better, and the recitation went back to the
        // sūra's top on every reading of it: the owner, 19 Dec.)
        val head = stretchIn(hWords, 0, minOf(from, HEAD_WORDS))?.takeIf { it.first < HEAD_START_WORDS }
        return if (head != null && (near == null || head.score > near.score)) head else near
    }

    /** The alignment table, kept from a reading to the next (one every 0.3 s, over hundreds of letters). */
    private var table = IntArray(0)

    private fun table(cells: Int): IntArray {
        if (table.size < cells) table = IntArray(cells)
        return table
    }

    /** [stretch] among words [from] until [end]. */
    private fun stretchIn(hWords: List<String>, from: Int, end: Int): Stretch? {
        val h = hWords.joinToString("")
        val e = StringBuilder()
        val owner = ArrayList<Int>()
        for (w in from until end) {
            e.append(skel[w])
            repeat(skel[w].length) { owner += w }
        }
        val n = e.length
        val m = h.length
        if (n == 0 || m == 0) return null
        val d = Grid(table((n + 1) * (m + 1)), m + 1)
        for (j in 0..m) d[0, j] = -j * GAP
        for (i in 1..n) {
            d[i, 0] = 0
            for (j in 1..m) {
                val diag = d[i - 1, j - 1] + if (e[i - 1] == h[j - 1]) MATCH else -MISMATCH
                d[i, j] = maxOf(diag, d[i - 1, j] - GAP, d[i, j - 1] - GAP)
            }
        }
        var best = 1
        for (i in 1..n) if (d[i, m] >= d[best, m]) best = i
        /** Where the stretch ending at letter [end] starts (a letter index). */
        fun startOf(end: Int): Int {
            var i = end
            var j = m
            while (i > 0 && j > 0) {
                val eq = e[i - 1] == h[j - 1]
                when {
                    d[i, j] == d[i - 1, j - 1] + (if (eq) MATCH else -MISMATCH) -> { i--; j-- }
                    d[i, j] == d[i - 1, j] - GAP -> i--
                    else -> j--
                }
            }
            return i
        }
        fun startsAya(end: Int) = startOf(end).let { it < n && ayaStart[owner[it]] }
        if (ayaStartTies && d[best, m] > 0 && !startsAya(best)) {
            for (i in best - 1 downTo 1) if (d[i, m] == d[best, m] && startsAya(i)) { best = i; break }
        }
        val matched = BooleanArray(n)
        val touched = BooleanArray(n)
        var i = best
        var j = m
        var same = 0
        while (i > 0 && j > 0) {
            val eq = e[i - 1] == h[j - 1]
            when {
                d[i, j] == d[i - 1, j - 1] + (if (eq) MATCH else -MISMATCH) -> {
                    touched[i - 1] = true
                    if (eq) { matched[i - 1] = true; same++ }
                    i--; j--
                }
                d[i, j] == d[i - 1, j] - GAP -> i--
                else -> j--
            }
        }
        val span = best - i
        if (span <= 0) return null
        val cut = owner[best - 1].takeIf { best < n && owner[best] == it }
        return Stretch(owner[i], owner[best - 1], same, span, m, owner, matched, touched, cut, d[best, m])
    }

    private fun statusOf(idx: List<Int>, matched: BooleanArray, touched: BooleanArray, w: Int): WordStatus {
        val hits = idx.count { matched[it] }
        return when {
            idx.isEmpty() || letters[w] -> WordStatus.OK
            hits == idx.size -> WordStatus.OK
            !strict && near(idx, matched) -> WordStatus.OK
            idx.any { touched[it] } -> WordStatus.WRONG
            else -> WordStatus.MISSED
        }
    }

    /** Most of a word's letters heard: a three-letter word may have one wrong, a longer one a quarter ([OK_FRACTION]). */
    private fun near(idx: List<Int>, matched: BooleanArray): Boolean {
        val hits = idx.count { matched[it] }
        return hits == idx.size || (idx.size == 3 && hits == 2) || (idx.size >= 4 && hits >= idx.size * OK_FRACTION)
    }

    private fun align(hWords: List<String>): Int {
        val h = hWords.joinToString("")
        // Waiting: the words just before the position left wrong or missed count with those this
        // chunk passes or says wrong (three wrong at a reading's end, then three passed over by the
        // next one, went past a verse a few words at a time: the bench, 13 Nov).
        val behind = if (waits) (position - 1 downTo 0).takeWhile { status[it] == WordStatus.WRONG || status[it] == WordStatus.MISSED }.count() else 0
        val reach = (skip - behind).coerceAtLeast(0)
        // (Up to where the recitation had got, when it has gone back: it may be taken up again anywhere before that.)
        val got = maxOf(position, frontier)
        val end = minOf(flat.size, got + maxOf(MIN_WINDOW, hWords.size * 3) + reach)
        val e = StringBuilder()
        val owner = ArrayList<Int>()
        // The last words recited too, for a chunk that starts by saying them again.
        for (w in maxOf(0, position - BACK_WORDS) until end) {
            e.append(skel[w])
            repeat(skel[w].length) { owner += w }
        }
        val n = e.length
        val m = h.length
        /** Letters of words already recited, before the position. */
        val p = owner.indexOfFirst { it >= position }.let { if (it < 0) n else it }
        // Semi-global alignment scored like Needleman-Wunsch: the whole chunk against a stretch of
        // the expected text from the position. Matches earn more than gaps cost, so a skipped word
        // shows up as a gap rather than the chunk being cut short against a wrong word; passing
        // over words before the chunk's start costs a quarter of a gap (nothing for those already
        // recited).
        val d = Grid(table((n + 1) * (m + 1)), m + 1)
        for (j in 0..m) d[0, j] = -j * GAP
        for (i in 1..n) {
            d[i, 0] = when {
                i - 1 < p -> d[i - 1, 0]
                // Words recited before the reciter went back: taken up again at any of them.
                owner[i - 1] < frontier -> d[i - 1, 0]
                // (Waiting: the chunk begins within the few words it may pass over.)
                waits && owner[i - 1] >= got + reach -> FAR
                else -> d[i - 1, 0] - SKIP
            }
            for (j in 1..m) {
                val diag = d[i - 1, j - 1] + if (e[i - 1] == h[j - 1]) MATCH else -MISMATCH
                d[i, j] = maxOf(diag, d[i - 1, j] - GAP, d[i, j - 1] - GAP)
            }
        }
        // The best end among the words not recited yet; on a tie the fewest words, never running
        // ahead of what was recited. A chunk that ends clearly better among the words already
        // recited (by a letter at least) only said them again: it doesn't move. Hardly better
        // isn't enough: al-Fātiḥa's 1:3 (ٱلرَّحْمَٰنِ ٱلرَّحِيمِ) is also 1:1's end, and heard with a
        // letter wrong after 1:2 it is 1:3 (Recite bench, 2 Oct).
        var best = -1
        for (i in p + 1..n) if (best < 0 || d[i, m] > d[best, m]) best = i
        var again = d[0, m]
        for (i in 1..p) again = maxOf(again, d[i, m])
        if (best < 0 || d[best, m] + MATCH <= again) return 0
        // Trace back: which expected letters were matched, substituted, or skipped.
        val matched = BooleanArray(n)
        val touched = BooleanArray(n)
        var i = best
        var j = m
        var same = 0
        while (i > 0 && j > 0) {
            val eq = e[i - 1] == h[j - 1]
            when {
                // (Letter for letter: a letter heard once that two words could own, the end of one
                // and the start of the next, is the earlier word's. «وَأَنزَلَت», the breath taken inside
                // «ٱلتَّوْرَىٰةَ», gave its lām to the scrap of the second word and left «وَأَنزَلَ» short.)
                strict && i > 1 && owner[i - 1] != owner[i - 2] && owner[i - 1] >= position && d[i, j] == d[i - 1, j] - GAP -> i--
                d[i, j] == d[i - 1, j - 1] + (if (eq) MATCH else -MISMATCH) -> {
                    touched[i - 1] = true
                    if (eq) { matched[i - 1] = true; same++ }
                    i--; j--
                }
                d[i, j] == d[i - 1, j] - GAP -> i--
                else -> j--
            }
        }
        // Where the chunk starts among the words not recited yet (letters before it passed over).
        val start = maxOf(if (j == 0) i else 0, p)
        val span = best - start
        val ahead = (start until best).count { matched[it] }
        // Too little in common, either way: not this text, or scraps the recogniser half heard
        // (a four-letter word sharing two letters with the next words isn't them). Don't move.
        if (span <= 0 || same < MIN_MATCH_FRACTION * m || ahead < MIN_MATCH_FRACTION * span) return 0
        // Passing over words takes a clear match, as long as what it passes over (up to a phrase).
        val first = owner[start]
        val passed = first - position
        // (Taken up again where the recitation had got to: a few letters; elsewhere among the words recited, as a phrase passed over.)
        val enough = if (frontier > position && first == frontier) RESUME_MIN_LETTERS else (start - p).coerceIn(JUMP_MIN_LETTERS, JUMP_ENOUGH_LETTERS)
        if (passed >= 2 && (same < JUMP_MATCH_FRACTION * m || ahead < JUMP_MATCH_FRACTION * span || ahead < enough)) return 0
        // Words up to the last one the chunk reached (a word cut at the end counts whole).
        var lastWord = owner[best - 1]
        // Those it begins after, recited before the reciter went back, are as they were.
        val kept = (minOf(first, frontier) - position).coerceAtLeast(0)
        var now = (position..lastWord).map { w ->
            if (w - position < kept) remembered[w] else statusOf(owner.indices.filter { owner[it] == w }, matched, touched, w)
        }
        // Waiting: more words in a row not right than may be passed over, and the reciter has left
        // the text there. What the chunk says after them isn't followed.
        if (waits) {
            var run = behind
            var from = 0
            for (k in now.indices) {
                if (now[k] == WordStatus.OK || k < kept) { run = 0; from = k + 1 } else run++
                if (run > skip) {
                    lastWord = position + from - 1
                    now = now.take(from)
                    break
                }
            }
            if (now.isEmpty()) return 0
        }
        // Not one of them right: a breath or a scrap, not the reciter going on (أَهْ, a breath at
        // 3:5's start, matched اللَّهَ's last letter and lit إِنَّ اللَّهَ two seconds early; the
        // owner's session of 2 Oct).
        // (Strict: or nearly right, for the check to listen to.)
        if (now.size <= kept) return 0
        if (WordStatus.OK !in now.drop(kept) && !(strict && (position + kept..lastWord).any { w -> near(owner.indices.filter { owner[it] == w }, matched) })) return 0
        aligned = same
        // Words before the position the chunk began with, said again and now right: a correction
        // counts, as when the recitation goes back ([back]). Never the other way: a word recited
        // right stays so. (A reading that took noise for the next words left them missed and
        // wrong; said right after in a chunk that went on past them, they stayed red.)
        if (j == 0 && i < p) {
            for (w in owner[i] until position) {
                if (status[w] != WordStatus.OK && status[w] != WordStatus.PENDING &&
                    statusOf(owner.indices.filter { owner[it] == w }, matched, touched, w) == WordStatus.OK
                ) status[w] = WordStatus.OK
            }
        }
        for (w in position..lastWord) {
            status[w] = now[w - position]
            if (w - position >= kept) nearly[w] = near(owner.indices.filter { owner[it] == w }, matched)
        }
        if (kept > 0) resumed = position + kept
        val moved = lastWord + 1 - position
        position = lastWord + 1
        return moved
    }

    companion object {
        /** Sūras opening with disconnected letters (and ash-Shūrā's second āya, عسٓقٓ). */
        private val LETTER_SURAS = setOf(2, 3, 7, 10, 11, 12, 13, 14, 15, 19, 20, 26, 27, 28, 29, 30, 31, 32, 36, 38, 40, 41, 42, 43, 44, 45, 46, 50, 68)

        /** Whether āya [ref] opens with disconnected letters. */
        fun isLetters(ref: AyahRef): Boolean = (ref.aya == 1 && ref.sura in LETTER_SURAS) || (ref.sura == 42 && ref.aya == 2)

        /** Words looked at beyond the current position, at least. */
        const val MIN_WINDOW = 12
        /** Words that may be passed over before a chunk (a dropped or skipped āya). */
        const val SKIP_WORDS = 40
        /**
         * The same when the recitation waits for the reciter: a word or two the recogniser dropped
         * or misheard (the check then reads them on the sound), never a phrase.
         */
        const val WAIT_WORDS = 3
        /** Words already recited that a chunk may say again first. */
        const val BACK_WORDS = 8
        /** Words before the position a chunk said again is looked for among (from their āya's start), and at the text's opening. */
        const val LOOK_BACK = 250
        const val HEAD_WORDS = 60
        /** A stretch said again from the text's top begins in its first words ([stretch]): 2:3's «ٱلَّذِينَ» was taken for it (the stretch began on 2:2's last letter). */
        const val HEAD_START_WORDS = 3
        /** Letters a chunk must match to take the recitation further back than [BACK_WORDS]. */
        const val BACK_MIN_LETTERS = 8
        /** Letters a chunk saying words already recited must match for the next-word marker to go there ([voiceAt]). */
        const val VOICE_MIN_LETTERS = 6
        /** The same from an āya's first word (an āya said again from its start): its first word. */
        const val VOICE_START_LETTERS = 3
        /** Letters a match among the words recited must have over the forward one for the chunk not to go on ([feed]). */
        const val AGAIN_MARGIN = 1
        /** Share of the chunk's letters, and of the text's letters it spans, that must match for it to be followed. */
        const val MIN_MATCH_FRACTION = 0.6
        /**
         * The same, when the chunk passes over two words or more; and as many letters as it
         * passes over, at least [JUMP_MIN_LETTERS], at most [JUMP_ENOUGH_LETTERS] (a skipped āya).
         */
        const val JUMP_MATCH_FRACTION = 0.75
        const val JUMP_MIN_LETTERS = 4
        const val JUMP_ENOUGH_LETTERS = 16
        /** Letters a chunk must match to take the recitation up again where it had got to before going back ([frontier]). */
        const val RESUME_MIN_LETTERS = 6
        /**
         * Share of a (long) word's letters that must match for it to count as right; a
         * three-letter word may have one wrong. At the phone's level the model often mishears a
         * letter (وإيات for وإياك): that isn't the reciter's mistake. A different word is.
         */
        const val OK_FRACTION = 0.75
        private const val MATCH = 8
        private const val MISMATCH = 4
        private const val GAP = 4
        private const val SKIP = 1
        /** The score of a chunk beginning further than it may ([skip]). */
        private const val FAR = -1_000_000

        /** No mistake: Good; up to one in ten (at least one): Hard; more: Again. */
        fun ratingFor(words: Int, mistakes: Int): Rating = when {
            mistakes == 0 -> Rating.GOOD
            mistakes <= maxOf(1, words / 10) -> Rating.HARD
            else -> Rating.AGAIN
        }
    }
}
