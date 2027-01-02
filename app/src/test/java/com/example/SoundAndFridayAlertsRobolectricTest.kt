package com.example

import android.app.AlarmManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.PrayerAlarmReceiver
import com.example.alarm.PrayerAlarmScheduler
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AlertMode
import com.example.model.AnimationLevel
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.PrayerAlertSheet
import com.example.ui.components.PrayerAlertSheetTab
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.VakitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class SoundAndFridayAlertsRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `fresh defaults schedule zero pre-prayer reminders and keep all on-time prayer alerts cleanly armed`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarmManager = context.getSystemService(AlarmManager::class.java)!!
        val defaults = UserPreferences()

        assertFalse("Pre-reminders must be OFF by default", defaults.preReminderEnabled)
        assertTrue(
            "Every prayer must default to 0 pre-reminder minutes",
            PrayerType.entries.all { defaults.alertConfigs[it]?.preReminderMinutes == 0 }
        )

        val city = TurkeyCitiesData.defaultCity
        val today = DiyanetPrayerCalculator.calculateDay(city, 2026, 12, 29, 0)
        val tomorrow = DiyanetPrayerCalculator.calculateDay(city, 2026, 12, 30, 0)

        PrayerAlarmScheduler.invalidateScheduleCache()
        PrayerAlarmScheduler.scheduleUpcomingAlarms(context, defaults, today, tomorrow, forceReschedule = true)

        val scheduled = Shadows.shadowOf(alarmManager).scheduledAlarms.map { alarm ->
            Shadows.shadowOf(alarm.operation).savedIntent
        }
        val preReminders = scheduled.filter {
            it.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_REMINDER, false)
        }
        assertTrue("Zero pre-reminder alarms should be scheduled by default", preReminders.isEmpty())
        assertEquals(6, scheduled.size)
    }

    @Test
    fun `Friday Mosque Mode suppresses Friday Ogle ezan and regular Ogle pre-reminder on Friday morning and Thursday evening`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarmManager = context.getSystemService(AlarmManager::class.java)!!
        val city = TurkeyCitiesData.defaultCity

        // 2027-01-01 is a Friday! (2026-12-31 is Thursday, 2027-01-02 is Saturday)
        val thursday = DiyanetPrayerCalculator.calculateDay(city, 2026, 12, 31, 0)
        val friday = DiyanetPrayerCalculator.calculateDay(city, 2027, 1, 1, 0)
        val saturday = DiyanetPrayerCalculator.calculateDay(city, 2027, 1, 2, 0)

        val prefs = UserPreferences(
            preReminderEnabled = true,
            fridayReminderEnabled = true,
            fridayReminderMinutes = 10,
            fridayMuteOgleOnTime = true,
            fridayReminderMode = AlertMode.SOUND,
            fridayReminderSoundId = "zil_marimba",
            alertConfigs = PrayerType.entries.associateWith {
                PrayerAlertConfig(
                    prayerType = it,
                    alertMode = AlertMode.SOUND,
                    soundId = "ezan_klasik",
                    preReminderMinutes = 15,
                    preReminderMode = AlertMode.SOUND,
                    preReminderSoundId = "zil_huzur"
                )
            }
        )

        // Scenario A: Friday morning at 09:00 Turkey time (before Cuma/Öğle)
        val fridayMorning = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            set(2027, Calendar.JANUARY, 1, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals(Calendar.FRIDAY, fridayMorning.get(Calendar.DAY_OF_WEEK))

        PrayerAlarmScheduler.invalidateScheduleCache()
        PrayerAlarmScheduler.scheduleUpcomingAlarms(
            context = context,
            prefs = prefs,
            today = friday,
            tomorrow = saturday,
            forceReschedule = true,
            nowCalOverride = fridayMorning
        )

        val fridayScheduled = Shadows.shadowOf(alarmManager).scheduledAlarms
        val ogleMainOnFriday = fridayScheduled.first { alarm ->
            val i = Shadows.shadowOf(alarm.operation).savedIntent
            i.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_KEY) == PrayerType.OGLE.key &&
                !i.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_REMINDER, false)
        }
        val ogleMainCal = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            timeInMillis = ogleMainOnFriday.triggerAtTime
        }
        assertEquals(
            "Friday Öğle on-time ezan MUST be skipped and scheduled for Saturday instead",
            Calendar.SATURDAY,
            ogleMainCal.get(Calendar.DAY_OF_WEEK)
        )

        val ogleRegularPreOnFriday = fridayScheduled.first { alarm ->
            val i = Shadows.shadowOf(alarm.operation).savedIntent
            i.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_KEY) == PrayerType.OGLE.key &&
                i.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_REMINDER, false) &&
                !i.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_FRIDAY_REMINDER, false)
        }
        val oglePreCal = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            timeInMillis = ogleRegularPreOnFriday.triggerAtTime
        }
        assertEquals(
            "Regular Öğle pre-reminder must skip Friday so only Cuma reminder fires",
            Calendar.SATURDAY,
            oglePreCal.get(Calendar.DAY_OF_WEEK)
        )

        val dedicatedFridayReminder = fridayScheduled.first { alarm ->
            Shadows.shadowOf(alarm.operation).savedIntent
                .getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_FRIDAY_REMINDER, false)
        }
        val fridayRemCal = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            timeInMillis = dedicatedFridayReminder.triggerAtTime
        }
        assertEquals(Calendar.FRIDAY, fridayRemCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(
            10,
            Shadows.shadowOf(dedicatedFridayReminder.operation).savedIntent
                .getIntExtra(PrayerAlarmScheduler.EXTRA_REMINDER_MINUTES, 0)
        )

        // Scenario B: Thursday night at 20:00 (after Thursday Öğle -> tomorrow is Friday!)
        val thursdayNight = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            set(2026, Calendar.DECEMBER, 31, 20, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals(Calendar.THURSDAY, thursdayNight.get(Calendar.DAY_OF_WEEK))

        PrayerAlarmScheduler.invalidateScheduleCache()
        PrayerAlarmScheduler.scheduleUpcomingAlarms(
            context = context,
            prefs = prefs,
            today = thursday,
            tomorrow = friday,
            forceReschedule = true,
            nowCalOverride = thursdayNight
        )

        val thursdayNightScheduled = Shadows.shadowOf(alarmManager).scheduledAlarms
        val nextOgleFromThursdayNight = thursdayNightScheduled.first { alarm ->
            val i = Shadows.shadowOf(alarm.operation).savedIntent
            i.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_KEY) == PrayerType.OGLE.key &&
                !i.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_REMINDER, false)
        }
        val nextOgleCal = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            timeInMillis = nextOgleFromThursdayNight.triggerAtTime
        }
        assertEquals(
            "Thursday night must NOT schedule Friday Öğle; it must advance cleanly to Saturday",
            Calendar.SATURDAY,
            nextOgleCal.get(Calendar.DAY_OF_WEEK)
        )
    }

    @Test
    fun `receiver runtime safety guard suppresses Friday Ogle and resolves independent pre-reminder vs on-time sounds`() {
        val prefs = UserPreferences(
            preReminderEnabled = true,
            fridayReminderEnabled = true,
            fridayReminderMinutes = 15,
            fridayMuteOgleOnTime = true,
            fridayReminderMode = AlertMode.VIBRATE,
            fridayReminderSoundId = "zil_billur",
            alertConfigs = PrayerType.entries.associateWith { type ->
                PrayerAlertConfig(
                    prayerType = type,
                    alertMode = AlertMode.SOUND,
                    soundId = "ezan_klasik",
                    preReminderMinutes = 10,
                    preReminderMode = AlertMode.SOUND,
                    preReminderSoundId = "zil_huzur"
                )
            }
        )

        val fridayNoon = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            set(2027, Calendar.JANUARY, 1, 13, 15, 0)
        }
        val saturdayNoon = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            set(2027, Calendar.JANUARY, 2, 13, 15, 0)
        }

        assertTrue(
            "Friday Öğle on-time must be suppressed at runtime",
            PrayerAlarmReceiver.shouldSuppressForFriday(
                prefs = prefs,
                prayerType = PrayerType.OGLE,
                isReminder = false,
                isFridayReminder = false,
                isSahurAlarm = false,
                now = fridayNoon
            )
        )
        assertFalse(
            "Dedicated Friday pre-reminder must NOT be suppressed",
            PrayerAlarmReceiver.shouldSuppressForFriday(
                prefs = prefs,
                prayerType = PrayerType.OGLE,
                isReminder = true,
                isFridayReminder = true,
                isSahurAlarm = false,
                now = fridayNoon
            )
        )
        assertFalse(
            "Saturday Öğle on-time must resume normally",
            PrayerAlarmReceiver.shouldSuppressForFriday(
                prefs = prefs,
                prayerType = PrayerType.OGLE,
                isReminder = false,
                isFridayReminder = false,
                isSahurAlarm = false,
                now = saturdayNoon
            )
        )

        // Independent sound resolution
        val onTimeDispatch = PrayerAlarmReceiver.resolveDispatchConfig(
            prefs = prefs,
            prayerType = PrayerType.IMSAK,
            isReminder = false,
            isFridayReminder = false,
            isSahurAlarm = false
        )
        assertEquals("ezan_klasik", onTimeDispatch.soundId)
        assertEquals(AlertMode.SOUND, onTimeDispatch.alertMode)

        val preReminderDispatch = PrayerAlarmReceiver.resolveDispatchConfig(
            prefs = prefs,
            prayerType = PrayerType.IMSAK,
            isReminder = true,
            isFridayReminder = false,
            isSahurAlarm = false
        )
        assertEquals("zil_huzur", preReminderDispatch.soundId)
        assertEquals(AlertMode.SOUND, preReminderDispatch.alertMode)

        val fridayDispatch = PrayerAlarmReceiver.resolveDispatchConfig(
            prefs = prefs,
            prayerType = PrayerType.OGLE,
            isReminder = true,
            isFridayReminder = true,
            isSahurAlarm = false
        )
        assertEquals(AlertMode.VIBRATE, fridayDispatch.alertMode)
        assertEquals("zil_billur", fridayDispatch.soundId)
    }

    @Test
    fun `Sound and Alerts screen switches cleanly between On-Time, Pre-Reminder, and Friday Mosque Mode categories`() {
        var prefs by mutableStateOf(UserPreferences())
        var configuredPrayer: Pair<PrayerType, PrayerAlertSheetTab>? = null

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                SettingsScreen(
                    state = VakitUiState(preferences = prefs),
                    onOpenCityPicker = {},
                    onSync30Days = {},
                    onSyncAnnualCache = {},
                    onToggleBackgroundAutoRefresh = {},
                    onPinHomeWidget = {},
                    onToggleElderlyReadingMode = {},
                    onChangeEzanVolumePercent = {},
                    onPreviewCurrentEzanVolume = {},
                    onTogglePreReminder = { enabled ->
                        prefs = prefs.copy(preReminderEnabled = enabled)
                    },
                    onSelectPreReminderMinutesAll = { mins ->
                        prefs = prefs.copy(
                            preReminderEnabled = true,
                            defaultPreReminderMinutes = mins,
                            alertConfigs = prefs.alertConfigs.mapValues { (_, c) ->
                                c.copy(preReminderMinutes = mins)
                            }
                        )
                    },
                    onToggleSinglePrayerPreReminder = { type, enabled ->
                        val updatedMap = prefs.alertConfigs.toMutableMap()
                        val cur = updatedMap[type] ?: PrayerAlertConfig(type)
                        updatedMap[type] = cur.copy(preReminderMinutes = if (enabled) 15 else 0)
                        prefs = prefs.copy(
                            preReminderEnabled = updatedMap.values.any { it.preReminderMinutes > 0 },
                            alertConfigs = updatedMap
                        )
                    },
                    onSetPrayerOnTimeMode = { type, mode ->
                        val updatedMap = prefs.alertConfigs.toMutableMap()
                        val cur = updatedMap[type] ?: PrayerAlertConfig(type)
                        updatedMap[type] = cur.copy(alertMode = mode)
                        prefs = prefs.copy(alertConfigs = updatedMap)
                    },
                    onToggleFridayReminder = { enabled ->
                        prefs = prefs.copy(fridayReminderEnabled = enabled)
                    },
                    onSelectFridayReminderMinutes = { mins ->
                        prefs = prefs.copy(fridayReminderEnabled = true, fridayReminderMinutes = mins)
                    },
                    onToggleFridayMuteOgleOnTime = { enabled ->
                        prefs = prefs.copy(fridayMuteOgleOnTime = enabled)
                    },
                    onToggleFridayAutoSilent = {},
                    onSelectFridayAutoSilentDuration = {},
                    onToggleAutoSilent = {},
                    onSelectAutoSilentDuration = {},
                    onRequestDndPolicyAccess = {},
                    onTestAutoSilentNow = {},
                    onRestoreRingerNow = {},
                    onToggleBuiltInPreview = {},
                    onApplyBuiltInToAll = { _, _ -> },
                    onConfigurePrayer = {},
                    onConfigurePrayerWithTab = { prayer, tab -> configuredPrayer = prayer to tab },
                    onRequestNotificationPermission = {},
                    onRequestExactAlarmPermission = {},
                    onRequestFullScreenIntentPermission = {},
                    onSendTestNotification = {},
                    onPreviewSilenceScreen = {},
                    onToggleAlarmAudioStream = {},
                    onToggleUseAlarmClock = {},
                    onToggleFullScreenSilence = {},
                    onOpenBatteryOptimizationSettings = {},
                    onOpenAppBatteryDetails = {},
                    onTogglePauseEzanDuringCall = {},
                    onToggleSilenceEzanOnFlip = {},
                    onToggleSilenceEzanOnVolumeKey = {},
                    onSelectThemeMode = {},
                    onSelectAnimationLevel = {},
                    onToggleLiveCountdownNotification = {},
                    onToggleMuteToday = {},
                    onSelectFastingViewMode = {},
                    onToggleSahurAlarm = {},
                    onSelectSahurAlarmMinutes = {},
                    onSelectSahurAlarmSoundId = {},
                    onChangeTemkinOffset = {},
                    onReopenOnboardingWizard = {},
                    onResetApp = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Navigate into Ses & Uyarılar -> sub-categories "Vakitte" and "Vakitten Önce" are shown cleanly
        composeTestRule.onNodeWithTag("settings_tab_ezan").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_sound_cat_on_time").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_sound_cat_pre_reminder").assertIsDisplayed()

        // 1. Tap "Vakitte" sub-category -> opens dedicated On-Time sub-page
        composeTestRule.onNodeWithTag("settings_sound_cat_on_time").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_sound_on_time_page").assertIsDisplayed()

        // Toggle İmsak on-time OFF directly via its switch
        composeTestRule.onNodeWithTag("settings_sound_on_time_page")
            .performScrollToNode(hasTestTag("on_time_switch_imsak"))
        composeTestRule.onNodeWithTag("on_time_switch_imsak").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AlertMode.SILENT, prefs.alertConfigs[PrayerType.IMSAK]?.alertMode)

        // Tap Öğle row -> opens PrayerAlertSheet on ON_TIME tab
        composeTestRule.onNodeWithTag("settings_sound_on_time_page")
            .performScrollToNode(hasTestTag("settings_prayer_rule_ogle"))
        composeTestRule.onNodeWithTag("settings_prayer_rule_ogle").performClick()
        composeTestRule.waitForIdle()
        assertEquals(PrayerType.OGLE to PrayerAlertSheetTab.ON_TIME, configuredPrayer)

        // Scroll to Ezan & Notification Sounds inside Vakitte sub-page
        composeTestRule.onNodeWithTag("settings_sound_on_time_page")
            .performScrollToNode(hasTestTag("settings_sound_tab_ezan"))
        composeTestRule.onNodeWithTag("settings_sound_tab_ezan").assertIsDisplayed()

        // Navigate back to Ses & Uyarılar
        composeTestRule.onNodeWithTag("settings_subpage_back").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_sound_page").assertIsDisplayed()

        // 2. Tap "Vakitten Önce" sub-category -> opens dedicated Pre-Reminder sub-page
        composeTestRule.onNodeWithTag("settings_sound_cat_pre_reminder").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_sound_pre_reminder_page").assertIsDisplayed()

        // Toggle ONLY İmsak pre-reminder ON
        composeTestRule.onNodeWithTag("settings_sound_pre_reminder_page")
            .performScrollToNode(hasTestTag("pre_switch_imsak"))
        composeTestRule.onNodeWithTag("pre_switch_imsak").performClick()
        composeTestRule.waitForIdle()
        assertTrue(prefs.preReminderEnabled)
        assertEquals(15, prefs.alertConfigs[PrayerType.IMSAK]?.preReminderMinutes)
        assertEquals(0, prefs.alertConfigs[PrayerType.OGLE]?.preReminderMinutes)

        // Navigate back to Ses & Uyarılar
        composeTestRule.onNodeWithTag("settings_subpage_back").performClick()
        composeTestRule.waitForIdle()

        // 3. Scroll straight to standalone Cuma toggle card -> enable Cuma mode, pick 5 dk, confirm mute Öğle is ON
        composeTestRule.onNodeWithTag("settings_sound_page")
            .performScrollToNode(hasTestTag("friday_reminder_switch"))
        composeTestRule.onNodeWithTag("friday_reminder_switch").performClick()
        composeTestRule.waitForIdle()
        assertTrue(prefs.fridayReminderEnabled)
        assertTrue(prefs.shouldSuppressFridayOgleAlert)

        composeTestRule.onNodeWithTag("settings_sound_page")
            .performScrollToNode(hasTestTag("friday_reminder_5"))
        composeTestRule.onNodeWithTag("friday_reminder_5").performClick()
        composeTestRule.waitForIdle()
        assertEquals(5, prefs.fridayReminderMinutes)
        composeTestRule.onNodeWithTag("friday_mute_ogle_switch").assertDoesNotExist()
    }

    @Test
    fun `PrayerAlertSheet saves independent on-time ezan sound and pre-reminder vibrate or chime cleanly`() {
        var saved: PrayerAlertConfig? = null

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                PrayerAlertSheet(
                    initialConfig = PrayerAlertConfig(
                        prayerType = PrayerType.OGLE,
                        alertMode = AlertMode.SOUND,
                        soundId = "zil_billur",
                        preReminderMinutes = 0,
                        preReminderMode = AlertMode.SOUND,
                        preReminderSoundId = "zil_huzur"
                    ),
                    prayerTimeDisplay = "13:15",
                    playingSoundId = null,
                    onToggleBuiltInPreview = {},
                    onSave = { saved = it },
                    onDismiss = {},
                    initialTab = PrayerAlertSheetTab.ON_TIME,
                    isFridayOgleSuppressed = true
                )
            }
        }
        composeTestRule.waitForIdle()

        // Friday note visible for Öğle when Friday Mosque Mode is active
        composeTestRule.onNodeWithText(
            "Cuma Cami Modu açık olduğu için Cuma günleri Öğle ezanı susturulur; diğer günler bu ayar çalışır."
        ).assertIsDisplayed()

        // ON_TIME pop-up must NOT duplicate Ön Hatırlatma controls
        composeTestRule.onNodeWithTag("popup_category_on_time").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_category_pre_reminder").assertDoesNotExist()

        // Open inline Sound Picker sub-view for On-Time -> pick Real Ezan -> return to main pop-up
        composeTestRule.onNodeWithTag("popup_on_time_sound_row").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sheet_sound_tab_ezan").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sheet_sound_ezan_klasik").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("popup_sound_done_button").performClick()
        composeTestRule.waitForIdle()

        // Save
        composeTestRule.onNodeWithTag("save_prayer_alert_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(AlertMode.SOUND, saved?.alertMode)
        assertEquals("ezan_klasik", saved?.soundId)
    }

    @Test
    fun `PrayerAlertSheet in PRE_REMINDER mode edits only Vakit Öncesi Uyarı and preserves on-time settings`() {
        var saved: PrayerAlertConfig? = null
        val initial = PrayerAlertConfig(
            prayerType = PrayerType.IKINDI,
            alertMode = AlertMode.SOUND,
            soundId = "ezan_klasik",
            preReminderMinutes = 0,
            preReminderMode = AlertMode.SOUND
        )

        composeTestRule.setContent {
            VakitTheme(darkTheme = true, elderlyReadingMode = false, animationLevel = AnimationLevel.OFF) {
                PrayerAlertSheet(
                    initialConfig = initial,
                    prayerTimeDisplay = "16:40",
                    playingSoundId = null,
                    onToggleBuiltInPreview = {},
                    onSave = { saved = it },
                    onDismiss = {},
                    initialTab = PrayerAlertSheetTab.PRE_REMINDER
                )
            }
        }
        composeTestRule.waitForIdle()

        // PRE_REMINDER pop-up shows ONLY Vakit Öncesi Uyarı (no VAKİTTE UYARI duplication)
        composeTestRule.onNodeWithTag("popup_category_pre_reminder").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_category_on_time").assertDoesNotExist()
        composeTestRule.onNodeWithText("VAKİT ÖNCESİ UYARI").assertIsDisplayed()

        composeTestRule.onNodeWithTag("sheet_pre_reminder_switch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("reminder_chip_10").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sheet_pre_mode_vibrate").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("save_prayer_alert_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(AlertMode.SOUND, saved?.alertMode)
        assertEquals("ezan_klasik", saved?.soundId)
        assertEquals(10, saved?.preReminderMinutes)
        assertEquals(AlertMode.VIBRATE, saved?.preReminderMode)
    }

    @Test
    fun `PreReminder section uses horizontal iOS minute slider and collapses chimes until tapped`() {
        var prefs by mutableStateOf(
            UserPreferences(
                preReminderEnabled = false,
                defaultPreReminderMinutes = 15,
                animationLevel = AnimationLevel.OFF
            )
        )
        var selectedAllMinutes = 15

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                SettingsScreen(
                    state = VakitUiState(
                        isPreferencesLoaded = true,
                        preferences = prefs
                    ),
                    onOpenCityPicker = {},
                    onSync30Days = {},
                    onSyncAnnualCache = {},
                    onToggleBackgroundAutoRefresh = {},
                    onPinHomeWidget = {},
                    onToggleElderlyReadingMode = {},
                    onChangeEzanVolumePercent = {},
                    onPreviewCurrentEzanVolume = {},
                    onTogglePreReminder = { enabled ->
                        val updated = prefs.alertConfigs.mapValues { (type, cfg) ->
                            cfg.copy(preReminderMinutes = if (enabled) prefs.defaultPreReminderMinutes else 0)
                        }
                        prefs = prefs.copy(preReminderEnabled = enabled, alertConfigs = updated)
                    },
                    onSelectPreReminderMinutesAll = { mins ->
                        selectedAllMinutes = mins
                        val updated = prefs.alertConfigs.mapValues { (_, cfg) ->
                            cfg.copy(preReminderMinutes = mins)
                        }
                        prefs = prefs.copy(defaultPreReminderMinutes = mins, alertConfigs = updated)
                    },
                    onSelectPreReminderModeAll = { mode ->
                        val updated = prefs.alertConfigs.mapValues { (_, cfg) ->
                            cfg.copy(preReminderMode = mode)
                        }
                        prefs = prefs.copy(alertConfigs = updated)
                    },
                    onSelectPreReminderSoundAll = { _, _ -> },
                    onToggleSinglePrayerPreReminder = { _, _ -> },
                    onSetPrayerOnTimeMode = { _, _ -> },
                    onToggleFridayReminder = {},
                    onSelectFridayReminderMinutes = {},
                    onToggleFridayMuteOgleOnTime = {},
                    onSelectFridayReminderMode = {},
                    onSelectFridayReminderSoundId = { _, _ -> },
                    onToggleFridayAutoSilent = {},
                    onSelectFridayAutoSilentDuration = {},
                    onToggleAutoSilent = {},
                    onSelectAutoSilentDuration = {},
                    onRequestDndPolicyAccess = {},
                    onTestAutoSilentNow = {},
                    onRestoreRingerNow = {},
                    onToggleBuiltInPreview = {},
                    onApplyBuiltInToAll = { _, _ -> },
                    onConfigurePrayer = {},
                    onRequestNotificationPermission = {},
                    onRequestExactAlarmPermission = {},
                    onRequestFullScreenIntentPermission = {},
                    onSendTestNotification = {},
                    onPreviewSilenceScreen = {},
                    onToggleAlarmAudioStream = {},
                    onToggleUseAlarmClock = {},
                    onToggleFullScreenSilence = {},
                    onOpenBatteryOptimizationSettings = {},
                    onOpenAppBatteryDetails = {},
                    onTogglePauseEzanDuringCall = {},
                    onToggleSilenceEzanOnFlip = {},
                    onToggleSilenceEzanOnVolumeKey = {},
                    onSelectThemeMode = {},
                    onSelectAnimationLevel = {},
                    onToggleLiveCountdownNotification = {},
                    onToggleMuteToday = {},
                    onSelectFastingViewMode = {},
                    onToggleSahurAlarm = {},
                    onSelectSahurAlarmMinutes = {},
                    onSelectSahurAlarmSoundId = {},
                    onChangeTemkinOffset = {},
                    onReopenOnboardingWizard = {},
                    onResetApp = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_tab_ezan").performClick()
        composeTestRule.waitForIdle()

        // Open Vakitten Önce sub-category
        composeTestRule.onNodeWithTag("settings_sound_cat_pre_reminder").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_sound_pre_reminder_page").assertIsDisplayed()

        // Scroll to Pre-Reminder master switch and enable it
        composeTestRule.onNodeWithTag("settings_sound_pre_reminder_page")
            .performScrollToNode(hasTestTag("pre_reminder_switch"))
        composeTestRule.onNodeWithTag("pre_reminder_switch").performClick()
        composeTestRule.waitForIdle()

        // Horizontal iOS minute slider is shown and chime rows stay collapsed until tapped
        composeTestRule.onNodeWithTag("settings_sound_pre_reminder_page")
            .performScrollToNode(hasTestTag("pre_reminder_minute_slider"))
        composeTestRule.onNodeWithTag("pre_reminder_minute_slider").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pre_reminder_sound_zil_billur").assertDoesNotExist()

        // Pick 20 dk stop on slider
        composeTestRule.onNodeWithTag("pre_reminder_all_20").performClick()
        composeTestRule.waitForIdle()
        assertEquals(20, selectedAllMinutes)

        // Tap sound disclosure row to expand chime list
        composeTestRule.onNodeWithTag("settings_sound_pre_reminder_page")
            .performScrollToNode(hasTestTag("pre_reminder_sound_toggle"))
        composeTestRule.onNodeWithTag("pre_reminder_sound_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_sound_pre_reminder_page")
            .performScrollToNode(hasTestTag("pre_reminder_sound_zil_billur"))
        composeTestRule.onNodeWithTag("pre_reminder_sound_zil_billur").assertIsDisplayed()
    }
}
