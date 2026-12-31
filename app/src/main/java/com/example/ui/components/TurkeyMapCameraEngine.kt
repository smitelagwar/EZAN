package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.example.data.AdminBoundaryFeature
import com.example.data.TurkeyCitiesData
import com.example.model.TurkishCity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

enum class MapFocusLevel {
    COUNTRY,
    PROVINCE,
    DISTRICT,
    LOCALITY
}

data class MapCameraState(
    val worldX: Double,
    val worldY: Double,
    val zoom: Double
) {
    val latitude: Double get() = WebMercator.worldYToLat(worldY)
    val longitude: Double get() = WebMercator.worldXToLon(worldX)

    companion object {
        fun fromLatLon(lat: Double, lon: Double, zoom: Double): MapCameraState = MapCameraState(
            worldX = WebMercator.lonToWorldX(lon),
            worldY = WebMercator.latToWorldY(lat),
            zoom = zoom.coerceIn(3.0, 16.5)
        )
    }
}

data class TurkeyMapCameraTarget(
    val level: MapFocusLevel,
    val latitude: Double,
    val longitude: Double,
    val zoom: Double? = null,
    val title: String,
    val subtitle: String? = null,
    val plateCode: Int? = null,
    val districtName: String? = null,
    val localityName: String? = null,
    val badgeLabel: String? = null,
    val showPin: Boolean = true,
    val isResolvingCoords: Boolean = false
)

/**
 * Maps current location picker state into a smooth, deterministic [TurkeyMapCameraTarget]
 * across Country -> Province -> District -> Locality -> Confirmed and live search states.
 */
