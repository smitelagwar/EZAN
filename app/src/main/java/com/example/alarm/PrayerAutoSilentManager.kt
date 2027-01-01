package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.work.AutoSilentRestoreWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AutoSilentRuntimeState(
    val isActive: Boolean = false,
    val restoreAtMillis: Long = 0L,
    val previousRingerMode: Int = AudioManager.RINGER_MODE_NORMAL,
    val activeLabel: String = "",
    val isFridaySilent: Boolean = false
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
 * Manages automatic phone silencing during prayer times and guaranteed restoration of the user's
 * previous phone state (Normal / Vibrate / Silent + Do Not Disturb interruption filter).
 *
 * 5-layer anti-stuck architecture (specifically hardened for Xiaomi HyperOS / MIUI Battery Saver,
 * Samsung One UI, Huawei EMUI, and Android 6–16 Doze):
 * 1. Atomic synchronous SharedPreferences `.commit()` BEFORE mutating system DND/ringer state.
 * 2. Primary unkillable restore alarm using `AlarmManager.setAlarmClock` (exempt from Doze & OEM
 *    battery savers), falling back cleanly to `setExactAndAllowWhileIdle` / `setAndAllowWhileIdle`.
 * 3. Secondary watchdog alarm (+90s) + WorkManager `AutoSilentRestoreWorker` backup.
 * 4. Passive reconciliation hooked into Application start, LiveCountdown ticks, Widgets,
 *    PrayerAlarmReceiver, Quick Settings Tile, Boot/Time changes, and foreground UI ticker —
 *    plus clock-jump / max-session-age sanity guards so DND can never remain stuck all day.
 * 5. Clear silent ongoing status notification with a 1-tap "Şimdi Kapat" restore action while active.
 */
object PrayerAutoSilentManager {

    const val ACTION_START_SILENT = "com.example.action.AUTO_SILENT_START"
    const val ACTION_RESTORE_RINGER = "com.example.action.AUTO_SILENT_RESTORE"
    const val EXTRA_SILENT_DURATION_MINUTES = "extra_silent_duration_minutes"
    const val EXTRA_SILENT_LABEL = "extra_silent_label"
    const val EXTRA_IS_FRIDAY_SILENT = "extra_is_friday_silent"
    const val EXTRA_SILENT_PRAYER_KEY = "extra_silent_prayer_key"

    private const val PREFS_NAME = "vakit_auto_silent_state"
    private const val KEY_ACTIVE = "is_active"
    private const val KEY_PREV_RINGER = "prev_ringer_mode"
    private const val KEY_PREV_FILTER = "prev_interruption_filter"
    private const val KEY_RESTORE_AT = "restore_at_millis"
    private const val KEY_ACTIVATED_AT = "activated_at_millis"
    private const val KEY_LABEL = "active_label"
    private const val KEY_IS_FRIDAY = "is_friday_silent"
    private const val KEY_MODIFIED_DND = "modified_dnd_filter"
    private const val KEY_LAST_FIRED_DATE = "last_fired_date_iso"
    private const val KEY_LAST_FIRED_KEY = "last_fired_silent_key"
    private const val KEY_LAST_FIRED_AT = "last_fired_at_millis"

    const val RESTORE_ALARM_REQUEST_CODE = 3999
    const val BACKUP_RESTORE_ALARM_REQUEST_CODE = 3997
    const val RESTORE_ALARM_CLOCK_SHOW_REQUEST_CODE = 3996
    const val DEFERRED_SILENT_REQUEST_CODE = 3998
    const val NOTIFICATION_RESTORE_ACTION_REQUEST_CODE = 3995
    const val NOTIFICATION_OPEN_APP_REQUEST_CODE = 3994
    const val NOTIFICATION_ID_AUTO_SILENT = 9702
    private const val CHANNEL_AUTO_SILENT_STATUS = "vakit_channel_auto_silent_status_v1"

    private const val MAX_DURATION_MINUTES = 120
    private const val BACKUP_ALARM_OFFSET_MS = 90_000L
    private const val MAX_VALID_FUTURE_MS = 4L * 60L * 60L * 1000L // 4 hours sanity ceiling
    private const val MAX_SESSION_AGE_MS = 3L * 60L * 60L * 1000L  // 3 hours absolute cap
    private const val SILENT_DEDUP_WINDOW_MS = 10L * 60L * 1000L

    private val stateLock = Any()

    private val _runtimeStateFlow = MutableStateFlow(AutoSilentRuntimeState())
    val runtimeStateFlow: StateFlow<AutoSilentRuntimeState> = _runtimeStateFlow.asStateFlow()

    @Volatile
    private var lastKnownActive: Boolean? = null

    fun hasNotificationPolicyAccess(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    /**
     * Fast check used by 1-second UI ticker so background activations (e.g. from BroadcastReceiver)
     * are detected immediately without forcing heavy system IPC every second.
     */
    fun isSessionActiveFast(context: Context): Boolean {
        val cached = lastKnownActive
        if (cached != null) return cached
        val active = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ACTIVE, false)
        lastKnownActive = active
        return active
    }

    fun getRuntimeState(context: Context): AutoSilentRuntimeState {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val active = prefs.getBoolean(KEY_ACTIVE, false)
        lastKnownActive = active
        if (!active) {
            val inactive = AutoSilentRuntimeState()
            _runtimeStateFlow.value = inactive
            return inactive
        }
        val state = AutoSilentRuntimeState(
            isActive = true,
            restoreAtMillis = prefs.getLong(KEY_RESTORE_AT, 0L),
            previousRingerMode = prefs.getInt(KEY_PREV_RINGER, AudioManager.RINGER_MODE_NORMAL),
            activeLabel = prefs.getString(KEY_LABEL, "").orEmpty(),
            isFridaySilent = prefs.getBoolean(KEY_IS_FRIDAY, false)
        )
        _runtimeStateFlow.value = state
        return state
    }

    /**
     * Deduplicates repeated `ACTION_START_SILENT` triggers for the same prayer on the same day
     * (prevents early-firing alarms or retries from double-activating or re-extending DND).
     */
    fun tryClaimSilentTrigger(
        context: Context,
        dateIso: String,
        silentKey: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = synchronized(stateLock) {
        if (silentKey.isBlank()) return@synchronized true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prevDate = prefs.getString(KEY_LAST_FIRED_DATE, null)
        val prevKey = prefs.getString(KEY_LAST_FIRED_KEY, null)
        val prevAt = prefs.getLong(KEY_LAST_FIRED_AT, 0L)
        if (prevDate == dateIso && prevKey == silentKey && (nowMillis - prevAt) in 0L..SILENT_DEDUP_WINDOW_MS) {
            return@synchronized false
        }
        prefs.edit()
            .putString(KEY_LAST_FIRED_DATE, dateIso)
            .putString(KEY_LAST_FIRED_KEY, silentKey)
            .putLong(KEY_LAST_FIRED_AT, nowMillis)
            .commit()
        true
    }

    /**
     * Snapshots the user's current phone audio/DND state atomically to disk BEFORE silencing,
     * applies silent/DND mode, arms primary + backup restore alarms & WorkManager failsafe,
     * and posts a clear quiet status notification with 1-tap restore.
     */
    fun activateAutoSilent(
        context: Context,
        durationMinutes: Int,
        label: String,
        isFridaySilent: Boolean = false
    ): Boolean = synchronized(stateLock) {
        val appContext = context.applicationContext
        val audioManager = appContext.getSystemService(AudioManager::class.java) ?: return@synchronized false
        val notificationManager = appContext.getSystemService(NotificationManager::class.java)
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val nowMillis = System.currentTimeMillis()
        val alreadyActive = prefs.getBoolean(KEY_ACTIVE, false)
        val prevRinger = if (alreadyActive) {
            prefs.getInt(KEY_PREV_RINGER, audioManager.ringerMode)
        } else {
            audioManager.ringerMode
        }
        val currentFilter = runCatching {
            notificationManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        }.getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)
        val prevFilter = if (alreadyActive) {
            prefs.getInt(KEY_PREV_FILTER, currentFilter)
        } else {
            currentFilter
        }
        val prevModifiedDnd = if (alreadyActive) prefs.getBoolean(KEY_MODIFIED_DND, false) else false

        val safeDuration = durationMinutes.coerceIn(1, MAX_DURATION_MINUTES)
        val restoreAtMillis = nowMillis + safeDuration * 60_000L
        val hasDndPolicy = runCatching {
            notificationManager?.isNotificationPolicyAccessGranted == true
        }.getOrDefault(false)
        val willModifyDnd = prevModifiedDnd ||
            (hasDndPolicy && prevFilter == NotificationManager.INTERRUPTION_FILTER_ALL)

        // Step 1: Persist snapshot synchronously BEFORE mutating system DND/ringer so even an
        // instant process kill leaves the exact restore target safely recorded on disk.
        prefs.edit()
            .putBoolean(KEY_ACTIVE, true)
            .putInt(KEY_PREV_RINGER, prevRinger)
            .putInt(KEY_PREV_FILTER, prevFilter)
            .putLong(KEY_RESTORE_AT, restoreAtMillis)
            .putLong(KEY_ACTIVATED_AT, if (alreadyActive) prefs.getLong(KEY_ACTIVATED_AT, nowMillis) else nowMillis)
            .putString(KEY_LABEL, label)
            .putBoolean(KEY_IS_FRIDAY, isFridaySilent)
            .putBoolean(KEY_MODIFIED_DND, willModifyDnd)
            .commit()

        // Step 2: Apply system silence / DND
        val applied = runCatching {
            if (hasDndPolicy) {
                if (prevFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                    notificationManager?.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
                }
                audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
                true
            } else {
                // Without DND policy access, Android forbids RINGER_MODE_SILENT; vibrate is allowed as fallback
                if (audioManager.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                    audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                }
                true
            }
        }.getOrDefault(false)

        if (!applied) {
            if (!alreadyActive) {
                prefs.edit()
                    .putBoolean(KEY_ACTIVE, false)
                    .remove(KEY_RESTORE_AT)
                    .remove(KEY_ACTIVATED_AT)
                    .remove(KEY_LABEL)
                    .remove(KEY_IS_FRIDAY)
                    .remove(KEY_MODIFIED_DND)
                    .commit()
                lastKnownActive = false
                _runtimeStateFlow.value = AutoSilentRuntimeState()
            }
            return@synchronized false
        }

        val activeState = AutoSilentRuntimeState(
            isActive = true,
            restoreAtMillis = restoreAtMillis,
            previousRingerMode = prevRinger,
            activeLabel = label,
            isFridaySilent = isFridaySilent
        )
        lastKnownActive = true
        _runtimeStateFlow.value = activeState

        // Step 3: Arm multi-layer restore triggers (setAlarmClock + backup alarm + WorkManager)
        scheduleRestoreAlarm(appContext, restoreAtMillis)
        scheduleBackupRestoreAlarm(appContext, restoreAtMillis + BACKUP_ALARM_OFFSET_MS)
        AutoSilentRestoreWorker.scheduleBackupRestore(appContext, safeDuration * 60_000L + 5_000L)

        // Step 4: Post transparent silent status notification with 1-tap restore
        showActiveSilentNotification(appContext, activeState)
        true
    }

    /**
     * Restores the phone back to its exact saved state (Normal, Vibrate, or Silent + previous DND filter),
     * verifies DND actually turned off on Xiaomi HyperOS / Android M+ ROMs, clears persisted state
     * synchronously, and cancels all backup alarms, workers, and active status notifications.
     */
    fun restorePreviousState(context: Context): AutoSilentRuntimeState? = synchronized(stateLock) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ACTIVE, false)) {
            cancelAllRestoreTriggers(appContext)
            cancelActiveSilentNotification(appContext)
            lastKnownActive = false
            _runtimeStateFlow.value = AutoSilentRuntimeState()
            return@synchronized null
        }

        val savedState = getRuntimeState(appContext)
        val prevRinger = prefs.getInt(KEY_PREV_RINGER, AudioManager.RINGER_MODE_NORMAL)
        val prevFilter = prefs.getInt(KEY_PREV_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)

        val audioManager = appContext.getSystemService(AudioManager::class.java)
        val notificationManager = appContext.getSystemService(NotificationManager::class.java)
        val hasDndPolicy = runCatching {
            notificationManager?.isNotificationPolicyAccessGranted == true
        }.getOrDefault(false)

        runCatching {
            if (prevFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                // Critical Xiaomi HyperOS / Android M+ ordering:
                // Setting RINGER_MODE_SILENT *after* turning DND off re-enables DND on many ROMs!
                if (prevRinger == AudioManager.RINGER_MODE_SILENT) {
                    if (hasDndPolicy) {
                        audioManager?.ringerMode = AudioManager.RINGER_MODE_SILENT
                        notificationManager?.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    }
                } else {
                    if (hasDndPolicy) {
                        notificationManager?.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    }
                    audioManager?.ringerMode = prevRinger
                    // Verification pass: if OEM bounced DND back on, explicitly clear it again
                    if (hasDndPolicy &&
                        notificationManager != null &&
                        notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                    ) {
                        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                        if (audioManager != null && audioManager.ringerMode != prevRinger) {
                            audioManager.ringerMode = prevRinger
                        }
                    }
                }
            } else {
                // User already had custom DND active before prayer — restore faithfully
                if (hasDndPolicy) {
                    notificationManager?.setInterruptionFilter(prevFilter)
                }
                if (audioManager != null && (prevRinger != AudioManager.RINGER_MODE_SILENT || hasDndPolicy)) {
                    audioManager.ringerMode = prevRinger
                }
            }
        }

        prefs.edit()
            .putBoolean(KEY_ACTIVE, false)
            .remove(KEY_RESTORE_AT)
            .remove(KEY_ACTIVATED_AT)
            .remove(KEY_LABEL)
            .remove(KEY_IS_FRIDAY)
            .remove(KEY_MODIFIED_DND)
            .commit()

        lastKnownActive = false
        _runtimeStateFlow.value = AutoSilentRuntimeState()
        cancelAllRestoreTriggers(appContext)
        cancelActiveSilentNotification(appContext)
        savedState
    }

    /**
     * Safe to call from ANY lifecycle entry point (App startup, Boot, Time change, LiveCountdown tick,
     * Widget refresh, PrayerAlarmReceiver, Quick Settings Tile, foreground UI).
     * Immediately restores DND if expired, corrupted, or past sanity ceiling; otherwise re-arms
     * missing alarms & WorkManager backup so restoration is guaranteed even after OEM force-stop.
     */
    fun reconcileOnBootOrResume(context: Context): Boolean = synchronized(stateLock) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ACTIVE, false)) {
            lastKnownActive = false
            _runtimeStateFlow.value = AutoSilentRuntimeState()
            cancelActiveSilentNotification(appContext)
            return@synchronized false
        }

        val state = getRuntimeState(appContext)
        val now = System.currentTimeMillis()
        val activatedAt = prefs.getLong(KEY_ACTIVATED_AT, 0L)
        val expired = state.restoreAtMillis <= now + 1_500L
        val corruptFuture = state.restoreAtMillis > now + MAX_VALID_FUTURE_MS
        val exceededMaxAge = activatedAt > 0L && (now - activatedAt) > MAX_SESSION_AGE_MS

        if (expired || corruptFuture || exceededMaxAge) {
            restorePreviousState(appContext)
            return@synchronized true
        } else {
            val remainingMs = (state.restoreAtMillis - now).coerceAtLeast(1_000L)
            scheduleRestoreAlarm(appContext, state.restoreAtMillis)
            scheduleBackupRestoreAlarm(appContext, state.restoreAtMillis + BACKUP_ALARM_OFFSET_MS)
            AutoSilentRestoreWorker.scheduleBackupRestore(appContext, remainingMs + 5_000L)
            showActiveSilentNotification(appContext, state)
            return@synchronized false
        }
    }

    fun cancelDeferredSilentAlarm(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(appContext, PrayerAutoSilentReceiver::class.java).apply {
            action = ACTION_START_SILENT
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            DEFERRED_SILENT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleRestoreAlarm(context: Context, restoreAtMillis: Long) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(appContext, PrayerAutoSilentReceiver::class.java).apply {
            action = ACTION_RESTORE_RINGER
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            RESTORE_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = PrayerAlarmScheduler.canScheduleExactAlarms(appContext)
        runCatching {
            if (canExact) {
                // setAlarmClock bypasses Android Doze AND Xiaomi HyperOS / Samsung Battery Saver
                val showIntent = Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val showPi = PendingIntent.getActivity(
                    appContext,
                    RESTORE_ALARM_CLOCK_SHOW_REQUEST_CODE,
                    showIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val info = AlarmManager.AlarmClockInfo(restoreAtMillis, showPi)
                alarmManager.setAlarmClock(info, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, restoreAtMillis, pi)
            }
        }.onFailure {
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
    }

    private fun scheduleBackupRestoreAlarm(context: Context, backupTriggerAtMillis: Long) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(appContext, PrayerAutoSilentReceiver::class.java).apply {
            action = ACTION_RESTORE_RINGER
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            BACKUP_RESTORE_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = PrayerAlarmScheduler.canScheduleExactAlarms(appContext)
        runCatching {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, backupTriggerAtMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, backupTriggerAtMillis, pi)
            }
        }.onFailure {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, backupTriggerAtMillis, pi)
            }
        }
    }

    fun cancelRestoreAlarm(context: Context) {
        cancelSingleRestoreAlarm(context, RESTORE_ALARM_REQUEST_CODE)
        cancelSingleRestoreAlarm(context, BACKUP_RESTORE_ALARM_REQUEST_CODE)
    }

    private fun cancelAllRestoreTriggers(context: Context) {
        cancelRestoreAlarm(context)
        AutoSilentRestoreWorker.cancelBackupRestore(context)
    }

    private fun cancelSingleRestoreAlarm(context: Context, requestCode: Int) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(appContext, PrayerAutoSilentReceiver::class.java).apply {
            action = ACTION_RESTORE_RINGER
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun showActiveSilentNotification(context: Context, state: AutoSilentRuntimeState) {
        if (!PrayerNotificationHelper.hasNotificationPermission(context)) return
        runCatching {
            ensureStatusChannel(context)
            val restoreClock = SimpleDateFormat("HH:mm", Locale.getDefault()).apply {
                timeZone = com.example.domain.DiyanetPrayerCalculator.turkeyTimeZone
            }.format(Date(state.restoreAtMillis))
            val labelPrefix = state.activeLabel.takeIf { it.isNotBlank() }?.let { "$it · " }.orEmpty()
            val title = "Namazda Sessiz Mod Aktif"
            val body = "${labelPrefix}Saat $restoreClock itibarıyla ${state.previousModeTurkishLabel.lowercase(Locale.forLanguageTag("tr"))} moduna dönecek"

            val restoreIntent = Intent(context, PrayerAutoSilentReceiver::class.java).apply {
                action = ACTION_RESTORE_RINGER
            }
            val restorePi = PendingIntent.getBroadcast(
                context,
                NOTIFICATION_RESTORE_ACTION_REQUEST_CODE,
                restoreIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                NOTIFICATION_OPEN_APP_REQUEST_CODE,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_AUTO_SILENT_STATUS)
                .setSmallIcon(R.drawable.ic_vakit_moon)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(openAppPi)
                .addAction(R.drawable.ic_vakit_bell, "Şimdi Kapat", restorePi)
                .build()

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_AUTO_SILENT, notification)
        }
    }

    private fun cancelActiveSilentNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_AUTO_SILENT)
        }
    }

    private fun ensureStatusChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_AUTO_SILENT_STATUS) == null) {
            val channel = NotificationChannel(
                CHANNEL_AUTO_SILENT_STATUS,
                "Namazda Otomatik Sessiz Durumu",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Otomatik sessiz mod etkinken ne zaman kapanacağını ve tek dokunuşla kapatma düğmesini gösterir."
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    internal fun resetForTest(context: Context) = synchronized(stateLock) {
        val appContext = context.applicationContext
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        lastKnownActive = false
        _runtimeStateFlow.value = AutoSilentRuntimeState()
        cancelAllRestoreTriggers(appContext)
        cancelDeferredSilentAlarm(appContext)
        cancelActiveSilentNotification(appContext)
    }
}
