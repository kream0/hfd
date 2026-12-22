package app.waraqa.data

import android.content.Context
import android.net.Uri
import app.waraqa.Graph
import app.waraqa.core.WaraqaJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.IOException

/** A manual backup: the whole event log plus settings and chosen ranges. */
@Serializable
data class BackupFile(
    val schema: Int = SCHEMA,
    val app: String = APP,
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: AppSettings? = null,
    val ranges: Map<String, SubRange> = emptyMap(),
    /** Lines of progress/events.jsonl, verbatim. */
    val events: List<String> = emptyList(),
    /** Āyāt marked in the Qur'an section's reading view. */
    val favorites: List<Favorite> = emptyList(),
) {
    /** Made by this app, whatever it was called then. */
    val ours: Boolean get() = app == APP || app == OLD_APP

    companion object {
        const val SCHEMA = 1
        const val APP = "waraqa"
        /** What backups said before 3.0.1. */
        const val OLD_APP = "hfd"
    }
}

object Backup {
    fun fileName(): String = "waraqa-backup-${java.time.LocalDate.now()}.json"

    suspend fun export(context: Context, uri: Uri) {
        val file = BackupFile(
            settings = Graph.settings.current,
            ranges = Graph.ranges.ranges.value,
            events = Graph.progress.logLines(),
            favorites = Graph.favorites.list.value,
        )
        withContext(Dispatchers.IO) {
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Can't write there")
            out.use { it.write(WaraqaJson.encodeToString(BackupFile.serializer(), file).toByteArray()) }
        }
    }

    /** Merges a backup into the phone's progress; returns how many new events it brought. */
    suspend fun import(context: Context, uri: Uri): Int {
        val text = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                ?: throw IOException("Can't read the file")
        }
        val file = WaraqaJson.decodeFromString(BackupFile.serializer(), text)
        if (!file.ours) throw IOException("Not a Waraqa backup")
        if (file.schema > BackupFile.SCHEMA) throw IOException("Made by a newer version of Waraqa")
        val added = Graph.progress.importLines(file.events)
        file.ranges.forEach { (id, r) -> Graph.ranges.set(id, r) }
        file.settings?.let { Graph.settings.restore(it) }
        Graph.favorites.merge(file.favorites)
        return added
    }
}
