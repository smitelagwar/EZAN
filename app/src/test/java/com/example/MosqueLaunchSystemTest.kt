package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.model.AnimationLevel
import com.example.model.LaunchSplashPalette
import com.example.model.LaunchSplashSpeed
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.branding.mosque_launch.LaunchSplashMode
import com.example.ui.branding.mosque_launch.LaunchStagePaletteSpec
import com.example.ui.branding.mosque_launch.MosqueLaunchChoreography
import com.example.ui.branding.mosque_launch.MosqueToLogoLaunchOverlay
import com.example.ui.screens.SettingsScreen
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
class MosqueLaunchSystemTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `LaunchSplashSpeed and LaunchSplashPalette defaults and key round-trips are exact`() {
        val defaultPrefs = UserPreferences()
        assertEquals(LaunchSplashSpeed.FAST_DAILY, defaultPrefs.launchSplashSpeed)
        assertEquals(LaunchSplashPalette.EMERALD_SAND, defaultPrefs.launchSplashPalette)

        LaunchSplashSpeed.entries.forEach { speed ->
            assertEquals(speed, LaunchSplashSpeed.fromKey(speed.key))
        }
        LaunchSplashPalette.entries.forEach { palette ->
            assertEquals(palette, LaunchSplashPalette.fromKey(palette.key))
        }
        assertEquals(LaunchSplashSpeed.FAST_DAILY, LaunchSplashSpeed.fromKey("unknown_key"))
        assertEquals(LaunchSplashPalette.EMERALD_SAND, LaunchSplashPalette.fromKey("unknown_key"))

