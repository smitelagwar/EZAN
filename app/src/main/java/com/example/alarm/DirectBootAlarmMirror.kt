package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AlertMode
import com.example.model.DailyPrayerTimes
import com.example.model.PrayerType
import com.example.model.UserPreferences
import java.util.Calendar

/**
 * Device-Protected Storage mirror for Direct Boot (LOCKED_BOOT_COMPLETED).
 *
 * When a phone reboots overnight (e.g. automatic OS update) and stays PIN-locked until morning,
 * Credential-Encrypted storage (DataStore + Room) is unavailable. This lightweight mirror keeps
 * only non-sensitive schedule metadata (selected city, today/tomorrow HH:mm times, enabled main
 * prayers) in Device-Protected SharedPreferences so İmsak / Sabah alarms can be armed immediately
 * on LOCKED_BOOT_COMPLETED, then replaced with full preferences after user unlock.
 */
object DirectBootAlarmMirror {

    private const val PREFS_NAME = "vakit_direct_boot_mirror"
    private const val KEY_CITY_ID = "city_id"
    private const val KEY_CITY_NAME = "city_name"
    private const val KEY_CITY_CACHE_KEY = "city_cache_key"
    private const val KEY_TEMKIN = "temkin_offset"
    private const val KEY_USE_ALARM_CLOCK = "use_alarm_clock"
    private const val KEY_ENABLED_PRAYERS = "enabled_prayers"
    private const val KEY_TODAY_ISO = "today_iso"
    private const val KEY_TODAY_TIMES = "today_times"
    private const val KEY_TOMORROW_ISO = "tomorrow_iso"
    private const val KEY_TOMORROW_TIMES = "tomorrow_times"
    private const val REQUEST_CODE_ALARM_CLOCK_SHOW = 3502

