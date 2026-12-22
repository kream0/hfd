package app.waraqa.core.quran

import app.waraqa.core.Assets
import app.waraqa.core.WaraqaJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MushafTest {
    private val mushaf = Mushaf(WaraqaJson.decodeFromString(LinesFile.serializer(), Assets.file("quran/lines.json").readText()))
    private val parts = Parts(WaraqaJson.decodeFromString(PartsFile.serializer(), Assets.file("quran/parts.json").readText()))
    private val counts = Assets.suras.associate { it.index to it.ayas }
    private val words = { ref: AyahRef -> Mushaf.words(Assets.quran.text(ref)!!).size }
    private val page = { p: Int -> mushaf.page(p, words) { counts.getValue(it) } }

    /** Every word of the text on one line, once, in order; each āya's end mark after its last word; each page where Tanzil has it. */
    @Test
    fun theLinesHoldTheWholeTextOnce() {
        val placed = ArrayList<Pair<AyahRef, Int>>()
        val ended = ArrayList<AyahRef>()
        for (p in 1..Parts.PAGES) {
            val lines = page(p)
            assertEquals("page $p", if (p <= 2) 8 else 15, lines.size)
            val text = lines.filterIsInstance<MushafLine.Text>()
            assertEquals("page $p begins", parts.pages[p - 1], text.first().pieces.first().ref)
            for (line in text) {
                assertTrue("page $p: an empty line", line.pieces.isNotEmpty())
                for (piece in line.pieces) {
                    for (w in piece.from..minOf(piece.to, words(piece.ref) - 1)) placed += piece.ref to w
                    if (piece.ends) ended += piece.ref
                }
            }
        }
        val all = Assets.suras.flatMap { s -> (1..s.ayas).map { AyahRef(s.index, it) } }
        assertEquals(all.flatMap { ref -> (0 until words(ref)).map { ref to it } }, placed)
        assertEquals(all, ended)
    }

    /** An āya's end mark where the muṣḥaf has it, sometimes at the start of the next line (2:30's, page 6). */
    @Test
    fun aMarkCanBeginALine() {
        val text = (1..Parts.PAGES).flatMap { page(it) }.filterIsInstance<MushafLine.Text>()
        val marks = text.withIndex().filter { (_, l) -> l.pieces.first().let { it.from == words(it.ref) } }
        assertEquals(566, marks.size)
        for ((i, l) in marks) {
            val ref = l.pieces.first().ref
            assertEquals(Piece(ref, words(ref), words(ref), ends = true), l.pieces.first())
            val before = text[i - 1].pieces.last()
            assertEquals(ref, before.ref)
            assertEquals(false, before.ends)
        }
        assertTrue(page(6).filterIsInstance<MushafLine.Text>().any { it.pieces.first().ref == AyahRef(2, 30) && it.pieces.first().ends })
    }

    /** A sūra's name and basmala on the lines before it (al-Fātiḥa's basmala is its first āya, at-Tawba has none). */
    @Test
    fun eachSuraBeginsUnderItsName() {
        val lines = (1..Parts.PAGES).flatMap { page(it) }
        for ((i, line) in lines.withIndex()) {
            val first = (line as? MushafLine.Text)?.pieces?.firstOrNull { it.ref.aya == 1 && it.from == 0 } ?: continue
            val s = first.ref.sura
            if (line.pieces.first() != first) error("sūra $s begins inside a line")
            if (s == 1 || s == 9) assertEquals(MushafLine.Name(s), lines[i - 1])
            else assertEquals(listOf(MushafLine.Name(s), MushafLine.Basmala(s)), lines.subList(i - 2, i))
        }
        assertEquals(114, lines.count { it is MushafLine.Name })
        assertEquals(112, lines.count { it is MushafLine.Basmala })
        // Al-Nisāʾ's name ends page 76, its basmala begins page 77.
        assertEquals(MushafLine.Name(4), page(76).last())
        assertEquals(MushafLine.Basmala(4), page(77).first())
    }

    @Test
    fun aWordKeepsTheSignsStandingAloneBesideIt() {
        val t = "ذَٰلِكَ ٱلْكِتَٰبُ لَا رَيْبَ ۛ فِيهِ ۛ هُدًى"
        assertEquals(listOf("ذَٰلِكَ", "ٱلْكِتَٰبُ", "لَا", "رَيْبَ ۛ", "فِيهِ ۛ", "هُدًى"), Mushaf.words(t).map { t.substring(it.first, it.last + 1) })
        val q = "۞ إِنَّ ٱللَّهَ"
        assertEquals(listOf("۞ إِنَّ", "ٱللَّهَ"), Mushaf.words(q).map { q.substring(it.first, it.last + 1) })
    }
}
