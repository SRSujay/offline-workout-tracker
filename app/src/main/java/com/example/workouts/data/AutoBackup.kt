package com.example.workouts.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Writes the user's data into a folder they chose (for example a Google Drive folder, which the
 * Drive app then syncs). The app itself still has no network permission: the folder is reached
 * through Android's Storage Access Framework and the syncing is done by whatever app owns it.
 *
 * Files written:
 *   Workouts backup.json              the full backup, replaced in place, restorable from the app
 *   Keep/<Muscle group>.md            the same data in the Google Keep note style, replaced in place
 *   History/Workouts YYYY-MM-DD.json  a dated copy of the backup, one per day it was written
 *
 * The live file mirrors the phone, so a mistake on the phone reaches it on the next write. The
 * dated copies are what guard against that: the last [DAILY_KEPT] days are kept, and beyond
 * that the last copy of every month is kept for good. Any of them restores from More.
 */
class AutoBackup(private val context: Context, private val repo: WorkoutRepository, private val settings: Settings) {

    companion object {
        const val DAILY_KEPT = 60
        private val DATED = Regex("""Workouts (\d{4}-\d{2}-\d{2})\.json""")
    }

    suspend fun runIfConfigured(): Result<Unit> {
        val tree = settings.backupFolder.value ?: return Result.success(Unit)
        return run(tree)
    }

    suspend fun run(tree: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val root = DocumentFile.fromTreeUri(context, tree) ?: error("Folder is no longer available")
            require(root.canWrite()) { "No permission to write to the folder" }
            val json = BackupJson.encodeToString(Backup.serializer(), repo.exportBackup())
            writeText(root, "Workouts backup.json", "application/json", json)
            val keepDir = root.findFile("Keep")?.takeIf { it.isDirectory } ?: root.createDirectory("Keep")
                ?: error("Could not create the Keep folder")
            repo.keepStyleNotes().forEach { (group, text) ->
                writeText(keepDir, "$group.md", "text/markdown", text)
            }
            val history = root.findFile("History")?.takeIf { it.isDirectory } ?: root.createDirectory("History")
                ?: error("Could not create the History folder")
            writeText(history, "Workouts ${LocalDate.now()}.json", "application/json", json)
            prune(history)
            settings.markBackup(System.currentTimeMillis())
        }
    }

    /** Keeps every dated copy from the last [DAILY_KEPT] days and the last one of each older month. */
    private fun prune(history: DocumentFile) {
        val dated = history.listFiles().mapNotNull { f ->
            val m = DATED.matchEntire(f.name ?: return@mapNotNull null) ?: return@mapNotNull null
            val d = runCatching { LocalDate.parse(m.groupValues[1]) }.getOrNull() ?: return@mapNotNull null
            d to f
        }
        val cutoff = LocalDate.now().minusDays(DAILY_KEPT.toLong())
        dated.filter { (d, _) -> d.isBefore(cutoff) }
            .groupBy { (d, _) -> d.year * 12 + d.monthValue }
            .values.forEach { month -> month.sortedByDescending { it.first }.drop(1).forEach { (_, f) -> f.delete() } }
    }

    private fun writeText(dir: DocumentFile, name: String, mime: String, text: String) {
        val file = dir.findFile(name) ?: dir.createFile(mime, name) ?: error("Could not create $name")
        context.contentResolver.openOutputStream(file.uri, "wt")?.use { it.write(text.toByteArray()) }
            ?: error("Could not open $name")
    }
}
