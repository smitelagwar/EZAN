package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AlertMode
import com.example.model.AnimationLevel
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.UserPreferences
import com.example.sensor.CompassReading
import com.example.ui.VakitUiState
import com.example.ui.components.MuteDurationSheet
import com.example.ui.components.PrayerAlertSheet
import com.example.ui.screens.ImsakiyeScreen
import com.example.ui.screens.QiblaScreen
import com.example.ui.screens.VakitlerScreen
import com.example.ui.theme.VakitTheme
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeGesturesSmartMuteAndElderlyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun timedMuteAndSkipToday_suppressesExactlyTargetedPrayersAndResetsTomorrow() {
        val todayIso = "2026-05-12"
        val tomorrowIso = "2026-05-13"
        val nowMs = 1_778_580_000_000L // fixed reference timestamp
        val inOneHour = nowMs + 60 * 60_000L
        val inThreeHours = nowMs + 3 * 60 * 60_000L

        // 2-hour timed mute suppresses prayers within 2h, lets 3h prayer ring
        val twoHourPrefs = UserPreferences(
            mutedUntilEpochMillis = nowMs + 2 * 60 * 60_000L
        )
        assertTrue(twoHourPrefs.isTimedMuteActive(nowMs))
        assertTrue(twoHourPrefs.isGloballyMuted(todayIso, nowMs))
        assertTrue(twoHourPrefs.isPrayerSuppressedAt(PrayerType.OGLE, todayIso, inOneHour, todayIso))
        assertFalse(twoHourPrefs.isPrayerSuppressedAt(PrayerType.IKINDI, todayIso, inThreeHours, todayIso))
        assertEquals("2 sa sessiz", twoHourPrefs.activeMuteShortBadge(todayIso, nowMs))

        // Per-prayer skip-today suppresses only that prayer today and auto-resets tomorrow
        val skipOglePrefs = UserPreferences(
            skippedPrayersDateIso = todayIso,
            skippedPrayersToday = setOf(PrayerType.OGLE)
        )
        assertTrue(skipOglePrefs.isPrayerSkippedToday(PrayerType.OGLE, todayIso))
        assertFalse(skipOglePrefs.isPrayerSkippedToday(PrayerType.IKINDI, todayIso))
        assertTrue(skipOglePrefs.isPrayerSuppressedAt(PrayerType.OGLE, todayIso, inOneHour, todayIso))
        assertFalse(skipOglePrefs.isPrayerSuppressedAt(PrayerType.IKINDI, todayIso, inOneHour, todayIso))
        // Tomorrow auto-reset!
        assertFalse(skipOglePrefs.isPrayerSkippedToday(PrayerType.OGLE, tomorrowIso))
        assertFalse(skipOglePrefs.isPrayerSuppressedAt(PrayerType.OGLE, tomorrowIso, inOneHour, tomorrowIso))
        assertEquals("Öğle atlandı", skipOglePrefs.activeMuteShortBadge(todayIso, nowMs))
        assertNull(skipOglePrefs.activeMuteShortBadge(tomorrowIso, nowMs))
    }

    @Test
    fun vakitlerScreen_daySwitcherAndLongPressConsolidationWorkCleanly() {
        val city = TurkeyCitiesData.defaultCity
        val yesterday = DiyanetPrayerCalculator.calculateDay(city, 2026, 5, 11)
        val today = DiyanetPrayerCalculator.calculateDay(city, 2026, 5, 12)
        val tomorrow = DiyanetPrayerCalculator.calculateDay(city, 2026, 5, 13)

        var selectedOffset by mutableIntStateOf(0)
        var longPressedPrayer: PrayerType? = null
        var muteMenuOpened = false
        var showDaySwitcher by mutableStateOf(false)

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                VakitlerScreen(
                    state = VakitUiState(
                        isPreferencesLoaded = true,
                        selectedCity = city,
                        yesterdayTimes = yesterday,
                        todayTimes = today,
                        tomorrowTimes = tomorrow,
                        selectedHomeDayOffset = selectedOffset,
                        todayIso = today.dateIso,
                        preferences = UserPreferences(
                            animationLevel = AnimationLevel.OFF,
                            showHomeDaySwitcher = showDaySwitcher
                        )
                    ),
                    onOpenCityPicker = {},
                    onSyncNow = {},
                    onToggleMuteToday = {},
                    onOpenMuteMenu = { muteMenuOpened = true },
                    onSelectHomeDayOffset = { selectedOffset = it },
                    onToggleFastingQuickView = {},
                    onCycleAlertMode = {},
                    onConfigurePrayer = { longPressedPrayer = it }
                )
            }
        }

        // Single tap on a prayer row should NOT unexpectedly pop up the full alert sheet
        composeTestRule.onNodeWithTag("prayer_row_ogle").performClick()
        assertNull(longPressedPrayer)

        // Long press on a prayer row opens the unified sheet
        composeTestRule.onNodeWithTag("prayer_row_ogle").performTouchInput { longClick() }
        assertEquals(PrayerType.OGLE, longPressedPrayer)

        // No mute button exists on the home screen (silencing lives only in Susturma Seçenekleri + live notification)
        composeTestRule.onNodeWithTag("hero_mute_today_button").assertDoesNotExist()
        assertFalse(muteMenuOpened)

        // By default, Dün / Bugün / Yarın switcher and pager are hidden (Today only)
        composeTestRule.onNodeWithTag("day_switch_yesterday").assertDoesNotExist()
        composeTestRule.onNodeWithTag("day_switch_tomorrow").assertDoesNotExist()
        composeTestRule.onNodeWithTag("home_day_pager").assertDoesNotExist()

        // Enabling showHomeDaySwitcher from Settings reveals Dün / Bugün / Yarın pills
        showDaySwitcher = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("day_switch_yesterday").performClick()
        composeTestRule.waitForIdle()
        assertEquals(-1, selectedOffset)
        composeTestRule.onNodeWithTag("hero_offset_day_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_return_today_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("day_switch_tomorrow").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, selectedOffset)

        composeTestRule.onNodeWithTag("home_return_today_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, selectedOffset)
    }

    @Test
    fun unifiedPrayerAlertSheet_showsBothSkipTodayAndSoundControlsTogether() {
        var skipped by mutableStateOf(false)
        var savedConfig: PrayerAlertConfig? = null

        composeTestRule.setContent {
            VakitTheme(darkTheme = true, animationLevel = AnimationLevel.OFF) {
                PrayerAlertSheet(
                    initialConfig = PrayerAlertConfig(PrayerType.IKINDI, alertMode = AlertMode.SOUND),
                    prayerTimeDisplay = "16:48",
                    playingSoundId = null,
                    onToggleBuiltInPreview = {},
                    onSave = { savedConfig = it },
                    onDismiss = {},
                    isSkippedToday = skipped,
                    onToggleSkipToday = { skipped = !skipped }
                )
            }
        }

        composeTestRule.onNodeWithTag("prayer_alert_popup").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_category_on_time").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_category_pre_reminder").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sheet_quick_sound").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sheet_quick_vibrate").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sheet_quick_silent").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_on_time_sound_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_category_today").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sheet_skip_today_row").assertDoesNotExist()
    }

    @Test
    fun muteDurationSheet_exposesAllSmartMuteChoicesAndUnmuteAction() {
        var actionTaken = ""

        composeTestRule.setContent {
            VakitTheme(darkTheme = true, animationLevel = AnimationLevel.OFF) {
                MuteDurationSheet(
                    nextPrayer = PrayerType.IKINDI,
                    nextPrayerTime = "16:48",
                    activeMuteBadge = "2 sa sessiz",
                    hasAnyTemporaryMute = true,
                    isMutedToday = false,
                    isTimedMuteActive = true,
                    isNextPrayerSkipped = false,
                    onMuteNextPrayer = { actionTaken = "next" },
                    onMuteTwoHours = { actionTaken = "2h" },
                    onMuteToday = { actionTaken = "today" },
                    onUnmuteAll = { actionTaken = "unmute" },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("mute_option_next_prayer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mute_option_2_hours").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mute_option_today").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mute_option_unmute_all").assertIsDisplayed()

        composeTestRule.onNodeWithTag("mute_option_2_hours").performClick()
        assertEquals("2h", actionTaken)
    }

    @Test
    fun imsakiye_rendersDedicatedEasyReadingDailyCardsWhenElderlyModeEnabled() {
        val city = TurkeyCitiesData.defaultCity
        val monthDays = DiyanetPrayerCalculator.calculateMonth(city, 2026, 5)

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = false,
                elderlyReadingMode = true,
                animationLevel = AnimationLevel.OFF
            ) {
                ImsakiyeScreen(
                    state = VakitUiState(
                        selectedCity = city,
                        imsakiyeYear = 2026,
                        imsakiyeMonth = 5,
                        monthlyTimes = monthDays,
                        todayIso = monthDays.first().dateIso,
                        preferences = UserPreferences(elderlyReadingMode = true)
                    ),
                    onShiftMonth = {},
                    onSyncMonth = {}
                )
            }
        }

        // Dini Günler is now the default left tab; switching to Aylık Vakitler renders spacious elderly daily cards
        composeTestRule.onNodeWithTag("imsakiye_tab_holidays").assertIsDisplayed()
        composeTestRule.onNodeWithTag("imsakiye_tab_monthly").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("imsakiye_elderly_cards_list").assertIsDisplayed()
        composeTestRule.onNodeWithText("BUGÜN").assertIsDisplayed()
    }

    @Test
    fun qibla_rendersHighContrastElderlyStatusAndTappableCityButton() {
        val city = TurkeyCitiesData.defaultCity
        var cityPickerClicked = false

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = false,
                elderlyReadingMode = true,
                animationLevel = AnimationLevel.OFF
            ) {
                QiblaScreen(
                    city = city,
                    compassFlow = flowOf(CompassReading(azimuthDegrees = 152f, isSensorAvailable = true)),
                    onOpenCityPicker = { cityPickerClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("qibla_status_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("qibla_city_button").performClick()
        assertTrue(cityPickerClicked)
    }
}
