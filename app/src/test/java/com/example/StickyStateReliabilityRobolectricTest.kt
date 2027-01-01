package com.example

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.alarm.PrayerAlarmScheduler
import com.example.alarm.PrayerAutoSilentManager
import com.example.audio.EzanAudioFocusPlayer
import com.example.audio.SystemAudioVolumeGuard
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.UserPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StickyStateReliabilityRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PrayerAutoSilentManager.resetForTest(context)
        SystemAudioVolumeGuard.clearAfterRestore(context)
        PrayerAlarmScheduler.invalidateScheduleCache()
        EzanAudioFocusPlayer.stop()
    }

    @After
    fun tearDown() {
        PrayerAutoSilentManager.resetForTest(context)
        SystemAudioVolumeGuard.clearAfterRestore(context)
        EzanAudioFocusPlayer.stop()
    }

    @Test
    fun `auto silent restores DND filter and ringer mode cleanly and schedules primary plus backup alarms`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        val am = context.getSystemService(AudioManager::class.java)!!
        val alarmManager = context.getSystemService(AlarmManager::class.java)!!
        val shadowNm = Shadows.shadowOf(nm)
        val shadowAm = Shadows.shadowOf(alarmManager)

        shadowNm.setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL

        val activated = PrayerAutoSilentManager.activateAutoSilent(
            context = context,
            durationMinutes = 15,
            label = "Öğle vakti",
            isFridaySilent = false
        )
        assertTrue(activated)
        assertTrue(PrayerAutoSilentManager.getRuntimeState(context).isActive)
        assertTrue(PrayerAutoSilentManager.isSessionActiveFast(context))
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALARMS, nm.currentInterruptionFilter)
        assertEquals(AudioManager.RINGER_MODE_SILENT, am.ringerMode)

        // Primary alarm + backup watchdog alarm must both be armed so OEM battery savers cannot drop restore
        val restoreAlarms = shadowAm.scheduledAlarms.filter { scheduled ->
            Shadows.shadowOf(scheduled.operation).savedIntent.action ==
                PrayerAutoSilentManager.ACTION_RESTORE_RINGER
        }
        assertTrue("Expected primary + backup restore alarms", restoreAlarms.size >= 2)

        val restored = PrayerAutoSilentManager.restorePreviousState(context)
        assertNotNull(restored)
        assertFalse(PrayerAutoSilentManager.getRuntimeState(context).isActive)
        assertFalse(PrayerAutoSilentManager.isSessionActiveFast(context))
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, am.ringerMode)
    }

    @Test
    fun `auto silent previously silent without DND keeps DND turned off after restore`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        val am = context.getSystemService(AudioManager::class.java)!!
        Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        am.ringerMode = AudioManager.RINGER_MODE_SILENT

        assertTrue(PrayerAutoSilentManager.activateAutoSilent(context, 45, "Cuma vakti", isFridaySilent = true))
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALARMS, nm.currentInterruptionFilter)

        PrayerAutoSilentManager.restorePreviousState(context)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
        assertFalse(PrayerAutoSilentManager.getRuntimeState(context).isActive)
    }

    @Test
    fun `reconcileOnBootOrResume immediately restores expired and clock-jump corrupted DND sessions`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        val am = context.getSystemService(AudioManager::class.java)!!
        Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL

        // 1. Expired restoreAtMillis (e.g. alarm was dropped by Xiaomi Battery Saver)
        assertTrue(PrayerAutoSilentManager.activateAutoSilent(context, 15, "Öğle vakti"))
        val sp = context.getSharedPreferences("vakit_auto_silent_state", Context.MODE_PRIVATE)
        sp.edit().putLong("restore_at_millis", System.currentTimeMillis() - 60_000L).commit()

        val restoredExpired = PrayerAutoSilentManager.reconcileOnBootOrResume(context)
        assertTrue(restoredExpired)
        assertFalse(PrayerAutoSilentManager.getRuntimeState(context).isActive)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, am.ringerMode)

        // 2. Corrupt far-future restoreAtMillis (e.g. system clock jumped backwards 2 days)
        assertTrue(PrayerAutoSilentManager.activateAutoSilent(context, 15, "İkindi vakti"))
        sp.edit().putLong("restore_at_millis", System.currentTimeMillis() + 48L * 60 * 60 * 1000).commit()

        val restoredCorrupt = PrayerAutoSilentManager.reconcileOnBootOrResume(context)
        assertTrue(restoredCorrupt)
        assertFalse(PrayerAutoSilentManager.getRuntimeState(context).isActive)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
    }

    @Test
    fun `same-day silent trigger deduplication blocks double activation and muted day skips today silent alarms`() {
        val nowMs = System.currentTimeMillis()
        assertTrue(PrayerAutoSilentManager.tryClaimSilentTrigger(context, "2027-01-01", "silent:ogle", nowMs))
        assertFalse(PrayerAutoSilentManager.tryClaimSilentTrigger(context, "2027-01-01", "silent:ogle", nowMs + 5_000L))
        assertTrue(PrayerAutoSilentManager.tryClaimSilentTrigger(context, "2027-01-01", "silent:ikindi", nowMs + 5_000L))

        val city = TurkeyCitiesData.defaultCity
        val nowCal = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            set(2027, Calendar.JANUARY, 1, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val tomorrowCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val todayTimes = DiyanetPrayerCalculator.calculateDay(city, 2027, 1, 1, 0)
        val tomorrowTimes = DiyanetPrayerCalculator.calculateDay(city, 2027, 1, 2, 0)

        val mutedPrefs = UserPreferences(
            selectedCityId = city.id,
            autoSilentEnabled = true,
            autoSilentDurationMinutes = 15,
            mutedUntilDateIso = todayTimes.dateIso
        )
        PrayerAlarmScheduler.scheduleUpcomingAlarms(
            context = context,
            prefs = mutedPrefs,
            today = todayTimes,
            tomorrow = tomorrowTimes,
            forceReschedule = true,
            nowCalOverride = nowCal
        )

        val alarmManager = context.getSystemService(AlarmManager::class.java)!!
        val silentAlarms = Shadows.shadowOf(alarmManager).scheduledAlarms.filter { scheduled ->
            Shadows.shadowOf(scheduled.operation).savedIntent.action ==
                PrayerAutoSilentManager.ACTION_START_SILENT
        }
        val endOfTodayMillis = (nowCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
        }.timeInMillis

        assertTrue(
            "No auto-silent alarm should fire today while Bugünlük Sustur is active",
            silentAlarms.none { it.triggerAtTime <= endOfTodayMillis }
        )
    }

    @Test
    fun `SystemAudioVolumeGuard recovers orphaned stream volume override after simulated crash`() {
        val am = context.getSystemService(AudioManager::class.java)!!
        val stream = AudioManager.STREAM_ALARM
        val maxVol = am.getStreamMaxVolume(stream).coerceAtLeast(5)
        val originalVol = (maxVol / 2).coerceAtLeast(1)
        val overriddenVol = maxVol

        am.setStreamVolume(stream, originalVol, 0)
        SystemAudioVolumeGuard.recordBeforeOverride(context, stream, originalVol)
        am.setStreamVolume(stream, overriddenVol, 0)
        assertEquals(overriddenVol, am.getStreamVolume(stream))

        // Simulate app process restarting while not playing
        val recovered = SystemAudioVolumeGuard.reconcileIfOrphaned(context)
        assertTrue(recovered)
        assertEquals(originalVol, am.getStreamVolume(stream))

        // Second reconciliation is a no-op once cleared
        assertFalse(SystemAudioVolumeGuard.reconcileIfOrphaned(context))
    }

    @Test
    fun `live notification subtitle distinguishes timed mute from all-day mute`() {
        val timedSubtitle = LiveCountdownNotificationHelper.formatLiveSubtitle(
            cityDisplayName = "İstanbul",
            isMutedToday = true,
            nextPrayerClockTime = "15:38",
            showNextTime = true,
            showCity = false,
            muteLabelOverride = "Geçici sessizde"
        )
        assertEquals("Saat 15:38 · Geçici sessizde", timedSubtitle)

        val allDaySubtitle = LiveCountdownNotificationHelper.formatLiveSubtitle(
            cityDisplayName = "İstanbul",
            isMutedToday = true,
            nextPrayerClockTime = "15:38",
            showNextTime = true,
            showCity = false,
            muteLabelOverride = "Bugünlük sessizde"
        )
        assertEquals("Saat 15:38 · Bugünlük sessizde", allDaySubtitle)
    }
}
