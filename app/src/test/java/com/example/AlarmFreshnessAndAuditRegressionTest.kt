package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlertPresentationPolicy
import com.example.alarm.EzanStopReceiver
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.alarm.PrayerAlarmReceiver
import com.example.alarm.PrayerAlarmScheduler
import com.example.alarm.PrayerAutoSilentManager
import com.example.alarm.PrayerAutoSilentReceiver
import com.example.alarm.PrayerNotificationHelper
import com.example.audio.EzanAudioFocusPlayer
import com.example.audio.EzanStopReason
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AlertMode
import com.example.model.LiveNotificationStyle
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.UserPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlarmFreshnessAndAuditRegressionTest {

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
        PrayerAlarmReceiver.clearDispatchHistoryForTest(context)
        PrayerAlarmScheduler.invalidateScheduleCache()
        PrayerAutoSilentManager.resetForTest(context)

        val chimeUri = Uri.parse("android.resource://${context.packageName}/${R.raw.zil_billur}")
        ShadowMediaPlayer.addMediaInfo(
            DataSource.toDataSource(context, chimeUri),
            ShadowMediaPlayer.MediaInfo(3_000, 0)
        )
    }

    @After
    fun tearDown() {
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)
        PrayerAlarmReceiver.clearDispatchHistoryForTest(context)
        PrayerAutoSilentManager.resetForTest(context)
        AlertPresentationPolicy.canUseFullScreenIntentOverride = null
    }

    @Test
    fun `late 15_08 alarm arriving at 15_12 is rejected as stale while on-time alarms fire`() {
        val scheduled1508 = 1_800_000_000_000L

        // On-time & slight jitter (0s, +45s, +120s) -> fire normally
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.FIRE_ON_TIME,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(scheduled1508, scheduled1508)
        )
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.FIRE_ON_TIME,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(scheduled1508, scheduled1508 + 45_000L)
        )
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.FIRE_ON_TIME,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(scheduled1508, scheduled1508 + 120_000L)
        )

        // Real screenshot scenario: 15:08 prayer delivered 4 minutes late at 15:12 -> SKIP_STALE_LATE
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.SKIP_STALE_LATE,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(scheduled1508, scheduled1508 + 4 * 60_000L)
        )

        // Pre-reminder whose main prayer time already entered -> SKIP_STALE_LATE even within 2 min
        val preReminderScheduled = scheduled1508 - 60_000L
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.SKIP_STALE_LATE,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(
                scheduledTriggerMillis = preReminderScheduled,
                nowMillis = scheduled1508 + 5_000L,
                isPreOrFridayReminder = true,
                prayerMainTriggerMillis = scheduled1508
            )
        )

        // Clock-rewind anomaly (-5 minutes early) -> SKIP_STALE_EARLY
        assertEquals(
            PrayerAlarmReceiver.AlarmDeliveryDecision.SKIP_STALE_EARLY,
            PrayerAlarmReceiver.evaluateDeliveryFreshness(scheduled1508, scheduled1508 - 5 * 60_000L)
        )
    }

    @Test
    fun `scheduled prayer and auto-silent alarms carry exact scheduled trigger millis extras`() {
        val city = TurkeyCitiesData.defaultCity
        val nowCal = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            set(2027, Calendar.JANUARY, 1, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val today = DiyanetPrayerCalculator.calculateDay(city, 2027, 1, 1, 0)
        val tomorrow = DiyanetPrayerCalculator.calculateDay(city, 2027, 1, 2, 0)
        val prefs = UserPreferences(
            selectedCityId = city.id,
            preReminderEnabled = true,
            autoSilentEnabled = true,
            autoSilentDurationMinutes = 15,
            useAlarmClockForPrayers = true
        )

        PrayerAlarmScheduler.scheduleUpcomingAlarms(
            context = context,
            prefs = prefs,
            today = today,
            tomorrow = tomorrow,
            forceReschedule = true,
            nowCalOverride = nowCal
        )

        val alarmManager = context.getSystemService(AlarmManager::class.java)!!
        val scheduled = Shadows.shadowOf(alarmManager).scheduledAlarms
        assertTrue("Expected prayer and auto-silent alarms scheduled", scheduled.isNotEmpty())

        val prayerAlarms = scheduled.filter {
            Shadows.shadowOf(it.operation).savedIntent.component?.className == PrayerAlarmReceiver::class.java.name
        }
        assertTrue("Expected prayer alarms", prayerAlarms.isNotEmpty())
        for (alarm in prayerAlarms) {
            val savedIntent = Shadows.shadowOf(alarm.operation).savedIntent
            val stampedTrigger = savedIntent.getLongExtra(PrayerAlarmScheduler.EXTRA_SCHEDULED_TRIGGER_MILLIS, 0L)
            val stampedDate = savedIntent.getStringExtra(PrayerAlarmScheduler.EXTRA_SCHEDULED_DATE_ISO)
            assertEquals("Alarm extra must match exact triggerAtTime", alarm.triggerAtTime, stampedTrigger)
            assertFalse("Scheduled date ISO must be stamped", stampedDate.isNullOrBlank())
        }

        val silentAlarms = scheduled.filter {
            Shadows.shadowOf(it.operation).savedIntent.action == PrayerAutoSilentManager.ACTION_START_SILENT
        }
        assertTrue("Expected auto-silent alarms", silentAlarms.isNotEmpty())
        for (alarm in silentAlarms) {
            val savedIntent = Shadows.shadowOf(alarm.operation).savedIntent
            val stampedTrigger = savedIntent.getLongExtra(PrayerAlarmScheduler.EXTRA_SCHEDULED_TRIGGER_MILLIS, 0L)
            assertEquals("Auto-silent alarm must stamp exact triggerAtTime", alarm.triggerAtTime, stampedTrigger)
        }
    }

    @Test
    fun `persistent dispatch ledger blocks same-day duplicate even after in-memory map reset`() {
        val nowMs = 1_800_000_000_000L
        val key = PrayerAlarmScheduler.buildFiredKey(
            prayerType = PrayerType.IKINDI,
            isReminder = false,
            isFridayReminder = false,
            isSahurAlarm = false
        )

        assertTrue(PrayerAlarmReceiver.tryClaimDispatch("2027-01-01", key, nowMs, context))

        // Simulate app process death: wipe in-memory map ONLY (keep SharedPreferences on disk)
        PrayerAlarmReceiver.clearDispatchHistoryForTest(context = null)

        // Same day + same prayer must STILL be blocked from persistent SharedPreferences ledger
        assertFalse(
            "Duplicate dispatch after process restart must be blocked",
            PrayerAlarmReceiver.tryClaimDispatch("2027-01-01", key, nowMs + 20 * 60_000L, context)
        )

        // Next day claims cleanly
        assertTrue(
            "Next day must claim cleanly",
            PrayerAlarmReceiver.tryClaimDispatch("2027-01-02", key, nowMs + 86_400_000L, context)
        )
    }

    @Test
    fun `imsak notification uses positive id and is cancelled cleanly by EzanStopReceiver`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        nm.cancelAll()

        val posted = PrayerNotificationHelper.showPrayerNotification(
            context = context,
            prayerType = PrayerType.IMSAK,
            cityName = "İstanbul",
            prayerTime = "05:52",
            config = PrayerAlertConfig(PrayerType.IMSAK, AlertMode.SOUND, soundId = "zil_billur"),
            useAlarmStream = false,
            isPreReminder = false
        )
        assertTrue(posted)

        val active = EzanAudioFocusPlayer.activePlayback.value
        assertTrue("Imsak notificationId must be > 0 so stop actions never skip it", (active?.notificationId ?: -1) > 0)
        assertEquals(1, Shadows.shadowOf(nm).allNotifications.size)

        val stopIntent = Intent(context, EzanStopReceiver::class.java).apply {
            action = EzanStopReceiver.ACTION_STOP_EZAN
            putExtra(EzanStopReceiver.EXTRA_NOTIFICATION_ID, active!!.notificationId)
        }
        EzanStopReceiver().onReceive(context, stopIntent)

        assertFalse("Ezan audio must stop", EzanAudioFocusPlayer.isPlaying.value)
        assertEquals("Imsak notification must be cancelled from shade", 0, Shadows.shadowOf(nm).allNotifications.size)
    }

    @Test
    fun `live countdown boundary refresh schedules cleanly when under 60 seconds remain`() {
        val nowMs = 1_800_000_000_000L
        val targetIn20Sec = nowMs + 20_000L

        val nextRefresh = LiveCountdownNotificationHelper.computeNextRefreshAtMillis(
            nowMs = nowMs,
            targetEpochMillis = targetIn20Sec,
            mutedUntilEpochMillis = 0L,
            style = LiveNotificationStyle.PROGRESS,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )

        assertEquals(
            "Refresh must flip ~1.5s after prayer boundary instead of clamping to +60s",
            targetIn20Sec + 1_500L,
            nextRefresh
        )
    }

    @Test
    fun `auto silent staleness guard trims minor delay and skips stale delayed triggers`() {
        val scheduled = 1_800_000_000_000L

        // On time -> full 15 minutes
        assertEquals(
            15,
            PrayerAutoSilentReceiver.resolveEffectiveSilentDurationMinutes(scheduled, scheduled, 15, deferCount = 0)
        )

        // 3 minutes late -> trimmed to 12 minutes so DND still ends on schedule
        assertEquals(
            12,
            PrayerAutoSilentReceiver.resolveEffectiveSilentDurationMinutes(
                scheduledTriggerMillis = scheduled,
                nowMillis = scheduled + 3 * 60_000L,
                configuredDurationMinutes = 15,
                deferCount = 0
            )
        )

        // 6 minutes late (stale Doze batching) -> null (must NOT activate DND)
        assertNull(
            PrayerAutoSilentReceiver.resolveEffectiveSilentDurationMinutes(
                scheduledTriggerMillis = scheduled,
                nowMillis = scheduled + 6 * 60_000L,
                configuredDurationMinutes = 15,
                deferCount = 0
            )
        )

        // 16 minutes late (prayer window already passed) -> null
        assertNull(
            PrayerAutoSilentReceiver.resolveEffectiveSilentDurationMinutes(
                scheduledTriggerMillis = scheduled,
                nowMillis = scheduled + 16 * 60_000L,
                configuredDurationMinutes = 15,
                deferCount = 0
            )
        )

        // Intentional ezan-playback deferral (deferCount = 2, +40s) -> still activates cleanly
        assertEquals(
            14,
            PrayerAutoSilentReceiver.resolveEffectiveSilentDurationMinutes(
                scheduledTriggerMillis = scheduled,
                nowMillis = scheduled + 40_000L,
                configuredDurationMinutes = 15,
                deferCount = 2
            )
        )
    }

    @Test
    fun `auto silent notification action request codes do not collide with alarm manager restore codes`() {
        assertNotEquals(
            PrayerAutoSilentManager.RESTORE_ALARM_REQUEST_CODE,
            PrayerAutoSilentManager.NOTIFICATION_RESTORE_ACTION_REQUEST_CODE
        )
        assertNotEquals(
            PrayerAutoSilentManager.BACKUP_RESTORE_ALARM_REQUEST_CODE,
            PrayerAutoSilentManager.NOTIFICATION_RESTORE_ACTION_REQUEST_CODE
        )
        assertNotEquals(
            PrayerAutoSilentManager.RESTORE_ALARM_CLOCK_SHOW_REQUEST_CODE,
            PrayerAutoSilentManager.NOTIFICATION_OPEN_APP_REQUEST_CODE
        )
    }

    @Test
    fun `all upcoming primary prayers including Ogle after Gunes are scheduled as AlarmClock alarms`() {
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val city = TurkeyCitiesData.defaultCity
        // 06:30 AM: Güneş is earlier than Öğle; BOTH Güneş and Öğle (and İkindi, Akşam, Yatsı, İmsak)
        // MUST be armed with setAlarmClock() so Öğle is never downgraded to setExactAndAllowWhileIdle().
        val morningCal = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            set(2027, Calendar.JANUARY, 1, 6, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val today = DiyanetPrayerCalculator.calculateDay(city, 2027, 1, 1, 0)
        val tomorrow = DiyanetPrayerCalculator.calculateDay(city, 2027, 1, 2, 0)
        val prefs = UserPreferences(
            selectedCityId = city.id,
            preReminderEnabled = false,
            useAlarmClockForPrayers = true
        )

        PrayerAlarmScheduler.scheduleUpcomingAlarms(
            context = context,
            prefs = prefs,
            today = today,
            tomorrow = tomorrow,
            forceReschedule = true,
            nowCalOverride = morningCal
        )

        val alarmManager = context.getSystemService(AlarmManager::class.java)!!
        val scheduled = Shadows.shadowOf(alarmManager).scheduledAlarms
        val primaryAlarmClockPrayers = scheduled
            .filter { it.showIntent != null }
            .mapNotNull { alarm ->
                val intent = Shadows.shadowOf(alarm.operation).savedIntent
                if (intent.component?.className == PrayerAlarmReceiver::class.java.name &&
                    !intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_REMINDER, false)
                ) {
                    intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_KEY)
                } else {
                    null
                }
            }
            .toSet()

        assertTrue("Güneş should be armed as AlarmClock", PrayerType.GUNES.key in primaryAlarmClockPrayers)
        assertTrue("Öğle MUST also be armed as AlarmClock (never downgraded)", PrayerType.OGLE.key in primaryAlarmClockPrayers)
        assertTrue("İkindi MUST also be armed as AlarmClock", PrayerType.IKINDI.key in primaryAlarmClockPrayers)
        assertTrue("Akşam MUST also be armed as AlarmClock", PrayerType.AKSAM.key in primaryAlarmClockPrayers)
        assertTrue("Yatsı MUST also be armed as AlarmClock", PrayerType.YATSI.key in primaryAlarmClockPrayers)
    }

    @Test
    fun `vibrate mode Ogle prayer with alarm stream rings via high-importance USAGE_ALARM channel and attaches fullScreenIntent`() {
        val am = context.getSystemService(AudioManager::class.java)!!
        val nm = context.getSystemService(NotificationManager::class.java)!!
        am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        nm.cancelAll()

        val posted = PrayerNotificationHelper.showPrayerNotification(
            context = context,
            prayerType = PrayerType.OGLE,
            cityName = "Yozgat",
            prayerTime = "12:55",
            config = PrayerAlertConfig(PrayerType.OGLE, AlertMode.SOUND, soundId = "zil_billur"),
            useAlarmStream = true,
            isPreReminder = false,
            fullScreenSilenceEnabled = true
        )

        assertTrue("Öğle notification must post in Vibrate mode", posted)
        assertTrue("Ezan audio MUST play over Vibrate mode when useAlarmStream is true", EzanAudioFocusPlayer.isPlaying.value)
        assertEquals("Öğle Vakti", EzanAudioFocusPlayer.activePlayback.value?.title)

        val channel = nm.getNotificationChannel(PrayerNotificationHelper.CHANNEL_VISUAL_AUDIOFOCUS)
        assertTrue("Alarm channel v3 must exist", channel != null)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel!!.importance)
        val expectedSilentUri = Uri.parse("android.resource://${context.packageName}/${R.raw.alarm_channel_silent}")
        assertEquals(
            "Alarm channel must attach bundled silent WAV URI so HyperOS never treats it as silent",
            expectedSilentUri,
            channel.sound
        )
        assertEquals(
            android.media.AudioAttributes.USAGE_ALARM,
            channel.audioAttributes?.usage
        )
        assertTrue("Alarm channel must bypass DND", channel.canBypassDnd())

        val notif = Shadows.shadowOf(nm).allNotifications.last()
        assertTrue("Full-screen alarm intent MUST be attached", notif.fullScreenIntent != null)
        assertTrue("Active ringing alarm notification should be ongoing", (notif.flags and android.app.Notification.FLAG_ONGOING_EVENT) != 0)
    }
}
