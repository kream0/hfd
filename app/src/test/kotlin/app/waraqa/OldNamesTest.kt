package app.waraqa

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.CoroutineWorker
import androidx.work.testing.TestListenableWorkerBuilder
import app.waraqa.core.WaraqaJson
import app.waraqa.data.BackupFile
import app.waraqa.reminders.OldNames
import app.waraqa.reminders.PlannerWorker
import app.waraqa.reminders.ReminderWorker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a phone holds from before 3.0.1, when the code was `app.hfd`, still finds its way. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OldNamesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun theHomeScreensIconStillOpensTheApp() {
        val pm = context.packageManager
        val launcher = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0)
        assertEquals(listOf("app.hfd.MainActivity"), launcher.map { it.activityInfo.name })
        assertEquals("app.waraqa.MainActivity", pm.getActivityInfo(ComponentName(context, "app.hfd.MainActivity"), 0).targetActivity)
    }

    @Test
    fun theRemindersPlannedBeforeStillHaveTheirWorkers() {
        fun made(name: String) = TestListenableWorkerBuilder.from(context, CoroutineWorker::class.java)
            .setWorkerFactory(object : androidx.work.WorkerFactory() {
                override fun createWorker(appContext: Context, workerClassName: String, workerParameters: androidx.work.WorkerParameters) =
                    OldNames.createWorker(appContext, name, workerParameters)
            }).build()
        assertTrue(made("app.hfd.reminders.ReminderWorker") is ReminderWorker)
        assertTrue(made("app.hfd.reminders.PlannerWorker") is PlannerWorker)
        assertTrue((context.applicationContext as WaraqaApp).workManagerConfiguration.workerFactory === OldNames)
    }

    @Test
    fun aBackupMadeBeforeIsStillRead() {
        val old = WaraqaJson.decodeFromString(BackupFile.serializer(), """{"schema":1,"app":"hfd","exportedAt":1}""")
        assertTrue(old.ours)
        assertTrue(BackupFile().ours)
        assertEquals("waraqa", BackupFile().app)
        assertTrue(!BackupFile(app = "other").ours)
    }
}
