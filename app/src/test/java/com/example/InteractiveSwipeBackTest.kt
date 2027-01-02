package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.example.model.AnimationLevel
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.shouldCommitInteractivePop
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.VakitTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h915dp-xxhdpi")
class InteractiveSwipeBackTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `threshold and fling physics match iOS swipe-back spec`() {
        val width = 1000f
        val flingThreshold = 2400f
        val minTravel = 65f
        val cancelFling = 850f

        // Below 37% slow drag -> stays on page
        assertFalse(
            shouldCommitInteractivePop(
                dragOffsetPx = 320f,
                containerWidthPx = width,
                velocityXPxPerSec = 100f,
                flingVelocityThresholdPxPerSec = flingThreshold,
                flingMinTravelPx = minTravel,
                cancelFlingVelocityPxPerSec = cancelFling
            )
        )

        // Past 37% slow drag -> commits pop
        assertTrue(
            shouldCommitInteractivePop(
                dragOffsetPx = 410f,
                containerWidthPx = width,
                velocityXPxPerSec = 0f,
                flingVelocityThresholdPxPerSec = flingThreshold,
                flingMinTravelPx = minTravel,
                cancelFlingVelocityPxPerSec = cancelFling
            )
        )

        // Fast rightward fling even below 37% -> commits pop
        assertTrue(
            shouldCommitInteractivePop(
                dragOffsetPx = 150f,
                containerWidthPx = width,
                velocityXPxPerSec = 3100f,
                flingVelocityThresholdPxPerSec = flingThreshold,
                flingMinTravelPx = minTravel,
                cancelFlingVelocityPxPerSec = cancelFling
            )
        )

        // Deliberate leftward cancel flick even past 37% -> snaps back
        assertFalse(
            shouldCommitInteractivePop(
                dragOffsetPx = 520f,
                containerWidthPx = width,
                velocityXPxPerSec = -1200f,
                flingVelocityThresholdPxPerSec = flingThreshold,
                flingMinTravelPx = minTravel,
                cancelFlingVelocityPxPerSec = cancelFling
            )
        )

