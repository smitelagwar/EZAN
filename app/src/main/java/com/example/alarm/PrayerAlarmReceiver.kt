package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.VakitApplication
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class PrayerAlarmReceiver : BroadcastReceiver() {

    enum class AlarmDeliveryDecision {
        FIRE_ON_TIME,
        SKIP_STALE_LATE,
        SKIP_STALE_EARLY
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val dispatchWakeLock = runCatching {
            context.applicationContext.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vakit:alarm_dispatch")
                ?.apply {
                    setReferenceCounted(false)
                    acquire(12_000L)
                }
        }.getOrNull()

        val app = context.applicationContext as? VakitApplication
        val prayerType = PrayerType.fromKey(intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_KEY))
        val cityNameExtra = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_CITY_NAME)
        val prayerTimeExtra = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_TIME).orEmpty()
        val isReminder = intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_REMINDER, false)
        val isFridayReminder = intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_FRIDAY_REMINDER, false)
        val isSahurAlarm = intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_SAHUR_ALARM, false)
        val reminderMinutes = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_REMINDER_MINUTES, 0)
        val scheduledTriggerMillisExtra = intent.getLongExtra(
            PrayerAlarmScheduler.EXTRA_SCHEDULED_TRIGGER_MILLIS,
            0L
        )

        CoroutineScope(Dispatchers.IO).launch {
            try {
                PrayerAutoSilentManager.reconcileOnBootOrResume(context)
                if (app != null) {
                    val container = app.container
                    val prefs = container.preferencesRepository.getSnapshot()
                    val city = prefs.resolveSelectedCity(TurkeyCitiesData.findById(prefs.selectedCityId))
                    val now = DiyanetPrayerCalculator.nowInTurkey()
                    val todayIso = DiyanetPrayerCalculator.formatIsoDate(
                        now.get(Calendar.YEAR),
                        now.get(Calendar.MONTH) + 1,
                        now.get(Calendar.DAY_OF_MONTH)
                    )
                    val isSuppressed = prefs.isPrayerSuppressedAt(
                        type = prayerType,
                        triggerDateIso = todayIso,
                        triggerMillis = now.timeInMillis,
                        todayIso = todayIso
                    )
                    val suppressedForFriday = shouldSuppressForFriday(
                        prefs = prefs,
                        prayerType = prayerType,
                        isReminder = isReminder,
                        isFridayReminder = isFridayReminder,
                        isSahurAlarm = isSahurAlarm,
                        now = now
                    )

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
                    val resolvedPrayerTime = prayerTimeExtra.ifBlank { todayTimes.timeFor(prayerType) }
                    val firedKey = PrayerAlarmScheduler.buildFiredKey(
                        prayerType = prayerType,
                        isReminder = isReminder,
                        isFridayReminder = isFridayReminder,
                        isSahurAlarm = isSahurAlarm
                    )

                    val todayPrayerMainMillis = computePrayerTriggerMillisOnDay(now, resolvedPrayerTime)
                    val expectedTriggerMillis = if (scheduledTriggerMillisExtra > 0L) {
                        scheduledTriggerMillisExtra
                    } else if (todayPrayerMainMillis > 0L) {
                        val offsetMs = if (isReminder || isFridayReminder || isSahurAlarm) {
                            reminderMinutes.coerceAtLeast(0) * 60_000L
                        } else {
                            0L
                        }
                        todayPrayerMainMillis - offsetMs
                    } else {
                        0L
                    }
                    val deliveryDecision = evaluateDeliveryFreshness(
                        scheduledTriggerMillis = expectedTriggerMillis,
                        nowMillis = now.timeInMillis,
                        isPreOrFridayReminder = isReminder || isFridayReminder,
                        prayerMainTriggerMillis = todayPrayerMainMillis
                    )

                    if (deliveryDecision == AlarmDeliveryDecision.FIRE_ON_TIME &&
                        !isSuppressed &&
                        !suppressedForFriday &&
                        tryClaimDispatch(todayIso, firedKey, now.timeInMillis, context)
                    ) {
                        val dispatchConfig = resolveDispatchConfig(
                            prefs = prefs,
                            prayerType = prayerType,
                            isReminder = isReminder,
                            isFridayReminder = isFridayReminder,
                            isSahurAlarm = isSahurAlarm
                        )

                        val fadeInSeconds = prefs.effectiveFadeInSecondsFor(
                            prayerType = prayerType,
                            isPreReminder = isReminder || isFridayReminder,
                            isSahurAlarm = isSahurAlarm
                        )

                        PrayerNotificationHelper.showPrayerNotification(
                            context = context,
                            prayerType = prayerType,
                            cityName = cityNameExtra ?: city.displayName,
                            prayerTime = resolvedPrayerTime,
                            config = dispatchConfig,
                            useAlarmStream = prefs.useAlarmAudioStream || isSahurAlarm,
                            isPreReminder = isReminder,
                            reminderMinutes = reminderMinutes,
                            isFridaySpecial = isFridayReminder,
                            isSahurAlarm = isSahurAlarm,
                            pauseDuringCall = prefs.pauseEzanDuringCall,
                            silenceOnFlip = prefs.silenceEzanOnFlip,
                            silenceOnVolumeKey = prefs.silenceEzanOnVolumeKey,
                            silenceOnPowerKey = prefs.silenceEzanOnPowerKey,
                            ezanVolumePercent = prefs.ezanVolumePercent,
                            fullScreenSilenceEnabled = prefs.fullScreenSilenceEnabled,
                            fadeInDurationSeconds = fadeInSeconds
                        )
                    }

                    // Always chain-schedule next upcoming alarms & sync live countdown/widgets even if
                    // a delayed alarm was safely suppressed, so the next prayer stays armed on time.
                    PrayerAlarmScheduler.scheduleUpcomingAlarms(
                        context = context,
                        prefs = prefs,
                        today = todayTimes,
                        tomorrow = tomorrowTimes,
                        forceReschedule = true,
                        nowCalOverride = now,
                        justFiredKey = firedKey
                    )
                    LiveCountdownNotificationHelper.syncNotification(
                        context = context,
                        prefs = prefs,
                        today = todayTimes,
                        tomorrow = tomorrowTimes,
                        now = now
                    )
                    com.example.widget.VakitWidgetProvider.requestUpdateAll(context)
                }
            } finally {
                runCatching {
                    if (dispatchWakeLock?.isHeld == true) dispatchWakeLock.release()
                }
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val DISPATCH_LEDGER_PREFS = "vakit_alarm_dispatch_ledger"
        private const val DISPATCH_DEDUP_WINDOW_MS = 10 * 60_000L
        const val MAX_LATE_GRACE_MS = 2 * 60_000L
        const val MAX_EARLY_GRACE_MS = 2 * 60_000L

        private val dispatchedLock = Any()
        private val dispatchedTimestamps = HashMap<String, Long>()

        /**
         * Determines whether a received prayer alarm is still fresh enough to play audio / notify.
         * - Rejects alarms delayed beyond [MAX_LATE_GRACE_MS] (2 min) by Android Doze, inexact alarm
         *   batching, or OEM battery savers so a 15:08 prayer never blasts at 15:12 claiming "şimdi".
         * - Rejects pre-reminders / Friday reminders if the target prayer has already started.
         * - Rejects far-early clock-rewind anomalies (> 2 min before scheduled trigger).
         */
        fun evaluateDeliveryFreshness(
            scheduledTriggerMillis: Long,
            nowMillis: Long,
            isPreOrFridayReminder: Boolean = false,
            prayerMainTriggerMillis: Long = 0L
        ): AlarmDeliveryDecision {
            if (scheduledTriggerMillis <= 0L) return AlarmDeliveryDecision.FIRE_ON_TIME
            val delayMs = nowMillis - scheduledTriggerMillis
            if (delayMs > MAX_LATE_GRACE_MS) {
                return AlarmDeliveryDecision.SKIP_STALE_LATE
            }
            if (delayMs < -MAX_EARLY_GRACE_MS) {
                return AlarmDeliveryDecision.SKIP_STALE_EARLY
            }
            if (isPreOrFridayReminder &&
                prayerMainTriggerMillis > 0L &&
                nowMillis >= prayerMainTriggerMillis
            ) {
                return AlarmDeliveryDecision.SKIP_STALE_LATE
            }
            return AlarmDeliveryDecision.FIRE_ON_TIME
        }

        internal fun computePrayerTriggerMillisOnDay(dayCal: Calendar, hhmm: String): Long {
            val parts = hhmm.take(5).split(":")
            val h = parts.getOrNull(0)?.toIntOrNull() ?: return 0L
            val m = parts.getOrNull(1)?.toIntOrNull() ?: return 0L
            if (h !in 0..23 || m !in 0..59) return 0L
            return (dayCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, h)
                set(Calendar.MINUTE, m)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        /**
         * Claims exclusive dispatch rights for a specific prayer alarm on [dateIso] so delayed
         * AlarmManager retries, process restarts, or foreground catch-up ticks can never double-ring
         * the same alert on the same day.
         */
        fun tryClaimDispatch(
            dateIso: String,
            firedKey: String,
            nowMillis: Long,
            context: Context? = null
        ): Boolean {
            val compoundKey = "$dateIso|$firedKey"
            synchronized(dispatchedLock) {
                val memPrev = dispatchedTimestamps[compoundKey]
                if (memPrev != null && (nowMillis - memPrev) in 0L..DISPATCH_DEDUP_WINDOW_MS) {
                    return false
                }
                if (context != null) {
                    val prefs = context.applicationContext
                        .getSharedPreferences(DISPATCH_LEDGER_PREFS, Context.MODE_PRIVATE)
                    if (prefs.contains(compoundKey)) {
                        dispatchedTimestamps[compoundKey] = prefs.getLong(compoundKey, nowMillis)
                        return false
                    }
                    val editor = prefs.edit()
                    // Prune stale keys from prior days so preferences stay tiny
                    val allKeys = prefs.all.keys
                    if (allKeys.size > 24) {
                        val todayPrefix = "$dateIso|"
                        for (existingKey in allKeys) {
                            if (!existingKey.startsWith(todayPrefix)) {
                                editor.remove(existingKey)
                            }
                        }
                    }
                    editor.putLong(compoundKey, nowMillis).commit()
                }
                // Prune stale in-memory entries from prior days (API 24+ safe without removeIf)
                if (dispatchedTimestamps.size > 32) {
                    val iterator = dispatchedTimestamps.entries.iterator()
                    while (iterator.hasNext()) {
                        if ((nowMillis - iterator.next().value) > DISPATCH_DEDUP_WINDOW_MS) {
                            iterator.remove()
                        }
                    }
                }
                dispatchedTimestamps[compoundKey] = nowMillis
                return true
            }
        }

        internal fun clearDispatchHistoryForTest(context: Context? = null) {
            synchronized(dispatchedLock) {
                dispatchedTimestamps.clear()
                if (context != null) {
                    context.applicationContext
                        .getSharedPreferences(DISPATCH_LEDGER_PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .clear()
                        .commit()
                }
            }
        }

        internal fun shouldSuppressForFriday(
            prefs: com.example.model.UserPreferences,
            prayerType: PrayerType,
            isReminder: Boolean,
            isFridayReminder: Boolean,
            isSahurAlarm: Boolean,
            now: Calendar
        ): Boolean {
            if (isFridayReminder || isSahurAlarm) return false
            if (prayerType != PrayerType.OGLE) return false
            if (now.get(Calendar.DAY_OF_WEEK) != Calendar.FRIDAY) return false
            return if (isReminder) {
                prefs.fridayReminderEnabled
            } else {
                prefs.shouldSuppressFridayOgleAlert
            }
        }

        internal fun resolveDispatchConfig(
            prefs: com.example.model.UserPreferences,
            prayerType: PrayerType,
            isReminder: Boolean,
            isFridayReminder: Boolean,
            isSahurAlarm: Boolean
        ): PrayerAlertConfig {
            val baseConfig = prefs.alertConfigs[prayerType] ?: PrayerAlertConfig(prayerType)
            return when {
                isSahurAlarm -> baseConfig.copy(
                    alertMode = com.example.model.AlertMode.SOUND,
                    soundId = prefs.sahurAlarmSoundId,
                    customRingtoneUri = null,
                    customRingtoneName = null
                )
                isFridayReminder -> baseConfig.copy(
                    alertMode = prefs.fridayReminderMode,
                    soundId = prefs.fridayReminderSoundId,
                    customRingtoneUri = null,
                    customRingtoneName = null
                )
                isReminder -> baseConfig.copy(
                    alertMode = baseConfig.preReminderMode,
                    soundId = baseConfig.preReminderSoundId,
                    customRingtoneUri = null,
                    customRingtoneName = null
                )
                else -> baseConfig
            }
        }
    }
}
