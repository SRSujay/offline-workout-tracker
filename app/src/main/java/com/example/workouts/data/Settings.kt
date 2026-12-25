package com.example.workouts.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Tiny, app-private preferences. Nothing here is sensitive, but it is still local only. */
class Settings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(ThemeMode.valueOf(prefs.getString("theme", ThemeMode.SYSTEM.name)!!))
    val theme: StateFlow<ThemeMode> = _theme
    fun setTheme(mode: ThemeMode) { prefs.edit().putString("theme", mode.name).apply(); _theme.value = mode }

    private val _backupFolder = MutableStateFlow(prefs.getString("backupTree", null)?.let(Uri::parse))
    val backupFolder: StateFlow<Uri?> = _backupFolder
    fun setBackupFolder(uri: Uri?) {
        prefs.edit().apply { if (uri == null) remove("backupTree") else putString("backupTree", uri.toString()) }.apply()
        _backupFolder.value = uri
    }

    private val _lastBackupAt = MutableStateFlow(prefs.getLong("lastBackupAt", 0L))
    val lastBackupAt: StateFlow<Long> = _lastBackupAt
    fun markBackup(at: Long) { prefs.edit().putLong("lastBackupAt", at).apply(); _lastBackupAt.value = at }
}
