package com.example

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `fresh install launches MainActivity and renders onboarding without crashing`() {
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("welcome_mode_a_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("oobe_start_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("oobe_start_btn").performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("oobe_location_search").fetchSemanticsNodes().isNotEmpty()
        }
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun `completed setup launches home screen and navigates across all tabs without crashing`() {
        val app = ApplicationProvider.getApplicationContext<VakitApplication>()
        runBlocking {
            app.container.preferencesRepository.markSetupCompleted()
        }

        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("nav_vakitler").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("nav_imsakiye").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_qibla").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_vakitler").performClick()
        composeRule.waitForIdle()

        assertFalse(composeRule.activity.isFinishing)
    }
}
