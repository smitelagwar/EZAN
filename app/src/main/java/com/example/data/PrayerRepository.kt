package com.example.data

import com.example.data.local.CachedPrayerTimeEntity
import com.example.data.local.DiyanetDistrictEntity
import com.example.data.local.DiyanetProvinceEntity
import com.example.data.local.PrayerTimeDao
import com.example.data.remote.AlAdhanApiService
import com.example.data.remote.ApiRetryPolicy
import com.example.data.remote.DiyanetEzanVaktiApi
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AnnualSyncProgress
import com.example.model.CacheDiagnostics
import com.example.model.DailyPrayerTimes
import com.example.model.DistrictOption
import com.example.model.PrayerDataSource
import com.example.model.TurkishCity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

class PrayerRepository(
    private val dao: PrayerTimeDao,
    private val diyanetApi: DiyanetEzanVaktiApi,
    private val alAdhanApi: AlAdhanApiService,
    private val dbSizeProvider: () -> Long = { 0L },
    private val isNetworkAvailable: () -> Boolean = { true },
    private val retryDelayFn: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    private val monthlyPaceDelayMs: Long = 350L
) {

    fun observeMonth(
        city: TurkishCity,
        year: Int,
        month1Based: Int,
        temkinOffsetMinutes: Int
    ): Flow<List<DailyPrayerTimes>> {
        val prefix = String.format(Locale.US, "%04d-%02d", year, month1Based)
        return dao.observeMonth(city.cacheKey, prefix).map { cached ->
            if (cached.isEmpty()) {
                DiyanetPrayerCalculator.calculateMonth(
                    city = city,
                    year = year,
                    month1Based = month1Based,
                    extraTemkinMinutes = temkinOffsetMinutes
                )
            } else {
                val cachedByDate = cached.associateBy { it.dateIso }
                val cal = DiyanetPrayerCalculator.nowInTurkey().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month1Based - 1)
                }
                val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val result = ArrayList<DailyPrayerTimes>(daysInMonth)
                for (day in 1..daysInMonth) {
                    val iso = DiyanetPrayerCalculator.formatIsoDate(year, month1Based, day)
                    val hit = cachedByDate[iso]
                    if (hit != null && hit.isOnlineSynced) {
                        result.add(applyUserOffset(hit.toModel(), temkinOffsetMinutes))
                    } else {
                        result.add(
                            DiyanetPrayerCalculator.calculateDay(
                                city = city,
                                year = year,
                                month1Based = month1Based,
                                dayOfMonth = day,
                                extraTemkinMinutes = temkinOffsetMinutes
                            )
                        )
                    }
                }
                result
            }
        }.catch { t ->
            if (t is CancellationException) throw t
            emit(
                DiyanetPrayerCalculator.calculateMonth(
                    city = city,
                    year = year,
                    month1Based = month1Based,
                    extraTemkinMinutes = temkinOffsetMinutes
                )
            )
        }.flowOn(Dispatchers.Default)
    }

    fun observeUpcomingCachedDaysCount(city: TurkishCity, fromDateIso: String): Flow<Int> =
        dao.observeUpcomingSyncedDaysCount(city.cacheKey, fromDateIso)
            .catch { t ->
                if (t is CancellationException) throw t
                emit(0)
            }

    fun observeCacheDiagnostics(
        city: TurkishCity,
        fromDateIso: String,
        lastBackgroundSyncMillis: Long = 0L
    ): Flow<CacheDiagnostics> = combine(
        dao.observeCacheSourceStats(city.cacheKey, fromDateIso),
        dao.observeDistinctCachedCitiesCount(),
        dao.observeTotalCachedRowCount()
    ) { stats, distinctCities, totalRows ->
        val rawSize = if (totalRows <= 0) {
            0L
        } else {
            dbSizeProvider().takeIf { it > 0L } ?: (totalRows * ESTIMATED_BYTES_PER_ROW)
        }
        CacheDiagnostics(
            totalUpcomingDays = stats.totalUpcoming,
            officialDiyanetDays = stats.officialDays,
            annualEstimateDays = stats.estimateDays,
            distinctCachedCitiesCount = distinctCities,
            estimatedStorageBytes = rawSize,
            lastSyncedAtMillis = maxOf(stats.lastUpdatedAt, lastBackgroundSyncMillis)
        )
    }.catch { t ->
        if (t is CancellationException) throw t
        emit(CacheDiagnostics(lastSyncedAtMillis = lastBackgroundSyncMillis))
    }

    suspend fun getDayImmediate(
        city: TurkishCity,
        year: Int,
        month1Based: Int,
        dayOfMonth: Int,
        temkinOffsetMinutes: Int
    ): DailyPrayerTimes = withContext(Dispatchers.IO) {
        val iso = DiyanetPrayerCalculator.formatIsoDate(year, month1Based, dayOfMonth)
        val cached = runCatchingCancellable { dao.getByDate(city.cacheKey, iso) }.getOrNull()
        if (cached != null && cached.isOnlineSynced) {
            applyUserOffset(cached.toModel(), temkinOffsetMinutes)
        } else {
            DiyanetPrayerCalculator.calculateDay(city, year, month1Based, dayOfMonth, temkinOffsetMinutes)
        }
    }

    /**
     * Deletes cached prayer times strictly older than [keepRecentDays] days ago (default 7 days).
     */
    suspend fun pruneExpiredDays(
        keepRecentDays: Int = DEFAULT_KEEP_RECENT_DAYS,
        nowCal: Calendar = DiyanetPrayerCalculator.nowInTurkey()
    ): Int = withContext(Dispatchers.IO) {
        val cutoffCal = (nowCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -keepRecentDays.coerceAtLeast(0))
        }
        val cutoffIso = DiyanetPrayerCalculator.formatIsoDate(
            cutoffCal.get(Calendar.YEAR),
            cutoffCal.get(Calendar.MONTH) + 1,
            cutoffCal.get(Calendar.DAY_OF_MONTH)
        )
        runCatchingCancellable { dao.deleteOlderThan(cutoffIso) }.getOrDefault(0)
    }

    /**
     * Immediately removes cached prayer times for all cities other than [activeCacheKey].
     */
    suspend fun retainOnlyCity(activeCacheKey: String): Int = withContext(Dispatchers.IO) {
        runCatchingCancellable { dao.deleteOtherCities(activeCacheKey) }.getOrDefault(0)
    }

    /**
     * Clears all locally cached prayer times (manual user clear or app reset).
     */
    suspend fun clearAllPrayerCache(): Int = withContext(Dispatchers.IO) {
        runCatchingCancellable { dao.clearAllPrayerTimes() }.getOrDefault(0)
    }

    /**
     * Deletes only the 30-day official Diyanet rows while preserving any annual cache rows.
     */
    suspend fun clearOfficial30DayCache(): Int = withContext(Dispatchers.IO) {
        runCatchingCancellable { dao.deleteBySource(PrayerDataSource.DIYANET_OFFICIAL.key) }.getOrDefault(0)
    }

    /**
     * Deletes only the annual (12-month) offline cache rows while preserving official 30-day Diyanet rows.
     */
    suspend fun clearAnnualCache(): Int = withContext(Dispatchers.IO) {
        runCatchingCancellable { dao.deleteBySource(PrayerDataSource.ALADHAN_DIYANET.key) }.getOrDefault(0)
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
                val cached = runCatchingCancellable { dao.getDistrictsForProvince(resolvedSehirId) }.getOrDefault(emptyList())
                if (cached.isNotEmpty()) {
                    cached
                } else {
                    val remote = runCatchingCancellable {
                        ApiRetryPolicy.executeWithRetry(delayFn = retryDelayFn) {
                            diyanetApi.getDistricts(resolvedSehirId)
                        }
                    }.getOrNull()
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
                        runCatchingCancellable { dao.upsertDistricts(entities) }
                        entities
                    } else {
                        emptyList()
                    }
                }
            } else {
                emptyList()
            }

            val effectiveSehirId = resolvedSehirId ?: province.diyanetSehirId
            val diyanetPairs = diyanetEntities.map { it.ilceId to it.name }
            TurkeyDistrictsCatalog.normalizeDistrictsForProvince(
                province = province,
                diyanetEntries = diyanetPairs,
                sehirId = effectiveSehirId
            )
        }

    /**
     * Resolves exact official Diyanet IlceID, fetches/saves AT LEAST 30 DAYS of official Diyanet
     * prayer times into Room SQLite, prunes >7-day-old history, and optionally removes other cities.
     */
    suspend fun resolveAndSyncAtLeast30Days(
        city: TurkishCity,
        pruneOtherCities: Boolean = false
    ): Pair<TurkishCity, Result<Int>> =
        withContext(Dispatchers.IO) {
            val resolvedSehirId = resolveDiyanetSehirId(city) ?: city.diyanetSehirId
            val resolvedIlceId = resolveDiyanetIlceId(city.copy(diyanetSehirId = resolvedSehirId))
            val enrichedCity = city.copy(
                diyanetSehirId = resolvedSehirId,
                diyanetIlceId = resolvedIlceId ?: city.diyanetIlceId
            )

            if (pruneOtherCities) {
                runCatchingCancellable { dao.deleteOtherCities(enrichedCity.cacheKey) }
            }

            val result = syncAtLeast30DaysForLocation(enrichedCity)
            enrichedCity to result
        }

    suspend fun syncAtLeast30DaysForLocation(city: TurkishCity): Result<Int> =
        withContext(Dispatchers.IO) {
            pruneExpiredDays()
            if (!isNetworkAvailable()) {
                return@withContext Result.failure(IllegalStateException("İnternet bağlantısı yok"))
            }
            runCatchingCancellable {
                var savedCount = 0
                val resolvedIlceId = resolveDiyanetIlceId(city)
                val targetCity = if (!resolvedIlceId.isNullOrBlank()) {
                    city.copy(diyanetIlceId = resolvedIlceId)
                } else {
                    city
                }

                // 1) Primary Source: Official T.C. Diyanet API (30-day batch, exact temkin).
                //    Always upgrades any existing AlAdhan days entering the 30-day window!
                if (!resolvedIlceId.isNullOrBlank()) {
                    val diyanetList = runCatchingCancellable {
                        ApiRetryPolicy.executeWithRetry(delayFn = retryDelayFn) {
                            diyanetApi.getPrayerTimes(resolvedIlceId)
                        }
                    }.getOrNull()
                    if (!diyanetList.isNullOrEmpty()) {
                        val nowMillis = System.currentTimeMillis()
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
                                imsak = sanitizeTime(dto.imsak, fallbackMeta.imsak),
                                gunes = sanitizeTime(dto.gunes, fallbackMeta.gunes),
                                ogle = sanitizeTime(dto.ogle, fallbackMeta.ogle),
                                ikindi = sanitizeTime(dto.ikindi, fallbackMeta.ikindi),
                                aksam = sanitizeTime(dto.aksam, fallbackMeta.aksam),
                                yatsi = sanitizeTime(dto.yatsi, fallbackMeta.yatsi),
                                isOnlineSynced = true,
                                source = PrayerDataSource.DIYANET_OFFICIAL.key,
                                updatedAtMillis = nowMillis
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
        if (!isNetworkAvailable()) {
            return@withContext Result.failure(IllegalStateException("İnternet bağlantısı yok"))
        }
        val now = DiyanetPrayerCalculator.nowInTurkey()
        val isCurrentMonth = year == now.get(Calendar.YEAR) && month1Based == (now.get(Calendar.MONTH) + 1)
        if (isCurrentMonth) {
            val official = syncAtLeast30DaysForLocation(city)
            if (official.isSuccess) return@withContext official
        }
        runCatchingCancellable {
            val count = syncMonthViaAlAdhan(city, year, month1Based)
            if (count == 0) throw IllegalStateException("Aylık veri alınamadı")
            count
        }
    }

    /**
     * Builds or tops up a full rolling 12-month (~365 days) hybrid Diyanet offline cache in Room SQLite:
     * 1) Always refreshes/upgrades the immediate 30 days from official T.C. Diyanet API (exact temkin).
     * 2) Tops up remaining uncached months across the next 12 months via AlAdhan Method 13 with
     *    rate-limit pacing, HTTP 429/5xx retries, live per-month progress, and instant cancel support.
     * 3) Prunes >7-day-old history and ensures only the active city remains cached.
     */
    suspend fun syncAnnualDiyanetCache(
        city: TurkishCity,
        monthsAhead: Int = 12,
        onProgress: (AnnualSyncProgress) -> Unit = {}
    ): Pair<TurkishCity, Result<Int>> = withContext(Dispatchers.IO) {
        val safeMonths = monthsAhead.coerceIn(2, 12)
        val totalSteps = safeMonths + 1

        if (!isNetworkAvailable()) {
            return@withContext city to Result.failure(IllegalStateException("İnternet bağlantısı yok"))
        }

        currentCoroutineContext().ensureActive()
        onProgress(
            AnnualSyncProgress(
                isRunning = true,
                completedSteps = 0,
                totalSteps = totalSteps,
                currentLabel = "Resmi 30 günlük Diyanet alınıyor..."
            )
        )

        val (enrichedCity, primaryResult) = resolveAndSyncAtLeast30Days(city, pruneOtherCities = true)
        val result = runCatchingCancellable {
            val now = DiyanetPrayerCalculator.nowInTurkey()
            val todayIso = DiyanetPrayerCalculator.formatIsoDate(
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH) + 1,
                now.get(Calendar.DAY_OF_MONTH)
            )
            var newlySaved = primaryResult.getOrDefault(0)

            for (offset in 0 until safeMonths) {
                currentCoroutineContext().ensureActive()
                val cal = (now.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, offset)
                }
                val targetYear = cal.get(Calendar.YEAR)
                val targetMonth = cal.get(Calendar.MONTH) + 1
                val monthLabel = "${TURKISH_MONTH_NAMES[targetMonth - 1]} $targetYear"

                onProgress(
                    AnnualSyncProgress(
                        isRunning = true,
                        completedSteps = offset + 1,
                        totalSteps = totalSteps,
                        currentLabel = "${offset + 1} / $safeMonths ay · $monthLabel"
                    )
                )

                val prefix = String.format(Locale.US, "%04d-%02d", targetYear, targetMonth)
                val existingSynced = dao.countSyncedDaysForMonth(enrichedCity.cacheKey, prefix)
                if (existingSynced >= 28) {
                    continue
                }
                val fetched = syncMonthViaAlAdhan(enrichedCity, targetYear, targetMonth)
                newlySaved += fetched
                if (fetched > 0 && offset < safeMonths - 1 && monthlyPaceDelayMs > 0L) {
                    retryDelayFn(monthlyPaceDelayMs)
                }
            }

            pruneExpiredDays()
            dao.deleteOtherCities(enrichedCity.cacheKey)

            onProgress(
                AnnualSyncProgress(
                    isRunning = true,
                    completedSteps = totalSteps,
                    totalSteps = totalSteps,
                    currentLabel = "Tamamlandı"
                )
            )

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
     * - Upgrades any AlAdhan days entering the 30-day window with official Diyanet data.
     * - Tops up missing months up to 12 months ahead.
     * - Prunes >7-day-old history and ensures only the active city remains cached.
     */
    suspend fun syncSilentBackgroundCache(city: TurkishCity): Pair<TurkishCity, Result<Int>> =
        syncAnnualDiyanetCache(city = city, monthsAhead = 12)

    private suspend fun syncMonthViaAlAdhan(
        city: TurkishCity,
        year: Int,
        month1Based: Int
    ): Int {
        val response = runCatchingCancellable {
            ApiRetryPolicy.executeWithRetry(delayFn = retryDelayFn) {
                alAdhanApi.getMonthlyCalendar(
                    year = year,
                    month = month1Based,
                    latitude = city.latitude,
                    longitude = city.longitude,
                    method = 13
                )
            }
        }.getOrNull() ?: return 0

        val offlineDays = DiyanetPrayerCalculator
            .calculateMonth(city, year, month1Based, 0)
            .associateBy { it.dateIso }
        val nowMillis = System.currentTimeMillis()
        val monthPrefix = String.format(Locale.US, "%04d-%02d", year, month1Based)
        // Single batch SQLite query replaces 30x per-day N+1 reads
        val officialDateSet = runCatchingCancellable {
            dao.getOfficialDateIsosForMonth(city.cacheKey, monthPrefix).toHashSet()
        }.getOrDefault(emptySet())

        val entities = response.data.mapNotNull { dayData ->
            val parts = dayData.date.gregorian.date.split("-")
            if (parts.size != 3) return@mapNotNull null
            val dd = parts[0].toIntOrNull() ?: return@mapNotNull null
            val mm = parts[1].toIntOrNull() ?: return@mapNotNull null
            val yyyy = parts[2].toIntOrNull() ?: return@mapNotNull null
            val iso = DiyanetPrayerCalculator.formatIsoDate(yyyy, mm, dd)
            val meta = offlineDays[iso] ?: DiyanetPrayerCalculator.calculateDay(city, yyyy, mm, dd, 0)

            // Never downgrade an official Diyanet day to AlAdhan estimate
            if (iso in officialDateSet) {
                return@mapNotNull null
            }

            CachedPrayerTimeEntity(
                cityId = city.cacheKey,
                dateIso = iso,
                gregorianDisplay = meta.gregorianDisplay,
                hijriDisplay = meta.hijriDisplay,
                imsak = sanitizeTime(dayData.timings.fajr, meta.imsak),
                gunes = sanitizeTime(dayData.timings.sunrise, meta.gunes),
                ogle = sanitizeTime(dayData.timings.dhuhr, meta.ogle),
                ikindi = sanitizeTime(dayData.timings.asr, meta.ikindi),
                aksam = sanitizeTime(dayData.timings.maghrib, meta.aksam),
                yatsi = sanitizeTime(dayData.timings.isha, meta.yatsi),
                isOnlineSynced = true,
                source = PrayerDataSource.ALADHAN_DIYANET.key,
                updatedAtMillis = nowMillis
            )
        }
        if (entities.isNotEmpty()) {
            runCatchingCancellable { dao.upsertAll(entities) }
        }
        return entities.size
    }

    private suspend fun resolveDiyanetSehirId(province: TurkishCity): String? {
        val normTarget = TurkeyCitiesData.normalizeTurkish(province.province)
        var cachedProvinces = runCatchingCancellable { dao.getAllProvinces() }.getOrDefault(emptyList())
        if (cachedProvinces.isEmpty()) {
            val remote = runCatchingCancellable {
                ApiRetryPolicy.executeWithRetry(delayFn = retryDelayFn) {
                    diyanetApi.getTurkeyProvinces()
                }
            }.getOrNull()
            if (!remote.isNullOrEmpty()) {
                val entities = remote.map { dto ->
                    val pretty = TurkeyCitiesData.formatTurkishTitleCase(dto.sehirAdi)
                    DiyanetProvinceEntity(
                        sehirId = dto.sehirId,
                        name = pretty,
                        normalizedName = TurkeyCitiesData.normalizeTurkish(pretty)
                    )
                }
                runCatchingCancellable { dao.upsertProvinces(entities) }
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

        val exact = districts.firstOrNull {
            val n = TurkeyCitiesData.normalizeTurkish(it.name)
            n == wantedDistrict || (wantedDistrict == "merkez" && n == wantedProvince)
        }
        if (exact?.ilceId != null) return exact.ilceId

        val partial = districts.firstOrNull {
            val n = TurkeyCitiesData.normalizeTurkish(it.name)
            n.contains(wantedDistrict) || wantedDistrict.contains(n)
        }
        if (partial?.ilceId != null) return partial.ilceId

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

    internal fun sanitizeTime(raw: String, fallback: String = "00:00"): String {
        val clean = raw.substringBefore(" ").trim()
        val parts = clean.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull()
        val m = parts.getOrNull(1)?.take(2)?.toIntOrNull()
        if (h == null || m == null || h !in 0..23 || m !in 0..59) {
            return fallback
        }
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    companion object {
        const val DEFAULT_KEEP_RECENT_DAYS = 7
        private const val ESTIMATED_BYTES_PER_ROW = 320L
        private val TURKISH_MONTH_NAMES = arrayOf(
            "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
            "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"
        )
    }
}
