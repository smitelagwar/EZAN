package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AlertMode
import com.example.model.AnimationLevel
import com.example.model.FastingViewMode
import com.example.model.LaunchSplashPalette
import com.example.model.LaunchSplashSpeed
import com.example.model.LiveNotificationStyle
import com.example.model.PerformanceMode
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.ThemeMode
import com.example.model.TurkishCity
import com.example.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.vakitDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vakit_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class PreferencesRepository(private val context: Context) {

    private val keySetupComplete = booleanPreferencesKey("has_completed_setup")
    private val keySelectedCity = stringPreferencesKey("selected_city_id")
    private val keySelectedProvinceName = stringPreferencesKey("selected_province_name")
    private val keySelectedDistrictName = stringPreferencesKey("selected_district_name")
    private val keySelectedLocalityName = stringPreferencesKey("selected_locality_name")
    private val keySelectedLat = doublePreferencesKey("selected_latitude")
    private val keySelectedLon = doublePreferencesKey("selected_longitude")
    private val keySelectedSehirId = stringPreferencesKey("selected_sehir_id")
    private val keySelectedIlceId = stringPreferencesKey("selected_ilce_id")
    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keyElderlyReadingMode = booleanPreferencesKey("elderly_reading_mode")
    private val keyAppBrightnessEnabled = booleanPreferencesKey("app_brightness_enabled")
    private val keyAppBrightnessPercent = intPreferencesKey("app_brightness_percent")
    private val keyEzanVolumePercent = intPreferencesKey("ezan_volume_percent")
    private val keyFadeInEzanEnabled = booleanPreferencesKey("fade_in_ezan_enabled")
    private val keyFadeInDurationSeconds = intPreferencesKey("fade_in_duration_seconds")
    private val keyFadeInImsakOnly = booleanPreferencesKey("fade_in_imsak_only")
    private val keyAlarmAudioStream = booleanPreferencesKey("use_alarm_audio_stream")
    private val keyUseAlarmClock = booleanPreferencesKey("use_alarm_clock_for_prayers")
    private val keyPauseEzanDuringCall = booleanPreferencesKey("pause_ezan_during_call")
    private val keySilenceEzanOnFlip = booleanPreferencesKey("silence_ezan_on_flip")
    private val keySilenceEzanOnVolumeKey = booleanPreferencesKey("silence_ezan_on_volume_key")
    private val keySilenceEzanOnPowerKey = booleanPreferencesKey("silence_ezan_on_power_key")
    private val keyBackgroundAutoRefresh = booleanPreferencesKey("background_auto_refresh_enabled")
    private val keyLastBackgroundSyncMillis = longPreferencesKey("last_background_sync_millis")
    private val keyTravelAutoLocationEnabled = booleanPreferencesKey("travel_auto_location_enabled")
    private val keyLastTravelLocationCheckMillis = longPreferencesKey("last_travel_location_check_millis")
    private val keyTemkinOffset = intPreferencesKey("temkin_offset_minutes")
    private val keyAutoSilentEnabled = booleanPreferencesKey("auto_silent_enabled")
    private val keyAutoSilentDuration = intPreferencesKey("auto_silent_duration_minutes")
    private val keyPreReminderEnabled = booleanPreferencesKey("pre_reminder_enabled")
    private val keyDefaultPreReminderMinutes = intPreferencesKey("default_pre_reminder_minutes")
    private val keyFridayReminderEnabled = booleanPreferencesKey("friday_reminder_enabled")
    private val keyFridayReminderMinutes = intPreferencesKey("friday_reminder_minutes")
    private val keyFridayMuteOgleOnTime = booleanPreferencesKey("friday_mute_ogle_on_time")
    private val keyFridayReminderMode = stringPreferencesKey("friday_reminder_mode")
    private val keyFridayReminderSoundId = stringPreferencesKey("friday_reminder_sound_id")
    private val keyFridayAutoSilentEnabled = booleanPreferencesKey("friday_auto_silent_enabled")
    private val keyFridayAutoSilentDuration = intPreferencesKey("friday_auto_silent_duration_minutes")
    private val keyLiveCountdownNotification = booleanPreferencesKey("live_countdown_notification_enabled")
    private val keyLiveNotificationStyle = stringPreferencesKey("live_notification_style")
    private val keyLiveNotificationPromoted = booleanPreferencesKey("live_notification_promoted_enabled")
    private val keyLiveNotificationPinToTop = booleanPreferencesKey("live_notification_pin_to_top")
    private val keyLiveNotificationShowCity = booleanPreferencesKey("live_notification_show_city")
    private val keyLiveNotificationShowNextTime = booleanPreferencesKey("live_notification_show_next_time")
    private val keyLiveNotificationShowQuickActions = booleanPreferencesKey("live_notification_show_quick_actions")
    private val keyLiveNotificationShowOnLockScreen = booleanPreferencesKey("live_notification_show_on_lock_screen")
    private val keyMutedUntilDateIso = stringPreferencesKey("muted_until_date_iso")
    private val keyMutedUntilEpochMillis = longPreferencesKey("muted_until_epoch_millis")
    private val keySkippedPrayersDateIso = stringPreferencesKey("skipped_prayers_date_iso")
    private val keySkippedPrayersCsv = stringPreferencesKey("skipped_prayers_csv")
    private val keyFastingViewMode = stringPreferencesKey("fasting_view_mode")
    private val keySahurAlarmEnabled = booleanPreferencesKey("sahur_alarm_enabled")
    private val keySahurAlarmMinutes = intPreferencesKey("sahur_alarm_minutes_before_imsak")
    private val keySahurAlarmSoundId = stringPreferencesKey("sahur_alarm_sound_id")
    private val keyAnimationLevel = stringPreferencesKey("animation_level")
    private val keyPerformanceMode = stringPreferencesKey("performance_mode")
    private val keyLaunchSplashSpeed = stringPreferencesKey("launch_splash_speed")
    private val keyLaunchSplashPalette = stringPreferencesKey("launch_splash_palette")
    private val keyFullScreenSilence = booleanPreferencesKey("full_screen_silence_enabled")
    private val keyShowHomeDaySwitcher = booleanPreferencesKey("show_home_day_switcher")
    private val keySpecialDayCardsEnabled = booleanPreferencesKey("special_day_cards_enabled")
    private val keySeenSpecialDayCardsCsv = stringPreferencesKey("seen_special_day_cards_csv")
    private val keyCompletedOemStepsCsv = stringPreferencesKey("completed_oem_steps_csv")

    private fun modeKey(type: PrayerType) = stringPreferencesKey("alert_mode_${type.key}")
    private fun soundKey(type: PrayerType) = stringPreferencesKey("alert_sound_${type.key}")
    private fun customUriKey(type: PrayerType) = stringPreferencesKey("alert_custom_uri_${type.key}")
    private fun customNameKey(type: PrayerType) = stringPreferencesKey("alert_custom_name_${type.key}")
    private fun reminderKey(type: PrayerType) = intPreferencesKey("alert_reminder_${type.key}")
    private fun preModeKey(type: PrayerType) = stringPreferencesKey("alert_pre_mode_${type.key}")
    private fun preSoundKey(type: PrayerType) = stringPreferencesKey("alert_pre_sound_${type.key}")

    val preferencesFlow: Flow<UserPreferences> = context.vakitDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
        val defaultPreReminder = (prefs[keyDefaultPreReminderMinutes] ?: 15).let { mins ->
            if (mins in UserPreferences.PRE_REMINDER_OPTIONS) mins else 15
        }
        val configs = PrayerType.entries.associateWith { type ->
            val rawPreMode = AlertMode.fromKey(prefs[preModeKey(type)] ?: AlertMode.SOUND.key)
            val resolvedPreMode = if (rawPreMode == AlertMode.SILENT) AlertMode.SOUND else rawPreMode
            PrayerAlertConfig(
                prayerType = type,
                alertMode = AlertMode.fromKey(prefs[modeKey(type)] ?: type.defaultAlertMode.key),
                soundId = prefs[soundKey(type)] ?: type.defaultSoundId,
                customRingtoneUri = prefs[customUriKey(type)]?.takeIf { it.isNotBlank() },
                customRingtoneName = prefs[customNameKey(type)]?.takeIf { it.isNotBlank() },
                preReminderMinutes = prefs[reminderKey(type)] ?: type.defaultReminderMinutes,
                preReminderMode = resolvedPreMode,
                preReminderSoundId = prefs[preSoundKey(type)]?.takeIf { it.isNotBlank() } ?: "zil_huzur"
            )
        }
        val baseCity = TurkeyCitiesData.findById(prefs[keySelectedCity])
        UserPreferences(
            hasCompletedSetup = prefs[keySetupComplete] ?: false,
            selectedCityId = baseCity.id,
            selectedProvinceName = prefs[keySelectedProvinceName] ?: baseCity.province,
            selectedDistrictName = prefs[keySelectedDistrictName] ?: baseCity.province,
            selectedLocalityName = prefs[keySelectedLocalityName]?.takeIf { it.isNotBlank() },
            selectedLatitude = prefs[keySelectedLat],
            selectedLongitude = prefs[keySelectedLon],
            selectedSehirId = prefs[keySelectedSehirId]?.takeIf { it.isNotBlank() } ?: baseCity.diyanetSehirId,
            selectedIlceId = prefs[keySelectedIlceId]?.takeIf { it.isNotBlank() } ?: baseCity.diyanetIlceId,
            themeMode = ThemeMode.fromKey(prefs[keyThemeMode]),
            elderlyReadingMode = prefs[keyElderlyReadingMode] ?: false,
            appBrightnessEnabled = prefs[keyAppBrightnessEnabled] ?: false,
            appBrightnessPercent = (prefs[keyAppBrightnessPercent] ?: UserPreferences.APP_BRIGHTNESS_DEFAULT).coerceIn(
                UserPreferences.APP_BRIGHTNESS_MIN,
                UserPreferences.APP_BRIGHTNESS_MAX
            ),
            ezanVolumePercent = (prefs[keyEzanVolumePercent] ?: 85).coerceIn(
                UserPreferences.EZAN_VOLUME_MIN,
                UserPreferences.EZAN_VOLUME_MAX
            ),
            fadeInEzanEnabled = prefs[keyFadeInEzanEnabled] ?: false,
            fadeInDurationSeconds = (prefs[keyFadeInDurationSeconds] ?: 8).let { secs ->
                if (secs in UserPreferences.FADE_IN_DURATION_OPTIONS) secs else 8
            },
            fadeInImsakOnly = prefs[keyFadeInImsakOnly] ?: false,
            useAlarmAudioStream = prefs[keyAlarmAudioStream] ?: true,
            useAlarmClockForPrayers = prefs[keyUseAlarmClock] ?: true,
            pauseEzanDuringCall = prefs[keyPauseEzanDuringCall] ?: true,
            silenceEzanOnFlip = prefs[keySilenceEzanOnFlip] ?: true,
            silenceEzanOnVolumeKey = prefs[keySilenceEzanOnVolumeKey] ?: true,
            silenceEzanOnPowerKey = prefs[keySilenceEzanOnPowerKey] ?: true,
            backgroundAutoRefreshEnabled = prefs[keyBackgroundAutoRefresh] ?: true,
            lastBackgroundSyncMillis = prefs[keyLastBackgroundSyncMillis] ?: 0L,
            travelAutoLocationEnabled = prefs[keyTravelAutoLocationEnabled] ?: false,
            lastTravelLocationCheckMillis = prefs[keyLastTravelLocationCheckMillis] ?: 0L,
            temkinOffsetMinutes = (prefs[keyTemkinOffset] ?: 0).coerceIn(-10, 10),
            autoSilentEnabled = prefs[keyAutoSilentEnabled] ?: false,
            autoSilentDurationMinutes = (prefs[keyAutoSilentDuration] ?: 15).let { dur ->
                if (dur in UserPreferences.AUTO_SILENT_DURATIONS) dur else 15
            },
            preReminderEnabled = prefs[keyPreReminderEnabled] ?: false,
            defaultPreReminderMinutes = defaultPreReminder,
            fridayReminderEnabled = prefs[keyFridayReminderEnabled] ?: false,
            fridayReminderMinutes = (prefs[keyFridayReminderMinutes] ?: 15).let { mins ->
                if (mins in UserPreferences.FRIDAY_REMINDER_OPTIONS) mins else 15
            },
            fridayMuteOgleOnTime = prefs[keyFridayMuteOgleOnTime] ?: true,
            fridayReminderMode = AlertMode.fromKey(prefs[keyFridayReminderMode] ?: AlertMode.SOUND.key).let {
                if (it == AlertMode.SILENT) AlertMode.SOUND else it
            },
            fridayReminderSoundId = prefs[keyFridayReminderSoundId]?.takeIf { it.isNotBlank() } ?: "zil_huzur",
            fridayAutoSilentEnabled = prefs[keyFridayAutoSilentEnabled] ?: false,
            fridayAutoSilentDurationMinutes = (prefs[keyFridayAutoSilentDuration] ?: 45).let { dur ->
                if (dur in UserPreferences.FRIDAY_SILENT_DURATIONS) dur else 45
            },
            liveCountdownNotificationEnabled = prefs[keyLiveCountdownNotification] ?: false,
            liveNotificationStyle = LiveNotificationStyle.fromKey(prefs[keyLiveNotificationStyle]),
            liveNotificationPromotedEnabled = prefs[keyLiveNotificationPromoted] ?: true,
            liveNotificationPinToTop = prefs[keyLiveNotificationPinToTop] ?: true,
            liveNotificationShowCity = prefs[keyLiveNotificationShowCity] ?: false,
            liveNotificationShowNextTime = prefs[keyLiveNotificationShowNextTime] ?: true,
            liveNotificationShowQuickActions = prefs[keyLiveNotificationShowQuickActions] ?: true,
            liveNotificationShowOnLockScreen = prefs[keyLiveNotificationShowOnLockScreen] ?: true,
            mutedUntilDateIso = prefs[keyMutedUntilDateIso]?.takeIf { it.isNotBlank() },
            mutedUntilEpochMillis = prefs[keyMutedUntilEpochMillis] ?: 0L,
            skippedPrayersDateIso = prefs[keySkippedPrayersDateIso]?.takeIf { it.isNotBlank() },
            skippedPrayersToday = prefs[keySkippedPrayersCsv]
                ?.split(",")
                ?.mapNotNull { token -> PrayerType.entries.firstOrNull { it.key == token.trim() } }
                ?.toSet()
                ?: emptySet(),
            fastingViewMode = FastingViewMode.fromKey(prefs[keyFastingViewMode]),
            sahurAlarmEnabled = prefs[keySahurAlarmEnabled] ?: false,
            sahurAlarmMinutesBeforeImsak = (prefs[keySahurAlarmMinutes] ?: 45).let { mins ->
                if (mins in UserPreferences.SAHUR_ALARM_OPTIONS) mins else 45
            },
            sahurAlarmSoundId = prefs[keySahurAlarmSoundId]?.takeIf { it.isNotBlank() } ?: "zil_uyari",
            animationLevel = AnimationLevel.fromKey(prefs[keyAnimationLevel]),
            performanceMode = PerformanceMode.fromKey(prefs[keyPerformanceMode]),
            launchSplashSpeed = LaunchSplashSpeed.fromKey(prefs[keyLaunchSplashSpeed]),
            launchSplashPalette = LaunchSplashPalette.fromKey(prefs[keyLaunchSplashPalette]),
            fullScreenSilenceEnabled = prefs[keyFullScreenSilence] ?: true,
            showHomeDaySwitcher = prefs[keyShowHomeDaySwitcher] ?: false,
            specialDayCardsEnabled = prefs[keySpecialDayCardsEnabled] ?: true,
            seenSpecialDayCardIds = prefs[keySeenSpecialDayCardsCsv]
                ?.split("|")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet(),
            completedOemSteps = prefs[keyCompletedOemStepsCsv]
                ?.split("|")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet(),
            alertConfigs = configs
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun saveSelectedLocation(
        city: TurkishCity,
        markSetupComplete: Boolean = true
    ) {
        context.vakitDataStore.edit { prefs ->
            prefs[keySelectedCity] = city.id
            prefs[keySelectedProvinceName] = city.province
            prefs[keySelectedDistrictName] = city.district?.takeIf { it.isNotBlank() } ?: city.province
            prefs[keySelectedLocalityName] = city.locality.orEmpty()
            prefs[keySelectedLat] = city.latitude
            prefs[keySelectedLon] = city.longitude
            prefs[keySelectedSehirId] = city.diyanetSehirId.orEmpty()
            prefs[keySelectedIlceId] = city.diyanetIlceId.orEmpty()
            if (markSetupComplete) {
                prefs[keySetupComplete] = true
            }
        }
    }

    suspend fun markSetupCompleted() {
        context.vakitDataStore.edit { prefs ->
            prefs[keySetupComplete] = true
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.vakitDataStore.edit { it[keyThemeMode] = mode.key }
    }

    suspend fun setElderlyReadingMode(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyElderlyReadingMode] = enabled }
    }

    suspend fun setAppBrightnessEnabled(enabled: Boolean) {
        var resolvedPercent = UserPreferences.APP_BRIGHTNESS_DEFAULT
        context.vakitDataStore.edit { prefs ->
            prefs[keyAppBrightnessEnabled] = enabled
            resolvedPercent = (prefs[keyAppBrightnessPercent] ?: UserPreferences.APP_BRIGHTNESS_DEFAULT).coerceIn(
                UserPreferences.APP_BRIGHTNESS_MIN,
                UserPreferences.APP_BRIGHTNESS_MAX
            )
        }
        com.example.ui.util.AppBrightnessController.writeMirror(context, enabled, resolvedPercent)
    }

    suspend fun setAppBrightnessPercent(percent: Int) {
        val clamped = percent.coerceIn(
            UserPreferences.APP_BRIGHTNESS_MIN,
            UserPreferences.APP_BRIGHTNESS_MAX
        )
        var isEnabled = true
        context.vakitDataStore.edit { prefs ->
            prefs[keyAppBrightnessPercent] = clamped
            isEnabled = prefs[keyAppBrightnessEnabled] ?: true
            if (prefs[keyAppBrightnessEnabled] == null) {
                prefs[keyAppBrightnessEnabled] = true
            }
        }
        com.example.ui.util.AppBrightnessController.writeMirror(context, isEnabled, clamped)
    }

    suspend fun setEzanVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(UserPreferences.EZAN_VOLUME_MIN, UserPreferences.EZAN_VOLUME_MAX)
        context.vakitDataStore.edit { it[keyEzanVolumePercent] = clamped }
    }

    suspend fun setFadeInEzanEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyFadeInEzanEnabled] = enabled }
    }

    suspend fun setFadeInDurationSeconds(seconds: Int) {
        val valid = if (seconds in UserPreferences.FADE_IN_DURATION_OPTIONS) seconds else 8
        context.vakitDataStore.edit {
            it[keyFadeInEzanEnabled] = true
            it[keyFadeInDurationSeconds] = valid
        }
    }

    suspend fun setFadeInImsakOnly(imsakOnly: Boolean) {
        context.vakitDataStore.edit { it[keyFadeInImsakOnly] = imsakOnly }
    }

    suspend fun setUseAlarmAudioStream(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyAlarmAudioStream] = enabled }
    }

    suspend fun setUseAlarmClockForPrayers(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyUseAlarmClock] = enabled }
    }

    suspend fun setPauseEzanDuringCall(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyPauseEzanDuringCall] = enabled }
    }

    suspend fun setSilenceEzanOnFlip(enabled: Boolean) {
        context.vakitDataStore.edit { it[keySilenceEzanOnFlip] = enabled }
    }

    suspend fun setSilenceEzanOnVolumeKey(enabled: Boolean) {
        context.vakitDataStore.edit { it[keySilenceEzanOnVolumeKey] = enabled }
    }

    suspend fun setSilenceEzanOnPowerKey(enabled: Boolean) {
        context.vakitDataStore.edit { it[keySilenceEzanOnPowerKey] = enabled }
    }

    suspend fun setBackgroundAutoRefreshEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyBackgroundAutoRefresh] = enabled }
    }

    suspend fun setTravelAutoLocationEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyTravelAutoLocationEnabled] = enabled }
    }

    suspend fun recordTravelLocationCheck(epochMillis: Long = System.currentTimeMillis()) {
        context.vakitDataStore.edit { it[keyLastTravelLocationCheckMillis] = epochMillis }
    }

    suspend fun recordBackgroundSyncTimestamp(timestampMillis: Long = System.currentTimeMillis()) {
        context.vakitDataStore.edit { it[keyLastBackgroundSyncMillis] = timestampMillis }
    }

    suspend fun setTemkinOffsetMinutes(minutes: Int) {
        context.vakitDataStore.edit { it[keyTemkinOffset] = minutes.coerceIn(-10, 10) }
    }

    suspend fun setAutoSilentEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyAutoSilentEnabled] = enabled }
    }

    suspend fun setAutoSilentDurationMinutes(minutes: Int) {
        val valid = if (minutes in UserPreferences.AUTO_SILENT_DURATIONS) minutes else 15
        context.vakitDataStore.edit { it[keyAutoSilentDuration] = valid }
    }

    suspend fun setPreReminderEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { prefs ->
            prefs[keyPreReminderEnabled] = enabled
            if (enabled) {
                val fallback = (prefs[keyDefaultPreReminderMinutes] ?: 15).let { mins ->
                    if (mins in UserPreferences.PRE_REMINDER_OPTIONS) mins else 15
                }
                val allZero = PrayerType.entries.all { type ->
                    (prefs[reminderKey(type)] ?: type.defaultReminderMinutes) == 0
                }
                if (allZero) {
                    for (type in PrayerType.entries) {
                        prefs[reminderKey(type)] = fallback
                    }
                }
            }
        }
    }

    suspend fun applyPreReminderToAllPrayers(minutes: Int) {
        val valid = if (minutes in UserPreferences.PRE_REMINDER_OPTIONS) minutes else 15
        context.vakitDataStore.edit { prefs ->
            prefs[keyPreReminderEnabled] = true
            prefs[keyDefaultPreReminderMinutes] = valid
            for (type in PrayerType.entries) {
                prefs[reminderKey(type)] = valid
            }
        }
    }

    suspend fun applyPreReminderModeToAllPrayers(mode: AlertMode) {
        val safeMode = if (mode == AlertMode.SILENT) AlertMode.VIBRATE else mode
        context.vakitDataStore.edit { prefs ->
            for (type in PrayerType.entries) {
                prefs[preModeKey(type)] = safeMode.key
            }
        }
    }

    suspend fun applyPreReminderSoundToAllPrayers(soundId: String) {
        context.vakitDataStore.edit { prefs ->
            for (type in PrayerType.entries) {
                prefs[preModeKey(type)] = AlertMode.SOUND.key
                prefs[preSoundKey(type)] = soundId
            }
        }
    }

    suspend fun toggleSinglePrayerPreReminder(type: PrayerType, enabled: Boolean) {
        context.vakitDataStore.edit { prefs ->
            if (enabled) {
                val fallback = (prefs[keyDefaultPreReminderMinutes] ?: 15).let { mins ->
                    if (mins in UserPreferences.PRE_REMINDER_OPTIONS) mins else 15
                }
                val current = prefs[reminderKey(type)] ?: 0
                prefs[reminderKey(type)] = if (current > 0) current else fallback
                prefs[keyPreReminderEnabled] = true
            } else {
                prefs[reminderKey(type)] = 0
                val anyLeft = PrayerType.entries.any { t ->
                    val mins = if (t == type) 0 else (prefs[reminderKey(t)] ?: t.defaultReminderMinutes)
                    mins > 0
                }
                if (!anyLeft) {
                    prefs[keyPreReminderEnabled] = false
                }
            }
        }
    }

    suspend fun setPrayerOnTimeMode(type: PrayerType, mode: AlertMode) {
        context.vakitDataStore.edit { prefs ->
            prefs[modeKey(type)] = mode.key
        }
    }

    suspend fun setFridayReminderEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyFridayReminderEnabled] = enabled }
    }

    suspend fun setFridayReminderMinutes(minutes: Int) {
        val valid = if (minutes in UserPreferences.FRIDAY_REMINDER_OPTIONS) minutes else 15
        context.vakitDataStore.edit { prefs ->
            prefs[keyFridayReminderEnabled] = true
            prefs[keyFridayReminderMinutes] = valid
        }
    }

    suspend fun setFridayMuteOgleOnTime(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyFridayMuteOgleOnTime] = enabled }
    }

    suspend fun setFridayReminderMode(mode: AlertMode) {
        val safeMode = if (mode == AlertMode.SILENT) AlertMode.VIBRATE else mode
        context.vakitDataStore.edit { it[keyFridayReminderMode] = safeMode.key }
    }

    suspend fun setFridayReminderSoundId(soundId: String) {
        context.vakitDataStore.edit { prefs ->
            prefs[keyFridayReminderMode] = AlertMode.SOUND.key
            prefs[keyFridayReminderSoundId] = soundId
        }
    }

    suspend fun setFridayAutoSilentEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyFridayAutoSilentEnabled] = enabled }
    }

    suspend fun setFridayAutoSilentDurationMinutes(minutes: Int) {
        val valid = if (minutes in UserPreferences.FRIDAY_SILENT_DURATIONS) minutes else 45
        context.vakitDataStore.edit { it[keyFridayAutoSilentDuration] = valid }
    }

    suspend fun setLiveCountdownNotificationEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyLiveCountdownNotification] = enabled }
    }

    suspend fun setLiveNotificationStyle(style: LiveNotificationStyle) {
        context.vakitDataStore.edit { it[keyLiveNotificationStyle] = style.key }
    }

    suspend fun setLiveNotificationPromotedEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyLiveNotificationPromoted] = enabled }
    }

    suspend fun setLiveNotificationPinToTop(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyLiveNotificationPinToTop] = enabled }
    }

    suspend fun setLiveNotificationShowCity(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyLiveNotificationShowCity] = enabled }
    }

    suspend fun setLiveNotificationShowNextTime(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyLiveNotificationShowNextTime] = enabled }
    }

    suspend fun setLiveNotificationShowQuickActions(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyLiveNotificationShowQuickActions] = enabled }
    }

    suspend fun setLiveNotificationShowOnLockScreen(enabled: Boolean) {
        context.vakitDataStore.edit { it[keyLiveNotificationShowOnLockScreen] = enabled }
    }

    suspend fun setMutedUntilDateIso(dateIso: String?) {
        context.vakitDataStore.edit { prefs ->
            prefs.remove(keyMutedUntilEpochMillis)
            if (dateIso.isNullOrBlank()) {
                prefs.remove(keyMutedUntilDateIso)
            } else {
                prefs[keyMutedUntilDateIso] = dateIso
            }
        }
    }

    suspend fun setMutedUntilEpochMillis(epochMillis: Long) {
        context.vakitDataStore.edit { prefs ->
            prefs.remove(keyMutedUntilDateIso)
            if (epochMillis <= 0L) {
                prefs.remove(keyMutedUntilEpochMillis)
            } else {
                prefs[keyMutedUntilEpochMillis] = epochMillis
            }
        }
    }

    suspend fun setPrayerSkippedToday(type: PrayerType, todayIso: String, skipped: Boolean) {
        context.vakitDataStore.edit { prefs ->
            val existingDate = prefs[keySkippedPrayersDateIso]
            val currentSet = if (existingDate == todayIso) {
                prefs[keySkippedPrayersCsv]
                    ?.split(",")
                    ?.mapNotNull { token -> PrayerType.entries.firstOrNull { it.key == token.trim() } }
                    ?.toMutableSet()
                    ?: mutableSetOf()
            } else {
                mutableSetOf()
            }
            if (skipped) {
                currentSet += type
            } else {
                currentSet -= type
            }
            if (currentSet.isEmpty()) {
                prefs.remove(keySkippedPrayersDateIso)
                prefs.remove(keySkippedPrayersCsv)
            } else {
                prefs[keySkippedPrayersDateIso] = todayIso
                prefs[keySkippedPrayersCsv] = currentSet.joinToString(",") { it.key }
            }
        }
    }

    suspend fun clearAllTemporaryMutes() {
        context.vakitDataStore.edit { prefs ->
            prefs.remove(keyMutedUntilDateIso)
            prefs.remove(keyMutedUntilEpochMillis)
            prefs.remove(keySkippedPrayersDateIso)
            prefs.remove(keySkippedPrayersCsv)
        }
    }

    suspend fun setFastingViewMode(mode: FastingViewMode) {
        context.vakitDataStore.edit { it[keyFastingViewMode] = mode.key }
    }

    suspend fun setSahurAlarmEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { it[keySahurAlarmEnabled] = enabled }
    }

    suspend fun setSahurAlarmMinutesBeforeImsak(minutes: Int) {
        val valid = if (minutes in UserPreferences.SAHUR_ALARM_OPTIONS) minutes else 45
        context.vakitDataStore.edit { prefs ->
            prefs[keySahurAlarmEnabled] = true
            prefs[keySahurAlarmMinutes] = valid
        }
    }

    suspend fun setSahurAlarmSoundId(soundId: String) {
        context.vakitDataStore.edit { it[keySahurAlarmSoundId] = soundId }
    }

    suspend fun setAnimationLevel(level: AnimationLevel) {
        context.vakitDataStore.edit { it[keyAnimationLevel] = level.key }
    }

    suspend fun updatePrayerAlert(config: PrayerAlertConfig) {
        val type = config.prayerType
        val safePreMode = if (config.preReminderMode == AlertMode.SILENT) AlertMode.SOUND else config.preReminderMode
        context.vakitDataStore.edit { prefs ->
            prefs[modeKey(type)] = config.alertMode.key
            prefs[soundKey(type)] = config.soundId
            prefs[customUriKey(type)] = config.customRingtoneUri.orEmpty()
            prefs[customNameKey(type)] = config.customRingtoneName.orEmpty()
            prefs[reminderKey(type)] = config.preReminderMinutes
            prefs[preModeKey(type)] = safePreMode.key
            prefs[preSoundKey(type)] = config.preReminderSoundId
            if (config.preReminderMinutes > 0) {
                prefs[keyPreReminderEnabled] = true
            } else {
                val anyLeft = PrayerType.entries.any { t ->
                    val mins = if (t == type) 0 else (prefs[reminderKey(t)] ?: t.defaultReminderMinutes)
                    mins > 0
                }
                if (!anyLeft) {
                    prefs[keyPreReminderEnabled] = false
                }
            }
        }
    }

    suspend fun applySoundToAllPrayers(
        soundId: String,
        customUri: String? = null,
        customName: String? = null
    ) {
        context.vakitDataStore.edit { prefs ->
            for (type in PrayerType.entries) {
                prefs[soundKey(type)] = soundId
                prefs[customUriKey(type)] = customUri.orEmpty()
                prefs[customNameKey(type)] = customName.orEmpty()
            }
        }
    }

    suspend fun resetAllCustomAudioToDefaultMakam() {
        context.vakitDataStore.edit { prefs ->
            for (type in PrayerType.entries) {
                prefs[soundKey(type)] = type.defaultSoundId
                prefs[customUriKey(type)] = ""
                prefs[customNameKey(type)] = ""
            }
        }
    }

    suspend fun setFullScreenSilenceEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { prefs ->
            prefs[keyFullScreenSilence] = enabled
        }
    }

    suspend fun setPerformanceMode(mode: PerformanceMode) {
        context.vakitDataStore.edit { prefs ->
            prefs[keyPerformanceMode] = mode.key
        }
    }

    suspend fun setLaunchSplashSpeed(speed: LaunchSplashSpeed) {
        context.vakitDataStore.edit { prefs ->
            prefs[keyLaunchSplashSpeed] = speed.key
        }
    }

    suspend fun setLaunchSplashPalette(palette: LaunchSplashPalette) {
        context.vakitDataStore.edit { prefs ->
            prefs[keyLaunchSplashPalette] = palette.key
        }
    }

    suspend fun setShowHomeDaySwitcher(enabled: Boolean) {
        context.vakitDataStore.edit { prefs ->
            prefs[keyShowHomeDaySwitcher] = enabled
        }
    }

    suspend fun setSpecialDayCardsEnabled(enabled: Boolean) {
        context.vakitDataStore.edit { prefs ->
            prefs[keySpecialDayCardsEnabled] = enabled
        }
    }

    suspend fun markSpecialDayCardSeen(cardId: String) {
        val clean = cardId.trim()
        if (clean.isEmpty()) return
        context.vakitDataStore.edit { prefs ->
            val current = prefs[keySeenSpecialDayCardsCsv]
                ?.split("|")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableSet()
                ?: mutableSetOf()
            current.add(clean)
            // Cap stored history to latest 64 cards so DataStore stays tiny
            prefs[keySeenSpecialDayCardsCsv] = current.toList().takeLast(64).joinToString("|")
        }
    }

    suspend fun clearSeenSpecialDayCards() {
        context.vakitDataStore.edit { prefs ->
            prefs[keySeenSpecialDayCardsCsv] = ""
        }
    }

    suspend fun toggleCompletedOemStep(stepId: String, completed: Boolean) {
        val clean = stepId.trim()
        if (clean.isEmpty()) return
        context.vakitDataStore.edit { prefs ->
            val current = prefs[keyCompletedOemStepsCsv]
                ?.split("|")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableSet()
                ?: mutableSetOf()
            if (completed) current.add(clean) else current.remove(clean)
            prefs[keyCompletedOemStepsCsv] = current.joinToString("|")
        }
    }

    suspend fun resetAllToDefaults() {
        context.vakitDataStore.edit { prefs ->
            prefs.clear()
        }
        com.example.ui.util.AppBrightnessController.clearMirror(context)
    }
}
