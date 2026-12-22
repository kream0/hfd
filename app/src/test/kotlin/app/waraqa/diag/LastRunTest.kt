package app.waraqa.diag

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What is kept of Android's traces of a run that ended badly. */
class LastRunTest {
    private fun message(write: ByteArrayOutputStream.() -> Unit) = ByteArrayOutputStream().apply(write).toByteArray()
    private fun ByteArrayOutputStream.varint(v: Long) {
        var x = v
        while (x and 0x7fL.inv() != 0L) {
            write(((x and 0x7f) or 0x80).toInt())
            x = x ushr 7
        }
        write(x.toInt())
    }
    private fun ByteArrayOutputStream.number(field: Int, v: Long) { varint((field shl 3).toLong()); varint(v) }
    private fun ByteArrayOutputStream.bytes(field: Int, b: ByteArray) { varint((field shl 3 or 2).toLong()); varint(b.size.toLong()); write(b) }
    private fun ByteArrayOutputStream.text(field: Int, s: String) = bytes(field, s.toByteArray())
    private fun frame(at: Long, function: String, file: String) = message { number(1, at); number(2, -1L); text(4, function); text(6, file) }
    private fun thread(id: Long, vararg frames: ByteArray) = message { number(1, id); bytes(2, message { number(1, id); text(2, "name"); frames.forEach { bytes(4, it) } }) }

    @Test
    fun aNativeCrashSaysItsSignalAndItsOwnThreadsFrames() {
        val tombstone = message {
            number(5, 4000)
            number(6, 4012)
            text(9, "app.hfd")
            bytes(10, message { number(1, 11); text(2, "SIGSEGV"); number(3, 1); text(4, "SEGV_MAPERR") })
            bytes(16, thread(4000, frame(1, "epoll_wait", "/apex/libc.so")))
            bytes(16, thread(4012, frame(0x1f40, "draw(Canvas*)", "/system/lib64/libhwui.so"), frame(0xbeef, "", "/vendor/lib64/egl/libGLESv2_adreno.so")))
            bytes(18, message { text(1, "the phone's log") })
        }
        assertEquals("SIGSEGV SEGV_MAPERR < libhwui.so:draw(Canvas*) < libGLESv2_adreno.so:0xbeef", Tombstone.summary(tombstone))
    }

    @Test
    fun whatIsntATombstoneSaysNothing() {
        assertNull(Tombstone.summary(ByteArray(0)))
        assertNull(Tombstone.summary(ByteArray(40) { -1 }))
    }

    @Test
    fun aFreezeSaysWhereTheMainThreadWas() {
        val trace = """
            ----- pid 5 at 2026-12-22 -----

            "Signal Catcher" daemon prio=10 tid=6 Runnable
              at not.this.one(X.java:1)

            "main" prio=5 tid=1 Native
              | group="main" sCount=1
              native: #00 pc 000000000009fb9c  /apex/com.android.runtime/lib64/bionic/libc.so (syscall+28)
              at android.graphics.HardwareRenderer.nSyncAndDrawFrame(Native method)
              at android.view.ViewRootImpl.draw(ViewRootImpl.java:5000)

            "other" prio=5 tid=2 Waiting
              at nor.this(Y.java:1)
        """.trimIndent()
        assertEquals(
            "#00 /apex/com.android.runtime/lib64/bionic/libc.so (syscall+28) < android.graphics.HardwareRenderer.nSyncAndDrawFrame(Native method) < android.view.ViewRootImpl.draw(ViewRootImpl.java:5000)",
            LastRun.mainThread(trace.lineSequence()),
        )
    }
}
