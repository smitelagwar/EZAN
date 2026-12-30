package com.example

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.PrayerAlarmScheduler
import com.example.alarm.PrayerAutoSilentManager
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.PrayerType
import com.example.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `pre-prayer options and friday independent silent alarm scheduling work`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(listOf(30, 20, 15, 10, 5, 3), UserPreferences.PRE_REMINDER_OPTIONS)
        assertEquals(listOf(60, 45, 30, 20, 15), UserPreferences.FRIDAY_REMINDER_OPTIONS)
        assertEquals(listOf(30, 45, 60, 75), UserPreferences.FRIDAY_SILENT_DURATIONS)

        val defaultPrefs = UserPreferences()
        assertTrue(defaultPrefs.preReminderEnabled)
        assertTrue(defaultPrefs.fridayReminderEnabled)
        assertTrue(PrayerType.entries.all { it.defaultReminderMinutes == 15 })

        // Schedule with daily autoSilent OFF but Friday autoSilent ON
        val fridayPrefs = defaultPrefs.copy(
            autoSilentEnabled = false,
            fridayReminderEnabled = true,
            fridayReminderMinutes = 30,
            fridayAutoSilentEnabled = true,
            fridayAutoSilentDurationMinutes = 60
        )
        val city = TurkeyCitiesData.defaultCity
        val today = DiyanetPrayerCalculator.calculateDay(city, 2026, 12, 29, 0)
        val tomorrow = DiyanetPrayerCalculator.calculateDay(city, 2026, 12, 30, 0)

        PrayerAlarmScheduler.scheduleUpcomingAlarms(context, fridayPrefs, today, tomorrow)

        val alarmManager = context.getSystemService(AlarmManager::class.java)!!
        val scheduledAlarms = Shadows.shadowOf(alarmManager).scheduledAlarms
        assertTrue("Expected prayer + pre-reminder + Friday alarms scheduled", scheduledAlarms.size >= 14)

        val hasFridayReminder = scheduledAlarms.any { alarm ->
            val intent = Shadows.shadowOf(alarm.operation).savedIntent
            intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_FRIDAY_REMINDER, false)
        }
        val hasFridaySilent = scheduledAlarms.any { alarm ->
            val intent = Shadows.shadowOf(alarm.operation).savedIntent
            intent.getBooleanExtra(PrayerAutoSilentManager.EXTRA_IS_FRIDAY_SILENT, false) &&
                intent.getIntExtra(PrayerAutoSilentManager.EXTRA_SILENT_DURATION_MINUTES, 0) == 60
        }
        assertTrue("Expected dedicated Friday pre-reminder alarm", hasFridayReminder)
        assertTrue("Expected independent Friday auto-silent alarm with 60 min duration", hasFridaySilent)
    }

    @Test
    fun `auto silent saves and restores normal and vibrate ringer modes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audioManager = context.getSystemService(AudioManager::class.java)!!
        val notificationManager = context.getSystemService(NotificationManager::class.java)!!
        Shadows.shadowOf(notificationManager).setNotificationPolicyAccessGranted(true)

        assertEquals(listOf(10, 15, 20, 30), UserPreferences.AUTO_SILENT_DURATIONS)

        // 1) Start from NORMAL (Sesli) -> silence for 15 min -> restore back to NORMAL
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        assertTrue(PrayerAutoSilentManager.activateAutoSilent(context, 15, "Öğle vakti"))
        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)
        val activeNormal = PrayerAutoSilentManager.getRuntimeState(context)
        assertTrue(activeNormal.isActive)
        assertEquals("Sesli", activeNormal.previousModeTurkishLabel)

        // Overlapping trigger must NOT overwrite saved original NORMAL mode
        assertTrue(PrayerAutoSilentManager.activateAutoSilent(context, 20, "Tekrar"))
        assertEquals(AudioManager.RINGER_MODE_NORMAL, PrayerAutoSilentManager.getRuntimeState(context).previousRingerMode)

        val restoredNormal = PrayerAutoSilentManager.restorePreviousState(context)
        assertNotNull(restoredNormal)
        assertEquals(AudioManager.RINGER_MODE_NORMAL, audioManager.ringerMode)
        assertFalse(PrayerAutoSilentManager.getRuntimeState(context).isActive)

        // 2) Start from VIBRATE (Titreşim) -> silence for 30 min -> restore back to VIBRATE
        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        assertTrue(PrayerAutoSilentManager.activateAutoSilent(context, 30, "Akşam vakti"))
        assertEquals(AudioManager.RINGER_MODE_SILENT, audioManager.ringerMode)
        assertEquals("Titreşim", PrayerAutoSilentManager.getRuntimeState(context).previousModeTurkishLabel)

        PrayerAutoSilentManager.restorePreviousState(context)
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, audioManager.ringerMode)
        assertFalse(PrayerAutoSilentManager.getRuntimeState(context).isActive)
    }

    @Test
    fun `audio focus suppresses ezan during phone or VoIP calls`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audioManager = context.getSystemService(AudioManager::class.java)!!
        val soundUri = android.net.Uri.parse("android.resource://${context.packageName}/${R.raw.ezan_hicaz}")

        assertTrue(UserPreferences().pauseEzanDuringCall)

        // Cellular call active -> must immediately suppress ezan playback
        audioManager.mode = AudioManager.MODE_IN_CALL
        assertTrue(com.example.audio.EzanAudioFocusPlayer.isCallInProgress(context))
        val inCallResult = com.example.audio.EzanAudioFocusPlayer.play(
            context = context,
            soundUri = soundUri,
            useAlarmStream = false,
            pauseDuringCall = true
        )
        assertEquals(com.example.audio.EzanPlaybackStartResult.SUPPRESSED_FOR_CALL, inCallResult)
        assertFalse(com.example.audio.EzanAudioFocusPlayer.isPlaying.value)

        // VoIP (WhatsApp/Telegram) call active -> must also suppress ezan playback
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        assertTrue(com.example.audio.EzanAudioFocusPlayer.isCallInProgress(context))
        val voipResult = com.example.audio.EzanAudioFocusPlayer.play(
            context = context,
            soundUri = soundUri,
            useAlarmStream = false,
            pauseDuringCall = true
        )
        assertEquals(com.example.audio.EzanPlaybackStartResult.SUPPRESSED_FOR_CALL, voipResult)

        // Incoming phone ringing -> must also suppress
        audioManager.mode = AudioManager.MODE_RINGTONE
        assertTrue(com.example.audio.EzanAudioFocusPlayer.isCallInProgress(context))

        // Normal mode -> not in call; transient focus loss stops playback cleanly
        audioManager.mode = AudioManager.MODE_NORMAL
        assertFalse(com.example.audio.EzanAudioFocusPlayer.isCallInProgress(context))
        com.example.audio.EzanAudioFocusPlayer.onAudioFocusChangeForTest(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(com.example.audio.EzanAudioFocusPlayer.isPlaying.value)
    }

    @Test
    fun `home screen widget selects all 4 height tiers and renders atmospheric bitmaps`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertEquals(
            com.example.widget.WidgetHeightTier.RIBBON,
            com.example.widget.VakitWidgetProvider.tierForHeightDp(72)
        )
        assertEquals(
            com.example.widget.WidgetHeightTier.COMPACT,
            com.example.widget.VakitWidgetProvider.tierForHeightDp(150)
        )
        assertEquals(
            com.example.widget.WidgetHeightTier.MEDIUM,
            com.example.widget.VakitWidgetProvider.tierForHeightDp(260)
        )
        assertEquals(
            com.example.widget.WidgetHeightTier.FULL,
            com.example.widget.VakitWidgetProvider.tierForHeightDp(420)
        )

        // Render atmospheric hero + celestial arc & progress bar across every prayer period
        for (period in PrayerType.entries) {
            val hero = com.example.widget.WidgetAtmosphereRenderer.renderHeroBackground(
                context = context,
                period = period,
                progress = 0.62f,
                widthPx = 260,
                heightPx = 160,
                cornerRadiusPx = 16f,
                drawCelestialArc = true
            )
            assertEquals(260, hero.width)
            assertEquals(160, hero.height)
            hero.recycle()

            val bar = com.example.widget.WidgetAtmosphereRenderer.renderProgressBarBitmap(
                period = period,
                progress = 0.62f
            )
            assertEquals(240, bar.width)
            assertEquals(10, bar.height)
            bar.recycle()
        }
    }

    @Test
    fun `flip face-down and volume key silence stop active ezan cleanly`() {
        val defaultPrefs = UserPreferences()
        assertTrue(defaultPrefs.silenceEzanOnFlip)
        assertTrue(defaultPrefs.silenceEzanOnVolumeKey)
        assertTrue(defaultPrefs.backgroundAutoRefreshEnabled)

        // 1) Face-up -> deliberate face-down flip (2 consecutive readings) stops playback
        com.example.audio.EzanAudioFocusPlayer.simulatePlaybackForTest(
            silenceOnFlip = true,
            silenceOnVolumeKey = true
        )
        assertTrue(com.example.audio.EzanAudioFocusPlayer.isPlaying.value)
        com.example.audio.EzanAudioFocusPlayer.onFlipSensorReadingForTest(9.6f)
        assertTrue(com.example.audio.EzanAudioFocusPlayer.isPlaying.value)
        com.example.audio.EzanAudioFocusPlayer.onFlipSensorReadingForTest(-9.1f)
        assertTrue("Single sample should wait for confirmation", com.example.audio.EzanAudioFocusPlayer.isPlaying.value)
        com.example.audio.EzanAudioFocusPlayer.onFlipSensorReadingForTest(-9.4f)
        assertFalse("Second consecutive face-down reading must stop ezan", com.example.audio.EzanAudioFocusPlayer.isPlaying.value)

        // 2) Already face-down when ezan starts -> must NOT falsely silence until lifted and flipped again
        com.example.audio.EzanAudioFocusPlayer.simulatePlaybackForTest(
            silenceOnFlip = true,
            silenceOnVolumeKey = true
        )
        com.example.audio.EzanAudioFocusPlayer.onFlipSensorReadingForTest(-9.5f)
        com.example.audio.EzanAudioFocusPlayer.onFlipSensorReadingForTest(-9.4f)
        com.example.audio.EzanAudioFocusPlayer.onFlipSensorReadingForTest(-9.3f)
        assertTrue("Already face-down phone should keep playing", com.example.audio.EzanAudioFocusPlayer.isPlaying.value)
        // User lifts phone, then flips it face-down intentionally
        com.example.audio.EzanAudioFocusPlayer.onFlipSensorReadingForTest(4.5f)
        com.example.audio.EzanAudioFocusPlayer.onFlipSensorReadingForTest(-8.8f)
        com.example.audio.EzanAudioFocusPlayer.onFlipSensorReadingForTest(-9.2f)
        assertFalse("Re-armed flip must stop ezan", com.example.audio.EzanAudioFocusPlayer.isPlaying.value)

        // 3) Foreground & background physical volume key press silences playback when enabled
        com.example.audio.EzanAudioFocusPlayer.simulatePlaybackForTest(
            silenceOnFlip = false,
            silenceOnVolumeKey = true
        )
        assertTrue(com.example.audio.EzanAudioFocusPlayer.handleForegroundVolumeKeyPress())
        assertFalse(com.example.audio.EzanAudioFocusPlayer.isPlaying.value)

        com.example.audio.EzanAudioFocusPlayer.simulatePlaybackForTest(
            silenceOnFlip = false,
            silenceOnVolumeKey = true
        )
        com.example.audio.EzanAudioFocusPlayer.onVolumeKeyChangedForTest()
        assertFalse(com.example.audio.EzanAudioFocusPlayer.isPlaying.value)

        // 4) Disabled volume-key option leaves playback unaffected
        com.example.audio.EzanAudioFocusPlayer.simulatePlaybackForTest(
            silenceOnFlip = false,
            silenceOnVolumeKey = false
        )
        assertFalse(com.example.audio.EzanAudioFocusPlayer.handleForegroundVolumeKeyPress())
        assertTrue(com.example.audio.EzanAudioFocusPlayer.isPlaying.value)
        com.example.audio.EzanAudioFocusPlayer.stop()
    }

    @Test
    fun `workmanager silent refresh requires unmetered wifi, charging, and battery not low`() {
        val constraints = com.example.work.DiyanetWorkScheduler.buildSilentRefreshConstraints()
        assertEquals(androidx.work.NetworkType.UNMETERED, constraints.requiredNetworkType)
        assertTrue(constraints.requiresCharging())
        assertTrue(constraints.requiresBatteryNotLow())

        val request = com.example.work.DiyanetWorkScheduler.buildPeriodicRefreshRequest()
        assertEquals(androidx.work.NetworkType.UNMETERED, request.workSpec.constraints.requiredNetworkType)
        assertTrue(request.workSpec.constraints.requiresCharging())
        assertTrue(request.workSpec.constraints.requiresBatteryNotLow())
        assertTrue(request.tags.contains(com.example.work.DiyanetWorkScheduler.WORK_TAG))
    }

    @Test
    fun `alarm clock mode bypasses doze, deduplicates schedules, and widget uses non-wakeup RTC`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarmManager = context.getSystemService(AlarmManager::class.java)!!
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val city = TurkeyCitiesData.defaultCity
        val today = DiyanetPrayerCalculator.calculateDay(city, 2026, 12, 29, 0)
        val tomorrow = DiyanetPrayerCalculator.calculateDay(city, 2026, 12, 30, 0)

        PrayerAlarmScheduler.invalidateScheduleCache()
        val defaultPrefs = UserPreferences()
        assertTrue("Default alarm mode should be AlarmClock (setAlarmClock)", defaultPrefs.useAlarmClockForPrayers)

        // 1) First schedule runs and installs AlarmClockInfo for main prayer times
        assertTrue(PrayerAlarmScheduler.scheduleUpcomingAlarms(context, defaultPrefs, today, tomorrow))
        assertNotNull("Expected AlarmManager.nextAlarmClock set for Doze-proof ezan", alarmManager.nextAlarmClock)

        // 2) Identical inputs must be skipped to prevent redundant wakeups & IPC churn
        assertFalse(PrayerAlarmScheduler.scheduleUpcomingAlarms(context, defaultPrefs, today, tomorrow))

        // 3) Switching to Standard mode re-schedules cleanly without AlarmClock
        val standardPrefs = defaultPrefs.copy(useAlarmClockForPrayers = false)
        assertTrue(PrayerAlarmScheduler.scheduleUpcomingAlarms(context, standardPrefs, today, tomorrow))

        // 4) Widget transition alarm MUST use non-wakeup AlarmManager.RTC (never wakes sleeping CPU)
        com.example.widget.VakitWidgetProvider.scheduleNextTransitionAlarm(context, 120_000L)
        val widgetAlarm = Shadows.shadowOf(alarmManager).scheduledAlarms.lastOrNull { alarm ->
            Shadows.shadowOf(alarm.operation).savedIntent.action ==
                com.example.widget.VakitWidgetProvider.ACTION_WIDGET_PRAYER_TRANSITION
        }
        assertNotNull("Expected widget transition alarm scheduled", widgetAlarm)
        assertEquals(AlarmManager.RTC, widgetAlarm!!.type)
    }

    @Test
    fun `oem battery profile detects major manufacturers with Turkish guidance steps`() {
        val xiaomi = com.example.alarm.BatteryHealthHelper.detectOemBatteryProfile("Xiaomi", "Redmi")
        assertEquals(com.example.alarm.OemBatteryBrand.XIAOMI, xiaomi.brand)
        assertTrue(xiaomi.isAggressiveOem)
        assertTrue(xiaomi.steps.size >= 2)

        val samsung = com.example.alarm.BatteryHealthHelper.detectOemBatteryProfile("samsung", "samsung")
        assertEquals(com.example.alarm.OemBatteryBrand.SAMSUNG, samsung.brand)
        assertTrue(samsung.isAggressiveOem)

        val huawei = com.example.alarm.BatteryHealthHelper.detectOemBatteryProfile("HUAWEI", "HONOR")
        assertEquals(com.example.alarm.OemBatteryBrand.HUAWEI, huawei.brand)

        val oppo = com.example.alarm.BatteryHealthHelper.detectOemBatteryProfile("OPPO", "realme")
        assertEquals(com.example.alarm.OemBatteryBrand.OPPO_REALME_ONEPLUS, oppo.brand)

        val vivo = com.example.alarm.BatteryHealthHelper.detectOemBatteryProfile("vivo", "vivo")
        assertEquals(com.example.alarm.OemBatteryBrand.VIVO, vivo.brand)

        val generic = com.example.alarm.BatteryHealthHelper.detectOemBatteryProfile("Google", "google")
        assertEquals(com.example.alarm.OemBatteryBrand.GENERIC, generic.brand)
        assertFalse(generic.isAggressiveOem)
    }

    @Test
    fun `elderly reading mode enlarges typography and settings exposes 4 clear categories`() {
        val defaults = UserPreferences()
        assertFalse(defaults.elderlyReadingMode)
        assertEquals(85, defaults.ezanVolumePercent)

        val standard = com.example.ui.theme.createScaledTypography(elderlyReadingMode = false)
        val large = com.example.ui.theme.createScaledTypography(elderlyReadingMode = true)
        assertTrue(large.bodyMedium.fontSize.value > standard.bodyMedium.fontSize.value)
        assertTrue(large.titleMedium.fontSize.value > standard.titleMedium.fontSize.value)
        assertTrue(large.labelLarge.fontSize.value > standard.labelLarge.fontSize.value)

        val categories = com.example.ui.screens.SettingsCategory.entries
        assertEquals(4, categories.size)
        assertEquals(
            setOf("ezan", "cuma_silent", "location_display", "battery_device"),
            categories.map { it.key }.toSet()
        )
    }

    @Test
    fun `independent ezan volume maps percentage safely to stream steps`() {
        assertEquals(0, com.example.audio.EzanAudioFocusPlayer.computeTargetStreamVolumeIndex(0, 85))
        assertEquals(1, com.example.audio.EzanAudioFocusPlayer.computeTargetStreamVolumeIndex(7, 15))
        assertEquals(6, com.example.audio.EzanAudioFocusPlayer.computeTargetStreamVolumeIndex(7, 85))
        assertEquals(7, com.example.audio.EzanAudioFocusPlayer.computeTargetStreamVolumeIndex(7, 100))
        assertEquals(15, com.example.audio.EzanAudioFocusPlayer.computeTargetStreamVolumeIndex(15, 100))
        assertEquals(8, com.example.audio.EzanAudioFocusPlayer.computeTargetStreamVolumeIndex(15, 50))
    }

    @Test
    fun `onboarding wizard defines 5 ordered steps with valid navigation boundaries`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val steps = com.example.ui.screens.OnboardingStep.entries
        assertEquals(5, steps.size)
        assertEquals(
            listOf("welcome", "location", "audio", "permissions", "personalize"),
            steps.map { it.key }
        )

        assertEquals(null, com.example.ui.screens.OnboardingStep.WELCOME.previous())
        assertEquals(
            com.example.ui.screens.OnboardingStep.LOCATION,
            com.example.ui.screens.OnboardingStep.WELCOME.next()
        )
        assertEquals(
            com.example.ui.screens.OnboardingStep.AUDIO,
            com.example.ui.screens.OnboardingStep.LOCATION.next()
        )
        assertEquals(
            com.example.ui.screens.OnboardingStep.PERMISSIONS,
            com.example.ui.screens.OnboardingStep.AUDIO.next()
        )
        assertEquals(
            com.example.ui.screens.OnboardingStep.PERSONALIZE,
            com.example.ui.screens.OnboardingStep.PERMISSIONS.next()
        )
        assertEquals(null, com.example.ui.screens.OnboardingStep.PERSONALIZE.next())
        assertEquals(
            com.example.ui.screens.OnboardingStep.PERMISSIONS,
            com.example.ui.screens.OnboardingStep.PERSONALIZE.previous()
        )

        assertTrue(context.getString(R.string.oobe_start_button).isNotBlank())
        assertTrue(context.getString(R.string.oobe_replay_title).isNotBlank())
    }

    @Test
    fun `resetAllToDefaults wipes setup flag and restores fresh-install defaults`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = com.example.data.PreferencesRepository(context)
        repo.markSetupCompleted()
        repo.setElderlyReadingMode(true)
        repo.setEzanVolumePercent(55)
        repo.setThemeMode(com.example.model.ThemeMode.DARK)

        val customized = repo.getSnapshot()
        assertTrue(customized.hasCompletedSetup)
        assertTrue(customized.elderlyReadingMode)
        assertEquals(55, customized.ezanVolumePercent)
        assertEquals(com.example.model.ThemeMode.DARK, customized.themeMode)

        repo.resetAllToDefaults()

        val fresh = repo.getSnapshot()
        assertFalse("Setup must be marked incomplete after factory reset", fresh.hasCompletedSetup)
        assertFalse(fresh.elderlyReadingMode)
        assertEquals(85, fresh.ezanVolumePercent)
        assertEquals(com.example.model.ThemeMode.DYNAMIC, fresh.themeMode)
    }
}
