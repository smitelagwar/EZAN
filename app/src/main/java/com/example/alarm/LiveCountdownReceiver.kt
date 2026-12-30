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

class LiveCountdownReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != LiveCountdownNotificationHelper.ACTION_REFRESH_LIVE_COUNTDOWN) return
        val pendingResult = goAsync()
        val app = context.applicationContext as? VakitApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (app != null) {
                    val container = app.container
                    val prefs = container.preferencesRepository.getSnapshot()
                    if (!prefs.liveCountdownNotificationEnabled) {
                        LiveCountdownNotificationHelper.cancel(context)
                        return@launch
                    }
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
                    LiveCountdownNotificationHelper.syncNotification(
                        context = context,
                        prefs = prefs,
                        today = todayTimes,
                        tomorrow = tomorrowTimes,
                        now = now
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
