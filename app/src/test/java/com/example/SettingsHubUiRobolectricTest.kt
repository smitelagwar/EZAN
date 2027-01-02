package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import com.example.audio.EzanAudioFocusPlayer
import com.example.model.AnimationLevel
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.VakitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class SettingsHubUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `Settings Hub renders calm grouped layout without duplicate header chip and drills cleanly into sub-pages`() {
        var previewSilenceClicked = false
        var testNotifClicked = false

        assertTrue(UserPreferences().useAlarmAudioStream)

        val initialState = VakitUiState(
            preferences = UserPreferences(
                ezanVolumePercent = EzanAudioFocusPlayer.hardwareStepToPercent(5, 7)
            ),
            volumeMaxSteps = 7,
            hasNotificationPermission = true,
            canScheduleExactAlarms = true,
            canUseFullScreenIntent = true,
            isIgnoringBatteryOptimizations = true
        )

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                SettingsScreen(
                    state = initialState,
                    onOpenCityPicker = {},
                    onSync30Days = {},
                    onSyncAnnualCache = {},
                    onToggleBackgroundAutoRefresh = {},
                    onPinHomeWidget = {},
                    onToggleElderlyReadingMode = {},
                    onChangeEzanVolumePercent = {},
                    onPreviewCurrentEzanVolume = {},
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
                    onSendTestNotification = { testNotifClicked = true },
                    onPreviewSilenceScreen = { previewSilenceClicked = true },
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

        // 1. Calm Root Hub: header, unified 8-row categories card, zero Hızlı Kontrol switches
        composeTestRule.onNodeWithTag("settings_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_elderly_mode_chip").assertDoesNotExist()
        composeTestRule.onNodeWithTag("mute_today_switch").assertDoesNotExist()
        composeTestRule.onNodeWithTag("live_countdown_switch").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_tab_location_data").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_tab_appearance").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_tab_ezan").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_tab_silence_options").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_tab_live_notification").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_tab_cuma_silent").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_tab_battery_device").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("settings_tab_advanced"))
        composeTestRule.onNodeWithTag("settings_tab_advanced").assertIsDisplayed()

        // Quick Test actions right on the Hub (scroll inside default Robolectric viewport)
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("preview_silence_screen_button"))
        composeTestRule.onNodeWithTag("preview_silence_screen_button").performClick()
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("send_test_notification_button"))
        composeTestRule.onNodeWithTag("send_test_notification_button").performClick()
        assertTrue(previewSilenceClicked)
        assertTrue(testNotifClicked)

        // 2. Drill down into Susturma Seçenekleri -> verify centralized iOS silence switches + power key -> back
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("settings_tab_silence_options"))
        composeTestRule.onNodeWithTag("settings_tab_silence_options").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Susturma Seçenekleri")
        composeTestRule.onNodeWithTag("mute_today_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mute_two_hours_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("skip_next_prayer_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_silence_options_page")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("alarm_stream_switch"))
        composeTestRule.onNodeWithTag("alarm_stream_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_silence_options_page")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("fullscreen_silence_switch"))
        composeTestRule.onNodeWithTag("fullscreen_silence_switch").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ezan Okunurken Tam Ekran Aç").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_silence_options_page")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("silence_on_power_key_switch"))
        composeTestRule.onNodeWithTag("silence_on_power_key_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_silence_options_page")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("auto_silent_switch"))
        composeTestRule.onNodeWithTag("auto_silent_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_subpage_back").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list").assertIsDisplayed()

        // 3. Drill down into Ses & Uyarılar -> verify top bar + volume bar -> return to Hub
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("settings_tab_ezan"))
        composeTestRule.onNodeWithTag("settings_tab_ezan").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Ses & Uyarılar")
        composeTestRule.onNodeWithTag("ezan_volume_step_label").assertDoesNotExist()
        composeTestRule.onNodeWithTag("ezan_volume_slider").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ezan_volume_test_btn").assertIsDisplayed()

        composeTestRule.onNodeWithTag("settings_subpage_back").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list").assertIsDisplayed()

        // 4. Drill down into Görünüm -> verify top bar & Dün/Bugün/Yarın + Animasyonlar switches -> back
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("settings_tab_appearance"))
        composeTestRule.onNodeWithTag("settings_tab_appearance").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Görünüm")
        composeTestRule.onNodeWithTag("settings_appearance_page")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("show_home_day_switcher_switch"))
        composeTestRule.onNodeWithTag("show_home_day_switcher_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_appearance_page")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("anim_enabled_switch"))
        composeTestRule.onNodeWithTag("anim_enabled_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_subpage_back").performClick()
        composeTestRule.waitForIdle()

        // 4b. Drill down into Konum & Veriler -> verify top bar -> back
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("settings_tab_location_data"))
        composeTestRule.onNodeWithTag("settings_tab_location_data").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Konum & Veriler")
        composeTestRule.onNodeWithTag("settings_subpage_back").performClick()
        composeTestRule.waitForIdle()

        // 5. Drill down into Ramazan & Cuma -> verify top bar -> back
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("settings_tab_cuma_silent"))
        composeTestRule.onNodeWithTag("settings_tab_cuma_silent").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Ramazan & Cuma")
        composeTestRule.onNodeWithTag("settings_subpage_back").performClick()
        composeTestRule.waitForIdle()

        // 6. Drill down into Pil, İzinler & Cihaz -> verify unified permissions (setup/reset moved to Advanced) -> back
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("settings_tab_battery_device"))
        composeTestRule.onNodeWithTag("settings_tab_battery_device").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Pil, İzinler & Cihaz")
        composeTestRule.onNodeWithText("Bildirimler").assertIsDisplayed()
        composeTestRule.onNodeWithTag("compat_notif_perm_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("alarm_stream_switch").assertDoesNotExist()
        composeTestRule.onNodeWithTag("reset_app_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_subpage_back").performClick()
        composeTestRule.waitForIdle()

        // 7. Drill down into Gelişmiş Ayarlar -> verify Widgets + Setup & Reset moved here -> back
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("settings_tab_advanced"))
        composeTestRule.onNodeWithTag("settings_tab_advanced").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Gelişmiş Ayarlar")
        composeTestRule.onNodeWithTag("pin_home_widget_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_advanced_page")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("reset_app_button"))
        composeTestRule.onNodeWithTag("replay_onboarding_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reset_app_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_subpage_back").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list").assertIsDisplayed()
    }

    @Test
    fun `refined hardware volume bar steps accurately on plus and minus edge buttons`() {
        var volumePercent by mutableStateOf(EzanAudioFocusPlayer.hardwareStepToPercent(4, 7))

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                SettingsScreen(
                    state = VakitUiState(
                        preferences = UserPreferences(ezanVolumePercent = volumePercent),
                        volumeMaxSteps = 7
                    ),
                    onOpenCityPicker = {},
                    onSync30Days = {},
                    onSyncAnnualCache = {},
                    onToggleBackgroundAutoRefresh = {},
                    onPinHomeWidget = {},
                    onToggleElderlyReadingMode = {},
                    onChangeEzanVolumePercent = { volumePercent = it },
                    onPreviewCurrentEzanVolume = {},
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

        composeTestRule.onNodeWithTag("ezan_volume_step_label").assertDoesNotExist()
        composeTestRule.onNodeWithTag("ezan_volume_slider").assertIsDisplayed()
        assertEquals(4, EzanAudioFocusPlayer.percentToHardwareStep(volumePercent, 7))

        // Slide progress to step 6 of 7 (normalized 5/6)
        composeTestRule.onNodeWithTag("ezan_volume_slider")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(5f / 6f) }
        composeTestRule.waitForIdle()
        assertEquals(6, EzanAudioFocusPlayer.percentToHardwareStep(volumePercent, 7))

        // Slide progress down to step 2 of 7 (normalized 1/6)
        composeTestRule.onNodeWithTag("ezan_volume_slider")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1f / 6f) }
        composeTestRule.waitForIdle()
        assertEquals(2, EzanAudioFocusPlayer.percentToHardwareStep(volumePercent, 7))
    }
}
