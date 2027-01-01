package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.VakitApplication
import com.example.audio.EzanAudioFocusPlayer
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.shortcuts.AppShortcutManager
import com.example.widget.VakitWidgetProvider
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Handles periodic live notification refreshes, 1-tap background "Bugünlük Sustur" / "Sesleri Aç"
 * actions straight from the notification shade/lock screen, Unpin, and Android 16 dismissal respect.
 */
class LiveCountdownReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isSupported = action == LiveCountdownNotificationHelper.ACTION_REFRESH_LIVE_COUNTDOWN ||
            action == LiveCountdownNotificationHelper.ACTION_TOGGLE_MUTE_FROM_NOTIFICATION ||
            action == LiveCountdownNotificationHelper.ACTION_UNPIN_LIVE_NOTIFICATION ||
            action == LiveCountdownNotificationHelper.ACTION_DISMISSED_LIVE_NOTIFICATION
        if (!isSupported) return

        val pendingResult = goAsync()
        val wakeLock = runCatching {
            context.applicationContext.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vakit:live_countdown_sync")
                ?.apply {
                    setReferenceCounted(false)
                    acquire(6_000L)
                }
        }.getOrNull()
        val app = context.applicationContext as? VakitApplication
        CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }).launch {
            try {
                PrayerAutoSilentManager.reconcileOnBootOrResume(context)
                if (app == null) return@launch
                val container = app.container

                when (action) {
                    LiveCountdownNotificationHelper.ACTION_UNPIN_LIVE_NOTIFICATION,
                    LiveCountdownNotificationHelper.ACTION_DISMISSED_LIVE_NOTIFICATION -> {
                        container.preferencesRepository.setLiveCountdownNotificationEnabled(false)
                        LiveCountdownNotificationHelper.cancel(context)
                        return@launch
                    }

                    LiveCountdownNotificationHelper.ACTION_TOGGLE_MUTE_FROM_NOTIFICATION -> {
                        val prefsBefore = container.preferencesRepository.getSnapshot()
                        val now = DiyanetPrayerCalculator.nowInTurkey()
                        val todayIso = DiyanetPrayerCalculator.formatIsoDate(
                            now.get(Calendar.YEAR),
                            now.get(Calendar.MONTH) + 1,
                            now.get(Calendar.DAY_OF_MONTH)
                        )
                        val turningMuteOn = !prefsBefore.isGloballyMuted(todayIso, now.timeInMillis)
                        if (turningMuteOn) {
                            EzanAudioFocusPlayer.stop()
                            container.preferencesRepository.setMutedUntilDateIso(todayIso)
                        } else {
                            container.preferencesRepository.clearAllTemporaryMutes()
                        }
                        AppShortcutManager.syncDynamicShortcuts(context, isMutedToday = turningMuteOn)
                        PrayerAlarmScheduler.invalidateScheduleCache()

                        val updatedPrefs = container.preferencesRepository.getSnapshot()
                        val city = updatedPrefs.resolveSelectedCity(
                            TurkeyCitiesData.findById(updatedPrefs.selectedCityId)
                        )
                        val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                        val todayTimes = container.prayerRepository.getDayImmediate(
                            city = city,
                            year = now.get(Calendar.YEAR),
                            month1Based = now.get(Calendar.MONTH) + 1,
                            dayOfMonth = now.get(Calendar.DAY_OF_MONTH),
                            temkinOffsetMinutes = updatedPrefs.temkinOffsetMinutes
                        )
                        val tomorrowTimes = container.prayerRepository.getDayImmediate(
                            city = city,
                            year = tomorrow.get(Calendar.YEAR),
                            month1Based = tomorrow.get(Calendar.MONTH) + 1,
                            dayOfMonth = tomorrow.get(Calendar.DAY_OF_MONTH),
                            temkinOffsetMinutes = updatedPrefs.temkinOffsetMinutes
                        )
                        PrayerAlarmScheduler.scheduleUpcomingAlarms(
                            context = context,
                            prefs = updatedPrefs,
                            today = todayTimes,
                            tomorrow = tomorrowTimes,
                            nowCalOverride = now
                        )
                        LiveCountdownNotificationHelper.syncNotification(
                            context = context,
                            prefs = updatedPrefs,
                            today = todayTimes,
                            tomorrow = tomorrowTimes,
                            now = now
                        )
                        VakitWidgetProvider.requestUpdateAll(context)
                        return@launch
                    }

                    LiveCountdownNotificationHelper.ACTION_REFRESH_LIVE_COUNTDOWN -> {
                        var prefs = container.preferencesRepository.getSnapshot()
                        if (!prefs.liveCountdownNotificationEnabled) {
                            LiveCountdownNotificationHelper.cancel(context)
                            return@launch
                        }
                        val now = DiyanetPrayerCalculator.nowInTurkey()
                        var muteJustExpired = false
                        if (prefs.mutedUntilEpochMillis > 0L && now.timeInMillis >= prefs.mutedUntilEpochMillis) {
                            container.preferencesRepository.setMutedUntilEpochMillis(0L)
                            prefs = prefs.copy(mutedUntilEpochMillis = 0L)
                            muteJustExpired = true
                        }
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
                        if (muteJustExpired) {
                            PrayerAlarmScheduler.invalidateScheduleCache()
                            PrayerAlarmScheduler.scheduleUpcomingAlarms(
                                context = context,
                                prefs = prefs,
                                today = todayTimes,
                                tomorrow = tomorrowTimes,
                                forceReschedule = true,
                                nowCalOverride = now
                            )
                            VakitWidgetProvider.requestUpdateAll(context)
                        }
                        LiveCountdownNotificationHelper.syncNotification(
                            context = context,
                            prefs = prefs,
                            today = todayTimes,
                            tomorrow = tomorrowTimes,
                            now = now
                        )
                        AppShortcutManager.syncDynamicShortcuts(
                            context = context,
                            isMutedToday = prefs.isGloballyMuted(todayTimes.dateIso, now.timeInMillis)
                        )
                    }
                }
            } catch (_: Throwable) {
                // Prevent background live notification sync errors from crashing the process.
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                }
                runCatching { pendingResult.finish() }
            }
        }
    }
}
