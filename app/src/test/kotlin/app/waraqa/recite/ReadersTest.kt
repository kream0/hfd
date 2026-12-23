package app.waraqa.recite

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The recogniser kept from one Recite session to the next ([Readers]). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReadersTest {
    private val none = { ReciteModels(null, null) }

    /** What was handed to the reading thread is done. */
    private fun settled() = runBlocking(Readers.thread) { }

    private fun forget() {
        Readers.trim()
        settled()
    }

    /** As if [reader] had loaded what [models] name (no model here to load). */
    private fun loaded(reader: SpeechReader, models: () -> ReciteModels = none) = reader.also { it.readsWith = Readers.key(models()) }

    @Test
    fun theNextSessionReadsWithTheSameRecogniser() {
        val first = loaded(Readers.take(none))
        Readers.release(first)
        val second = Readers.take(none)
        assertSame("the model is not loaded again", first, second)
        Readers.release(second)
        forget()
    }

    @Test
    fun anotherChoiceOfModelIsAnotherRecogniser() {
        val first = loaded(Readers.take(none))
        Readers.release(first)
        val file = File("another.onnx")
        val second = Readers.take { ReciteModels(file, null) }
        assertNotSame(first, second)
        settled()
        assertNull("the one before was freed", first.readsWith)
        Readers.release(second)
        forget()
    }

    @Test
    fun aRecogniserThatLoadedNothingIsNotKept() {
        // (A session that never listened; or the CTC model was downloaded while it was open: the next one loads afresh.)
        val first = Readers.take(none)
        Readers.release(first)
        assertNotSame(first, Readers.take(none).also(Readers::release))
        forget()
    }

    @Test
    fun shortOfMemoryTheModelGoesUnlessASessionReads() {
        val reading = loaded(Readers.take(none))
        // A session is open: Android asking for memory takes nothing from it.
        forget()
        assertSame(reading, Readers.take(none))
        Readers.release(reading)
        Readers.release(reading)
        // None is: the model goes, and the next session loads it again.
        forget()
        assertNull(reading.readsWith)
        val next = Readers.take(none)
        assertNotSame(reading, next)
        Readers.release(next)
        forget()
    }

    @Test
    fun theModelStaysLongerWhereThereIsRoom() {
        // The owner's phone (12 GB), a phone sold with 4 GB, and one Android calls low on memory.
        assertEquals(120_000L, Readers.roomFor(11_600_000_000L, lowRam = false))
        assertEquals(10_000L, Readers.roomFor(3_700_000_000L, lowRam = false))
        assertEquals(10_000L, Readers.roomFor(7_600_000_000L, lowRam = true))
    }
}
