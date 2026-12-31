package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.example.audio.ActiveEzanPlayback
import com.example.model.AnimationLevel
import com.example.model.PrayerType
import com.example.ui.components.ActivePlaybackSilenceOverlay
import com.example.ui.components.GiantSilenceScreenContent
import com.example.ui.theme.VakitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GiantSilenceUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `giant Sustur screen displays prayer title, time, and silences on single tap`() {
        var silenceCalls = 0
        val playback = ActiveEzanPlayback(
            prayerType = PrayerType.AKSAM,
            title = "Akşam Vakti",
            subtitle = "İstanbul",
            timeDisplay = "17:42",
            soundLabel = "Billur",
            notificationId = 40,
            silenceOnFlipEnabled = true,
            silenceOnVolumeKeyEnabled = true
        )

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = true,
                animationLevel = AnimationLevel.OFF
            ) {
                GiantSilenceScreenContent(
                    playback = playback,
                    isCompletedNaturally = false,
                    onSilence = { silenceCalls += 1 }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("giant_silence_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("giant_silence_title").assertIsDisplayed().assertTextEquals("Akşam Vakti")
        composeTestRule.onNodeWithTag("giant_silence_time").assertIsDisplayed().assertTextEquals("17:42")
        composeTestRule.onNodeWithText("İstanbul · Billur").assertIsDisplayed()
        composeTestRule.onNodeWithTag("giant_silence_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Single tap on giant Sustur button must fire onSilence immediately", 1, silenceCalls)
    }

    @Test
    fun `in-app ActivePlaybackSilenceOverlay appears while playing and disappears immediately when silenced`() {
        var currentPlayback by mutableStateOf<ActiveEzanPlayback?>(
            ActiveEzanPlayback(
                prayerType = PrayerType.IMSAK,
                title = "Sahur Vakti",
                subtitle = "Ankara",
                timeDisplay = "04:55",
                soundLabel = "Uyandırma",
                notificationId = 9802,
                isSahurAlarm = true
            )
        )
        var silenced = false

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = false,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                ActivePlaybackSilenceOverlay(
                    activePlayback = currentPlayback,
                    onSilence = {
                        silenced = true
                        currentPlayback = null
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("giant_silence_title").assertIsDisplayed().assertTextEquals("Sahur Vakti")
        composeTestRule.onNodeWithTag("giant_silence_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue(silenced)
        composeTestRule.onNodeWithTag("giant_silence_button").assertDoesNotExist()
    }

    @Test
    fun `natural completion state displays green Tamamlandi button cleanly`() {
        val playback = ActiveEzanPlayback(
            prayerType = PrayerType.OGLE,
            title = "Öğle Vakti",
            subtitle = "İzmir",
            timeDisplay = "13:02",
            soundLabel = "Huzur",
            notificationId = 20
        )

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                GiantSilenceScreenContent(
                    playback = playback,
                    isCompletedNaturally = true,
                    onSilence = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Tamamlandı").assertIsDisplayed()
    }

    @Test
    fun `hardware volume steps round-trip 1-to-1 across 3, 5, 7, 10, 15, and 25 step phones`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val realNotifSteps = com.example.audio.EzanAudioFocusPlayer.getHardwareVolumeStepCount(context, useAlarmStream = false)
        val realAlarmSteps = com.example.audio.EzanAudioFocusPlayer.getHardwareVolumeStepCount(context, useAlarmStream = true)
        assertTrue("Notification stream should report >= 1 hardware step", realNotifSteps >= 1)
        assertTrue("Alarm stream should report >= 1 hardware step", realAlarmSteps >= 1)

        for (maxSteps in listOf(3, 5, 7, 10, 15, 25)) {
            for (step in 1..maxSteps) {
                val pct = com.example.audio.EzanAudioFocusPlayer.hardwareStepToPercent(step, maxSteps)
                assertTrue("Percent $pct must be within 1..100", pct in 1..100)
                val restored = com.example.audio.EzanAudioFocusPlayer.percentToHardwareStep(pct, maxSteps)
                assertEquals("Step $step/$maxSteps must round-trip cleanly", step, restored)
            }
        }
    }

    @Test
    fun `VakitHardwareVolumeBar adapts to exact device step counts and steps cleanly on plus and minus`() {
        // Test on a 3-step phone AND a 10-step phone
        var volumePercent by mutableStateOf(
            com.example.audio.EzanAudioFocusPlayer.hardwareStepToPercent(2, 3)
        )
        var maxSteps by mutableStateOf(3)

        composeTestRule.setContent {
            VakitTheme(darkTheme = true, animationLevel = AnimationLevel.OFF) {
                com.example.ui.components.VakitHardwareVolumeBar(
                    title = "Ses Seviyesi",
                    volumePercent = volumePercent,
                    maxSteps = maxSteps,
                    onChangeVolumePercent = { volumePercent = it },
                    forceObsidianDark = true
                )
            }
        }
        composeTestRule.waitForIdle()

        // Minimalist horizontal HUD capsule omits visible "2 / 3" clutter while keeping exact state semantics
        composeTestRule.onNodeWithTag("hardware_volume_step_label").assertDoesNotExist()
        composeTestRule.onNodeWithTag("hardware_volume_bar").assertIsDisplayed()
        assertEquals(2, com.example.audio.EzanAudioFocusPlayer.percentToHardwareStep(volumePercent, 3))

        // Slide to full (1.0f) -> jumps straight to 3 / 3 (100%)
        composeTestRule.onNodeWithTag("hardware_volume_bar")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.0f) }
        composeTestRule.waitForIdle()
        assertEquals(3, com.example.audio.EzanAudioFocusPlayer.percentToHardwareStep(volumePercent, 3))
        assertEquals(100, volumePercent)

        // Slide to minimum (0.0f) -> steps cleanly to 1 / 3
        composeTestRule.onNodeWithTag("hardware_volume_bar")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.0f) }
        composeTestRule.waitForIdle()
        assertEquals(1, com.example.audio.EzanAudioFocusPlayer.percentToHardwareStep(volumePercent, 3))

        // Switch to a 10-step phone and slide to step 9 (normalized 8/9) -> 90%
        maxSteps = 10
        volumePercent = com.example.audio.EzanAudioFocusPlayer.hardwareStepToPercent(8, 10)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hardware_volume_bar")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(8f / 9f) }
        composeTestRule.waitForIdle()
        assertEquals(9, com.example.audio.EzanAudioFocusPlayer.percentToHardwareStep(volumePercent, 10))
        assertEquals(90, volumePercent)
    }
}
