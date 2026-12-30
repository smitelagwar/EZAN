package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlertPresentationPolicy
import com.example.alarm.PrayerNotificationHelper
import com.example.audio.EzanAudioFocusPlayer
import com.example.audio.EzanPlaybackStartResult
import com.example.audio.EzanStopReason
import com.example.model.AlertMode
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.ui.components.FluidNavItem
import com.example.ui.components.VakitFluidBottomNavBar
import com.example.ui.theme.VakitTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlertAuditAndFluidNavRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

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

        val audioManager = context.getSystemService(AudioManager::class.java)!!
        audioManager.mode = AudioManager.MODE_NORMAL
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        Shadows.shadowOf(audioManager).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)

        // Register built-in sound sources for ShadowMediaPlayer
        listOf(R.raw.zil_billur, R.raw.zil_bronz, R.raw.zil_huzur).forEach { rawRes ->
            val uri = Uri.parse("android.resource://${context.packageName}/$rawRes")
            ShadowMediaPlayer.addMediaInfo(
                DataSource.toDataSource(context, uri),
                ShadowMediaPlayer.MediaInfo(4_500, 0)
            )
        }
    }

    @After
    fun tearDown() {
        EzanAudioFocusPlayer.stop(EzanStopReason.REPLACED_OR_RESET)
        AlertPresentationPolicy.isAppInForeground = false
        AlertPresentationPolicy.canUseFullScreenIntentOverride = null
    }

    @Test
    fun `pauseDuringCall does NOT suppress ezan or notification when NOT on a call even if background audio focus is denied`() {
        val audioManager = context.getSystemService(AudioManager::class.java)!!
        audioManager.mode = AudioManager.MODE_NORMAL
        // Simulate Android 12+/MIUI/HyperOS denying background BroadcastReceiver audio focus
        Shadows.shadowOf(audioManager).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)

        val config = PrayerAlertConfig(
            prayerType = PrayerType.OGLE,
            alertMode = AlertMode.SOUND,
            soundId = "zil_billur"
        )

        val postedOk = PrayerNotificationHelper.showPrayerNotification(
            context = context,
            prayerType = PrayerType.OGLE,
            cityName = "İstanbul",
            prayerTime = "13:15",
            config = config,
            useAlarmStream = false,
            isPreReminder = false,
            pauseDuringCall = true
        )

        assertTrue("Notification must be posted when not on a call", postedOk)
        assertTrue("Audio must play when not on a call even if focus request returns FAILED", EzanAudioFocusPlayer.isPlaying.value)

        val nm = context.getSystemService(NotificationManager::class.java)!!
        val posted = Shadows.shadowOf(nm).allNotifications.lastOrNull()
        assertNotNull("Expected posted notification", posted)
        assertTrue(
            "Should NOT route to silent channel when no call is active",
            posted!!.channelId != "vakit_channel_silent_v2"
        )
    }

    @Test
    fun `MODE_COMMUNICATION_REDIRECT does not falsely trigger call suppression`() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val audioManager = context.getSystemService(AudioManager::class.java)!!
        audioManager.mode = AudioManager.MODE_COMMUNICATION_REDIRECT

        val uri = Uri.parse("android.resource://${context.packageName}/${R.raw.zil_billur}")
        val startResult = EzanAudioFocusPlayer.play(
            context = context,
            soundUri = uri,
            useAlarmStream = false,
            pauseDuringCall = true
        )

        assertEquals(
            "Bluetooth/communication redirect audio mode must not falsely suppress ezan",
            EzanPlaybackStartResult.STARTED,
            startResult
        )
    }

    @Test
    fun `AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK does not abort ezan playback`() {
        val uri = Uri.parse("android.resource://${context.packageName}/${R.raw.zil_billur}")
        val startResult = EzanAudioFocusPlayer.play(
            context = context,
            soundUri = uri,
            useAlarmStream = false,
            pauseDuringCall = true
        )
        assertEquals(EzanPlaybackStartResult.STARTED, startResult)
        assertTrue(EzanAudioFocusPlayer.isPlaying.value)

        // Short notification ping / ducking event must not kill playback
        EzanAudioFocusPlayer.onAudioFocusChangeForTest(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue("Incoming chat ping (CAN_DUCK) must not stop ezan", EzanAudioFocusPlayer.isPlaying.value)

        // Genuine transient loss (e.g. incoming call ring) still pauses when pauseDuringCall = true
        EzanAudioFocusPlayer.onAudioFocusChangeForTest(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse("Transient call focus loss must stop ezan", EzanAudioFocusPlayer.isPlaying.value)
    }

    @Test
    fun `genuine MODE_IN_CALL still pauses audio and posts visible default-importance silent notification`() {
        val audioManager = context.getSystemService(AudioManager::class.java)!!
        audioManager.mode = AudioManager.MODE_IN_CALL

        val config = PrayerAlertConfig(
            prayerType = PrayerType.IKINDI,
            alertMode = AlertMode.SOUND,
            soundId = "zil_billur"
        )

        val postedOk = PrayerNotificationHelper.showPrayerNotification(
            context = context,
            prayerType = PrayerType.IKINDI,
            cityName = "Ankara",
            prayerTime = "16:30",
            config = config,
            useAlarmStream = false,
            isPreReminder = false,
            pauseDuringCall = true
        )

        assertTrue("Visual notification must still be posted during a call", postedOk)
        assertFalse("Audio must remain suppressed during active call", EzanAudioFocusPlayer.isPlaying.value)

        val nm = context.getSystemService(NotificationManager::class.java)!!
        val silentChannel = nm.getNotificationChannel("vakit_channel_silent_v2")
        assertNotNull("Silent channel v2 must exist", silentChannel)
        assertEquals(
            "Silent channel must use IMPORTANCE_DEFAULT so MIUI/HyperOS does not bury call-paused notifications",
            NotificationManager.IMPORTANCE_DEFAULT,
            silentChannel!!.importance
        )
        assertEquals(null, silentChannel.sound)
        assertFalse(silentChannel.shouldVibrate())

        val posted = Shadows.shadowOf(nm).allNotifications.lastOrNull()
        assertNotNull(posted)
        assertEquals("vakit_channel_silent_v2", posted!!.channelId)
        assertEquals(NotificationCompat.PRIORITY_DEFAULT, posted.priority)
        assertTrue(
            "Notification body should mention call pause",
            posted.extras.getString(Notification.EXTRA_TEXT).orEmpty()
                .contains(context.getString(R.string.notif_call_paused_suffix))
        )
    }

    @Test
    fun `broken customRingtoneUri falls back automatically to built-in sound`() {
        val brokenUri = "content://com.invalid.provider/missing_ringtone_999"
        val config = PrayerAlertConfig(
            prayerType = PrayerType.AKSAM,
            alertMode = AlertMode.SOUND,
            soundId = "zil_billur",
            customRingtoneUri = brokenUri
        )

        // Force MediaPlayer failure for the invalid custom URI
        ShadowMediaPlayer.addException(
            DataSource.toDataSource(context, Uri.parse(brokenUri)),
            java.io.IOException("Missing custom ringtone file")
        )

        val postedOk = PrayerNotificationHelper.showPrayerNotification(
            context = context,
            prayerType = PrayerType.AKSAM,
            cityName = "İzmir",
            prayerTime = "19:45",
            config = config,
            useAlarmStream = false,
            isPreReminder = false,
            pauseDuringCall = true
        )

        assertTrue("Notification must be posted", postedOk)
        assertTrue("Playback should fall back to built-in sound when custom URI fails", EzanAudioFocusPlayer.isPlaying.value)
    }

    @Test
    fun `unchanged sticky VOLUME_CHANGED_ACTION does not self-kill ezan playback`() {
        val audioManager = context.getSystemService(AudioManager::class.java)!!
        val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val uri = Uri.parse("android.resource://${context.packageName}/${R.raw.zil_billur}")

        val startResult = EzanAudioFocusPlayer.play(
            context = context,
            soundUri = uri,
            useAlarmStream = false,
            silenceOnVolumeKey = true
        )
        assertEquals(EzanPlaybackStartResult.STARTED, startResult)
        assertTrue(EzanAudioFocusPlayer.isPlaying.value)

        // Broadcast a sticky/unchanged volume event (volume did NOT change from initial value)
        context.sendBroadcast(
            Intent("android.media.VOLUME_CHANGED_ACTION").apply {
                putExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", AudioManager.STREAM_MUSIC)
                putExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", currentVol)
            }
        )
        Shadows.shadowOf(context.mainLooper).idle()

        assertTrue("Unchanged sticky volume broadcast must NOT stop active ezan", EzanAudioFocusPlayer.isPlaying.value)
    }

    @Test
    fun `VakitFluidBottomNavBar supports quick tap and long-press drag title scrubbing`() {
        var selectedIdx by mutableIntStateOf(0)
        val items = listOf(
            FluidNavItem("vakitler", "Vakitler", R.drawable.ic_vakit_nav_prayers),
            FluidNavItem("imsakiye", "İmsakiye", R.drawable.ic_vakit_nav_calendar),
            FluidNavItem("qibla", "Kıble", R.drawable.ic_vakit_nav_qibla),
            FluidNavItem("settings", "Ayarlar", R.drawable.ic_vakit_nav_settings)
        )

        composeRule.setContent {
            VakitTheme(darkTheme = true) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    VakitFluidBottomNavBar(
                        items = items,
                        selectedIndex = selectedIdx,
                        onSelect = { selectedIdx = it }
                    )
                }
            }
        }

        // All 4 tabs render
        composeRule.onNodeWithTag("nav_vakitler").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_imsakiye").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_qibla").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_settings").assertIsDisplayed()

        // 1) Quick tap on Kıble tab selects index 2
        composeRule.onNodeWithTag("nav_qibla").performClick()
        composeRule.waitForIdle()
        assertEquals(2, selectedIdx)

        // 2) Long-press on tab 0 and drag across to tab 3 ("Ayarlar")
        composeRule.onNodeWithTag("vakit_fluid_bottom_nav").performTouchInput {
            val startX = left + width * 0.12f
            val endX = left + width * 0.88f
            val centerY = center.y
            down(Offset(startX, centerY))
            advanceEventTime(220L)
            moveTo(Offset(left + width * 0.40f, centerY))
            advanceEventTime(50L)
            moveTo(Offset(endX, centerY))
            advanceEventTime(50L)
        }
        composeRule.waitForIdle()
        // While finger is held and dragging, the floating magnified title pill must be visible
        composeRule.onNodeWithTag("fluid_nav_floating_title").assertIsDisplayed()

        // Release finger -> commits tab 3 ("Ayarlar")
        composeRule.onNodeWithTag("vakit_fluid_bottom_nav").performTouchInput {
            up()
        }
        composeRule.waitForIdle()
        assertEquals(3, selectedIdx)
    }
}