        val emeraldSpec = LaunchStagePaletteSpec.forPalette(LaunchSplashPalette.EMERALD_SAND)
        val whiteSpec = LaunchStagePaletteSpec.forPalette(LaunchSplashPalette.PURE_WHITE)
        assertFalse(emeraldSpec.isLightSurface)
        assertTrue(whiteSpec.isLightSurface)
        assertEquals(1000L, LaunchSplashMode.INSTANT_SEAL.totalDurationMs)
        assertEquals("Anında (1 sn)", LaunchSplashSpeed.INSTANT.label)
    }

    @Test
    fun `Epic setup choreography progresses smoothly through all 4 architectural acts`() {
        // Act 1: Monumental külliye present, minaret spire intact, progress rail active
        val act1 = MosqueLaunchChoreography.evaluate(LaunchSplashMode.EPIC_SETUP, 0.25f, isLightweight = false)
        assertTrue(act1.farArchitecturePresence > 0.95f)
        assertEquals(0f, act1.minaretSpireMorph, 0.001f)
        assertEquals(0f, act1.domeCarveProgress, 0.001f)
        assertTrue(act1.waterReflectionAlpha > 0.8f)
        assertTrue(act1.progressRailAlpha > 0.9f)
        assertEquals("Konum ve şehir mühürleniyor", act1.statusLabel)

        // Act 2: Far twin minarets retreat into mist
        val act2 = MosqueLaunchChoreography.evaluate(LaunchSplashMode.EPIC_SETUP, 0.50f, isLightweight = false)
        assertTrue(act2.farArchitecturePresence < 0.25f)
        assertTrue(act2.farParallaxRetreat > 0.75f)
        assertEquals("Diyanet namaz vakitleri işleniyor", act2.statusLabel)

        // Act 3: Golden light-blade actively carving between minaret and dome
        val act3 = MosqueLaunchChoreography.evaluate(LaunchSplashMode.EPIC_SETUP, 0.67f, isLightweight = false)
        assertTrue(act3.lightSlitIntensity > 0.7f)
        assertTrue(act3.minaretSpireMorph in 0.15f..0.85f)
        assertTrue(act3.domeCarveProgress in 0.15f..0.85f)
        assertEquals("Ezan alarmları hazırlanıyor", act3.statusLabel)

        // Act 4A: Official #26 locked in, sheen & shockwave active, wordmark visible
        val act4a = MosqueLaunchChoreography.evaluate(LaunchSplashMode.EPIC_SETUP, 0.84f, isLightweight = false)
        assertEquals(1f, act4a.minaretSpireMorph, 0.001f)
        assertEquals(1f, act4a.domeCarveProgress, 0.001f)
        assertTrue(act4a.sealLockProgress > 0.95f)
        assertTrue(act4a.wordmarkAlpha > 0.8f)
        assertTrue(act4a.shockwaveProgress > 0.2f)
        assertTrue(act4a.satinSheenProgress in 0.1f..0.9f)
        assertEquals(0f, act4a.curtainLiftProgress, 0.001f)

        // Act 4B: Emerald curtain lifts cleanly to 1.0
        val act4b = MosqueLaunchChoreography.evaluate(LaunchSplashMode.EPIC_SETUP, 1.0f, isLightweight = false)
        assertEquals(1f, act4b.curtainLiftProgress, 0.001f)
    }

    @Test
    fun `Daily fast and instant modes never show progress rail and lightweight mode disables heavy effects`() {
        val dailyMid = MosqueLaunchChoreography.evaluate(LaunchSplashMode.DAILY_FAST, 0.40f, isLightweight = false)
        assertEquals(0f, dailyMid.progressRailAlpha, 0.001f)
        assertTrue(dailyMid.lightSlitIntensity > 0.5f)

        val dailySeal = MosqueLaunchChoreography.evaluate(LaunchSplashMode.DAILY_FAST, 0.72f, isLightweight = false)
        assertEquals(1f, dailySeal.minaretSpireMorph, 0.001f)
        assertEquals(1f, dailySeal.domeCarveProgress, 0.001f)
        assertTrue(dailySeal.sealLockProgress > 0.95f)

        val instant = MosqueLaunchChoreography.evaluate(LaunchSplashMode.INSTANT_SEAL, 0.30f, isLightweight = false)
        assertEquals(0f, instant.progressRailAlpha, 0.001f)
        assertEquals(1f, instant.minaretSpireMorph, 0.001f)
        assertEquals(1f, instant.sealLockProgress, 0.001f)

        // Lightweight tier suppresses stars & water reflection while keeping minaret/dome morph active
        val lightAct1 = MosqueLaunchChoreography.evaluate(LaunchSplashMode.EPIC_SETUP, 0.20f, isLightweight = true)
        assertEquals(0f, lightAct1.celestialAlpha, 0.001f)
        assertEquals(0f, lightAct1.waterReflectionAlpha, 0.001f)
        assertTrue(lightAct1.silhouetteAlpha > 0.95f)
    }

    @Test
    fun `Settings Appearance page lets users choose speed, palette, and launch live Epic and Daily previews`() {
        var prefs by mutableStateOf(
            UserPreferences(
                animationLevel = AnimationLevel.FULL,
                launchSplashSpeed = LaunchSplashSpeed.FAST_DAILY,
                launchSplashPalette = LaunchSplashPalette.EMERALD_SAND
            )
        )
        var activePreviewMode by mutableStateOf<LaunchSplashMode?>(null)

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = false,
                animationLevel = prefs.animationLevel
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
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
                        onSelectAnimationLevel = { prefs = prefs.copy(animationLevel = it) },
                        onSelectLaunchSplashSpeed = { prefs = prefs.copy(launchSplashSpeed = it) },
                        onSelectLaunchSplashPalette = { prefs = prefs.copy(launchSplashPalette = it) },
                        onPreviewLaunchSplash = { mode -> activePreviewMode = mode },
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

                    val previewMode = activePreviewMode
                    if (previewMode != null) {
                        MosqueToLogoLaunchOverlay(
                            mode = previewMode,
                            palette = prefs.launchSplashPalette,
                            isPreview = true,
                            onFinished = { activePreviewMode = null }
                        )
                    }
                }
            }
        }

        // Open Görünüm sub-page
        composeTestRule.onNodeWithTag("settings_tab_appearance").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_appearance_page").assertIsDisplayed()

        // Scroll to the Launch Splash Studio section
        composeTestRule.onNodeWithTag("settings_appearance_page")
            .performScrollToNode(hasTestTag("preview_epic_launch_button"))

        composeTestRule.onNodeWithText("AÇILIŞ SAHNESİ").assertIsDisplayed()
        composeTestRule.onNodeWithText("Minareden Logoya Açılış").assertIsDisplayed()
        composeTestRule.onNodeWithTag("preview_epic_launch_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("preview_daily_launch_button").assertIsDisplayed()

        // Select Night Black palette & Instant speed
        composeTestRule.onNodeWithTag("launch_palette_night_black").performClick()
        assertEquals(LaunchSplashPalette.NIGHT_BLACK, prefs.launchSplashPalette)

        composeTestRule.onNodeWithTag("launch_splash_speed_instant").performClick()
        assertEquals(LaunchSplashSpeed.INSTANT, prefs.launchSplashSpeed)

        // Trigger Epic Preview -> verify full-screen preview overlay mounts and dismisses cleanly via Kapat
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithTag("preview_epic_launch_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        assertEquals(LaunchSplashMode.EPIC_SETUP, activePreviewMode)
        composeTestRule.onNodeWithTag("mosque_launch_preview_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mosque_launch_preview_close_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(60L)
        assertEquals(null, activePreviewMode)
    }
}
