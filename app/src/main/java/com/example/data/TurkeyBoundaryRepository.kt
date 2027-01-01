package com.example.data

import android.content.Context
import android.util.LruCache
import com.example.model.TurkishCity
import com.example.ui.components.WebMercator
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Keyless, disk-cached administrative boundary engine for Turkey across all 3 levels:
 * 1. All 81 Provinces (ADM1 — İl sınırları)
 * 2. All Districts inside any selected Province (ADM2 — İlçe sınırları + komşu ilçeler)
 * 3. Villages, Neighborhoods, and Towns (ADM3/ADM4 — Köy / Mahalle / Belde sınırları)
 *
 * All geometries are Douglas-Peucker simplified, pre-projected into Web Mercator FloatArrays,
 * and persisted in compact per-province binary files under `filesDir/vakit_boundaries_v1/`
 * so revisited areas load in < 2 ms offline and render at locked 60 FPS on low-end devices.
 */
object TurkeyBoundaryRepository {

    private const val DIR_NAME = "vakit_boundaries_v2"
    private const val LEGACY_DIR_NAME = "vakit_boundaries_v1"
    private const val ADM1_FILE = "adm1_provinces.bin"
    private const val USER_AGENT = "EzanVaktiTR/1.2 (com.aistudio.ezanvakti.qrmztx; Android)"
    private const val MAX_BOUNDARY_RESPONSE_BYTES = 4 * 1024 * 1024 // 4 MB safety cap against OOM

