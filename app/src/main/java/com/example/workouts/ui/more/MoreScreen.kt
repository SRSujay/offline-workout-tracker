package com.example.workouts.ui.more

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.workouts.data.Backup
import com.example.workouts.data.BackupJson
import com.example.workouts.data.ThemeMode
import com.example.workouts.ui.app
import com.example.workouts.ui.components.Eyebrow
import com.example.workouts.ui.components.GlassIconButton
import com.example.workouts.ui.components.GlassPanel
import com.example.workouts.ui.components.Hairline
import com.example.workouts.ui.theme.DayLights
import com.example.workouts.ui.theme.LitSurface
import com.example.workouts.ui.theme.LocalPalette
import com.example.workouts.ui.theme.glass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A decade of 6 workouts a week is well under 1 MB; anything near this is not a real backup. */
private const val MAX_IMPORT_BYTES = 10L * 1024 * 1024

@Composable
fun MoreScreen(onBack: () -> Unit) {
    val application = app()
    val repo = application.repository
    val settings = application.settings
    val autoBackup = application.autoBackup
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val p = LocalPalette.current
    val theme by settings.theme.collectAsStateWithLifecycle()
    val folder by settings.backupFolder.collectAsStateWithLifecycle()
    val lastBackup by settings.lastBackupAt.collectAsStateWithLifecycle()
    var pendingImport by remember { mutableStateOf<Backup?>(null) }
    var confirmUndo by remember { mutableStateOf(false) }
    var undoAvailable by remember { mutableStateOf(repo.latestSafetyCopy() != null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val r = runCatching {
                val json = withContext(Dispatchers.IO) { BackupJson.encodeToString(Backup.serializer(), repo.exportBackup()) }
                withContext(Dispatchers.IO + NonCancellable) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray()) } ?: error("Could not open file")
                }
            }
            snackbar.showSnackbar(r.fold({ "Backup saved" }, { "Export failed: ${it.message}" }))
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val buf = ByteArrayOutputStream(); val chunk = ByteArray(64 * 1024); var total = 0L
                        while (true) {
                            val n = input.read(chunk); if (n < 0) break
                            total += n; if (total > MAX_IMPORT_BYTES) error("File is larger than 10 MB")
                            buf.write(chunk, 0, n)
                        }
                        buf.toByteArray()
                    } ?: error("Could not read file")
                    BackupJson.decodeFromString(Backup.serializer(), bytes.decodeToString()).also { repo.validateBackup(it) }
                }
            }
            r.fold({ pendingImport = it }, { snackbar.showSnackbar("That file is not a Workouts backup: ${it.message}") })
        }
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
        settings.setBackupFolder(uri)
        scope.launch {
            val r = autoBackup.run(uri)
            snackbar.showSnackbar(r.fold({ "Backup folder set and written" }, { "Could not write there: ${it.message}" }))
        }
    }

    LitSurface(DayLights.neutral) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
                .padding(horizontal = 22.dp).padding(top = 14.dp, bottom = 60.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
            }
            Spacer(Modifier.height(44.dp))
            Text("More", style = MaterialTheme.typography.displayMedium, color = p.text)

            Spacer(Modifier.height(34.dp))
            Eyebrow("Appearance")
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().glass(16.dp, p).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark").forEach { (m, label) ->
                    val selected = theme == m
                    Box(
                        Modifier.weight(1f).height(40.dp).background(if (selected) p.pill else Color.Transparent, CircleShape).clickable { settings.setTheme(m) },
                        contentAlignment = Alignment.Center,
                    ) { Text(label, style = MaterialTheme.typography.bodyMedium, color = if (selected) p.onPill else p.text) }
                }
            }

            Spacer(Modifier.height(30.dp))
            Eyebrow("Backup folder")
            Spacer(Modifier.height(10.dp))
            GlassPanel(radius = 22.dp, padding = 0.dp) {
                val name = folder?.let { runCatching { DocumentFile.fromTreeUri(context, it)?.name }.getOrNull() }
                SettingRow(
                    title = if (folder == null) "Choose a folder" else (name ?: "Folder"),
                    detail = if (folder == null) "Pick a Google Drive folder and every finished session is written there, in this app's format and in your Keep note style, plus a dated copy a day you can go back to."
                    else "Written after every session" + (if (lastBackup > 0) " · last " + Instant.ofEpochMilli(lastBackup).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, HH:mm")) else ""),
                    action = if (folder == null) "Choose" else "Change",
                ) { folderLauncher.launch(null) }
                if (folder != null) {
                    Hairline(Modifier.padding(horizontal = 18.dp))
                    SettingRow("Back up now", "Writes Workouts backup.json, Keep/*.md and today's copy in History", "Run") {
                        scope.launch { val r = autoBackup.runIfConfigured(); snackbar.showSnackbar(r.fold({ "Written" }, { "Failed: ${it.message}" })) }
                    }
                    Hairline(Modifier.padding(horizontal = 18.dp))
                    SettingRow("Stop backing up", "The folder keeps what is already there", "Stop") { settings.setBackupFolder(null) }
                }
            }

            Spacer(Modifier.height(30.dp))
            Eyebrow("Your data")
            Spacer(Modifier.height(10.dp))
            GlassPanel(radius = 22.dp, padding = 0.dp) {
                SettingRow("Export backup", "One readable JSON file", "Export") { exportLauncher.launch("workouts-${LocalDate.now()}.json") }
                Hairline(Modifier.padding(horizontal = 18.dp))
                SettingRow("Restore from backup", "Add the days you're missing, or replace everything", "Restore") { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                if (undoAvailable) {
                    Hairline(Modifier.padding(horizontal = 18.dp))
                    SettingRow("Undo last restore", "Back to the data before the last restore", "Undo") { confirmUndo = true }
                }
            }

            Spacer(Modifier.height(30.dp))
            Text(
                "Everything stays on this phone. No account, no cloud, and the app has no permission to use the internet. The backup folder is written by Android on your behalf.",
                style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }

    pendingImport?.let { backup ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Restore ${backup.sessions.size} sessions?") },
            text = { Text("Exported ${backup.exportedAt.take(10)}, ${backup.sets.size} sets.\n\nAdd puts in the days this phone doesn't have yet and keeps everything else. Replace wipes this phone first. Either can be undone.") },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        pendingImport = null
                        scope.launch {
                            val r = runCatching { withContext(Dispatchers.IO + NonCancellable) { repo.mergeBackup(backup) } }
                            undoAvailable = repo.latestSafetyCopy() != null
                            snackbar.showSnackbar(r.fold({ "Added ${it.added} days" + (if (it.skipped > 0) ", ${it.skipped} already here" else "") }, { "Restore failed: ${it.message}" }))
                        }
                    }) { Text("Add") }
                    TextButton(onClick = {
                        pendingImport = null
                        scope.launch {
                            val r = runCatching { withContext(Dispatchers.IO + NonCancellable) { repo.importBackup(backup) } }
                            undoAvailable = repo.latestSafetyCopy() != null
                            snackbar.showSnackbar(r.fold({ "Restored" }, { "Restore failed: ${it.message}" }))
                        }
                    }) { Text("Replace") }
                }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } },
        )
    }
    if (confirmUndo) {
        AlertDialog(
            onDismissRequest = { confirmUndo = false },
            title = { Text("Undo last restore?") },
            text = { Text("Your data goes back to exactly what it was before the last restore. Anything logged since then is lost.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmUndo = false
                    scope.launch {
                        val r = runCatching { withContext(Dispatchers.IO + NonCancellable) { repo.undoLastRestore() } }
                        undoAvailable = repo.latestSafetyCopy() != null
                        snackbar.showSnackbar(r.fold({ "Restore undone" }, { "Undo failed: ${it.message}" }))
                    }
                }) { Text("Undo") }
            },
            dismissButton = { TextButton(onClick = { confirmUndo = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SettingRow(title: String, detail: String, action: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = p.text)
            Spacer(Modifier.height(3.dp))
            Text(detail, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
        Spacer(Modifier.size(12.dp))
        Text(action, style = MaterialTheme.typography.titleMedium, color = p.text)
    }
}
