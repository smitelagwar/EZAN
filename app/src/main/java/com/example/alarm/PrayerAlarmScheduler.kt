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

object PrayerAlarmScheduler {

    const val ACTION_MUTE_EXPIRED_RESCHEDULE = "com.example.alarm.ACTION_MUTE_EXPIRED_RESCHEDULE"
    const val ACTION_REAL_TEST_ALARM = "com.example.alarm.ACTION_REAL_TEST_ALARM"

    const val EXTRA_PRAYER_KEY = "extra_prayer_key"
    const val EXTRA_CITY_NAME = "extra_city_name"
    const val EXTRA_CITY_CACHE_KEY = "extra_city_cache_key"
    const val EXTRA_PRAYER_TIME = "extra_prayer_time"
    const val EXTRA_IS_REMINDER = "extra_is_reminder"
    const val EXTRA_IS_FRIDAY_REMINDER = "extra_is_friday_reminder"
    const val EXTRA_IS_SAHUR_ALARM = "extra_is_sahur_alarm"
    const val EXTRA_REMINDER_MINUTES = "extra_reminder_minutes"
    const val EXTRA_SCHEDULED_TRIGGER_MILLIS = "extra_scheduled_trigger_millis"
    const val EXTRA_SCHEDULED_DATE_ISO = "extra_scheduled_date_iso"

    private const val REQUEST_CODE_FRIDAY_REMINDER = 3500
    private const val REQUEST_CODE_FRIDAY_SILENT = 3501
    private const val REQUEST_CODE_ALARM_CLOCK_SHOW = 3502
    private const val REQUEST_CODE_SAHUR_ALARM = 3503
    private const val REQUEST_CODE_MUTE_EXPIRED = 3504
    private const val REQUEST_CODE_REAL_TEST_ALARM = 3505

    internal fun buildLogicalCityKey(city: com.example.model.TurkishCity): String {
        val districtNorm = city.district.orEmpty().trim().lowercase(java.util.Locale.US)
        return "${city.id}|$districtNorm"
    }

    private const val NORMAL_FUTURE_BUFFER_MS = 500L
    private const val JUST_FIRED_SKIP_BUFFER_MS = 60_000L
    private const val JUST_FIRED_SILENT_SKIP_BUFFER_MS = 90_000L

    fun buildFiredKey(
        prayerType: PrayerType,
        isReminder: Boolean,
        isFridayReminder: Boolean,
        isSahurAlarm: Boolean
    ): String = when {
        isSahurAlarm -> "sahur"
        isFridayReminder -> "friday"
        isReminder -> "pre:${prayerType.key}"
        else -> "main:${prayerType.key}"
    }

    private val scheduleLock = Any()

    @Volatile
    private var lastScheduleFingerprint: String? = null

