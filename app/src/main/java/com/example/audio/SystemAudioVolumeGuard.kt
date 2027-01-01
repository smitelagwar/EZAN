package com.example.audio

import android.content.Context
import android.media.AudioManager

/**
 * Crash-safe guard for temporary hardware stream volume adjustments made during Ezan playback
 * or in-app sound previews.
 *
 * Persists the user's original stream volume synchronously BEFORE calling [AudioManager.setStreamVolume]
 * so that if Android or an OEM memory killer terminates the app mid-playback, the next process start
 * or boot immediately restores the user's exact previous hardware volume instead of leaving it stuck.
 */
object SystemAudioVolumeGuard {

    private const val PREFS_NAME = "vakit_audio_volume_guard"
    private const val KEY_ACTIVE = "has_saved_volume"
    private const val KEY_STREAM = "saved_stream_type"
    private const val KEY_VOLUME = "saved_volume_index"
    private const val KEY_SAVED_AT = "saved_at_millis"
    private const val MAX_ORPHAN_AGE_MS = 24L * 60L * 60L * 1000L

    private val lock = Any()

    fun recordBeforeOverride(context: Context, streamType: Int, originalVolume: Int) = synchronized(lock) {
        if (originalVolume < 0) return@synchronized
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // Preserve the earliest unmodified volume if an override is already active on the same stream
        if (prefs.getBoolean(KEY_ACTIVE, false) && prefs.getInt(KEY_STREAM, -1) == streamType) {
            return@synchronized
        }
        prefs.edit()
            .putBoolean(KEY_ACTIVE, true)
            .putInt(KEY_STREAM, streamType)
            .putInt(KEY_VOLUME, originalVolume)
            .putLong(KEY_SAVED_AT, System.currentTimeMillis())
            .commit()
    }

    fun clearAfterRestore(context: Context) = synchronized(lock) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    /**
     * Restores an orphaned hardware volume override if the app process died while playing ezan
     * or preview audio. Safe to call on app startup and boot.
     */
    fun reconcileIfOrphaned(context: Context): Boolean = synchronized(lock) {
        if (EzanAudioFocusPlayer.isPlaying.value) return@synchronized false
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return@synchronized false

        val stream = prefs.getInt(KEY_STREAM, -1)
        val prevVol = prefs.getInt(KEY_VOLUME, -1)
        val savedAt = prefs.getLong(KEY_SAVED_AT, 0L)
        val ageMs = System.currentTimeMillis() - savedAt

        if (stream >= 0 && prevVol >= 0 && ageMs in 0L..MAX_ORPHAN_AGE_MS) {
            val am = appContext.getSystemService(AudioManager::class.java)
            if (am != null) {
                val maxVol = runCatching { am.getStreamMaxVolume(stream) }.getOrDefault(prevVol)
                val safeVol = prevVol.coerceIn(0, maxVol.coerceAtLeast(0))
                runCatching { am.setStreamVolume(stream, safeVol, 0) }
            }
        }
        prefs.edit().clear().commit()
        true
    }
}
