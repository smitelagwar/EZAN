package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager

data class AutoSilentRuntimeState(
    val isActive: Boolean = false,
    val restoreAtMillis: Long = 0L,
    val previousRingerMode: Int = AudioManager.RINGER_MODE_NORMAL,
    val activeLabel: String = ""
) {
    val previousModeTurkishLabel: String
        get() = when (previousRingerMode) {
            AudioManager.RINGER_MODE_NORMAL -> "Sesli"
            AudioManager.RINGER_MODE_VIBRATE -> "Titreşim"
            AudioManager.RINGER_MODE_SILENT -> "Sessiz"
            else -> "Önceki Mod"
        }
}

/**
 * Manages automatic phone silencing during prayer times and exact restoration of the user's
 * previous phone state (Normal / Vibrate / Silent + Do Not Disturb interruption filter).
 * Persists state synchronously in SharedPreferences so restoration survives process death and reboot.
 */
object PrayerAutoSilentManager {

    const val ACTION_START_SILENT = "com.example.action.AUTO_SILENT_START"
    const val ACTION_RESTORE_RINGER = "com.example.action.AUTO_SILENT_RESTORE"
    const val EXTRA_SILENT_DURATION_MINUTES = "extra_silent_duration_minutes"
    const val EXTRA_SILENT_LABEL = "extra_silent_label"
    const val EXTRA_IS_FRIDAY_SILENT = "extra_is_friday_silent"

    private const val PREFS_NAME = "vakit_auto_silent_state"
    private const val KEY_ACTIVE = "is_active"
    private const val KEY_PREV_RINGER = "prev_ringer_mode"
    private const val KEY_PREV_FILTER = "prev_interruption_filter"
    private const val KEY_RESTORE_AT = "restore_at_millis"
    private const val KEY_LABEL = "active_label"

    const val RESTORE_ALARM_REQUEST_CODE = 3999

    fun hasNotificationPolicyAccess(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    fun getRuntimeState(context: Context): AutoSilentRuntimeState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val active = prefs.getBoolean(KEY_ACTIVE, false)
        val restoreAt = prefs.getLong(KEY_RESTORE_AT, 0L)
        if (!active) return AutoSilentRuntimeState()
        return AutoSilentRuntimeState(
            isActive = true,
            restoreAtMillis = restoreAt,
            previousRingerMode = prefs.getInt(KEY_PREV_RINGER, AudioManager.RINGER_MODE_NORMAL),
            activeLabel = prefs.getString(KEY_LABEL, "").orEmpty()
        )
    }

    /**
     * Snapshots the user's current phone audio/DND state (only if not already silenced by us),
     * silences the phone, and schedules an exact restore alarm after [durationMinutes].
     */
    fun activateAutoSilent(
        context: Context,
        durationMinutes: Int,
        label: String
    ): Boolean {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return false
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val alreadyActive = prefs.getBoolean(KEY_ACTIVE, false)
        val prevRinger = if (alreadyActive) {
            prefs.getInt(KEY_PREV_RINGER, audioManager.ringerMode)
        } else {
            audioManager.ringerMode
        }
        val prevFilter = if (alreadyActive) {
            prefs.getInt(
                KEY_PREV_FILTER,
                notificationManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
            )
        } else {
            notificationManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        }

        val safeDuration = durationMinutes.coerceIn(1, 120)
        val restoreAtMillis = System.currentTimeMillis() + safeDuration * 60_000L

        val hasDndPolicy = notificationManager?.isNotificationPolicyAccessGranted == true
        val applied = runCatching {
            if (hasDndPolicy) {
                audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
                if (prevFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                    notificationManager?.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
                }
                true
            } else {
                // Without DND policy access, Android forbids RINGER_MODE_SILENT; vibrate is allowed as fallback
                if (audioManager.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                    audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                }
                true
            }
        }.getOrDefault(false)

        if (!applied) return false

        prefs.edit()
            .putBoolean(KEY_ACTIVE, true)
            .putInt(KEY_PREV_RINGER, prevRinger)
            .putInt(KEY_PREV_FILTER, prevFilter)
            .putLong(KEY_RESTORE_AT, restoreAtMillis)
            .putString(KEY_LABEL, label)
            .apply()

        scheduleRestoreAlarm(context, restoreAtMillis)
        return true
    }

    /**
     * Restores the phone back to its exact saved state (Normal, Vibrate, or Silent + previous DND filter)
     * and clears the active session.
     */
    fun restorePreviousState(context: Context): AutoSilentRuntimeState? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ACTIVE, false)) {
            cancelRestoreAlarm(context)
            return null
        }

        val savedState = getRuntimeState(context)
        val prevRinger = prefs.getInt(KEY_PREV_RINGER, AudioManager.RINGER_MODE_NORMAL)
        val prevFilter = prefs.getInt(KEY_PREV_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)

        val audioManager = context.getSystemService(AudioManager::class.java)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val hasDndPolicy = notificationManager?.isNotificationPolicyAccessGranted == true

        runCatching {
            if (hasDndPolicy && notificationManager != null) {
                notificationManager.setInterruptionFilter(prevFilter)
            }
            if (audioManager != null) {
                if (prevRinger == AudioManager.RINGER_MODE_SILENT && !hasDndPolicy) {
                    // Cannot programmatically force silent without DND access
                } else {
                    audioManager.ringerMode = prevRinger
                }
            }
        }

        prefs.edit()
            .putBoolean(KEY_ACTIVE, false)
            .remove(KEY_RESTORE_AT)
            .remove(KEY_LABEL)
            .apply()

        cancelRestoreAlarm(context)
        return savedState
    }

    /**
     * Called on boot/resume: restores immediately if window already expired, or re-arms restore alarm.
     */
    fun reconcileOnBootOrResume(context: Context) {
        val state = getRuntimeState(context)
        if (!state.isActive) return
        val now = System.currentTimeMillis()
        if (state.restoreAtMillis <= now + 1_000L) {
            restorePreviousState(context)
        } else {
            scheduleRestoreAlarm(context, state.restoreAtMillis)
        }
    }

    fun scheduleRestoreAlarm(context: Context, restoreAtMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, PrayerAutoSilentReceiver::class.java).apply {
            action = ACTION_RESTORE_RINGER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            RESTORE_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = PrayerAlarmScheduler.canScheduleExactAlarms(context)
        runCatching {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, restoreAtMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, restoreAtMillis, pi)
            }
        }.onFailure {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, restoreAtMillis, pi)
            }
        }
    }

    fun cancelRestoreAlarm(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, PrayerAutoSilentReceiver::class.java).apply {
            action = ACTION_RESTORE_RINGER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            RESTORE_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }
}
