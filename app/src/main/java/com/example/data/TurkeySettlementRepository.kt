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
    private val turkiyeApiPrimary: TurkiyeAdminApi,
    private val turkiyeApiFallback: TurkiyeAdminApi,
    private val photonApi: PhotonSearchApi,
    private val nominatimApi: TurkeyPlaceSearchApi,
    private val overpassApi: OverpassSettlementApi
) {

    /**
     * Loads İlçe Merkezi + ALL official villages (köyler), towns (beldeler), and neighborhoods
     * (mahalleler) for ANY of the 973 Turkish districts (e.g. Yozgat -> Akdağmadeni -> Merkez + Yeniyapan + all ~78 villages).
     */
    suspend fun loadLocalitiesForDistrict(district: DistrictOption): List<LocalityOption> =
        withContext(Dispatchers.IO) {
            val province = district.province
            val districtNorm = TurkishSearchMatcher.normalize(district.name)

            val centerItem = LocalityOption(
                id = "center_${province.plateCode}_$districtNorm",
                name = "${district.name} (İlçe Merkezi)",
                kind = LocalityKind.CENTER,
                district = district,
                latitude = province.latitude,
                longitude = province.longitude
            )

            // 1) Fast offline Room cache check
            val cached = dao.getLocalitiesForDistrict(province.plateCode, districtNorm)
            if (cached.isNotEmpty()) {
                return@withContext listOf(centerItem) + sortAndMapEntities(cached, district)
            }

            // 2) Fetch official TÜİK villages + towns + neighborhoods via TurkiyeAPI
            var fetchedEntities = fetchFromTurkiyeApi(province, district, districtNorm)

            // 3) Fallback to OpenStreetMap Overpass API if TurkiyeAPI returned empty
            if (fetchedEntities.isEmpty()) {
                fetchedEntities = fetchFromOverpassFallback(province, district, districtNorm)
            }

            if (fetchedEntities.isNotEmpty()) {
                dao.upsertLocalities(fetchedEntities)
            }

            listOf(centerItem) + sortAndMapEntities(fetchedEntities, district)
        }

    private suspend fun fetchFromTurkiyeApi(
        province: TurkishCity,
        district: DistrictOption,
        districtNorm: String
    ): List<TurkeyLocalityEntity> = coroutineScope {
        val provinceDetail = runCatching {
            turkiyeApiPrimary.getProvinceWithDistricts(province.plateCode).data
        }.getOrNull() ?: runCatching {
            turkiyeApiFallback.getProvinceWithDistricts(province.plateCode).data
        }.getOrNull() ?: return@coroutineScope emptyList()

        val provNorm = TurkishSearchMatcher.normalize(province.province)
        val targetDistrict = provinceDetail.districts.firstOrNull { d ->
            val dn = TurkishSearchMatcher.normalize(d.name)
            dn == districtNorm ||
                (districtNorm == "merkez" && (dn == "merkez" || dn == provNorm)) ||
                (districtNorm == provNorm && dn == "merkez")
        } ?: provinceDetail.districts.maxByOrNull { d ->
            TurkishSearchMatcher.matchScore(district.name, d.name)
        }?.takeIf { TurkishSearchMatcher.matchScore(district.name, it.name) >= 500 }
            ?: return@coroutineScope emptyList()

        val apiToUse = turkiyeApiPrimary

        val villagesDeferred = async {
            runCatching { apiToUse.getVillages(districtId = targetDistrict.id, limit = 500).data }
                .getOrElse {
                    runCatching { turkiyeApiFallback.getVillages(districtId = targetDistrict.id, limit = 500).data }
                        .getOrDefault(emptyList())
                }
        }
        val townsDeferred = async {
            runCatching { apiToUse.getTowns(districtId = targetDistrict.id, limit = 250).data }
                .getOrElse {
                    runCatching { turkiyeApiFallback.getTowns(districtId = targetDistrict.id, limit = 250).data }
                        .getOrDefault(emptyList())
                }
        }
        val neighborhoodsDeferred = async {
            runCatching { apiToUse.getNeighborhoods(districtId = targetDistrict.id, limit = 500).data }
                .getOrElse {
                    runCatching { turkiyeApiFallback.getNeighborhoods(districtId = targetDistrict.id, limit = 500).data }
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

        addItems(towns, LocalityKind.TOWN)
        addItems(villages, LocalityKind.VILLAGE)
        addItems(neighborhoods, LocalityKind.NEIGHBORHOOD)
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

        val elements = runCatching { overpassApi.query(script).elements }.getOrNull().orEmpty()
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

    private fun sortAndMapEntities(
        entities: List<TurkeyLocalityEntity>,
        district: DistrictOption
    ): List<LocalityOption> {
        val kindOrder = mapOf(
            LocalityKind.TOWN.key to 1,
            LocalityKind.VILLAGE.key to 2,
            LocalityKind.NEIGHBORHOOD.key to 3
        )
        return entities
            .sortedWith { a, b ->
                val ka = kindOrder[a.kind] ?: 4
                val kb = kindOrder[b.kind] ?: 4
                if (ka != kb) ka.compareTo(kb)
                else TurkishSearchMatcher.turkishCollator.compare(a.name, b.name)
            }
            .map { e ->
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
                            subtitle = "Plaka ${prov.plateCode.toString().padStart(2, '0')} · İlçelerini ve köylerini gör",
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
                            subtitle = "${match.provinceName} · Merkez ve köylerini gör",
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
                val score = TurkishSearchMatcher.matchScore(trimmed, dist, provinceFilter.province)
                if (score > 0) {
                    val key = "dist_${provinceFilter.plateCode}_${TurkishSearchMatcher.normalize(dist)}"
                    if (seenKeys.add(key)) {
                        scored.add(
                            PlaceSearchResult(
                                id = key,
                                title = dist,
                                subtitle = "${provinceFilter.province} · Merkez ve köylerini gör",
                                badgeLabel = "İlçe",
                                province = provinceFilter,
                                districtName = dist,
                                localityName = null,
                                latitude = provinceFilter.latitude,
                                longitude = provinceFilter.longitude,
                                isProvinceDrilldown = false,
                                isDistrictDrilldown = true
                            ) to score + 15
                        )
                    }
                }
            }
        }

        // Also search any villages/beldeler/mahalleler already cached in Room!
        val firstToken = TurkishSearchMatcher.tokens(trimmed).firstOrNull().orEmpty()
        if (firstToken.length >= 2) {
            val cachedLocs = dao.searchCachedLocalities(firstToken)
            for (loc in cachedLocs) {
                if (provinceFilter != null && loc.plateCode != provinceFilter.plateCode) continue
                val prov = TurkeyCitiesData.findByPlateCode(loc.plateCode)
                val score = TurkishSearchMatcher.matchScore(
                    query = trimmed,
                    primaryName = loc.name,
                    secondaryContext = "${loc.districtDisplayName} ${prov.province}"
                )
                if (score > 0) {
                    val dedupKey = "cached_${loc.plateCode}_${loc.districtNorm}_${loc.normalizedName}"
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
            .map { it.first }
    }

    /**
     * Multi-engine live search across EVERY village (köy), belde, mahalle, ilçe, and il in Turkey.
     * Runs Photon (ASCII-folding autocomplete), Nominatim (with Turkish-diacritic query enrichment),
     * and TurkiyeAPI (official TÜİK villages/towns/neighborhoods) in parallel!
     */
    suspend fun searchLiveTurkishSettlements(
        query: String,
        provinceFilter: TurkishCity? = null,
        districtFilter: DistrictOption? = null
    ): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()

        val enrichedQuery = TurkishSearchMatcher.enrichQueryWithTurkishDiacritics(trimmed)
        val contextSuffix = buildString {
            if (districtFilter != null &&
                !TurkishSearchMatcher.normalize(trimmed).contains(TurkishSearchMatcher.normalize(districtFilter.name))
            ) {
                append(", ${districtFilter.name}")
            }
            val prov = districtFilter?.province ?: provinceFilter
            if (prov != null &&
                !TurkishSearchMatcher.normalize(trimmed).contains(TurkishSearchMatcher.normalize(prov.province))
            ) {
                append(", ${prov.province}")
            }
        }
        val contextualEnriched = "$enrichedQuery$contextSuffix"
        val contextualRaw = "$trimmed$contextSuffix"

        coroutineScope {
            // Engine 1: Photon (Elasticsearch ASCII-folding + instant prefix autocomplete!)
            val photonDeferred = async {
                val res1 = runCatching {
                    photonApi.searchTurkeyAutocomplete(query = contextualRaw, limit = 20).features
                }.getOrDefault(emptyList())
                val res2 = if (!contextualEnriched.equals(contextualRaw, ignoreCase = true)) {
                    runCatching {
                        photonApi.searchTurkeyAutocomplete(query = contextualEnriched, limit = 15).features
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                (res1 + res2).mapNotNull { mapPhotonFeature(it, provinceFilter, districtFilter) }
            }

            // Engine 2: OpenStreetMap Nominatim (great for multi-word village + district + province queries)
            val nominatimDeferred = async {
                val res = runCatching {
                    nominatimApi.searchTurkeyPlaces(query = contextualEnriched, limit = 15)
                }.getOrDefault(emptyList())
                res.mapNotNull { mapNominatimPlace(it, provinceFilter, districtFilter) }
            }

            // Engine 3: Official TÜİK TurkiyeAPI direct village/town/neighborhood lookup
            val turkiyeApiDeferred = async {
                searchTurkiyeApiDirect(trimmed, enrichedQuery, provinceFilter, districtFilter)
            }

            val allRemote = photonDeferred.await() + nominatimDeferred.await() + turkiyeApiDeferred.await()

            val seen = HashSet<String>()
            val scored = mutableListOf<Pair<PlaceSearchResult, Int>>()
            for (item in allRemote) {
                val dedupKey = TurkishSearchMatcher.normalize(
                    "${item.title}|${item.districtName.orEmpty()}|${item.province.plateCode}"
                )
                if (seen.add(dedupKey)) {
                    val matchScore = TurkishSearchMatcher.matchScore(
                        query = trimmed,
                        primaryName = item.title,
                        secondaryContext = "${item.districtName.orEmpty()} ${item.province.province}"
                    )
                    // Keep even remote fuzzy matches (e.g. Photon ASCII match) with a positive baseline
                    val finalScore = if (matchScore > 0) matchScore else 250
                    val kindBoost = when (item.badgeLabel) {
                        "Köy", "Belde" -> 20
                        "Mahalle" -> 10
                        else -> 0
                    }
                    scored.add(item to (finalScore + kindBoost))
                }
            }

            scored
                .sortedByDescending { it.second }
                .take(25)
                .map { it.first }
        }
    }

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
            runCatching {
                turkiyeApiPrimary.getVillages(provinceId = provId, name = trQuery, limit = 25).data
            }.getOrDefault(emptyList())
        }
        val townsDef = async {
            runCatching {
                turkiyeApiPrimary.getTowns(provinceId = provId, name = trQuery, limit = 15).data
            }.getOrDefault(emptyList())
        }
        val neighborhoodsDef = async {
            runCatching {
                turkiyeApiPrimary.getNeighborhoods(provinceId = provId, name = trQuery, limit = 20).data
            }.getOrDefault(emptyList())
        }

        val out = mutableListOf<PlaceSearchResult>()
        fun appendList(items: List<TurkiyeSettlementItemDto>, kind: LocalityKind) {
            for (item in items) {
                val prov = item.provinceId?.let { TurkeyCitiesData.findByPlateCode(it) }
                    ?: TurkeyCitiesData.findByProvinceName(item.province)
                    ?: continue
                if (provinceFilter != null && prov.plateCode != provinceFilter.plateCode) continue
                val distName = item.district?.takeIf { it.isNotBlank() }?.let {
                    TurkeyCitiesData.formatTurkishTitleCase(it)
                } ?: "Merkez"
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

    private fun formatSettlementName(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val isAllUpper = trimmed.none { it.isLowerCase() }
        return if (isAllUpper) TurkeyCitiesData.formatTurkishTitleCase(trimmed) else trimmed
    }
}
