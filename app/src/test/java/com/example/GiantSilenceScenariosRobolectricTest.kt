package com.example

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.PowerManager
import android.view.KeyEvent
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlertPresentationMode
import com.example.alarm.AlertPresentationPolicy
import com.example.alarm.EzanStopReceiver
import com.example.alarm.PrayerAlertActivity
import com.example.alarm.PrayerNotificationHelper
import com.example.audio.ActiveEzanPlayback
import com.example.audio.EzanAudioFocusPlayer
import com.example.audio.EzanPlaybackStartResult
import com.example.audio.EzanStopReason
import com.example.data.PreferencesRepository
import com.example.model.AlertMode
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.UserPreferences
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GiantSilenceScenariosRobolectricTest {

    private lateinit var context: Application

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(context).grantPermissions(
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.USE_FULL_SCREEN_INTENT
        )
        AlertPresentationPolicy.canUseFullScreenIntentOverride = true
        val audioManager = context.getSystemService(AudioManager::class.java)!!
        audioManager.mode = AudioManager.MODE_NORMAL
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        AlertPresentationPolicy.isAppInForeground = false
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)

        // Register a deterministic short audio source in Robolectric's ShadowMediaPlayer
        val defaultUri = Uri.parse("android.resource://${context.packageName}/${R.raw.zil_billur}")
        val dataSource = DataSource.toDataSource(context, defaultUri)
        val meta = ShadowMediaPlayer.MediaInfo(4_500, 0)
        ShadowMediaPlayer.addMediaInfo(dataSource, meta)
    }

    @After
    fun tearDown() {
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)
        AlertPresentationPolicy.isAppInForeground = false
        AlertPresentationPolicy.canUseFullScreenIntentOverride = null
    }

    @Test
    fun `presentation policy matrix handles locked, active-use, in-app, disabled, denied, and silent states`() {
        // 1) Locked / screen off + enabled + permitted -> full-screen Sustur over lock screen
        assertEquals(
            AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN,
            AlertPresentationPolicy.resolve(
                playbackStarted = true,
                fullScreenSilenceEnabled = true,
                isAppInForeground = false,
                isDeviceLockedOrScreenOff = true,
                canUseFullScreenIntent = true
            )
        )

        // 2) Edge case: app was open in foreground when the screen turned off -> STILL wake lock screen!
        assertEquals(
            AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN,
            AlertPresentationPolicy.resolve(
                playbackStarted = true,
                fullScreenSilenceEnabled = true,
                isAppInForeground = true,
                isDeviceLockedOrScreenOff = true,
                canUseFullScreenIntent = true
            )
        )

        // 3) Unlocked screen outside the app + enabled + permitted -> full-screen alarm clock just like Android Clock
        assertEquals(
            AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN,
            AlertPresentationPolicy.resolve(
                playbackStarted = true,
                fullScreenSilenceEnabled = true,
                isAppInForeground = false,
                isDeviceLockedOrScreenOff = false,
                canUseFullScreenIntent = true
            )
        )

        // 4) User actively inside ezan vakti -> seamless in-app overlay (no stacked Activity)
        assertEquals(
            AlertPresentationMode.IN_APP_OVERLAY,
            AlertPresentationPolicy.resolve(
                playbackStarted = true,
                fullScreenSilenceEnabled = true,
                isAppInForeground = true,
                isDeviceLockedOrScreenOff = false,
                canUseFullScreenIntent = true
            )
        )

        // 5) Locked screen but user disabled full-screen Sustur -> graceful heads-up fallback
        assertEquals(
            AlertPresentationMode.HEADS_UP_BANNER,
            AlertPresentationPolicy.resolve(
                playbackStarted = true,
                fullScreenSilenceEnabled = false,
                isAppInForeground = false,
                isDeviceLockedOrScreenOff = true,
                canUseFullScreenIntent = true
            )
        )

        // 6) Locked screen but Android 14+ USE_FULL_SCREEN_INTENT permission denied -> graceful heads-up fallback
        assertEquals(
            AlertPresentationMode.HEADS_UP_BANNER,
            AlertPresentationPolicy.resolve(
                playbackStarted = true,
                fullScreenSilenceEnabled = true,
                isAppInForeground = false,
                isDeviceLockedOrScreenOff = true,
                canUseFullScreenIntent = false
            )
        )

        // 7) No audible playback started (vibrate/silent/call-suppressed/ringer-silent) -> NONE in every state
        for (locked in listOf(true, false)) {
            for (fg in listOf(true, false)) {
                assertEquals(
                    AlertPresentationMode.NONE,
                    AlertPresentationPolicy.resolve(
                        playbackStarted = false,
                        fullScreenSilenceEnabled = true,
                        isAppInForeground = fg,
                        isDeviceLockedOrScreenOff = locked,
                        canUseFullScreenIntent = true
                    )
                )
            }
        }
    }

    @Test
    fun `locked screen prayer alert attaches fullScreenIntent targeting PrayerAlertActivity with public visibility`() {
        setDeviceLockedAndScreenOff(screenOn = false, keyguardLocked = true)
        AlertPresentationPolicy.isAppInForeground = false

        val posted = PrayerNotificationHelper.showPrayerNotification(
            context = context,
            prayerType = PrayerType.AKSAM,
            cityName = "İstanbul",
            prayerTime = "17:42",
            config = PrayerAlertConfig(PrayerType.AKSAM, AlertMode.SOUND, soundId = "zil_billur"),
            useAlarmStream = false,
            isPreReminder = false,
            fullScreenSilenceEnabled = true
        )
        assertTrue(posted)

        val active = EzanAudioFocusPlayer.activePlayback.value
        assertNotNull("Expected activePlayback populated when sound starts", active)
        assertEquals("Akşam Vakti", active!!.title)
        assertEquals("17:42", active.timeDisplay)
        assertEquals("İstanbul", active.subtitle)

        val nm = context.getSystemService(NotificationManager::class.java)!!
        val notification = Shadows.shadowOf(nm).allNotifications.last()
        assertEquals(Notification.VISIBILITY_PUBLIC, notification.visibility)
        assertEquals(NotificationCompat.CATEGORY_ALARM, notification.category)

        assertNotNull("Locked screen MUST attach fullScreenIntent", notification.fullScreenIntent)
        val fullScreenTarget = Shadows.shadowOf(notification.fullScreenIntent).savedIntent.component?.className
        assertEquals(PrayerAlertActivity::class.java.name, fullScreenTarget)

        val contentTarget = Shadows.shadowOf(notification.contentIntent).savedIntent.component?.className
        assertEquals(PrayerAlertActivity::class.java.name, contentTarget)

        val hasSusturAction = notification.actions?.any { it.title == context.getString(R.string.notif_stop_ezan_action) } == true
        assertTrue("Notification must include one-tap Sustur action", hasSusturAction)
    }

    @Test
    fun `unlocked external app prayer alert launches full-screen alarm clock activity and attaches fullScreenIntent`() {
        setDeviceLockedAndScreenOff(screenOn = true, keyguardLocked = false)
        AlertPresentationPolicy.isAppInForeground = false

        val posted = PrayerNotificationHelper.showPrayerNotification(
            context = context,
            prayerType = PrayerType.OGLE,
            cityName = "Ankara",
            prayerTime = "12:55",
            config = PrayerAlertConfig(PrayerType.OGLE, AlertMode.SOUND, soundId = "zil_billur"),
            useAlarmStream = false,
            isPreReminder = false,
            fullScreenSilenceEnabled = true
        )
        assertTrue(posted)
        assertNotNull(EzanAudioFocusPlayer.activePlayback.value)

        val nm = context.getSystemService(NotificationManager::class.java)!!
        val notification = Shadows.shadowOf(nm).allNotifications.last()
        assertNotNull("Unlocked alarm clock mode MUST attach fullScreenIntent", notification.fullScreenIntent)
        val fullScreenTarget = Shadows.shadowOf(notification.fullScreenIntent).savedIntent.component?.className
        assertEquals(PrayerAlertActivity::class.java.name, fullScreenTarget)

        val launchedIntent = Shadows.shadowOf(context as Application).nextStartedActivity
        assertNotNull("Unlocked alarm clock mode MUST launch PrayerAlertActivity directly", launchedIntent)
        assertEquals(PrayerAlertActivity::class.java.name, launchedIntent.component?.className)

        // Tapping anywhere on the notification also opens the giant Sustur screen cleanly
        val contentTarget = Shadows.shadowOf(notification.contentIntent).savedIntent.component?.className
        assertEquals(PrayerAlertActivity::class.java.name, contentTarget)

        val hasSusturAction = notification.actions?.any { it.title == context.getString(R.string.notif_stop_ezan_action) } == true
        assertTrue(hasSusturAction)
    }

    @Test
    fun `in-app foreground playback drives in-app overlay without firing redundant fullScreenIntent`() {
        setDeviceLockedAndScreenOff(screenOn = true, keyguardLocked = false)
        AlertPresentationPolicy.isAppInForeground = true

        val posted = PrayerNotificationHelper.showPrayerNotification(
            context = context,
            prayerType = PrayerType.IKINDI,
            cityName = "İzmir",
            prayerTime = "15:28",
            config = PrayerAlertConfig(PrayerType.IKINDI, AlertMode.SOUND, soundId = "zil_billur"),
            useAlarmStream = false,
            isPreReminder = false,
            fullScreenSilenceEnabled = true
        )
        assertTrue(posted)
        assertNotNull("In-app overlay observes activePlayback StateFlow", EzanAudioFocusPlayer.activePlayback.value)

        val nm = context.getSystemService(NotificationManager::class.java)!!
        val notification = Shadows.shadowOf(nm).allNotifications.last()
        assertNull("In-app foreground must NOT launch a second full-screen Activity", notification.fullScreenIntent)
    }

    @Test
    fun `active phone call, vibrate-only mode, disabled setting, and silent ringer suppress full-screen hijack`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        val am = context.getSystemService(AudioManager::class.java)!!
        setDeviceLockedAndScreenOff(screenOn = false, keyguardLocked = true)

        // 1) Active cellular call -> suppress audio & NEVER show full-screen Sustur
        am.mode = AudioManager.MODE_IN_CALL
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.AKSAM,
                cityName = "İstanbul",
                prayerTime = "17:42",
                config = PrayerAlertConfig(PrayerType.AKSAM, AlertMode.SOUND, soundId = "zil_billur"),
                useAlarmStream = false,
                isPreReminder = false,
                pauseDuringCall = true,
                fullScreenSilenceEnabled = true
            )
        )
        assertNull(EzanAudioFocusPlayer.activePlayback.value)
        val callNotif = Shadows.shadowOf(nm).allNotifications.last()
        assertNull("Call in progress must NEVER attach fullScreenIntent", callNotif.fullScreenIntent)
        assertTrue(callNotif.actions.isNullOrEmpty())
        am.mode = AudioManager.MODE_NORMAL

        // 2) Vibrate-only prayer mode -> no giant Sustur screen, tap opens MainActivity
        nm.cancelAll()
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.IKINDI,
                cityName = "İstanbul",
                prayerTime = "15:20",
                config = PrayerAlertConfig(PrayerType.IKINDI, AlertMode.VIBRATE),
                useAlarmStream = false,
                isPreReminder = false,
                fullScreenSilenceEnabled = true
            )
        )
        assertNull(EzanAudioFocusPlayer.activePlayback.value)
        val vibrateNotif = Shadows.shadowOf(nm).allNotifications.last()
        assertNull(vibrateNotif.fullScreenIntent)
        assertEquals(
            MainActivity::class.java.name,
            Shadows.shadowOf(vibrateNotif.contentIntent).savedIntent.component?.className
        )

        // 3) Phone ringer on SILENT with useAlarmStream = false -> no silent playback, no giant screen
        nm.cancelAll()
        am.ringerMode = AudioManager.RINGER_MODE_SILENT
        val silentUri = Uri.parse("android.resource://${context.packageName}/${R.raw.zil_billur}")
        assertEquals(
            EzanPlaybackStartResult.SUPPRESSED_RINGER_SILENT,
            EzanAudioFocusPlayer.play(context, silentUri, useAlarmStream = false)
        )
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.YATSI,
                cityName = "İstanbul",
                prayerTime = "19:10",
                config = PrayerAlertConfig(PrayerType.YATSI, AlertMode.SOUND, soundId = "zil_billur"),
                useAlarmStream = false,
                isPreReminder = false,
                fullScreenSilenceEnabled = true
            )
        )
        assertNull(EzanAudioFocusPlayer.activePlayback.value)
        assertNull(Shadows.shadowOf(nm).allNotifications.last().fullScreenIntent)

        // 4) Phone ringer on SILENT but user explicitly enabled useAlarmStream = true -> rings + wakes lock screen!
        nm.cancelAll()
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.IMSAK,
                cityName = "İstanbul",
                prayerTime = "05:30",
                config = PrayerAlertConfig(PrayerType.IMSAK, AlertMode.SOUND, soundId = "zil_billur"),
                useAlarmStream = true,
                isPreReminder = false,
                isSahurAlarm = true,
                reminderMinutes = 45,
                fullScreenSilenceEnabled = true
            )
        )
        assertEquals("Sahur Vakti", EzanAudioFocusPlayer.activePlayback.value?.title)
        assertNotNull(Shadows.shadowOf(nm).allNotifications.last().fullScreenIntent)
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL

        // 5) User disabled fullScreenSilenceEnabled -> no fullScreenIntent even on locked screen
        nm.cancelAll()
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.OGLE,
                cityName = "İstanbul",
                prayerTime = "12:55",
                config = PrayerAlertConfig(PrayerType.OGLE, AlertMode.SOUND, soundId = "zil_billur"),
                useAlarmStream = false,
                isPreReminder = false,
                fullScreenSilenceEnabled = false
            )
        )
        assertNull(Shadows.shadowOf(nm).allNotifications.last().fullScreenIntent)
        assertNotNull(EzanAudioFocusPlayer.activePlayback.value)

        // 6) Android 14+ system revoked USE_FULL_SCREEN_INTENT -> graceful heads-up fallback (no crash, no FSI)
        nm.cancelAll()
        AlertPresentationPolicy.canUseFullScreenIntentOverride = false
        assertFalse(AlertPresentationPolicy.canUseFullScreenIntent(context))
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.AKSAM,
                cityName = "İstanbul",
                prayerTime = "17:42",
                config = PrayerAlertConfig(PrayerType.AKSAM, AlertMode.SOUND, soundId = "zil_billur"),
                useAlarmStream = false,
                isPreReminder = false,
                fullScreenSilenceEnabled = true
            )
        )
        val fallbackNotif = Shadows.shadowOf(nm).allNotifications.last()
        assertNull("Revoked FSI permission must fall back to heads-up banner", fallbackNotif.fullScreenIntent)
        assertEquals(
            PrayerAlertActivity::class.java.name,
            Shadows.shadowOf(fallbackNotif.contentIntent).savedIntent.component?.className
        )
        AlertPresentationPolicy.canUseFullScreenIntentOverride = true
    }

    @Test
    fun `explicit silence cancels notification while natural completion and call loss preserve it`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        setDeviceLockedAndScreenOff(screenOn = false, keyguardLocked = true)

        // 1) Explicit user silence (USER_BUTTON, VOLUME_KEY, FLIP_FACE_DOWN) cancels notification
        for (reason in listOf(
            EzanStopReason.USER_BUTTON,
            EzanStopReason.VOLUME_KEY,
            EzanStopReason.FLIP_FACE_DOWN
        )) {
            nm.cancelAll()
            assertTrue(
                PrayerNotificationHelper.showPrayerNotification(
                    context = context,
                    prayerType = PrayerType.AKSAM,
                    cityName = "İstanbul",
                    prayerTime = "17:42",
                    config = PrayerAlertConfig(PrayerType.AKSAM, AlertMode.SOUND, soundId = "zil_billur"),
                    useAlarmStream = false,
                    isPreReminder = false
                )
            )
            assertEquals(1, Shadows.shadowOf(nm).allNotifications.size)
            EzanAudioFocusPlayer.stop(reason)
            assertNull(EzanAudioFocusPlayer.activePlayback.value)
            assertEquals(reason, EzanAudioFocusPlayer.lastStopReason.value)
            assertEquals(
                "Notification should be dismissed immediately on $reason",
                0,
                Shadows.shadowOf(nm).allNotifications.size
            )
        }

        // 2) Natural completion clears activePlayback, stamps completion window, and preserves silent notification
        nm.cancelAll()
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.AKSAM,
                cityName = "İstanbul",
                prayerTime = "17:42",
                config = PrayerAlertConfig(PrayerType.AKSAM, AlertMode.SOUND, soundId = "zil_billur"),
                useAlarmStream = false,
                isPreReminder = false
            )
        )
        EzanAudioFocusPlayer.stop(EzanStopReason.COMPLETED_NATURALLY)
        assertNull(EzanAudioFocusPlayer.activePlayback.value)
        assertEquals(EzanStopReason.COMPLETED_NATURALLY, EzanAudioFocusPlayer.lastStopReason.value)
        assertTrue(EzanAudioFocusPlayer.wasCompletedNaturallyWithin(2_500L))
        assertEquals(
            "Silent notification must stay in shade after natural completion",
            1,
            Shadows.shadowOf(nm).allNotifications.size
        )

        // 3) Phone call / focus loss preserves notification as well
        nm.cancelAll()
        assertTrue(
            PrayerNotificationHelper.showPrayerNotification(
                context = context,
                prayerType = PrayerType.AKSAM,
                cityName = "İstanbul",
                prayerTime = "17:42",
                config = PrayerAlertConfig(PrayerType.AKSAM, AlertMode.SOUND, soundId = "zil_billur"),
                useAlarmStream = false,
                isPreReminder = false
            )
        )
        EzanAudioFocusPlayer.stop(EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS)
        assertEquals(EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS, EzanAudioFocusPlayer.lastStopReason.value)
        assertEquals(1, Shadows.shadowOf(nm).allNotifications.size)

        // 4) Settings preview (playbackInfo == null) plays audio without setting activePlayback overlay
        val previewUri = Uri.parse("android.resource://${context.packageName}/${R.raw.zil_billur}")
        val res = EzanAudioFocusPlayer.play(context, previewUri, useAlarmStream = false, playbackInfo = null)
        assertEquals(EzanPlaybackStartResult.STARTED, res)
        assertTrue(EzanAudioFocusPlayer.isPlaying.value)
        assertNull("Settings preview must NOT trigger giant Sustur overlay", EzanAudioFocusPlayer.activePlayback.value)
    }

    @Test
    fun `PrayerAlertActivity handles volume silence, disabled volume key, singleTop newIntent, and stale taps`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        runBlocking {
            PreferencesRepository(context).setAnimationLevel(com.example.model.AnimationLevel.OFF)
        }

        // 1) Active playback + volume key enabled -> KEYCODE_VOLUME_DOWN silences, cancels notif, and finishes
        val livePlayback = ActiveEzanPlayback(
            prayerType = PrayerType.AKSAM,
            title = "Akşam Vakti",
            subtitle = "İstanbul",
            timeDisplay = "17:42",
            soundLabel = "Billur",
            notificationId = 40,
            silenceOnFlipEnabled = true,
            silenceOnVolumeKeyEnabled = true
        )
        nm.notify(40, NotificationCompat.Builder(context, "test").setSmallIcon(R.drawable.ic_notification_gun).build())
        EzanAudioFocusPlayer.simulatePlaybackForTest(
            silenceOnFlip = true,
            silenceOnVolumeKey = true,
            playbackInfo = livePlayback,
            context = context
        )

        val launchIntent = PrayerAlertActivity.buildLaunchIntent(context, livePlayback)
        val parsed = PrayerAlertActivity.parseFallbackPlayback(launchIntent)
        assertEquals("Akşam Vakti", parsed?.title)
        assertEquals("17:42", parsed?.timeDisplay)
        assertEquals(40, parsed?.notificationId)

        val controller = Robolectric.buildActivity(PrayerAlertActivity::class.java, launchIntent).create()
        val activity = controller.get()
        assertFalse(activity.isFinishing)

        // SingleTop onNewIntent updates cleanly without crashing
        val updatedPlayback = livePlayback.copy(prayerType = PrayerType.YATSI, title = "Yatsı Vakti", timeDisplay = "19:15")
        controller.newIntent(PrayerAlertActivity.buildLaunchIntent(context, updatedPlayback))
        assertEquals("Yatsı Vakti", PrayerAlertActivity.parseFallbackPlayback(activity.intent)?.title)

        // Pressing physical Volume Down stops audio with VOLUME_KEY, clears screen-on flag, cancels notif, and finishes
        assertTrue(activity.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN)))
        assertFalse(EzanAudioFocusPlayer.isPlaying.value)
        assertEquals(EzanStopReason.VOLUME_KEY, EzanAudioFocusPlayer.lastStopReason.value)
        assertEquals(0, activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        assertEquals(0, Shadows.shadowOf(nm).allNotifications.size)
        assertTrue(activity.isFinishing)
        controller.destroy()

        // 2) Volume key silence disabled -> pressing Volume Down does NOT silence or close
        val noVolPlayback = livePlayback.copy(silenceOnVolumeKeyEnabled = false)
        EzanAudioFocusPlayer.simulatePlaybackForTest(
            silenceOnFlip = false,
            silenceOnVolumeKey = false,
            playbackInfo = noVolPlayback,
            context = context
        )
        val controllerNoVol = Robolectric.buildActivity(
            PrayerAlertActivity::class.java,
            PrayerAlertActivity.buildLaunchIntent(context, noVolPlayback)
        ).create()
        val activityNoVol = controllerNoVol.get()
        activityNoVol.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
        assertTrue("Playback must continue when volume-key silence is disabled", EzanAudioFocusPlayer.isPlaying.value)
        assertFalse(activityNoVol.isFinishing)
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)
        controllerNoVol.destroy()

        // 3) Stale tap when no playback is active -> redirects to MainActivity and finishes immediately
        val staleController = Robolectric.buildActivity(
            PrayerAlertActivity::class.java,
            PrayerAlertActivity.buildLaunchIntent(context, livePlayback)
        ).create()
        val staleActivity = staleController.get()
        assertTrue("Stale launch with no active playback must finish immediately", staleActivity.isFinishing)
        val redirectedIntent = Shadows.shadowOf(staleActivity).nextStartedActivity
        assertNotNull("Stale notification tap should redirect cleanly to MainActivity", redirectedIntent)
        assertEquals(MainActivity::class.java.name, redirectedIntent.component?.className)
        staleController.destroy()
    }

    @Test
    fun `EzanStopReceiver stops playback with USER_BUTTON and cancels notification`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        val playback = ActiveEzanPlayback(
            prayerType = PrayerType.IMSAK,
            title = "İmsak Vakti",
            subtitle = "Bursa",
            timeDisplay = "06:15",
            soundLabel = "Huzur",
            notificationId = 10
        )
        nm.notify(10, NotificationCompat.Builder(context, "test").setSmallIcon(R.drawable.ic_notification_gun).build())
        EzanAudioFocusPlayer.simulatePlaybackForTest(playbackInfo = playback, context = context)

        val receiver = EzanStopReceiver()
        val stopIntent = Intent(context, EzanStopReceiver::class.java).apply {
            action = EzanStopReceiver.ACTION_STOP_EZAN
            putExtra(EzanStopReceiver.EXTRA_NOTIFICATION_ID, 10)
        }
        receiver.onReceive(context, stopIntent)

        assertFalse(EzanAudioFocusPlayer.isPlaying.value)
        assertEquals(EzanStopReason.USER_BUTTON, EzanAudioFocusPlayer.lastStopReason.value)
        assertEquals(0, Shadows.shadowOf(nm).allNotifications.size)
    }

    @Test
    fun `silence screen titles and fullScreenSilenceEnabled preference persist and reset properly`() = runBlocking {
        assertEquals(
            "Sahur Vakti",
            PrayerNotificationHelper.buildSilenceScreenTitle(PrayerType.IMSAK, true, 45, false, true, false)
        )
        assertEquals(
            "Cuma Vakti",
            PrayerNotificationHelper.buildSilenceScreenTitle(PrayerType.OGLE, true, 30, true, false, false)
        )
        assertEquals(
            "Akşama 15 dk",
            PrayerNotificationHelper.buildSilenceScreenTitle(PrayerType.AKSAM, true, 15, false, false, false)
        )
        assertEquals(
            "Akşam Vakti",
            PrayerNotificationHelper.buildSilenceScreenTitle(PrayerType.AKSAM, false, 0, false, false, false)
        )

        assertTrue(UserPreferences().fullScreenSilenceEnabled)
        val repo = PreferencesRepository(context)
        repo.setFullScreenSilenceEnabled(false)
        assertFalse(repo.getSnapshot().fullScreenSilenceEnabled)
        repo.resetAllToDefaults()
        assertTrue(repo.getSnapshot().fullScreenSilenceEnabled)
    }

    private fun setDeviceLockedAndScreenOff(screenOn: Boolean, keyguardLocked: Boolean) {
        val pm = context.getSystemService(PowerManager::class.java)!!
        val km = context.getSystemService(KeyguardManager::class.java)!!
        Shadows.shadowOf(pm).setIsInteractive(screenOn)
        Shadows.shadowOf(km).setInRestrictedInputMode(keyguardLocked)
    }
}
