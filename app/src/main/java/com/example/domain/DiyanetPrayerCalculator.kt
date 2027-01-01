package com.example.domain

import com.example.data.TurkeyCitiesData
import com.example.model.DailyPrayerTimes
import com.example.model.FastingCountdown
import com.example.model.NextPrayerCountdown
import com.example.model.PrayerType
import com.example.model.ReligiousHoliday
import com.example.model.TurkishCity
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure-Kotlin Diyanet İşleri Başkanlığı compatible astronomical prayer time engine.
 * Compatible with Android API 24+ (no java.time desugaring required).
 * Uses Turkey permanent UTC+3, Fajr 18°, Isha 17°, Shafi'i/Diyanet Asr (1x shadow),
 * elevation horizon dip, and Diyanet temkin offsets.
 */
object DiyanetPrayerCalculator {

    private const val TURKEY_UTC_OFFSET = 3.0
    private const val FAJR_ANGLE = 18.0
    private const val ISHA_ANGLE = 17.0
    const val KAABA_LAT = 21.4225
    const val KAABA_LON = 39.8262

    // Standard Diyanet temkin adjustments in minutes
    private const val TEMKIN_IMSAK = 0
    private const val TEMKIN_GUNES = -7
    private const val TEMKIN_OGLE = 5
    private const val TEMKIN_IKINDI = 4
    private const val TEMKIN_AKSAM = 7
    private const val TEMKIN_YATSI = 0

    val turkeyTimeZone: TimeZone = TimeZone.getTimeZone("Europe/Istanbul")

    private val turkishMonths = arrayOf(
        "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
        "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"
    )

    private val turkishDays = arrayOf(
        "", "Pazar", "Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi"
    )

    private val hijriMonths = arrayOf(
        "Muharrem", "Safer", "Rebiülevvel", "Rebiülahir",
        "Cemaziyelevvel", "Cemaziyelahir", "Receb", "Şaban",
        "Ramazan", "Şevval", "Zilkade", "Zilhicce"
    )

    fun nowInTurkey(): Calendar = Calendar.getInstance(turkeyTimeZone)

