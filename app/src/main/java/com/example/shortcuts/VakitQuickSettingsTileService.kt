package com.example.shortcuts

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.example.VakitApplication
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.alarm.PrayerAlarmScheduler
import com.example.audio.EzanAudioFocusPlayer
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.PrayerType
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Android System Quick Settings Tile (API 24+) allowing 1-tap "Bugünlük Sustur / Ezan Açık"
 * toggling and live next-prayer glance directly from the notification shade.
 */
@RequiresApi(Build.VERSION_CODES.N)
class VakitQuickSettingsTileService : TileService() {

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )

    override fun onStartListening() {
        super.onStartListening()
        scope.launch {
            runCatching {
                com.example.alarm.PrayerAutoSilentManager.reconcileOnBootOrResume(applicationContext)
            }
        }
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext as? VakitApplication ?: return
        scope.launch {
            runCatching {
            val now = DiyanetPrayerCalculator.nowInTurkey()
            val todayIso = DiyanetPrayerCalculator.formatIsoDate(
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH) + 1,
                now.get(Calendar.DAY_OF_MONTH)
            )
            val prefs = app.container.preferencesRepository.getSnapshot()
            val currentlyMuted = prefs.isGloballyMuted(todayIso, now.timeInMillis)
            if (currentlyMuted) {
                app.container.preferencesRepository.clearAllTemporaryMutes()
            } else {
                EzanAudioFocusPlayer.stop()
                app.container.preferencesRepository.setMutedUntilDateIso(todayIso)
            }
            PrayerAlarmScheduler.invalidateScheduleCache()
            val updatedPrefs = app.container.preferencesRepository.getSnapshot()
            val city = updatedPrefs.resolveSelectedCity(TurkeyCitiesData.findById(updatedPrefs.selectedCityId))
            val today = app.container.prayerRepository.getDayImmediate(
                city = city,
                year = now.get(Calendar.YEAR),
                month1Based = now.get(Calendar.MONTH) + 1,
                dayOfMonth = now.get(Calendar.DAY_OF_MONTH),
                temkinOffsetMinutes = updatedPrefs.temkinOffsetMinutes
            )
            val tomorrowCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
            val tomorrow = app.container.prayerRepository.getDayImmediate(
                city = city,
                year = tomorrowCal.get(Calendar.YEAR),
                month1Based = tomorrowCal.get(Calendar.MONTH) + 1,
                dayOfMonth = tomorrowCal.get(Calendar.DAY_OF_MONTH),
                temkinOffsetMinutes = updatedPrefs.temkinOffsetMinutes
            )
            PrayerAlarmScheduler.scheduleUpcomingAlarms(
                context = applicationContext,
                prefs = updatedPrefs,
                today = today,
                tomorrow = tomorrow,
                forceReschedule = true,
                nowCalOverride = now
            )
            LiveCountdownNotificationHelper.syncNotification(
                context = applicationContext,
                prefs = updatedPrefs,
                today = today,
                tomorrow = tomorrow,
                now = now
            )
            AppShortcutManager.syncDynamicShortcuts(
                context = applicationContext,
                isMutedToday = updatedPrefs.isGloballyMuted(todayIso, now.timeInMillis)
            )
            com.example.widget.VakitWidgetProvider.requestUpdateAll(applicationContext)
            refreshTileState()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun refreshTileState() {
        if (qsTile == null) return
        val app = applicationContext as? VakitApplication ?: return
        scope.launch {
            runCatching {
            val now = DiyanetPrayerCalculator.nowInTurkey()
            val todayIso = DiyanetPrayerCalculator.formatIsoDate(
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH) + 1,
                now.get(Calendar.DAY_OF_MONTH)
            )
            val prefs = app.container.preferencesRepository.getSnapshot()
            val city = prefs.resolveSelectedCity(TurkeyCitiesData.findById(prefs.selectedCityId))
            val today = runCatching {
                app.container.prayerRepository.getDayImmediate(
                    city = city,
                    year = now.get(Calendar.YEAR),
                    month1Based = now.get(Calendar.MONTH) + 1,
                    dayOfMonth = now.get(Calendar.DAY_OF_MONTH),
                    temkinOffsetMinutes = prefs.temkinOffsetMinutes
                )
            }.getOrNull() ?: DiyanetPrayerCalculator.calculateDay(
                city,
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH) + 1,
                now.get(Calendar.DAY_OF_MONTH),
                prefs.temkinOffsetMinutes
            )
            val tomorrowCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
            val tomorrow = runCatching {
                app.container.prayerRepository.getDayImmediate(
                    city = city,
                    year = tomorrowCal.get(Calendar.YEAR),
                    month1Based = tomorrowCal.get(Calendar.MONTH) + 1,
                    dayOfMonth = tomorrowCal.get(Calendar.DAY_OF_MONTH),
                    temkinOffsetMinutes = prefs.temkinOffsetMinutes
                )
            }.getOrNull() ?: DiyanetPrayerCalculator.calculateDay(
                city,
                tomorrowCal.get(Calendar.YEAR),
                tomorrowCal.get(Calendar.MONTH) + 1,
                tomorrowCal.get(Calendar.DAY_OF_MONTH),
                prefs.temkinOffsetMinutes
            )
            val countdown = DiyanetPrayerCalculator.computeCountdown(today, tomorrow, now)
            val isFriday = now.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
            val nextLabel = if (isFriday && countdown.nextPrayer == PrayerType.OGLE) {
                "Cuma"
            } else {
                countdown.nextPrayer.turkishName
            }
            val muted = prefs.isGloballyMuted(todayIso, now.timeInMillis)
            val activeTile = qsTile ?: return@runCatching

            activeTile.state = if (muted) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            activeTile.label = if (muted) "Bugün Sessiz" else "Ezan Açık"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                activeTile.subtitle = if (muted) {
                    "Sesi açmak için dokun"
                } else {
                    "$nextLabel · ${countdown.nextPrayerTime}"
                }
            }
            runCatching { activeTile.updateTile() }
            }
        }
    }

    companion object {
        fun requestListeningState(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    requestListeningState(
                        context.applicationContext,
                        ComponentName(context.applicationContext, VakitQuickSettingsTileService::class.java)
                    )
                }
            }
        }
    }
}