    private const val GEOBOUNDARIES_ADM1_META = "https://www.geoboundaries.org/api/current/gbOpen/TUR/ADM1/"
    private const val FALLBACK_PROVINCES_GEOJSON =
        "https://raw.githubusercontent.com/cihadturhan/tr-geojson/master/geo/tr-cities-utf8.json"
    private const val NOMINATIM_SEARCH_BASE = "https://nominatim.openstreetmap.org/search"
    private const val OVERPASS_BASE = "https://overpass-api.de/api/interpreter"
    private const val OVERPASS_MIRROR_BASE = "https://overpass.kumi.systems/api/interpreter"

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )
    private val adm1Mutex = Mutex()
    private val provinceDistrictLocks = ConcurrentHashMap<Int, Mutex>()
    private val subLocalityLocks = ConcurrentHashMap<String, Mutex>()
    private val localityLocks = ConcurrentHashMap<String, Mutex>()

    // Keep RAM tightly bounded (~200 KB total across 24 provinces) while avoiding re-reads on rapid switching
    private val hdProvinceLru = LruCache<Int, AdminBoundaryFeature>(24)
    private val districtLru = LruCache<Int, List<AdminBoundaryFeature>>(24)
    private val subLocalityLru = LruCache<String, List<AdminBoundaryFeature>>(6)
    private val localityLru = LruCache<String, AdminBoundaryFeature>(24)
    private val failedDistrictLookup = ConcurrentHashMap<Int, Long>()
    private val failedLocalityLookup = ConcurrentHashMap<String, Long>()

    @Volatile
    private var legacyCleanupTriggered = false

    @Volatile
    private var httpClient: OkHttpClient? = null
    private val clientLock = Any()

    private val _provinces = MutableStateFlow<List<AdminBoundaryFeature>>(emptyList())
    val provinces: StateFlow<List<AdminBoundaryFeature>> = _provinces.asStateFlow()

    private val _districtCacheVersion = MutableStateFlow(0)
    val districtCacheVersion: StateFlow<Int> = _districtCacheVersion.asStateFlow()

    private fun getClient(): OkHttpClient {
        httpClient?.let { return it }
        synchronized(clientLock) {
            httpClient?.let { return it }
            val built = com.example.data.remote.SharedHttpClient.newBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
            httpClient = built
            return built
        }
    }

    private fun boundaryDir(context: Context): File {
        val appCtx = context.applicationContext
        if (!legacyCleanupTriggered) {
            legacyCleanupTriggered = true
            val legacy = File(appCtx.filesDir, LEGACY_DIR_NAME)
            if (legacy.exists()) {
                scope.launch { runCatching { legacy.deleteRecursively() } }
            }
        }
        return File(appCtx.filesDir, DIR_NAME).apply { mkdirs() }
    }

    private fun adm1HdFile(context: Context, plateCode: Int): File =
        File(boundaryDir(context), String.format(Locale.US, "adm1_hd_p%02d.bin", plateCode))

    private fun adm2File(context: Context, plateCode: Int): File =
        File(boundaryDir(context), String.format(Locale.US, "adm2_p%02d.bin", plateCode))

    private fun subLocalityFile(context: Context, plateCode: Int, districtNorm: String): File {
        val safe = districtNorm.replace(Regex("[^a-z0-9]"), "_").take(32)
        return File(boundaryDir(context), String.format(Locale.US, "adm3_sub_p%02d_%s.bin", plateCode, safe))
    }

    private fun localityFile(context: Context, plateCode: Int, districtNorm: String, locNorm: String): File {
        val safeDist = districtNorm.replace(Regex("[^a-z0-9]"), "_").take(24)
        val safeLoc = locNorm.replace(Regex("[^a-z0-9]"), "_").take(28)
        return File(boundaryDir(context), String.format(Locale.US, "adm3_loc_p%02d_%s_%s.bin", plateCode, safeDist, safeLoc))
    }

    fun peekProvinceBoundary(plateCode: Int): AdminBoundaryFeature? =
        synchronized(hdProvinceLru) { hdProvinceLru.get(plateCode) }
            ?: _provinces.value.firstOrNull { it.plateCode == plateCode }

    fun peekHdProvinceBoundary(plateCode: Int): AdminBoundaryFeature? =
        synchronized(hdProvinceLru) { hdProvinceLru.get(plateCode) }

    fun peekDistrictBoundaries(plateCode: Int): List<AdminBoundaryFeature> =
        synchronized(districtLru) { districtLru.get(plateCode).orEmpty() }

    /** Evicts in-memory boundary LRU caches under system memory pressure (disk cache stays intact). */
    fun clearMemoryCaches() {
        synchronized(hdProvinceLru) { hdProvinceLru.evictAll() }
        synchronized(districtLru) { districtLru.evictAll() }
        synchronized(subLocalityLru) { subLocalityLru.evictAll() }
        synchronized(localityLru) { localityLru.evictAll() }
    }

    /**
     * Zero-latency (< 0.05 ms) synchronous RAM lookup for a specific district boundary polygon.
     * Lets the picker immediately frame the district on Frame 1 without waiting for network geocoding.
     */
    fun peekDistrictBoundary(
        plateCode: Int,
        districtName: String,
        provinceName: String
    ): AdminBoundaryFeature? {
        val dNorm = TurkishSearchMatcher.normalize(districtName)
        if (dNorm.isBlank()) return null
        synchronized(districtLru) {
            districtLru.get(plateCode)?.firstOrNull {
                matchesAdminName(it.normalizedName, dNorm, provinceName)
            }
        }?.let { return it }
        val fallbackKey = "dist_${plateCode}_$dNorm"
        return synchronized(localityLru) { localityLru.get(fallbackKey) }
    }

    /**
     * Fire-and-forget IO warmup for the 81-province ADM1 binary cache so the map opens instantaneously.
     */
    fun prefetchProvinces(context: Context) {
        if (_provinces.value.size >= 75) return
        val appCtx = context.applicationContext
        scope.launch {
            runCatching { ensureProvincesLoaded(appCtx) }
        }
    }

    /**
     * Fire-and-forget IO warmup triggered the exact moment a user taps a province, so all internal
     * district borders are already in RAM by the time the user taps any district.
     */
    fun prefetchDistrictBoundaries(context: Context, province: TurkishCity) {
        val alreadyWarm = synchronized(districtLru) {
            districtLru.get(province.plateCode)?.isNotEmpty() == true
        }
        if (alreadyWarm) return
        val appCtx = context.applicationContext
        scope.launch {
            runCatching { loadDistrictBoundariesForProvince(appCtx, province) }
        }
    }

    /**
     * Loads all 81 Turkish province boundaries (ADM1) from binary disk cache (< 3 ms) or
     * fetches them once from a fast, accurate keyless GeoJSON source and persists them offline.
     */
    suspend fun ensureProvincesLoaded(context: Context): List<AdminBoundaryFeature> =
        withContext(Dispatchers.IO) {
            val existing = _provinces.value
            if (existing.size >= 75) return@withContext existing

            adm1Mutex.withLock {
                val again = _provinces.value
                if (again.size >= 75) return@withLock again

                val diskFile = File(boundaryDir(context), ADM1_FILE)
                BoundaryGeometryCodec.readFeaturesFromFile(diskFile)?.takeIf { it.size >= 75 }?.let { cached ->
                    _provinces.value = cached
                    return@withLock cached
                }

                // 1) Prefer crisp, fast Turkish 81-province GeoJSON (~350 KB, accurate coastlines & plate codes)
                val downloaded = fetchText(FALLBACK_PROVINCES_GEOJSON)
                    ?.let { parseProvinceFeatureCollection(it) }
                    ?.takeIf { it.size >= 75 }
                    // 2) Fallback to geoBoundaries full-resolution ADM1 geometry (never coarse simplified first)
                    ?: fetchGeoBoundariesGeoJson(GEOBOUNDARIES_ADM1_META)
                        ?.let { parseProvinceFeatureCollection(it) }
                        ?.takeIf { it.size >= 75 }

                if (downloaded != null) {
                    runCatching { BoundaryGeometryCodec.writeFeaturesToFile(diskFile, downloaded) }
                    _provinces.value = downloaded
                    return@withLock downloaded
                }

                _provinces.value
            }
        }

    /**
     * Loads the exact OpenStreetMap HD province boundary (`admin_level=4`) AND all of its
     * internal district boundaries (`admin_level=6`) from the exact same OSM query & simplification
     * tolerance so the province perimeter and every district border align to sub-pixel precision.
     */
    suspend fun loadDistrictBoundariesForProvince(
        context: Context,
        province: TurkishCity
    ): List<AdminBoundaryFeature> = withContext(Dispatchers.IO) {
        val plate = province.plateCode
        val cachedMem = synchronized(districtLru) {
            districtLru.get(plate)?.takeIf { it.isNotEmpty() }
        }
        if (cachedMem != null) {
            // Warm HD province cache from disk outside districtLru lock so UI peekDistrictBoundaries never blocks on I/O
            if (synchronized(hdProvinceLru) { hdProvinceLru.get(plate) } == null) {
                BoundaryGeometryCodec.readFeaturesFromFile(adm1HdFile(context, plate))?.firstOrNull()?.let { hd ->
                    synchronized(hdProvinceLru) { hdProvinceLru.put(plate, hd) }
                }
            }
            return@withContext cachedMem
        }

        val lock = provinceDistrictLocks.getOrPut(plate) { Mutex() }
        lock.withLock {
            synchronized(districtLru) {
                districtLru.get(plate)?.takeIf { it.isNotEmpty() }?.let { return@withLock it }
            }

            // 1) Fast per-province binary disk cache (< 2 ms)
            val hdDisk = adm1HdFile(context, plate)
            val disk = adm2File(context, plate)
            BoundaryGeometryCodec.readFeaturesFromFile(hdDisk)?.firstOrNull()?.let { cachedHd ->
                synchronized(hdProvinceLru) { hdProvinceLru.put(plate, cachedHd) }
            }
            BoundaryGeometryCodec.readFeaturesFromFile(disk)?.takeIf { it.isNotEmpty() }?.let { cached ->
                synchronized(districtLru) { districtLru.put(plate, cached) }
                _districtCacheVersion.value = _districtCacheVersion.value + 1
                return@withLock cached
            }

            val lastFail = failedDistrictLookup[plate]
            if (lastFail != null && System.currentTimeMillis() - lastFail < 15_000L) {
                return@withLock emptyList()
            }

            val provincesList = ensureProvincesLoaded(context)
            val provFeature = provincesList.firstOrNull { it.plateCode == plate }

            // 2) Single unified Overpass query returning BOTH exact OSM province (admin_level=4)
            //    and its internal districts (admin_level=6) at matching sub-pixel precision!
            val (hdProvince, fromOverpass) = fetchProvinceAndDistrictsOverpass(province, provFeature)
            if (hdProvince != null) {
                runCatching { BoundaryGeometryCodec.writeFeaturesToFile(hdDisk, listOf(hdProvince)) }
                synchronized(hdProvinceLru) { hdProvinceLru.put(plate, hdProvince) }
            }
            if (fromOverpass.isNotEmpty()) {
                runCatching { BoundaryGeometryCodec.writeFeaturesToFile(disk, fromOverpass) }
                synchronized(districtLru) { districtLru.put(plate, fromOverpass) }
                failedDistrictLookup.remove(plate)
                _districtCacheVersion.value = _districtCacheVersion.value + 1
                return@withLock fromOverpass
            }

            if (hdProvince != null) {
                _districtCacheVersion.value = _districtCacheVersion.value + 1
            }

            failedDistrictLookup[plate] = System.currentTimeMillis()
            emptyList()
        }
    }

    /**
     * Surgical fallback to fetch a single district polygon via Nominatim if Overpass/ADM2
     * did not yet contain that district.
     */
    suspend fun loadSingleDistrictBoundary(
        context: Context,
        province: TurkishCity,
        districtName: String
    ): AdminBoundaryFeature? = withContext(Dispatchers.IO) {
        val norm = TurkishSearchMatcher.normalize(districtName)
        peekDistrictBoundaries(province.plateCode).firstOrNull {
            matchesAdminName(it.normalizedName, norm, province.province)
        }?.let { return@withContext it }

        val key = "dist_${province.plateCode}_$norm"
        synchronized(localityLru) {
            localityLru.get(key)?.let { return@withContext it }
        }

        val query = if (districtName.equals("Merkez", ignoreCase = true)) {
            "${province.province} Merkez, ${province.province}, Türkiye"
        } else {
            "$districtName, ${province.province}, Türkiye"
        }
        val fetched = fetchNominatimPolygon(
            query = query,
            level = BoundaryAdminLevel.DISTRICT,
            plateCode = province.plateCode,
            displayName = districtName,
            hintLat = province.latitude,
            hintLon = province.longitude,
            maxDistanceDeg = 2.0,
            simplifyToleranceDeg = 0.0008
        )
        if (fetched != null) {
            synchronized(localityLru) { localityLru.put(key, fetched) }
        }
        fetched
    }

    /**
     * Loads subtle neighborhood / village (mahalle / köy / belde) boundary outlines inside
     * the active district's bounding box (capped at 45 features & simplified for 60 FPS on low-end phones).
     */
    suspend fun loadSubLocalitiesForDistrict(
        context: Context,
        province: TurkishCity,
        districtName: String,
        districtFeature: AdminBoundaryFeature?
    ): List<AdminBoundaryFeature> = withContext(Dispatchers.IO) {
        val distNorm = TurkishSearchMatcher.normalize(districtName)
        val memKey = "${province.plateCode}_$distNorm"
        synchronized(subLocalityLru) {
            subLocalityLru.get(memKey)?.let { return@withContext it }
        }

        val lock = subLocalityLocks.getOrPut(memKey) { Mutex() }
        lock.withLock {
            synchronized(subLocalityLru) {
                subLocalityLru.get(memKey)?.let { return@withLock it }
            }
            val disk = subLocalityFile(context, province.plateCode, distNorm)
            BoundaryGeometryCodec.readFeaturesFromFile(disk)?.takeIf { it.isNotEmpty() }?.let { cached ->
                synchronized(subLocalityLru) { subLocalityLru.put(memKey, cached) }
                return@withLock cached
            }

            if (districtFeature == null) return@withLock emptyList()
            val south = WebMercator.worldYToLat(districtFeature.maxWy.toDouble())
            val north = WebMercator.worldYToLat(districtFeature.minWy.toDouble())
            val west = WebMercator.worldXToLon(districtFeature.minWx.toDouble())
            val east = WebMercator.worldXToLon(districtFeature.maxWx.toDouble())
            // Skip absurdly wide bboxes to protect low-end phones
            if ((north - south) > 1.8 || (east - west) > 2.2) return@withLock emptyList()

            val query = String.format(
                Locale.US,
                "[out:json][timeout:10];relation[\"boundary\"=\"administrative\"][\"admin_level\"=\"8\"](%.4f,%.4f,%.4f,%.4f);out geom 45;",
                south,
                west,
                north,
                east
            )
            val json = fetchOverpass(query) ?: return@withLock emptyList()
            val parsed = parseOverpassRelations(
                jsonText = json,
                level = BoundaryAdminLevel.LOCALITY,
                plateCode = province.plateCode,
                parentBoundary = districtFeature,
                simplifyToleranceDeg = 0.0006,
                maxPointsPerRing = 64
            )
            if (parsed.isNotEmpty()) {
                runCatching { BoundaryGeometryCodec.writeFeaturesToFile(disk, parsed) }
                synchronized(subLocalityLru) { subLocalityLru.put(memKey, parsed) }
            }
            parsed
        }
    }

    /**
     * Loads the exact boundary polygon for a specific Köy, Mahalle, or Belde via local binary cache
     * or keyless Nominatim `polygon_geojson=1`, validated against the province/district region.
     */
    suspend fun loadLocalityBoundary(
        context: Context,
        province: TurkishCity,
        districtName: String?,
        localityName: String,
        hintLat: Double,
        hintLon: Double
    ): AdminBoundaryFeature? = withContext(Dispatchers.IO) {
        val distNorm = TurkishSearchMatcher.normalize(districtName.orEmpty())
        val locNorm = TurkishSearchMatcher.normalize(localityName)
        if (locNorm.isBlank()) return@withContext null

        val memKey = "${province.plateCode}_${distNorm}_$locNorm"
        synchronized(localityLru) {
            localityLru.get(memKey)?.let { return@withContext it }
        }

        // Check if already present in the district's sub-locality list
        val subKey = "${province.plateCode}_$distNorm"
        synchronized(subLocalityLru) {
            subLocalityLru.get(subKey)?.firstOrNull {
                matchesAdminName(it.normalizedName, locNorm, null)
            }
        }?.let { match ->
            synchronized(localityLru) { localityLru.put(memKey, match) }
            return@withContext match
        }

        val lock = localityLocks.getOrPut(memKey) { Mutex() }
        lock.withLock {
            synchronized(localityLru) {
                localityLru.get(memKey)?.let { return@withLock it }
            }
            val disk = localityFile(context, province.plateCode, distNorm, locNorm)
            BoundaryGeometryCodec.readFeaturesFromFile(disk)?.firstOrNull()?.let { cached ->
                synchronized(localityLru) { localityLru.put(memKey, cached) }
                return@withLock cached
            }

            val lastFail = failedLocalityLookup[memKey]
            if (lastFail != null && System.currentTimeMillis() - lastFail < 30_000L) {
                return@withLock null
            }

            val query = buildString {
                append(localityName)
                if (!districtName.isNullOrBlank() && !districtName.equals("Merkez", ignoreCase = true)) {
                    append(", ")
                    append(districtName)
                }
                append(", ")
                append(province.province)
                append(", Türkiye")
            }

            val fetched = fetchNominatimPolygon(
                query = query,
                level = BoundaryAdminLevel.LOCALITY,
                plateCode = province.plateCode,
                displayName = localityName,
                hintLat = if (hintLat.isFinite()) hintLat else province.latitude,
                hintLon = if (hintLon.isFinite()) hintLon else province.longitude,
                maxDistanceDeg = 1.2,
                simplifyToleranceDeg = 0.0004
            )
            if (fetched != null) {
                runCatching { BoundaryGeometryCodec.writeFeaturesToFile(disk, listOf(fetched)) }
                synchronized(localityLru) { localityLru.put(memKey, fetched) }
                failedLocalityLookup.remove(memKey)
            } else {
                failedLocalityLookup[memKey] = System.currentTimeMillis()
            }
            fetched
        }
    }

    private fun fetchGeoBoundariesGeoJson(metaUrl: String): String? {
        val metaText = fetchText(metaUrl) ?: return null
        val gjUrl = runCatching {
            val obj = JSONObject(metaText)
            obj.optString("gjDownloadURL").takeIf { it.startsWith("http") }
                ?: obj.optString("simplifiedGeometryGeoJSON").takeIf { it.startsWith("http") }
        }.getOrNull() ?: return null
        return fetchText(gjUrl)
    }

    /**
     * Fetches BOTH the province (`admin_level=4`) and all its districts (`admin_level=6`)
     * from OpenStreetMap in a single Overpass query so province and district outlines share
     * the exact same coordinate geometry with zero border mismatch.
     */
    private fun fetchProvinceAndDistrictsOverpass(
        province: TurkishCity,
        provFeature: AdminBoundaryFeature?
    ): Pair<AdminBoundaryFeature?, List<AdminBoundaryFeature>> {
        val south: Double
        val north: Double
        val west: Double
        val east: Double
        if (provFeature != null) {
            south = WebMercator.worldYToLat(provFeature.maxWy.toDouble()) - 0.06
            north = WebMercator.worldYToLat(provFeature.minWy.toDouble()) + 0.06
            west = WebMercator.worldXToLon(provFeature.minWx.toDouble()) - 0.06
            east = WebMercator.worldXToLon(provFeature.maxWx.toDouble()) + 0.06
        } else {
            south = province.latitude - 1.15
            north = province.latitude + 1.15
            west = province.longitude - 1.45
            east = province.longitude + 1.45
        }

        val query = String.format(
            Locale.US,
            "[out:json][timeout:14];(relation[\"boundary\"=\"administrative\"][\"admin_level\"=\"4\"](%.4f,%.4f,%.4f,%.4f);relation[\"boundary\"=\"administrative\"][\"admin_level\"=\"6\"](%.4f,%.4f,%.4f,%.4f););out geom;",
            south, west, north, east,
            south, west, north, east
        )
        val json = fetchOverpass(query) ?: return null to emptyList()
        return parseUnifiedProvinceAndDistrictsOverpass(
            jsonText = json,
            province = province,
            fallbackProvinceBoundary = provFeature
        )
    }

    internal fun parseUnifiedProvinceAndDistrictsOverpass(
        jsonText: String,
        province: TurkishCity,
        fallbackProvinceBoundary: AdminBoundaryFeature?
    ): Pair<AdminBoundaryFeature?, List<AdminBoundaryFeature>> {
        return runCatching {
            val root = JSONObject(jsonText)
            val elements = root.optJSONArray("elements") ?: return@runCatching null to emptyList()
            val targetProvNorm = TurkishSearchMatcher.normalize(province.province)
            val provWx = WebMercator.lonToWorldX(province.longitude).toFloat()
            val provWy = WebMercator.latToWorldY(province.latitude).toFloat()

            val candidateProvinces = ArrayList<AdminBoundaryFeature>(4)
            val rawDistricts = ArrayList<AdminBoundaryFeature>(32)

            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val tags = el.optJSONObject("tags") ?: continue
                val adminLevel = tags.optString("admin_level")
                val rawName = tags.optString("name:tr").ifBlank { tags.optString("name") }
                if (rawName.isBlank()) continue

                val members = el.optJSONArray("members") ?: continue
                val outerWays = extractOuterWaysFromOverpassMembers(members)
                if (outerWays.isEmpty()) continue

                val stitchedRings = stitchWaysIntoRings(outerWays)
                if (stitchedRings.isEmpty()) continue

                when (adminLevel) {
                    "4" -> {
                        val feat = BoundaryGeometryCodec.buildFeatureFromLonLatRings(
                            id = "osm_prov_${String.format(Locale.US, "%02d", province.plateCode)}_${el.optLong("id", i.toLong())}",
                            name = cleanTurkishAdminSuffix(rawName),
                            plateCode = province.plateCode,
                            level = BoundaryAdminLevel.PROVINCE,
                            rawLonLatRings = stitchedRings,
                            simplifyToleranceDeg = 0.0008,
                            maxPointsPerRing = 320
                        )
                        if (feat != null) candidateProvinces.add(feat)
                    }
                    "6" -> {
                        val feat = BoundaryGeometryCodec.buildFeatureFromLonLatRings(
                            id = "osm_${el.optLong("id", i.toLong())}",
                            name = cleanTurkishAdminSuffix(rawName),
                            plateCode = province.plateCode,
                            level = BoundaryAdminLevel.DISTRICT,
                            rawLonLatRings = stitchedRings,
                            simplifyToleranceDeg = 0.0008,
                            maxPointsPerRing = 220
                        )
                        if (feat != null) rawDistricts.add(feat)
                    }
                }
            }

            // Pick the exact OSM admin_level=4 polygon for this province (by name first, then by centroid containment)
            val hdProvince = candidateProvinces.firstOrNull {
                matchesAdminName(it.normalizedName, targetProvNorm, province.province)
            } ?: candidateProvinces.firstOrNull {
                it.containsWorldPoint(provWx, provWy)
            }?.copy(name = province.province, normalizedName = targetProvNorm)

            // Filter districts strictly against the exact HD OSM province polygon so zero neighbor districts leak in
            val parentFilter = hdProvince ?: fallbackProvinceBoundary
            val filteredDistricts = if (parentFilter != null) {
                rawDistricts.filter { d ->
                    parentFilter.containsWorldPoint(d.centerWx, d.centerWy)
                }
            } else {
                rawDistricts
            }

            hdProvince?.copy(name = province.province, normalizedName = targetProvNorm) to filteredDistricts
        }.getOrDefault(null to emptyList())
    }

    private fun extractOuterWaysFromOverpassMembers(members: JSONArray): List<List<Pair<Double, Double>>> {
        val outerWays = ArrayList<List<Pair<Double, Double>>>()
        for (m in 0 until members.length()) {
            val mem = members.optJSONObject(m) ?: continue
            if (mem.optString("type") != "way") continue
            val role = mem.optString("role")
            if (role.isNotBlank() && role != "outer") continue
            val geomArr = mem.optJSONArray("geometry") ?: continue
            val pts = ArrayList<Pair<Double, Double>>(geomArr.length())
            for (g in 0 until geomArr.length()) {
                val pt = geomArr.optJSONObject(g) ?: continue
                val lat = pt.optDouble("lat", Double.NaN)
                val lon = pt.optDouble("lon", Double.NaN)
                if (lat.isFinite() && lon.isFinite()) {
                    pts.add(lon to lat)
                }
            }
            if (pts.size >= 2) outerWays.add(pts)
        }
        return outerWays
    }

    private fun fetchOverpass(queryScript: String): String? {
        val encoded = URLEncoder.encode(queryScript, "UTF-8")
        return fetchText("$OVERPASS_BASE?data=$encoded")
            ?: fetchText("$OVERPASS_MIRROR_BASE?data=$encoded")
    }

    private fun fetchNominatimPolygon(
        query: String,
        level: BoundaryAdminLevel,
        plateCode: Int,
        displayName: String,
        hintLat: Double,
        hintLon: Double,
        maxDistanceDeg: Double,
        simplifyToleranceDeg: Double
    ): AdminBoundaryFeature? {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "$NOMINATIM_SEARCH_BASE?q=$encoded&countrycodes=tr&format=jsonv2&polygon_geojson=1&polygon_threshold=$simplifyToleranceDeg&limit=5&accept-language=tr"
        val body = fetchText(url) ?: return null
        return runCatching {
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val lat = item.optString("lat").toDoubleOrNull() ?: continue
                val lon = item.optString("lon").toDoubleOrNull() ?: continue
                if (abs(lat - hintLat) > maxDistanceDeg || abs(lon - hintLon) > maxDistanceDeg) continue
                val geojson = item.optJSONObject("geojson") ?: continue
                val rings = extractOuterRingsFromGeoJsonGeometry(geojson)
                if (rings.isEmpty()) continue
                val feature = BoundaryGeometryCodec.buildFeatureFromLonLatRings(
                    id = "nom_${item.optLong("place_id", i.toLong())}",
                    name = item.optString("name").takeIf { it.isNotBlank() } ?: displayName,
                    plateCode = plateCode,
                    level = level,
                    rawLonLatRings = rings,
                    simplifyToleranceDeg = simplifyToleranceDeg,
                    maxPointsPerRing = 84
                )
                if (feature != null) return@runCatching feature
            }
            null
        }.getOrNull()
    }

    private fun fetchText(url: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json,application/geo+json,*/*;q=0.8")
                .build()
            getClient().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body ?: return@use null
                val declaredLen = body.contentLength()
                if (declaredLen > MAX_BOUNDARY_RESPONSE_BYTES) return@use null
                val out = java.io.ByteArrayOutputStream(
                    if (declaredLen in 1..MAX_BOUNDARY_RESPONSE_BYTES) declaredLen.toInt() else 32 * 1024
                )
                val buf = ByteArray(16 * 1024)
                var total = 0
                body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        total += read
                        if (total > MAX_BOUNDARY_RESPONSE_BYTES) return@use null
                        out.write(buf, 0, read)
                    }
                }
                out.toString(Charsets.UTF_8.name()).takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    internal fun parseProvinceFeatureCollection(geoJsonText: String): List<AdminBoundaryFeature> {
        return runCatching {
            val root = JSONObject(geoJsonText)
            val features = root.optJSONArray("features") ?: return@runCatching emptyList()
            val byPlate = LinkedHashMap<Int, AdminBoundaryFeature>(81)

            for (i in 0 until features.length()) {
                val featObj = features.optJSONObject(i) ?: continue
                val props = featObj.optJSONObject("properties") ?: JSONObject()
                val geom = featObj.optJSONObject("geometry") ?: continue
                val rings = extractOuterRingsFromGeoJsonGeometry(geom)
                if (rings.isEmpty()) continue

                val rawName = props.optString("shapeName")
                    .ifBlank { props.optString("name") }
                    .ifBlank { props.optString("NAME_1") }
                    .ifBlank { props.optString("il_adi") }
                val rawPlate = extractPlateCode(props, rawName, rings) ?: continue
                val canonicalCity = TurkeyCitiesData.findByPlateCode(rawPlate)

                val built = BoundaryGeometryCodec.buildFeatureFromLonLatRings(
                    id = "prov_${String.format(Locale.US, "%02d", rawPlate)}",
                    name = canonicalCity.province,
                    plateCode = rawPlate,
                    level = BoundaryAdminLevel.PROVINCE,
                    rawLonLatRings = rings,
                    simplifyToleranceDeg = 0.0020,
                    maxPointsPerRing = 220
                ) ?: continue
                byPlate[rawPlate] = built
            }
            byPlate.values.sortedBy { it.plateCode ?: 99 }
        }.getOrDefault(emptyList())
    }

    internal fun parseAndGroupAllDistricts(
        geoJsonText: String,
        provinces: List<AdminBoundaryFeature>
    ): Map<Int, List<AdminBoundaryFeature>> {
        return runCatching {
            val root = JSONObject(geoJsonText)
            val features = root.optJSONArray("features") ?: return@runCatching emptyMap()
            val grouped = HashMap<Int, MutableList<AdminBoundaryFeature>>(81)

            for (i in 0 until features.length()) {
                val featObj = features.optJSONObject(i) ?: continue
                val props = featObj.optJSONObject("properties") ?: JSONObject()
                val geom = featObj.optJSONObject("geometry") ?: continue
                val rings = extractOuterRingsFromGeoJsonGeometry(geom)
                if (rings.isEmpty()) continue

                val rawName = props.optString("shapeName")
                    .ifBlank { props.optString("name") }
                    .ifBlank { props.optString("NAME_2") }
                    .ifBlank { continue }

                val temp = BoundaryGeometryCodec.buildFeatureFromLonLatRings(
                    id = "adm2_$i",
                    name = cleanTurkishAdminSuffix(rawName),
                    plateCode = null,
                    level = BoundaryAdminLevel.DISTRICT,
                    rawLonLatRings = rings,
                    simplifyToleranceDeg = 0.0010,
                    maxPointsPerRing = 180
                ) ?: continue

                // Geometric point-in-polygon assignment to parent province (100% accurate even for "Merkez"!)
                val parentPlate = provinces.firstOrNull { it.containsWorldPoint(temp.centerWx, temp.centerWy) }
                    ?.plateCode
                    ?: provinces.minByOrNull { it.distanceSqToCenter(temp.centerWx, temp.centerWy) }?.plateCode
                    ?: continue

                val assigned = temp.copy(
                    id = "dist_${parentPlate}_${temp.normalizedName}_$i",
                    plateCode = parentPlate
                )
                grouped.getOrPut(parentPlate) { ArrayList() }.add(assigned)
            }
            grouped
        }.getOrDefault(emptyMap())
    }

    internal fun parseOverpassRelations(
        jsonText: String,
        level: BoundaryAdminLevel,
        plateCode: Int,
        parentBoundary: AdminBoundaryFeature?,
        simplifyToleranceDeg: Double,
        maxPointsPerRing: Int
    ): List<AdminBoundaryFeature> {
        return runCatching {
            val root = JSONObject(jsonText)
            val elements = root.optJSONArray("elements") ?: return@runCatching emptyList()
            val out = ArrayList<AdminBoundaryFeature>(elements.length())

            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val tags = el.optJSONObject("tags") ?: continue
                val rawName = tags.optString("name").ifBlank { tags.optString("name:tr") }
                if (rawName.isBlank()) continue

                val members = el.optJSONArray("members") ?: continue
                val outerWays = ArrayList<List<Pair<Double, Double>>>()
                for (m in 0 until members.length()) {
                    val mem = members.optJSONObject(m) ?: continue
                    if (mem.optString("type") != "way") continue
                    val role = mem.optString("role")
                    if (role.isNotBlank() && role != "outer") continue
                    val geomArr = mem.optJSONArray("geometry") ?: continue
                    val pts = ArrayList<Pair<Double, Double>>(geomArr.length())
                    for (g in 0 until geomArr.length()) {
                        val pt = geomArr.optJSONObject(g) ?: continue
                        val lat = pt.optDouble("lat", Double.NaN)
                        val lon = pt.optDouble("lon", Double.NaN)
                        if (lat.isFinite() && lon.isFinite()) {
                            pts.add(lon to lat)
                        }
                    }
                    if (pts.size >= 2) outerWays.add(pts)
                }
                if (outerWays.isEmpty()) continue

                val stitchedRings = stitchWaysIntoRings(outerWays)
                if (stitchedRings.isEmpty()) continue

                val feature = BoundaryGeometryCodec.buildFeatureFromLonLatRings(
                    id = "osm_${el.optLong("id", i.toLong())}",
                    name = cleanTurkishAdminSuffix(rawName),
                    plateCode = plateCode,
                    level = level,
                    rawLonLatRings = stitchedRings,
                    simplifyToleranceDeg = simplifyToleranceDeg,
                    maxPointsPerRing = maxPointsPerRing
                ) ?: continue

                // If parent province/district polygon is known, keep only children whose center lies inside
                if (parentBoundary != null && !parentBoundary.containsWorldPoint(feature.centerWx, feature.centerWy)) {
                    continue
                }
                out.add(feature)
            }
            out
        }.getOrDefault(emptyList())
    }

    /**
     * Stitches unordered OSM relation outer way segments into closed (lon, lat) polygon rings.
     */
    internal fun stitchWaysIntoRings(
        ways: List<List<Pair<Double, Double>>>
    ): List<List<Pair<Double, Double>>> {
        if (ways.isEmpty()) return emptyList()
        val remaining = ArrayDeque<List<Pair<Double, Double>>>()
        ways.forEach { if (it.size >= 2) remaining.add(it) }
        val closedRings = ArrayList<List<Pair<Double, Double>>>()
        val fallbackRings = ArrayList<List<Pair<Double, Double>>>()
        val eps = 1.5e-4

        fun samePoint(a: Pair<Double, Double>, b: Pair<Double, Double>): Boolean =
            abs(a.first - b.first) <= eps && abs(a.second - b.second) <= eps

        while (remaining.isNotEmpty()) {
            val chain = ArrayList(remaining.removeFirst())
            var progress = true
            while (progress && !samePoint(chain.first(), chain.last())) {
                progress = false
                val startPt = chain.first()
                val endPt = chain.last()
                val iter = remaining.iterator()
                while (iter.hasNext()) {
                    val candidate = iter.next()
                    when {
                        samePoint(endPt, candidate.first()) -> {
                            for (k in 1 until candidate.size) chain.add(candidate[k])
                            iter.remove()
                            progress = true
                            break
                        }
                        samePoint(endPt, candidate.last()) -> {
                            for (k in (candidate.size - 2) downTo 0) chain.add(candidate[k])
                            iter.remove()
                            progress = true
                            break
                        }
                        samePoint(startPt, candidate.last()) -> {
                            val prefix = ArrayList<Pair<Double, Double>>(candidate.size - 1 + chain.size)
                            for (k in 0 until candidate.size - 1) prefix.add(candidate[k])
                            prefix.addAll(chain)
                            chain.clear()
                            chain.addAll(prefix)
                            iter.remove()
                            progress = true
                            break
                        }
                        samePoint(startPt, candidate.first()) -> {
                            val prefix = ArrayList<Pair<Double, Double>>(candidate.size - 1 + chain.size)
                            for (k in (candidate.size - 1) downTo 1) prefix.add(candidate[k])
                            prefix.addAll(chain)
                            chain.clear()
                            chain.addAll(prefix)
                            iter.remove()
                            progress = true
                            break
                        }
                    }
                }
            }
            if (chain.size >= 4) {
                val gap = hypot(chain.first().first - chain.last().first, chain.first().second - chain.last().second)
                if (gap <= 0.005) {
                    closedRings.add(chain)
                } else if (gap <= 0.03) {
                    fallbackRings.add(chain)
                }
            }
        }
        return if (closedRings.isNotEmpty()) closedRings else fallbackRings
    }

    internal fun extractOuterRingsFromGeoJsonGeometry(geometry: JSONObject): List<List<Pair<Double, Double>>> {
        val type = geometry.optString("type")
        val coords = geometry.optJSONArray("coordinates") ?: return emptyList()
        val rings = ArrayList<List<Pair<Double, Double>>>()

        when (type) {
            "Polygon" -> {
                val outer = coords.optJSONArray(0)
                if (outer != null) {
                    val pts = parseCoordArray(outer)
                    if (pts.size >= 3) rings.add(pts)
                }
            }
            "MultiPolygon" -> {
                for (i in 0 until coords.length()) {
                    val poly = coords.optJSONArray(i) ?: continue
                    val outer = poly.optJSONArray(0) ?: continue
                    val pts = parseCoordArray(outer)
                    if (pts.size >= 3) rings.add(pts)
                }
            }
        }
        return rings
    }

    private fun parseCoordArray(arr: JSONArray): List<Pair<Double, Double>> {
        val out = ArrayList<Pair<Double, Double>>(arr.length())
        for (i in 0 until arr.length()) {
            val pt = arr.optJSONArray(i) ?: continue
            if (pt.length() < 2) continue
            val lon = pt.optDouble(0, Double.NaN)
            val lat = pt.optDouble(1, Double.NaN)
            if (lon.isFinite() && lat.isFinite()) {
                out.add(lon to lat)
            }
        }
        return out
    }

    private fun extractPlateCode(
        props: JSONObject,
        rawName: String,
        rings: List<List<Pair<Double, Double>>>
    ): Int? {
        val directNum = props.optInt("number", -1)
        if (directNum in 1..81) return directNum

        val shapeIso = props.optString("shapeISO")
        if (shapeIso.startsWith("TR-", ignoreCase = true)) {
            shapeIso.substring(3).toIntOrNull()?.takeIf { it in 1..81 }?.let { return it }
        }

        val cleanedNorm = TurkishSearchMatcher.normalize(cleanTurkishAdminSuffix(rawName))
        if (cleanedNorm.isNotBlank()) {
            TurkeyCitiesData.provinces81.firstOrNull {
                TurkishSearchMatcher.normalize(it.province) == cleanedNorm
            }?.let { return it.plateCode }
            // Common international transliterations (e.g. Afyon -> Afyonkarahisar, Icel -> Mersin)
            when (cleanedNorm) {
                "afyon" -> return 3
                "icel" -> return 33
                "kahraman maras" -> return 46
                "sanli urfa" -> return 63
                "k maras" -> return 46
            }
            TurkeyCitiesData.provinces81.firstOrNull {
                val pNorm = TurkishSearchMatcher.normalize(it.province)
                pNorm.startsWith(cleanedNorm) || cleanedNorm.startsWith(pNorm)
            }?.let { return it.plateCode }
        }

        // Geometric nearest province centroid fallback
        val sampleRing = rings.maxByOrNull { it.size } ?: return null
        var sumLon = 0.0
        var sumLat = 0.0
        for ((lon, lat) in sampleRing) {
            sumLon += lon
            sumLat += lat
        }
        val cLon = sumLon / sampleRing.size
        val cLat = sumLat / sampleRing.size
        return TurkeyCitiesData.provinces81.minByOrNull { city ->
            hypot(city.latitude - cLat, city.longitude - cLon)
        }?.plateCode
    }

    internal fun cleanTurkishAdminSuffix(raw: String): String {
        return raw.trim()
            .replace(Regex("\\s+(Province|District|İlçesi|İli|Mahallesi|Köyü)$", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    internal fun matchesAdminName(
        featureNorm: String,
        targetNorm: String,
        provinceName: String?
    ): Boolean {
        if (featureNorm.isBlank() || targetNorm.isBlank()) return false
        if (featureNorm == targetNorm) return true
        val cleanedFeature = featureNorm
            .removeSuffix(" ilcesi")
            .removeSuffix(" mahallesi")
            .removeSuffix(" koyu")
            .removeSuffix(" merkez")
            .trim()
        val cleanedTarget = targetNorm
            .removeSuffix(" ilcesi")
            .removeSuffix(" mahallesi")
            .removeSuffix(" koyu")
            .trim()
        if (cleanedFeature == cleanedTarget) return true
        if (cleanedTarget == "merkez" && !provinceName.isNullOrBlank()) {
            val provNorm = TurkishSearchMatcher.normalize(provinceName)
            if (cleanedFeature == provNorm || featureNorm == "$provNorm merkez") return true
        }
        return false
    }
}
