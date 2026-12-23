package app.waraqa.recite

import org.junit.Assert.assertEquals
import org.junit.Test

/** How many threads the CTC model reads with, by the fast cores they are kept on ([CtcEngine.threads]). */
class ThreadsTest {
    @Test
    fun aThreadForEachFastCoreButOne() {
        // The owner's phone: one prime core and four fast ones (three small).
        assertEquals(4, CtcEngine.threads(pinned = 5))
        assertEquals(3, CtcEngine.threads(pinned = 4))
        assertEquals(4, CtcEngine.threads(pinned = 8))
        // Two fast cores and six small (many mid-range phones of some years ago): both, as before.
        assertEquals(2, CtcEngine.threads(pinned = 2))
        assertEquals(2, CtcEngine.threads(pinned = 3))
    }

    @Test
    fun twoWhereNothingIsKeptOnFastCores() {
        assertEquals(2, CtcEngine.threads(pinned = 0))
    }
}
