package com.example

import android.hardware.SensorManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.UserPreferences
import com.example.sensor.CompassReading
import com.example.sensor.QiblaHapticEngine
import com.example.sensor.QiblaProximityZone
import com.example.ui.VakitUiState
import com.example.ui.screens.QiblaScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.VakitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TravelModeAndAdvancedQiblaTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun solarPosition_istanbulMiddayIsNearSouthAndAboveHorizon() {
        val istanbul = TurkeyCitiesData.defaultCity
        // March 21, 13:15 Turkey time (UTC+3) is near solar noon in Istanbul (~29°E)
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul")).apply {
            set(2026, Calendar.MARCH, 21, 13, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val pos = DiyanetPrayerCalculator.calculateSolarPosition(
            latitude = istanbul.latitude,
            longitude = istanbul.longitude,
            timeMillis = cal.timeInMillis
        )
        assertTrue("Expected positive altitude at midday, got ${pos.altitudeDeg}", pos.altitudeDeg > 40.0)
        assertTrue("Expected near-south azimuth (~180°), got ${pos.azimuthDeg}", abs(pos.azimuthDeg - 180.0) < 12.0)

        val guide = DiyanetPrayerCalculator.computeSolarQiblaGuide(
            latitude = istanbul.latitude,
            longitude = istanbul.longitude,
            now = cal
        )
        assertTrue(guide.isSunVisible)
        val expectedShadow = (guide.sunAzimuthDeg + 180.0) % 360.0
        assertEquals(expectedShadow, guide.shadowAzimuthDeg, 0.01)
        assertTrue(guide.qiblaRelativeToSunDeg in -180.0..180.0)
        assertFalse(guide.guidanceTitle.contains("ufkun altında"))
    }

    @Test
    fun solarQiblaGuide_midnightReportsSunBelowHorizon() {
        val istanbul = TurkeyCitiesData.defaultCity
        val midnight = Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul")).apply {
            set(2026, Calendar.MARCH, 21, 0, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val guide = DiyanetPrayerCalculator.computeSolarQiblaGuide(
            latitude = istanbul.latitude,
            longitude = istanbul.longitude,
            now = midnight
        )
        assertFalse(guide.isSunVisible)
        assertTrue(guide.sunAltitudeDeg < -10.0)
        assertTrue(guide.guidanceTitle.contains("ufkun altında"))
    }

    @Test
    fun geodesicPathToKaaba_startsAtCityAndEndsAtKaaba() {
        val istanbul = TurkeyCitiesData.defaultCity
        val path = DiyanetPrayerCalculator.computeGeodesicPathToKaaba(
            latitude = istanbul.latitude,
            longitude = istanbul.longitude,
            segments = 24
        )
        assertEquals(25, path.size)
        assertEquals(istanbul.latitude, path.first().first, 0.001)
        assertEquals(istanbul.longitude, path.first().second, 0.001)
        assertEquals(DiyanetPrayerCalculator.KAABA_LAT, path.last().first, 0.001)
        assertEquals(DiyanetPrayerCalculator.KAABA_LON, path.last().second, 0.001)
        // Midpoint latitude must lie strictly between Istanbul (~41°) and Mecca (~21.4°)
        val mid = path[12]
        assertTrue("Expected midpoint latitude between 21.4 and 41.0, got ${mid.first}", mid.first in 25.0..38.0)
    }

    @Test
    fun proximityHapticZones_classifyAccurately() {
        assertEquals(QiblaProximityZone.ALIGNED, QiblaHapticEngine.classifyZone(3.0f, true))
        assertEquals(QiblaProximityZone.VERY_CLOSE, QiblaHapticEngine.classifyZone(7.5f, true))
        assertEquals(QiblaProximityZone.APPROACHING, QiblaHapticEngine.classifyZone(15.0f, true))
        assertEquals(QiblaProximityZone.FAR, QiblaHapticEngine.classifyZone(42.0f, true))
        assertEquals(QiblaProximityZone.FAR, QiblaHapticEngine.classifyZone(1.0f, false))
    }

    @Test
    fun qiblaScreen_showsCompassOnlyWithSensorPrecisionCalibrationAndSubtleDisclaimer() {
        val istanbul = TurkeyCitiesData.defaultCity
        val compassFlow = MutableStateFlow(
            CompassReading(
                azimuthDegrees = 140f,
                isSensorAvailable = true,
                accuracy = SensorManager.SENSOR_STATUS_ACCURACY_LOW
            )
        )
        var refreshClicks = 0

        composeRule.setContent {
            VakitTheme(darkTheme = false) {
                QiblaScreen(
                    city = istanbul,
                    compassFlow = compassFlow,
                    isDetectingLocation = false,
                    onOpenCityPicker = {},
                    onQuickRefreshLocation = { refreshClicks++ }
                )
            }
        }

        // 1. Quick GPS Refresh button works
        composeRule.onNodeWithTag("qibla_refresh_location_button").assertIsDisplayed().performClick()
        assertEquals(1, refreshClicks)

        // 2. Map & Sun tabs and Bearing/Distance metrics are completely removed
        composeRule.onNodeWithTag("qibla_mode_map").assertDoesNotExist()
        composeRule.onNodeWithTag("qibla_mode_sun").assertDoesNotExist()
        composeRule.onNodeWithText("Kıble Açısı").assertDoesNotExist()
        composeRule.onNodeWithText("Kabe Mesafesi").assertDoesNotExist()

        // 3. Refined Sensor Precision card with signal bars opens Figure-8 Calibration Sheet
        composeRule.onNodeWithTag("qibla_calibrate_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("qibla_sensor_signal_bars", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("qibla_calibrate_button").performClick()
        composeRule.onNodeWithTag("qibla_calibration_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("qibla_calibration_done_button").performClick()
        composeRule.waitForIdle()

        // 4. Unobtrusive phone-compass accuracy footnote is displayed
        composeRule.onNodeWithTag("qibla_compass_disclaimer").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun settingsLocationPage_exposesTravelModeAndQuickGpsRefresh() {
        var quickRefreshes = 0
        var travelEnabled: Boolean? = null

        composeRule.setContent {
            VakitTheme(darkTheme = false) {
                SettingsScreen(
                    state = VakitUiState(
                        isPreferencesLoaded = true,
                        preferences = UserPreferences(
                            hasCompletedSetup = true,
                            travelAutoLocationEnabled = false
                        )
                    ),
                    onOpenCityPicker = {},
                    onQuickRefreshLocation = { quickRefreshes++ },
                    onToggleTravelAutoLocation = { travelEnabled = it },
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

        // Open Konum & Görünüm sub-page
        composeRule.onNodeWithTag("settings_tab_location_display").performClick()
        composeRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("quick_refresh_location_button"))
        composeRule.onNodeWithTag("quick_refresh_location_button").assertIsDisplayed().performClick()
        assertEquals(1, quickRefreshes)

        composeRule.onNodeWithTag("settings_location_appearance_page")
            .performScrollToNode(hasTestTag("travel_auto_location_switch"))
        composeRule.onNodeWithTag("travel_auto_location_switch").assertIsDisplayed().performClick()
        assertEquals(true, travelEnabled)
    }
}
