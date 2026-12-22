package app.waraqa.core.quran

import app.waraqa.core.fadail.AyahRange
import kotlinx.serialization.Serializable

/**
 * Where each juzʾ, each quarter of a ḥizb and each page of the Madani muṣḥaf begins ([sūra, āya]),
 * from Tanzil's quran-data.xml (tools/fetch-data.sh).
 */
@Serializable
data class PartsFile(
    val schema: Int = 1,
    val source: String = "",
    val juz: List<List<Int>>,
    val quarters: List<List<Int>>,
    val pages: List<List<Int>> = emptyList(),
)

/**
 * The muṣḥaf's division for reading: 30 ajzāʾ, each of two aḥzāb (60), each of four quarters
 * (240). A part runs from its first āya to the one before the next part's.
 */
class Parts(file: PartsFile) {
    /** First āya of juzʾ 1…30. */
    val juz: List<AyahRef> = file.juz.map { AyahRef(it[0], it[1]) }
    /** First āya of each quarter of a ḥizb, 1…240. */
    val quarters: List<AyahRef> = file.quarters.map { AyahRef(it[0], it[1]) }
    /** First āya of ḥizb 1…60. */
    val hizb: List<AyahRef> = quarters.filterIndexed { i, _ -> i % QUARTERS == 0 }
    /** First āya of page 1…604 of the Madani muṣḥaf (four ajzāʾ begin inside a page: 3:93, 5:82, 9:93, 46:1). */
    val pages: List<AyahRef> = file.pages.map { AyahRef(it[0], it[1]) }

    init {
        require(juz.size == JUZ && quarters.size == JUZ * 2 * QUARTERS) { "${juz.size} ajzāʾ, ${quarters.size} quarters" }
        require(juz == hizb.filterIndexed { i, _ -> i % 2 == 0 }) { "a juzʾ is two aḥzāb" }
        require(quarters.zipWithNext().all { (a, b) -> a < b }) { "quarters out of order" }
        require(pages.isEmpty() || pages.size == PAGES) { "${pages.size} pages" }
        require(pages.zipWithNext().all { (a, b) -> a < b }) { "pages out of order" }
    }

    private fun partOf(starts: List<AyahRef>, ref: AyahRef): Int {
        val i = starts.binarySearch(ref)
        return if (i >= 0) i + 1 else -i - 1
    }

    /** The juzʾ (1…30) āya [ref] is in. */
    fun juzOf(ref: AyahRef): Int = partOf(juz, ref)

    /** The ḥizb (1…60) āya [ref] is in. */
    fun hizbOf(ref: AyahRef): Int = partOf(hizb, ref)

    /** The juzʾ that begins at [ref], if one does. */
    fun juzAt(ref: AyahRef): Int? = juz.binarySearch(ref).takeIf { it >= 0 }?.plus(1)

    /** The ḥizb that begins at [ref], if one does. */
    fun hizbAt(ref: AyahRef): Int? = hizb.binarySearch(ref).takeIf { it >= 0 }?.plus(1)

    /** The page (1…604) āya [ref] is on. */
    fun pageOf(ref: AyahRef): Int = partOf(pages, ref)

    /**
     * What page [page] holds, sūra by sūra: from its first āya to the one before the next page's
     * ([ayas]: a sūra's number of āyāt).
     */
    fun page(page: Int, ayas: (Int) -> Int): List<AyahRange> {
        val first = pages[page - 1]
        val next = pages.getOrNull(page)
        val last = when {
            next == null -> AyahRef(SURAS, ayas(SURAS))
            next.aya > 1 -> AyahRef(next.sura, next.aya - 1)
            else -> AyahRef(next.sura - 1, ayas(next.sura - 1))
        }
        return (first.sura..last.sura).map { s ->
            AyahRange(s, if (s == first.sura) first.aya else 1, if (s == last.sura) last.aya else ayas(s))
        }
    }

    /** The pages sūra [sura] is on, each with what of the sūra it holds. */
    fun pagesOf(sura: Int, ayas: (Int) -> Int): List<Pair<Int, AyahRange>> {
        val from = pageOf(AyahRef(sura, 1))
        val to = pageOf(AyahRef(sura, ayas(sura)))
        return (from..to).map { p -> p to page(p, ayas).first { it.sura == sura } }
    }

    companion object {
        const val JUZ = 30
        const val HIZB = 60
        const val QUARTERS = 4
        const val PAGES = 604
        private const val SURAS = 114
    }
}
