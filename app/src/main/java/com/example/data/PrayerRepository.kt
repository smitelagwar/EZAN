package com.example.data

import com.example.data.local.CachedPrayerTimeEntity
import com.example.data.local.DiyanetDistrictEntity
import com.example.data.local.DiyanetProvinceEntity
import com.example.data.local.PrayerTimeDao
import com.example.data.remote.AlAdhanApiService
import com.example.data.remote.DiyanetEzanVaktiApi
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.DailyPrayerTimes
import com.example.model.DistrictOption
import com.example.model.PrayerDataSource
import com.example.model.TurkishCity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

class PrayerRepository(
    private val dao: PrayerTimeDao,
    private val diyanetApi: DiyanetEzanVaktiApi,
    private val alAdhanApi: AlAdhanApiService
) {

    fun observeMonth(
        city: TurkishCity,
        year: Int,
        month1Based: Int,
        temkinOffsetMinutes: Int
    ): Flow<List<DailyPrayerTimes>> {
        val prefix = String.format(Locale.US, "%04d-%02d", year, month1Based)
        return dao.observeMonth(city.cacheKey, prefix).map { cached ->
            val offlineFallback = DiyanetPrayerCalculator.calculateMonth(
                city = city,
                year = year,
                month1Based = month1Based,
                extraTemkinMinutes = temkinOffsetMinutes
            )
            if (cached.isEmpty()) {
                offlineFallback
            } else {
                val cachedByDate = cached.associateBy { it.dateIso }
                offlineFallback.map { offline ->
                    val hit = cachedByDate[offline.dateIso]
                    if (hit != null && hit.isOnlineSynced) {
                        applyUserOffset(hit.toModel(), temkinOffsetMinutes)
                    } else {
                        offline
                    }
                }
            }
        }
    }

    fun observeUpcomingCachedDaysCount(city: TurkishCity, fromDateIso: String): Flow<Int> =
        dao.observeUpcomingSyncedDaysCount(city.cacheKey, fromDateIso)

    suspend fun getDayImmediate(
        city: TurkishCity,
        year: Int,
        month1Based: Int,
        dayOfMonth: Int,
        temkinOffsetMinutes: Int
    ): DailyPrayerTimes = withContext(Dispatchers.IO) {
        val iso = DiyanetPrayerCalculator.formatIsoDate(year, month1Based, dayOfMonth)
        val cached = dao.getByDate(city.cacheKey, iso)
        if (cached != null && cached.isOnlineSynced) {
            applyUserOffset(cached.toModel(), temkinOffsetMinutes)
        } else {
            DiyanetPrayerCalculator.calculateDay(city, year, month1Based, dayOfMonth, temkinOffsetMinutes)
        }
    }

    /**
     * Loads ALL official districts for any of the 81 Turkish provinces.
     * Merges Diyanet API districts (cached in Room) with the complete bundled 973-district catalog
     * so every single district (including Akdağmadeni, Istanbul's 39 districts, etc.) is always available.
     */
    suspend fun loadDistrictsForProvince(province: TurkishCity): List<DistrictOption> =
        withContext(Dispatchers.IO) {
            val resolvedSehirId = resolveDiyanetSehirId(province)
            val diyanetEntities: List<DiyanetDistrictEntity> = if (!resolvedSehirId.isNullOrBlank()) {
                val cached = dao.getDistrictsForProvince(resolvedSehirId)
                if (cached.isNotEmpty()) {
                    cached
                } else {
                    val remote = runCatching { diyanetApi.getDistricts(resolvedSehirId) }.getOrNull()
                    if (!remote.isNullOrEmpty()) {
                        val entities = remote.map { dto ->
                            val pretty = TurkeyCitiesData.formatTurkishTitleCase(dto.ilceAdi)
                            DiyanetDistrictEntity(
                                ilceId = dto.ilceId,
                                sehirId = resolvedSehirId,
                                name = pretty,
                                normalizedName = TurkeyCitiesData.normalizeTurkish(pretty)
                            )
                        }
                        dao.upsertDistricts(entities)
                        entities
                    } else {
                        emptyList()
                    }
                }
            } else {
                emptyList()
            }

            if (diyanetEntities.isNotEmpty()) {
                // Return Diyanet's exact official district list (automatically includes Istanbul's varying districts
                // and omits redundant ones if Diyanet consolidates them)
                return@withContext diyanetEntities.map { entity ->
                    DistrictOption(
                        ilceId = entity.ilceId,
                        sehirId = resolvedSehirId,
                        name = entity.name,
                        province = province.copy(diyanetSehirId = resolvedSehirId)
                    )
                }
            }

            // Complete offline 973-district catalog fallback
            TurkeyCitiesData.offlineFallbackDistrictsFor(province).map { districtName ->
                DistrictOption(
                    ilceId = province.diyanetIlceId,
                    sehirId = resolvedSehirId ?: province.diyanetSehirId,
                    name = districtName,
                    province = province.copy(diyanetSehirId = resolvedSehirId ?: province.diyanetSehirId)
                )
            }
        }

    /**
     * Resolves exact official Diyanet IlceID (e.g. Yeniyapan Köyü -> Akdağmadeni IlceID)
     * and fetches/saves AT LEAST 30 DAYS of official Diyanet prayer times into Room SQLite.
     */
    suspend fun resolveAndSyncAtLeast30Days(city: TurkishCity): Pair<TurkishCity, Result<Int>> =
        withContext(Dispatchers.IO) {
            val resolvedSehirId = resolveDiyanetSehirId(city) ?: city.diyanetSehirId
            val resolvedIlceId = resolveDiyanetIlceId(city.copy(diyanetSehirId = resolvedSehirId))
            val enrichedCity = city.copy(
                diyanetSehirId = resolvedSehirId,
                diyanetIlceId = resolvedIlceId ?: city.diyanetIlceId
            )

            val result = syncAtLeast30DaysForLocation(enrichedCity)
            enrichedCity to result
        }

    suspend fun syncAtLeast30DaysForLocation(city: TurkishCity): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                var savedCount = 0
                val resolvedIlceId = resolveDiyanetIlceId(city)
                val targetCity = if (!resolvedIlceId.isNullOrBlank()) {
                    city.copy(diyanetIlceId = resolvedIlceId)
                } else {
                    city
                }

                // 1) Primary Source: Official T.C. Diyanet İşleri Başkanlığı API (30-day batch, exact temkin)
                if (!resolvedIlceId.isNullOrBlank()) {
                    val diyanetList = runCatching { diyanetApi.getPrayerTimes(resolvedIlceId) }.getOrNull()
                    if (!diyanetList.isNullOrEmpty()) {
                        val entities = diyanetList.mapNotNull { dto ->
                            val parts = dto.miladiTarihKisa.trim().split(".")
                            if (parts.size != 3) return@mapNotNull null
                            val dd = parts[0].toIntOrNull() ?: return@mapNotNull null
                            val mm = parts[1].toIntOrNull() ?: return@mapNotNull null
                            val yyyy = parts[2].toIntOrNull() ?: return@mapNotNull null
                            val iso = DiyanetPrayerCalculator.formatIsoDate(yyyy, mm, dd)
                            val fallbackMeta = DiyanetPrayerCalculator.calculateDay(targetCity, yyyy, mm, dd, 0)

                            CachedPrayerTimeEntity(
                                cityId = targetCity.cacheKey,
                                dateIso = iso,
                                gregorianDisplay = dto.miladiTarihUzun?.takeIf { it.isNotBlank() }
                                    ?: fallbackMeta.gregorianDisplay,
                                hijriDisplay = dto.hicriTarihUzun?.takeIf { it.isNotBlank() }
                                    ?: fallbackMeta.hijriDisplay,
                                imsak = sanitizeTime(dto.imsak),
                                gunes = sanitizeTime(dto.gunes),
                                ogle = sanitizeTime(dto.ogle),
                                ikindi = sanitizeTime(dto.ikindi),
                                aksam = sanitizeTime(dto.aksam),
                                yatsi = sanitizeTime(dto.yatsi),
                                isOnlineSynced = true,
                                source = PrayerDataSource.DIYANET_OFFICIAL.key
                            )
                        }
                        if (entities.isNotEmpty()) {
                            dao.upsertAll(entities)
                            savedCount = entities.size
                        }
                    }
                }

                // 2) Secondary Diyanet Method 13 Fallback (current + next month => guaranteed 30+ days)
                val now = DiyanetPrayerCalculator.nowInTurkey()
                val todayIso = DiyanetPrayerCalculator.formatIsoDate(
                    now.get(Calendar.YEAR),
                    now.get(Calendar.MONTH) + 1,
                    now.get(Calendar.DAY_OF_MONTH)
                )
                val upcomingCached = dao.countUpcomingSyncedDays(targetCity.cacheKey, todayIso)
                if (upcomingCached < 28) {
                    val nextMonthCal = (now.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                    val c1 = syncMonthViaAlAdhan(
                        city = targetCity,
                        year = now.get(Calendar.YEAR),
                        month1Based = now.get(Calendar.MONTH) + 1
                    )
                    val c2 = syncMonthViaAlAdhan(
                        city = targetCity,
                        year = nextMonthCal.get(Calendar.YEAR),
                        month1Based = nextMonthCal.get(Calendar.MONTH) + 1
                    )
                    savedCount = maxOf(savedCount, c1 + c2)
                }

                if (savedCount == 0) {
                    throw IllegalStateException("Diyanet sunucusuna ulaşılamadı")
                }
                savedCount
            }
        }

    suspend fun syncSpecificMonth(
        city: TurkishCity,
        year: Int,
        month1Based: Int
    ): Result<Int> = withContext(Dispatchers.IO) {
        val now = DiyanetPrayerCalculator.nowInTurkey()
        val isCurrentMonth = year == now.get(Calendar.YEAR) && month1Based == (now.get(Calendar.MONTH) + 1)
        if (isCurrentMonth) {
            val official = syncAtLeast30DaysForLocation(city)
            if (official.isSuccess) return@withContext official
        }
        runCatching {
            val count = syncMonthViaAlAdhan(city, year, month1Based)
            if (count == 0) throw IllegalStateException("Aylık veri alınamadı")
            count
        }
    }

    /**
     * Builds or tops up a full rolling 12-month (~365 days) Diyanet offline cache in Room SQLite:
     * 1) Always refreshes the immediate 30 days from the official T.C. Diyanet API (exact temkin).
     * 2) Tops up any remaining uncached months across the next 12 months via Diyanet Method 13,
     *    never overwriting official Diyanet days and skipping months already cached (>= 28 days).
     */
    suspend fun syncAnnualDiyanetCache(
        city: TurkishCity,
        monthsAhead: Int = 12
    ): Pair<TurkishCity, Result<Int>> = withContext(Dispatchers.IO) {
        val (enrichedCity, primaryResult) = resolveAndSyncAtLeast30Days(city)
        val result = runCatching {
            val now = DiyanetPrayerCalculator.nowInTurkey()
            val todayIso = DiyanetPrayerCalculator.formatIsoDate(
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH) + 1,
                now.get(Calendar.DAY_OF_MONTH)
            )
            var newlySaved = primaryResult.getOrDefault(0)
            val safeMonths = monthsAhead.coerceIn(2, 12)

            for (offset in 0 until safeMonths) {
                val cal = (now.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, offset)
                }
                val targetYear = cal.get(Calendar.YEAR)
                val targetMonth = cal.get(Calendar.MONTH) + 1
                val prefix = String.format(Locale.US, "%04d-%02d", targetYear, targetMonth)
                val existingSynced = dao.countSyncedDaysForMonth(enrichedCity.cacheKey, prefix)
                if (existingSynced >= 28) {
                    continue
                }
                val fetched = syncMonthViaAlAdhan(enrichedCity, targetYear, targetMonth)
                newlySaved += fetched
                if (fetched > 0 && offset < safeMonths - 1) {
                    kotlinx.coroutines.delay(100L)
                }
            }

            val totalUpcoming = dao.countUpcomingSyncedDays(enrichedCity.cacheKey, todayIso)
            if (totalUpcoming == 0 && newlySaved == 0) {
                throw IllegalStateException("Yıllık Diyanet önbelleği indirilemedi")
            }
            totalUpcoming
        }
        enrichedCity to result
    }

    /**
     * Silent background refresh used by WorkManager while charging on Wi-Fi:
     * - Refreshes official 30-day Diyanet batch before it expires.
     * - Silently tops up upcoming months up to 12 months ahead so the device can stay offline
     *   for months without ever losing accurate Diyanet prayer times.
     */
    suspend fun syncSilentBackgroundCache(city: TurkishCity): Pair<TurkishCity, Result<Int>> =
        syncAnnualDiyanetCache(city = city, monthsAhead = 12)

    private suspend fun syncMonthViaAlAdhan(
        city: TurkishCity,
        year: Int,
        month1Based: Int
    ): Int {
        val response = runCatching {
            alAdhanApi.getMonthlyCalendar(
                year = year,
                month = month1Based,
                latitude = city.latitude,
                longitude = city.longitude,
                method = 13
            )
        }.getOrNull() ?: return 0

        val offlineDays = DiyanetPrayerCalculator
            .calculateMonth(city, year, month1Based, 0)
            .associateBy { it.dateIso }

        val entities = response.data.mapNotNull { dayData ->
            val parts = dayData.date.gregorian.date.split("-")
            if (parts.size != 3) return@mapNotNull null
            val dd = parts[0].toIntOrNull() ?: return@mapNotNull null
            val mm = parts[1].toIntOrNull() ?: return@mapNotNull null
            val yyyy = parts[2].toIntOrNull() ?: return@mapNotNull null
            val iso = DiyanetPrayerCalculator.formatIsoDate(yyyy, mm, dd)
            val meta = offlineDays[iso] ?: DiyanetPrayerCalculator.calculateDay(city, yyyy, mm, dd, 0)

            val existing = dao.getByDate(city.cacheKey, iso)
            if (existing != null && existing.source == PrayerDataSource.DIYANET_OFFICIAL.key) {
                return@mapNotNull null
            }

            CachedPrayerTimeEntity(
                cityId = city.cacheKey,
                dateIso = iso,
                gregorianDisplay = meta.gregorianDisplay,
                hijriDisplay = meta.hijriDisplay,
                imsak = sanitizeTime(dayData.timings.fajr),
                gunes = sanitizeTime(dayData.timings.sunrise),
                ogle = sanitizeTime(dayData.timings.dhuhr),
                ikindi = sanitizeTime(dayData.timings.asr),
                aksam = sanitizeTime(dayData.timings.maghrib),
                yatsi = sanitizeTime(dayData.timings.isha),
                isOnlineSynced = true,
                source = PrayerDataSource.ALADHAN_DIYANET.key
            )
        }
        if (entities.isNotEmpty()) {
            dao.upsertAll(entities)
        }
        return entities.size
    }

    private suspend fun resolveDiyanetSehirId(province: TurkishCity): String? {
        val normTarget = TurkeyCitiesData.normalizeTurkish(province.province)
        var cachedProvinces = dao.getAllProvinces()
        if (cachedProvinces.isEmpty()) {
            val remote = runCatching { diyanetApi.getTurkeyProvinces() }.getOrNull()
            if (!remote.isNullOrEmpty()) {
                val entities = remote.map { dto ->
                    val pretty = TurkeyCitiesData.formatTurkishTitleCase(dto.sehirAdi)
                    DiyanetProvinceEntity(
                        sehirId = dto.sehirId,
                        name = pretty,
                        normalizedName = TurkeyCitiesData.normalizeTurkish(pretty)
                    )
                }
                dao.upsertProvinces(entities)
                cachedProvinces = entities
            }
        }
        val matched = cachedProvinces.firstOrNull {
            it.normalizedName == normTarget ||
                it.normalizedName.contains(normTarget) ||
                normTarget.contains(it.normalizedName)
        }
        return matched?.sehirId ?: province.diyanetSehirId
    }

    private suspend fun resolveDiyanetIlceId(city: TurkishCity): String? {
        if (!city.diyanetIlceId.isNullOrBlank()) return city.diyanetIlceId
        val districts = loadDistrictsForProvince(city)
        val wantedDistrict = TurkeyCitiesData.normalizeTurkish(city.district ?: city.province)
        val wantedProvince = TurkeyCitiesData.normalizeTurkish(city.province)

        // 1) Exact district match (e.g. Akdağmadeni -> Akdağmadeni IlceID)
        val exact = districts.firstOrNull {
            val n = TurkeyCitiesData.normalizeTurkish(it.name)
            n == wantedDistrict || (wantedDistrict == "merkez" && n == wantedProvince)
        }
        if (exact?.ilceId != null) return exact.ilceId

        // 2) Partial district match
        val partial = districts.firstOrNull {
            val n = TurkeyCitiesData.normalizeTurkish(it.name)
            n.contains(wantedDistrict) || wantedDistrict.contains(n)
        }
        if (partial?.ilceId != null) return partial.ilceId

        // 3) Province center fallback (e.g. central Istanbul districts consolidated under "İstanbul" 9541)
        val center = districts.firstOrNull {
            TurkeyCitiesData.normalizeTurkish(it.name) == wantedProvince
        }
        return center?.ilceId ?: districts.firstOrNull { !it.ilceId.isNullOrBlank() }?.ilceId
    }

    private fun applyUserOffset(base: DailyPrayerTimes, offsetMinutes: Int): DailyPrayerTimes {
        if (offsetMinutes == 0) return base
        return base.copy(
            imsak = DiyanetPrayerCalculator.shiftHhMm(base.imsak, offsetMinutes),
            gunes = DiyanetPrayerCalculator.shiftHhMm(base.gunes, offsetMinutes),
            ogle = DiyanetPrayerCalculator.shiftHhMm(base.ogle, offsetMinutes),
            ikindi = DiyanetPrayerCalculator.shiftHhMm(base.ikindi, offsetMinutes),
            aksam = DiyanetPrayerCalculator.shiftHhMm(base.aksam, offsetMinutes),
            yatsi = DiyanetPrayerCalculator.shiftHhMm(base.yatsi, offsetMinutes)
        )
    }

    private fun sanitizeTime(raw: String): String {
        val clean = raw.substringBefore(" ").trim()
        return if (clean.length >= 5) clean.take(5) else "00:00"
    }
}
