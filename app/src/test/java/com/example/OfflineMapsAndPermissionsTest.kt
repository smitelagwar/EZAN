package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.BatteryHealthHelper
import com.example.alarm.OemBatteryBrand
import com.example.data.OfflineTurkeySettlementCatalog
import com.example.data.TurkeyBoundaryRepository
import com.example.data.TurkeyCitiesData
import com.example.model.DistrictOption
import com.example.ui.VakitUiState
import com.example.ui.screens.PermissionsStepContent
import com.example.ui.theme.VakitTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfflineMapsAndPermissionsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun offlineProvincesAndDistrictsAssetsLoadAll81Provinces() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        val provinces = TurkeyBoundaryRepository.ensureProvincesLoaded(context)
        assertEquals("Expected all 81 Turkish provinces offline", 81, provinces.size)
        assertTrue(provinces.all { it.rings.isNotEmpty() && it.rings.first().worldXY.size >= 6 })

        val istanbul = TurkeyCitiesData.findByPlateCode(34)
        val istanbulDistricts = TurkeyBoundaryRepository.loadDistrictBoundariesForProvince(context, istanbul)
        assertTrue("Expected Istanbul districts offline", istanbulDistricts.size >= 35)

        val ankara = TurkeyCitiesData.findByPlateCode(6)
        val ankaraDistricts = TurkeyBoundaryRepository.loadDistrictBoundariesForProvince(context, ankara)
        assertTrue("Expected Ankara districts offline", ankaraDistricts.size >= 20)
    }

    @Test
    fun offlinePointInPolygonResolvesProvinceAndDistrict() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        // Kadıköy, İstanbul
        val kadikoy = TurkeyBoundaryRepository.findProvinceAndDistrictAt(context, 40.9903, 29.0293)
        assertNotNull("Expected Kadıköy offline GPS match", kadikoy)
        assertEquals(34, kadikoy!!.first.plateCode)
        assertTrue(
            "Expected Kadıköy district name, got ${kadikoy.second}",
            kadikoy.second?.contains("Kad", ignoreCase = true) == true
        )

        // Çankaya, Ankara
        val cankaya = TurkeyBoundaryRepository.findProvinceAndDistrictAt(context, 39.9035, 32.8597)
        assertNotNull("Expected Çankaya offline GPS match", cankaya)
        assertEquals(6, cankaya!!.first.plateCode)
        assertTrue(
            "Expected Çankaya district name, got ${cankaya.second}",
            cankaya.second?.contains("ankaya", ignoreCase = true) == true
        )
    }

    @Test
    fun offlineSettlementsCatalogListsAndSearchesLocalities() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val istanbul = TurkeyCitiesData.findByPlateCode(34)
        val kadikoy = DistrictOption(ilceId = null, sehirId = null, name = "Kadıköy", province = istanbul)

        val localities = OfflineTurkeySettlementCatalog.getLocalitiesForDistrict(context, istanbul, kadikoy)
        assertTrue("Expected Kadıköy neighborhoods offline", localities.size >= 15)
        assertTrue(localities.any { it.name.contains("Caferağa", ignoreCase = true) })

        val searchResults = OfflineTurkeySettlementCatalog.searchSettlements(context, "Caferağa")
        assertTrue("Expected offline settlement search results for Caferağa", searchResults.isNotEmpty())
        assertTrue(searchResults.any { it.province.plateCode == 34 })
    }

    @Test
    fun permissionsStepRendersAllSectionsAndFiresAllCallbacks() {
        var notifClicked = false
        var dndClicked = false
        var locationClicked = false
        var oemClickedStepId: String? = null
        var appInfoClicked = false

        val xiaomiProfile = BatteryHealthHelper.profileForBrand(OemBatteryBrand.XIAOMI)
        val state = VakitUiState(
            hasNotificationPermission = false,
            canScheduleExactAlarms = true,
            canUseFullScreenIntent = true,
            isIgnoringBatteryOptimizations = true,
            hasDndPolicyAccess = false,
            hasLocationPermission = false,
            oemBatteryProfile = xiaomiProfile
        )

        composeRule.setContent {
            VakitTheme(darkTheme = true) {
                PermissionsStepContent(
                    state = state,
                    onRequestNotificationPermission = { notifClicked = true },
                    onRequestExactAlarmPermission = {},
                    onOpenFullScreenAlarmSettings = {},
                    onToggleUseAlarmClock = {},
                    onOpenBatteryOptimizationSettings = {},
                    onRequestDndPolicyAccess = { dndClicked = true },
                    onRequestLocationPermission = { locationClicked = true },
                    onOpenLiveUpdateSettings = {},
                    onOpenOemStepSetting = { _, _, stepId -> oemClickedStepId = stepId },
                    onOpenAppDetailsSettings = { appInfoClicked = true },
                    onContinue = {}
                )
            }
        }

        composeRule.onNodeWithTag("oobe_perm_notif_btn").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("oobe_perm_dnd_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("oobe_perm_location_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("oobe_oem_xiaomi_autostart_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("oobe_perm_app_info_btn").performScrollTo().performClick()

        assertTrue(notifClicked)
        assertTrue(dndClicked)
        assertTrue(locationClicked)
        assertEquals("xiaomi_autostart", oemClickedStepId)
        assertTrue(appInfoClicked)
    }
}
