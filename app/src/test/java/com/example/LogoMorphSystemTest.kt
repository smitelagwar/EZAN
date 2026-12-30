package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.model.AnimationLevel
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.branding.logo_morph.LogoPaths
import com.example.ui.branding.logo_morph.LogoStageTheme
import com.example.ui.branding.logo_morph.OnboardingFinaleOverlay
import com.example.ui.branding.logo_morph.OnboardingFinaleTimeline
import com.example.ui.branding.logo_morph.PathMorphEngine
import com.example.ui.branding.logo_morph.computeResponsiveLogoSize
import com.example.ui.screens.OnboardingWizardScreen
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
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class LogoMorphSystemTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `icon catalog matches exact 8-icon transition order, part counts, and optical offsets`() {
        val seq = LogoPaths.orderedSequence
        assertEquals(8, seq.size)
        assertEquals(
            listOf("#09", "#27", "#16", "#01", "#29", "#03", "#13", "#26"),
            seq.map { it.id }
        )
        // Only #13 (index 6) is 3-part with Slot C crescent; all other 7 icons are 2-part
        seq.forEachIndexed { idx, icon ->
            if (idx == LogoPaths.INDEX_HILAL_CORE) {
                assertEquals(3, icon.partCount)
                assertNotNull(icon.slotCPathData)
            } else {
                assertEquals(2, icon.partCount)
                assertNull(icon.slotCPathData)
            }
        }
        assertEquals(-0.5f, LogoPaths.STEP_6_YUKSELEN_MINARE.opticalDx, 1e-4f)
        assertEquals(1f, LogoPaths.STEP_6_YUKSELEN_MINARE.opticalDy, 1e-4f)
        assertEquals(-1f, LogoPaths.STEP_8_OFFICIAL_LOGO.opticalDx, 1e-4f)
        assertEquals(0f, LogoPaths.STEP_8_OFFICIAL_LOGO.opticalDy, 1e-4f)
    }

    @Test
    fun `all 8 icons resample to N points with strictly clockwise winding and optimal cyclic alignment`() {
        for (n in listOf(32, 64, 96)) {
            val seq = PathMorphEngine.getOrCreateSequence(n)
            assertEquals(n, seq.sampleCount)
            assertEquals(8, seq.canonicalSlotAPoints.size)
            assertEquals(8, seq.canonicalSlotBPoints.size)
            assertEquals(8, seq.transitions.size)

            // Every slot of every icon must have exact N vertices, valid bounds, and CW area > 0
            for (i in 0 until 8) {
                val ptsA = seq.canonicalSlotAPoints[i]
                val ptsB = seq.canonicalSlotBPoints[i]
                assertEquals(n * 2, ptsA.size)
                assertEquals(n * 2, ptsB.size)

                val areaA = PathMorphEngine.computeSignedArea(ptsA)
                val areaB = PathMorphEngine.computeSignedArea(ptsB)
                assertTrue("Icon #$i Slot A must be clockwise (area > 0), got $areaA", areaA > 10f)
                assertTrue("Icon #$i Slot B must be clockwise (area > 0), got $areaB", areaB > 10f)

                for (v in ptsA) assertTrue("Finite coordinate in Slot A", v.isFinite() && v in 0f..100f)
                for (v in ptsB) assertTrue("Finite coordinate in Slot B", v.isFinite() && v in 0f..100f)
            }

            // Slot C crescent for #13 must also be strictly CW
            val areaC = PathMorphEngine.computeSignedArea(seq.canonicalSlotCPointsForCore)
            assertTrue("#13 Slot C crescent must be clockwise (area > 0), got $areaC", areaC > 100f)

            // Verify cyclic phase alignment truly hits global minimum cost for every transition
            for (tr in seq.transitions) {
                val chosenCostA = squaredVertexCost(tr.slotAFrom, tr.slotAToAligned)
                val targetCanonicalA = seq.canonicalSlotAPoints[tr.toIndex]
                for (k in 0 until n) {
                    val alt = PathMorphEngine.rotatePointsLeft(targetCanonicalA, k)
                    val altCost = squaredVertexCost(tr.slotAFrom, alt)
                    assertTrue(
                        "Transition ${tr.fromIndex}->${tr.toIndex} Slot A must be optimal",
                        chosenCostA <= altCost + 1e-3
                    )
                }
            }
        }
    }

    @Test
    fun `slot C crescent choreography and kinetic breath follow exact spec math`() {
        // Inactive during early transitions
        assertFalse(PathMorphEngine.computeSlotCTransform(0, 1, 0.5f).isVisible)
        assertFalse(PathMorphEngine.computeSlotCTransform(7, 0, 0.5f).isVisible)

        // #03 -> #13 entrance: scale 0.86 -> 1.0, rotate -14 -> 0, alpha 0 -> 1
        val enterStart = PathMorphEngine.computeSlotCTransform(5, 6, 0f)
        assertEquals(0.86f, enterStart.scale, 1e-4f)
        assertEquals(-14f, enterStart.rotationDegrees, 1e-4f)
        assertEquals(0f, enterStart.alpha, 1e-4f)

        val enterEnd = PathMorphEngine.computeSlotCTransform(5, 6, 1f)
        assertEquals(1.0f, enterEnd.scale, 1e-4f)
        assertEquals(0f, enterEnd.rotationDegrees, 1e-4f)
        assertEquals(1f, enterEnd.alpha, 1e-4f)

        // #13 -> #26 grand finale exit: scale 1.0 -> 1.24, rotate 0 -> -18, alpha 1 -> 0
        val exitStart = PathMorphEngine.computeSlotCTransform(6, 7, 0f)
        assertEquals(1.0f, exitStart.scale, 1e-4f)
        assertEquals(0f, exitStart.rotationDegrees, 1e-4f)
        assertEquals(1f, exitStart.alpha, 1e-4f)

        val exitEnd = PathMorphEngine.computeSlotCTransform(6, 7, 1f)
        assertEquals(1.24f, exitEnd.scale, 1e-4f)
        assertEquals(-18f, exitEnd.rotationDegrees, 1e-4f)
        assertEquals(0f, exitEnd.alpha, 1e-4f)

        // Kinetic breath: 1.0 at endpoints, 0.965 at t = 0.5
        assertEquals(1.0f, PathMorphEngine.kineticBreathScale(0f), 1e-4f)
        assertEquals(0.965f, PathMorphEngine.kineticBreathScale(0.5f), 1e-4f)
        assertEquals(1.0f, PathMorphEngine.kineticBreathScale(1f), 1e-4f)

        // Responsive clamped logo sizing (188dp .. 268dp)
        assertEquals(188.dp, computeResponsiveLogoSize(300.dp, 500.dp))
        assertEquals(268.dp, computeResponsiveLogoSize(800.dp, 1200.dp))
        val phoneSize = computeResponsiveLogoSize(411.dp, 915.dp)
        assertTrue(abs(phoneSize.value - 246.6f) < 0.1f)
    }

    @Test
    fun `mode B grand finale timeline is contiguous from 300ms to 3620ms with exact finale stage`() {
        val stages = OnboardingFinaleTimeline.stages
        assertEquals(15, stages.size)
        assertEquals(300L, stages.first().startMs)
        assertEquals(3620L, stages.last().endMs)

        // Every stage is strictly contiguous
        for (i in 1 until stages.size) {
            assertEquals(stages[i - 1].endMs, stages[i].startMs)
        }

        // Stage 14 (index 13): #13 -> #26 final morph 2700ms..3220ms (520ms) with FinalSealEasing
        val finalMorph = stages[13]
        assertEquals(2700L, finalMorph.startMs)
        assertEquals(3220L, finalMorph.endMs)
        assertEquals(6, finalMorph.fromIndex)
        assertEquals(7, finalMorph.toIndex)
        assertTrue(finalMorph.useFinalEasing)
        assertTrue(finalMorph.isBrandWordmark)
        assertEquals("Ezan Vakti", finalMorph.statusText)

        // Stage 15 (index 14): #26 Hero Hold 3220ms..3620ms (400ms)
        val heroHold = stages[14]
        assertEquals(3220L, heroHold.startMs)
        assertEquals(3620L, heroHold.endMs)
        assertEquals(7, heroHold.fromIndex)
        assertEquals(7, heroHold.toIndex)
        assertFalse(heroHold.isMorph)
    }

    @Test
    fun `welcome mode A renders brand lockup and CTA is immediately interactive`() {
        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                OnboardingWizardScreen(
                    state = VakitUiState(preferences = UserPreferences(animationLevel = AnimationLevel.OFF)),
                    isReplayMode = false,
                    onDismissReplay = {},
                    onSearchQueryChange = {},
                    onSelectProvince = {},
                    onSelectDistrict = {},
                    onConfirmLocality = {},
                    onConfirmPlaceResult = {},
                    onBackToProvinces = {},
                    onBackToDistricts = {},
                    onResetSelectedLocation = {},
                    onRequestGpsHelp = {},
                    onToggleBuiltInPreview = {},
                    onApplyBuiltInToAll = { _, _ -> },
                    onChangeEzanVolumePercent = {},
                    onSelectPreReminderMinutesAll = {},
                    onTogglePreReminder = {},
                    onToggleAutoSilent = {},
                    onRequestNotificationPermission = {},
                    onRequestExactAlarmPermission = {},
                    onToggleUseAlarmClock = {},
                    onOpenBatteryOptimizationSettings = {},
                    onSelectThemeMode = {},
                    onToggleElderlyReadingMode = {},
                    onCompleteSetup = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("luminous_stage_backdrop").assertIsDisplayed()
        composeTestRule.onNodeWithTag("welcome_mode_a_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("welcome_brand_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("welcome_subtitle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("oobe_start_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Clicking start immediately advances to Location step (back button appears)
        composeTestRule.onNodeWithTag("oobe_back_btn").assertIsDisplayed()
    }

    @Test
    fun `mode B finale overlay completes cleanly under reduce motion and fires all lifecycle callbacks`() {
        var opaqueCalled = false
        var revealCalled = false
        var finishedCalled = false

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.REDUCED
            ) {
                OnboardingFinaleOverlay(
                    stageTheme = LogoStageTheme.BrandEmerald,
                    isBackgroundSyncing = false,
                    onBackdropOpaque = { opaqueCalled = true },
                    onStartHomeReveal = { revealCalled = true },
                    onFinished = { finishedCalled = true }
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(2_500L)
        composeTestRule.waitForIdle()

        assertTrue("Backdrop opaque callback must fire", opaqueCalled)
        assertTrue("Home reveal callback must fire", revealCalled)
        assertTrue("Finale finished callback must fire", finishedCalled)
    }

    private fun squaredVertexCost(a: FloatArray, b: FloatArray): Double {
        var sum = 0.0
        var i = 0
        while (i < a.size) {
            val dx = (a[i] - b[i]).toDouble()
            val dy = (a[i + 1] - b[i + 1]).toDouble()
            sum += dx * dx + dy * dy
            i += 2
        }
        return sum
    }
}
