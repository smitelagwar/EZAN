package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.model.AnimationLevel
import com.example.model.AnnualSyncProgress
import com.example.model.CacheDiagnostics
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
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
class LocationAppearanceUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `ThemeMode Otomatik label and system light-dark resolution work accurately`() {
        assertEquals("Otomatik", ThemeMode.DYNAMIC.label)
        assertEquals("dynamic", ThemeMode.DYNAMIC.key)
        assertEquals(ThemeMode.DYNAMIC, ThemeMode.fromKey("dynamic"))

        // Automatic mode MUST strictly follow the Android system theme (light stays light, dark stays dark)
        assertFalse(ThemeMode.DYNAMIC.resolveDarkTheme(isSystemDark = false))
        assertTrue(ThemeMode.DYNAMIC.resolveDarkTheme(isSystemDark = true))

        // Explicit Light and Dark override system theme
        assertFalse(ThemeMode.LIGHT.resolveDarkTheme(isSystemDark = true))
        assertFalse(ThemeMode.LIGHT.resolveDarkTheme(isSystemDark = false))
        assertTrue(ThemeMode.DARK.resolveDarkTheme(isSystemDark = false))
        assertTrue(ThemeMode.DARK.resolveDarkTheme(isSystemDark = true))
    }

    @Test
    fun `Location and Appearance places theme options at top and every button works`() {
        var prefs by mutableStateOf(
            UserPreferences(
                themeMode = ThemeMode.DYNAMIC,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF,
                backgroundAutoRefreshEnabled = true,
                temkinOffsetMinutes = 0
            )
        )
        var annualProgress by mutableStateOf(AnnualSyncProgress())
        var cacheDiag by mutableStateOf(
            CacheDiagnostics(
                totalUpcomingDays = 365,
                officialDiyanetDays = 30,
                annualEstimateDays = 335,
                distinctCachedCitiesCount = 1,
                estimatedStorageBytes = 128_000L,
                lastSyncedAtMillis = 1_760_000_000_000L
            )
        )
        var cityPickerOpened = false
        var sync30Clicked = false
        var syncAnnualClicked = false
        var cancelAnnualClicked = false
        var clearCacheClicked = false
        var pinWidgetClicked = false

        composeTestRule.setContent {
            val resolvedDark = prefs.themeMode.resolveDarkTheme(isSystemDark = false)
            VakitTheme(
                darkTheme = resolvedDark,
                elderlyReadingMode = prefs.elderlyReadingMode,
                animationLevel = prefs.animationLevel
            ) {
                SettingsScreen(
                    state = VakitUiState(
                        preferences = prefs,
                        cachedOfflineDaysCount = cacheDiag.totalUpcomingDays,
                        cacheDiagnostics = cacheDiag,
                        isSyncingAnnual = annualProgress.isRunning,
                        annualSyncProgress = annualProgress
                    ),
                    onOpenCityPicker = { cityPickerOpened = true },
                    onSync30Days = { sync30Clicked = true },
                    onSyncAnnualCache = {
                        syncAnnualClicked = true
                        annualProgress = AnnualSyncProgress(
                            isRunning = true,
                            completedSteps = 4,
                            totalSteps = 13,
                            currentLabel = "4 / 12 ay · Temmuz 2027"
                        )
                    },
                    onCancelAnnualCache = {
                        cancelAnnualClicked = true
                        annualProgress = AnnualSyncProgress()
                    },
                    onClearPrayerCache = {
                        clearCacheClicked = true
                        cacheDiag = CacheDiagnostics()
                    },
                    onToggleBackgroundAutoRefresh = {
                        prefs = prefs.copy(backgroundAutoRefreshEnabled = it)
                    },
                    onPinHomeWidget = { pinWidgetClicked = true },
                    onToggleElderlyReadingMode = {
                        prefs = prefs.copy(elderlyReadingMode = it)
                    },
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
                    onSelectThemeMode = { prefs = prefs.copy(themeMode = it) },
                    onSelectAnimationLevel = { prefs = prefs.copy(animationLevel = it) },
                    onToggleLiveCountdownNotification = {},
                    onToggleMuteToday = {},
                    onSelectFastingViewMode = {},
                    onToggleSahurAlarm = {},
                    onSelectSahurAlarmMinutes = {},
                    onSelectSahurAlarmSoundId = {},
                    onChangeTemkinOffset = { prefs = prefs.copy(temkinOffsetMinutes = it) },
                    onReopenOnboardingWizard = {},
                    onResetApp = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Hub shows "Otomatik" (never "Dinamik")
        composeTestRule.onNodeWithText("Dinamik").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_tab_location_display").performClick()
        composeTestRule.waitForIdle()

        // 1. Theme options appear immediately at the top without scrolling
        composeTestRule.onNodeWithTag("theme_mode_dynamic").assertIsDisplayed()
        composeTestRule.onNodeWithTag("theme_mode_light").assertIsDisplayed()
        composeTestRule.onNodeWithTag("theme_mode_dark").assertIsDisplayed()
        composeTestRule.onNodeWithText("Otomatik").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dinamik").assertDoesNotExist()

        // 2. Test Theme mode buttons (Light -> Dark -> Otomatik)
        composeTestRule.onNodeWithTag("theme_mode_light").performClick()
        composeTestRule.waitForIdle()
        assertEquals(ThemeMode.LIGHT, prefs.themeMode)
        composeTestRule.onNodeWithTag("theme_auto_status_label").assertTextContains("açık tema", substring = true)

        composeTestRule.onNodeWithTag("theme_mode_dark").performClick()
        composeTestRule.waitForIdle()
        assertEquals(ThemeMode.DARK, prefs.themeMode)
        composeTestRule.onNodeWithTag("theme_auto_status_label").assertTextContains("koyu tema", substring = true)

        composeTestRule.onNodeWithTag("theme_mode_dynamic").performClick()
        composeTestRule.waitForIdle()
        assertEquals(ThemeMode.DYNAMIC, prefs.themeMode)
        composeTestRule.onNodeWithTag("theme_auto_status_label").assertTextContains("Sistem temasıyla uyumlu", substring = true)

        // 3. Test Büyük Yazı switch
        composeTestRule.onNodeWithTag("elderly_reading_mode_switch").performClick()
        composeTestRule.waitForIdle()
        assertTrue(prefs.elderlyReadingMode)
        composeTestRule.onNodeWithTag("elderly_reading_mode_switch").performClick()
        composeTestRule.waitForIdle()
        assertFalse(prefs.elderlyReadingMode)

        // 4. Test Animation level buttons
        composeTestRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("anim_level_reduced"))
        composeTestRule.onNodeWithTag("anim_level_reduced").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AnimationLevel.REDUCED, prefs.animationLevel)

        composeTestRule.onNodeWithTag("anim_level_full").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AnimationLevel.FULL, prefs.animationLevel)

        composeTestRule.onNodeWithTag("anim_level_off").performClick()
        composeTestRule.waitForIdle()
        assertEquals(AnimationLevel.OFF, prefs.animationLevel)

        // 5. Test Location, Sync 30, Annual Sync Progress + Cancel, Background Auto Refresh
        composeTestRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("change_location_button"))
        composeTestRule.onNodeWithTag("change_location_button").performClick()
        assertTrue(cityPickerOpened)

        composeTestRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("sync_30_days_button"))
        composeTestRule.onNodeWithTag("sync_30_days_button").performClick()
        assertTrue(sync30Clicked)

        composeTestRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("sync_annual_cache_button"))
        composeTestRule.onNodeWithTag("sync_annual_cache_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(syncAnnualClicked)
        composeTestRule.onNodeWithTag("annual_sync_progress_label").assertTextContains("4 / 12 ay", substring = true)
        composeTestRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("cancel_annual_sync_button"))
        composeTestRule.onNodeWithTag("cancel_annual_sync_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(cancelAnnualClicked)
        composeTestRule.onNodeWithTag("annual_sync_progress_strip").assertDoesNotExist()

        composeTestRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("bg_auto_refresh_switch"))
        composeTestRule.onNodeWithTag("bg_auto_refresh_switch").performClick()
        composeTestRule.waitForIdle()
        assertFalse(prefs.backgroundAutoRefreshEnabled)

        // 6. Test Offline Cache Management Card + Clear confirmation dialog
        composeTestRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("cache_management_card"))
        composeTestRule.onNodeWithTag("cache_total_days_badge").assertTextEquals("365 gün hazır")
        composeTestRule.onNodeWithTag("cache_official_days_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cache_annual_days_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("clear_cache_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_clear_cache_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(clearCacheClicked)
        composeTestRule.onNodeWithTag("cache_total_days_badge").assertTextEquals("Yedek hesaplama")

        // 7. Test Temkin plus / minus / reset buttons
        composeTestRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("temkin_plus_button"))
        composeTestRule.onNodeWithTag("temkin_value_text").assertTextEquals("0")
        composeTestRule.onNodeWithTag("temkin_reset_button").assertDoesNotExist()

        composeTestRule.onNodeWithTag("temkin_plus_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, prefs.temkinOffsetMinutes)
        composeTestRule.onNodeWithTag("temkin_value_text").assertTextEquals("+1")
        composeTestRule.onNodeWithTag("temkin_reset_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("temkin_plus_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, prefs.temkinOffsetMinutes)

        composeTestRule.onNodeWithTag("temkin_minus_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, prefs.temkinOffsetMinutes)

        composeTestRule.onNodeWithTag("temkin_reset_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, prefs.temkinOffsetMinutes)
        composeTestRule.onNodeWithTag("temkin_value_text").assertTextEquals("0")

        // 8. Test Home Widget pin button
        composeTestRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("pin_home_widget_button"))
        composeTestRule.onNodeWithTag("pin_home_widget_button").performClick()
        assertTrue(pinWidgetClicked)
    }
}
