package com.example.data

import com.example.model.TurkishCity
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object TurkeyCitiesData {

    /**
     * All 81 Turkish provinces (01 Adana – 81 Düzce) with coordinates, elevation,
     * and common official Diyanet SehirID seeds (automatically verified & supplemented
     * from Diyanet /sehirler/2 and cached in Room SQLite).
     */
    val provinces81: List<TurkishCity> = listOf(
        TurkishCity("01-adana", 1, "Adana", null, 37.0000, 35.3213, 25.0, "500"),
        TurkishCity("02-adiyaman", 2, "Adıyaman", null, 37.7648, 38.2786, 670.0, "501"),
        TurkishCity("03-afyonkarahisar", 3, "Afyonkarahisar", null, 38.7507, 30.5567, 1020.0, "502"),
        TurkishCity("04-agri", 4, "Ağrı", null, 39.7191, 43.0503, 1640.0, "503"),
        TurkishCity("05-amasya", 5, "Amasya", null, 40.6499, 35.8353, 410.0, "505"),
        TurkishCity("06-ankara", 6, "Ankara", null, 39.9334, 32.8597, 890.0, "506", "9206"),
        TurkishCity("07-antalya", 7, "Antalya", null, 36.8969, 30.7133, 40.0, "507"),
        TurkishCity("08-artvin", 8, "Artvin", null, 41.1828, 41.8183, 620.0, "509"),
        TurkishCity("09-aydin", 9, "Aydın", null, 37.8560, 27.8416, 65.0, "510"),
        TurkishCity("10-balikesir", 10, "Balıkesir", null, 39.6484, 27.8826, 140.0, "511"),
        TurkishCity("11-bilecik", 11, "Bilecik", null, 40.1451, 29.9799, 515.0, "515"),
        TurkishCity("12-bingol", 12, "Bingöl", null, 38.8854, 40.4980, 1150.0, "516"),
        TurkishCity("13-bitlis", 13, "Bitlis", null, 38.4006, 42.1095, 1545.0, "517"),
        TurkishCity("14-bolu", 14, "Bolu", null, 40.7350, 31.6061, 725.0, "518"),
        TurkishCity("15-burdur", 15, "Burdur", null, 37.7203, 30.2908, 950.0, "519"),
        TurkishCity("16-bursa", 16, "Bursa", null, 40.1885, 29.0610, 155.0, "520"),
        TurkishCity("17-canakkale", 17, "Çanakkale", null, 40.1553, 26.4142, 10.0, "521"),
        TurkishCity("18-cankiri", 18, "Çankırı", null, 40.6013, 33.6134, 730.0, "522"),
        TurkishCity("19-corum", 19, "Çorum", null, 40.5506, 34.9556, 800.0, "523"),
        TurkishCity("20-denizli", 20, "Denizli", null, 37.7765, 29.0864, 355.0, "524"),
        TurkishCity("21-diyarbakir", 21, "Diyarbakır", null, 37.9144, 40.2306, 675.0, "525"),
        TurkishCity("22-edirne", 22, "Edirne", null, 41.6771, 26.5557, 45.0, "527"),
        TurkishCity("23-elazig", 23, "Elazığ", null, 38.6810, 39.2264, 1065.0, "528"),
        TurkishCity("24-erzincan", 24, "Erzincan", null, 39.7500, 39.5000, 1185.0, "529"),
        TurkishCity("25-erzurum", 25, "Erzurum", null, 39.9043, 41.2679, 1890.0, "530"),
        TurkishCity("26-eskisehir", 26, "Eskişehir", null, 39.7767, 30.5206, 790.0, "531"),
        TurkishCity("27-gaziantep", 27, "Gaziantep", null, 37.0662, 37.3833, 850.0, "532"),
        TurkishCity("28-giresun", 28, "Giresun", null, 40.9128, 38.3895, 20.0, "533"),
        TurkishCity("29-gumushane", 29, "Gümüşhane", null, 40.4603, 39.4814, 1210.0, "534"),
        TurkishCity("30-hakkari", 30, "Hakkari", null, 37.5744, 43.7408, 1720.0, "535"),
        TurkishCity("31-hatay", 31, "Hatay", null, 36.2023, 36.1613, 85.0, "536"),
        TurkishCity("32-isparta", 32, "Isparta", null, 37.7648, 30.5566, 1035.0, "538"),
        TurkishCity("33-mersin", 33, "Mersin", null, 36.8121, 34.6415, 10.0, "559"),
        TurkishCity("34-istanbul", 34, "İstanbul", null, 41.0082, 28.9784, 40.0, "539", "9541"),
        TurkishCity("35-izmir", 35, "İzmir", null, 38.4237, 27.1428, 25.0, "540", "9560"),
        TurkishCity("36-kars", 36, "Kars", null, 40.6013, 43.0975, 1760.0, "544"),
        TurkishCity("37-kastamonu", 37, "Kastamonu", null, 41.3887, 33.7827, 775.0, "545"),
        TurkishCity("38-kayseri", 38, "Kayseri", null, 38.7312, 35.4787, 1055.0, "546"),
        TurkishCity("39-kirklareli", 39, "Kırklareli", null, 41.7333, 27.2167, 205.0, "549"),
        TurkishCity("40-kirsehir", 40, "Kırşehir", null, 39.1425, 34.1709, 985.0, "550"),
        TurkishCity("41-kocaeli", 41, "Kocaeli", null, 40.7654, 29.9408, 75.0, "551"),
        TurkishCity("42-konya", 42, "Konya", null, 37.8746, 32.4932, 1020.0, "552"),
        TurkishCity("43-kutahya", 43, "Kütahya", null, 39.4167, 29.9833, 960.0, "553"),
        TurkishCity("44-malatya", 44, "Malatya", null, 38.3552, 38.3095, 950.0, "554"),
        TurkishCity("45-manisa", 45, "Manisa", null, 38.6191, 27.4289, 75.0, "555"),
        TurkishCity("46-kahramanmaras", 46, "Kahramanmaraş", null, 37.5858, 36.9371, 565.0, "541"),
        TurkishCity("47-mardin", 47, "Mardin", null, 37.3212, 40.7245, 1080.0, "556"),
        TurkishCity("48-mugla", 48, "Muğla", null, 37.2153, 28.3636, 660.0, "557"),
        TurkishCity("49-mus", 49, "Muş", null, 38.7432, 41.5064, 1350.0, "558"),
        TurkishCity("50-nevsehir", 50, "Nevşehir", null, 38.6244, 34.7239, 1255.0, "560"),
        TurkishCity("51-nigde", 51, "Niğde", null, 37.9667, 34.6833, 1230.0, "561"),
        TurkishCity("52-ordu", 52, "Ordu", null, 40.9839, 37.8764, 25.0, "562"),
        TurkishCity("53-rize", 53, "Rize", null, 41.0201, 40.5234, 15.0, "564"),
        TurkishCity("54-sakarya", 54, "Sakarya", null, 40.7569, 30.3781, 35.0, "565"),
        TurkishCity("55-samsun", 55, "Samsun", null, 41.2867, 36.3300, 20.0, "566"),
        TurkishCity("56-siirt", 56, "Siirt", null, 37.9333, 41.9500, 895.0, "567"),
        TurkishCity("57-sinop", 57, "Sinop", null, 42.0231, 35.1531, 30.0, "568"),
        TurkishCity("58-sivas", 58, "Sivas", null, 39.7477, 37.0179, 1285.0, "569"),
        TurkishCity("59-tekirdag", 59, "Tekirdağ", null, 40.9833, 27.5167, 35.0, "571"),
        TurkishCity("60-tokat", 60, "Tokat", null, 40.3167, 36.5500, 625.0, "572"),
        TurkishCity("61-trabzon", 61, "Trabzon", null, 41.0015, 39.7178, 35.0, "573"),
        TurkishCity("62-tunceli", 62, "Tunceli", null, 39.1079, 39.5401, 940.0, "574"),
        TurkishCity("63-sanliurfa", 63, "Şanlıurfa", null, 37.1674, 38.7955, 515.0, "570"),
        TurkishCity("64-usak", 64, "Uşak", null, 38.6823, 29.4082, 910.0, "575"),
        TurkishCity("65-van", 65, "Van", null, 38.4891, 43.4089, 1725.0, "576"),
        TurkishCity("66-yozgat", 66, "Yozgat", null, 39.8181, 34.8147, 1300.0, "578"),
        TurkishCity("67-zonguldak", 67, "Zonguldak", null, 41.4564, 31.7987, 30.0, "579"),
        TurkishCity("68-aksaray", 68, "Aksaray", null, 38.3687, 34.0370, 980.0, "504"),
        TurkishCity("69-bayburt", 69, "Bayburt", null, 40.2552, 40.2249, 1555.0, "514"),
        TurkishCity("70-karaman", 70, "Karaman", null, 37.1759, 33.2287, 1035.0, "543"),
        TurkishCity("71-kirikkale", 71, "Kırıkkale", null, 39.8468, 33.5153, 740.0, "548"),
        TurkishCity("72-batman", 72, "Batman", null, 37.8812, 41.1351, 550.0, "513"),
        TurkishCity("73-sirnak", 73, "Şırnak", null, 37.5164, 42.4611, 1360.0, null),
        TurkishCity("74-bartin", 74, "Bartın", null, 41.6344, 32.3375, 25.0, "512"),
        TurkishCity("75-ardahan", 75, "Ardahan", null, 41.1105, 42.7022, 1810.0, "508"),
        TurkishCity("76-igdir", 76, "Iğdır", null, 39.9167, 44.0333, 855.0, "537"),
        TurkishCity("77-yalova", 77, "Yalova", null, 40.6500, 29.2667, 15.0, "577"),
        TurkishCity("78-karabuk", 78, "Karabük", null, 41.2061, 32.6204, 280.0, "542"),
        TurkishCity("79-kilis", 79, "Kilis", null, 36.7184, 37.1212, 640.0, "547"),
        TurkishCity("80-osmaniye", 80, "Osmaniye", null, 37.0742, 36.2478, 120.0, "563"),
        TurkishCity("81-duzce", 81, "Düzce", null, 40.8438, 31.1565, 160.0, "526")
    )

    // Backwards-compatible alias plus offline district backups when offline before first sync
    val allCities: List<TurkishCity> = provinces81

    val defaultCity: TurkishCity = provinces81.first { it.plateCode == 34 }

    fun offlineFallbackDistrictsFor(province: TurkishCity): List<String> =
        TurkeyDistrictsCatalog.districtsByPlate[province.plateCode]
            ?: listOf("Merkez")

    fun findById(id: String?): TurkishCity =
        provinces81.firstOrNull { it.id == id } ?: defaultCity

    fun findByPlateCode(plateCode: Int): TurkishCity =
        provinces81.firstOrNull { it.plateCode == plateCode } ?: defaultCity

    fun findByProvinceName(rawName: String?): TurkishCity? {
        val norm = normalizeTurkish(rawName.orEmpty().trim())
            .removeSuffix(" ili")
            .removeSuffix(" vilayeti")
            .trim()
        if (norm.isEmpty()) return null
        if (norm == "icel") return findByPlateCode(33)
        if (norm == "afyon") return findByPlateCode(3)
        if (norm == "maras") return findByPlateCode(46)
        if (norm == "antep") return findByPlateCode(27)
        if (norm == "urfa") return findByPlateCode(63)
        return provinces81.firstOrNull { normalizeTurkish(it.province) == norm }
            ?: provinces81.firstOrNull {
                val p = normalizeTurkish(it.province)
                norm.contains(p) || p.contains(norm)
            }
    }

    fun searchProvinces(query: String): List<TurkishCity> {
        val cleaned = TurkishSearchMatcher.normalize(query)
        if (cleaned.isEmpty()) return provinces81
        return provinces81
            .mapNotNull { city ->
                val plateStr = city.plateCode.toString().padStart(2, '0')
                val score = when {
                    plateStr == cleaned || city.plateCode.toString() == cleaned -> 950
                    plateStr.startsWith(cleaned) -> 700
                    else -> TurkishSearchMatcher.matchScore(query, city.province)
                }
                if (score > 0) city to score else null
            }
            .sortedWith(compareByDescending<Pair<TurkishCity, Int>> { it.second }.thenBy { it.first.plateCode })
            .map { it.first }
    }

    fun search(query: String): List<TurkishCity> = searchProvinces(query)

    fun findNearest(latitude: Double, longitude: Double): TurkishCity {
        return provinces81.minByOrNull { city ->
            haversineKm(latitude, longitude, city.latitude, city.longitude)
        } ?: defaultCity
    }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1.0 - a))
    }

    fun normalizeTurkish(input: String): String = TurkishSearchMatcher.normalize(input)

    fun formatTurkishTitleCase(raw: String): String {
        val tr = Locale("tr", "TR")
        return raw.trim()
            .lowercase(tr)
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { ch -> ch.titlecase(tr) }
            }
    }
}
