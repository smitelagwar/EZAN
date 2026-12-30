package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.VakitApplication
import com.example.audio.EzanAudioFocusPlayer
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class PrayerAutoSilentReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PrayerAutoSilentManager.ACTION_RESTORE_RINGER -> {
                PrayerAutoSilentManager.restorePreviousState(context)
            }
            PrayerAutoSilentManager.ACTION_START_SILENT -> {
                val pendingResult = goAsync()
                val durationMinutes = intent.getIntExtra(
                    PrayerAutoSilentManager.EXTRA_SILENT_DURATION_MINUTES,
                    15
                )
                val label = intent.getStringExtra(PrayerAutoSilentManager.EXTRA_SILENT_LABEL).orEmpty()
                val isFridaySilent = intent.getBooleanExtra(PrayerAutoSilentManager.EXTRA_IS_FRIDAY_SILENT, false)
                val deferCount = intent.getIntExtra(EXTRA_EZAN_DEFER_COUNT, 0)
                val app = context.applicationContext as? VakitApplication

                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val prefs = app?.container?.preferencesRepository?.getSnapshot()
                        val shouldActivate = if (isFridaySilent) {
                            prefs == null || prefs.fridayAutoSilentEnabled
                        } else {
                            prefs == null || prefs.autoSilentEnabled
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
                                    nextDeferCount = deferCount + 1
                                )
                            } else {
                                PrayerAutoSilentManager.activateAutoSilent(
                                    context = context,
                                    durationMinutes = effectiveDuration,
                                    label = label
                                )
                            }
                        }

                        // Chain-schedule next day's alarms & auto-silent triggers (forceReschedule=true
                        // so identical fingerprint never skips arming tomorrow's auto-silent alarm).
                        if (app != null && prefs != null) {
                            val container = app.container
                            val city = prefs.resolveSelectedCity(TurkeyCitiesData.findById(prefs.selectedCityId))
                            val now = DiyanetPrayerCalculator.nowInTurkey()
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
                                forceReschedule = true
                            )
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private fun scheduleDeferredAutoSilent(
        context: Context,
        durationMinutes: Int,
        label: String,
        isFridaySilent: Boolean,
        nextDeferCount: Int
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val deferIntent = Intent(context, PrayerAutoSilentReceiver::class.java).apply {
            action = PrayerAutoSilentManager.ACTION_START_SILENT
            putExtra(PrayerAutoSilentManager.EXTRA_SILENT_DURATION_MINUTES, durationMinutes)
            putExtra(PrayerAutoSilentManager.EXTRA_SILENT_LABEL, label)
            putExtra(PrayerAutoSilentManager.EXTRA_IS_FRIDAY_SILENT, isFridaySilent)
            putExtra(EXTRA_EZAN_DEFER_COUNT, nextDeferCount)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_DEFERRED_SILENT,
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
        private const val REQUEST_CODE_DEFERRED_SILENT = 3998
        private const val DEFER_DELAY_MS = 20_000L
        private const val MAX_EZAN_DEFERS = 6
    }
}