    fun calculateDay(
        city: TurkishCity,
        year: Int,
        month1Based: Int,
        dayOfMonth: Int,
        extraTemkinMinutes: Int = 0
    ): DailyPrayerTimes {
        val jd = julianDate(year, month1Based, dayOfMonth) - city.longitude / (15.0 * 24.0)

        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2.0 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = atan2Deg(cosDeg(e) * sinDeg(l), cosDeg(l)) / 15.0
        val eqTime = q / 15.0 - fixHour(ra)
        val decl = asinDeg(sinDeg(e) * sinDeg(l))

        val midDay = fixHour(12.0 - eqTime)
        val tzShift = TURKEY_UTC_OFFSET - city.longitude / 15.0

        val horizonAngle = 0.833 + 0.0347 * sqrt(city.elevationMeters.coerceAtLeast(0.0))

        val sunriseDiff = sunAngleTime(horizonAngle, city.latitude, decl)
        val sunsetDiff = sunriseDiff

        val sunriseRaw = midDay - sunriseDiff + tzShift
        val sunsetRaw = midDay + sunsetDiff + tzShift

        val nightDuration = (sunriseRaw + 24.0) - sunsetRaw

        val fajrDiff = sunAngleTime(FAJR_ANGLE, city.latitude, decl)
        val fajrRaw = if (fajrDiff.isNaN()) {
            sunriseRaw - nightDuration / 7.0
        } else {
            midDay - fajrDiff + tzShift
        }

        val ishaDiff = sunAngleTime(ISHA_ANGLE, city.latitude, decl)
        val ishaRaw = if (ishaDiff.isNaN()) {
            sunsetRaw + nightDuration / 7.0
        } else {
            midDay + ishaDiff + tzShift
        }

        val dhuhrRaw = midDay + tzShift
        val asrAltitudeDeg = acotDeg(1.0 + tanDeg(abs(city.latitude - decl)))
        val asrDiff = sunAngleTime(-asrAltitudeDeg, city.latitude, decl)
        val asrRaw = midDay + asrDiff + tzShift

        val imsakMin = toRoundedMinutes(fajrRaw) + TEMKIN_IMSAK + extraTemkinMinutes
        val gunesMin = toRoundedMinutes(sunriseRaw) + TEMKIN_GUNES + extraTemkinMinutes
        val ogleMin = toRoundedMinutes(dhuhrRaw) + TEMKIN_OGLE + extraTemkinMinutes
        val ikindiMin = toRoundedMinutes(asrRaw) + TEMKIN_IKINDI + extraTemkinMinutes
        val aksamMin = toRoundedMinutes(sunsetRaw) + TEMKIN_AKSAM + extraTemkinMinutes
        val yatsiMin = toRoundedMinutes(ishaRaw) + TEMKIN_YATSI + extraTemkinMinutes

        val cal = Calendar.getInstance(turkeyTimeZone).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, dayOfMonth)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }

        val dayName = turkishDays[cal.get(Calendar.DAY_OF_WEEK)]
        val monthName = turkishMonths[(month1Based - 1).coerceIn(0, 11)]
        val gregorianDisplay = "$dayOfMonth $monthName $year, $dayName"
        val hijri = gregorianToHijri(year, month1Based, dayOfMonth)
        val hijriDisplay = "${hijri.day} ${hijriMonths[(hijri.month - 1).coerceIn(0, 11)]} ${hijri.year}"

        return DailyPrayerTimes(
            dateIso = formatIsoDate(year, month1Based, dayOfMonth),
            cityId = city.id,
            gregorianDisplay = gregorianDisplay,
            hijriDisplay = hijriDisplay,
            imsak = formatMinutes(imsakMin),
            gunes = formatMinutes(gunesMin),
            ogle = formatMinutes(ogleMin),
            ikindi = formatMinutes(ikindiMin),
            aksam = formatMinutes(aksamMin),
            yatsi = formatMinutes(yatsiMin),
            isOnlineSynced = false
        )
    }

    fun calculateMonth(
        city: TurkishCity,
        year: Int,
        month1Based: Int,
        extraTemkinMinutes: Int = 0
    ): List<DailyPrayerTimes> {
        val cal = Calendar.getInstance(turkeyTimeZone).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return (1..daysInMonth).map { day ->
            calculateDay(city, year, month1Based, day, extraTemkinMinutes)
        }
    }

    const val RECENTLY_CALLED_WINDOW_SECONDS: Int = 5 * 60

    /**
     * Returns the prayer whose adhan entered within the last 5 minutes ([0, 300) seconds),
     * together with elapsed seconds since entry, or null when outside that 5-minute window.
     */
    fun findRecentlyCalledPrayer(
        today: DailyPrayerTimes,
        now: Calendar = nowInTurkey()
    ): Pair<PrayerType, Int>? {
        val nowSeconds = now.get(Calendar.HOUR_OF_DAY) * 3600 +
            now.get(Calendar.MINUTE) * 60 +
            now.get(Calendar.SECOND)

        for ((type, hhmm) in today.orderedEntries()) {
            val prayerSec = parseHhMmToSeconds(hhmm)
            val elapsed = nowSeconds - prayerSec
            if (elapsed in 0 until RECENTLY_CALLED_WINDOW_SECONDS) {
                return type to elapsed
            }
        }

        // Midnight wraparound: e.g. Yatsı at 23:57 and clock at 00:01
        if (nowSeconds < RECENTLY_CALLED_WINDOW_SECONDS) {
            val yatsiSec = parseHhMmToSeconds(today.yatsi)
            val wrappedElapsed = (nowSeconds + 86400) - yatsiSec
            if (wrappedElapsed in 0 until RECENTLY_CALLED_WINDOW_SECONDS) {
                return PrayerType.YATSI to wrappedElapsed
            }
        }
        return null
    }

    fun computeCountdown(
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes,
        now: Calendar = nowInTurkey()
    ): NextPrayerCountdown {
        val nowSeconds = now.get(Calendar.HOUR_OF_DAY) * 3600 +
            now.get(Calendar.MINUTE) * 60 +
            now.get(Calendar.SECOND)

        val entries = today.orderedEntries().map { (type, hhmm) ->
            Triple(type, hhmm, parseHhMmToSeconds(hhmm))
        }

        val nextIdx = entries.indexOfFirst { it.third > nowSeconds }
        val recentlyCalled = findRecentlyCalledPrayer(today, now)
        val nowMillis = now.timeInMillis

        return if (nextIdx == -1) {
            // After Yatsı -> counting down to tomorrow's İmsak
            val prevSec = entries.last().third
            val nextSec = parseHhMmToSeconds(tomorrow.imsak) + 86400
            val totalPeriod = (nextSec - prevSec).coerceAtLeast(1)
            val remaining = (nextSec - nowSeconds).coerceAtLeast(0)
            val progress = ((nowSeconds - prevSec).toFloat() / totalPeriod.toFloat()).coerceIn(0f, 1f)
            NextPrayerCountdown(
                currentPeriod = PrayerType.YATSI,
                nextPrayer = PrayerType.IMSAK,
                nextPrayerTime = tomorrow.imsak,
                remainingHours = remaining / 3600,
                remainingMinutes = (remaining % 3600) / 60,
                remainingSeconds = remaining % 60,
                periodProgress = progress,
                targetEpochMillis = nowMillis + remaining * 1_000L,
                recentlyCalledPrayer = recentlyCalled?.first,
                recentlyCalledElapsedSeconds = recentlyCalled?.second ?: 0
            )
        } else if (nextIdx == 0) {
            // Before today's İmsak -> still in Yatsı period from previous night
            val prevSec = parseHhMmToSeconds(today.yatsi) - 86400
            val nextSec = entries[0].third
            val totalPeriod = (nextSec - prevSec).coerceAtLeast(1)
            val remaining = (nextSec - nowSeconds).coerceAtLeast(0)
            val progress = ((nowSeconds - prevSec).toFloat() / totalPeriod.toFloat()).coerceIn(0f, 1f)
            NextPrayerCountdown(
                currentPeriod = PrayerType.YATSI,
                nextPrayer = PrayerType.IMSAK,
                nextPrayerTime = entries[0].second,
                remainingHours = remaining / 3600,
                remainingMinutes = (remaining % 3600) / 60,
                remainingSeconds = remaining % 60,
                periodProgress = progress,
                targetEpochMillis = nowMillis + remaining * 1_000L,
                recentlyCalledPrayer = recentlyCalled?.first,
                recentlyCalledElapsedSeconds = recentlyCalled?.second ?: 0
            )
        } else {
            val prev = entries[nextIdx - 1]
            val next = entries[nextIdx]
            val totalPeriod = (next.third - prev.third).coerceAtLeast(1)
            val remaining = (next.third - nowSeconds).coerceAtLeast(0)
            val progress = ((nowSeconds - prev.third).toFloat() / totalPeriod.toFloat()).coerceIn(0f, 1f)
            NextPrayerCountdown(
                currentPeriod = prev.first,
                nextPrayer = next.first,
                nextPrayerTime = next.second,
                remainingHours = remaining / 3600,
                remainingMinutes = (remaining % 3600) / 60,
                remainingSeconds = remaining % 60,
                periodProgress = progress,
                targetEpochMillis = nowMillis + remaining * 1_000L,
                recentlyCalledPrayer = recentlyCalled?.first,
                recentlyCalledElapsedSeconds = recentlyCalled?.second ?: 0
            )
        }
    }

    /**
     * Detects whether the given date falls in Ramadan (9th Hijri month).
     * Prefers official Diyanet Hijri text when available; otherwise uses the civil Hijri engine.
     */
    fun isRamadanDate(
        now: Calendar = nowInTurkey(),
        hijriDisplay: String? = null
    ): Boolean {
        val cleanHijri = hijriDisplay?.trim().orEmpty()
        if (cleanHijri.isNotEmpty()) {
            if (cleanHijri.contains("Ramazan", ignoreCase = true) ||
                cleanHijri.contains("Ramadan", ignoreCase = true)
            ) {
                return true
            }
            if (hijriMonths.any { cleanHijri.contains(it, ignoreCase = true) }) {
                return false
            }
        }
        val hijri = gregorianToHijri(
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH) + 1,
            now.get(Calendar.DAY_OF_MONTH)
        )
        return hijri.month == 9
    }

    /**
     * Smart İftar / Sahur countdown:
     * - Between İmsak and Akşam -> counts down cleanly to today's İftar (Akşam)
     * - Before today's İmsak -> counts down cleanly to today's Sahur (İmsak)
     * - After today's Akşam -> counts down cleanly to tomorrow's Sahur (İmsak)
     */
    fun computeFastingCountdown(
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes,
        now: Calendar = nowInTurkey()
    ): FastingCountdown {
        val nowSeconds = now.get(Calendar.HOUR_OF_DAY) * 3600 +
            now.get(Calendar.MINUTE) * 60 +
            now.get(Calendar.SECOND)
        val nowMillis = now.timeInMillis

        val todayImsakSec = parseHhMmToSeconds(today.imsak)
        val todayAksamSec = parseHhMmToSeconds(today.aksam)

        return when {
            nowSeconds in todayImsakSec until todayAksamSec -> {
                val total = (todayAksamSec - todayImsakSec).coerceAtLeast(1)
                val remaining = (todayAksamSec - nowSeconds).coerceAtLeast(0)
                val progress = ((nowSeconds - todayImsakSec).toFloat() / total.toFloat()).coerceIn(0f, 1f)
                FastingCountdown(
                    isIftarTarget = true,
                    targetTitle = "İftara Kalan",
                    targetDative = "İftara",
                    targetTime = today.aksam,
                    fromLabel = "İmsak",
                    toLabel = "İftar",
                    remainingHours = remaining / 3600,
                    remainingMinutes = (remaining % 3600) / 60,
                    remainingSeconds = remaining % 60,
                    periodProgress = progress,
                    targetEpochMillis = nowMillis + remaining * 1_000L
                )
            }
            nowSeconds < todayImsakSec -> {
                val prevAksamSec = todayAksamSec - 86400
                val total = (todayImsakSec - prevAksamSec).coerceAtLeast(1)
                val remaining = (todayImsakSec - nowSeconds).coerceAtLeast(0)
                val progress = ((nowSeconds - prevAksamSec).toFloat() / total.toFloat()).coerceIn(0f, 1f)
                FastingCountdown(
                    isIftarTarget = false,
                    targetTitle = "Sahura Kalan",
                    targetDative = "Sahura",
                    targetTime = today.imsak,
                    fromLabel = "İftar",
                    toLabel = "Sahur",
                    remainingHours = remaining / 3600,
                    remainingMinutes = (remaining % 3600) / 60,
                    remainingSeconds = remaining % 60,
                    periodProgress = progress,
                    targetEpochMillis = nowMillis + remaining * 1_000L
                )
            }
            else -> {
                val tomorrowImsakSec = parseHhMmToSeconds(tomorrow.imsak) + 86400
                val total = (tomorrowImsakSec - todayAksamSec).coerceAtLeast(1)
                val remaining = (tomorrowImsakSec - nowSeconds).coerceAtLeast(0)
                val progress = ((nowSeconds - todayAksamSec).toFloat() / total.toFloat()).coerceIn(0f, 1f)
                FastingCountdown(
                    isIftarTarget = false,
                    targetTitle = "Sahura Kalan",
                    targetDative = "Sahura",
                    targetTime = tomorrow.imsak,
                    fromLabel = "İftar",
                    toLabel = "Sahur",
                    remainingHours = remaining / 3600,
                    remainingMinutes = (remaining % 3600) / 60,
                    remainingSeconds = remaining % 60,
                    periodProgress = progress,
                    targetEpochMillis = nowMillis + remaining * 1_000L
                )
            }
        }
    }

    /**
     * Compact Turkish remaining time label for notifications & headers:
     * e.g. "1 sa 12 dk", "45 dk", "2 sa", "< 1 dk"
     */
    fun formatTurkishShortRemaining(hours: Int, minutes: Int): String {
        val h = hours.coerceAtLeast(0)
        val m = minutes.coerceAtLeast(0)
        return when {
            h > 0 && m > 0 -> "$h sa $m dk"
            h > 0 -> "$h sa"
            m > 0 -> "$m dk"
            else -> "1 dk'dan az"
        }
    }

    fun calculateQiblaBearing(latitude: Double, longitude: Double): Double {
        if (!latitude.isFinite() || !longitude.isFinite()) return 151.0
        val phi1 = Math.toRadians(latitude)
        val phi2 = Math.toRadians(KAABA_LAT)
        val dLambda = Math.toRadians(KAABA_LON - longitude)
        val y = sin(dLambda)
        val x = cos(phi1) * tan(phi2) - sin(phi1) * cos(dLambda)
        val bearing = (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
        return if (bearing.isFinite()) bearing else 151.0
    }

    fun distanceToKaabaKm(latitude: Double, longitude: Double): Int {
        if (!latitude.isFinite() || !longitude.isFinite()) return 0
        val dist = TurkeyCitiesData.haversineKm(latitude, longitude, KAABA_LAT, KAABA_LON)
        return if (dist.isFinite()) dist.roundToInt().coerceAtLeast(0) else 0
    }

    fun cardinalDirectionTurkish(degrees: Double): String {
        if (!degrees.isFinite()) return "K"
        val normalized = ((degrees % 360.0) + 360.0) % 360.0
        val dirs = arrayOf("K", "KD", "D", "GD", "G", "GB", "B", "KB")
        val idx = (((normalized + 22.5) / 45.0).toInt() % 8).coerceIn(0, 7)
        return dirs[idx]
    }

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double =
        TurkeyCitiesData.haversineKm(lat1, lon1, lat2, lon2)

    /**
     * Computes a smooth spherical great-circle (geodesic) polyline from [latitude]/[longitude]
     * directly to the Holy Kaaba (21.4225° N, 39.8262° E) for map rendering.
     */
    fun computeGeodesicPathToKaaba(
        latitude: Double,
        longitude: Double,
        segments: Int = 32
    ): List<Pair<Double, Double>> {
        val steps = segments.coerceIn(4, 128)
        val lat1 = Math.toRadians(latitude.coerceIn(-85.0, 85.0))
        val lon1 = Math.toRadians(longitude)
        val lat2 = Math.toRadians(KAABA_LAT)
        val lon2 = Math.toRadians(KAABA_LON)

        val x1 = cos(lat1) * cos(lon1)
        val y1 = cos(lat1) * sin(lon1)
        val z1 = sin(lat1)

        val x2 = cos(lat2) * cos(lon2)
        val y2 = cos(lat2) * sin(lon2)
        val z2 = sin(lat2)

        val dot = (x1 * x2 + y1 * y2 + z1 * z2).coerceIn(-1.0, 1.0)
        val omega = acos(dot)
        if (omega < 1e-6) {
            return listOf(latitude to longitude, KAABA_LAT to KAABA_LON)
        }
        val sinOmega = sin(omega)

        return (0..steps).map { i ->
            val f = i.toDouble() / steps.toDouble()
            val a = sin((1.0 - f) * omega) / sinOmega
            val b = sin(f * omega) / sinOmega
            val x = a * x1 + b * x2
            val y = a * y1 + b * y2
            val z = a * z1 + b * z2
            val lat = Math.toDegrees(atan2(z, sqrt(x * x + y * y)))
            val lon = Math.toDegrees(atan2(y, x))
            lat to lon
        }
    }

    data class SolarPosition(
        val azimuthDeg: Double,
        val altitudeDeg: Double
    )

    data class SolarQiblaGuide(
        val sunAzimuthDeg: Double,
        val sunAltitudeDeg: Double,
        val shadowAzimuthDeg: Double,
        val qiblaBearingDeg: Double,
        /** Signed shortest angle from Sun azimuth to Qibla bearing (-180..+180; + = sağa, - = sola). */
        val qiblaRelativeToSunDeg: Double,
        val isSunVisible: Boolean,
        /** Local HH:mm today when Sun or Shadow aligns with Qibla direction, if it occurs in daylight. */
        val alignmentTimeHhMm: String?,
        val alignmentViaShadow: Boolean,
        val guidanceTitle: String,
        val guidanceDetail: String
    )

    /**
     * Pure-Kotlin NOAA/Meeus solar position (azimuth clockwise from True North 0..360°,
     * altitude above horizon -90..+90°) accurate to < 0.05° worldwide, API 24+ safe.
     */
    fun calculateSolarPosition(
        latitude: Double,
        longitude: Double,
        timeMillis: Long
    ): SolarPosition {
        val jd = timeMillis / 86_400_000.0 + 2440587.5
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2.0 * g))
        val e = 23.439 - 0.00000036 * d
        val raDeg = fixAngle(atan2Deg(cosDeg(e) * sinDeg(l), cosDeg(l)))
        val decl = asinDeg(sinDeg(e) * sinDeg(l))

        val gmst = fixAngle(280.46061837 + 360.98564736629 * d)
        val lst = fixAngle(gmst + longitude)
        val ha = normalizeSignedAngle(lst - raDeg)

        val sinAlt = sinDeg(latitude) * sinDeg(decl) +
            cosDeg(latitude) * cosDeg(decl) * cosDeg(ha)
        val altitude = asinDeg(sinAlt)

        val azY = -cosDeg(decl) * sinDeg(ha)
        val azX = sinDeg(decl) * cosDeg(latitude) -
            cosDeg(latitude) * 0.0 - cosDeg(decl) * sinDeg(latitude) * cosDeg(ha)
        val azimuth = fixAngle(atan2Deg(azY, azX))

        return SolarPosition(azimuthDeg = azimuth, altitudeDeg = altitude)
    }

    /**
     * Computes live Sun & Shadow Qibla verification guide (requires zero compass sensor).
     */
    fun computeSolarQiblaGuide(
        latitude: Double,
        longitude: Double,
        now: Calendar = nowInTurkey()
    ): SolarQiblaGuide {
        val qibla = calculateQiblaBearing(latitude, longitude)
        val pos = calculateSolarPosition(latitude, longitude, now.timeInMillis)
        val shadowAz = fixAngle(pos.azimuthDeg + 180.0)
        val relFromSun = normalizeSignedAngle(qibla - pos.azimuthDeg)
        val isVisible = pos.altitudeDeg > 0.5

        // Scan today's daylight minutes (every 2 min) to find when Sun or its Shadow aligns with Qibla
        val dayStart = (now.clone() as Calendar).apply {
            timeZone = turkeyTimeZone
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        var bestAlignmentMinute: Int? = null
        var bestDelta = 3.0
        var alignedViaShadow = false
        for (minute in 240..1260 step 2) {
            val sampleMs = dayStart.timeInMillis + minute * 60_000L
            val samplePos = calculateSolarPosition(latitude, longitude, sampleMs)
            if (samplePos.altitudeDeg <= 2.0) continue
            val sunDelta = abs(normalizeSignedAngle(qibla - samplePos.azimuthDeg))
            if (sunDelta < bestDelta) {
                bestDelta = sunDelta
                bestAlignmentMinute = minute
                alignedViaShadow = false
            }
            val shadowDelta = abs(normalizeSignedAngle(qibla - fixAngle(samplePos.azimuthDeg + 180.0)))
            if (shadowDelta < bestDelta) {
                bestDelta = shadowDelta
                bestAlignmentMinute = minute
                alignedViaShadow = true
            }
        }
        val alignmentTime = bestAlignmentMinute?.let { formatMinutes(it) }

        val absRel = if (relFromSun.isFinite()) abs(relFromSun).roundToInt() else 0
        val (title, detail) = when {
            !isVisible -> {
                val extra = if (alignmentTime != null) {
                    " Bugün saat $alignmentTime civarında güneş/gölge doğrudan Kıble hattıyla hizalanır."
                } else {
                    ""
                }
                "Güneş şu an ufkun altında" to
                    "Gündüz saatlerinde pusula sensörü olmadan güneş ve gölge yönüyle Kıbleyi doğrulayabilirsin.$extra"
            }
            absRel <= 5 -> {
                "Güneş doğrudan Kıble yönünde!" to
                    "Yüzünü güneşe döndüğünde doğrudan Kıbleye bakıyorsun. Çubuğun gölgesi tam tersi yönü gösterir."
            }
            absRel >= 175 -> {
                "Gölge doğrudan Kıble yönünde!" to
                    "Güneşi tam arkana al — dik bir çubuğun gölgesi doğrudan Kıbleyi gösterir."
            }
            relFromSun > 0 -> {
                "Güneşin ${absRel}° sağında" to
                    "Yüzünü güneşe dön, ardından saat yönünde (sağa) ${absRel}° çevril — Kıble orasıdır."
            }
            else -> {
                "Güneşin ${absRel}° solunda" to
                    "Yüzünü güneşe dön, ardından saat yönünün tersine (sola) ${absRel}° çevril — Kıble orasıdır."
            }
        }

        return SolarQiblaGuide(
            sunAzimuthDeg = pos.azimuthDeg,
            sunAltitudeDeg = pos.altitudeDeg,
            shadowAzimuthDeg = shadowAz,
            qiblaBearingDeg = qibla,
            qiblaRelativeToSunDeg = relFromSun,
            isSunVisible = isVisible,
            alignmentTimeHhMm = alignmentTime,
            alignmentViaShadow = alignedViaShadow,
            guidanceTitle = title,
            guidanceDetail = detail
        )
    }

    private fun normalizeSignedAngle(deg: Double): Double {
        var a = ((deg % 360.0) + 360.0) % 360.0
        if (a > 180.0) a -= 360.0
        return a
    }

    fun upcomingReligiousHolidays(now: Calendar = nowInTurkey()): List<ReligiousHoliday> {
        val todayStart = Calendar.getInstance(turkeyTimeZone).apply {
            set(Calendar.YEAR, now.get(Calendar.YEAR))
            set(Calendar.MONTH, now.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, now.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // Scan 365 days ahead using our Hijri engine to identify all major Turkish Diyanet religious days
        val found = mutableListOf<ReligiousHoliday>()
        val scan = todayStart.clone() as Calendar
        scan.add(Calendar.DAY_OF_YEAR, -5) // Include very recent days for context

        val matchedKeys = mutableSetOf<String>()
        for (offset in -5..365) {
            val y = scan.get(Calendar.YEAR)
            val m = scan.get(Calendar.MONTH) + 1
            val d = scan.get(Calendar.DAY_OF_MONTH)
            val dow = scan.get(Calendar.DAY_OF_WEEK)
            val h = gregorianToHijri(y, m, d)

            val match: Pair<String, String>? = when {
                h.month == 7 && d in 1..15 && h.day <= 7 && dow == Calendar.THURSDAY ->
                    "Regaip Kandili" to "Üç Ayların başlangıcında rahmet ve bereket gecesi"
                h.month == 7 && h.day == 26 ->
                    "Miraç Kandili" to "İsra ve Miraç mucizesinin idrak edildiği mübarek gece"
                h.month == 8 && h.day == 14 ->
                    "Berat Kandili" to "Ramazan'ın müjdecisi, bağışlanma ve arınma gecesi"
                h.month == 9 && h.day == 1 ->
                    "Ramazan Başlangıcı" to "On bir ayın sultanı Ramazan-ı Şerif'in ilk günü"
                h.month == 9 && h.day == 26 ->
                    "Kadir Gecesi" to "Bin aydan daha hayırlı olduğu müjdelenen mübarek gece"
                h.month == 10 && h.day == 1 ->
                    "Ramazan Bayramı (1. Gün)" to "Oruç ayının ardından şükür ve kardeşlik bayramı"
                h.month == 12 && h.day == 9 ->
                    "Arefe Günü" to "Kurban Bayramı arifesi ve dua günü"
                h.month == 12 && h.day == 10 ->
                    "Kurban Bayramı (1. Gün)" to "Paylaşma, yardımlaşma ve yakınlaşma bayramı"
                h.month == 1 && h.day == 1 ->
                    "Hicri Yılbaşı" to "Yeni Hicri yılın ilk günü (1 Muharrem)"
                h.month == 1 && h.day == 10 ->
                    "Aşure Günü" to "Muharrem ayının onuncu günü, bereket ve şükür günü"
                h.month == 3 && h.day == 11 ->
                    "Mevlid Kandili" to "Peygamber Efendimizin (s.a.v.) dünyayı teşrif gecesi"
                else -> null
            }

            if (match != null) {
                val uniqueKey = "${match.first}-${h.year}"
                if (matchedKeys.add(uniqueKey)) {
                    val monthName = turkishMonths[(m - 1).coerceIn(0, 11)]
                    val hMonthName = hijriMonths[(h.month - 1).coerceIn(0, 11)]
                    found.add(
                        ReligiousHoliday(
                            name = match.first,
                            hijriDisplay = "${h.day} $hMonthName ${h.year}",
                            gregorianIso = formatIsoDate(y, m, d),
                            gregorianDisplay = "$d $monthName $y",
                            daysRemaining = offset,
                            description = match.second
                        )
                    )
                }
            }
            scan.add(Calendar.DAY_OF_YEAR, 1)
        }
        return found.sortedBy { it.daysRemaining }
    }

    fun formatIsoDate(year: Int, month1Based: Int, dayOfMonth: Int): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month1Based, dayOfMonth)

    fun monthYearLabel(year: Int, month1Based: Int): String =
        "${turkishMonths[(month1Based - 1).coerceIn(0, 11)]} $year"

    fun parseHhMmToSeconds(hhmm: String): Int {
        val clean = hhmm.take(5)
        val parts = clean.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 3600 + m * 60
    }

    fun shiftHhMm(hhmm: String, deltaMinutes: Int): String {
        if (deltaMinutes == 0) return hhmm.take(5)
        val totalMin = (parseHhMmToSeconds(hhmm) / 60) + deltaMinutes
        return formatMinutes(totalMin)
    }

    private data class HijriDate(val year: Int, val month: Int, val day: Int)

    private fun gregorianToHijri(year: Int, month: Int, day: Int): HijriDate {
        // Kuwaitti / astronomical civil Hijri algorithm
        var m = month
        var y = year
        if (m < 3) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        var b = 2 - a + floor(a / 4.0)
        if (y < 1583) b = 0.0
        val jd = floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524
        val iyear = 10631.0 / 30.0
        val epochAstro = 1948084.0
        val shift1 = 8.01 / 60.0
        var z = jd - epochAstro
        val cyc = floor(z / 10631.0)
        z -= 10631.0 * cyc
        val j = floor((z - shift1) / iyear)
        val iy = (30 * cyc + j).toInt()
        z -= floor(j * iyear + shift1)
        var im = floor((z + 28.5001) / 29.5).toInt()
        if (im == 13) im = 12
        val id = (z - floor(29.5001 * im - 29)).toInt().coerceIn(1, 30)
        return HijriDate(iy, im.coerceIn(1, 12), id)
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun sunAngleTime(angle: Double, lat: Double, decl: Double): Double {
        val numerator = -sinDeg(angle) - sinDeg(lat) * sinDeg(decl)
        val denominator = cosDeg(lat) * cosDeg(decl)
        val ratio = numerator / denominator
        if (ratio < -1.0 || ratio > 1.0) return Double.NaN
        return acosDeg(ratio) / 15.0
    }

    private fun toRoundedMinutes(hours: Double): Int {
        if (!hours.isFinite()) return 0
        val normalized = fixHour(hours)
        return if (normalized.isFinite()) (normalized * 60.0).roundToInt() else 0
    }

    private fun formatMinutes(totalMinutes: Int): String {
        val wrapped = ((totalMinutes % 1440) + 1440) % 1440
        val h = wrapped / 60
        val m = wrapped % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    private fun fixAngle(a: Double): Double = a - 360.0 * floor(a / 360.0)
    private fun fixHour(a: Double): Double = a - 24.0 * floor(a / 24.0)
    private fun sinDeg(d: Double): Double = sin(d * PI / 180.0)
    private fun cosDeg(d: Double): Double = cos(d * PI / 180.0)
    private fun tanDeg(d: Double): Double = tan(d * PI / 180.0)
    private fun asinDeg(x: Double): Double = asin(x.coerceIn(-1.0, 1.0)) * 180.0 / PI
    private fun acosDeg(x: Double): Double = acos(x.coerceIn(-1.0, 1.0)) * 180.0 / PI
    private fun atan2Deg(y: Double, x: Double): Double = atan2(y, x) * 180.0 / PI
    private fun acotDeg(x: Double): Double = atan(1.0 / x) * 180.0 / PI
}
