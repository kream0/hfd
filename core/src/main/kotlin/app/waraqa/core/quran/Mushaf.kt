package app.waraqa.core.quran

import kotlinx.serialization.Serializable

/** The Madani muṣḥaf's lines, page by page (tools/mushaf/lines.py): see [Mushaf]. */
@Serializable
data class LinesFile(val source: String = "", val pages: List<List<String>>)

/**
 * What one line holds of āya [ref]: its words [from]…[to] (0-based, inclusive), where the āya's
 * end mark counts as one past its last word; [ends] when the mark is on this line. A line the
 * muṣḥaf begins with an āya's mark holds a piece of the mark alone ([from] = [to] = its words).
 */
data class Piece(val ref: AyahRef, val from: Int, val to: Int, val ends: Boolean)

/** A line of a page of the muṣḥaf. */
sealed interface MushafLine {
    /** Sūra [sura]'s name, where it begins. */
    data class Name(val sura: Int) : MushafLine

    /** Its basmala (not al-Fātiḥa's, its first āya; at-Tawba has none). */
    data class Basmala(val sura: Int) : MushafLine

    /** Words of one āya or more, as the muṣḥaf has them on that line. */
    data class Text(val pieces: List<Piece>) : MushafLine
}

/**
 * The Madani muṣḥaf's 604 pages as it sets them, line by line (15 lines; the first two pages, set
 * apart, 8): which words of Tanzil's text are on each line ([words] says what a word is).
 */
class Mushaf(file: LinesFile) {
    private class Start(val ref: AyahRef, val word: Int) : Comparable<Start> {
        override fun compareTo(other: Start): Int = compareValuesBy(this, other, { it.ref }, { it.word })
    }

    private val pages: List<List<Any>> = file.pages.map { lines ->
        lines.map { l ->
            when (l[0]) {
                'n' -> MushafLine.Name(l.substring(1).toInt())
                'b' -> MushafLine.Basmala(l.substring(1).toInt())
                else -> l.split(':').let { (s, a, w) -> Start(AyahRef(s.toInt(), a.toInt()), w.toInt() - 1) }
            }
        }
    }

    init {
        require(pages.size == Parts.PAGES) { "${pages.size} pages" }
        val starts = pages.flatten().filterIsInstance<Start>()
        require(starts.zipWithNext().all { (a, b) -> a < b }) { "lines out of order" }
    }

    /** Where the text line after page [page]'s line [index] begins (null: the Qur'an's end). */
    private fun nextStart(page: Int, index: Int): Start? {
        var p = page
        var i = index + 1
        while (p <= pages.size) {
            val lines = pages[p - 1]
            while (i < lines.size) {
                (lines[i] as? Start)?.let { return it }
                i++
            }
            p++
            i = 0
        }
        return null
    }

    /**
     * Page [page]'s lines. [words] is how many words āya [AyahRef] has ([Mushaf.words] of its
     * text), [ayas] how many āyāt a sūra has.
     */
    fun page(page: Int, words: (AyahRef) -> Int, ayas: (Int) -> Int): List<MushafLine> =
        pages[page - 1].mapIndexed { i, l ->
            when (l) {
                is MushafLine -> l
                is Start -> {
                    val end = nextStart(page, i)
                    val pieces = ArrayList<Piece>()
                    var ref = l.ref
                    var w = l.word
                    while (true) {
                        val n = words(ref)
                        val last = if (end != null && end.ref == ref) end.word - 1 else n
                        if (last >= w) pieces += Piece(ref, w, last, ends = last == n)
                        if (end != null && end.ref == ref) break
                        ref = if (ref.aya < ayas(ref.sura)) AyahRef(ref.sura, ref.aya + 1) else if (ref.sura < SURAS) AyahRef(ref.sura + 1, 1) else break
                        w = 0
                        if (end != null && end.ref == ref && end.word == 0) break
                    }
                    MushafLine.Text(pieces)
                }
                else -> error("line $l")
            }
        }

    companion object {
        private const val SURAS = 114

        private fun isLetter(c: Char): Boolean = c in '\u0621'..'\u064A' || c in '\u0671'..'\u06D3'

        /**
         * An āya's words as the muṣḥaf's lines count them: each space-separated token holding a
         * letter, with the signs standing alone next to it (a pause mark after it, ۞ before the
         * first), as the characters of [text] they take.
         */
        fun words(text: String): List<IntRange> {
            val tokens = ArrayList<IntRange>()
            var start = 0
            while (start <= text.length) {
                val end = text.indexOf(' ', start).let { if (it < 0) text.length else it }
                if (end > start) tokens += start until end
                start = end + 1
            }
            val out = ArrayList<IntRange>()
            var lead: Int? = null
            for (t in tokens) {
                val word = (t.first..t.last).any { isLetter(text[it]) }
                when {
                    word -> { out += (lead ?: t.first) until t.last + 1; lead = null }
                    out.isEmpty() -> if (lead == null) lead = t.first
                    else -> out[out.size - 1] = out.last().first until t.last + 1
                }
            }
            return out
        }
    }
}
