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
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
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
        val isMuteExpiredReschedule = intent.action == PrayerAlarmScheduler.ACTION_MUTE_EXPIRED_RESCHEDULE
        val isRealTestAlarm = intent.action == PrayerAlarmScheduler.ACTION_REAL_TEST_ALARM
        val prayerType = PrayerType.fromKey(intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_KEY))
        val cityNameExtra = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_CITY_NAME)
        val cityCacheKeyExtra = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_CITY_CACHE_KEY)
        val prayerTimeExtra = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_TIME).orEmpty()
        val isReminder = intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_REMINDER, false)
        val isFridayReminder = intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_FRIDAY_REMINDER, false)
        val isSahurAlarm = intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_SAHUR_ALARM, false)
        val reminderMinutes = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_REMINDER_MINUTES, 0)
        val scheduledTriggerMillisExtra = intent.getLongExtra(
            PrayerAlarmScheduler.EXTRA_SCHEDULED_TRIGGER_MILLIS,
            0L
        )
        val scheduledDateIsoExtra = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_SCHEDULED_DATE_ISO)
            ?.takeIf { it.isNotBlank() }

        CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }).launch {
            try {
                // Direct Boot path (phone rebooted overnight & still PIN-locked before user unlock):
                // CE storage (DataStore/Room) is unavailable, so dispatch directly from Device-Protected mirror.
                val userUnlocked = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                    val um = context.getSystemService(android.os.UserManager::class.java)
                    runCatching { um?.isUserUnlocked ?: true }.getOrDefault(true)
                } else {
                    true
                }
                if (!userUnlocked) {
                    val dpPrefs = DirectBootAlarmMirror.readDispatchPrefs(context, prayerType)
                    val posted = PrayerNotificationHelper.showPrayerNotification(
                        context = context,
                        prayerType = prayerType,
                        cityName = cityNameExtra.orEmpty(),
                        prayerTime = prayerTimeExtra,
                        config = PrayerAlertConfig(
                            prayerType = prayerType,
                            alertMode = com.example.model.AlertMode.SOUND,
                            soundId = dpPrefs.soundId
                        ),
                        useAlarmStream = dpPrefs.useAlarmStream || isSahurAlarm,
                        isPreReminder = isReminder,
                        reminderMinutes = reminderMinutes,
                        isFridaySpecial = isFridayReminder,
                        isSahurAlarm = isSahurAlarm,
                        ezanVolumePercent = dpPrefs.volumePercent,
                        fullScreenSilenceEnabled = dpPrefs.fullScreenEnabled
                    )
                    AlarmDiagnosticLog.record(
                        context,
                        "${prayerType.turkishName} · DirectBoot · posted=$posted"
                    )
                    DirectBootAlarmMirror.scheduleFromDeviceProtectedMirror(context)
                    return@launch
                }

                // Real 10-second end-to-end AlarmManager.setAlarmClock() test path
                if (isRealTestAlarm && app != null) {
                    val prefs = app.container.preferencesRepository.getSnapshot()
                    val baseCfg = prefs.alertConfigs[prayerType] ?: PrayerAlertConfig(prayerType)
                    val testCfg = baseCfg.copy(alertMode = com.example.model.AlertMode.SOUND)
                    val delayMs = if (scheduledTriggerMillisExtra > 0L) {
                        System.currentTimeMillis() - scheduledTriggerMillisExtra
                    } else 0L
                    val posted = PrayerNotificationHelper.showPrayerNotification(
                        context = context,
                        prayerType = prayerType,
                        cityName = cityNameExtra.orEmpty(),
                        prayerTime = prayerTimeExtra,
                        config = testCfg,
                        useAlarmStream = prefs.useAlarmAudioStream,
                        isPreReminder = false,
                        isTest = true,
                        pauseDuringCall = prefs.pauseEzanDuringCall,
                        silenceOnFlip = prefs.silenceEzanOnFlip,
                        silenceOnVolumeKey = prefs.silenceEzanOnVolumeKey,
                        silenceOnPowerKey = prefs.silenceEzanOnPowerKey,
                        ezanVolumePercent = prefs.ezanVolumePercent,
                        fullScreenSilenceEnabled = prefs.fullScreenSilenceEnabled,
                        fadeInDurationSeconds = if (prefs.fadeInEzanEnabled) prefs.fadeInDurationSeconds else 0
                    )
                    AlarmDiagnosticLog.record(
                        context,
                        "Gerçek Alarm Testi · gecikme=${delayMs}ms · posted=$posted"
                    )
                    return@launch
                }

                PrayerAutoSilentManager.reconcileOnBootOrResume(context)
                if (app != null) {
                    val container = app.container
                    var prefs = container.preferencesRepository.getSnapshot()
                    val now = DiyanetPrayerCalculator.nowInTurkey()

                    // Handle timed mute expiry: clear expired mute and immediately re-arm remaining alarms
                    if (isMuteExpiredReschedule) {
                        if (prefs.mutedUntilEpochMillis > 0L && now.timeInMillis >= prefs.mutedUntilEpochMillis) {
                            container.preferencesRepository.setMutedUntilEpochMillis(0L)
                            prefs = prefs.copy(mutedUntilEpochMillis = 0L)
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
                        PrayerAlarmScheduler.invalidateScheduleCache()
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
                        return@launch
                    }

                    val city = prefs.resolveSelectedCity(TurkeyCitiesData.findById(prefs.selectedCityId))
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
                    val livePrayerTime = todayTimes.timeFor(prayerType)
                    val resolvedPrayerTime = livePrayerTime.ifBlank { prayerTimeExtra }
                    val firedKey = PrayerAlarmScheduler.buildFiredKey(
                        prayerType = prayerType,
                        isReminder = isReminder,
                        isFridayReminder = isFridayReminder,
                        isSahurAlarm = isSahurAlarm
                    )

                    val todayPrayerMainMillis = computePrayerTriggerMillisOnDay(now, resolvedPrayerTime)
                    val offsetMs = if (isReminder || isFridayReminder || isSahurAlarm) {
                        reminderMinutes.coerceAtLeast(0) * 60_000L
                    } else {
                        0L
                    }
                    val liveExpectedTriggerMillis = if (todayPrayerMainMillis > 0L) {
                        todayPrayerMainMillis - offsetMs
                    } else {
                        0L
                    }
                    // If the live Room DB was upgraded to official Diyanet times after this alarm was
                    // scheduled (e.g. offline estimate 18:54 -> official Diyanet 18:55), use the later
                    // authoritative live time so the alarm never rings 1 minute early.
                    val expectedTriggerMillis = when {
                        scheduledTriggerMillisExtra > 0L && liveExpectedTriggerMillis > 0L -> {
                            val driftMs = liveExpectedTriggerMillis - scheduledTriggerMillisExtra
                            if (driftMs in 1L..(30 * 60_000L)) {
                                liveExpectedTriggerMillis
                            } else {
                                scheduledTriggerMillisExtra
                            }
                        }
                        scheduledTriggerMillisExtra > 0L -> scheduledTriggerMillisExtra
                        else -> liveExpectedTriggerMillis
                    }
                    val expectedLogicalCityKey = PrayerAlarmScheduler.buildLogicalCityKey(city)
                    val isStaleCityAlarm = !cityCacheKeyExtra.isNullOrBlank() &&
                        cityCacheKeyExtra != expectedLogicalCityKey &&
                        cityCacheKeyExtra != city.cacheKey

                    val canExactAlarms = PrayerAlarmScheduler.canScheduleExactAlarms(context)
                    val isPowerSave = runCatching {
                        context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
                    }.getOrDefault(false)
                    val lateGraceMs = when {
                        !canExactAlarms || isPowerSave -> MAX_INEXACT_LATE_GRACE_MS
                        isReminder || isFridayReminder -> MAX_LATE_GRACE_MS
                        else -> MAX_PRIMARY_LATE_GRACE_MS
                    }
                    val deliveryDecision = if (isStaleCityAlarm) {
                        AlarmDeliveryDecision.SKIP_STALE_EARLY
                    } else {
                        evaluateDeliveryFreshness(
                            scheduledTriggerMillis = expectedTriggerMillis,
                            nowMillis = now.timeInMillis,
                            isPreOrFridayReminder = isReminder || isFridayReminder,
                            prayerMainTriggerMillis = todayPrayerMainMillis,
                            maxLateGraceMs = lateGraceMs
                        )
                    }
                    val delayMs = if (expectedTriggerMillis > 0L) {
                        now.timeInMillis - expectedTriggerMillis
                    } else 0L

                    if (deliveryDecision == AlarmDeliveryDecision.FIRE_ON_TIME &&
                        !isSuppressed &&
                        !suppressedForFriday
                    ) {
                        // If Android/OEM AlarmManager delivered the broadcast slightly early
                        // (e.g. 18:54:57 for 18:55:00), wait cleanly (capped at 3s to stay well
                        // inside the 10s BroadcastReceiver ANR window) before ringing.
                        val earlyWaitMs = if (expectedTriggerMillis > 0L) {
                            expectedTriggerMillis - System.currentTimeMillis()
                        } else {
                            0L
                        }
                        if (earlyWaitMs in 100L..MAX_RECEIVER_EARLY_WAIT_MS) {
                            delay(earlyWaitMs)
                        }

                        val effectiveNow = DiyanetPrayerCalculator.nowInTurkey()
                        val effectiveTodayIso = DiyanetPrayerCalculator.formatIsoDate(
                            effectiveNow.get(Calendar.YEAR),
                            effectiveNow.get(Calendar.MONTH) + 1,
                            effectiveNow.get(Calendar.DAY_OF_MONTH)
                        )
                        // Guard midnight overflow (e.g. 23:59 alarm firing at 00:00:02): anchor
                        // ledger date to scheduledDateIsoExtra so next day's prayer is never poisoned.
                        val ledgerDateIso = scheduledDateIsoExtra ?: effectiveTodayIso
                        val dispatchScopeTag = "$expectedLogicalCityKey|$resolvedPrayerTime"
                        if (tryClaimDispatch(
                                dateIso = ledgerDateIso,
                                firedKey = firedKey,
                                nowMillis = effectiveNow.timeInMillis,
                                context = context,
                                scopeTag = dispatchScopeTag
                            )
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

                            val posted = PrayerNotificationHelper.showPrayerNotification(
                                context = context,
                                prayerType = prayerType,
                                cityName = city.displayName,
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
                            val am = context.getSystemService(android.media.AudioManager::class.java)
                            val ringerTag = when (am?.ringerMode) {
                                android.media.AudioManager.RINGER_MODE_SILENT -> "Sessiz"
                                android.media.AudioManager.RINGER_MODE_VIBRATE -> "Titreşim"
                                else -> "Normal"
                            }
                            AlarmDiagnosticLog.record(
                                context,
                                "${prayerType.turkishName} ($resolvedPrayerTime) · ÇALDİ · gecikme=${delayMs}ms · $ringerTag · posted=$posted"
                            )
                        } else {
                            AlarmDiagnosticLog.record(
                                context,
                                "${prayerType.turkishName} ($resolvedPrayerTime) · TEKRAR_ATLANDI · gecikme=${delayMs}ms"
                            )
                        }
                    } else {
                        val skipReason = when {
                            isStaleCityAlarm -> "ESKİ_ŞEHİR"
                            isSuppressed -> "SUSTURULMUŞ"
                            suppressedForFriday -> "CUMA_ATLANDI"
                            else -> deliveryDecision.name
                        }
                        AlarmDiagnosticLog.record(
                            context,
                            "${prayerType.turkishName} ($resolvedPrayerTime) · $skipReason · gecikme=${delayMs}ms"
                        )
                    }

                    // Always chain-schedule next upcoming alarms & sync live countdown/widgets
                    // using the refreshed post-delay clock so live notifications never stick on "1 dk".
                    val rescheduleNow = DiyanetPrayerCalculator.nowInTurkey()
                    PrayerAlarmScheduler.scheduleUpcomingAlarms(
                        context = context,
                        prefs = prefs,
                        today = todayTimes,
                        tomorrow = tomorrowTimes,
                        forceReschedule = true,
                        nowCalOverride = rescheduleNow,
                        justFiredKey = if (deliveryDecision == AlarmDeliveryDecision.SKIP_STALE_EARLY) {
                            null
                        } else {
                            firedKey
                        }
                    )
                    LiveCountdownNotificationHelper.syncNotification(
                        context = context,
                        prefs = prefs,
                        today = todayTimes,
                        tomorrow = tomorrowTimes,
                        now = rescheduleNow
                    )
                    com.example.widget.VakitWidgetProvider.requestUpdateAll(context)
                }
            } catch (err: Throwable) {
                // Defensive guard: never crash receiver, but always log to AlarmDiagnosticLog.
                AlarmDiagnosticLog.record(
                    context,
                    "${prayerType.turkishName} · HATA: ${err.javaClass.simpleName}: ${err.message.orEmpty()}"
                )
            } finally {
                runCatching {
                    if (dispatchWakeLock?.isHeld == true) dispatchWakeLock.release()
                }
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        private const val DISPATCH_LEDGER_PREFS = "vakit_alarm_dispatch_ledger"
        private const val DISPATCH_DEDUP_WINDOW_MS = 10 * 60_000L
        const val MAX_LATE_GRACE_MS = 2 * 60_000L
        const val MAX_PRIMARY_LATE_GRACE_MS = 10 * 60_000L
        const val MAX_INEXACT_LATE_GRACE_MS = 15 * 60_000L
        const val MAX_EARLY_GRACE_MS = 5_000L
        private const val MAX_RECEIVER_EARLY_WAIT_MS = 3_000L

        private val dispatchedLock = Any()
        private val dispatchedTimestamps = HashMap<String, Long>()

        /**
         * Determines whether a received prayer alarm is still fresh enough to play audio / notify.
         * - Rejects alarms delayed beyond [maxLateGraceMs] (2 min when exact alarms are enabled,
         *   15 min when Android 14+ falls back to inexact Doze-batched alarms).
         * - Rejects pre-reminders / Friday reminders if the target prayer has already started.
         * - Rejects early anomalies (> 5 s before scheduled trigger) so 55-minute ezan never rings at 54.
         */
        fun evaluateDeliveryFreshness(
            scheduledTriggerMillis: Long,
            nowMillis: Long,
            isPreOrFridayReminder: Boolean = false,
            prayerMainTriggerMillis: Long = 0L,
            maxLateGraceMs: Long = MAX_LATE_GRACE_MS
        ): AlarmDeliveryDecision {
            if (scheduledTriggerMillis <= 0L) return AlarmDeliveryDecision.FIRE_ON_TIME
            val delayMs = nowMillis - scheduledTriggerMillis
            if (delayMs > maxLateGraceMs) {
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
            context: Context? = null,
            scopeTag: String = ""
        ): Boolean {
            val compoundKey = if (scopeTag.isBlank()) {
                "$dateIso|$firedKey"
            } else {
                "$dateIso|$firedKey|$scopeTag"
            }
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
