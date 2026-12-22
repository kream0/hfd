package app.waraqa.diag

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.waraqa.data.AppSettings
import app.waraqa.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Collections

/** Nothing leaves the phone before the person said yes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ConsentTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun whatWasOnWithoutAWordIsAskedAgain() {
        // As 3.0.2 left it: every setting saved, this one on by default.
        app.getSharedPreferences(Settings.PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("sendDiagnostics", true).putBoolean("sendRecordings", false).putInt("defaults", 3).commit()
        val settings = Settings(app)
        assertFalse(settings.current.sendDiagnostics)
        assertFalse(settings.current.diagnosticsAsked)

        settings.update { it.copy(sendDiagnostics = true, diagnosticsAsked = true) }
        assertTrue("the answer is kept", Settings(app).current.sendDiagnostics)
    }

    @Test
    fun aBackupDoesNotAnswerForThisPhone() {
        val settings = Settings(app)
        settings.update { it.copy(sendDiagnostics = false, diagnosticsAsked = true) }
        settings.restore(AppSettings(sendDiagnostics = true, sendRecordings = true, arabicSize = 32))
        assertEquals(32, settings.current.arabicSize)
        assertFalse(settings.current.sendDiagnostics)
        assertFalse(settings.current.sendRecordings)
        assertTrue(settings.current.diagnosticsAsked)
    }

    @Test
    fun nothingIsSentBeforeTheAnswer() {
        val sent = Collections.synchronizedList(ArrayList<String>())
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            sent += Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body("".toResponseBody()).build()
        }.build()
        var answer: Boolean? = null
        val job = Job()
        Diag.start(app, client, CoroutineScope(job)) { answer }
        job.cancel()
        Diag.log("before", "n" to 1)
        Diag.flush()
        Diag.attach("clip", FloatArray(1_600), allowed = true)
        assertEquals("before the answer", emptyList<String>(), sent.toList())

        answer = false
        Diag.log("refused")
        Diag.flush()
        Diag.attach("clip", FloatArray(1_600), allowed = true)
        assertEquals("refused", emptyList<String>(), sent.toList())

        // Changed their mind, in the settings: from then on, not what was refused.
        answer = true
        Diag.log("agreed")
        Diag.flush()
        assertTrue(sent.toString(), sent.size == 1 && "\"agreed\"" in sent[0])
        assertFalse(sent.toString(), "\"before\"" in sent[0] || "\"refused\"" in sent[0])
    }
}