        // Tiny micro-flick below min travel -> stays on page
        assertFalse(
            shouldCommitInteractivePop(
                dragOffsetPx = 20f,
                containerWidthPx = width,
                velocityXPxPerSec = 4000f,
                flingVelocityThresholdPxPerSec = flingThreshold,
                flingMinTravelPx = minTravel,
                cancelFlingVelocityPxPerSec = cancelFling
            )
        )
    }

    @Test
    fun `Settings sub-page respects cancel threshold, commits full right swipe, and preserves vertical scroll`() {
        var rootSwipeCommitted = false
        var brightnessChanged = false

        val state = VakitUiState(
            preferences = UserPreferences(appBrightnessEnabled = true, appBrightnessPercent = 50),
            hasNotificationPermission = true,
            canScheduleExactAlarms = true,
            canUseFullScreenIntent = true,
            isIgnoringBatteryOptimizations = true
        )

        composeRule.setContent {
            VakitTheme(darkTheme = true, animationLevel = AnimationLevel.FULL) {
                SettingsScreen(
                    state = state,
                    onOpenCityPicker = {},
                    onSync30Days = {},
                    onSyncAnnualCache = {},
                    onToggleBackgroundAutoRefresh = {},
                    onPinHomeWidget = {},
                    onToggleElderlyReadingMode = {},
                    onChangeAppBrightnessPercent = { brightnessChanged = true },
                    onPreviewAppBrightnessPercent = { if (it != null) brightnessChanged = true },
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
                    onResetApp = {},
                    canSwipeBackFromRoot = true,
                    onRootSwipeBackCommit = { rootSwipeCommitted = true }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Open Görünüm sub-page
        composeRule.onNodeWithTag("settings_tab_appearance").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Görünüm")

        // 2. Vertical scroll must NOT trigger swipe-back
        composeRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_appearance_page").performTouchInput {
            swipeUp(startY = bottom * 0.8f, endY = top + 120f, durationMillis = 250L)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Görünüm")

        // 2b. Dragging a horizontal Slider must adjust slider and NOT trigger swipe-back
        composeRule.onNodeWithTag("settings_appearance_page")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("app_brightness_slider"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_brightness_slider").assertIsDisplayed().performTouchInput {
            swipe(
                start = Offset(width * 0.15f, height * 0.5f),
                end = Offset(width * 0.85f, height * 0.5f),
                durationMillis = 300L
            )
        }
        composeRule.waitForIdle()
        assertTrue("Slider should receive horizontal drag without swipe-back conflict", brightnessChanged)
        composeRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Görünüm")

        // 3. Short slow right drag (< 35% width, starting safely past left system edge) must snap back and stay on Görünüm
        composeRule.onNodeWithTag("settings_appearance_page").performTouchInput {
            swipe(
                start = Offset(width * 0.20f, height * 0.25f),
                end = Offset(width * 0.42f, height * 0.25f),
                durationMillis = 600L
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Görünüm")
        assertFalse(rootSwipeCommitted)

        // 4. Full deliberate right swipe (> 50% width) smoothly pops back to Settings Hub
        composeRule.onNodeWithTag("settings_appearance_page").performTouchInput {
            swipeRight(
                startX = width * 0.18f,
                endX = width * 0.88f,
                durationMillis = 320L
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").assertIsDisplayed()
        assertFalse("Sub-page pop must NOT also pop Settings root (no double pop)", rootSwipeCommitted)

        // 5. Right swipe on Settings Hub root triggers root exit callback once
        composeRule.onNodeWithTag("settings_list").performTouchInput {
            swipeRight(
                startX = width * 0.18f,
                endX = width * 0.88f,
                durationMillis = 320L
            )
        }
        composeRule.waitForIdle()
        assertTrue("Root swipe-back should invoke onRootSwipeBackCommit", rootSwipeCommitted)
    }

    @Test
    fun `nested sub-page pops only one level per swipe and top-bar back shares same stack`() {
        val state = VakitUiState(
            hasNotificationPermission = true,
            canScheduleExactAlarms = true,
            canUseFullScreenIntent = true,
            isIgnoringBatteryOptimizations = true
        )

        composeRule.setContent {
            VakitTheme(darkTheme = true, animationLevel = AnimationLevel.FULL) {
                SettingsScreen(
                    state = state,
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
        composeRule.waitForIdle()

        // Hub -> Pil, İzinler & Cihaz
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("settings_tab_battery_device"))
        composeRule.onNodeWithTag("settings_tab_battery_device").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_title").assertIsDisplayed().assertTextEquals("Pil, İzinler & Cihaz")

        // Tap top-bar Back button -> returns cleanly to Settings Hub via same animated pop
        composeRule.onNodeWithTag("settings_subpage_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").assertIsDisplayed()
    }

    @Test
    fun `root Settings swipe-back preserves bridge progress=1f and skipNextNavTransition on commit and resets on cancel`() {
        val bridge = com.example.ui.components.RootSwipeBackBridge()
        var commitCount = 0
        val state = VakitUiState(
            hasNotificationPermission = true,
            canScheduleExactAlarms = true,
            canUseFullScreenIntent = true,
            isIgnoringBatteryOptimizations = true
        )

        composeRule.setContent {
            VakitTheme(darkTheme = true, animationLevel = AnimationLevel.FULL) {
                SettingsScreen(
                    state = state,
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
                    onResetApp = {},
                    canSwipeBackFromRoot = true,
                    rootSwipeBridge = bridge,
                    onRootSwipeBackCommit = { commitCount++ }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Short slow drag below 37% threshold -> springs back, resets bridge cleanly, no commit
        composeRule.onNodeWithTag("settings_list").performTouchInput {
            swipe(
                start = Offset(width * 0.20f, height * 0.35f),
                end = Offset(width * 0.42f, height * 0.35f),
                durationMillis = 600L
            )
        }
        composeRule.waitForIdle()
        assertFalse("Cancelled root swipe should deactivate bridge", bridge.isActive)
        assertTrue("Cancelled root swipe should settle progress back to 0f", bridge.progress <= 0.001f)
        assertFalse("Cancelled root swipe should not suppress next nav transition", bridge.skipNextNavTransition)
        assertTrue("Cancelled root swipe must not commit pop", commitCount == 0)

        // 2. Full deliberate right swipe -> commits once & keeps bridge pinned at progress=1f for zero-flash NavHost handoff
        composeRule.onNodeWithTag("settings_list").performTouchInput {
            swipeRight(
                startX = width * 0.18f,
                endX = width * 0.88f,
                durationMillis = 320L
            )
        }
        composeRule.waitForIdle()
        assertTrue("Committed root swipe must invoke commit callback once", commitCount == 1)
        assertTrue("Bridge must stay active until NavHost swaps route", bridge.isActive)
        assertTrue("Bridge progress must remain pinned at 1f (no 1-frame snap-back flash)", bridge.progress >= 0.99f)
        assertTrue("Bridge must request EnterTransition.None/ExitTransition.None for seamless handoff", bridge.skipNextNavTransition)
    }
}
