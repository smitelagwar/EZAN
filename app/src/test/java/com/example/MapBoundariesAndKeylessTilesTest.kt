package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.BoundaryAdminLevel
import com.example.data.BoundaryGeometryCodec
import com.example.data.TurkeyBoundaryRepository
import com.example.data.TurkeyCitiesData
import com.example.model.AnimationLevel
import com.example.ui.components.InteractiveTurkeyMap
import com.example.ui.components.LiveMapTileCache
import com.example.ui.components.MapCameraState
import com.example.ui.components.MapFocusLevel
import com.example.ui.components.MapTileKey
import com.example.ui.components.TurkeyMapCameraTarget
import com.example.ui.components.WebMercator
import com.example.ui.components.findDistrictForMapTap
import com.example.ui.components.findProvinceForMapTap
import com.example.ui.theme.LocalAnimationLevel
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class MapBoundariesAndKeylessTilesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `LiveMapTileCache uses strictly keyless OSM and OpenTopoMap URLs with zero CARTO or API-key domains`() {
        val key = MapTileKey(z = 7, x = 76, y = 48)
        val primary = LiveMapTileCache.buildPrimaryTileUrl(key)
        val fallback = LiveMapTileCache.buildFallbackTileUrl(key)

        assertEquals("https://tile.openstreetmap.org/7/76/48.png", primary)
        assertEquals("https://tile.opentopomap.org/7/76/48.png", fallback)

        val forbidden = listOf("cartocdn", "carto.com", "apikey", "api_key", "arcgis", "mapbox")
        for (token in forbidden) {
            assertFalse("Primary URL must not contain $token", primary.contains(token, ignoreCase = true))
            assertFalse("Fallback URL must not contain $token", fallback.contains(token, ignoreCase = true))
        }
    }

    @Test
    fun `BoundaryGeometryCodec simplifies dense rings, tests point-in-polygon, and round-trips binary disk cache`() {
        // Build a dense 120-point square around Ağrı (lon 42.5..44.5, lat 39.2..40.2)
        val rawRing = ArrayList<Pair<Double, Double>>()
        for (i in 0 until 30) rawRing.add((42.5 + 2.0 * i / 30.0) to 39.2)
        for (i in 0 until 30) rawRing.add(44.5 to (39.2 + 1.0 * i / 30.0))
        for (i in 0 until 30) rawRing.add((44.5 - 2.0 * i / 30.0) to 40.2)
        for (i in 0 until 30) rawRing.add(42.5 to (40.2 - 1.0 * i / 30.0))
        rawRing.add(42.5 to 39.2) // closing point

        val simplified = BoundaryGeometryCodec.simplifyRing(rawRing, toleranceDeg = 0.005, maxPoints = 64)
        assertTrue("Dense straight edges should collapse dramatically (got ${simplified.size})", simplified.size <= 8)
        assertTrue("Simplified polygon must still keep >= 4 corners", simplified.size >= 4)

        val feature = BoundaryGeometryCodec.buildFeatureFromLonLatRings(
            id = "prov_04",
            name = "Ağrı",
            plateCode = 4,
            level = BoundaryAdminLevel.PROVINCE,
            rawLonLatRings = listOf(rawRing),
            simplifyToleranceDeg = 0.005
        )
        assertNotNull(feature)
        feature!!

        // Point inside Ağrı box
        val insideWx = WebMercator.lonToWorldX(43.5).toFloat()
        val insideWy = WebMercator.latToWorldY(39.7).toFloat()
        assertTrue(feature.containsWorldPoint(insideWx, insideWy))

        // Point clearly outside Ağrı box (İstanbul)
        val outsideWx = WebMercator.lonToWorldX(29.0).toFloat()
        val outsideWy = WebMercator.latToWorldY(41.0).toFloat()
        assertFalse(feature.containsWorldPoint(outsideWx, outsideWy))

        // Binary cache round-trip
        val tmpFile = File.createTempFile("vakit_boundary_test_", ".bin")
        try {
            BoundaryGeometryCodec.writeFeaturesToFile(tmpFile, listOf(feature))
            assertTrue(tmpFile.exists() && tmpFile.length() > 24L)
            val restored = BoundaryGeometryCodec.readFeaturesFromFile(tmpFile)
            assertNotNull(restored)
            assertEquals(1, restored!!.size)
            assertEquals("prov_04", restored[0].id)
            assertEquals("Ağrı", restored[0].name)
            assertEquals(4, restored[0].plateCode)
            assertEquals(BoundaryAdminLevel.PROVINCE, restored[0].level)
            assertTrue(restored[0].containsWorldPoint(insideWx, insideWy))
            assertFalse(restored[0].containsWorldPoint(outsideWx, outsideWy))
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun `TurkeyBoundaryRepository parses provinces, groups ADM2 districts geometrically, and stitches reversed OSM ways`() {
        val provincesGeoJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "properties": { "shapeName": "Ağrı", "shapeISO": "TR-04" },
                  "geometry": {
                    "type": "Polygon",
                    "coordinates": [[[42.4, 39.0], [44.6, 39.0], [44.6, 40.2], [42.4, 40.2], [42.4, 39.0]]]
                  }
                },
                {
                  "type": "Feature",
                  "properties": { "shapeName": "İstanbul", "shapeISO": "TR-34" },
                  "geometry": {
                    "type": "Polygon",
                    "coordinates": [[[28.0, 40.8], [29.8, 40.8], [29.8, 41.6], [28.0, 41.6], [28.0, 40.8]]]
                  }
                }
              ]
            }
        """.trimIndent()

        val parsedProvinces = TurkeyBoundaryRepository.parseProvinceFeatureCollection(provincesGeoJson)
        assertEquals(2, parsedProvinces.size)
        assertEquals(4, parsedProvinces[0].plateCode)
        assertEquals("Ağrı", parsedProvinces[0].name)
        assertEquals(34, parsedProvinces[1].plateCode)
        assertEquals("İstanbul", parsedProvinces[1].name)

        // District collection containing "Merkez" inside Ağrı and "Doğubayazıt" inside Ağrı, plus "Kadıköy" inside İstanbul
        val districtsGeoJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "properties": { "shapeName": "Doğubayazıt" },
                  "geometry": {
                    "type": "Polygon",
                    "coordinates": [[[43.8, 39.3], [44.5, 39.3], [44.5, 39.8], [43.8, 39.8], [43.8, 39.3]]]
                  }
                },
                {
                  "type": "Feature",
                  "properties": { "shapeName": "Merkez" },
                  "geometry": {
                    "type": "Polygon",
                    "coordinates": [[[42.8, 39.5], [43.4, 39.5], [43.4, 40.0], [42.8, 40.0], [42.8, 39.5]]]
                  }
                },
                {
                  "type": "Feature",
                  "properties": { "shapeName": "Kadıköy" },
                  "geometry": {
                    "type": "Polygon",
                    "coordinates": [[[29.0, 40.95], [29.15, 40.95], [29.15, 41.05], [29.0, 41.05], [29.0, 40.95]]]
                  }
                }
              ]
            }
        """.trimIndent()

        val grouped = TurkeyBoundaryRepository.parseAndGroupAllDistricts(districtsGeoJson, parsedProvinces)
        val agriDistricts = grouped[4].orEmpty()
        val istDistricts = grouped[34].orEmpty()
        assertEquals(2, agriDistricts.size)
        assertEquals(1, istDistricts.size)
        assertEquals("Kadıköy", istDistricts[0].name)

        // Test unordered + reversed OSM way stitching
        val wayA = listOf(43.0 to 39.0, 44.0 to 39.0)
        val wayBReversed = listOf(44.0 to 40.0, 44.0 to 39.0) // reversed direction!
        val wayC = listOf(44.0 to 40.0, 43.0 to 40.0, 43.0 to 39.0)
        val stitched = TurkeyBoundaryRepository.stitchWaysIntoRings(listOf(wayA, wayBReversed, wayC))
        assertEquals(1, stitched.size)
        assertEquals(5, stitched[0].size)

        // Test Turkish admin name matching ("Ağrı Merkez" <-> "Merkez", "Doğubayazıt İlçesi" <-> "Doğubayazıt")
        assertTrue(TurkeyBoundaryRepository.matchesAdminName("agri", "merkez", "Ağrı"))
        assertTrue(TurkeyBoundaryRepository.matchesAdminName("agri merkez", "merkez", "Ağrı"))
        assertTrue(TurkeyBoundaryRepository.matchesAdminName("dogubayazit ilcesi", "dogubayazit", "Ağrı"))
        assertFalse(TurkeyBoundaryRepository.matchesAdminName("patnos", "dogubayazit", "Ağrı"))
    }

    @Test
    fun `parseUnifiedProvinceAndDistrictsOverpass unifies HD OSM province and districts while excluding neighbors`() {
        val yozgat = TurkeyCitiesData.findByPlateCode(66)
        val overpassJson = """
            {
              "elements": [
                {
                  "type": "relation",
                  "id": 223456,
                  "tags": { "boundary": "administrative", "admin_level": "4", "name:tr": "Yozgat", "name": "Yozgat" },
                  "members": [
                    {
                      "type": "way",
                      "role": "outer",
                      "geometry": [
                        { "lat": 39.00, "lon": 34.40 },
                        { "lat": 39.00, "lon": 36.20 },
                        { "lat": 40.30, "lon": 36.20 }
                      ]
                    },
                    {
                      "type": "way",
                      "role": "outer",
                      "geometry": [
                        { "lat": 40.30, "lon": 34.40 },
                        { "lat": 40.30, "lon": 36.20 }
                      ]
                    },
                    {
                      "type": "way",
                      "role": "outer",
                      "geometry": [
                        { "lat": 40.30, "lon": 34.40 },
                        { "lat": 39.00, "lon": 34.40 }
                      ]
                    }
                  ]
                },
                {
                  "type": "relation",
                  "id": 334567,
                  "tags": { "boundary": "administrative", "admin_level": "6", "name:tr": "Boğazlıyan İlçesi" },
                  "members": [
                    {
                      "type": "way",
                      "role": "outer",
                      "geometry": [
                        { "lat": 39.05, "lon": 35.05 },
                        { "lat": 39.05, "lon": 35.55 },
                        { "lat": 39.45, "lon": 35.55 },
                        { "lat": 39.45, "lon": 35.05 },
                        { "lat": 39.05, "lon": 35.05 }
                      ]
                    }
                  ]
                },
                {
                  "type": "relation",
                  "id": 445678,
                  "tags": { "boundary": "administrative", "admin_level": "6", "name:tr": "Sungurlu" },
                  "members": [
                    {
                      "type": "way",
                      "role": "outer",
                      "geometry": [
                        { "lat": 40.00, "lon": 33.90 },
                        { "lat": 40.00, "lon": 34.30 },
                        { "lat": 40.35, "lon": 34.30 },
                        { "lat": 40.35, "lon": 33.90 },
                        { "lat": 40.00, "lon": 33.90 }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val (hdProvince, districts) = TurkeyBoundaryRepository.parseUnifiedProvinceAndDistrictsOverpass(
            jsonText = overpassJson,
            province = yozgat,
            fallbackProvinceBoundary = null
        )

        assertNotNull("HD OSM admin_level=4 province must be parsed", hdProvince)
        assertEquals("Yozgat", hdProvince!!.name)
        assertEquals(66, hdProvince.plateCode)
        assertEquals(BoundaryAdminLevel.PROVINCE, hdProvince.level)

        assertEquals("Only districts inside Yozgat must be kept", 1, districts.size)
        assertEquals("Boğazlıyan", districts[0].name)
        assertTrue(hdProvince.containsWorldPoint(districts[0].centerWx, districts[0].centerWy))

        // Verify bidirectional stitching (prepend + append) and stray unclosed fragment rejection
        val middleWay = listOf(35.0 to 39.5, 35.5 to 39.5)
        val prependWay = listOf(35.0 to 39.0, 35.0 to 39.5) // attaches to chain.first()
        val closingWay = listOf(35.5 to 39.5, 35.5 to 39.0, 35.0 to 39.0)
        val strayBrokenFragment = listOf(36.0 to 40.0, 36.2 to 40.1, 36.4 to 40.2)
        val rings = TurkeyBoundaryRepository.stitchWaysIntoRings(
            listOf(middleWay, prependWay, closingWay, strayBrokenFragment)
        )
        assertEquals("Closed ring should be stitched and stray unclosed fragment discarded", 1, rings.size)
        assertTrue(rings[0].size >= 4)
    }

    @Test
    fun `fitBoundsCamera and polygon hit-testing select exact province and internal district`() {
        val agriBox = BoundaryGeometryCodec.buildFeatureFromLonLatRings(
            id = "prov_04",
            name = "Ağrı",
            plateCode = 4,
            level = BoundaryAdminLevel.PROVINCE,
            rawLonLatRings = listOf(
                listOf(42.4 to 39.0, 44.6 to 39.0, 44.6 to 40.2, 42.4 to 40.2, 42.4 to 39.0)
            ),
            simplifyToleranceDeg = 0.002
        )!!
        val dogubayazitBox = BoundaryGeometryCodec.buildFeatureFromLonLatRings(
            id = "dist_04_dogubayazit",
            name = "Doğubayazıt",
            plateCode = 4,
            level = BoundaryAdminLevel.DISTRICT,
            rawLonLatRings = listOf(
                listOf(43.8 to 39.3, 44.5 to 39.3, 44.5 to 39.8, 43.8 to 39.8, 43.8 to 39.3)
            ),
            simplifyToleranceDeg = 0.001
        )!!

        val cam = WebMercator.fitBoundsCamera(agriBox, viewportWidthDp = 380f, viewportHeightDp = 214f)
        assertTrue("Province fit zoom should be reasonable (was ${cam.zoom})", cam.zoom in 6.5..10.2)
        assertEquals(43.5, cam.longitude, 0.15)
        assertEquals(39.6, cam.latitude, 0.15)

        val viewportPx = Size(1140f, 642f)
        val density = 3f

        // Tap inside Ağrı province
        val tapProvince = WebMercator.latLonToScreen(39.6, 43.5, cam, viewportPx, density)
        val hitProv = findProvinceForMapTap(tapProvince, viewportPx, cam, density, listOf(agriBox))
        assertEquals(4, hitProv?.plateCode)

        // Tap inside Doğubayazıt district
        val tapDistrict = WebMercator.latLonToScreen(39.55, 44.15, cam, viewportPx, density)
        val hitDist = findDistrictForMapTap(tapDistrict, viewportPx, cam, density, listOf(dogubayazitBox))
        assertEquals("Doğubayazıt", hitDist?.name)

        // Tap outside Doğubayazıt district
        val tapOutside = WebMercator.latLonToScreen(39.1, 42.5, cam, viewportPx, density)
        assertNull(findDistrictForMapTap(tapOutside, viewportPx, cam, density, listOf(dogubayazitBox)))
    }

    @Test
    fun `InteractiveTurkeyMap renders cleanly across rapid Country, Province, District, and Locality switches`() {
        val agri = TurkeyCitiesData.findByPlateCode(4)
        val targets = listOf(
            TurkeyMapCameraTarget(
                level = MapFocusLevel.COUNTRY,
                latitude = WebMercator.TURKEY_CENTER_LAT,
                longitude = WebMercator.TURKEY_CENTER_LON,
                title = "Türkiye",
                showPin = false
            ),
            TurkeyMapCameraTarget(
                level = MapFocusLevel.PROVINCE,
                latitude = agri.latitude,
                longitude = agri.longitude,
                title = "Ağrı",
                plateCode = 4,
                showPin = false
            ),
            TurkeyMapCameraTarget(
                level = MapFocusLevel.DISTRICT,
                latitude = 39.5469,
                longitude = 44.0842,
                title = "Doğubayazıt",
                plateCode = 4,
                districtName = "Doğubayazıt",
                showPin = false
            ),
            TurkeyMapCameraTarget(
                level = MapFocusLevel.DISTRICT,
                latitude = 39.2339,
                longitude = 42.8603,
                title = "Patnos",
                plateCode = 4,
                districtName = "Patnos",
                showPin = false
            ),
            TurkeyMapCameraTarget(
                level = MapFocusLevel.LOCALITY,
                latitude = 39.548,
                longitude = 44.086,
                title = "Ahmedihani",
                plateCode = 4,
                districtName = "Doğubayazıt",
                localityName = "Ahmedihani",
                showPin = false
            )
        )

        var activeTarget by androidx.compose.runtime.mutableStateOf(targets[0])
        composeTestRule.setContent {
            VakitTheme(darkTheme = true) {
                CompositionLocalProvider(LocalAnimationLevel provides AnimationLevel.FULL) {
                    InteractiveTurkeyMap(
                        target = activeTarget,
                        isDarkMap = true,
                        onTapProvince = {},
                        onTapDistrict = {},
                        onResetToTurkey = {}
                    )
                }
            }
        }

        for (t in targets) {
            activeTarget = t
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("turkey_location_map").assertIsDisplayed()
            composeTestRule.onNodeWithTag("turkey_map_focus_badge").assertIsDisplayed()
        }
    }

    @Test
    fun `OnboardingWizardScreen steps back one location level at a time instead of resetting to root`() {
        val agri = TurkeyCitiesData.findByPlateCode(4)
        val district = com.example.model.DistrictOption(
            ilceId = "9161",
            sehirId = "504",
            name = "Doğubayazıt",
            province = agri
        )
        var stepBackConfirmedCount = 0
        var backToDistrictsCount = 0
        var backToProvincesCount = 0
        var resetAllCount = 0
        var quickFinishCount = 0

        var uiState by androidx.compose.runtime.mutableStateOf(
            com.example.ui.VakitUiState(
                preferences = com.example.model.UserPreferences(animationLevel = AnimationLevel.OFF),
                pickerProvince = agri,
                pickerDistrict = district,
                onboardingLocationConfirmed = true
            )
        )

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                com.example.ui.screens.OnboardingWizardScreen(
                    state = uiState,
                    isReplayMode = false,
                    onDismissReplay = {},
                    onSearchQueryChange = {},
                    onSelectProvince = {},
                    onSelectDistrict = {},
                    onConfirmLocality = {},
                    onConfirmPlaceResult = {},
                    onBackToProvinces = {
                        backToProvincesCount++
                        uiState = uiState.copy(pickerProvince = null, pickerDistrict = null)
                    },
                    onBackToDistricts = {
                        backToDistrictsCount++
                        uiState = uiState.copy(pickerDistrict = null)
                    },
                    onResetSelectedLocation = { resetAllCount++ },
                    onStepBackFromConfirmedLocation = {
                        stepBackConfirmedCount++
                        uiState = uiState.copy(onboardingLocationConfirmed = false)
                    },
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
                    onCompleteSetup = { quickFinishCount++ }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Step 1 -> Step 2 (Location)
        composeTestRule.onNodeWithTag("oobe_start_btn").performClick()
        composeTestRule.waitForIdle()

        // Back #1: Confirmed -> steps back one level (does NOT call resetAll)
        composeTestRule.onNodeWithTag("oobe_back_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, stepBackConfirmedCount)
        assertEquals(0, resetAllCount)

        // Back #2: District (localities) -> Districts list
        composeTestRule.onNodeWithTag("oobe_back_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, backToDistrictsCount)

        // Back #3: Province (districts) -> Provinces list
        composeTestRule.onNodeWithTag("oobe_back_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, backToProvincesCount)

        // Quick Finish on Step 3 (Audio) after confirming location
        uiState = uiState.copy(onboardingLocationConfirmed = true)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("oobe_location_next_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("oobe_quick_finish_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, quickFinishCount)
    }

    @Test
    fun `CityPickerSheet header back button steps back one level without dismissing sheet`() {
        val agri = TurkeyCitiesData.findByPlateCode(4)
        val district = com.example.model.DistrictOption(
            ilceId = "9161",
            sehirId = "504",
            name = "Doğubayazıt",
            province = agri
        )
        var dismissCount = 0
        var backToDistrictsCount = 0
        var backToProvincesCount = 0

        var activeProvince by androidx.compose.runtime.mutableStateOf<com.example.model.TurkishCity?>(agri)
        var activeDistrict by androidx.compose.runtime.mutableStateOf<com.example.model.DistrictOption?>(district)

        composeTestRule.setContent {
            VakitTheme(
                darkTheme = true,
                elderlyReadingMode = false,
                animationLevel = AnimationLevel.OFF
            ) {
                com.example.ui.components.CityPickerSheet(
                    selectedCity = agri,
                    pickerProvince = activeProvince,
                    pickerDistrict = activeDistrict,
                    pickerDistricts = listOf(district),
                    pickerLocalities = emptyList(),
                    searchQuery = "",
                    searchResults = emptyList(),
                    isSearchingPlaces = false,
                    isLoadingDistricts = false,
                    isLoadingLocalities = false,
                    isSavingLocation = false,
                    isDetectingLocation = false,
                    onSearchQueryChange = {},
                    onSelectProvince = {},
                    onSelectDistrict = {},
                    onConfirmLocality = {},
                    onBackToProvinces = {
                        backToProvincesCount++
                        activeProvince = null
                        activeDistrict = null
                    },
                    onBackToDistricts = {
                        backToDistrictsCount++
                        activeDistrict = null
                    },
                    onConfirmPlaceResult = {},
                    onRequestLocation = {},
                    onDismiss = { dismissCount++ }
                )
            }
        }
        composeTestRule.waitForIdle()

        // First tap on sheet back arrow: Localities -> Districts (sheet stays open!)
        composeTestRule.onNodeWithTag("sheet_header_back_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, backToDistrictsCount)
        assertEquals(0, dismissCount)

        // Second tap on sheet back arrow: Districts -> Provinces (sheet stays open!)
        composeTestRule.onNodeWithTag("sheet_header_back_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, backToProvincesCount)
        assertEquals(0, dismissCount)
    }
}
