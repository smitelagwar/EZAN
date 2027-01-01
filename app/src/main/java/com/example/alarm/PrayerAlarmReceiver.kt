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

                    if (!isSuppressed && !suppressedForFriday &&
                        tryClaimDispatch(todayIso, firedKey, now.timeInMillis)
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

                    // Chain-schedule next day's alarms cleanly without skipping any other imminent prayer
                    PrayerAlarmScheduler.scheduleUpcomingAlarms(
                        context = context,
                        prefs = prefs,
                        today = todayTimes,
                        tomorrow = tomorrowTimes,
                        forceReschedule = true,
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
        private const val DISPATCH_DEDUP_WINDOW_MS = 10 * 60_000L
        private val dispatchedLock = Any()
        private val dispatchedTimestamps = HashMap<String, Long>()

        /**
         * Claims exclusive dispatch rights for a specific prayer alarm on [dateIso] so delayed
         * AlarmManager retries or foreground catch-up ticks can never double-ring the same alert.
         */
        fun tryClaimDispatch(dateIso: String, firedKey: String, nowMillis: Long): Boolean {
            val compoundKey = "$dateIso|$firedKey"
            synchronized(dispatchedLock) {
                val prev = dispatchedTimestamps[compoundKey]
                if (prev != null && (nowMillis - prev) in 0L..DISPATCH_DEDUP_WINDOW_MS) {
                    return false
                }
                // Prune stale entries from prior days (API 23 safe — avoids Java 8 removeIf)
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

        internal fun clearDispatchHistoryForTest() {
            synchronized(dispatchedLock) {
                dispatchedTimestamps.clear()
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
