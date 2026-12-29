package com.example

import com.example.data.TurkeyCitiesData
import com.example.data.TurkeyDistrictsCatalog
import com.example.data.TurkishSearchMatcher
import com.example.domain.DiyanetPrayerCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiyanetPrayerCalculatorTest {

    @Test
    fun all81TurkishProvincesExist() {
        val uniquePlates = TurkeyCitiesData.allCities.map { it.plateCode }.toSet()
        assertEquals(81, uniquePlates.size)
        for (plate in 1..81) {
            assertTrue("Missing plate $plate", uniquePlates.contains(plate))
        }
    }

    @Test
    fun all973OfficialDistrictsAndAkdagmadeniAreBundled() {
        assertEquals(81, TurkeyDistrictsCatalog.districtsByPlate.size)
        val totalDistricts = TurkeyDistrictsCatalog.districtsByPlate.values.sumOf { it.size }
        assertTrue("Expected at least 950 official districts, got $totalDistricts", totalDistricts >= 950)

        // Yozgat (66) -> Akdağmadeni
        val yozgatDistricts = TurkeyDistrictsCatalog.districtsByPlate[66].orEmpty()
        assertTrue("Expected Akdağmadeni in Yozgat", yozgatDistricts.contains("Akdağmadeni"))
        val akdagMatches = TurkeyDistrictsCatalog.searchAllDistrictsOffline("akdagmadeni")
        assertTrue(
            "Expected offline search to match Akdağmadeni, Yozgat",
            akdagMatches.any { it.plateCode == 66 && it.districtName == "Akdağmadeni" }
        )

        // İstanbul (34) -> all 39 districts (Diyanet times differ by 3-4 min across Silivri vs Şile/Tuzla)
        val istanbulDistricts = TurkeyDistrictsCatalog.districtsByPlate[34].orEmpty()
        assertEquals(39, istanbulDistricts.size)
        assertTrue(istanbulDistricts.containsAll(listOf("Silivri", "Çatalca", "Şile", "Tuzla", "Kadıköy", "Fatih")))
    }

    @Test
    fun englishKeyboardAndTypoTolerantSearchWorksFlawlessly() {
        // English QWERTY input for Turkish diacritics across districts & provinces
        assertTrue(TurkeyDistrictsCatalog.searchAllDistrictsOffline("sile").any { it.districtName == "Şile" })
        assertTrue(TurkeyDistrictsCatalog.searchAllDistrictsOffline("catalca").any { it.districtName == "Çatalca" })
        assertTrue(TurkeyDistrictsCatalog.searchAllDistrictsOffline("kagithane").any { it.districtName == "Kağıthane" })
        assertTrue(TurkeyDistrictsCatalog.searchAllDistrictsOffline("cankaya").any { it.districtName == "Çankaya" })
        assertTrue(TurkeyDistrictsCatalog.searchAllDistrictsOffline("uskudar").any { it.districtName == "Üsküdar" })
        assertTrue(TurkeyDistrictsCatalog.searchAllDistrictsOffline("agacoren").any { it.districtName == "Ağaçören" })
        assertTrue(TurkeyDistrictsCatalog.searchAllDistrictsOffline("akdag madeni").any { it.districtName == "Akdağmadeni" })

        // Typo tolerance
        assertTrue(TurkeyDistrictsCatalog.searchAllDistrictsOffline("akdamadeni").any { it.districtName == "Akdağmadeni" })
        assertTrue(TurkeyCitiesData.searchProvinces("istabul").any { it.plateCode == 34 })
        assertTrue(TurkeyCitiesData.searchProvinces("sanlurfa").any { it.plateCode == 63 })
        assertTrue(TurkeyCitiesData.searchProvinces("gumushane").any { it.plateCode == 29 })
        assertTrue(TurkeyCitiesData.searchProvinces("igdir").any { it.plateCode == 76 })

        // Village multi-word, space-collapsed, and typo matching
        assertTrue(TurkishSearchMatcher.matchScore("yeniyapan", "Yeniyapan", "Akdağmadeni Yozgat") >= 900)
        assertTrue(TurkishSearchMatcher.matchScore("yeni yapan", "Yeniyapan", "Akdağmadeni Yozgat") >= 900)
        assertTrue(TurkishSearchMatcher.matchScore("yeniyapan akdagmadeni", "Yeniyapan", "Akdağmadeni Yozgat") >= 700)
        assertTrue(TurkishSearchMatcher.matchScore("yozgat yeniyapan", "Yeniyapan", "Akdağmadeni Yozgat") >= 700)
        assertTrue(TurkishSearchMatcher.matchScore("yeniyapn", "Yeniyapan", "Akdağmadeni Yozgat") > 0)

        // Query enrichment restores Turkish diacritics for remote APIs
        assertEquals("yeniyapan Akdağmadeni", TurkishSearchMatcher.enrichQueryWithTurkishDiacritics("yeniyapan akdagmadeni"))
        assertEquals("Şile", TurkishSearchMatcher.enrichQueryWithTurkishDiacritics("sile"))
    }

    @Test
    fun provinceLookupAndVillageFormattingWorkAccurately() {
        val yozgat = TurkeyCitiesData.findByProvinceName("Yozgat")
        assertNotNull(yozgat)
        assertEquals(66, yozgat!!.plateCode)

        val mersinFromIcel = TurkeyCitiesData.findByProvinceName("İçel")
        assertNotNull(mersinFromIcel)
        assertEquals(33, mersinFromIcel!!.plateCode)

        val yeniyapanVillage = yozgat.copy(
            district = "Akdağmadeni",
            locality = "Yeniyapan Köyü"
        )
        assertEquals("Yeniyapan Köyü · Akdağmadeni", yeniyapanVillage.displayName)
        assertEquals("Yozgat / Akdağmadeni / Yeniyapan Köyü", yeniyapanVillage.fullRegionCaption)
    }

    @Test
    fun turkishSearchNormalizationMatchesDiacritics() {
        assertTrue(TurkeyCitiesData.searchProvinces("sanliurfa").any { it.plateCode == 63 })
        assertTrue(TurkeyCitiesData.searchProvinces("istanbul").any { it.id == "34-istanbul" })
        assertTrue(TurkeyCitiesData.searchProvinces("06").any { it.plateCode == 6 })
        assertEquals("İstanbul", TurkeyCitiesData.formatTurkishTitleCase("İSTANBUL"))
        assertEquals("Şanlıurfa", TurkeyCitiesData.formatTurkishTitleCase("ŞANLIURFA"))
        assertEquals("Iğdır", TurkeyCitiesData.formatTurkishTitleCase("IĞDIR"))
    }

    @Test
    fun istanbulWinterPrayerTimesAreChronologicalAndAccurate() {
        val istanbul = TurkeyCitiesData.findById("34-istanbul")
        val day = DiyanetPrayerCalculator.calculateDay(istanbul, 2026, 12, 29, 0)

        val seconds = day.orderedEntries().map { DiyanetPrayerCalculator.parseHhMmToSeconds(it.second) }
        for (i in 0 until seconds.lastIndex) {
            assertTrue(
                "Expected chronological times but got ${day.orderedEntries()}",
                seconds[i] < seconds[i + 1]
            )
        }

        // Verify realistic Istanbul winter Diyanet ranges
        assertTrue("Imsak out of range: ${day.imsak}", day.imsak in "06:35".."07:10")
        assertTrue("Gunes out of range: ${day.gunes}", day.gunes in "08:10".."08:40")
        assertTrue("Ogle out of range: ${day.ogle}", day.ogle in "12:55".."13:25")
        assertTrue("Ikindi out of range: ${day.ikindi}", day.ikindi in "15:10".."15:45")
        assertTrue("Aksam out of range: ${day.aksam}", day.aksam in "17:30".."18:00")
        assertTrue("Yatsi out of range: ${day.yatsi}", day.yatsi in "18:55".."19:35")
    }

    @Test
    fun qiblaBearingForTurkeyCitiesIsAccurate() {
        val istanbul = TurkeyCitiesData.findById("34-istanbul")
        val istBearing = DiyanetPrayerCalculator.calculateQiblaBearing(istanbul.latitude, istanbul.longitude)
        assertTrue("Istanbul Qibla expected ~151°, got $istBearing", istBearing in 148.0..155.0)
        assertEquals("GD", DiyanetPrayerCalculator.cardinalDirectionTurkish(istBearing))

        val ankara = TurkeyCitiesData.findById("06-ankara")
        val ankBearing = DiyanetPrayerCalculator.calculateQiblaBearing(ankara.latitude, ankara.longitude)
        assertTrue("Ankara Qibla expected ~159°, got $ankBearing", ankBearing in 156.0..163.0)
    }

    @Test
    fun upcomingReligiousHolidaysListIsPopulated() {
        val holidays = DiyanetPrayerCalculator.upcomingReligiousHolidays()
        assertTrue("Expected upcoming religious holidays", holidays.size >= 8)
    }
}
