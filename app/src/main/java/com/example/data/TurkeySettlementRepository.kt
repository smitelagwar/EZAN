package com.example.data

import com.example.data.local.PrayerTimeDao
import com.example.data.local.TurkeyLocalityEntity
import com.example.data.remote.NominatimPlaceDto
import com.example.data.remote.OverpassSettlementApi
import com.example.data.remote.PhotonFeatureDto
import com.example.data.remote.PhotonSearchApi
import com.example.data.remote.TurkeyPlaceSearchApi
import com.example.data.remote.TurkiyeAdminApi
import com.example.data.remote.TurkiyeSettlementItemDto
import com.example.model.DistrictOption
import com.example.model.LocalityKind
import com.example.model.LocalityOption
import com.example.model.PlaceSearchResult
import com.example.model.TurkishCity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Handles:
 * 1) 3-level drilldown (İl -> İlçe -> İlçe Merkezi + ALL official Köyler, Beldeler & Mahalleler)
 *    with TurkiyeAPI primary + Overpass OSM fallback + Room SQLite offline cache.
 * 2) Universal English-keyboard & typo-tolerant search across ALL Turkish provinces, districts,
 *    villages, towns (belde), and neighborhoods (mahalle) using Offline 81/973 + Room Cache +
 *    Photon (ASCII-folding autocomplete) + Nominatim + TurkiyeAPI in parallel.
 */
