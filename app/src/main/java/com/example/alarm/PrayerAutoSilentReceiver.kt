package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.VakitApplication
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
                            PrayerAutoSilentManager.activateAutoSilent(
                                context = context,
                                durationMinutes = effectiveDuration,
                                label = label
                            )
                        }

                        // Chain-schedule next day's alarms & auto-silent triggers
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
                            PrayerAlarmScheduler.scheduleUpcomingAlarms(context, prefs, todayTimes, tomorrowTimes)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
