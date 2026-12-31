package com.example

import android.app.AlarmManager
import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.PrayerAlarmReceiver
import com.example.alarm.PrayerAlarmScheduler
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AlertMode
import com.example.model.AnimationLevel
import com.example.model.DailyPrayerTimes
import com.example.model.NextPrayerCountdown
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.screens.VakitlerScreen
import com.example.ui.theme.VakitTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ActivePrayerRowAndAlertReliabilityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    private val sampleToday = DailyPrayerTimes(
        dateIso = "2026-12-31",
        cityId = "34-istanbul",
        gregorianDisplay = "31 Aralık 2026 Perşembe",
        hijriDisplay = "11 Recep 1448",
        imsak = "06:48",
        gunes = "08:18",
        ogle = "13:12",
        ikindi = "15:39",
        aksam = "17:58",
        yatsi = "19:22"
    )

    private val sampleTomorrow = sampleToday.copy(
        dateIso = "2027-01-01",
        gregorianDisplay = "1 Ocak 2027 Cuma",
        imsak = "06:49"
    )

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        PrayerAlarmScheduler.invalidateScheduleCache()
        PrayerAlarmReceiver.clearDispatchHistoryForTest()
    }

    @After
    fun tearDown() {
        PrayerAlarmScheduler.invalidateScheduleCache()
        PrayerAlarmReceiver.clearDispatchHistoryForTest()
    }

    private fun turkeyCal(hour: Int, minute: Int, second: Int): Calendar =
        Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul")).apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 31)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, 0)
        }

    @Test
    fun `computeCountdown highlights recently called prayer for exactly 5 minutes`() {
        // 1 second before Yatsı (19:21:59) -> not yet called
        val before = DiyanetPrayerCalculator.computeCountdown(sampleToday, sampleTomorrow, turkeyCal(19, 21, 59))
        assertNull(before.recentlyCalledPrayer)

        // Exact entry (19:22:00) -> Yatsı active (0s elapsed)
        val atZero = DiyanetPrayerCalculator.computeCountdown(sampleToday, sampleTomorrow, turkeyCal(19, 22, 0))
        assertEquals(PrayerType.YATSI, atZero.recentlyCalledPrayer)
        assertEquals(0, atZero.recentlyCalledElapsedSeconds)

        // Mid-window (19:24:30) -> Yatsı active (150s elapsed)
        val midWindow = DiyanetPrayerCalculator.computeCountdown(sampleToday, sampleTomorrow, turkeyCal(19, 24, 30))
        assertEquals(PrayerType.YATSI, midWindow.recentlyCalledPrayer)
        assertEquals(150, midWindow.recentlyCalledElapsedSeconds)

        // Last second of 5-minute window (19:26:59) -> Yatsı still active (299s elapsed)
        val lastSec = DiyanetPrayerCalculator.computeCountdown(sampleToday, sampleTomorrow, turkeyCal(19, 26, 59))
        assertEquals(PrayerType.YATSI, lastSec.recentlyCalledPrayer)
        assertEquals(299, lastSec.recentlyCalledElapsedSeconds)

        // Exactly 5 minutes later (19:27:00) -> cleared back to null
        val afterFiveMin = DiyanetPrayerCalculator.computeCountdown(sampleToday, sampleTomorrow, turkeyCal(19, 27, 0))
        assertNull(afterFiveMin.recentlyCalledPrayer)
    }

    @Test
    fun `PrayerAlarmScheduler does not skip an imminent prayer 3 seconds away and cleanly chains justFiredKey`() {
        val alarmManager = app.getSystemService(AlarmManager::class.java)!!
        val shadowAlarm = Shadows.shadowOf(alarmManager)

        val prefs = UserPreferences(
            hasCompletedSetup = true,
            useAlarmClockForPrayers = false,
            alertConfigs = PrayerType.entries.associateWith { type ->
                PrayerAlertConfig(
                    prayerType = type,
                    alertMode = if (type == PrayerType.YATSI) AlertMode.SOUND else AlertMode.SILENT
                )
            }
        )

        // 3 seconds before Yatsı (19:21:57) -> MUST schedule TODAY's Yatsı (19:22:00), NOT tomorrow!
        val threeSecondsBefore = turkeyCal(19, 21, 57)
        val expectedTodayYatsiMs = turkeyCal(19, 22, 0).timeInMillis

        PrayerAlarmScheduler.scheduleUpcomingAlarms(
            context = app,
            prefs = prefs,
            today = sampleToday,
            tomorrow = sampleTomorrow,
            forceReschedule = true,
            nowCalOverride = threeSecondsBefore
        )

        val scheduledForToday = shadowAlarm.scheduledAlarms.firstOrNull()
        assertNotNull("Imminent Yatsı alarm 3 seconds away must be scheduled", scheduledForToday)
        assertEquals(
            "Imminent prayer 3s away must NOT be skipped to tomorrow",
            expectedTodayYatsiMs,
            scheduledForToday!!.triggerAtTime
        )

        // Now simulate chaining right after Yatsı fired (19:22:00 with justFiredKey = "main:yatsi")
        // -> MUST schedule tomorrow's Yatsı (19:22:00 + 24h)
        val atFireTime = turkeyCal(19, 22, 0)
        val expectedTomorrowYatsiMs = (turkeyCal(19, 22, 0).apply {
            add(Calendar.DAY_OF_YEAR, 1)
        }).timeInMillis

        PrayerAlarmScheduler.scheduleUpcomingAlarms(
            context = app,
            prefs = prefs,
            today = sampleToday,
            tomorrow = sampleTomorrow,
            forceReschedule = true,
            nowCalOverride = atFireTime,
            justFiredKey = PrayerAlarmScheduler.buildFiredKey(PrayerType.YATSI, false, false, false)
        )

        val scheduledForTomorrow = shadowAlarm.scheduledAlarms.lastOrNull()
        assertNotNull(scheduledForTomorrow)
        assertEquals(expectedTomorrowYatsiMs, scheduledForTomorrow!!.triggerAtTime)
    }

    @Test
    fun `PrayerAlarmReceiver deduplicates repeated dispatches while allowing distinct prayers`() {
        val nowMs = turkeyCal(19, 22, 1).timeInMillis
        val yatsiKey = PrayerAlarmScheduler.buildFiredKey(PrayerType.YATSI, false, false, false)
        val aksamKey = PrayerAlarmScheduler.buildFiredKey(PrayerType.AKSAM, false, false, false)

        assertTrue("First dispatch must claim cleanly", PrayerAlarmReceiver.tryClaimDispatch("2026-12-31", yatsiKey, nowMs))
        assertFalse("Duplicate dispatch within window must be blocked", PrayerAlarmReceiver.tryClaimDispatch("2026-12-31", yatsiKey, nowMs + 3_000L))
        assertTrue("Different prayer on same day must still dispatch", PrayerAlarmReceiver.tryClaimDispatch("2026-12-31", aksamKey, nowMs + 3_000L))
    }

    @Test
    fun `VakitlerScreen shows Vakit Girdi highlight badge on Yatsi row during 5-minute window`() {
        val stateWithYatsiJustCalled = VakitUiState(
            isPreferencesLoaded = true,
            selectedCity = TurkeyCitiesData.findById("34-istanbul"),
            todayTimes = sampleToday,
            tomorrowTimes = sampleTomorrow,
            yesterdayTimes = sampleToday,
            todayIso = sampleToday.dateIso,
            selectedHomeDayOffset = 0,
            countdown = NextPrayerCountdown(
                currentPeriod = PrayerType.YATSI,
                nextPrayer = PrayerType.IMSAK,
                nextPrayerTime = sampleTomorrow.imsak,
                remainingHours = 11,
                remainingMinutes = 25,
                remainingSeconds = 0,
                periodProgress = 0.01f,
                recentlyCalledPrayer = PrayerType.YATSI,
                recentlyCalledElapsedSeconds = 45
            ),
            preferences = UserPreferences(
                hasCompletedSetup = true,
                animationLevel = AnimationLevel.OFF
            )
        )

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                VakitlerScreen(
                    state = stateWithYatsiJustCalled,
                    onOpenCityPicker = {},
                    onSyncNow = {},
                    onToggleMuteToday = {},
                    onToggleFastingQuickView = {},
                    onCycleAlertMode = {},
                    onConfigurePrayer = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("prayer_row_yatsi").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("prayer_row_just_called_badge_yatsi", useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("prayer_row_just_called_badge_aksam", useUnmergedTree = true)
            .assertDoesNotExist()
    }
}
