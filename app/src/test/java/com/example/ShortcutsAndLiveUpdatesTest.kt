package com.example

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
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
import androidx.core.app.NotificationCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AnimationLevel
import com.example.model.FastingCountdown
import com.example.model.LiveNotificationStyle
import com.example.model.NextPrayerCountdown
import com.example.model.PrayerType
import com.example.model.UserPreferences
import com.example.shortcuts.AppShortcutManager
import com.example.ui.VakitUiState
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.VakitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class ShortcutsAndLiveUpdatesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `formatShortCriticalChipText stays strictly within 7 chars for all prayers fasting and muted states`() {
        val baseCountdown = NextPrayerCountdown(
            currentPeriod = PrayerType.OGLE,
            nextPrayer = PrayerType.IKINDI,
            nextPrayerTime = "16:42",
            remainingHours = 0,
            remainingMinutes = 42,
            remainingSeconds = 15,
            periodProgress = 0.55f,
            targetEpochMillis = 1_800_000_000_000L
        )
        val chipMinutes = LiveCountdownNotificationHelper.formatShortCriticalChipText(
            countdown = baseCountdown,
            fastingCountdown = null,
            isFastingModeActive = false,
            isMutedNow = false
        )
        assertEquals("İkn 42d", chipMinutes)
        assertTrue(chipMinutes.length <= 7)

        val chipHours = LiveCountdownNotificationHelper.formatShortCriticalChipText(
            countdown = baseCountdown.copy(nextPrayer = PrayerType.AKSAM, remainingHours = 3, remainingMinutes = 12),
            fastingCountdown = null,
            isFastingModeActive = false,
            isMutedNow = false
        )
        assertEquals("Akş 3s", chipHours)
        assertTrue(chipHours.length <= 7)

        val chipUnderMin = LiveCountdownNotificationHelper.formatShortCriticalChipText(
            countdown = baseCountdown.copy(nextPrayer = PrayerType.IMSAK, remainingHours = 0, remainingMinutes = 0),
            fastingCountdown = null,
            isFastingModeActive = false,
            isMutedNow = false
        )
        assertEquals("İms <1d", chipUnderMin)
        assertTrue(chipUnderMin.length <= 7)

        val iftar = FastingCountdown(
            isIftarTarget = true,
            targetTitle = "İftar",
            targetDative = "İftara",
            targetTime = "19:35",
            fromLabel = "İmsak",
            toLabel = "İftar",
            remainingHours = 0,
            remainingMinutes = 18,
            remainingSeconds = 5,
            periodProgress = 0.88f,
            targetEpochMillis = 1_800_000_000_000L
        )
        val chipIftar = LiveCountdownNotificationHelper.formatShortCriticalChipText(
            countdown = baseCountdown,
            fastingCountdown = iftar,
            isFastingModeActive = true,
            isMutedNow = false
        )
        assertEquals("İft 18d", chipIftar)
        assertTrue(chipIftar.length <= 7)

        val chipMuted = LiveCountdownNotificationHelper.formatShortCriticalChipText(
            countdown = baseCountdown,
            fastingCountdown = iftar,
            isFastingModeActive = true,
            isMutedNow = true
        )
        assertEquals("Sessiz", chipMuted)
        assertTrue(chipMuted.length <= 7)
    }

    @Test
    fun `formatLiveSubtitle respects showNextTime showCity and isMutedToday flags cleanly`() {
        assertEquals(
            "",
            LiveCountdownNotificationHelper.formatLiveSubtitle(
                cityDisplayName = "İstanbul",
                isMutedToday = false,
                nextPrayerClockTime = "16:45",
                showNextTime = false,
                showCity = false
            )
        )
        assertEquals(
            "Saat 16:45",
            LiveCountdownNotificationHelper.formatLiveSubtitle(
                cityDisplayName = "İstanbul",
                isMutedToday = false,
                nextPrayerClockTime = "16:45",
                showNextTime = true,
                showCity = false
            )
        )
        assertEquals(
            "Saat 16:45 · İstanbul · Bugünlük sessizde",
            LiveCountdownNotificationHelper.formatLiveSubtitle(
                cityDisplayName = "İstanbul",
                isMutedToday = true,
                nextPrayerClockTime = "16:45",
                showNextTime = true,
                showCity = true
            )
        )
    }

    @Test
    fun `AppShortcutManager syncs dynamic unmute shortcut only while muted today and recognizes supported actions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(AppShortcutManager.isSupportedShortcutAction(AppShortcutManager.ACTION_SHORTCUT_TOGGLE_MUTE_TODAY))
        assertTrue(AppShortcutManager.isSupportedShortcutAction(AppShortcutManager.ACTION_SHORTCUT_UNMUTE_TODAY))
        assertTrue(AppShortcutManager.isSupportedShortcutAction(AppShortcutManager.ACTION_SHORTCUT_OPEN_QIBLA))
        assertFalse(AppShortcutManager.isSupportedShortcutAction("android.intent.action.MAIN"))
        assertFalse(AppShortcutManager.isSupportedShortcutAction(null))

        AppShortcutManager.syncDynamicShortcuts(context, isMutedToday = true)
        val mutedShortcuts = ShortcutManagerCompat.getDynamicShortcuts(context)
        assertTrue(mutedShortcuts.any { it.id == AppShortcutManager.SHORTCUT_ID_UNMUTE_TODAY })

        AppShortcutManager.syncDynamicShortcuts(context, isMutedToday = false)
        val activeShortcuts = ShortcutManagerCompat.getDynamicShortcuts(context)
        assertFalse(activeShortcuts.any { it.id == AppShortcutManager.SHORTCUT_ID_UNMUTE_TODAY })
    }

    @Test
    fun `LiveCountdownNotificationHelper posts all 3 customizable styles with correct channel actions and lockscreen privacy`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val nm = context.getSystemService(NotificationManager::class.java)!!
        val shadowNm = shadowOf(nm)

        // Grant POST_NOTIFICATIONS in Robolectric shadow
        val shadowApp = shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
        shadowApp.grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

        val istanbul = TurkeyCitiesData.defaultCity
        val now = Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul")).apply {
            set(2026, Calendar.MAY, 10, 14, 20, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val today = DiyanetPrayerCalculator.calculateDay(istanbul, 2026, 5, 10)
        val tomorrow = DiyanetPrayerCalculator.calculateDay(istanbul, 2026, 5, 11)

        // 1. PROGRESS style with Android 16 promoted channel + quick actions + lockscreen public
        val progressPrefs = UserPreferences(
            selectedCityId = istanbul.id,
            liveCountdownNotificationEnabled = true,
            liveNotificationStyle = LiveNotificationStyle.PROGRESS,
            liveNotificationPromotedEnabled = true,
            liveNotificationShowCity = true,
            liveNotificationShowNextTime = true,
            liveNotificationShowQuickActions = true,
            liveNotificationShowOnLockScreen = true
        )
        assertTrue(LiveCountdownNotificationHelper.syncNotification(context, progressPrefs, today, tomorrow, now))
        val postedProgress: Notification? = shadowNm.getNotification(LiveCountdownNotificationHelper.NOTIFICATION_ID_LIVE_COUNTDOWN)
        assertNotNull(postedProgress)
        assertEquals(LiveCountdownNotificationHelper.CHANNEL_LIVE_UPDATE_PROMOTED, postedProgress!!.channelId)
        assertEquals(NotificationCompat.VISIBILITY_PUBLIC, postedProgress.visibility)
        assertNotNull("Public version must be attached for lock screen visibility", postedProgress.publicVersion)
        assertNotNull(postedProgress.deleteIntent)
        assertEquals(2, postedProgress.actions?.size ?: 0)
        assertEquals("Bugünlük Sustur", postedProgress.actions[0].title.toString())
        assertEquals("Kapat", postedProgress.actions[1].title.toString())

        // 2. PROGRESS style with quick actions OFF, lockscreen hidden, and muted today
        val privateMutedPrefs = progressPrefs.copy(
            mutedUntilDateIso = today.dateIso,
            liveNotificationShowQuickActions = false,
            liveNotificationShowOnLockScreen = false,
            liveNotificationPromotedEnabled = false
        )
        assertTrue(LiveCountdownNotificationHelper.syncNotification(context, privateMutedPrefs, today, tomorrow, now))
        val postedPrivate = shadowNm.getNotification(LiveCountdownNotificationHelper.NOTIFICATION_ID_LIVE_COUNTDOWN)!!
        assertEquals(LiveCountdownNotificationHelper.CHANNEL_LIVE_COUNTDOWN, postedPrivate.channelId)
        assertEquals(NotificationCompat.VISIBILITY_SECRET, postedPrivate.visibility)
        assertNull(postedPrivate.publicVersion)
        assertEquals(0, postedPrivate.actions?.size ?: 0)

        // 3. COMPACT style with lockscreen ON and default pin-to-top ON uses promoted top channel
        val compactPrefs = progressPrefs.copy(
            mutedUntilDateIso = today.dateIso,
            liveNotificationStyle = LiveNotificationStyle.COMPACT,
            liveNotificationShowQuickActions = true,
            liveNotificationShowOnLockScreen = true,
            liveNotificationPinToTop = true
        )
        assertTrue(LiveCountdownNotificationHelper.syncNotification(context, compactPrefs, today, tomorrow, now))
        val postedCompact = shadowNm.getNotification(LiveCountdownNotificationHelper.NOTIFICATION_ID_LIVE_COUNTDOWN)!!
        assertEquals(LiveCountdownNotificationHelper.CHANNEL_LIVE_UPDATE_PROMOTED, postedCompact.channelId)
        assertEquals("0000", postedCompact.sortKey)
        assertEquals(NotificationCompat.VISIBILITY_PUBLIC, postedCompact.visibility)
        assertNotNull(postedCompact.publicVersion)
        assertEquals("Sesleri Aç", postedCompact.actions[0].title.toString())

        // 3b. COMPACT style with lockscreen ON and pin-to-top OFF falls back to silent IMPORTANCE_DEFAULT lockscreen channel
        assertTrue(
            LiveCountdownNotificationHelper.syncNotification(
                context,
                compactPrefs.copy(liveNotificationPinToTop = false),
                today,
                tomorrow,
                now
            )
        )
        val postedCompactStandard = shadowNm.getNotification(LiveCountdownNotificationHelper.NOTIFICATION_ID_LIVE_COUNTDOWN)!!
        assertEquals(LiveCountdownNotificationHelper.CHANNEL_LIVE_LOCKSCREEN, postedCompactStandard.channelId)
        assertNull(postedCompactStandard.sortKey)
        val lockscreenChannel = nm.getNotificationChannel(LiveCountdownNotificationHelper.CHANNEL_LIVE_LOCKSCREEN)
        assertNotNull(lockscreenChannel)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, lockscreenChannel!!.importance)
        assertNull("Lockscreen channel must remain silent", lockscreenChannel.sound)

        // 4. DAILY_SCHEDULE style with lockscreen ON and pin-to-top OFF uses lockscreen-visible channel with large schedule view
        val schedulePrefs = progressPrefs.copy(
            liveNotificationStyle = LiveNotificationStyle.DAILY_SCHEDULE,
            liveNotificationShowCity = false,
            liveNotificationShowOnLockScreen = true,
            liveNotificationPinToTop = false
        )
        assertTrue(LiveCountdownNotificationHelper.syncNotification(context, schedulePrefs, today, tomorrow, now))
        val postedSchedule = shadowNm.getNotification(LiveCountdownNotificationHelper.NOTIFICATION_ID_LIVE_COUNTDOWN)!!
        assertEquals(LiveCountdownNotificationHelper.CHANNEL_LIVE_LOCKSCREEN, postedSchedule.channelId)
        assertEquals(NotificationCompat.VISIBILITY_PUBLIC, postedSchedule.visibility)
        assertNotNull(postedSchedule.publicVersion)
        assertNotNull(postedSchedule.bigContentView)

        // 5. Disabling live countdown cancels notification cleanly
        assertFalse(
            LiveCountdownNotificationHelper.syncNotification(
                context,
                schedulePrefs.copy(liveCountdownNotificationEnabled = false),
                today,
                tomorrow,
                now
            )
        )
        assertNull(shadowNm.getNotification(LiveCountdownNotificationHelper.NOTIFICATION_ID_LIVE_COUNTDOWN))
    }

    @Test
    fun `Settings Live Notification customization page switches styles toggles options and pins shortcut`() {
        var prefs by mutableStateOf(
            UserPreferences(
                liveCountdownNotificationEnabled = true,
                liveNotificationStyle = LiveNotificationStyle.PROGRESS,
                liveNotificationPromotedEnabled = true,
                liveNotificationShowNextTime = true,
                liveNotificationShowCity = false,
                liveNotificationShowQuickActions = true,
                liveNotificationShowOnLockScreen = true
            )
        )
        var pinShortcutClicked = false

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                SettingsScreen(
                    state = VakitUiState(
                        preferences = prefs,
                        hasNotificationPermission = true,
                        canScheduleExactAlarms = true,
                        canUseFullScreenIntent = true,
                        isIgnoringBatteryOptimizations = true,
                        canPostPromotedLiveUpdates = true
                    ),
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
                    onToggleLiveCountdownNotification = {
                        prefs = prefs.copy(liveCountdownNotificationEnabled = it)
                    },
                    onSelectLiveNotificationStyle = {
                        prefs = prefs.copy(liveNotificationStyle = it)
                    },
                    onToggleLiveNotificationPromoted = {
                        prefs = prefs.copy(liveNotificationPromotedEnabled = it)
                    },
                    onToggleLiveNotificationShowCity = {
                        prefs = prefs.copy(liveNotificationShowCity = it)
                    },
                    onToggleLiveNotificationShowNextTime = {
                        prefs = prefs.copy(liveNotificationShowNextTime = it)
                    },
                    onToggleLiveNotificationShowQuickActions = {
                        prefs = prefs.copy(liveNotificationShowQuickActions = it)
                    },
                    onToggleLiveNotificationShowOnLockScreen = {
                        prefs = prefs.copy(liveNotificationShowOnLockScreen = it)
                    },
                    onPinMuteShortcut = { pinShortcutClicked = true },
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

        // Navigate into Bildirim Paneli sub-page
        composeTestRule.onNodeWithTag("settings_tab_live_notification").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_subpage_title")
            .assertIsDisplayed()
            .assertTextEquals("Bildirim Paneli")
        composeTestRule.onNodeWithTag("live_notif_preview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("live_preview_status_chip").assertIsDisplayed()

        // Switch through styles
        composeTestRule.onNodeWithTag("live_style_compact").performClick()
        composeTestRule.waitForIdle()
        assertEquals(LiveNotificationStyle.COMPACT, prefs.liveNotificationStyle)
        composeTestRule.onNodeWithTag("live_preview_status_chip").assertDoesNotExist()

        composeTestRule.onNodeWithTag("live_style_daily_schedule").performClick()
        composeTestRule.waitForIdle()
        assertEquals(LiveNotificationStyle.DAILY_SCHEDULE, prefs.liveNotificationStyle)

        composeTestRule.onNodeWithTag("live_style_progress").performClick()
        composeTestRule.waitForIdle()
        assertEquals(LiveNotificationStyle.PROGRESS, prefs.liveNotificationStyle)
        composeTestRule.onNodeWithTag("live_preview_status_chip").assertIsDisplayed()

        // Toggle content & privacy options while live preview stays docked and visible
        composeTestRule.onNodeWithTag("settings_live_notification_page")
            .performScrollToNode(hasTestTag("live_show_city_switch"))
        composeTestRule.onNodeWithTag("live_notif_preview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("live_show_city_switch").performClick()
        composeTestRule.waitForIdle()
        assertTrue(prefs.liveNotificationShowCity)

        composeTestRule.onNodeWithTag("settings_live_notification_page")
            .performScrollToNode(hasTestTag("live_show_next_time_switch"))
        composeTestRule.onNodeWithTag("live_show_next_time_switch").performClick()
        composeTestRule.waitForIdle()
        assertFalse(prefs.liveNotificationShowNextTime)

        composeTestRule.onNodeWithTag("settings_live_notification_page")
            .performScrollToNode(hasTestTag("live_show_quick_actions_switch"))
        composeTestRule.onNodeWithTag("live_show_quick_actions_switch").performClick()
        composeTestRule.waitForIdle()
        assertFalse(prefs.liveNotificationShowQuickActions)

        composeTestRule.onNodeWithTag("settings_live_notification_page")
            .performScrollToNode(hasTestTag("live_show_lockscreen_switch"))
        composeTestRule.onNodeWithTag("live_show_lockscreen_switch").performClick()
        composeTestRule.waitForIdle()
        assertFalse(prefs.liveNotificationShowOnLockScreen)
        composeTestRule.onNodeWithTag("live_notif_preview_card").assertIsDisplayed()

        // Toggle Android 16 promoted switch — preview MUST still remain pinned & visible!
        composeTestRule.onNodeWithTag("settings_live_notification_page")
            .performScrollToNode(hasTestTag("live_promoted_switch"))
        composeTestRule.onNodeWithTag("live_notif_preview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("live_promoted_switch").performClick()
        composeTestRule.waitForIdle()
        assertFalse(prefs.liveNotificationPromotedEnabled)
        composeTestRule.onNodeWithTag("pin_mute_shortcut_button").assertDoesNotExist()
        assertFalse(pinShortcutClicked)
    }
}
