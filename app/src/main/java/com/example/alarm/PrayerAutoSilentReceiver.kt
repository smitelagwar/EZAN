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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class PrayerAutoSilentReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PrayerAutoSilentManager.ACTION_RESTORE_RINGER -> {
                val wl = acquireShortWakeLock(context, "vakit:auto_silent_restore", 6_000L)
                try {
                    PrayerAutoSilentManager.cancelDeferredSilentAlarm(context)
                    PrayerAutoSilentManager.restorePreviousState(context)
                } finally {
                    releaseWakeLockSafely(wl)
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
                val app = context.applicationContext as? VakitApplication

                CoroutineScope(Dispatchers.IO).launch {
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
                            val effectiveDuration = if (isFridaySilent) {
                                prefs?.fridayAutoSilentDurationMinutes ?: durationMinutes
                            } else {
                                prefs?.autoSilentDurationMinutes ?: durationMinutes
                            }
                            // If a full-length ezan recording is still playing, defer silencing by 20s
                            // (up to 2 minutes total) instead of cutting off the ezan mid-recitation.
                            if (EzanAudioFocusPlayer.isPlaying.value && deferCount < MAX_EZAN_DEFERS) {
                                scheduleDeferredAutoSilent(
                                    context = context,
                                    durationMinutes = effectiveDuration,
                                    label = label,
                                    isFridaySilent = isFridaySilent,
                                    prayerKey = prayerKeyExtra,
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
                            PrayerAlarmScheduler.scheduleUpcomingAlarms(
                                context = context,
                                prefs = prefs,
                                today = todayTimes,
                                tomorrow = tomorrowTimes,
                                forceReschedule = true,
                                justFiredSilentKey = firedSilentKey
                            )
                        }
                    } finally {
                        releaseWakeLockSafely(wl)
                        pendingResult.finish()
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
        nextDeferCount: Int
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val deferIntent = Intent(context, PrayerAutoSilentReceiver::class.java).apply {
            action = PrayerAutoSilentManager.ACTION_START_SILENT
            putExtra(PrayerAutoSilentManager.EXTRA_SILENT_DURATION_MINUTES, durationMinutes)
            putExtra(PrayerAutoSilentManager.EXTRA_SILENT_LABEL, label)
            putExtra(PrayerAutoSilentManager.EXTRA_IS_FRIDAY_SILENT, isFridaySilent)
            putExtra(PrayerAutoSilentManager.EXTRA_SILENT_PRAYER_KEY, prayerKey)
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
        private const val MAX_EZAN_DEFERS = 6
    }
}
