package com.example

import android.media.AudioManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.alarm.EzanHealthAction
import com.example.alarm.EzanHealthChecker
import com.example.alarm.EzanHealthStatus
import com.example.audio.EzanAudioFocusPlayer
import com.example.model.AlertMode
import com.example.model.AnimationLevel
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VakitlerScreen
import com.example.ui.theme.VakitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class FadeInHealthAndElderlyModeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `computeFadeInGain ramps smoothly and monotonically from 10 percent to target gain`() {
        val totalMs = 8_000L
        val g0 = EzanAudioFocusPlayer.computeFadeInGain(0L, totalMs, 1.0f)
        val g2 = EzanAudioFocusPlayer.computeFadeInGain(2_000L, totalMs, 1.0f)
        val g4 = EzanAudioFocusPlayer.computeFadeInGain(4_000L, totalMs, 1.0f)
        val g6 = EzanAudioFocusPlayer.computeFadeInGain(6_000L, totalMs, 1.0f)
        val g8 = EzanAudioFocusPlayer.computeFadeInGain(8_000L, totalMs, 1.0f)
        val gOver = EzanAudioFocusPlayer.computeFadeInGain(12_000L, totalMs, 1.0f)

        assertEquals(0.10f, g0, 0.005f)
        assertTrue(g0 < g2)
        assertTrue(g2 < g4)
        assertTrue(g4 < g6)
        assertTrue(g6 < g8)
        assertEquals(1.0f, g8, 0.001f)
        assertEquals(1.0f, gOver, 0.001f)

        // Zero duration returns target gain immediately
        assertEquals(0.7f, EzanAudioFocusPlayer.computeFadeInGain(0L, 0L, 0.7f), 0.001f)
        // Partial target gain scales proportionally
        assertEquals(0.05f, EzanAudioFocusPlayer.computeFadeInGain(0L, totalMs, 0.5f), 0.005f)
        assertEquals(0.50f, EzanAudioFocusPlayer.computeFadeInGain(totalMs, totalMs, 0.5f), 0.001f)
    }

    @Test
    fun `UserPreferences effectiveFadeInSecondsFor respects toggle, scope, pre-reminders, and sahur`() {
        val disabled = UserPreferences(fadeInEzanEnabled = false, fadeInDurationSeconds = 12)
        assertEquals(0, disabled.effectiveFadeInSecondsFor(PrayerType.IMSAK))
        assertEquals(0, disabled.effectiveFadeInSecondsFor(PrayerType.OGLE))

        val allPrayers = UserPreferences(
            fadeInEzanEnabled = true,
            fadeInDurationSeconds = 12,
            fadeInImsakOnly = false
        )
        assertEquals(12, allPrayers.effectiveFadeInSecondsFor(PrayerType.IMSAK))
        assertEquals(12, allPrayers.effectiveFadeInSecondsFor(PrayerType.OGLE))
        assertEquals(12, allPrayers.effectiveFadeInSecondsFor(PrayerType.YATSI))
        // Pre-reminders use short chimes and never fade in
        assertEquals(0, allPrayers.effectiveFadeInSecondsFor(PrayerType.OGLE, isPreReminder = true))

        val imsakOnly = UserPreferences(
            fadeInEzanEnabled = true,
            fadeInDurationSeconds = 15,
            fadeInImsakOnly = true
        )
        assertEquals(15, imsakOnly.effectiveFadeInSecondsFor(PrayerType.IMSAK))
        assertEquals(15, imsakOnly.effectiveFadeInSecondsFor(PrayerType.IMSAK, isSahurAlarm = true))
        assertEquals(0, imsakOnly.effectiveFadeInSecondsFor(PrayerType.OGLE))
        assertEquals(0, imsakOnly.effectiveFadeInSecondsFor(PrayerType.AKSAM))
    }

    @Test
    fun `EzanHealthChecker honestly diagnoses ready, critical permissions, silent ringer, mute today, and low cache`() {
        val fullyReadyState = VakitUiState(
            preferences = UserPreferences(useAlarmAudioStream = false),
            todayIso = "2026-12-30",
            cachedOfflineDaysCount = 30,
            hasNotificationPermission = true,
            canScheduleExactAlarms = true,
            canUseFullScreenIntent = true,
            isIgnoringBatteryOptimizations = true,
            deviceRingerMode = AudioManager.RINGER_MODE_NORMAL,
            isDeviceDndActive = false
        )
        val readyReport = EzanHealthChecker.evaluate(fullyReadyState)
        assertEquals(EzanHealthStatus.READY, readyReport.status)
        assertEquals(100, readyReport.scorePercent)
        assertTrue(readyReport.issueItems.isEmpty())

        // Missing notification permission -> CRITICAL
        val noNotifReport = EzanHealthChecker.evaluate(
            fullyReadyState.copy(hasNotificationPermission = false)
        )
        assertEquals(EzanHealthStatus.CRITICAL, noNotifReport.status)
        assertTrue(noNotifReport.issueItems.any { it.action == EzanHealthAction.REQUEST_NOTIFICATIONS })

        // Phone silent + Alarm Audio Stream OFF -> ATTENTION with 1-tap ENABLE_ALARM_STREAM
        val silentRingerState = fullyReadyState.copy(
            deviceRingerMode = AudioManager.RINGER_MODE_SILENT
        )
        val silentReport = EzanHealthChecker.evaluate(silentRingerState)
        assertEquals(EzanHealthStatus.ATTENTION, silentReport.status)
        assertTrue(silentReport.issueItems.any { it.action == EzanHealthAction.ENABLE_ALARM_STREAM })

        // Turning Alarm Audio Stream ON immediately clears the silent-ringer warning
        val alarmStreamFixedReport = EzanHealthChecker.evaluate(
            silentRingerState.copy(
                preferences = silentRingerState.preferences.copy(useAlarmAudioStream = true)
            )
        )
        assertEquals(EzanHealthStatus.READY, alarmStreamFixedReport.status)

        // Muted today + low offline cache -> both reported with direct actions
        val mutedAndLowCacheReport = EzanHealthChecker.evaluate(
            fullyReadyState.copy(
                preferences = fullyReadyState.preferences.copy(mutedUntilDateIso = "2026-12-30"),
                cachedOfflineDaysCount = 2
            )
        )
        assertEquals(EzanHealthStatus.ATTENTION, mutedAndLowCacheReport.status)
        assertTrue(mutedAndLowCacheReport.issueItems.any { it.action == EzanHealthAction.UNMUTE_TODAY })
        assertTrue(mutedAndLowCacheReport.issueItems.any { it.action == EzanHealthAction.SYNC_30_DAYS })

        // All 6 prayers SILENT -> warns with OPEN_SOUND_SETTINGS
        val allSilentReport = EzanHealthChecker.evaluate(
            fullyReadyState.copy(
                preferences = fullyReadyState.preferences.copy(
                    alertConfigs = PrayerType.entries.associateWith {
                        PrayerAlertConfig(prayerType = it, alertMode = AlertMode.SILENT)
                    }
                )
            )
        )
        assertEquals(EzanHealthStatus.ATTENTION, allSilentReport.status)
        assertTrue(allSilentReport.issueItems.any { it.action == EzanHealthAction.OPEN_SOUND_SETTINGS })
    }

    @Test
    fun `SettingsSoundPage Fade-In controls and SettingsDevicePage Ezan Health Card work end-to-end`() {
        var prefs by mutableStateOf(
            UserPreferences(
                fadeInEzanEnabled = false,
                fadeInDurationSeconds = 8,
                fadeInImsakOnly = false,
                useAlarmAudioStream = false
            )
        )
        var fadePreviewClicked = false
        var liveTestClicked = false

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                SettingsScreen(
                    state = VakitUiState(
                        preferences = prefs,
                        todayIso = "2026-12-30",
                        cachedOfflineDaysCount = 30,
                        hasNotificationPermission = true,
                        canScheduleExactAlarms = true,
                        canUseFullScreenIntent = true,
                        isIgnoringBatteryOptimizations = true,
                        deviceRingerMode = AudioManager.RINGER_MODE_SILENT
                    ),
                    onOpenCityPicker = {},
                    onSync30Days = {},
                    onSyncAnnualCache = {},
                    onToggleBackgroundAutoRefresh = {},
                    onPinHomeWidget = {},
                    onToggleElderlyReadingMode = {},
                    onChangeEzanVolumePercent = {},
                    onPreviewCurrentEzanVolume = {},
                    onToggleFadeInEzan = { prefs = prefs.copy(fadeInEzanEnabled = it) },
                    onSelectFadeInDurationSeconds = {
                        prefs = prefs.copy(fadeInEzanEnabled = true, fadeInDurationSeconds = it)
                    },
                    onToggleFadeInImsakOnly = { prefs = prefs.copy(fadeInImsakOnly = it) },
                    onPreviewFadeInEzan = { fadePreviewClicked = true },
                    onTogglePreReminder = {},
                    onSelectPreReminderMinutesAll = {},
                    onToggleFridayReminder = {},
                    onSelectFridayReminderMinutes = {},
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
                    onSendTestNotification = { liveTestClicked = true },
                    onPreviewSilenceScreen = {},
                    onToggleAlarmAudioStream = { prefs = prefs.copy(useAlarmAudioStream = it) },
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

        // 1. Open Ses & Uyarılar and exercise standalone Artarak Yükselen Ses card
        composeTestRule.onNodeWithTag("settings_tab_ezan").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_sound_page")
            .performScrollToNode(hasTestTag("fade_in_ezan_switch"))
        composeTestRule.onNodeWithText("Artarak Yükselen Ses").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fade_in_ezan_switch").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(prefs.fadeInEzanEnabled)

        composeTestRule.onNodeWithTag("settings_sound_page")
            .performScrollToNode(hasTestTag("fade_in_dur_12"))
        composeTestRule.onNodeWithTag("fade_in_dur_12").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(12, prefs.fadeInDurationSeconds)

        composeTestRule.onNodeWithTag("settings_sound_page")
            .performScrollToNode(hasTestTag("fade_in_scope_imsak"))
        composeTestRule.onNodeWithTag("fade_in_scope_imsak").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(prefs.fadeInImsakOnly)

        composeTestRule.onNodeWithTag("settings_sound_page")
            .performScrollToNode(hasTestTag("fade_in_preview_btn"))
        composeTestRule.onNodeWithTag("fade_in_preview_btn").assertIsDisplayed().performClick()
        assertTrue(fadePreviewClicked)

        // Return to Hub -> open Pil, İzinler & Cihaz -> verify Ezan Hazır mı? card
        composeTestRule.onNodeWithTag("settings_subpage_back").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_tab_battery_device").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ezan_health_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("health_issue_ringer_stream").assertIsDisplayed()

        // 1-tap fix turns on Alarm Audio Stream and resolves the health card to READY!
        composeTestRule.onNodeWithTag("health_action_ringer_stream").performClick()
        composeTestRule.waitForIdle()
        assertTrue(prefs.useAlarmAudioStream)
        composeTestRule.onNodeWithTag("ezan_health_headline")
            .assertTextContains("Ezan Tamamen Hazır", substring = true)

        composeTestRule.onNodeWithTag("health_quick_test_btn").performClick()
        assertTrue(liveTestClicked)
    }

    @Test
    fun `VakitlerScreen switches to truly simplified ElderlyVakitlerView in Büyük Yazı mode`() {
        var elderlyEnabled by mutableStateOf(true)
        var mutedTodayIso by mutableStateOf<String?>(null)
        var cityPickerOpened = false
        var cycledPrayer: PrayerType? = null

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = false,
                elderlyReadingMode = elderlyEnabled,
                animationLevel = AnimationLevel.OFF
            ) {
                VakitlerScreen(
                    state = VakitUiState(
                        preferences = UserPreferences(
                            elderlyReadingMode = elderlyEnabled,
                            mutedUntilDateIso = mutedTodayIso
                        ),
                        todayIso = "2026-12-30"
                    ),
                    onOpenCityPicker = { cityPickerOpened = true },
                    onSyncNow = {},
                    onToggleMuteToday = {
                        mutedTodayIso = if (mutedTodayIso == null) "2026-12-30" else null
                    },
                    onToggleFastingQuickView = {},
                    onCycleAlertMode = { cycledPrayer = it },
                    onConfigurePrayer = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Simplified elderly layout is active with giant hero + city button (no inline mute button)
        composeTestRule.onNodeWithTag("elderly_vakitler_view").assertIsDisplayed()
        composeTestRule.onNodeWithTag("elderly_hero_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("elderly_mute_today_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("elderly_change_city_btn").assertIsDisplayed()

        // Quick city button opens city picker
        composeTestRule.onNodeWithTag("elderly_change_city_btn").performClick()
        assertTrue(cityPickerOpened)

        // When muted via Susturma Seçenekleri, honest muted banner is still shown
        mutedTodayIso = "2026-12-30"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("elderly_muted_banner").assertIsDisplayed()

        // Spacious prayer rows preserve all standard test tags and quick-cycle alerts cleanly
        composeTestRule.onNodeWithTag("elderly_vakitler_view")
            .performScrollToNode(hasTestTag("prayer_row_ogle"))
        composeTestRule.onNodeWithTag("prayer_row_ogle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_alert_ogle").performClick()
        assertEquals(PrayerType.OGLE, cycledPrayer)

        // Turning Büyük Yazı OFF restores the standard layout
        elderlyEnabled = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("elderly_vakitler_view").assertDoesNotExist()
        composeTestRule.onNodeWithTag("vakitler_list").assertIsDisplayed()
        assertFalse(elderlyEnabled)
    }
}