fun buildPickerMapTarget(
    isConfirmed: Boolean,
    selectedCity: TurkishCity,
    pickerProvince: TurkishCity?,
    pickerDistrict: com.example.model.DistrictOption?,
    pickerMapLat: Double?,
    pickerMapLon: Double?,
    isResolvingMapCoords: Boolean,
    searchQuery: String,
    searchResults: List<com.example.model.PlaceSearchResult>,
    overviewSubtitle: String? = null
): TurkeyMapCameraTarget {
    if (isConfirmed) {
        val level = when {
            !selectedCity.locality.isNullOrBlank() -> MapFocusLevel.LOCALITY
            !selectedCity.district.isNullOrBlank() -> MapFocusLevel.DISTRICT
            else -> MapFocusLevel.PROVINCE
        }
        val lat = pickerMapLat?.takeIf { it.isFinite() }
            ?: selectedCity.latitude.takeIf { it.isFinite() }
            ?: WebMercator.TURKEY_CENTER_LAT
        val lon = pickerMapLon?.takeIf { it.isFinite() }
            ?: selectedCity.longitude.takeIf { it.isFinite() }
            ?: WebMercator.TURKEY_CENTER_LON
        val mapHudTitle = when {
            !selectedCity.locality.isNullOrBlank() && !selectedCity.district.isNullOrBlank() ->
                "${selectedCity.district} · ${selectedCity.province}"
            !selectedCity.district.isNullOrBlank() ->
                "${selectedCity.district} · Harita"
            else ->
                "${selectedCity.province} · Harita"
        }
        return TurkeyMapCameraTarget(
            level = level,
            latitude = lat,
            longitude = lon,
            title = mapHudTitle,
            subtitle = null,
            plateCode = selectedCity.plateCode,
            districtName = selectedCity.district,
            localityName = selectedCity.locality,
            badgeLabel = "Seçili",
            showPin = true,
            isResolvingCoords = isResolvingMapCoords
        )
    }

    val trimmedQuery = searchQuery.trim()
    if (trimmedQuery.length >= 3 && searchResults.isNotEmpty()) {
        val top = searchResults.first()
        if (top.latitude.isFinite() && top.longitude.isFinite()) {
            val level = when {
                !top.localityName.isNullOrBlank() -> MapFocusLevel.LOCALITY
                !top.districtName.isNullOrBlank() -> MapFocusLevel.DISTRICT
                else -> MapFocusLevel.PROVINCE
            }
            return TurkeyMapCameraTarget(
                level = level,
                latitude = top.latitude,
                longitude = top.longitude,
                zoom = if (level == MapFocusLevel.PROVINCE) WebMercator.provinceFocusZoom(top.province.plateCode) else null,
                title = top.title,
                subtitle = top.subtitle,
                plateCode = top.province.plateCode,
                districtName = top.districtName,
                localityName = top.localityName,
                badgeLabel = top.badgeLabel,
                showPin = true,
                isResolvingCoords = false
            )
        }
    }

    if (pickerDistrict != null) {
        val province = pickerDistrict.province
        val isMerkez = pickerDistrict.name.equals("Merkez", ignoreCase = true)
        val lat = pickerMapLat?.takeIf { it.isFinite() } ?: province.latitude
        val lon = pickerMapLon?.takeIf { it.isFinite() } ?: province.longitude
        val stillAtProvinceCenter = isResolvingMapCoords &&
            !isMerkez &&
            abs(lat - province.latitude) < 1e-4 &&
            abs(lon - province.longitude) < 1e-4
        return TurkeyMapCameraTarget(
            level = if (stillAtProvinceCenter) MapFocusLevel.PROVINCE else MapFocusLevel.DISTRICT,
            latitude = lat,
            longitude = lon,
            zoom = if (stillAtProvinceCenter) {
                (WebMercator.provinceFocusZoom(province.plateCode) + 0.85).coerceAtMost(10.6)
            } else {
                null
            },
            title = if (isMerkez) "${province.province} Merkez" else pickerDistrict.name,
            subtitle = "${province.province} · Mahalle veya köy seçin",
            plateCode = province.plateCode,
            districtName = pickerDistrict.name,
            localityName = null,
            badgeLabel = if (isMerkez) "Merkez" else "İlçe",
            showPin = true,
            isResolvingCoords = isResolvingMapCoords
        )
    }

    if (pickerProvince != null) {
        val lat = pickerMapLat?.takeIf { it.isFinite() } ?: pickerProvince.latitude
        val lon = pickerMapLon?.takeIf { it.isFinite() } ?: pickerProvince.longitude
        return TurkeyMapCameraTarget(
            level = MapFocusLevel.PROVINCE,
            latitude = lat,
            longitude = lon,
            zoom = WebMercator.provinceFocusZoom(pickerProvince.plateCode),
            title = pickerProvince.province,
            subtitle = "İlçe seçin",
            plateCode = pickerProvince.plateCode,
            districtName = null,
            localityName = null,
            badgeLabel = "İl",
            showPin = true,
            isResolvingCoords = false
        )
    }

    return TurkeyMapCameraTarget(
        level = MapFocusLevel.COUNTRY,
        latitude = WebMercator.TURKEY_CENTER_LAT,
        longitude = WebMercator.TURKEY_CENTER_LON,
        title = "Türkiye",
        subtitle = overviewSubtitle ?: "Aşağıdan il seçin",
        plateCode = null,
        districtName = null,
        localityName = null,
        badgeLabel = "81 İl",
        showPin = false,
        isResolvingCoords = false
    )
}

/**
 * Standard EPSG:3857 Web Mercator projection matching Slippy Map tiles (CartoDB / OSM / MapLibre)
 * down to sub-pixel precision, so offline vector borders and live cartographic tiles align 1:1.
 */
object WebMercator {
    const val TILE_SIZE_DP = 256.0
    const val TURKEY_CENTER_LAT = 39.05
    const val TURKEY_CENTER_LON = 35.25
    const val TURKEY_MIN_LON = 25.55
    const val TURKEY_MAX_LON = 44.95
    const val TURKEY_MIN_LAT = 35.65
    const val TURKEY_MAX_LAT = 42.30

    fun lonToWorldX(lon: Double): Double {
        val safeLon = if (lon.isFinite()) lon.coerceIn(-180.0, 180.0) else TURKEY_CENTER_LON
        return (safeLon + 180.0) / 360.0
    }

    fun latToWorldY(lat: Double): Double {
        val safeLat = if (lat.isFinite()) lat.coerceIn(-85.05112878, 85.05112878) else TURKEY_CENTER_LAT
        val rad = Math.toRadians(safeLat)
        return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0
    }

