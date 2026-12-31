package com.example

import android.app.Activity
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.model.AnimationLevel
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.VakitTheme
import com.example.ui.util.AppBrightnessController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class AppBrightnessRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `resolveWindowBrightness maps disabled, clamped, mid, and max levels accurately`() {
        assertEquals(
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
            AppBrightnessController.resolveWindowBrightness(enabled = false, percent = 100),
            0.0001f
        )
        assertEquals(
            0.25f,
            AppBrightnessController.resolveWindowBrightness(enabled = true, percent = 5),
            0.0001f
        )
        assertEquals(
            0.85f,
            AppBrightnessController.resolveWindowBrightness(enabled = true, percent = 85),
            0.0001f
        )
        assertEquals(
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL,
            AppBrightnessController.resolveWindowBrightness(enabled = true, percent = 100),
            0.0001f
        )
        assertEquals(
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL,
            AppBrightnessController.resolveWindowBrightness(enabled = true, percent = 140),
            0.0001f
        )
    }

    @Test
    fun `mirror persistence and window application elevate to max and cleanly restore system brightness`() {
        val context = RuntimeEnvironment.getApplication()
        AppBrightnessController.clearMirror(context)

        val defaultMirror = AppBrightnessController.readMirror(context)
        assertFalse(defaultMirror.enabled)
        assertEquals(UserPreferences.APP_BRIGHTNESS_DEFAULT, defaultMirror.percent)

        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val window = activity.window

        // Save 100% Max in mirror and apply to window (simulating cold-start frame 0 / onResume)
        AppBrightnessController.writeMirror(context, enabled = true, percent = 100)
        val maxMirror = AppBrightnessController.readMirror(context)
        assertTrue(maxMirror.enabled)
        assertEquals(100, maxMirror.percent)

        AppBrightnessController.applyCachedToWindow(context, window, force = true)
        assertEquals(
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL,
            window.attributes.screenBrightness,
            0.001f
        )

        // Update to 80%
        AppBrightnessController.writeMirror(context, enabled = true, percent = 80)
        AppBrightnessController.applyCachedToWindow(context, window, force = true)
        assertEquals(0.80f, window.attributes.screenBrightness, 0.001f)

        // Disable -> window must immediately return to BRIGHTNESS_OVERRIDE_NONE (-1f)
        AppBrightnessController.writeMirror(context, enabled = false, percent = 80)
        AppBrightnessController.applyCachedToWindow(context, window, force = true)
        assertEquals(
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
            window.attributes.screenBrightness,
            0.001f
        )
    }

    @Test
    fun `Settings Otomatik Ekran Parlakligi switch, presets, and live badge work end to end`() {
        var prefs by mutableStateOf(
            UserPreferences(
                appBrightnessEnabled = false,
                appBrightnessPercent = UserPreferences.APP_BRIGHTNESS_DEFAULT,
                animationLevel = AnimationLevel.OFF
            )
        )

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = false,
                elderlyReadingMode = prefs.elderlyReadingMode,
                animationLevel = prefs.animationLevel
            ) {
                SettingsScreen(
                    state = VakitUiState(preferences = prefs),
                    onOpenCityPicker = {},
                    onSync30Days = {},
                    onSyncAnnualCache = {},
                    onToggleBackgroundAutoRefresh = {},
                    onPinHomeWidget = {},
                    onToggleElderlyReadingMode = {},
                    onToggleAppBrightness = { prefs = prefs.copy(appBrightnessEnabled = it) },
                    onChangeAppBrightnessPercent = { prefs = prefs.copy(appBrightnessPercent = it) },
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

        // Navigate into Konum ve Görünüm
        composeTestRule.onNodeWithTag("settings_tab_location_display").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("app_brightness_switch"))
        composeTestRule.onNodeWithTag("app_brightness_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_brightness_slider").assertDoesNotExist()

        // Enable Otomatik Ekran Parlaklığı
        composeTestRule.onNodeWithTag("app_brightness_switch").performClick()
        composeTestRule.waitForIdle()
        assertTrue(prefs.appBrightnessEnabled)

        composeTestRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("app_brightness_slider"))
        composeTestRule.onNodeWithTag("app_brightness_value_badge").assertTextEquals("%85")
        composeTestRule.onNodeWithTag("brightness_preset_60").assertIsDisplayed()
        composeTestRule.onNodeWithTag("brightness_preset_80").assertIsDisplayed()
        composeTestRule.onNodeWithTag("brightness_preset_90").assertIsDisplayed()
        composeTestRule.onNodeWithTag("brightness_preset_100").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_brightness_slider").assertIsDisplayed()

        // Tap Maks (100%)
        composeTestRule.onNodeWithTag("brightness_preset_100").performClick()
        composeTestRule.waitForIdle()
        assertEquals(100, prefs.appBrightnessPercent)
        composeTestRule.onNodeWithTag("app_brightness_value_badge").assertTextEquals("%100 · Maks")

        // Tap %60
        composeTestRule.onNodeWithTag("brightness_preset_60").performClick()
        composeTestRule.waitForIdle()
        assertEquals(60, prefs.appBrightnessPercent)
        composeTestRule.onNodeWithTag("app_brightness_value_badge").assertTextEquals("%60")

        // Disable -> controls collapse cleanly
        composeTestRule.onNodeWithTag("app_brightness_switch").performClick()
        composeTestRule.waitForIdle()
        assertFalse(prefs.appBrightnessEnabled)
        composeTestRule.onNodeWithTag("app_brightness_slider").assertDoesNotExist()
    }
}
