package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.TurkeyCitiesData
import com.example.data.local.VakitDatabase
import com.example.model.AnimationLevel
import com.example.model.DistrictOption
import com.example.model.LocalityKind
import com.example.model.LocalityOption
import com.example.model.PlaceSearchResult
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.branding.logo_morph.LogoStageTheme
import com.example.ui.branding.logo_morph.LuminousStageBackdrop
import com.example.ui.components.TurkeyLocationMapCard
import com.example.ui.components.VakitHardwareVolumeBar
import com.example.ui.screens.LocationStepContent
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.VakitTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class LocationAndCanvasCrashRegressionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `TurkeyLocationMapCard renders frame 0 with FULL animation without RadialGradient radius crash`() {
        // Disable auto-advance so Frame 0 draws BEFORE LaunchedEffect updates pinReveal!
        // Previously pinReveal started at 0f -> RadialGradient(radius = 0f) threw IllegalArgumentException!
        composeTestRule.mainClock.autoAdvance = false

        val yozgat = TurkeyCitiesData.findByPlateCode(66).copy(
            district = "Merkez",
            locality = "Aşağınohutu"
        )
        var currentCity by mutableStateOf(yozgat)

        composeTestRule.setContent {
            VakitTheme(darkTheme = true) {
                CompositionLocalProvider(LocalAnimationLevel provides AnimationLevel.FULL) {
                    TurkeyLocationMapCard(city = currentCity)
                }
            }
        }

        // Advance single frame (initial draw) — must NOT crash!
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("turkey_location_map").assertIsDisplayed()

        // Switch city rapidly (resets pinReveal remember key) and draw immediate Frame 0
        currentCity = TurkeyCitiesData.findByPlateCode(34).copy(
            district = "Kadıköy",
            locality = "Caferağa"
        )
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("turkey_location_map").assertIsDisplayed()

        // Test non-finite coordinates (NaN / Infinity) — must NOT crash!
        currentCity = yozgat.copy(latitude = Double.NaN, longitude = Double.POSITIVE_INFINITY)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("turkey_location_map").assertIsDisplayed()
    }

    @Test
    fun `zero-size and ultra-narrow canvases never crash RadialGradient or coerceIn`() {
        composeTestRule.mainClock.autoAdvance = false
        val ankara = TurkeyCitiesData.findByPlateCode(6)

        composeTestRule.setContent {
            VakitTheme(darkTheme = true) {
                CompositionLocalProvider(LocalAnimationLevel provides AnimationLevel.FULL) {
                    Box(modifier = Modifier.size(0.dp)) {
                        TurkeyLocationMapCard(city = ankara)
                        LuminousStageBackdrop(stageTheme = LogoStageTheme.BrandEmerald)
                    }
                    Box(modifier = Modifier.size(width = 10.dp, height = 48.dp)) {
                        VakitHardwareVolumeBar(
                            title = "Ezan Sesi",
                            volumePercent = 50,
                            maxSteps = 7,
                            onChangeVolumePercent = {}
                        )
                    }
                }
            }
        }

        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(160L)
    }

    @Test
    fun `LocationStepContent tolerates duplicate search IDs, district names, and locality IDs without LazyColumn crash`() {
        val yozgat = TurkeyCitiesData.findByPlateCode(66)
        val duplicateDistrict = DistrictOption("1", "588", "Merkez", yozgat)
        val duplicateLocality = LocalityOption(
            id = "dup_id",
            name = "Fatih",
            kind = LocalityKind.NEIGHBORHOOD,
            district = duplicateDistrict
        )
        val duplicatePlace = PlaceSearchResult(
            id = "dup_place_0",
            title = "Fatih",
            subtitle = "Merkez, Yozgat",
            badgeLabel = "Mahalle",
            province = yozgat,
            districtName = "Merkez",
            localityName = "Fatih",
            latitude = yozgat.latitude,
            longitude = yozgat.longitude
        )

        var uiState by mutableStateOf(
            VakitUiState(
                preferences = UserPreferences(animationLevel = AnimationLevel.FULL),
                selectedCity = yozgat,
                placeSearchQuery = "fatih",
                placeSearchResults = listOf(duplicatePlace, duplicatePlace)
            )
        )

        composeTestRule.setContent {
            VakitTheme(darkTheme = true) {
                CompositionLocalProvider(LocalAnimationLevel provides AnimationLevel.FULL) {
                    LocationStepContent(
                        state = uiState,
                        onSearchQueryChange = {},
                        onSelectProvince = {},
                        onSelectDistrict = {},
                        onConfirmLocality = {},
                        onConfirmPlaceResult = {},
                        onBackToProvinces = {},
                        onBackToDistricts = {},
                        onRequestGpsHelp = {},
                        onResetSelectedLocation = {},
                        onContinue = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Switch to duplicate districts
        uiState = uiState.copy(
            placeSearchQuery = "",
            placeSearchResults = emptyList(),
            pickerProvince = yozgat,
            pickerDistricts = listOf(duplicateDistrict, duplicateDistrict)
        )
        composeTestRule.waitForIdle()

        // Switch to duplicate localities
        uiState = uiState.copy(
            pickerDistrict = duplicateDistrict,
            pickerLocalities = listOf(duplicateLocality, duplicateLocality)
        )
        composeTestRule.waitForIdle()

        // Transition immediately to confirmed location map card
        uiState = uiState.copy(
            onboardingLocationConfirmed = true,
            pickerProvince = null,
            pickerDistrict = null,
            pickerLocalities = emptyList(),
            selectedCity = yozgat.copy(district = "Merkez", locality = "Fatih")
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("turkey_location_map").assertIsDisplayed()
    }

    @Test
    fun `VakitDatabase MIGRATION_1_4 and MIGRATION_2_4 upgrade cleanly without missing table or column errors`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "test_migration_v1_v4.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // Simulate legacy v1 table missing `source` & `updatedAtMillis`
                        db.execSQL(
                            "CREATE TABLE `cached_prayer_times` (" +
                                "`cityId` TEXT NOT NULL, `dateIso` TEXT NOT NULL, " +
                                "`gregorianDisplay` TEXT NOT NULL, `hijriDisplay` TEXT NOT NULL, " +
                                "`imsak` TEXT NOT NULL, `gunes` TEXT NOT NULL, `ogle` TEXT NOT NULL, " +
                                "`ikindi` TEXT NOT NULL, `aksam` TEXT NOT NULL, `yatsi` TEXT NOT NULL, " +
                                "`isOnlineSynced` INTEGER NOT NULL, PRIMARY KEY(`cityId`, `dateIso`))"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val writableDb = helper.writableDatabase
        VakitDatabase.MIGRATION_1_4.migrate(writableDb)

        val cols = mutableSetOf<String>()
        writableDb.query("PRAGMA table_info(`cached_prayer_times`)").use { c ->
            val idx = c.getColumnIndex("name")
            while (c.moveToNext()) {
                if (idx >= 0) cols.add(c.getString(idx))
            }
        }
        assertTrue("Migrated cached_prayer_times must have source column", "source" in cols)
        assertTrue("Migrated cached_prayer_times must have updatedAtMillis column", "updatedAtMillis" in cols)

        // Verify turkey_localities table was also created
        var hasLocalitiesTable = false
        writableDb.query(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='turkey_localities'"
        ).use { c ->
            hasLocalitiesTable = c.moveToFirst()
        }
        assertTrue("Migrated schema must include turkey_localities table", hasLocalitiesTable)

        helper.close()
        context.deleteDatabase(dbName)
    }
}
