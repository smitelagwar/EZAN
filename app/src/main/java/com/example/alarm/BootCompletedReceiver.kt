package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.VakitApplication
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            DirectBootAlarmMirror.scheduleFromDeviceProtectedMirror(context)
            return
        }
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_DATE_CHANGED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        ) {
            return
        }

        val pendingResult = goAsync()
        val wakeLock = runCatching {
            context.applicationContext.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vakit:boot_reschedule")
                ?.apply {
                    setReferenceCounted(false)
                    acquire(10_000L)
                }
        }.getOrNull()
        val app = context.applicationContext as? VakitApplication
        CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }).launch {
            try {
                PrayerAutoSilentManager.reconcileOnBootOrResume(context)
                com.example.audio.SystemAudioVolumeGuard.reconcileIfOrphaned(context)
                if (app != null) {
                    val container = app.container
                    val prefs = container.preferencesRepository.getSnapshot()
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
                        forceReschedule = true,
                        nowCalOverride = now
                    )
                    LiveCountdownNotificationHelper.syncNotification(
                        context = context,
                        prefs = prefs,
                        today = todayTimes,
                        tomorrow = tomorrowTimes,
                        now = now
                    )
                    com.example.shortcuts.AppShortcutManager.syncDynamicShortcuts(
                        context = context,
                        isMutedToday = prefs.isGloballyMuted(todayTimes.dateIso, now.timeInMillis)
                    )
                    com.example.widget.VakitWidgetProvider.requestUpdateAll(context)
                    com.example.work.DiyanetWorkScheduler.syncSchedule(context, prefs.backgroundAutoRefreshEnabled)
                }
            } catch (_: Throwable) {
                // Prevent boot/time-change background receiver exceptions from crashing the app.
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                }
                runCatching { pendingResult.finish() }
            }
        }
    }
}
