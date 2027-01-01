package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.example.data.TurkeyCitiesData
import com.example.model.AnimationLevel
import com.example.model.DistrictOption
import com.example.model.LocalityKind
import com.example.model.LocalityOption
import com.example.model.PlaceSearchResult
import com.example.ui.VakitUiState
import com.example.ui.components.MapCameraState
import com.example.ui.components.MapFocusLevel
import com.example.ui.components.VanWijkNuijFlight
import com.example.ui.components.WebMercator
import com.example.ui.components.buildPickerMapTarget
import com.example.ui.components.findNearestProvinceForMapTap
import com.example.ui.screens.LocationStepContent
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.VakitTheme
import kotlin.math.abs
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
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class InteractiveTurkeyMapTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `WebMercator round-trip and non-finite input safety hold across Turkey`() {
        val sampleCities = listOf(
            TurkeyCitiesData.findByPlateCode(34), // İstanbul
            TurkeyCitiesData.findByPlateCode(6),  // Ankara
            TurkeyCitiesData.findByPlateCode(4),  // Ağrı
            TurkeyCitiesData.findByPlateCode(7),  // Antalya
            TurkeyCitiesData.findByPlateCode(35)  // İzmir
        )

        for (city in sampleCities) {
            val wx = WebMercator.lonToWorldX(city.longitude)
            val wy = WebMercator.latToWorldY(city.latitude)
            assertEquals(city.longitude, WebMercator.worldXToLon(wx), 1e-4)
            assertEquals(city.latitude, WebMercator.worldYToLat(wy), 1e-4)
        }

        // Non-finite values gracefully fall back to Turkey center without NaN
        assertTrue(WebMercator.lonToWorldX(Double.NaN).isFinite())
        assertTrue(WebMercator.latToWorldY(Double.POSITIVE_INFINITY).isFinite())

        val turkeyZoom = WebMercator.fitTurkeyZoom(viewportWidthDp = 380f, viewportHeightDp = 214f)
        assertTrue("Turkey overview zoom should sit cleanly in [4.2, 6.2], was $turkeyZoom", turkeyZoom in 4.2..6.2)
    }

    @Test
    fun `VanWijkNuijFlight produces smooth hyperbolic zoom arc on cross-country pan and finite pure zoom`() {
        val istanbul = TurkeyCitiesData.findByPlateCode(34)
        val agri = TurkeyCitiesData.findByPlateCode(4)

        val startCam = MapCameraState.fromLatLon(istanbul.latitude, istanbul.longitude, zoom = 11.4)
        val endCam = MapCameraState.fromLatLon(agri.latitude, agri.longitude, zoom = 11.6)
        val crossCountry = VanWijkNuijFlight(start = startCam, target = endCam)

        val atStart = crossCountry.evaluate(0.0)
        val atMid = crossCountry.evaluate(0.5)
        val atEnd = crossCountry.evaluate(1.0)

        assertEquals(startCam.worldX, atStart.worldX, 1e-6)
        assertEquals(startCam.worldY, atStart.worldY, 1e-6)
        assertEquals(startCam.zoom, atStart.zoom, 1e-4)

        assertEquals(endCam.worldX, atEnd.worldX, 1e-6)
        assertEquals(endCam.worldY, atEnd.worldY, 1e-6)
        assertEquals(endCam.zoom, atEnd.zoom, 1e-4)

        // True van Wijk & Nuij curve zooms OUT at mid-flight before diving back IN to Ağrı
        assertTrue(
            "Cross-country flight should arc outward mid-flight (midZoom=${atMid.zoom} < start=${startCam.zoom})",
            atMid.zoom < startCam.zoom - 1.5
        )
        assertTrue(
            "Snappy rich flight should stay in 250..460 ms (was ${crossCountry.recommendedDurationMs(richMotion = true)})",
            crossCountry.recommendedDurationMs(richMotion = true) in 250..460
        )
        assertTrue(
            "Reduced/low-end flight should stay in 155..260 ms (was ${crossCountry.recommendedDurationMs(richMotion = false)})",
            crossCountry.recommendedDurationMs(richMotion = false) in 155..260
        )

        // Pure zoom (zero pan, u1 == 0) must stay finite across all t
        val pureZoom = VanWijkNuijFlight(
            start = MapCameraState.fromLatLon(39.92, 32.85, zoom = 5.0),
            target = MapCameraState.fromLatLon(39.92, 32.85, zoom = 12.0)
        )
        for (step in 0..10) {
            val sample = pureZoom.evaluate(step / 10.0)
            assertTrue(sample.worldX.isFinite() && sample.worldY.isFinite() && sample.zoom.isFinite())
        }

        // Zero-distance flight takes 0 ms
        val zeroFlight = VanWijkNuijFlight(startCam, startCam)
        assertEquals(0, zeroFlight.recommendedDurationMs(richMotion = true))
    }

    @Test
    fun `findNearestProvinceForMapTap hits expected provinces and ignores far offshore taps`() {
        val viewport = Size(width = 1080f, height = 600f)
        val density = 3f
        val overviewZoom = WebMercator.fitTurkeyZoom(viewport.width / density, viewport.height / density)
        val overviewCamera = MapCameraState.fromLatLon(
            lat = WebMercator.TURKEY_CENTER_LAT,
            lon = WebMercator.TURKEY_CENTER_LON,
            zoom = overviewZoom
        )

        for (plate in listOf(34, 6, 4)) {
            val expected = TurkeyCitiesData.findByPlateCode(plate)
            val screenPos = WebMercator.latLonToScreen(
                lat = expected.latitude,
                lon = expected.longitude,
                camera = overviewCamera,
                viewportSizePx = viewport,
                density = density
            )
            val hit = findNearestProvinceForMapTap(screenPos, viewport, overviewCamera, density)
            assertNotNull("Expected tap hit for ${expected.province}", hit)
            assertEquals(expected.plateCode, hit?.plateCode)
        }

        // Far corner outside Turkey should not accidentally select a province
        val offshoreHit = findNearestProvinceForMapTap(Offset(4f, 596f), viewport, overviewCamera, density)
        assertNull(offshoreHit)
    }

    @Test
    fun `buildPickerMapTarget transitions cleanly across Country, Province, District, Search, and Confirmed`() {
        val agri = TurkeyCitiesData.findByPlateCode(4)
        val dogubayazit = DistrictOption("9150", "504", "Doğubayazıt", agri)

        // 1. Country overview
        val country = buildPickerMapTarget(
            isConfirmed = false,
            selectedCity = agri,
            pickerProvince = null,
            pickerDistrict = null,
            pickerMapLat = null,
            pickerMapLon = null,
            isResolvingMapCoords = false,
            searchQuery = "",
            searchResults = emptyList()
        )
        assertEquals(MapFocusLevel.COUNTRY, country.level)

        // 2. Province selected
        val province = buildPickerMapTarget(
            isConfirmed = false,
            selectedCity = agri,
            pickerProvince = agri,
            pickerDistrict = null,
            pickerMapLat = agri.latitude,
            pickerMapLon = agri.longitude,
            isResolvingMapCoords = false,
            searchQuery = "",
            searchResults = emptyList()
        )
        assertEquals(MapFocusLevel.PROVINCE, province.level)
        assertEquals("Ağrı", province.title)

        // 3. District selected immediately focuses DISTRICT even before geocoder completes (zero delay!)
        val districtInstant = buildPickerMapTarget(
            isConfirmed = false,
            selectedCity = agri,
            pickerProvince = agri,
            pickerDistrict = dogubayazit,
            pickerMapLat = agri.latitude,
            pickerMapLon = agri.longitude,
            isResolvingMapCoords = true,
            searchQuery = "",
            searchResults = emptyList()
        )
        assertEquals(MapFocusLevel.DISTRICT, districtInstant.level)
        assertEquals("Doğubayazıt", districtInstant.title)
        assertFalse(districtInstant.showPin)
        assertFalse(districtInstant.isResolvingCoords)

        // 3b. District selected with resolved coords
        val district = buildPickerMapTarget(
            isConfirmed = false,
            selectedCity = agri,
            pickerProvince = agri,
            pickerDistrict = dogubayazit,
            pickerMapLat = 39.5469,
            pickerMapLon = 44.0842,
            isResolvingMapCoords = false,
            searchQuery = "",
            searchResults = emptyList()
        )
        assertEquals(MapFocusLevel.DISTRICT, district.level)
        assertEquals("Doğubayazıt", district.title)
        assertEquals(39.5469, district.latitude, 1e-4)
        assertFalse(district.showPin)

        // 4. Live search preview
        val searchPreview = buildPickerMapTarget(
            isConfirmed = false,
            selectedCity = agri,
            pickerProvince = null,
            pickerDistrict = null,
            pickerMapLat = null,
            pickerMapLon = null,
            isResolvingMapCoords = false,
            searchQuery = "Kadıköy",
            searchResults = listOf(
                PlaceSearchResult(
                    id = "kadikoy",
                    title = "Kadıköy",
                    subtitle = "İstanbul",
                    badgeLabel = "İlçe",
                    province = TurkeyCitiesData.findByPlateCode(34),
                    districtName = "Kadıköy",
                    localityName = null,
                    latitude = 40.9909,
                    longitude = 29.0293,
                    isDistrictDrilldown = true
                )
            )
        )
        assertEquals(MapFocusLevel.DISTRICT, searchPreview.level)
        assertEquals("Kadıköy", searchPreview.title)
        assertFalse(searchPreview.showPin)

        // 5. Confirmed locality (no center pin dot — border framing only)
        val confirmedCity = agri.copy(district = "Doğubayazıt", locality = "Ahmedihani", latitude = 39.548, longitude = 44.086)
        val confirmed = buildPickerMapTarget(
            isConfirmed = true,
            selectedCity = confirmedCity,
            pickerProvince = agri,
            pickerDistrict = dogubayazit,
            pickerMapLat = 39.548,
            pickerMapLon = 44.086,
            isResolvingMapCoords = false,
            searchQuery = "",
            searchResults = emptyList()
        )
        assertEquals(MapFocusLevel.LOCALITY, confirmed.level)
        assertFalse(confirmed.showPin)
        assertFalse(province.showPin)
        assertFalse(country.showPin)
    }

    @Test
    fun `LocationStepContent keeps InteractiveTurkeyMap at strictly fixed position and height across all stages`() {
        val agri = TurkeyCitiesData.findByPlateCode(4)
        val dogubayazit = DistrictOption("9150", "504", "Doğubayazıt", agri)
        val localities = listOf(
            LocalityOption("center", "Doğubayazıt Merkez", LocalityKind.CENTER, dogubayazit),
            LocalityOption("mh1", "Ahmedihani", LocalityKind.NEIGHBORHOOD, dogubayazit, 39.548, 44.086)
        )

        var uiState by mutableStateOf(
            VakitUiState(
                onboardingLocationConfirmed = false,
                pickerProvince = null,
                pickerDistrict = null
            )
        )

        composeTestRule.setContent {
            VakitTheme(darkTheme = true) {
                CompositionLocalProvider(LocalAnimationLevel provides AnimationLevel.REDUCED) {
                    LocationStepContent(
                        state = uiState,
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
        }

        // Stage 0: Country Overview + Province List
        composeTestRule.onNodeWithTag("turkey_location_map").assertIsDisplayed()
        composeTestRule.onNodeWithTag("oobe_location_search").assertIsDisplayed()
        val boundsStage0 = composeTestRule.onNodeWithTag("turkey_location_map").getUnclippedBoundsInRoot()
        val heightStage0 = boundsStage0.bottom - boundsStage0.top

        // Stage 1: Province Selected + District List
        uiState = uiState.copy(
            pickerProvince = agri,
            pickerDistricts = listOf(dogubayazit),
            pickerMapLat = agri.latitude,
            pickerMapLon = agri.longitude
        )
        composeTestRule.waitForIdle()
        val boundsStage1 = composeTestRule.onNodeWithTag("turkey_location_map").getUnclippedBoundsInRoot()
        assertEquals(boundsStage0.top.value, boundsStage1.top.value, 0.5f)
        assertEquals(heightStage0.value, (boundsStage1.bottom - boundsStage1.top).value, 0.5f)

        // Stage 2: District Selected + Locality List
        uiState = uiState.copy(
            pickerDistrict = dogubayazit,
            pickerLocalities = localities,
            pickerMapLat = 39.5469,
            pickerMapLon = 44.0842
        )
        composeTestRule.waitForIdle()
        val boundsStage2 = composeTestRule.onNodeWithTag("turkey_location_map").getUnclippedBoundsInRoot()
        assertEquals(boundsStage0.top.value, boundsStage2.top.value, 0.5f)
        assertEquals(heightStage0.value, (boundsStage2.bottom - boundsStage2.top).value, 0.5f)

        // Stage 3: Confirmed Location Card + Continue CTA
        uiState = uiState.copy(
            onboardingLocationConfirmed = true,
            selectedCity = agri.copy(
                district = "Doğubayazıt",
                locality = "Ahmedihani",
                latitude = 39.548,
                longitude = 44.086
            ),
            pickerMapLat = 39.548,
            pickerMapLon = 44.086
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("turkey_location_map").assertIsDisplayed()
        composeTestRule.onNodeWithTag("oobe_location_confirmed_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("oobe_location_next_btn").assertIsDisplayed()
        val boundsStage3 = composeTestRule.onNodeWithTag("turkey_location_map").getUnclippedBoundsInRoot()
        assertEquals(boundsStage0.top.value, boundsStage3.top.value, 0.5f)
        assertEquals(heightStage0.value, (boundsStage3.bottom - boundsStage3.top).value, 0.5f)
        assertTrue(abs(heightStage0.value - 214f) < 1.5f)
    }
}
