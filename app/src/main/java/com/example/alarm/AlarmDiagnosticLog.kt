package com.example.alarm

import android.content.Context
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight, zero-dependency Device-Protected diagnostic ledger recording the last 25 real
 * alarm delivery attempts (delay, freshness decision, ringer mode, alarm volume, playback/FGS
 * outcome, and any caught exception) so real-device OEM issues are immediately inspectable.
 */
object AlarmDiagnosticLog {

    private const val PREFS_NAME = "vakit_alarm_diagnostic_log"
    private const val KEY_ENTRIES = "entries_packed"
    private const val MAX_ENTRIES = 25
    private const val SEPARATOR = "\n"

    private val lock = Any()

    private fun safePrefs(context: Context) = runCatching {
        val appCtx = context.applicationContext
        val storageCtx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { appCtx.createDeviceProtectedStorageContext() }.getOrDefault(appCtx)
        } else {
            appCtx
        }
        storageCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }.getOrNull()

    fun record(context: Context, summary: String) {
        synchronized(lock) {
            val prefs = safePrefs(context) ?: return
            val stamp = SimpleDateFormat("dd.MM HH:mm:ss", Locale.US).format(Date())
            val cleanSummary = summary.replace('\n', ' ').trim()
            val entry = "$stamp · $cleanSummary"
            val existing = prefs.getString(KEY_ENTRIES, "")
                .orEmpty()
                .split(SEPARATOR)
                .filter { it.isNotBlank() }
            val updated = (listOf(entry) + existing).take(MAX_ENTRIES)
            prefs.edit().putString(KEY_ENTRIES, updated.joinToString(SEPARATOR)).apply()
        }
    }

    fun readRecent(context: Context, limit: Int = 10): List<String> {
        synchronized(lock) {
            val prefs = safePrefs(context) ?: return emptyList()
            return prefs.getString(KEY_ENTRIES, "")
                .orEmpty()
                .split(SEPARATOR)
                .filter { it.isNotBlank() }
                .take(limit)
        }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            safePrefs(context)?.edit()?.remove(KEY_ENTRIES)?.apply()
        }
    }
}