    fun worldXToLon(worldX: Double): Double {
        val safe = if (worldX.isFinite()) worldX.coerceIn(0.0, 1.0) else 0.5
        return safe * 360.0 - 180.0
    }

    fun worldYToLat(worldY: Double): Double {
        val safe = if (worldY.isFinite()) worldY.coerceIn(0.0, 1.0) else 0.5
        val n = PI - 2.0 * PI * safe
        return Math.toDegrees(atan(sinh(n)))
    }

    fun worldToScreen(
        worldX: Double,
        worldY: Double,
        camera: MapCameraState,
        viewportSizePx: Size,
        density: Float
    ): Offset {
        val worldSizePx = TILE_SIZE_DP * density * 2.0.pow(camera.zoom)
        val dx = (worldX - camera.worldX) * worldSizePx
        val dy = (worldY - camera.worldY) * worldSizePx
        return Offset(
            x = (viewportSizePx.width * 0.5f + dx.toFloat()),
            y = (viewportSizePx.height * 0.5f + dy.toFloat())
        )
    }

    fun latLonToScreen(
        lat: Double,
        lon: Double,
        camera: MapCameraState,
        viewportSizePx: Size,
        density: Float
    ): Offset = worldToScreen(
        worldX = lonToWorldX(lon),
        worldY = latToWorldY(lat),
        camera = camera,
        viewportSizePx = viewportSizePx,
        density = density
    )

    /**
     * Computes the exact zoom level so all of Turkey (Edirne to Iğdır, Hatay to Sinop)
     * frames cleanly with balanced breathing margins inside any card width and height.
     */
    fun fitTurkeyZoom(viewportWidthDp: Float, viewportHeightDp: Float): Double {
        val safeW = viewportWidthDp.coerceAtLeast(120f).toDouble()
        val safeH = viewportHeightDp.coerceAtLeast(90f).toDouble()
        val spanX = abs(lonToWorldX(TURKEY_MAX_LON) - lonToWorldX(TURKEY_MIN_LON)).coerceAtLeast(1e-4)
        val spanY = abs(latToWorldY(TURKEY_MIN_LAT) - latToWorldY(TURKEY_MAX_LAT)).coerceAtLeast(1e-4)
        val usableW = safeW * 0.90
        val usableH = safeH * 0.80
        val zoomX = log2(usableW / (TILE_SIZE_DP * spanX))
        val zoomY = log2(usableH / (TILE_SIZE_DP * spanY))
        return minOf(zoomX, zoomY).coerceIn(3.8, 5.8)
    }

    /**
     * Returns an aesthetically balanced zoom level per Turkish province based on its geographic span.
     */
    fun provinceFocusZoom(plateCode: Int): Double = when (plateCode) {
        // Compact / dense provinces
        34, 77, 79, 74, 81, 41, 67, 78 -> 9.2
        // Very expansive provinces
        42, 6, 58, 25, 7, 65, 63, 48, 10, 4 -> 7.9
        else -> 8.5
    }

    fun screenToWorld(
        screenPos: Offset,
        camera: MapCameraState,
        viewportSizePx: Size,
        density: Float
    ): Pair<Double, Double> {
        val worldSizePx = (TILE_SIZE_DP * density * 2.0.pow(camera.zoom)).coerceAtLeast(1.0)
        val wx = (camera.worldX + (screenPos.x - viewportSizePx.width * 0.5f) / worldSizePx).coerceIn(0.0, 1.0)
        val wy = (camera.worldY + (screenPos.y - viewportSizePx.height * 0.5f) / worldSizePx).coerceIn(0.0, 1.0)
        return wx to wy
    }

