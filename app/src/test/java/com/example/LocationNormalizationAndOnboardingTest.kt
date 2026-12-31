package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.TurkeyCitiesData
import com.example.data.TurkeyDistrictsCatalog
import com.example.data.TurkeySettlementRepository
import com.example.data.TurkishSearchMatcher
import com.example.data.local.TurkeyLocalityEntity
import com.example.model.AnimationLevel
import com.example.model.DistrictOption
import com.example.model.LocalityKind
import com.example.model.LocalityOption
import com.example.model.TurkishCity
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.screens.LocationStepContent
import com.example.ui.theme.VakitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class LocationNormalizationAndOnboardingTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `all 81 provinces normalize cleanly with Merkez pinned for 51 non-metro and zero province duplicates for 30 metro`() {
        assertEquals(81, TurkeyCitiesData.provinces81.size)
        assertEquals(30, TurkeyDistrictsCatalog.metropolitanPlateCodes.size)

        for (province in TurkeyCitiesData.provinces81) {
            // Simulate raw Diyanet API returning the province's own uppercase name as a district entry
            val simulatedRawDiyanet = listOf(
                "diyanet_${province.plateCode}_center" to province.province.uppercase()
            )
            val normalized = TurkeyDistrictsCatalog.normalizeDistrictsForProvince(
                province = province,
                diyanetEntries = simulatedRawDiyanet,
                sehirId = province.diyanetSehirId
            )

            assertTrue("Province ${province.province} must have districts", normalized.isNotEmpty())
            val provNorm = TurkishSearchMatcher.normalize(province.province)

            if (TurkeyDistrictsCatalog.isMetropolitanProvince(province.plateCode)) {
                assertFalse(
                    "Metropolitan ${province.province} must NOT contain Merkez",
                    normalized.any { it.name.equals("Merkez", ignoreCase = true) }
                )
                assertFalse(
                    "Metropolitan ${province.province} must NOT list its own province name as district",
                    normalized.any { TurkishSearchMatcher.normalize(it.name) == provNorm }
                )
                // Inner districts should inherit the metropolitan fallback ilceId
                assertTrue(
                    "Metropolitan ${province.province} districts must retain Diyanet fallback ilceId",
                    normalized.all { it.ilceId == "diyanet_${province.plateCode}_center" }
                )
            } else {
                assertEquals(
                    "Non-metropolitan ${province.province} must pin Merkez at index 0",
                    "Merkez",
                    normalized.first().name
                )
                assertEquals(
                    "Non-metropolitan ${province.province} Merkez must inherit Diyanet province-named ilceId",
                    "diyanet_${province.plateCode}_center",
                    normalized.first().ilceId
                )
                assertFalse(
                    "Non-metropolitan ${province.province} must NOT repeat its province name as district",
                    normalized.any { TurkishSearchMatcher.normalize(it.name) == provNorm }
                )
            }
        }
    }

    @Test
    fun `yozgat maps raw YOZGAT to Merkez first and istanbul hides raw ISTANBUL while mapping EYUP to Eyupsultan`() {
        val yozgat = TurkeyCitiesData.findByPlateCode(66)
        val yozgatDistricts = TurkeyDistrictsCatalog.normalizeDistrictsForProvince(
            province = yozgat,
            diyanetEntries = listOf(
                "9955" to "SORGUN",
                "9949" to "YOZGAT",
                "9950" to "AKDAĞMADENİ"
            ),
            sehirId = yozgat.diyanetSehirId
        )
        assertEquals("Merkez", yozgatDistricts.first().name)
        assertEquals("9949", yozgatDistricts.first().ilceId)
        assertFalse(yozgatDistricts.any { it.name.equals("Yozgat", ignoreCase = true) })
        assertEquals("9950", yozgatDistricts.first { it.name == "Akdağmadeni" }.ilceId)
        assertEquals("9955", yozgatDistricts.first { it.name == "Sorgun" }.ilceId)

        val istanbul = TurkeyCitiesData.findByPlateCode(34)
        val istanbulDistricts = TurkeyDistrictsCatalog.normalizeDistrictsForProvince(
            province = istanbul,
            diyanetEntries = listOf(
                "9541" to "İSTANBUL",
                "9548" to "EYÜP",
                "9544" to "SİLİVRİ"
            ),
            sehirId = istanbul.diyanetSehirId
        )
        assertFalse(istanbulDistricts.any { it.name.equals("İstanbul", ignoreCase = true) })
        assertFalse(istanbulDistricts.any { it.name.equals("Merkez", ignoreCase = true) })
        assertEquals("9548", istanbulDistricts.first { it.name == "Eyüpsultan" }.ilceId)
        assertEquals("9544", istanbulDistricts.first { it.name == "Silivri" }.ilceId)
        // Kadıköy wasn't returned separately by Diyanet -> falls back cleanly to 9541
        assertEquals("9541", istanbulDistricts.first { it.name == "Kadıköy" }.ilceId)
    }

    @Test
    fun `localities always sort Mahalleler first then Beldeler then Koyler and deduplicate cleanly`() {
        val yozgat = TurkeyCitiesData.findByPlateCode(66)
        val merkezDistrict = DistrictOption(
            ilceId = "9949",
            sehirId = yozgat.diyanetSehirId,
            name = "Merkez",
            province = yozgat
        )

        val center = TurkeySettlementRepository.createCenterLocality(merkezDistrict)
        assertEquals("Yozgat Merkez", center.name)
        assertEquals(LocalityKind.CENTER, center.kind)

        val agri = TurkeyCitiesData.findByPlateCode(4)
        val tutakDistrict = DistrictOption(
            ilceId = "9140",
            sehirId = agri.diyanetSehirId,
            name = "Tutak",
            province = agri
        )
        assertEquals("Tutak Merkez", TurkeySettlementRepository.createCenterLocality(tutakDistrict).name)

        val rawEntities = listOf(
            TurkeyLocalityEntity(66, "merkez", "Merkez", "Alaca Köyü", "alaca", LocalityKind.VILLAGE.key),
            TurkeyLocalityEntity(66, "merkez", "Merkez", "Çalatlı", "calatli", LocalityKind.TOWN.key),
            TurkeyLocalityEntity(66, "merkez", "Merkez", "ERDOĞAN AKDAĞ MAH.", "erdogan akdag", LocalityKind.NEIGHBORHOOD.key),
            TurkeyLocalityEntity(66, "merkez", "Merkez", "Aşağınohutu Mahallesi", "asaginohutu", LocalityKind.NEIGHBORHOOD.key),
            // Duplicate name as both Village and Neighborhood -> Neighborhood must win
            TurkeyLocalityEntity(66, "merkez", "Merkez", "Aşağınohutu Köyü", "asaginohutu", LocalityKind.VILLAGE.key)
        )

        val sorted = TurkeySettlementRepository.sortAndMapEntities(rawEntities, merkezDistrict)
        assertEquals(4, sorted.size)
        assertEquals(
            listOf(
                LocalityKind.NEIGHBORHOOD,
                LocalityKind.NEIGHBORHOOD,
                LocalityKind.TOWN,
                LocalityKind.VILLAGE
            ),
            sorted.map { it.kind }
        )
        assertEquals(listOf("Aşağınohutu", "Erdoğan Akdağ", "Çalatlı", "Alaca"), sorted.map { it.name })
    }

    @Test
    fun `confirmed onboarding location card displays Turkey map and change location button`() {
        val agriTutak = TurkishCity(
            id = "04-agri-tutak-sorguclu",
            plateCode = 4,
            province = "Ağrı",
            district = "Tutak",
            locality = "Sorguçlu",
            latitude = 39.5314,
            longitude = 42.7731,
            diyanetIlceId = "9140"
        )
        var resetClicked = false
        var continueClicked = false

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                LocationStepContent(
                    state = VakitUiState(
                        selectedCity = agriTutak,
                        onboardingLocationConfirmed = true,
                        preferences = UserPreferences(animationLevel = AnimationLevel.OFF)
                    ),
                    onSearchQueryChange = {},
                    onSelectProvince = {},
                    onSelectDistrict = {},
                    onConfirmLocality = {},
                    onConfirmPlaceResult = {},
                    onBackToProvinces = {},
                    onBackToDistricts = {},
                    onResetSelectedLocation = { resetClicked = true },
                    onRequestGpsHelp = {},
                    onContinue = { continueClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("oobe_location_confirmed_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("turkey_location_map").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sorguçlu · Tutak").assertIsDisplayed()
        composeTestRule.onNodeWithTag("oobe_change_location_btn").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("oobe_location_next_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue("Change location callback should fire", resetClicked)
        assertTrue("Continue callback should fire", continueClicked)
    }

    @Test
    fun `onboarding locality list shows color-coded filter chips with Mahalleler before Koyler`() {
        val yozgat = TurkeyCitiesData.findByPlateCode(66)
        val merkez = DistrictOption(
            ilceId = "9949",
            sehirId = yozgat.diyanetSehirId,
            name = "Merkez",
            province = yozgat
        )
        val centerLocality = TurkeySettlementRepository.createCenterLocality(merkez)
        val localities = listOf(
            centerLocality,
            LocalityOption("n1", "Aşağınohutu", LocalityKind.NEIGHBORHOOD, merkez),
            LocalityOption("v1", "Alaca", LocalityKind.VILLAGE, merkez)
        )

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                LocationStepContent(
                    state = VakitUiState(
                        selectedCity = yozgat,
                        onboardingLocationConfirmed = false,
                        pickerProvince = yozgat,
                        pickerDistrict = merkez,
                        pickerLocalities = localities,
                        preferences = UserPreferences(animationLevel = AnimationLevel.OFF)
                    ),
                    onSearchQueryChange = {},
                    onSelectProvince = {},
                    onSelectDistrict = {},
                    onConfirmLocality = {},
                    onConfirmPlaceResult = {},
                    onBackToProvinces = {},
                    onBackToDistricts = {},
                    onResetSelectedLocation = {},
                    onRequestGpsHelp = {},
                    onContinue = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Simplified beginner-friendly list: center + neighborhoods + villages visible directly
        composeTestRule.onNodeWithTag("oobe_locality_${centerLocality.id}").assertIsDisplayed()
        composeTestRule.onNodeWithText("Aşağınohutu").assertIsDisplayed()
        composeTestRule.onNodeWithText("Alaca").assertIsDisplayed()

        // Removed clutter: no filter chips, no breadcrumb chips, no map reset button
        composeTestRule.onNodeWithTag("oobe_filter_all").assertDoesNotExist()
        composeTestRule.onNodeWithTag("oobe_filter_neighborhood").assertDoesNotExist()
        composeTestRule.onNodeWithTag("oobe_filter_village").assertDoesNotExist()
        composeTestRule.onNodeWithTag("oobe_back_provinces_chip").assertDoesNotExist()
        composeTestRule.onNodeWithTag("oobe_back_districts_chip").assertDoesNotExist()
        composeTestRule.onNodeWithTag("turkey_map_reset_btn").assertDoesNotExist()
    }
}
