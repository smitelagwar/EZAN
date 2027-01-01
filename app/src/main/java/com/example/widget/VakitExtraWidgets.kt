package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.VakitApplication
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.DailyPrayerTimes
import com.example.model.NextPrayerCountdown
import com.example.model.PrayerType
import com.example.model.TurkishCity
import com.example.model.UserPreferences
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

enum class VakitWidgetStyle(
    val key: String,
    val title: String,
    val subtitle: String
) {
    ADAPTIVE(
        key = "adaptive",
        title = "Tam ve Uyumlu Widget",
        subtitle = "Sürükleyerek 4 farklı boyuta uyum sağlar"
    ),
    MINI_2X1(
        key = "mini",
        title = "Mini Şerit (2×1)",
        subtitle = "Sadece sıradaki vakit ve canlı geri sayım"
    ),
    GLASS_MINIMAL(
        key = "glass",
        title = "Şeffaf Cam Minimal",
        subtitle = "Duvar kağıdıyla bütünleşen sade görünüm"
    )
}

internal data class SimpleWidgetData(
    val city: TurkishCity,
    val today: DailyPrayerTimes,
    val countdown: NextPrayerCountdown,
    val remainingMillis: Long,
    val isFriday: Boolean
)

internal object ExtraWidgetHelper {

    suspend fun loadSimpleWidgetData(context: Context): SimpleWidgetData {
        val app = context.applicationContext as? VakitApplication
        val now = DiyanetPrayerCalculator.nowInTurkey()
        val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }

        val prefs = runCatching { app?.container?.preferencesRepository?.getSnapshot() }
            .getOrNull() ?: UserPreferences()
        val city = prefs.resolveSelectedCity(TurkeyCitiesData.findById(prefs.selectedCityId))

        val today = runCatching {
            app?.container?.prayerRepository?.getDayImmediate(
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

        val tomorrowTimes = runCatching {
            app?.container?.prayerRepository?.getDayImmediate(
                city = city,
                year = tomorrow.get(Calendar.YEAR),
                month1Based = tomorrow.get(Calendar.MONTH) + 1,
                dayOfMonth = tomorrow.get(Calendar.DAY_OF_MONTH),
                temkinOffsetMinutes = prefs.temkinOffsetMinutes
            )
        }.getOrNull() ?: DiyanetPrayerCalculator.calculateDay(
            city,
            tomorrow.get(Calendar.YEAR),
            tomorrow.get(Calendar.MONTH) + 1,
            tomorrow.get(Calendar.DAY_OF_MONTH),
            prefs.temkinOffsetMinutes
        )

        val countdown = DiyanetPrayerCalculator.computeCountdown(today, tomorrowTimes, now)
        val remainingMillis = (
            countdown.remainingHours * 3600L +
                countdown.remainingMinutes * 60L +
                countdown.remainingSeconds
            ).coerceAtLeast(1L) * 1000L

        return SimpleWidgetData(
            city = city,
            today = today,
            countdown = countdown,
            remainingMillis = remainingMillis,
            isFriday = now.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
        )
    }

    fun bindRootOpenAppClick(context: Context, views: RemoteViews, requestCode: Int) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, pi)
    }

    fun bindCountdown(views: RemoteViews, remainingMillis: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val base = SystemClock.elapsedRealtime() + remainingMillis
            views.setChronometer(R.id.widget_countdown_chrono, base, null, true)
            views.setChronometerCountDown(R.id.widget_countdown_chrono, true)
        } else {
            val legacy = VakitWidgetProvider.formatLegacyCountdown(remainingMillis)
            views.setChronometer(R.id.widget_countdown_chrono, SystemClock.elapsedRealtime(), legacy, false)
            views.setTextViewText(R.id.widget_countdown_chrono, legacy)
        }
    }

    fun nextPrayerLabel(data: SimpleWidgetData): String =
        if (data.isFriday && data.countdown.nextPrayer == PrayerType.OGLE) {
            "Cuma"
        } else {
            data.countdown.nextPrayer.turkishName
        }
}

/**
 * 2x1 Ultra-Compact Mini Ribbon Widget showing next prayer + live countdown.
 */
class VakitMiniWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> requestUpdateAll(context)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }).launch {
            try {
                runCatching { com.example.alarm.PrayerAutoSilentManager.reconcileOnBootOrResume(context) }
                val data = ExtraWidgetHelper.loadSimpleWidgetData(context)
                val views = RemoteViews(context.packageName, R.layout.widget_vakit_mini)
                ExtraWidgetHelper.bindRootOpenAppClick(context, views, 4520)
                val nextName = ExtraWidgetHelper.nextPrayerLabel(data)
                views.setTextViewText(R.id.widget_next_prayer_pill, "$nextName · ${data.countdown.nextPrayerTime}")
                views.setTextViewText(R.id.widget_city_text, data.city.displayName)
                ExtraWidgetHelper.bindCountdown(views, data.remainingMillis)
                for (id in appWidgetIds) {
                    runCatching { appWidgetManager.updateAppWidget(id, views) }
                }
                VakitWidgetProvider.scheduleNextTransitionAlarm(context, data.remainingMillis)
            } catch (_: Throwable) {
                // Defensive guard against launcher/IPC/storage errors
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        fun requestUpdateAll(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                val ids = manager.getAppWidgetIds(ComponentName(appContext, VakitMiniWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val intent = Intent(appContext, VakitMiniWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appContext.sendBroadcast(intent)
            }
        }
    }
}

/**
 * Translucent Frosted-Glass Minimalist Widget (4x2) blending over any home wallpaper.
 */
class VakitGlassWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> requestUpdateAll(context)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }).launch {
            try {
                runCatching { com.example.alarm.PrayerAutoSilentManager.reconcileOnBootOrResume(context) }
                val data = ExtraWidgetHelper.loadSimpleWidgetData(context)
                val views = RemoteViews(context.packageName, R.layout.widget_vakit_glass)
                ExtraWidgetHelper.bindRootOpenAppClick(context, views, 4530)
                val nextName = ExtraWidgetHelper.nextPrayerLabel(data)
                views.setTextViewText(R.id.widget_city_text, data.city.displayName)
                views.setTextViewText(
                    R.id.widget_next_prayer_pill,
                    "Sıradaki: $nextName · ${data.countdown.nextPrayerTime}"
                )
                ExtraWidgetHelper.bindCountdown(views, data.remainingMillis)

                val colorNext = 0xFF4FD1BC.toInt()
                val colorGold = 0xFFF2C96D.toInt()
                val colorBright = 0xFFFFFFFF.toInt()
                val colorMuted = 0xFFB8D0CC.toInt()

                val cells = listOf(
                    Triple(PrayerType.IMSAK, R.id.label_imsak, R.id.time_imsak),
                    Triple(PrayerType.GUNES, R.id.label_gunes, R.id.time_gunes),
                    Triple(PrayerType.OGLE, R.id.label_ogle, R.id.time_ogle),
                    Triple(PrayerType.IKINDI, R.id.label_ikindi, R.id.time_ikindi),
                    Triple(PrayerType.AKSAM, R.id.label_aksam, R.id.time_aksam),
                    Triple(PrayerType.YATSI, R.id.label_yatsi, R.id.time_yatsi)
                )
                for ((type, labelId, timeId) in cells) {
                    val isNext = type == data.countdown.nextPrayer
                    val isCurrent = type == data.countdown.currentPeriod
                    val label = if (data.isFriday && type == PrayerType.OGLE) "Cuma" else type.turkishName
                    views.setTextViewText(labelId, label)
                    views.setTextViewText(timeId, data.today.timeFor(type))
                    views.setTextColor(
                        labelId,
                        when {
                            isNext -> colorNext
                            isCurrent -> colorGold
                            else -> colorMuted
                        }
                    )
                    views.setTextColor(timeId, if (isNext) colorNext else colorBright)
                }

                for (id in appWidgetIds) {
                    runCatching { appWidgetManager.updateAppWidget(id, views) }
                }
                VakitWidgetProvider.scheduleNextTransitionAlarm(context, data.remainingMillis)
            } catch (_: Throwable) {
                // Defensive guard against launcher/IPC/storage errors
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        fun requestUpdateAll(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                val ids = manager.getAppWidgetIds(ComponentName(appContext, VakitGlassWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val intent = Intent(appContext, VakitGlassWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appContext.sendBroadcast(intent)
            }
        }
    }
}