class TurkeySettlementRepository(
    private val dao: PrayerTimeDao,
    @Suppress("UNUSED_PARAMETER") private val turkiyeApiPrimary: TurkiyeAdminApi,
    @Suppress("UNUSED_PARAMETER") private val turkiyeApiFallback: TurkiyeAdminApi,
    @Suppress("UNUSED_PARAMETER") private val photonApi: PhotonSearchApi,
    @Suppress("UNUSED_PARAMETER") private val nominatimApi: TurkeyPlaceSearchApi,
    @Suppress("UNUSED_PARAMETER") private val overpassApi: OverpassSettlementApi,
    private val appContext: android.content.Context? = null
) {

    private val coordinateCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Double, Double>>()

    private fun coordCacheKey(plateCode: Int, districtName: String?, localityName: String?): String {
        val dNorm = TurkishSearchMatcher.normalize(districtName.orEmpty())
        val lNorm = TurkishSearchMatcher.normalize(localityName.orEmpty())
        return "$plateCode|$dNorm|$lNorm"
    }

    fun peekCachedCoordinates(
        province: TurkishCity,
        districtName: String?,
        localityName: String?
    ): Pair<Double, Double>? {
        val dClean = districtName?.trim()?.takeIf { it.isNotBlank() }
        val lClean = localityName?.trim()?.takeIf { it.isNotBlank() }
        if (lClean == null && (dClean == null || dClean.equals("Merkez", ignoreCase = true))) {
            return province.latitude to province.longitude
        }
        return coordinateCache[coordCacheKey(province.plateCode, dClean, lClean)]
    }

    /**
     * 100% OFFLINE coordinate resolver using bundled ADM2 district polygon centroids (~1 ms).
     * Never hits Photon or Nominatim over the network.
     */
    suspend fun resolveCoordinatesForPlace(
        province: TurkishCity,
        districtName: String?,
        localityName: String?
    ): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        peekCachedCoordinates(province, districtName, localityName)?.let { return@withContext it }

        val dClean = districtName?.trim()?.takeIf { it.isNotBlank() }
        val lClean = localityName?.trim()?.takeIf { it.isNotBlank() }
        val key = coordCacheKey(province.plateCode, dClean, lClean)

        val ctx = appContext
        if (ctx != null && dClean != null) {
            val districtFeature = TurkeyBoundaryRepository.loadSingleDistrictBoundary(ctx, province, dClean)
            if (districtFeature != null) {
                val lat = com.example.ui.components.WebMercator.worldYToLat(districtFeature.centerWy.toDouble())
                val lon = com.example.ui.components.WebMercator.worldXToLon(districtFeature.centerWx.toDouble())
                if (lat.isFinite() && lon.isFinite()) {
                    val resolved = lat to lon
                    coordinateCache[key] = resolved
                    return@withContext resolved
                }
            }
        }

        val fallback = province.latitude to province.longitude
        coordinateCache[key] = fallback
        fallback
    }

    /**
     * 100% OFFLINE loader returning İlçe Merkezi + ALL official TÜİK villages (köyler),
     * towns (beldeler), and neighborhoods (mahalleler) for ANY of the 973 Turkish districts
     * directly from the bundled offline settlement catalog (~1 ms, zero network requests).
     */
    suspend fun loadLocalitiesForDistrict(district: DistrictOption): List<LocalityOption> =
        withContext(Dispatchers.IO) {
            val province = district.province
            val districtNorm = TurkishSearchMatcher.normalize(district.name)
            val centerItem = createCenterLocality(district)

            // 1) Bundled 100% offline TÜİK catalog (all 973 districts, 50,534 settlements)
            val bundled = appContext?.let { ctx ->
                OfflineTurkeySettlementCatalog.getLocalitiesForDistrict(ctx, province, district)
            }.orEmpty()
            if (bundled.isNotEmpty()) {
                return@withContext listOf(centerItem) + sortAndMapEntities(bundled, district)
            }

            // 2) Fallback to any existing Room cache (never hits network)
            val cached = runCatchingCancellable {
                dao.getLocalitiesForDistrict(province.plateCode, districtNorm)
            }.getOrDefault(emptyList())

            listOf(centerItem) + sortAndMapEntities(cached, district)
        }

    private suspend fun fetchFromTurkiyeApi(
        province: TurkishCity,
        district: DistrictOption,
        districtNorm: String
    ): List<TurkeyLocalityEntity> = coroutineScope {
        val provinceDetail = runCatchingCancellable {
            turkiyeApiPrimary.getProvinceWithDistricts(province.plateCode).data
        }.getOrNull() ?: runCatchingCancellable {
            turkiyeApiFallback.getProvinceWithDistricts(province.plateCode).data
        }.getOrNull() ?: return@coroutineScope emptyList()

        val apiDistricts = provinceDetail.districts.orEmpty()
        val provNorm = TurkishSearchMatcher.normalize(province.province)
        val targetDistrict = apiDistricts.firstOrNull { d ->
            val dn = TurkishSearchMatcher.normalize(d.name)
            dn == districtNorm ||
                (districtNorm == "merkez" && (dn == "merkez" || dn == provNorm)) ||
                (districtNorm == provNorm && dn == "merkez")
        } ?: apiDistricts.maxByOrNull { d ->
            TurkishSearchMatcher.matchScore(district.name, d.name)
        }?.takeIf { TurkishSearchMatcher.matchScore(district.name, it.name) >= 500 }
            ?: return@coroutineScope emptyList()

        val apiToUse = turkiyeApiPrimary

        val villagesDeferred = async {
            runCatchingCancellable { apiToUse.getVillages(districtId = targetDistrict.id, limit = 500).data.orEmpty() }
                .getOrElse {
                    runCatchingCancellable { turkiyeApiFallback.getVillages(districtId = targetDistrict.id, limit = 500).data.orEmpty() }
                        .getOrDefault(emptyList())
                }
        }
        val townsDeferred = async {
            runCatchingCancellable { apiToUse.getTowns(districtId = targetDistrict.id, limit = 250).data.orEmpty() }
                .getOrElse {
                    runCatchingCancellable { turkiyeApiFallback.getTowns(districtId = targetDistrict.id, limit = 250).data.orEmpty() }
                        .getOrDefault(emptyList())
                }
        }
        val neighborhoodsDeferred = async {
            runCatchingCancellable { apiToUse.getNeighborhoods(districtId = targetDistrict.id, limit = 500).data.orEmpty() }
                .getOrElse {
                    runCatchingCancellable { turkiyeApiFallback.getNeighborhoods(districtId = targetDistrict.id, limit = 500).data.orEmpty() }
                        .getOrDefault(emptyList())
                }
        }

        val villages = villagesDeferred.await()
        val towns = townsDeferred.await()
        val neighborhoods = neighborhoodsDeferred.await()

        val result = mutableListOf<TurkeyLocalityEntity>()
        val seen = HashSet<String>()

        fun addItems(items: List<TurkiyeSettlementItemDto>, kind: LocalityKind) {
            for (item in items) {
                val cleanName = formatSettlementName(item.name)
                if (cleanName.isBlank()) continue
                val normName = TurkishSearchMatcher.normalize(cleanName)
                if (normName.isBlank()) continue
                val dedupKey = "${kind.key}_$normName"
                if (seen.add(dedupKey)) {
                    result.add(
                        TurkeyLocalityEntity(
                            plateCode = province.plateCode,
                            districtNorm = districtNorm,
                            districtDisplayName = district.name,
                            name = cleanName,
                            normalizedName = normName,
                            kind = kind.key
                        )
                    )
                }
            }
        }

        // Add neighborhoods first so cross-kind deduplication prefers Mahalle over Köy
        addItems(neighborhoods, LocalityKind.NEIGHBORHOOD)
        addItems(towns, LocalityKind.TOWN)
        addItems(villages, LocalityKind.VILLAGE)
        result
    }

    private suspend fun fetchFromOverpassFallback(
        province: TurkishCity,
        district: DistrictOption,
        districtNorm: String
    ): List<TurkeyLocalityEntity> {
        val searchAreaName = if (district.name.equals("Merkez", ignoreCase = true)) {
            province.province
        } else {
            district.name
        }
        val safeName = searchAreaName.replace("\"", "")
        val script = """
            [out:json][timeout:10];
            area["ISO3166-1"="TR"]->.tr;
            area["name"="$safeName"]["admin_level"~"6|7|8"](area.tr)->.dist;
            node["place"~"village|hamlet|town|suburb|quarter|neighbourhood"]["name"](area.dist);
            out body;
        """.trimIndent()

        val elements = runCatchingCancellable { overpassApi.query(script).elements }.getOrNull().orEmpty()
        val seen = HashSet<String>()
        return elements.mapNotNull { el ->
            val rawName = el.tags?.get("name")?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val cleanName = formatSettlementName(rawName)
            val normName = TurkishSearchMatcher.normalize(cleanName)
            if (normName.isBlank() || normName == districtNorm) return@mapNotNull null
            val kind = when (el.tags["place"]) {
                "town" -> LocalityKind.TOWN
                "village", "hamlet" -> LocalityKind.VILLAGE
                else -> LocalityKind.NEIGHBORHOOD
            }
            if (!seen.add("${kind.key}_$normName")) return@mapNotNull null
            TurkeyLocalityEntity(
                plateCode = province.plateCode,
                districtNorm = districtNorm,
                districtDisplayName = district.name,
                name = cleanName,
                normalizedName = normName,
                kind = kind.key,
                latitude = el.lat,
                longitude = el.lon
            )
        }
    }

    internal fun sortAndMapEntities(
        entities: List<TurkeyLocalityEntity>,
        district: DistrictOption
    ): List<LocalityOption> = Companion.sortAndMapEntities(entities, district)

    /**
     * Instant 0ms offline search across:
     * - Active district localities (if drilled into Step 3)
     * - All 81 provinces
     * - All 973 official districts
     * - Any cached villages/beldeler/mahalleler in Room
     * Supports English keyboard, multi-word queries, and typos.
     */
    suspend fun searchOfflinePlaces(
        query: String,
        provinceFilter: TurkishCity? = null,
        districtFilter: DistrictOption? = null,
        activeDistrictLocalities: List<LocalityOption> = emptyList()
    ): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()

        val scored = mutableListOf<Pair<PlaceSearchResult, Int>>()
        val seenKeys = HashSet<String>()

        // Case A: User is inside Step 3 (e.g. Akdağmadeni) -> filter Merkez + villages/beldeler/mahalleler
        if (districtFilter != null) {
            for (loc in activeDistrictLocalities) {
                val score = TurkishSearchMatcher.matchScore(
                    query = trimmed,
                    primaryName = loc.name,
                    secondaryContext = "${districtFilter.name} ${districtFilter.province.province}"
                )
                if (score > 0) {
                    val key = "loc_${loc.id}"
                    if (seenKeys.add(key)) {
                        scored.add(
                            PlaceSearchResult(
                                id = loc.id,
                                title = loc.name,
                                subtitle = "${districtFilter.name}, ${districtFilter.province.province}",
                                badgeLabel = loc.kind.badgeLabel,
                                province = districtFilter.province,
                                districtName = districtFilter.name,
                                localityName = if (loc.kind == LocalityKind.CENTER) null else loc.name,
                                latitude = loc.latitude ?: districtFilter.province.latitude,
                                longitude = loc.longitude ?: districtFilter.province.longitude,
                                isProvinceDrilldown = false,
                                isDistrictDrilldown = false
                            ) to (score + if (loc.kind == LocalityKind.CENTER) 50 else 0)
                        )
                    }
                }
            }
            return@withContext scored
                .sortedByDescending { it.second }
                .map { it.first }
        }

        // Case B: Province list (Step 1) or Province's districts (Step 2)
        if (provinceFilter == null) {
            for (prov in TurkeyCitiesData.searchProvinces(trimmed).take(8)) {
                val key = "prov_${prov.plateCode}"
                if (seenKeys.add(key)) {
                    val baseScore = TurkishSearchMatcher.matchScore(trimmed, prov.province)
                    val plateScore = if (prov.plateCode.toString().padStart(2, '0').startsWith(TurkishSearchMatcher.normalize(trimmed))) 850 else 0
                    scored.add(
                        PlaceSearchResult(
                            id = key,
                            title = prov.province,
                            subtitle = "Plaka ${prov.plateCode.toString().padStart(2, '0')} · İlçeleri gör",
                            badgeLabel = "İl",
                            province = prov,
                            districtName = null,
                            localityName = null,
                            latitude = prov.latitude,
                            longitude = prov.longitude,
                            isProvinceDrilldown = true,
                            isDistrictDrilldown = false
                        ) to maxOf(baseScore, plateScore) + 25
                    )
                }
            }
            for (match in TurkeyDistrictsCatalog.searchAllDistrictsOffline(trimmed, limit = 18)) {
                val prov = TurkeyCitiesData.findByPlateCode(match.plateCode)
                val key = "dist_${match.plateCode}_${TurkishSearchMatcher.normalize(match.districtName)}"
                if (seenKeys.add(key)) {
                    val score = TurkishSearchMatcher.matchScore(trimmed, match.districtName, match.provinceName)
                    scored.add(
                        PlaceSearchResult(
                            id = key,
                            title = match.districtName,
                            subtitle = "${match.provinceName} · Mahalle ve köyleri gör",
                            badgeLabel = "İlçe",
                            province = prov,
                            districtName = match.districtName,
                            localityName = null,
                            latitude = prov.latitude,
                            longitude = prov.longitude,
                            isProvinceDrilldown = false,
                            isDistrictDrilldown = true
                        ) to score + 15
                    )
                }
            }
        } else {
            val districts = TurkeyDistrictsCatalog.districtsByPlate[provinceFilter.plateCode].orEmpty()
            for (dist in districts) {
                val isMerkez = dist.equals("Merkez", ignoreCase = true)
                val score = if (isMerkez) {
                    maxOf(
                        TurkishSearchMatcher.matchScore(trimmed, dist, provinceFilter.province),
                        TurkishSearchMatcher.matchScore(trimmed, provinceFilter.province)
                    )
                } else {
                    TurkishSearchMatcher.matchScore(trimmed, dist, provinceFilter.province)
                }
                if (score > 0) {
                    val key = "dist_${provinceFilter.plateCode}_${TurkishSearchMatcher.normalize(dist)}"
                    if (seenKeys.add(key)) {
                        scored.add(
                            PlaceSearchResult(
                                id = key,
                                title = dist,
                                subtitle = "${provinceFilter.province} · Mahalle ve köyleri gör",
                                badgeLabel = if (isMerkez) "Merkez" else "İlçe",
                                province = provinceFilter,
                                districtName = dist,
                                localityName = null,
                                latitude = provinceFilter.latitude,
                                longitude = provinceFilter.longitude,
                                isProvinceDrilldown = false,
                                isDistrictDrilldown = true
                            ) to score + if (isMerkez) 25 else 15
                        )
                    }
                }
            }
        }

        // Also search ALL 50,534 bundled official TÜİK villages/beldeler/mahalleler 100% OFFLINE!
        val ctx = appContext
        if (ctx != null) {
            val bundledHits = OfflineTurkeySettlementCatalog.searchSettlements(
                context = ctx,
                query = trimmed,
                provinceFilter = provinceFilter,
                districtFilter = null,
                limit = 25
            )
            for (hit in bundledHits) {
                val dedupKey = "offline_${hit.province.plateCode}_${TurkishSearchMatcher.normalize(hit.districtName.orEmpty())}_${TurkishSearchMatcher.normalize(hit.title)}"
                if (seenKeys.add(dedupKey)) {
                    val score = TurkishSearchMatcher.matchScore(
                        query = trimmed,
                        primaryName = hit.title,
                        secondaryContext = "${hit.districtName.orEmpty()} ${hit.province.province}"
                    )
                    if (score > 0) {
                        val kindBoost = when (hit.badgeLabel) {
                            "Belde" -> 12
                            "Köy" -> 10
                            else -> 5
                        }
                        scored.add(hit to (score + kindBoost))
                    }
                }
            }
        }

        // Also check any legacy Room-cached localities
        val firstToken = TurkishSearchMatcher.tokens(trimmed).firstOrNull().orEmpty()
        if (firstToken.length >= 2) {
            val cachedLocs = runCatchingCancellable { dao.searchCachedLocalities(firstToken) }.getOrDefault(emptyList())
            for (loc in cachedLocs) {
                if (provinceFilter != null && loc.plateCode != provinceFilter.plateCode) continue
                val prov = TurkeyCitiesData.findByPlateCode(loc.plateCode)
                val score = TurkishSearchMatcher.matchScore(
                    query = trimmed,
                    primaryName = loc.name,
                    secondaryContext = "${loc.districtDisplayName} ${prov.province}"
                )
                if (score > 0) {
                    val dedupKey = "offline_${loc.plateCode}_${loc.districtNorm}_${loc.normalizedName}"
                    if (seenKeys.add(dedupKey)) {
                        val kind = LocalityKind.fromKey(loc.kind)
                        scored.add(
                            PlaceSearchResult(
                                id = dedupKey,
                                title = loc.name,
                                subtitle = "${loc.districtDisplayName}, ${prov.province}",
                                badgeLabel = kind.badgeLabel,
                                province = prov,
                                districtName = loc.districtDisplayName,
                                localityName = loc.name,
                                latitude = loc.latitude ?: prov.latitude,
                                longitude = loc.longitude ?: prov.longitude,
                                isProvinceDrilldown = false,
                                isDistrictDrilldown = false
                            ) to score
                        )
                    }
                }
            }
        }

        scored
            .sortedByDescending { it.second }
            .take(35)
            .map { it.first }
    }

    /**
     * 100% OFFLINE search: never performs remote Photon, Nominatim, or TurkiyeAPI requests.
     * All 81 provinces, 973 districts, and 50,534 towns/villages/neighborhoods are already
     * served instantly by [searchOfflinePlaces].
     */
    suspend fun searchLiveTurkishSettlements(
        @Suppress("UNUSED_PARAMETER") query: String,
        @Suppress("UNUSED_PARAMETER") provinceFilter: TurkishCity? = null,
        @Suppress("UNUSED_PARAMETER") districtFilter: DistrictOption? = null
    ): List<PlaceSearchResult> = emptyList()

    private suspend fun searchTurkiyeApiDirect(
        rawQuery: String,
        enrichedQuery: String,
        provinceFilter: TurkishCity?,
        districtFilter: DistrictOption?
    ): List<PlaceSearchResult> = coroutineScope {
        val tokens = enrichedQuery.split(Regex("\\s+")).filter { it.length >= 3 }
        if (tokens.isEmpty()) return@coroutineScope emptyList()

        // Detect if user included a province name in multi-word query (e.g. "yeniyapan yozgat")
        val detectedProvince = districtFilter?.province
            ?: provinceFilter
            ?: tokens.firstNotNullOfOrNull { TurkeyCitiesData.findByProvinceName(it) }

        // Pick the non-province / non-district token as the settlement name to search
        val settlementToken = tokens.firstOrNull { tok ->
            val normTok = TurkishSearchMatcher.normalize(tok)
            val isProv = detectedProvince != null &&
                TurkishSearchMatcher.normalize(detectedProvince.province) == normTok
            val isDist = districtFilter != null &&
                TurkishSearchMatcher.normalize(districtFilter.name) == normTok
            !isProv && !isDist
        } ?: tokens.first()

        // Capitalize first letter in Turkish locale for TurkiyeAPI query
        val trQuery = TurkeyCitiesData.formatTurkishTitleCase(settlementToken)
        val provId = detectedProvince?.plateCode

        val villagesDef = async {
            runCatchingCancellable {
                turkiyeApiPrimary.getVillages(provinceId = provId, name = trQuery, limit = 25).data.orEmpty()
            }.getOrDefault(emptyList())
        }
        val townsDef = async {
            runCatchingCancellable {
                turkiyeApiPrimary.getTowns(provinceId = provId, name = trQuery, limit = 15).data.orEmpty()
            }.getOrDefault(emptyList())
        }
        val neighborhoodsDef = async {
            runCatchingCancellable {
                turkiyeApiPrimary.getNeighborhoods(provinceId = provId, name = trQuery, limit = 20).data.orEmpty()
            }.getOrDefault(emptyList())
        }

        val out = mutableListOf<PlaceSearchResult>()
        fun appendList(items: List<TurkiyeSettlementItemDto>, kind: LocalityKind) {
            for (item in items) {
                val prov = item.provinceId?.let { TurkeyCitiesData.findByPlateCode(it) }
                    ?: TurkeyCitiesData.findByProvinceName(item.province)
                    ?: continue
                if (provinceFilter != null && prov.plateCode != provinceFilter.plateCode) continue
                val rawDist = item.district?.takeIf { it.isNotBlank() }
                val distName = rawDist?.let {
                    TurkeyDistrictsCatalog.canonicalizeDistrictName(it, prov)
                } ?: if (TurkeyDistrictsCatalog.isMetropolitanProvince(prov.plateCode)) {
                    TurkeyDistrictsCatalog.districtsByPlate[prov.plateCode]?.firstOrNull() ?: prov.province
                } else {
                    "Merkez"
                }
                if (districtFilter != null &&
                    TurkishSearchMatcher.normalize(distName) != TurkishSearchMatcher.normalize(districtFilter.name)
                ) {
                    continue
                }
                val cleanName = formatSettlementName(item.name)
                if (cleanName.isBlank()) continue
                // Verify multi-word query compatibility (e.g. "yeniyapan akdagmadeni")
                val score = TurkishSearchMatcher.matchScore(
                    query = rawQuery,
                    primaryName = cleanName,
                    secondaryContext = "$distName ${prov.province}"
                )
                if (score == 0 && tokens.size > 1) continue

                out.add(
                    PlaceSearchResult(
                        id = "trapi_${kind.key}_${item.id}",
                        title = cleanName,
                        subtitle = "$distName, ${prov.province}",
                        badgeLabel = kind.badgeLabel,
                        province = prov,
                        districtName = distName,
                        localityName = cleanName,
                        latitude = prov.latitude,
                        longitude = prov.longitude,
                        isProvinceDrilldown = false,
                        isDistrictDrilldown = false
                    )
                )
            }
        }

        appendList(villagesDef.await(), LocalityKind.VILLAGE)
        appendList(townsDef.await(), LocalityKind.TOWN)
        appendList(neighborhoodsDef.await(), LocalityKind.NEIGHBORHOOD)
        out
    }

    private fun mapPhotonFeature(
        feature: PhotonFeatureDto,
        provinceFilter: TurkishCity?,
        districtFilter: DistrictOption?
    ): PlaceSearchResult? {
        val props = feature.properties ?: return null
        val coords = feature.geometry?.coordinates ?: return null
        if (coords.size < 2) return null
        val lon = coords[0]
        val lat = coords[1]
        if (!lat.isFinite() || !lon.isFinite()) return null

        // Strictly Turkey only
        if (!props.countryCode.isNullOrBlank() && !props.countryCode.equals("TR", ignoreCase = true)) {
            return null
        }

        // Skip non-settlement POIs (restaurants, shops, roads, etc.)
        val osmKey = props.osmKey.orEmpty()
        val osmVal = props.osmValue.orEmpty()
        val isSettlement = osmKey == "place" ||
            (osmKey == "boundary" && osmVal == "administrative") ||
            props.type in setOf("city", "town", "village", "hamlet", "district", "locality", "county", "state", "suburb")
        if (!isSettlement) return null

        val rawName = props.name?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val province = TurkeyCitiesData.findByProvinceName(props.state)
            ?: TurkeyCitiesData.findByProvinceName(props.city)
            ?: TurkeyCitiesData.findByProvinceName(props.county)
            ?: provinceFilter
            ?: TurkeyCitiesData.findNearest(lat, lon)

        if (provinceFilter != null && province.plateCode != provinceFilter.plateCode) return null

        val officialDistricts = TurkeyDistrictsCatalog.districtsByPlate[province.plateCode].orEmpty()
        val districtCandidates = listOfNotNull(props.county, props.district, props.city, rawName)
        val matchedDistrict = districtCandidates.firstNotNullOfOrNull { cand ->
            matchOfficialDistrict(cand, officialDistricts)
        }
        val districtName = matchedDistrict
            ?: districtFilter?.name
            ?: districtCandidates.firstOrNull {
                TurkishSearchMatcher.normalize(it) != TurkishSearchMatcher.normalize(province.province) &&
                    TurkishSearchMatcher.normalize(it) != TurkishSearchMatcher.normalize(rawName)
            }?.let { TurkeyCitiesData.formatTurkishTitleCase(it) }
            ?: officialDistricts.firstOrNull()
            ?: "Merkez"

        if (districtFilter != null &&
            TurkishSearchMatcher.normalize(districtName) != TurkishSearchMatcher.normalize(districtFilter.name)
        ) {
            return null
        }

        val normRaw = TurkishSearchMatcher.normalize(rawName)
        val normProv = TurkishSearchMatcher.normalize(province.province)
        val normDist = TurkishSearchMatcher.normalize(districtName)

        if (normRaw == normProv) return null // Already covered by 81-province offline search

        val isDistrictItself = normRaw == normDist
        val cleanLocality = if (isDistrictItself) null else formatSettlementName(rawName)

        val badge = when {
            isDistrictItself -> "İlçe"
            osmVal == "village" || osmVal == "hamlet" || props.type == "village" -> "Köy"
            osmVal == "town" || props.type == "town" -> "Belde"
            osmVal in setOf("suburb", "quarter", "neighbourhood") || props.type == "district" || props.type == "locality" -> "Mahalle"
            else -> "Yerleşim"
        }

        return PlaceSearchResult(
            id = "photon_${props.osmId}_${normRaw}_${province.plateCode}",
            title = cleanLocality ?: districtName,
            subtitle = if (cleanLocality != null) {
                "$districtName, ${province.province}"
            } else {
                "${province.province} · Merkez ve köylerini gör"
            },
            badgeLabel = badge,
            province = province,
            districtName = districtName,
            localityName = cleanLocality,
            latitude = lat,
            longitude = lon,
            isProvinceDrilldown = false,
            isDistrictDrilldown = isDistrictItself
        )
    }

    private fun mapNominatimPlace(
        dto: NominatimPlaceDto,
        provinceFilter: TurkishCity?,
        districtFilter: DistrictOption?
    ): PlaceSearchResult? {
        val lat = dto.lat.toDoubleOrNull() ?: return null
        val lon = dto.lon.toDoubleOrNull() ?: return null
        val addr = dto.address

        val rawProvince = addr?.province ?: addr?.state ?: addr?.city
        val province = TurkeyCitiesData.findByProvinceName(rawProvince)
            ?: provinceFilter
            ?: TurkeyCitiesData.findNearest(lat, lon)

        if (provinceFilter != null && province.plateCode != provinceFilter.plateCode) return null

        val officialDistricts = TurkeyDistrictsCatalog.districtsByPlate[province.plateCode].orEmpty()
        val candidates = listOfNotNull(
            addr?.county,
            addr?.town,
            addr?.cityDistrict,
            addr?.district,
            addr?.municipality,
            addr?.city
        )
        val matchedOfficialDistrict = candidates.firstNotNullOfOrNull { cand ->
            matchOfficialDistrict(cand, officialDistricts)
        }

        val districtName = matchedOfficialDistrict
            ?: districtFilter?.name
            ?: candidates.firstOrNull {
                TurkishSearchMatcher.normalize(it) != TurkishSearchMatcher.normalize(province.province)
            }?.let { TurkeyCitiesData.formatTurkishTitleCase(it) }
            ?: officialDistricts.firstOrNull()
            ?: "Merkez"

        if (districtFilter != null &&
            TurkishSearchMatcher.normalize(districtName) != TurkishSearchMatcher.normalize(districtFilter.name)
        ) {
            return null
        }

        val rawLocality = addr?.village
            ?: addr?.hamlet
            ?: addr?.neighbourhood
            ?: addr?.quarter
            ?: addr?.suburb
            ?: dto.name

        val cleanLocality = rawLocality
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { formatSettlementName(it) }
            ?.takeIf {
                val n = TurkishSearchMatcher.normalize(it)
                n != TurkishSearchMatcher.normalize(province.province) &&
                    n != TurkishSearchMatcher.normalize(districtName)
            }

        val isDistrictItself = cleanLocality == null
        val badge = when {
            addr?.village != null || addr?.hamlet != null || dto.addressType == "village" || dto.addressType == "hamlet" -> "Köy"
            dto.addressType == "town" || dto.type == "town" -> "Belde"
            addr?.neighbourhood != null || addr?.quarter != null || addr?.suburb != null -> "Mahalle"
            addr?.municipality != null -> "Belediye"
            isDistrictItself -> "İlçe"
            else -> "Yerleşim"
        }

        val title = cleanLocality ?: districtName
        val subtitle = if (cleanLocality != null) {
            "$districtName, ${province.province}"
        } else {
            "${province.province} · Merkez ve köylerini gör"
        }

        return PlaceSearchResult(
            id = "osm_${dto.placeId}",
            title = title,
            subtitle = subtitle,
            badgeLabel = badge,
            province = province,
            districtName = districtName,
            localityName = cleanLocality,
            latitude = lat,
            longitude = lon,
            isProvinceDrilldown = false,
            isDistrictDrilldown = isDistrictItself
        )
    }

    private fun matchOfficialDistrict(candidate: String, officialDistricts: List<String>): String? {
        val normCand = TurkishSearchMatcher.normalize(candidate)
            .removeSuffix(" ilcesi")
            .removeSuffix(" belediyesi")
            .trim()
        if (normCand.isBlank()) return null
        return officialDistricts.firstOrNull { d ->
            TurkishSearchMatcher.normalize(d) == normCand
        } ?: officialDistricts.firstOrNull { d ->
            val nd = TurkishSearchMatcher.normalize(d)
            nd != "merkez" && (normCand.contains(nd) || nd.contains(normCand))
        }
    }

    private fun formatSettlementName(raw: String): String = Companion.formatSettlementName(raw)

    private fun normalizeSettlementDedupKey(name: String): String = Companion.normalizeSettlementDedupKey(name)

    companion object {
        internal fun formatSettlementName(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            val cleaned = trimmed
                .replace(Regex("\\s+Mah\\.?$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+Mahallesi$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+Köyü$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+Koyu$", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { trimmed }
            val isAllUpper = cleaned.none { it.isLowerCase() }
            return if (isAllUpper) TurkeyCitiesData.formatTurkishTitleCase(cleaned) else cleaned
        }

        internal fun normalizeSettlementDedupKey(name: String): String {
            return TurkishSearchMatcher.normalize(name)
                .removeSuffix(" mahallesi")
                .removeSuffix(" mah")
                .removeSuffix(" koyu")
                .trim()
        }

        fun sortAndMapEntities(
            entities: List<TurkeyLocalityEntity>,
            district: DistrictOption
        ): List<LocalityOption> {
            // Mahalleler ALWAYS come first right after Merkez, then Beldeler, then Köyler
            val kindOrder = mapOf(
                LocalityKind.NEIGHBORHOOD.key to 1,
                LocalityKind.TOWN.key to 2,
                LocalityKind.VILLAGE.key to 3
            )
            val dedupedByName = LinkedHashMap<String, TurkeyLocalityEntity>()
            val sorted = entities.sortedWith { a, b ->
                val ka = kindOrder[a.kind] ?: 4
                val kb = kindOrder[b.kind] ?: 4
                if (ka != kb) ka.compareTo(kb)
                else TurkishSearchMatcher.turkishCollator.compare(a.name, b.name)
            }
            for (entity in sorted) {
                val cleanedName = formatSettlementName(entity.name)
                val normKey = normalizeSettlementDedupKey(cleanedName)
                if (normKey.isBlank()) continue
                dedupedByName.putIfAbsent(normKey, entity.copy(name = cleanedName))
            }
            return dedupedByName.values.map { e ->
                val kind = LocalityKind.fromKey(e.kind)
                LocalityOption(
                    id = "loc_${e.plateCode}_${e.districtNorm}_${e.kind}_${e.normalizedName}",
                    name = e.name,
                    kind = kind,
                    district = district,
                    latitude = e.latitude,
                    longitude = e.longitude
                )
            }
        }

        fun createCenterLocality(district: DistrictOption): LocalityOption {
            val province = district.province
            val districtNorm = TurkishSearchMatcher.normalize(district.name)
            val isProvinceMerkez = district.name.equals("Merkez", ignoreCase = true)
            val displayName = if (isProvinceMerkez) {
                "${province.province} Merkez"
            } else {
                "${district.name} Merkez"
            }
            return LocalityOption(
                id = "center_${province.plateCode}_$districtNorm",
                name = displayName,
                kind = LocalityKind.CENTER,
                district = district,
                latitude = province.latitude,
                longitude = province.longitude
            )
        }

        private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