    /**
     * Computes an exact camera framing a real administrative boundary polygon (İl, İlçe, or Köy)
     * with clean padding so the full border sits comfortably inside the map card.
     */
    fun fitBoundsCamera(
        feature: AdminBoundaryFeature,
        viewportWidthDp: Float,
        viewportHeightDp: Float,
        minZoom: Double = 6.2,
        maxZoom: Double = 14.5
    ): MapCameraState {
        val safeW = viewportWidthDp.coerceAtLeast(120f).toDouble()
        val safeH = viewportHeightDp.coerceAtLeast(90f).toDouble()
        val spanX = abs(feature.maxWx - feature.minWx).toDouble().coerceAtLeast(1e-5)
        val spanY = abs(feature.maxWy - feature.minWy).toDouble().coerceAtLeast(1e-5)
        val usableW = safeW * 0.78
        val usableH = safeH * 0.68
        val zoomX = log2(usableW / (TILE_SIZE_DP * spanX))
        val zoomY = log2(usableH / (TILE_SIZE_DP * spanY))
        val zoom = minOf(zoomX, zoomY).coerceIn(minZoom, maxZoom)
        val centerWx = ((feature.minWx + feature.maxWx) * 0.5f).toDouble()
        val centerWy = ((feature.minWy + feature.maxWy) * 0.5f).toDouble()
        return MapCameraState(worldX = centerWx, worldY = centerWy, zoom = zoom)
    }

    fun resolveTargetZoom(
        target: TurkeyMapCameraTarget,
        viewportWidthDp: Float,
        viewportHeightDp: Float
    ): Double {
        target.zoom?.let { return it.coerceIn(3.5, 16.0) }
        return when (target.level) {
            MapFocusLevel.COUNTRY -> fitTurkeyZoom(viewportWidthDp, viewportHeightDp)
            MapFocusLevel.PROVINCE -> provinceFocusZoom(target.plateCode ?: 6)
            MapFocusLevel.DISTRICT,
            MapFocusLevel.LOCALITY -> 10.8
        }
    }
}

/**
 * Exact mathematical implementation of van Wijk & Nuij (2003) "Smooth and Efficient Zooming and Panning"
 * — the hyperbolic scale-space flyTo camera trajectory powering MapLibre GL, Mapbox, and Apple Maps.
 *
 * Instead of jarring linear panning, the camera gracefully lifts along a gentle parabolic zoom arc,
 * travels at constant perceived ground speed, and smoothly settles onto the target province or district.
 */
class VanWijkNuijFlight(
    private val start: MapCameraState,
    private val target: MapCameraState,
    private val rho: Double = 1.38
) {
    private val dx: Double = target.worldX - start.worldX
    private val dy: Double = target.worldY - start.worldY
    private val u1: Double = hypot(dx, dy)

    // Viewport scale inverse in normalized Web Mercator world units
    private val w0: Double = 1.0 / 2.0.pow(start.zoom)
    private val w1: Double = 1.0 / 2.0.pow(target.zoom)

    private val isPureZoom: Boolean
    private val r0: Double
    private val r1: Double
    val totalPathLengthS: Double

    init {
        if (u1 < 1e-7) {
            isPureZoom = true
            r0 = 0.0
            r1 = 0.0
            totalPathLengthS = abs(ln(w1 / w0)) / rho
        } else {
            isPureZoom = false
            val rho2 = rho * rho
            val rho4 = rho2 * rho2
            val b0 = (w1 * w1 - w0 * w0 + rho4 * u1 * u1) / (2.0 * w0 * rho2 * u1)
            val b1 = (w1 * w1 - w0 * w0 - rho4 * u1 * u1) / (2.0 * w1 * rho2 * u1)
            r0 = ln(sqrt(b0 * b0 + 1.0) - b0)
            r1 = ln(sqrt(b1 * b1 + 1.0) - b1)
            val rawS = (r1 - r0) / rho
            totalPathLengthS = if (rawS.isFinite() && rawS > 1e-6) rawS else abs(ln(w1 / w0)) / rho
        }
    }

    /**
     * Computes a snappy yet silky flight duration proportional to hyperbolic distance S.
     */
    fun recommendedDurationMs(richMotion: Boolean): Int {
        if (totalPathLengthS < 1e-4) return 0
        val base = (310.0 + totalPathLengthS * 115.0).toInt().coerceIn(420, 740)
        return if (richMotion) base else (base * 0.44f).toInt().coerceAtLeast(160)
    }

    /**
     * Evaluates the camera state at normalized progress t in [0.0, 1.0].
     */
    fun evaluate(normalizedT: Double): MapCameraState {
        val t = normalizedT.coerceIn(0.0, 1.0)
        if (t <= 0.0) return start
        if (t >= 1.0 || totalPathLengthS < 1e-6) return target

        val s = t * totalPathLengthS
        val currentW: Double
        val currentU: Double

        if (isPureZoom) {
            val dir = if (w1 < w0) -1.0 else 1.0
            currentW = w0 * exp(dir * rho * s)
            currentU = 0.0
        } else {
            val arg = rho * s + r0
            val coshR0 = cosh(r0)
            currentW = (w0 * coshR0 / cosh(arg)).coerceAtLeast(1e-8)
            currentU = (w0 / (rho * rho)) * (coshR0 * tanh(arg) - sinh(r0))
        }

        val currentX = if (isPureZoom || u1 < 1e-7) {
            start.worldX
        } else {
            (start.worldX + (dx / u1) * currentU).coerceIn(0.0, 1.0)
        }
        val currentY = if (isPureZoom || u1 < 1e-7) {
            start.worldY
        } else {
            (start.worldY + (dy / u1) * currentU).coerceIn(0.0, 1.0)
        }
        val currentZoom = (-log2(currentW)).coerceIn(3.0, 16.5)

        return if (currentX.isFinite() && currentY.isFinite() && currentZoom.isFinite()) {
            MapCameraState(currentX, currentY, currentZoom)
        } else {
            target
        }
    }
}

