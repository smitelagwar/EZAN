package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.media.AudioManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlertPresentationPolicy
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.alarm.PrayerNotificationHelper
import com.example.audio.EzanAudioFocusPlayer
import com.example.audio.EzanPlaybackStartResult
import com.example.audio.EzanStopReason
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AlertMode
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.UserPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlarmDurationAndMinimalNotificationsTest {

    private lateinit var context: Application

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(context).grantPermissions(
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.USE_FULL_SCREEN_INTENT
        )
        AlertPresentationPolicy.canUseFullScreenIntentOverride = true
        AlertPresentationPolicy.isAppInForeground = false
        val am = context.getSystemService(AudioManager::class.java)!!
        am.mode = AudioManager.MODE_NORMAL
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)

        val shortChimeUri = Uri.parse("android.resource://${context.packageName}/${R.raw.zil_huzur}")
        ShadowMediaPlayer.addMediaInfo(
            DataSource.toDataSource(context, shortChimeUri),
            ShadowMediaPlayer.MediaInfo(3_000, 0)
        )
    }

    @After
    fun tearDown() {
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)
        AlertPresentationPolicy.canUseFullScreenIntentOverride = null
    }

    @Test
    fun `minimum alarm durations are all at least 10 seconds and tuned per alert type`() {
        val onTimeMs = EzanAudioFocusPlayer.resolveMinimumAlarmDurationMs()
        val preReminderMs = EzanAudioFocusPlayer.resolveMinimumAlarmDurationMs(isPreReminder = true)
        val fridayMs = EzanAudioFocusPlayer.resolveMinimumAlarmDurationMs(isFridaySpecial = true)
        val sahurMs = EzanAudioFocusPlayer.resolveMinimumAlarmDurationMs(isSahurAlarm = true)
        val testMs = EzanAudioFocusPlayer.resolveMinimumAlarmDurationMs(isTest = true)

        assertTrue("On-time prayer must ring >= 10s", onTimeMs >= 10_000L)
        assertTrue("Pre-reminder must ring >= 10s", preReminderMs >= 10_000L)
        assertTrue("Friday reminder must ring >= 10s", fridayMs >= 10_000L)
        assertTrue("Sahur alarm must ring >= 20s", sahurMs >= 20_000L)
        assertTrue("Test preview must ring >= 10s", testMs >= 10_000L)
        assertTrue("Sahur alarm should be longer than standard prayer", sahurMs > onTimeMs)
    }

    @Test
    fun `shouldRepeatAfterCompletion loops short chimes until minimum duration and stops naturally for long ezans`() {
        // Short 3s chime with 15s minimum -> keeps repeating across cycles 1..4
        assertTrue(EzanAudioFocusPlayer.shouldRepeatAfterCompletion(elapsedMs = 3_000L, minimumDurationMs = 15_000L, completedCycles = 0))
        assertTrue(EzanAudioFocusPlayer.shouldRepeatAfterCompletion(elapsedMs = 6_500L, minimumDurationMs = 15_000L, completedCycles = 1))
        assertTrue(EzanAudioFocusPlayer.shouldRepeatAfterCompletion(elapsedMs = 14_900L, minimumDurationMs = 15_000L, completedCycles = 4))

        // Reached minimum duration -> finishes naturally after current musical phrase completes
        assertFalse(EzanAudioFocusPlayer.shouldRepeatAfterCompletion(elapsedMs = 15_000L, minimumDurationMs = 15_000L, completedCycles = 5))
        // Full 45s ezan -> plays once naturally, never repeats
        assertFalse(EzanAudioFocusPlayer.shouldRepeatAfterCompletion(elapsedMs = 45_000L, minimumDurationMs = 15_000L, completedCycles = 0))
        // Disabled repeating (e.g. inline settings audition) -> never repeats
        assertFalse(EzanAudioFocusPlayer.shouldRepeatAfterCompletion(elapsedMs = 2_000L, minimumDurationMs = 0L, completedCycles = 0))
        // Safety cap prevents infinite loop on corrupt 0ms audio
        assertFalse(EzanAudioFocusPlayer.shouldRepeatAfterCompletion(elapsedMs = 1_000L, minimumDurationMs = 15_000L, completedCycles = 20))
    }

    @Test
    fun `short chime starts cleanly with minimum duration and silences immediately on user stop`() {
        val chimeUri = Uri.parse("android.resource://${context.packageName}/${R.raw.zil_huzur}")
        val res = EzanAudioFocusPlayer.play(
            context = context,
            soundUri = chimeUri,
            useAlarmStream = false,
            minimumDurationMs = EzanAudioFocusPlayer.MIN_DURATION_ON_TIME_PRAYER_MS
        )
        assertEquals(EzanPlaybackStartResult.STARTED, res)
        assertTrue(EzanAudioFocusPlayer.isPlaying.value)

        EzanAudioFocusPlayer.stop(EzanStopReason.USER_BUTTON)
        assertFalse(EzanAudioFocusPlayer.isPlaying.value)
        assertEquals(EzanStopReason.USER_BUTTON, EzanAudioFocusPlayer.lastStopReason.value)
    }

    @Test
    fun `prayer alert notifications are ultra-minimal without city or sound label clutter`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        val config = PrayerAlertConfig(PrayerType.IMSAK, AlertMode.SOUND, soundId = "zil_huzur")

        // 1) Test notification
        nm.cancelAll()
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.IMSAK,
                cityName = "Ahmedihani · Doğubayazıt",
                prayerTime = "05:52",
                config = config,
                useAlarmStream = false,
                isPreReminder = false,
                isTest = true
            )
        )
        val testNotif = Shadows.shadowOf(nm).allNotifications.single()
        val testTitle = testNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val testText = testNotif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertEquals("İmsak Vakti", testTitle)
        assertEquals("Saat 05:52 · Test", testText)
        assertFalse("Must not contain verbose sound label", testText.contains("Seçili ses"))
        assertFalse("Must not contain neighborhood clutter", testText.contains("Ahmedihani"))

        // 2) On-time prayer notification
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)
        nm.cancelAll()
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.IMSAK,
                cityName = "Ahmedihani · Doğubayazıt",
                prayerTime = "05:52",
                config = config,
                useAlarmStream = false,
                isPreReminder = false
            )
        )
        val onTimeNotif = Shadows.shadowOf(nm).allNotifications.single()
        assertEquals("İmsak Vakti", onTimeNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("Saat 05:52", onTimeNotif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())

        // 3) Pre-reminder notification
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)
        nm.cancelAll()
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.IMSAK,
                cityName = "Ahmedihani · Doğubayazıt",
                prayerTime = "05:52",
                config = config,
                useAlarmStream = false,
                isPreReminder = true,
                reminderMinutes = 15
            )
        )
        val reminderNotif = Shadows.shadowOf(nm).allNotifications.single()
        assertEquals("İmsaka 15 dk kaldı", reminderNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("Saat 05:52", reminderNotif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())

        // 4) Friday special notification
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)
        nm.cancelAll()
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.OGLE,
                cityName = "Ahmedihani · Doğubayazıt",
                prayerTime = "12:16",
                config = config,
                useAlarmStream = false,
                isPreReminder = true,
                reminderMinutes = 15,
                isFridaySpecial = true
            )
        )
        val fridayNotif = Shadows.shadowOf(nm).allNotifications.single()
        assertEquals("Cumaya 15 dk kaldı", fridayNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("Cuma vakti 12:16", fridayNotif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
    }

    @Test
    fun `live countdown notification uses custom large-text layout with zero location and no duplicate header timer`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        nm.cancelAll()

        val city = TurkeyCitiesData.defaultCity
        val today = DiyanetPrayerCalculator.calculateDay(city, 2026, 12, 30, 0)
        val tomorrow = DiyanetPrayerCalculator.calculateDay(city, 2026, 12, 31, 0)
        val now = Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul")).apply {
            set(2026, Calendar.DECEMBER, 30, 2, 10, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val prefs = UserPreferences(
            liveCountdownNotificationEnabled = true,
            liveNotificationStyle = com.example.model.LiveNotificationStyle.COMPACT,
            liveNotificationShowNextTime = false,
            liveNotificationShowCity = false
        )

        assertTrue(
            LiveCountdownNotificationHelper.syncNotification(
                context = context,
                prefs = prefs,
                today = today,
                tomorrow = tomorrow,
                now = now
            )
        )

        val notif = Shadows.shadowOf(nm).allNotifications.single()
        val title = notif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = notif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

        assertTrue("Title should state next prayer dative without clock clutter", title.startsWith("İmsaka "))
        assertFalse("Title must not include redundant clock time", title.contains("·"))
        assertNull("Location subtitle must be omitted completely when not muted", text)
        assertFalse("Header chronometer must be disabled to avoid duplicate timer", notif.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false))
        assertFalse("Header timestamp must be hidden", notif.extras.getBoolean(Notification.EXTRA_SHOW_WHEN, true))
        @Suppress("DEPRECATION")
        assertNotNull("Custom large-text RemoteViews must be attached", notif.contentView)

        // Verify chronometer base calculation converts wall time to elapsedRealtime accurately
        val base = LiveCountdownNotificationHelper.computeChronometerBaseElapsed(
            targetEpochMillis = 1_700_000_060_000L,
            nowWallMillis = 1_700_000_000_000L,
            nowElapsedRealtime = 500_000L
        )
        assertEquals(560_000L, base)
    }
}
