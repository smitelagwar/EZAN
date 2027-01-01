package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.alarm.BatteryHealthHelper
import com.example.alarm.OemBatteryBrand
import com.example.model.AnimationLevel
import com.example.model.ReligiousHoliday
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.HomePullUpQuickTriggerBar
import com.example.ui.components.HomeQuickControlsSheet
import com.example.ui.components.SpecialDayCardCatalog
import com.example.ui.components.SpecialDayCollectorCardOverlay
import com.example.ui.screens.settings.OemBackgroundGuideCard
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class NewFeaturesRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `OEM brand detection returns tailored action steps for Xiaomi, Samsung, Huawei, Oppo, and Vivo`() {
        val xiaomi = BatteryHealthHelper.detectOemBatteryProfile("Xiaomi", "Redmi")
        assertEquals(OemBatteryBrand.XIAOMI, xiaomi.brand)
        assertTrue(xiaomi.isAggressiveOem)
        assertTrue(xiaomi.actionSteps.size >= 3)

        val samsung = BatteryHealthHelper.detectOemBatteryProfile("samsung", "samsung")
        assertEquals(OemBatteryBrand.SAMSUNG, samsung.brand)
        assertTrue(samsung.actionSteps.size >= 2)

        val huawei = BatteryHealthHelper.detectOemBatteryProfile("HUAWEI", "HONOR")
        assertEquals(OemBatteryBrand.HUAWEI, huawei.brand)
        assertTrue(huawei.actionSteps.size >= 2)

        val oppo = BatteryHealthHelper.detectOemBatteryProfile("OnePlus", "OnePlus")
        assertEquals(OemBatteryBrand.OPPO_REALME_ONEPLUS, oppo.brand)
        assertTrue(oppo.actionSteps.size >= 2)

        val vivo = BatteryHealthHelper.detectOemBatteryProfile("vivo", "iQOO")
        assertEquals(OemBatteryBrand.VIVO, vivo.brand)
        assertTrue(vivo.actionSteps.size >= 2)
    }

    @Test
    fun `OemBackgroundGuideCard renders detected brand steps and tracks step completion`() {
        val xiaomiProfile = BatteryHealthHelper.profileForBrand(OemBatteryBrand.XIAOMI)
        var completedSteps by mutableStateOf(emptySet<String>())

        composeTestRule.setContent {
            VakitTheme(animationLevel = AnimationLevel.OFF) {
                OemBackgroundGuideCard(
                    detectedProfile = xiaomiProfile,
                    completedStepIds = completedSteps,
                    onToggleStepCompleted = { id, done ->
                        completedSteps = if (done) completedSteps + id else completedSteps - id
                    },
                    onOpenAppBatteryDetails = {}
                )
            }
        }

        val expectedTotal = xiaomiProfile.actionSteps.size
        composeTestRule.onNodeWithTag("oem_background_guide_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("oem_guide_progress_badge", useUnmergedTree = true).assertTextContains("0/$expectedTotal")
        composeTestRule.onNodeWithTag("oem_step_check_xiaomi_autostart").performClick()
        composeTestRule.waitForIdle()
        assertTrue("xiaomi_autostart" in completedSteps)
        composeTestRule.onNodeWithTag("oem_guide_progress_badge", useUnmergedTree = true).assertTextContains("1/$expectedTotal")

        // Switch brand chip to Samsung
        composeTestRule.onNodeWithTag("oem_brand_chip_samsung").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("oem_step_card_samsung_unrestricted").assertIsDisplayed()
    }

    @Test
    fun `HomeQuickControls pull-up handle opens minimalist sheet with silence and quick toggles`() {
        var sheetOpen by mutableStateOf(false)
        var mutedToday by mutableStateOf(false)
        var timedMuted by mutableStateOf(false)
        var skippedNext by mutableStateOf(false)
        var liveNotif by mutableStateOf(false)
        var elderly by mutableStateOf(false)
        var themeCycled by mutableStateOf(false)

        composeTestRule.setContent {
            VakitTheme(animationLevel = AnimationLevel.OFF) {
                val prefs = UserPreferences(
                    mutedUntilDateIso = if (mutedToday) "2027-01-01" else null,
                    mutedUntilEpochMillis = if (timedMuted) System.currentTimeMillis() + 7_200_000L else 0L,
                    liveCountdownNotificationEnabled = liveNotif,
                    elderlyReadingMode = elderly
                )
                val state = VakitUiState(
                    todayIso = "2027-01-01",
                    preferences = prefs
                )
                HomePullUpQuickTriggerBar(
                    hasActiveMute = state.hasAnyTemporaryMute,
                    activeMuteLabel = state.activeMuteBadgeLabel,
                    onOpenQuickDrawer = { sheetOpen = true }
                )
                if (sheetOpen) {
                    HomeQuickControlsSheet(
                        state = state,
                        onDismiss = { sheetOpen = false },
                        onToggleMuteToday = { mutedToday = !mutedToday },
                        onToggleMuteTwoHours = { timedMuted = it },
                        onToggleSkipNextPrayer = { skippedNext = it },
                        onUnmuteAllTemporary = {
                            mutedToday = false
                            timedMuted = false
                            skippedNext = false
                        },
                        onToggleLiveCountdownNotification = { liveNotif = it },
                        onToggleElderlyReadingMode = { elderly = it },
                        onCycleThemeMode = { themeCycled = true },
                        onSyncNow = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("home_quick_pull_handle").performClick()
        composeTestRule.waitForIdle()
        assertTrue(sheetOpen)
        composeTestRule.onNodeWithTag("home_quick_controls_sheet").assertIsDisplayed()

        composeTestRule.onNodeWithTag("quick_mute_today_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(mutedToday)
        composeTestRule.onNodeWithTag("quick_unmute_all_btn").assertIsDisplayed()

        composeTestRule.onNodeWithTag("quick_unmute_all_btn").performClick()
        composeTestRule.waitForIdle()
        assertFalse(mutedToday)

        composeTestRule.onNodeWithTag("quick_toggle_live_notif").performClick()
        composeTestRule.onNodeWithTag("quick_toggle_elderly").performClick()
        composeTestRule.onNodeWithTag("quick_cycle_theme").performClick()
        composeTestRule.waitForIdle()
        assertTrue(liveNotif)
        assertTrue(elderly)
        assertTrue(themeCycled)
    }

    @Test
    fun `SpecialDayCollectorCard displays Mirac Kandili once and dismisses cleanly via top-right close button`() {
        val mirac = ReligiousHoliday(
            name = "Miraç Kandili",
            hijriDisplay = "27 Recep",
            gregorianIso = "2027-01-01",
            gregorianDisplay = "1 Ocak 2027",
            daysRemaining = 0,
            description = "Mübarek Miraç gecesi."
        )
        val initialState = VakitUiState(
            preferences = UserPreferences(specialDayCardsEnabled = true, seenSpecialDayCardIds = emptySet()),
            holidays = listOf(mirac)
        )
        assertNotNull(initialState.pendingSpecialDayHoliday)

        val seenState = initialState.copy(
            preferences = initialState.preferences.copy(seenSpecialDayCardIds = setOf(mirac.cardId))
        )
        assertNull(seenState.pendingSpecialDayHoliday)

        var dismissed by mutableStateOf(false)
        composeTestRule.setContent {
            VakitTheme(animationLevel = AnimationLevel.OFF) {
                if (!dismissed) {
                    SpecialDayCollectorCardOverlay(
                        card = SpecialDayCardCatalog.toCardContent(mirac, isPreview = true),
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("special_day_collector_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("special_day_card_title").assertTextContains("Miraç Kandili")
        composeTestRule.onNodeWithTag("special_day_card_close_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
    }
}
