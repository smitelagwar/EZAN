package com.example

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AnimationLevel
import com.example.model.NextPrayerCountdown
import com.example.model.PrayerType
import com.example.model.UserPreferences
import com.example.ui.LiveTickerState
import com.example.ui.VakitUiState
import com.example.ui.VakitViewModel
import com.example.ui.screens.VakitlerScreen
import com.example.ui.theme.VakitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PerformanceOptimizationsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun observeCompass_returnsStableCachedFlowInstance() {
        val app = ApplicationProvider.getApplicationContext<VakitApplication>()
        val viewModel = VakitViewModel(app)
        val firstFlow = viewModel.observeCompass()
        val secondFlow = viewModel.observeCompass()
        assertSame(
            "observeCompass() must return a stable Flow instance so QiblaScreen never re-subscribes hardware sensors on recomposition",
            firstFlow,
            secondFlow
        )
    }

    @Test
    fun vakitlerScreen_updatesLiveCountdownFromIsolatedTickerFlowWithoutRootStateChange() {
        val city = TurkeyCitiesData.defaultCity
        val today = DiyanetPrayerCalculator.calculateDay(city, 2026, 5, 12)
        val tomorrow = DiyanetPrayerCalculator.calculateDay(city, 2026, 5, 13)
        val initialCountdown = NextPrayerCountdown(
            currentPeriod = PrayerType.OGLE,
            nextPrayer = PrayerType.IKINDI,
            nextPrayerTime = "16:45",
            remainingHours = 1,
            remainingMinutes = 12,
            remainingSeconds = 59,
            periodProgress = 0.50f
        )
        val tickerFlow = MutableStateFlow(
            LiveTickerState(countdown = initialCountdown, fastingCountdown = null)
        )
        val staticState = VakitUiState(
            isPreferencesLoaded = true,
            selectedCity = city,
            todayTimes = today,
            tomorrowTimes = tomorrow,
            countdown = initialCountdown,
            todayIso = today.dateIso,
            preferences = UserPreferences(animationLevel = AnimationLevel.OFF)
        )

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                VakitlerScreen(
                    state = staticState,
                    liveTickerFlow = tickerFlow,
                    onOpenCityPicker = {},
                    onSyncNow = {},
                    onToggleMuteToday = {},
                    onToggleFastingQuickView = {},
                    onCycleAlertMode = {},
                    onConfigurePrayer = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("live_countdown_text")
            .assertTextEquals("01:12:59")

        // Advance only the isolated liveTickerFlow (without changing staticState)
        tickerFlow.value = LiveTickerState(
            countdown = initialCountdown.copy(remainingSeconds = 58),
            fastingCountdown = null
        )
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("live_countdown_text")
            .assertTextEquals("01:12:58")
    }

    @Test
    fun elderlyVakitlerView_updatesLiveCountdownFromIsolatedTickerFlow() {
        val city = TurkeyCitiesData.defaultCity
        val today = DiyanetPrayerCalculator.calculateDay(city, 2026, 5, 12)
        val tomorrow = DiyanetPrayerCalculator.calculateDay(city, 2026, 5, 13)
        val initialCountdown = NextPrayerCountdown(
            currentPeriod = PrayerType.OGLE,
            nextPrayer = PrayerType.IKINDI,
            nextPrayerTime = "16:45",
            remainingHours = 0,
            remainingMinutes = 45,
            remainingSeconds = 10,
            periodProgress = 0.65f
        )
        val tickerFlow = MutableStateFlow(
            LiveTickerState(countdown = initialCountdown, fastingCountdown = null)
        )
        val staticState = VakitUiState(
            isPreferencesLoaded = true,
            selectedCity = city,
            todayTimes = today,
            tomorrowTimes = tomorrow,
            countdown = initialCountdown,
            todayIso = today.dateIso,
            preferences = UserPreferences(
                elderlyReadingMode = true,
                animationLevel = AnimationLevel.OFF
            )
        )

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = true,
                animationLevel = AnimationLevel.OFF
            ) {
                VakitlerScreen(
                    state = staticState,
                    liveTickerFlow = tickerFlow,
                    onOpenCityPicker = {},
                    onSyncNow = {},
                    onToggleMuteToday = {},
                    onToggleFastingQuickView = {},
                    onCycleAlertMode = {},
                    onConfigurePrayer = {}
                )
            }
        }

        composeTestRule.onNodeWithText("00:45:10").assertExists()

        tickerFlow.value = LiveTickerState(
            countdown = initialCountdown.copy(remainingSeconds = 9),
            fastingCountdown = null
        )
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("00:45:09").assertExists()
    }
}
