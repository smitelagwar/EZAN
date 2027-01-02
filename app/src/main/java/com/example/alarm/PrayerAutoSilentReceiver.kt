package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.VakitApplication
import com.example.audio.EzanAudioFocusPlayer
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.PrayerType
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

class PrayerAutoSilentReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PrayerAutoSilentManager.ACTION_RESTORE_RINGER -> {
                val pendingResult = goAsync()
                val wl = acquireShortWakeLock(context, "vakit:auto_silent_restore", 6_000L)
                val appContext = context.applicationContext
                CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }).launch {
                    try {
                        runCatching { PrayerAutoSilentManager.cancelDeferredSilentAlarm(appContext) }
                        runCatching { PrayerAutoSilentManager.restorePreviousState(appContext) }
                    } finally {
                        releaseWakeLockSafely(wl)
                        runCatching { pendingResult.finish() }
                    }
                }
            }

            PrayerAutoSilentManager.ACTION_START_SILENT -> {
                val pendingResult = goAsync()
                val wl = acquireShortWakeLock(context, "vakit:auto_silent_start", 12_000L)
                val durationMinutes = intent.getIntExtra(
                    PrayerAutoSilentManager.EXTRA_SILENT_DURATION_MINUTES,
                    15
                )
                val label = intent.getStringExtra(PrayerAutoSilentManager.EXTRA_SILENT_LABEL).orEmpty()
                val isFridaySilent = intent.getBooleanExtra(PrayerAutoSilentManager.EXTRA_IS_FRIDAY_SILENT, false)
                val prayerKeyExtra = intent.getStringExtra(PrayerAutoSilentManager.EXTRA_SILENT_PRAYER_KEY).orEmpty()
                val deferCount = intent.getIntExtra(EXTRA_EZAN_DEFER_COUNT, 0)
                val scheduledTriggerMillis = intent.getLongExtra(
                    PrayerAlarmScheduler.EXTRA_SCHEDULED_TRIGGER_MILLIS,
                    0L
                )
                val app = context.applicationContext as? VakitApplication

                CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }).launch {
                    try {
                        val prefs = app?.container?.preferencesRepository?.getSnapshot()
                        val now = DiyanetPrayerCalculator.nowInTurkey()
                        val todayIso = DiyanetPrayerCalculator.formatIsoDate(
                            now.get(Calendar.YEAR),
                            now.get(Calendar.MONTH) + 1,
                            now.get(Calendar.DAY_OF_MONTH)
                        )
                        val silentPrayerType = if (isFridaySilent) {
                            PrayerType.OGLE
                        } else if (prayerKeyExtra.isNotBlank()) {
                            PrayerType.fromKey(prayerKeyExtra)
                        } else {
                            null
                        }
                        val isSuppressed = prefs != null && (
                            prefs.isGloballyMuted(todayIso, now.timeInMillis) ||
                                (silentPrayerType != null && prefs.isPrayerSuppressedAt(
                                    type = silentPrayerType,
                                    triggerDateIso = todayIso,
                                    triggerMillis = now.timeInMillis,
                                    todayIso = todayIso
                                ))
                            )
                        val shouldActivate = !isSuppressed && if (isFridaySilent) {
                            prefs == null || prefs.fridayAutoSilentEnabled
                        } else {
                            prefs == null || prefs.autoSilentEnabled
                        }
                        val firedSilentKey = if (isFridaySilent) {
                            "silent:friday"
                        } else {
                            "silent:${silentPrayerType?.key ?: label}"
                        }

                        if (shouldActivate) {
                            val configuredDuration = if (isFridaySilent) {
                                prefs?.fridayAutoSilentDurationMinutes ?: durationMinutes
                            } else {
                                prefs?.autoSilentDurationMinutes ?: durationMinutes
                            }
                            val effectiveDuration = resolveEffectiveSilentDurationMinutes(
                                scheduledTriggerMillis = scheduledTriggerMillis,
                                nowMillis = now.timeInMillis,
                                configuredDurationMinutes = configuredDuration,
                                deferCount = deferCount
                            )
                            if (effectiveDuration != null) {
                                // If a full-length ezan recording is still active (even during brief
                                // transient focus pause), defer silencing by 20s (up to 4 minutes)
                                // instead of cutting off the ezan mid-recitation.
                                val ezanActiveNow = EzanAudioFocusPlayer.activePlayback.value != null ||
                                    EzanAudioFocusPlayer.isPlaying.value
                                if (ezanActiveNow && deferCount < MAX_EZAN_DEFERS) {
                                    scheduleDeferredAutoSilent(
                                        context = context,
                                        durationMinutes = configuredDuration,
                                        label = label,
                                        isFridaySilent = isFridaySilent,
                                        prayerKey = prayerKeyExtra,
                                        scheduledTriggerMillis = scheduledTriggerMillis,
                                        nextDeferCount = deferCount + 1
                                    )
                                } else if (PrayerAutoSilentManager.tryClaimSilentTrigger(
                                        context = context,
                                        dateIso = todayIso,
                                        silentKey = firedSilentKey,
                                        nowMillis = now.timeInMillis
                                    )
                                ) {
                                    PrayerAutoSilentManager.activateAutoSilent(
                                        context = context,
                                        durationMinutes = effectiveDuration,
                                        label = label,
                                        isFridaySilent = isFridaySilent
                                    )
                                }
                            }
                        }

                        // Chain-schedule next day's alarms & auto-silent triggers (passing justFiredSilentKey
                        // so an early-firing alarm never re-arms today's same silent slot).
                        if (app != null && prefs != null) {
                            val container = app.container
                            val city = prefs.resolveSelectedCity(TurkeyCitiesData.findById(prefs.selectedCityId))
                            val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                            val todayTimes = container.prayerRepository.getDayImmediate(
                                city = city,
                                year = now.get(Calendar.YEAR),
                                month1Based = now.get(Calendar.MONTH) + 1,
                                dayOfMonth = now.get(Calendar.DAY_OF_MONTH),
                                temkinOffsetMinutes = prefs.temkinOffsetMinutes
                            )
                            val tomorrowTimes = container.prayerRepository.getDayImmediate(
                                city = city,
                                year = tomorrow.get(Calendar.YEAR),
                                month1Based = tomorrow.get(Calendar.MONTH) + 1,
                                dayOfMonth = tomorrow.get(Calendar.DAY_OF_MONTH),
                                temkinOffsetMinutes = prefs.temkinOffsetMinutes
                            )
                            val arrivedTooEarly = scheduledTriggerMillis > 0L &&
                                (now.timeInMillis - scheduledTriggerMillis) < -MAX_AUTO_SILENT_EARLY_START_MS
                            PrayerAlarmScheduler.scheduleUpcomingAlarms(
                                context = context,
                                prefs = prefs,
                                today = todayTimes,
                                tomorrow = tomorrowTimes,
                                forceReschedule = true,
                                nowCalOverride = now,
                                justFiredSilentKey = if (arrivedTooEarly) null else firedSilentKey
                            )
                        }
                    } catch (_: Throwable) {
                        // Prevent OEM/AudioManager/DataStore errors in background receiver from crashing.
                    } finally {
                        releaseWakeLockSafely(wl)
                        runCatching { pendingResult.finish() }
                    }
                }
            }
        }
    }

    private fun acquireShortWakeLock(context: Context, tag: String, timeoutMs: Long): PowerManager.WakeLock? {
        return runCatching {
            context.applicationContext.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag)
                ?.apply {
                    setReferenceCounted(false)
                    acquire(timeoutMs)
                }
        }.getOrNull()
    }

    private fun releaseWakeLockSafely(wakeLock: PowerManager.WakeLock?) {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock.release()
        }
    }

    private fun scheduleDeferredAutoSilent(
        context: Context,
        durationMinutes: Int,
        label: String,
        isFridaySilent: Boolean,
        prayerKey: String,
        scheduledTriggerMillis: Long,
        nextDeferCount: Int
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val deferIntent = Intent(context, PrayerAutoSilentReceiver::class.java).apply {
            action = PrayerAutoSilentManager.ACTION_START_SILENT
            putExtra(PrayerAutoSilentManager.EXTRA_SILENT_DURATION_MINUTES, durationMinutes)
            putExtra(PrayerAutoSilentManager.EXTRA_SILENT_LABEL, label)
            putExtra(PrayerAutoSilentManager.EXTRA_IS_FRIDAY_SILENT, isFridaySilent)
            putExtra(PrayerAutoSilentManager.EXTRA_SILENT_PRAYER_KEY, prayerKey)
            putExtra(PrayerAlarmScheduler.EXTRA_SCHEDULED_TRIGGER_MILLIS, scheduledTriggerMillis)
            putExtra(EXTRA_EZAN_DEFER_COUNT, nextDeferCount)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            PrayerAutoSilentManager.DEFERRED_SILENT_REQUEST_CODE,
            deferIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = System.currentTimeMillis() + DEFER_DELAY_MS
        runCatching {
            if (PrayerAlarmScheduler.canScheduleExactAlarms(context)) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    companion object {
        private const val EXTRA_EZAN_DEFER_COUNT = "extra_ezan_defer_count"
        private const val DEFER_DELAY_MS = 20_000L
        private const val MAX_EZAN_DEFERS = 12
        const val MAX_AUTO_SILENT_LATE_START_MS = 5 * 60_000L
        const val MAX_AUTO_SILENT_EARLY_START_MS = 2 * 60_000L

        /**
         * Returns the safe remaining silent duration in minutes, or `null` if the auto-silent
         * trigger arrived too late (stale Doze/OEM batching after the prayer window) or too early
         * (manual clock rewind) and must NOT activate Do Not Disturb.
         */
        fun resolveEffectiveSilentDurationMinutes(
            scheduledTriggerMillis: Long,
            nowMillis: Long,
            configuredDurationMinutes: Int,
            deferCount: Int = 0
        ): Int? {
            val safeConfigured = configuredDurationMinutes.coerceIn(1, 120)
            if (scheduledTriggerMillis <= 0L) return safeConfigured

            val delayMs = nowMillis - scheduledTriggerMillis
            if (delayMs < -MAX_AUTO_SILENT_EARLY_START_MS) {
                return null
            }
            // Reject stale initial alarms delayed > 5 minutes by OEM/Doze so DND never turns on
            // randomly long after the prayer ended. Intentional ezan-playback defers (deferCount > 0)
            // are allowed up to the remaining prayer window.
            if (deferCount == 0 && delayMs > MAX_AUTO_SILENT_LATE_START_MS) {
                return null
            }
            val intendedEndMillis = scheduledTriggerMillis + safeConfigured * 60_000L
            val remainingMs = intendedEndMillis - nowMillis
            if (remainingMs < 60_000L) {
                return null
            }
            val remainingMinutes = ((remainingMs + 30_000L) / 60_000L).toInt()
            return remainingMinutes.coerceIn(1, safeConfigured)
        }
    }
}