    private fun deviceProtectedContext(context: Context): Context {
        val appCtx = context.applicationContext
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { appCtx.createDeviceProtectedStorageContext() }.getOrDefault(appCtx)
        } else {
            appCtx
        }
    }

    fun persistSnapshot(
        context: Context,
        prefs: UserPreferences,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes
    ) {
        runCatching {
            val dpCtx = deviceProtectedContext(context)
            val city = prefs.resolveSelectedCity(TurkeyCitiesData.findById(prefs.selectedCityId))
            val enabledKeys = PrayerType.entries
                .filter { (prefs.alertConfigs[it]?.alertMode ?: AlertMode.SOUND) != AlertMode.SILENT }
                .joinToString(",") { it.key }
            val todayPacked = PrayerType.entries.joinToString("|") { today.timeFor(it) }
            val tomorrowPacked = PrayerType.entries.joinToString("|") { tomorrow.timeFor(it) }

            dpCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_CITY_ID, city.plateCode)
                .putString(KEY_CITY_NAME, city.displayName)
                .putString(KEY_CITY_CACHE_KEY, city.cacheKey)
                .putInt(KEY_TEMKIN, prefs.temkinOffsetMinutes)
                .putBoolean(KEY_USE_ALARM_CLOCK, prefs.useAlarmClockForPrayers)
                .putString(KEY_ENABLED_PRAYERS, enabledKeys)
                .putString(KEY_TODAY_ISO, today.dateIso)
                .putString(KEY_TODAY_TIMES, todayPacked)
                .putString(KEY_TOMORROW_ISO, tomorrow.dateIso)
                .putString(KEY_TOMORROW_TIMES, tomorrowPacked)
                .apply()
        }
    }

    fun scheduleFromDeviceProtectedMirror(context: Context) {
        runCatching {
            val dpCtx = deviceProtectedContext(context)
            val sp = dpCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val cityId = sp.getInt(KEY_CITY_ID, -1)
            if (cityId <= 0) return
            val alarmManager = dpCtx.getSystemService(AlarmManager::class.java) ?: return
            val canExact = PrayerAlarmScheduler.canScheduleExactAlarms(dpCtx)

            val cityName = sp.getString(KEY_CITY_NAME, null)
                ?: TurkeyCitiesData.findByPlateCode(cityId).displayName
            val cityCacheKey = sp.getString(KEY_CITY_CACHE_KEY, null)
                ?: TurkeyCitiesData.findByPlateCode(cityId).cacheKey
            val temkin = sp.getInt(KEY_TEMKIN, 0)
            val useAlarmClock = sp.getBoolean(KEY_USE_ALARM_CLOCK, true)
            val enabledKeys = sp.getString(KEY_ENABLED_PRAYERS, "")
                .orEmpty()
                .split(",")
                .filter { it.isNotBlank() }
                .toSet()
            if (enabledKeys.isEmpty()) return

            val now = DiyanetPrayerCalculator.nowInTurkey()
            val nowMs = now.timeInMillis
            val todayIso = DiyanetPrayerCalculator.formatIsoDate(
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH) + 1,
                now.get(Calendar.DAY_OF_MONTH)
            )
            val tomorrowCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
            val tomorrowIso = DiyanetPrayerCalculator.formatIsoDate(
                tomorrowCal.get(Calendar.YEAR),
                tomorrowCal.get(Calendar.MONTH) + 1,
                tomorrowCal.get(Calendar.DAY_OF_MONTH)
            )

            val cachedTodayIso = sp.getString(KEY_TODAY_ISO, null)
            val cachedTomorrowIso = sp.getString(KEY_TOMORROW_ISO, null)
            val cachedTodayList = sp.getString(KEY_TODAY_TIMES, "").orEmpty().split("|")
            val cachedTomorrowList = sp.getString(KEY_TOMORROW_TIMES, "").orEmpty().split("|")

            val baseCity = TurkeyCitiesData.findByPlateCode(cityId)
            val todayTimes = when {
                cachedTodayIso == todayIso && cachedTodayList.size == PrayerType.entries.size -> cachedTodayList
                cachedTomorrowIso == todayIso && cachedTomorrowList.size == PrayerType.entries.size -> cachedTomorrowList
                else -> {
                    val calc = DiyanetPrayerCalculator.calculateDay(
                        baseCity,
                        now.get(Calendar.YEAR),
                        now.get(Calendar.MONTH) + 1,
                        now.get(Calendar.DAY_OF_MONTH),
                        temkin
                    )
                    PrayerType.entries.map { calc.timeFor(it) }
                }
            }
            val tomorrowTimes = when {
                cachedTomorrowIso == tomorrowIso && cachedTomorrowList.size == PrayerType.entries.size -> cachedTomorrowList
                else -> {
                    val calc = DiyanetPrayerCalculator.calculateDay(
                        baseCity,
                        tomorrowCal.get(Calendar.YEAR),
                        tomorrowCal.get(Calendar.MONTH) + 1,
                        tomorrowCal.get(Calendar.DAY_OF_MONTH),
                        temkin
                    )
                    PrayerType.entries.map { calc.timeFor(it) }
                }
            }

            // Pick each enabled prayer's next trigger and promote only the nearest one to AlarmClock
            data class PendingMirrorAlarm(
                val type: PrayerType,
                val reqCode: Int,
                val triggerAtMillis: Long,
                val hhmm: String,
                val dateIso: String
            )

            val candidates = mutableListOf<PendingMirrorAlarm>()
            for ((idx, type) in PrayerType.entries.withIndex()) {
                if (type.key !in enabledKeys) continue
                val todayStr = todayTimes.getOrNull(idx).orEmpty()
                val tomorrowStr = tomorrowTimes.getOrNull(idx).orEmpty()
                val todayTrigger = PrayerAlarmScheduler.triggerMillisFor(now, todayStr)
                val (triggerAt, timeStr, dateIso) = if (todayTrigger > nowMs + 1_000L) {
                    Triple(todayTrigger, todayStr, todayIso)
                } else {
                    Triple(
                        PrayerAlarmScheduler.triggerMillisFor(tomorrowCal, tomorrowStr),
                        tomorrowStr,
                        tomorrowIso
                    )
                }
                if (triggerAt > nowMs + 1_000L) {
                    candidates.add(
                        PendingMirrorAlarm(
                            type = type,
                            reqCode = 2000 + type.ordinal * 2,
                            triggerAtMillis = triggerAt,
                            hhmm = timeStr,
                            dateIso = dateIso
                        )
                    )
                }
            }

            val nearestReqCode = candidates.minByOrNull { it.triggerAtMillis }?.reqCode
            for (item in candidates) {
                val intent = Intent(dpCtx, PrayerAlarmReceiver::class.java).apply {
                    putExtra(PrayerAlarmScheduler.EXTRA_PRAYER_KEY, item.type.key)
                    putExtra(PrayerAlarmScheduler.EXTRA_CITY_NAME, cityName)
                    putExtra(PrayerAlarmScheduler.EXTRA_CITY_CACHE_KEY, cityCacheKey)
                    putExtra(PrayerAlarmScheduler.EXTRA_PRAYER_TIME, item.hhmm)
                    putExtra(PrayerAlarmScheduler.EXTRA_IS_REMINDER, false)
                    putExtra(PrayerAlarmScheduler.EXTRA_IS_FRIDAY_REMINDER, false)
                    putExtra(PrayerAlarmScheduler.EXTRA_IS_SAHUR_ALARM, false)
                    putExtra(PrayerAlarmScheduler.EXTRA_REMINDER_MINUTES, 0)
                    putExtra(PrayerAlarmScheduler.EXTRA_SCHEDULED_TRIGGER_MILLIS, item.triggerAtMillis)
                    putExtra(PrayerAlarmScheduler.EXTRA_SCHEDULED_DATE_ISO, item.dateIso)
                }
                val pi = PendingIntent.getBroadcast(
                    dpCtx,
                    item.reqCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                runCatching {
                    if (useAlarmClock && canExact && item.reqCode == nearestReqCode) {
                        val showIntent = Intent(dpCtx, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        val showPi = PendingIntent.getActivity(
                            dpCtx,
                            REQUEST_CODE_ALARM_CLOCK_SHOW,
                            showIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(item.triggerAtMillis, showPi), pi)
                    } else if (canExact) {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAtMillis, pi)
                    } else {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAtMillis, pi)
                    }
                }
            }
        }
    }
}
