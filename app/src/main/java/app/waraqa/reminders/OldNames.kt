package app.waraqa.reminders

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters

/**
 * The reminders planned before 3.0.1 name their workers by the package the code had then
 * (`app.hfd`): WorkManager keeps those names on the phone, and an update doesn't change them.
 */
object OldNames : WorkerFactory() {
    override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker? =
        when (workerClassName) {
            "app.hfd.reminders.ReminderWorker" -> ReminderWorker(appContext, workerParameters)
            "app.hfd.reminders.PlannerWorker" -> PlannerWorker(appContext, workerParameters)
            else -> null // by its class, as WorkManager does
        }
}