    fun invalidateScheduleCache() {
        synchronized(scheduleLock) {
            lastScheduleFingerprint = null
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    /**
     * Schedules a real end-to-end AlarmManager.setAlarmClock() test alarm [delaySeconds] from now
     * so users on Xiaomi HyperOS / Samsung / Pixel can lock their phone or switch to another app
     * and verify the exact real-world wakeup, sound-over-vibrate, and full-screen alarm pipeline.
     */
    fun scheduleRealTestAlarmInSeconds(
        context: Context,
        prayerType: PrayerType,
        cityName: String,
        prayerTime: String,
        delaySeconds: Int = 10
    ): Boolean {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        val safeDelayMs = delaySeconds.coerceIn(3, 60) * 1_000L
        val triggerAtMillis = System.currentTimeMillis() + safeDelayMs
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = ACTION_REAL_TEST_ALARM
            putExtra(EXTRA_PRAYER_KEY, prayerType.key)
            putExtra(EXTRA_CITY_NAME, cityName)
            putExtra(EXTRA_PRAYER_TIME, prayerTime)
            putExtra(EXTRA_SCHEDULED_TRIGGER_MILLIS, triggerAtMillis)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REAL_TEST_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = canScheduleExactAlarms(context)
        return runCatching {
            if (canExact) {
                val showIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val showPi = PendingIntent.getActivity(
                    context,
                    REQUEST_CODE_ALARM_CLOCK_SHOW,
                    showIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showPi), pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Schedules prayer alarms with minimal battery overhead:
     * - Serialized via [scheduleLock] so concurrent ON_RESUME / receiver / Flow updates never race.
     * - Deduplicates unchanged inputs via fingerprint AND verifies OS alarm liveness so alarms
     *   wiped by Xiaomi HyperOS / OEM cleaners are immediately re-armed on resume.
     * - Arms all primary on-time prayers, Sahur, and the nearest upcoming pre/Friday reminder
     *   with AlarmManager.setAlarmClock() when useAlarmClockForPrayers is enabled.
     */
    fun scheduleUpcomingAlarms(
        context: Context,
        prefs: UserPreferences,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes,
        forceReschedule: Boolean = false,
        nowCalOverride: Calendar? = null,
        justFiredKey: String? = null,
        justFiredSilentKey: String? = null
    ): Boolean = synchronized(scheduleLock) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        val canExact = canScheduleExactAlarms(context)
        val nowCal = (nowCalOverride?.clone() as? Calendar) ?: DiyanetPrayerCalculator.nowInTurkey()
        val nowMillis = nowCal.timeInMillis
        val fingerprint = buildScheduleFingerprint(prefs, today, tomorrow, canExact, nowMillis)
        if (!forceReschedule && nowCalOverride == null && fingerprint == lastScheduleFingerprint) {
            val hasExpectedPrimary = PrayerType.entries.any {
                (prefs.alertConfigs[it]?.alertMode ?: AlertMode.SOUND) != AlertMode.SILENT
            } || prefs.sahurAlarmEnabled
            val alarmClockStillLive = !prefs.useAlarmClockForPrayers || !canExact || !hasExpectedPrimary ||
                runCatching { alarmManager.nextAlarmClock != null }.getOrDefault(true)
            if (alarmClockStillLive) {
                return false
            }
        }

        val city = prefs.resolveSelectedCity(TurkeyCitiesData.findById(prefs.selectedCityId))

        // Anchor date calendars strictly to today.dateIso / tomorrow.dateIso so midnight boundary races
        // can never combine yesterday's HH:mm strings with today's date (or vice versa).
        val todayBaseCal = parseIsoDateCalendar(today.dateIso) ?: (nowCal.clone() as Calendar)
        val tomorrowCal = parseIsoDateCalendar(tomorrow.dateIso) ?: (todayBaseCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 1)
        }
        val mutedToday = prefs.isMutedToday(today.dateIso)

        // Collect all pending prayer alarms first so every primary on-time prayer & Sahur alarm
        // is armed with AlarmManager.setAlarmClock() (Android natively shows only the single earliest
        // AlarmClock in the status bar while guaranteeing Doze wakeup + BAL exemption for every vakit).
        data class PlannedPrayerAlarm(
            val requestCode: Int,
            val triggerAtMillis: Long,
            val prayerType: PrayerType,
            val prayerTime: String,
            val isReminder: Boolean,
            val isFridayReminder: Boolean,
            val isSahurAlarm: Boolean,
            val reminderMinutes: Int
        )

        val plannedAlarms = mutableListOf<PlannedPrayerAlarm>()

        for (type in PrayerType.entries) {
            val config = prefs.alertConfigs[type] ?: continue
            val mainReqCode = 2000 + type.ordinal * 2
            val reminderReqCode = 2000 + type.ordinal * 2 + 1

            cancelAlarm(context, alarmManager, mainReqCode)
            cancelAlarm(context, alarmManager, reminderReqCode)

            val todayTrigger = triggerMillisFor(todayBaseCal, today.timeFor(type))
            val suppressMainToday = prefs.isPrayerSuppressedAt(
                type = type,
                triggerDateIso = today.dateIso,
                triggerMillis = todayTrigger,
                todayIso = today.dateIso
            )

            // 1. Main on-time prayer alarm (scheduled when on-time alert is SOUND or VIBRATE)
            if (config.alertMode != AlertMode.SILENT) {
                val mainBufferMs = if (justFiredKey == buildFiredKey(type, false, false, false)) {
                    JUST_FIRED_SKIP_BUFFER_MS
                } else {
                    NORMAL_FUTURE_BUFFER_MS
                }
                val avoidFridayForMain = type == PrayerType.OGLE && prefs.shouldSuppressFridayOgleAlert
                val (mainTrigger, mainTimeStr) = if (avoidFridayForMain) {
                    resolveNextTriggerAvoidingFriday(
                        city = city,
                        type = type,
                        today = today,
                        tomorrow = tomorrow,
                        nowCal = todayBaseCal,
                        nowMillis = nowMillis,
                        temkinOffsetMinutes = prefs.temkinOffsetMinutes,
                        deltaMillis = 0L,
                        skipToday = suppressMainToday,
                        futureBufferMs = mainBufferMs
                    )
                } else if (!suppressMainToday && todayTrigger > nowMillis + mainBufferMs) {
                    todayTrigger to today.timeFor(type)
                } else {
                    triggerMillisFor(tomorrowCal, tomorrow.timeFor(type)) to tomorrow.timeFor(type)
                }

                if (mainTrigger > 0L) {
                    plannedAlarms.add(
                        PlannedPrayerAlarm(
                            requestCode = mainReqCode,
                            triggerAtMillis = mainTrigger,
                            prayerType = type,
                            prayerTime = mainTimeStr,
                            isReminder = false,
                            isFridayReminder = false,
                            isSahurAlarm = false,
                            reminderMinutes = 0
                        )
                    )
                }
            }

            // 2. Pre-prayer reminder alarm (independent of on-time alert; works even if on-time is off)
            if (config.isPreReminderActive(prefs.preReminderEnabled)) {
                val preBufferMs = if (justFiredKey == buildFiredKey(type, true, false, false)) {
                    JUST_FIRED_SKIP_BUFFER_MS
                } else {
                    NORMAL_FUTURE_BUFFER_MS
                }
                val offsetMs = config.preReminderMinutes * 60_000L
                val todayRemTrigger = todayTrigger - offsetMs
                val suppressPreToday = prefs.isPrayerSuppressedAt(
                    type = type,
                    triggerDateIso = today.dateIso,
                    triggerMillis = todayRemTrigger,
                    todayIso = today.dateIso
                )
                val avoidFridayForPre = type == PrayerType.OGLE && prefs.fridayReminderEnabled
                val (remTrigger, remTimeStr) = if (avoidFridayForPre) {
                    resolveNextTriggerAvoidingFriday(
                        city = city,
                        type = type,
                        today = today,
                        tomorrow = tomorrow,
                        nowCal = todayBaseCal,
                        nowMillis = nowMillis,
                        temkinOffsetMinutes = prefs.temkinOffsetMinutes,
                        deltaMillis = -offsetMs,
                        skipToday = suppressPreToday,
                        futureBufferMs = preBufferMs
                    )
                } else {
                    if (!suppressPreToday && todayRemTrigger > nowMillis + preBufferMs) {
                        todayRemTrigger to today.timeFor(type)
                    } else {
                        (triggerMillisFor(tomorrowCal, tomorrow.timeFor(type)) - offsetMs) to tomorrow.timeFor(type)
                    }
                }

                if (remTrigger > 0L) {
                    plannedAlarms.add(
                        PlannedPrayerAlarm(
                            requestCode = reminderReqCode,
                            triggerAtMillis = remTrigger,
                            prayerType = type,
                            prayerTime = remTimeStr,
                            isReminder = true,
                            isFridayReminder = false,
                            isSahurAlarm = false,
                            reminderMinutes = config.preReminderMinutes
                        )
                    )
                }
            }
        }

        // Dedicated Sahur wake-up alarm (45–60 min before İmsak)
        cancelAlarm(context, alarmManager, REQUEST_CODE_SAHUR_ALARM)
        if (prefs.sahurAlarmEnabled && prefs.sahurAlarmMinutesBeforeImsak > 0) {
            val offsetMs = prefs.sahurAlarmMinutesBeforeImsak * 60_000L
            val todaySahurTrigger = triggerMillisFor(todayBaseCal, today.imsak) - offsetMs
            val suppressSahurToday = mutedToday || prefs.isPrayerSuppressedAt(
                type = PrayerType.IMSAK,
                triggerDateIso = today.dateIso,
                triggerMillis = todaySahurTrigger,
                todayIso = today.dateIso
            )
            val sahurBufferMs = if (justFiredKey == "sahur") JUST_FIRED_SKIP_BUFFER_MS else NORMAL_FUTURE_BUFFER_MS
            val (triggerAt, imsakTime) = if (!suppressSahurToday && todaySahurTrigger > nowMillis + sahurBufferMs) {
                todaySahurTrigger to today.imsak
            } else {
                (triggerMillisFor(tomorrowCal, tomorrow.imsak) - offsetMs) to tomorrow.imsak
            }
            if (triggerAt > 0L) {
                plannedAlarms.add(
                    PlannedPrayerAlarm(
                        requestCode = REQUEST_CODE_SAHUR_ALARM,
                        triggerAtMillis = triggerAt,
                        prayerType = PrayerType.IMSAK,
                        prayerTime = imsakTime,
                        isReminder = false,
                        isFridayReminder = false,
                        isSahurAlarm = true,
                        reminderMinutes = prefs.sahurAlarmMinutesBeforeImsak
                    )
                )
            }
        }

        // Dedicated Friday (Cuma) special pre-reminder alarm (respects timed mute too!)
        cancelAlarm(context, alarmManager, REQUEST_CODE_FRIDAY_REMINDER)
        if (prefs.fridayReminderEnabled && prefs.fridayReminderMinutes > 0) {
            val offsetMs = prefs.fridayReminderMinutes * 60_000L
            val todayFridayRemTrigger = triggerMillisFor(todayBaseCal, today.ogle) - offsetMs
            val suppressFridayToday = mutedToday || prefs.isPrayerSuppressedAt(
                type = PrayerType.OGLE,
                triggerDateIso = today.dateIso,
                triggerMillis = todayFridayRemTrigger,
                todayIso = today.dateIso
            )
            val fridayBufferMs = if (justFiredKey == "friday") JUST_FIRED_SKIP_BUFFER_MS else NORMAL_FUTURE_BUFFER_MS
            val (triggerAt, ogleTime) = resolveNextFridayTrigger(
                city = city,
                today = today,
                tomorrow = tomorrow,
                nowCal = todayBaseCal,
                nowMillis = nowMillis,
                temkinOffsetMinutes = prefs.temkinOffsetMinutes,
                deltaMillisFromOgle = -offsetMs,
                skipToday = suppressFridayToday,
                futureBufferMs = fridayBufferMs
            )
            if (triggerAt > 0L) {
                plannedAlarms.add(
                    PlannedPrayerAlarm(
                        requestCode = REQUEST_CODE_FRIDAY_REMINDER,
                        triggerAtMillis = triggerAt,
                        prayerType = PrayerType.OGLE,
                        prayerTime = ogleTime,
                        isReminder = true,
                        isFridayReminder = true,
                        isSahurAlarm = false,
                        reminderMinutes = prefs.fridayReminderMinutes
                    )
                )
            }
        }

        // Arm EVERY upcoming primary on-time prayer, Sahur alarm, AND the single nearest upcoming
        // pre-reminder / Friday reminder with AlarmManager.setAlarmClock() so neither primary prayers
        // nor reminders are delayed/dropped by Xiaomi HyperOS Deep Doze or Android 14–16 BAL rules.
        val nearestReminderReqCode = plannedAlarms
            .filter { it.isReminder && !it.isSahurAlarm }
            .minByOrNull { it.triggerAtMillis }
            ?.requestCode
        val logicalCityKey = buildLogicalCityKey(city)

        for (item in plannedAlarms) {
            val shouldUseAlarmClock = prefs.useAlarmClockForPrayers && (
                !item.isReminder || item.isSahurAlarm || item.requestCode == nearestReminderReqCode
            )
            scheduleSingle(
                context = context,
                alarmManager = alarmManager,
                requestCode = item.requestCode,
                triggerAtMillis = item.triggerAtMillis,
                canExact = canExact,
                useAlarmClock = shouldUseAlarmClock,
                prayerType = item.prayerType,
                cityName = city.displayName,
                cityCacheKey = logicalCityKey,
                prayerTime = item.prayerTime,
                isReminder = item.isReminder,
                isFridayReminder = item.isFridayReminder,
                isSahurAlarm = item.isSahurAlarm,
                reminderMinutes = item.reminderMinutes
            )
        }

        // If a timed mute (mutedUntilEpochMillis) is active in the future, arm a dedicated
        // wake-up alarm right when it expires so remaining prayers for the day automatically re-arm.
        scheduleMuteExpiryAlarm(
            context = context,
            alarmManager = alarmManager,
            mutedUntilEpochMillis = prefs.mutedUntilEpochMillis,
            nowMillis = nowMillis,
            canExact = canExact
        )

        // Schedule or cancel automatic phone silencing for daily prayers + separate Friday Cuma silent option
        scheduleAutoSilentAlarms(
            context = context,
            alarmManager = alarmManager,
            prefs = prefs,
            city = city,
            today = today,
            tomorrow = tomorrow,
            nowCal = todayBaseCal,
            tomorrowCal = tomorrowCal,
            nowMillis = nowMillis,
            mutedToday = mutedToday,
            canExact = canExact,
            justFiredSilentKey = justFiredSilentKey
        )

        DirectBootAlarmMirror.persistSnapshot(context, prefs, today, tomorrow)

        lastScheduleFingerprint = fingerprint
        return true
    }

    private fun buildScheduleFingerprint(
        prefs: UserPreferences,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes,
        canExact: Boolean,
        nowMillis: Long
    ): String {
        val alertSig = PrayerType.entries.joinToString(";") { t ->
            val c = prefs.alertConfigs[t]
            "${t.key}:${c?.alertMode?.key}:${c?.soundId}:${c?.customRingtoneUri.orEmpty()}:${c?.preReminderMinutes}:${c?.preReminderMode?.key}:${c?.preReminderSoundId}"
        }
        val isCurrentlyTimedMuted = prefs.mutedUntilEpochMillis > nowMillis
        val todayBaseCal = parseIsoDateCalendar(today.dateIso)
        val nextUpcomingPrayerKey = if (todayBaseCal != null) {
            PrayerType.entries.firstOrNull { type ->
                triggerMillisFor(todayBaseCal, today.timeFor(type)) > nowMillis + NORMAL_FUTURE_BUFFER_MS
            }?.key ?: "tomorrow"
        } else {
            ""
        }
        return listOf(
            prefs.selectedCityId,
            prefs.selectedDistrictName,
            prefs.selectedLocalityName.orEmpty(),
            prefs.temkinOffsetMinutes,
            prefs.useAlarmClockForPrayers,
            prefs.preReminderEnabled,
            prefs.fridayReminderEnabled,
            prefs.fridayReminderMinutes,
            prefs.fridayMuteOgleOnTime,
            prefs.fridayReminderMode.key,
            prefs.fridayReminderSoundId,
            prefs.autoSilentEnabled,
            prefs.autoSilentDurationMinutes,
            prefs.fridayAutoSilentEnabled,
            prefs.fridayAutoSilentDurationMinutes,
            prefs.mutedUntilDateIso.orEmpty(),
            prefs.mutedUntilEpochMillis,
            isCurrentlyTimedMuted,
            prefs.skippedPrayersDateIso.orEmpty(),
            prefs.skippedPrayersToday.joinToString(",") { it.key },
            prefs.sahurAlarmEnabled,
            prefs.sahurAlarmMinutesBeforeImsak,
            prefs.sahurAlarmSoundId,
            canExact,
            nextUpcomingPrayerKey,
            today.dateIso,
            today.imsak,
            today.gunes,
            today.ogle,
            today.ikindi,
            today.aksam,
            today.yatsi,
            tomorrow.dateIso,
            tomorrow.imsak,
            tomorrow.gunes,
            tomorrow.ogle,
            tomorrow.ikindi,
            tomorrow.aksam,
            tomorrow.yatsi,
            alertSig
        ).joinToString("|")
    }

    private fun scheduleMuteExpiryAlarm(
        context: Context,
        alarmManager: AlarmManager,
        mutedUntilEpochMillis: Long,
        nowMillis: Long,
        canExact: Boolean
    ) {
        val cancelIntent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = ACTION_MUTE_EXPIRED_RESCHEDULE
        }
        val existingPi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_MUTE_EXPIRED,
            cancelIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existingPi != null) {
            runCatching { alarmManager.cancel(existingPi) }
            runCatching { existingPi.cancel() }
        }
        if (mutedUntilEpochMillis <= nowMillis + 1_000L) return

        val triggerAt = mutedUntilEpochMillis + 1_500L
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_MUTE_EXPIRED,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }.onFailure {
            runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi) }
        }
    }



    private fun scheduleAutoSilentAlarms(
        context: Context,
        alarmManager: AlarmManager,
        prefs: UserPreferences,
        city: com.example.model.TurkishCity,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes,
        nowCal: Calendar,
        tomorrowCal: Calendar,
        nowMillis: Long,
        mutedToday: Boolean,
        canExact: Boolean,
        justFiredSilentKey: String? = null
    ) {
        val silentPrayers = listOf(
            PrayerType.IMSAK,
            PrayerType.OGLE,
            PrayerType.IKINDI,
            PrayerType.AKSAM,
            PrayerType.YATSI
        )

        for (type in silentPrayers) {
            val reqCode = 3000 + type.ordinal
            cancelAutoSilentAlarm(context, alarmManager, reqCode)
            if (!prefs.autoSilentEnabled) continue

            // If user has ezan sound active for this prayer, delay silencing by 15s so chimes finish first
            val alertMode = prefs.alertConfigs[type]?.alertMode ?: AlertMode.SOUND
            val soundDelayMs = if (alertMode == AlertMode.SOUND) 15_000L else 0L
            val futureBufferMs = if (justFiredSilentKey == "silent:${type.key}") {
                JUST_FIRED_SILENT_SKIP_BUFFER_MS
            } else {
                NORMAL_FUTURE_BUFFER_MS
            }
            val todayTrigger = triggerMillisFor(nowCal, today.timeFor(type)) + soundDelayMs
            val suppressToday = mutedToday || prefs.isPrayerSuppressedAt(
                type = type,
                triggerDateIso = today.dateIso,
                triggerMillis = todayTrigger,
                todayIso = today.dateIso
            )

            val avoidFridayForDailySilent = type == PrayerType.OGLE && prefs.fridayAutoSilentEnabled
            val triggerAt = if (avoidFridayForDailySilent) {
                // Skip Friday (handled by REQUEST_CODE_FRIDAY_SILENT) and arm the next non-Friday Öğle right away
                resolveNextTriggerAvoidingFriday(
                    city = city,
                    type = type,
                    today = today,
                    tomorrow = tomorrow,
                    nowCal = nowCal,
                    nowMillis = nowMillis,
                    temkinOffsetMinutes = prefs.temkinOffsetMinutes,
                    deltaMillis = soundDelayMs,
                    skipToday = suppressToday,
                    futureBufferMs = futureBufferMs
                ).first
            } else {
                if (!suppressToday && todayTrigger > nowMillis + futureBufferMs) {
                    todayTrigger
                } else {
                    triggerMillisFor(tomorrowCal, tomorrow.timeFor(type)) + soundDelayMs
                }
            }

            scheduleAutoSilentSingle(
                context = context,
                alarmManager = alarmManager,
                requestCode = reqCode,
                triggerAtMillis = triggerAt,
                canExact = canExact,
                durationMinutes = prefs.autoSilentDurationMinutes,
                label = "${type.turkishName} vakti",
                isFridaySilent = false,
                prayerKey = type.key
            )
        }

        // Separate independent Friday (Cuma) auto-silent alarm (works even if daily auto-silent is OFF)
        cancelAutoSilentAlarm(context, alarmManager, REQUEST_CODE_FRIDAY_SILENT)
        if (prefs.fridayAutoSilentEnabled) {
            val ogleMode = prefs.alertConfigs[PrayerType.OGLE]?.alertMode ?: AlertMode.SOUND
            val soundDelayMs = if (!prefs.shouldSuppressFridayOgleAlert && ogleMode == AlertMode.SOUND) 15_000L else 0L
            val fridayFutureBufferMs = if (justFiredSilentKey == "silent:friday") {
                JUST_FIRED_SILENT_SKIP_BUFFER_MS
            } else {
                NORMAL_FUTURE_BUFFER_MS
            }
            val todayFridayOgleTrigger = triggerMillisFor(nowCal, today.ogle) + soundDelayMs
            val suppressFridayToday = mutedToday || prefs.isPrayerSuppressedAt(
                type = PrayerType.OGLE,
                triggerDateIso = today.dateIso,
                triggerMillis = todayFridayOgleTrigger,
                todayIso = today.dateIso
            )
            val (fridayTriggerAt, _) = resolveNextFridayTrigger(
                city = city,
                today = today,
                tomorrow = tomorrow,
                nowCal = nowCal,
                nowMillis = nowMillis,
                temkinOffsetMinutes = prefs.temkinOffsetMinutes,
                deltaMillisFromOgle = soundDelayMs,
                skipToday = suppressFridayToday,
                futureBufferMs = fridayFutureBufferMs
            )

            scheduleAutoSilentSingle(
                context = context,
                alarmManager = alarmManager,
                requestCode = REQUEST_CODE_FRIDAY_SILENT,
                triggerAtMillis = fridayTriggerAt,
                canExact = canExact,
                durationMinutes = prefs.fridayAutoSilentDurationMinutes,
                label = "Cuma vakti",
                isFridaySilent = true,
                prayerKey = PrayerType.OGLE.key
            )
        }
    }

    private fun resolveNextTriggerAvoidingFriday(
        city: com.example.model.TurkishCity,
        type: PrayerType,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes,
        nowCal: Calendar,
        nowMillis: Long,
        temkinOffsetMinutes: Int,
        deltaMillis: Long,
        skipToday: Boolean,
        futureBufferMs: Long = NORMAL_FUTURE_BUFFER_MS
    ): Pair<Long, String> {
        for (dayOffset in 0..7) {
            if (skipToday && dayOffset == 0) continue
            val targetCal = (nowCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            if (targetCal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY) continue
            val timeStr = when (dayOffset) {
                0 -> today.timeFor(type)
                1 -> tomorrow.timeFor(type)
                else -> DiyanetPrayerCalculator.calculateDay(
                    city,
                    targetCal.get(Calendar.YEAR),
                    targetCal.get(Calendar.MONTH) + 1,
                    targetCal.get(Calendar.DAY_OF_MONTH),
                    temkinOffsetMinutes
                ).timeFor(type)
            }
            val triggerMillis = triggerMillisFor(targetCal, timeStr) + deltaMillis
            if (triggerMillis > nowMillis + futureBufferMs) {
                return triggerMillis to timeStr
            }
        }
        val fallbackCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 2) }
        val fallbackTime = DiyanetPrayerCalculator.calculateDay(
            city,
            fallbackCal.get(Calendar.YEAR),
            fallbackCal.get(Calendar.MONTH) + 1,
            fallbackCal.get(Calendar.DAY_OF_MONTH),
            temkinOffsetMinutes
        ).timeFor(type)
        return (triggerMillisFor(fallbackCal, fallbackTime) + deltaMillis) to fallbackTime
    }

    private fun resolveNextFridayTrigger(
        city: com.example.model.TurkishCity,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes,
        nowCal: Calendar,
        nowMillis: Long,
        temkinOffsetMinutes: Int,
        deltaMillisFromOgle: Long,
        skipToday: Boolean = false,
        futureBufferMs: Long = NORMAL_FUTURE_BUFFER_MS
    ): Pair<Long, String> {
        val currentDow = nowCal.get(Calendar.DAY_OF_WEEK)
        val daysUntilFriday = (Calendar.FRIDAY - currentDow + 7) % 7

        fun computeForOffset(dayOffset: Int): Pair<Long, String> {
            val targetCal = (nowCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val ogleTime = when (dayOffset) {
                0 -> today.ogle
                1 -> tomorrow.ogle
                else -> DiyanetPrayerCalculator.calculateDay(
                    city,
                    targetCal.get(Calendar.YEAR),
                    targetCal.get(Calendar.MONTH) + 1,
                    targetCal.get(Calendar.DAY_OF_MONTH),
                    temkinOffsetMinutes
                ).ogle
            }
            val triggerMillis = triggerMillisFor(targetCal, ogleTime) + deltaMillisFromOgle
            return triggerMillis to ogleTime
        }

        val firstCandidate = computeForOffset(daysUntilFriday)
        return if (!(skipToday && daysUntilFriday == 0) && firstCandidate.first > nowMillis + futureBufferMs) {
            firstCandidate
        } else {
            computeForOffset(daysUntilFriday + 7)
        }
    }

    private fun scheduleAutoSilentSingle(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        canExact: Boolean,
        durationMinutes: Int,
        label: String,
        isFridaySilent: Boolean,
        prayerKey: String
    ) {
        if (triggerAtMillis <= 0L) return
        val intent = Intent(context, PrayerAutoSilentReceiver::class.java).apply {
            action = PrayerAutoSilentManager.ACTION_START_SILENT
            putExtra(PrayerAutoSilentManager.EXTRA_SILENT_DURATION_MINUTES, durationMinutes)
            putExtra(PrayerAutoSilentManager.EXTRA_SILENT_LABEL, label)
            putExtra(PrayerAutoSilentManager.EXTRA_IS_FRIDAY_SILENT, isFridaySilent)
            putExtra(PrayerAutoSilentManager.EXTRA_SILENT_PRAYER_KEY, prayerKey)
            putExtra(EXTRA_SCHEDULED_TRIGGER_MILLIS, triggerAtMillis)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        }.onFailure {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        }
    }

    private fun cancelAutoSilentAlarm(context: Context, alarmManager: AlarmManager, requestCode: Int) {
        val intent = Intent(context, PrayerAutoSilentReceiver::class.java).apply {
            action = PrayerAutoSilentManager.ACTION_START_SILENT
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            runCatching { alarmManager.cancel(pi) }
            runCatching { pi.cancel() }
        }
    }

    private fun scheduleSingle(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        canExact: Boolean,
        useAlarmClock: Boolean,
        prayerType: PrayerType,
        cityName: String,
        cityCacheKey: String,
        prayerTime: String,
        isReminder: Boolean,
        isFridayReminder: Boolean,
        isSahurAlarm: Boolean,
        reminderMinutes: Int
    ) {
        if (triggerAtMillis <= 0L) return
        val scheduledCal = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            timeInMillis = triggerAtMillis
        }
        val scheduledDateIso = DiyanetPrayerCalculator.formatIsoDate(
            scheduledCal.get(Calendar.YEAR),
            scheduledCal.get(Calendar.MONTH) + 1,
            scheduledCal.get(Calendar.DAY_OF_MONTH)
        )
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_PRAYER_KEY, prayerType.key)
            putExtra(EXTRA_CITY_NAME, cityName)
            putExtra(EXTRA_CITY_CACHE_KEY, cityCacheKey)
            putExtra(EXTRA_PRAYER_TIME, prayerTime)
            putExtra(EXTRA_IS_REMINDER, isReminder)
            putExtra(EXTRA_IS_FRIDAY_REMINDER, isFridayReminder)
            putExtra(EXTRA_IS_SAHUR_ALARM, isSahurAlarm)
            putExtra(EXTRA_REMINDER_MINUTES, reminderMinutes)
            putExtra(EXTRA_SCHEDULED_TRIGGER_MILLIS, triggerAtMillis)
            putExtra(EXTRA_SCHEDULED_DATE_ISO, scheduledDateIso)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        runCatching {
            if (useAlarmClock && canExact) {
                val showIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val showPi = PendingIntent.getActivity(
                    context,
                    REQUEST_CODE_ALARM_CLOCK_SHOW,
                    showIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showPi)
                alarmManager.setAlarmClock(info, pi)
            } else if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        }.onFailure {
            runCatching {
                if (canExact) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }
            }.onFailure {
                runCatching {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }
            }
        }
    }

    private fun cancelAlarm(context: Context, alarmManager: AlarmManager, requestCode: Int) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            runCatching { alarmManager.cancel(pi) }
            runCatching { pi.cancel() }
        }
    }

    private fun parseIsoDateCalendar(dateIso: String): Calendar? {
        val parts = dateIso.trim().split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m - 1)
            set(Calendar.DAY_OF_MONTH, d)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    internal fun triggerMillisFor(baseCal: Calendar, hhmm: String): Long {
        val parts = hhmm.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull()
        val m = parts.getOrNull(1)?.take(2)?.toIntOrNull()
        if (h == null || m == null || h !in 0..23 || m !in 0..59) {
            return 0L
        }
        val cal = (baseCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