/**
 * Hit-tests a tap anywhere on the map against all 81 Turkish provinces so users can also tap
 * directly on the Turkey map to fly to a province and open its districts.
 */
fun findNearestProvinceForMapTap(
    tapOffset: Offset,
    viewportSizePx: Size,
    camera: MapCameraState,
    density: Float,
    maxHitRadiusDp: Float = 26f
): TurkishCity? {
    if (viewportSizePx.width <= 1f || viewportSizePx.height <= 1f) return null
    val maxDistPx = maxHitRadiusDp * density
    var bestCity: TurkishCity? = null
    var bestDist = maxDistPx

    for (province in TurkeyCitiesData.provinces81) {
        val pos = WebMercator.latLonToScreen(
            lat = province.latitude,
            lon = province.longitude,
            camera = camera,
            viewportSizePx = viewportSizePx,
            density = density
        )
        val dist = hypot((tapOffset.x - pos.x).toDouble(), (tapOffset.y - pos.y).toDouble()).toFloat()
        if (dist < bestDist) {
            bestDist = dist
            bestCity = province
        }
    }
    return bestCity
}

/**
 * Polygon-aware province hit-test: checks real ADM1 province polygons first (exact point-in-polygon),
 * and gracefully falls back to nearest province centroid when offline before polygons load.
 */
fun findProvinceForMapTap(
    tapOffset: Offset,
    viewportSizePx: Size,
    camera: MapCameraState,
    density: Float,
    provinceBoundaries: List<AdminBoundaryFeature>
): TurkishCity? {
    if (provinceBoundaries.isNotEmpty() && viewportSizePx.width > 1f && viewportSizePx.height > 1f) {
        val (wx, wy) = WebMercator.screenToWorld(tapOffset, camera, viewportSizePx, density)
        val hit = provinceBoundaries.firstOrNull { it.containsWorldPoint(wx.toFloat(), wy.toFloat()) }
        if (hit?.plateCode != null) {
            return TurkeyCitiesData.findByPlateCode(hit.plateCode)
        }
    }
    return findNearestProvinceForMapTap(tapOffset, viewportSizePx, camera, density)
}

/**
 * Polygon-aware district hit-test when viewing a province's internal district boundaries on the map.
 */
fun findDistrictForMapTap(
    tapOffset: Offset,
    viewportSizePx: Size,
    camera: MapCameraState,
    density: Float,
    districtBoundaries: List<AdminBoundaryFeature>
): AdminBoundaryFeature? {
    if (districtBoundaries.isEmpty() || viewportSizePx.width <= 1f || viewportSizePx.height <= 1f) return null
    val (wx, wy) = WebMercator.screenToWorld(tapOffset, camera, viewportSizePx, density)
    return districtBoundaries.firstOrNull { it.containsWorldPoint(wx.toFloat(), wy.toFloat()) }
}
