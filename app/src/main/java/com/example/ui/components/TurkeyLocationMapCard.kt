package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AdminBoundaryFeature
import com.example.data.TurkeyBoundaryRepository
import com.example.data.TurkeyCitiesData
import com.example.data.TurkishSearchMatcher
import com.example.model.LocalityKind
import com.example.model.TurkishCity
import com.example.ui.branding.logo_morph.isSystemReduceMotionEnabled
import com.example.ui.theme.LocalAnimationLevel
import kotlin.math.abs
import kotlin.math.pow

// Instant-start exponential-out easing: reacts on Frame 1 and glides smoothly to rest
private val MapFlightEasing = CubicBezierEasing(0.16f, 1f, 0.30f, 1f)

/**
 * Mutable draw-phase camera holder so camera flights advance at 60 FPS inside [Canvas]
 * with ZERO Compose recompositions per frame and seamless mid-flight retargeting.
 */
private class MapCameraFlightHolder(initialCamera: MapCameraState) {
    var startCamera: MapCameraState = initialCamera
    var targetCamera: MapCameraState = initialCamera
    var activeFlight: VanWijkNuijFlight? = null
    var initialized: Boolean = false

    fun sampleAt(progress: Float): MapCameraState {
        val flight = activeFlight
        return when {
            flight == null || progress >= 0.9999f -> targetCamera
            progress <= 0.0001f -> startCamera
            else -> flight.evaluate(progress.toDouble())
        }
    }
}

/**
 * Unified, high-contrast color coding for settlement hierarchy across both Onboarding
 * and the main CityPickerSheet so users can tell Mahalle, Köy, Belde, Merkez, and İlçe
 * apart at a single glance from the very leading edge of every row.
 */
data class LocationCategoryVisual(
    val accent: Color,
    val softContainer: Color,
    val label: String,
    val shortCode: String
)

fun locationCategoryVisual(
    kind: LocalityKind? = null,
    badgeLabel: String? = null,
    isDark: Boolean = true
): LocationCategoryVisual {
    val resolvedKey = when {
        kind != null -> kind.key
        badgeLabel.equals("Merkez", ignoreCase = true) ||
            badgeLabel.equals("İlçe Merkezi", ignoreCase = true) -> LocalityKind.CENTER.key
        badgeLabel.equals("Mahalle", ignoreCase = true) -> LocalityKind.NEIGHBORHOOD.key
        badgeLabel.equals("Belde", ignoreCase = true) ||
            badgeLabel.equals("Belediye", ignoreCase = true) -> LocalityKind.TOWN.key
        badgeLabel.equals("Köy", ignoreCase = true) -> LocalityKind.VILLAGE.key
        badgeLabel.equals("İlçe", ignoreCase = true) -> "district"
        badgeLabel.equals("İl", ignoreCase = true) -> "province"
        else -> "district"
    }

    return when (resolvedKey) {
        LocalityKind.CENTER.key -> LocationCategoryVisual(
            accent = if (isDark) Color(0xFFF6BE4F) else Color(0xFFB57400),
            softContainer = if (isDark) Color(0xFFF6BE4F).copy(alpha = 0.16f) else Color(0xFFF6BE4F).copy(alpha = 0.18f),
            label = "Merkez",
            shortCode = "MZ"
        )
        LocalityKind.NEIGHBORHOOD.key -> LocationCategoryVisual(
            accent = if (isDark) Color(0xFF5DA5FF) else Color(0xFF1A5FD1),
            softContainer = if (isDark) Color(0xFF3B82F6).copy(alpha = 0.18f) else Color(0xFF2563EB).copy(alpha = 0.13f),
            label = "Mahalle",
            shortCode = "MH"
        )
        LocalityKind.TOWN.key -> LocationCategoryVisual(
            accent = if (isDark) Color(0xFFB48CFF) else Color(0xFF6B3FD1),
            softContainer = if (isDark) Color(0xFF8B5CF6).copy(alpha = 0.18f) else Color(0xFF7C3AED).copy(alpha = 0.13f),
            label = "Belde",
            shortCode = "BL"
        )
        LocalityKind.VILLAGE.key -> LocationCategoryVisual(
            accent = if (isDark) Color(0xFF34D399) else Color(0xFF0E8A5F),
            softContainer = if (isDark) Color(0xFF10B981).copy(alpha = 0.18f) else Color(0xFF059669).copy(alpha = 0.13f),
            label = "Köy",
            shortCode = "KY"
        )
        "province" -> LocationCategoryVisual(
            accent = if (isDark) VakitBrandColors.WarmSand else Color(0xFF0F3D34),
            softContainer = if (isDark) VakitBrandColors.WarmSand.copy(alpha = 0.14f) else Color(0xFF0F3D34).copy(alpha = 0.12f),
            label = "İl",
            shortCode = "İL"
        )
        else -> LocationCategoryVisual(
            accent = if (isDark) Color(0xFF38BDF8) else Color(0xFF0B72A4),
            softContainer = if (isDark) Color(0xFF0EA5E9).copy(alpha = 0.15f) else Color(0xFF0284C7).copy(alpha = 0.12f),
            label = badgeLabel?.takeIf { it.isNotBlank() } ?: "İlçe",
            shortCode = "İLÇ"
        )
    }
}

/**
 * Backwards-compatible wrapper rendering the interactive Turkey map focused on a specific [city].
 */
@Composable
fun TurkeyLocationMapCard(
    city: TurkishCity,
    modifier: Modifier = Modifier
) {
    val target = remember(city.id, city.district, city.locality, city.latitude, city.longitude) {
        val level = when {
            !city.locality.isNullOrBlank() -> MapFocusLevel.LOCALITY
            !city.district.isNullOrBlank() -> MapFocusLevel.DISTRICT
            else -> MapFocusLevel.PROVINCE
        }
        TurkeyMapCameraTarget(
            level = level,
            latitude = if (city.latitude.isFinite()) city.latitude else WebMercator.TURKEY_CENTER_LAT,
            longitude = if (city.longitude.isFinite()) city.longitude else WebMercator.TURKEY_CENTER_LON,
            title = city.displayName,
            subtitle = city.fullRegionCaption.takeIf { it != city.displayName },
            plateCode = city.plateCode,
            districtName = city.district,
            localityName = city.locality,
            showPin = false
        )
    }
    InteractiveTurkeyMap(
        target = target,
        isDarkMap = true,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.92f)
    )
}

/**
 * Ultra-fast, pure-vector read-only Obsidian-Black Turkey Preview Map:
 * - Zero tiles, zero API keys, zero tap clutter — purely follows selections made below.
 * - Clean 3-level visual framing: Türkiye -> Selected İl (with calm district outlines) ->
 *   Selected İlçe (golden highlight; stays framed on the İlçe even when picking Mahalle/Köy).
 * - Smooth van Wijk & Nuij (2003) hyperbolic camera flights with < 1 ms Canvas frames.
 */
@Composable
fun InteractiveTurkeyMap(
    target: TurkeyMapCameraTarget,
    modifier: Modifier = Modifier,
    isDarkMap: Boolean = true,
    @Suppress("UNUSED_PARAMETER") onTapProvince: ((TurkishCity) -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onTapDistrict: ((String) -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onResetToTurkey: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val animLevel = LocalAnimationLevel.current
    val reduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val isLowEnd = com.example.ui.theme.LocalLightweightMode.current
    val allowMotion = !reduceMotion && animLevel.allowsMotion

    // Subscribe to cached real administrative vector boundary flows
    val provinceBoundaries by TurkeyBoundaryRepository.provinces.collectAsState()
    val districtCacheVersion by TurkeyBoundaryRepository.districtCacheVersion.collectAsState()

    // Instant 0 ms synchronous RAM peek — zero frame lag when boundaries are already prefetched!
    val provinceDistrictBoundaries = remember(target.plateCode, districtCacheVersion) {
        target.plateCode?.let { TurkeyBoundaryRepository.peekDistrictBoundaries(it) }.orEmpty()
    }
    val hdProvinceBoundary = remember(target.plateCode, districtCacheVersion) {
        target.plateCode?.let { TurkeyBoundaryRepository.peekHdProvinceBoundary(it) }
    }
    var fallbackSingleDistrict by remember(target.plateCode, target.districtName) {
        mutableStateOf<AdminBoundaryFeature?>(null)
    }

    // 1) Load all 81 Turkish province boundaries once (instant < 3ms from binary disk cache)
    LaunchedEffect(Unit) {
        TurkeyBoundaryRepository.ensureProvincesLoaded(context)
    }

    // 2) Whenever a province is active, ensure its unified HD OSM province + districts are loaded once
    LaunchedEffect(target.plateCode) {
        val plate = target.plateCode ?: return@LaunchedEffect
        val province = TurkeyCitiesData.findByPlateCode(plate)
        TurkeyBoundaryRepository.loadDistrictBoundariesForProvince(context, province)
    }

    val selectedProvinceBoundary = remember(target.plateCode, provinceBoundaries, hdProvinceBoundary) {
        val plate = target.plateCode ?: return@remember null
        hdProvinceBoundary?.takeIf { it.plateCode == plate }
            ?: provinceBoundaries.firstOrNull { it.plateCode == plate }
    }

    val selectedDistrictBoundary = remember(
        target.plateCode,
        target.districtName,
        provinceDistrictBoundaries,
        fallbackSingleDistrict
    ) {
        val dName = target.districtName?.takeIf { it.isNotBlank() } ?: return@remember null
        val plate = target.plateCode ?: return@remember null
        val provinceName = TurkeyCitiesData.findByPlateCode(plate).province
        val dNorm = TurkishSearchMatcher.normalize(dName)
        provinceDistrictBoundaries.firstOrNull {
            TurkeyBoundaryRepository.matchesAdminName(it.normalizedName, dNorm, provinceName)
        } ?: fallbackSingleDistrict?.takeIf {
            it.plateCode == plate && TurkeyBoundaryRepository.matchesAdminName(it.normalizedName, dNorm, provinceName)
        } ?: TurkeyBoundaryRepository.peekDistrictBoundary(plate, dName, provinceName)
    }

    // 3) If a district wasn't in RAM yet on first-ever cold launch, fetch that single district in parallel
    LaunchedEffect(target.plateCode, target.districtName, selectedDistrictBoundary?.id) {
        val plate = target.plateCode
        val dName = target.districtName?.takeIf { it.isNotBlank() }
        if (plate == null || dName == null || selectedDistrictBoundary != null) return@LaunchedEffect
        val province = TurkeyCitiesData.findByPlateCode(plate)
        fallbackSingleDistrict = TurkeyBoundaryRepository.loadSingleDistrictBoundary(context, province, dName)
    }

    val rawSafeLat = if (target.latitude.isFinite()) target.latitude.coerceIn(35.6, 42.3) else WebMercator.TURKEY_CENTER_LAT
    val rawSafeLon = if (target.longitude.isFinite()) target.longitude.coerceIn(25.5, 45.0) else WebMercator.TURKEY_CENTER_LON

    // Smooth draw-phase-only illumination for selected province & district borders (0 recompositions/frame)
    val selectionKey = "${target.level.name}_${target.plateCode}_${selectedDistrictBoundary?.id ?: target.districtName.orEmpty()}"
    val selectionReveal = remember { Animatable(1f) }
    LaunchedEffect(selectionKey, allowMotion) {
        if (!allowMotion || target.level == MapFocusLevel.COUNTRY) {
            selectionReveal.snapTo(1f)
        } else {
            selectionReveal.snapTo(0.22f)
            selectionReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (isLowEnd) 160 else 250,
                    easing = MapFlightEasing
                )
            )
        }
    }

    val borderColor = if (isDarkMap) {
        Color(0xFF2B4A42).copy(alpha = 0.78f)
    } else {
        Color(0xFF0F3D34).copy(alpha = 0.24f)
    }
    val containerBg = if (isDarkMap) Color(0xFF060E14) else Color(0xFFCCE0E6)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = containerBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .testTag("turkey_location_map")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val viewportWdp = maxWidth.value.coerceAtLeast(120f)
            val viewportHdp = maxHeight.value.coerceAtLeast(90f)

            // Frame Türkiye -> İl -> İlçe cleanly and instantaneously (zero delay on district tap)
            val desiredCamera = remember(
                target.level,
                rawSafeLat,
                rawSafeLon,
                target.zoom,
                target.plateCode,
                target.districtName,
                viewportWdp,
                viewportHdp,
                selectedProvinceBoundary?.id,
                selectedDistrictBoundary?.id
            ) {
                when (target.level) {
                    MapFocusLevel.DISTRICT,
                    MapFocusLevel.LOCALITY -> {
                        selectedDistrictBoundary?.let {
                            WebMercator.fitBoundsCamera(it, viewportWdp, viewportHdp, minZoom = 8.4, maxZoom = 12.2)
                        } ?: run {
                            val prov = target.plateCode?.let { TurkeyCitiesData.findByPlateCode(it) }
                            val isMerkez = target.districtName.equals("Merkez", ignoreCase = true)
                            val hasDistinctDistrictCoords = prov != null && (
                                isMerkez ||
                                    abs(rawSafeLat - prov.latitude) > 1e-4 ||
                                    abs(rawSafeLon - prov.longitude) > 1e-4
                                )
                            if (hasDistinctDistrictCoords) {
                                MapCameraState.fromLatLon(lat = rawSafeLat, lon = rawSafeLon, zoom = 10.8)
                            } else {
                                selectedProvinceBoundary?.let {
                                    val base = WebMercator.fitBoundsCamera(it, viewportWdp, viewportHdp, minZoom = 6.4, maxZoom = 10.6)
                                    base.copy(zoom = (base.zoom + 0.85).coerceAtMost(10.8))
                                }
                            }
                        }
                    }
                    MapFocusLevel.PROVINCE -> selectedProvinceBoundary?.let {
                        WebMercator.fitBoundsCamera(it, viewportWdp, viewportHdp, minZoom = 6.2, maxZoom = 10.6)
                    }
                    MapFocusLevel.COUNTRY -> null
                } ?: MapCameraState.fromLatLon(
                    lat = rawSafeLat,
                    lon = rawSafeLon,
                    zoom = WebMercator.resolveTargetZoom(target, viewportWdp, viewportHdp)
                )
            }

            // Draw-phase-only camera animation: 0 recompositions during entire 60 FPS flight!
            val cameraHolder = remember { MapCameraFlightHolder(desiredCamera) }
            val flightProgress = remember { Animatable(1f) }

            LaunchedEffect(desiredCamera, allowMotion, animLevel) {
                if (!cameraHolder.initialized || !allowMotion) {
                    cameraHolder.startCamera = desiredCamera
                    cameraHolder.targetCamera = desiredCamera
                    cameraHolder.activeFlight = null
                    cameraHolder.initialized = true
                    flightProgress.snapTo(1f)
                    return@LaunchedEffect
                }
                val liveCam = cameraHolder.sampleAt(flightProgress.value)
                val sameEnough = abs(liveCam.worldX - desiredCamera.worldX) < 1.5e-4 &&
                    abs(liveCam.worldY - desiredCamera.worldY) < 1.5e-4 &&
                    abs(liveCam.zoom - desiredCamera.zoom) < 0.08
                if (sameEnough) {
                    cameraHolder.startCamera = desiredCamera
                    cameraHolder.targetCamera = desiredCamera
                    cameraHolder.activeFlight = null
                    flightProgress.snapTo(1f)
                    return@LaunchedEffect
                }

                val flight = VanWijkNuijFlight(
                    start = liveCam,
                    target = desiredCamera,
                    rho = 1.26
                )
                val durationMs = flight.recommendedDurationMs(richMotion = animLevel.allowsRichMotion && !isLowEnd)
                cameraHolder.startCamera = liveCam
                cameraHolder.targetCamera = desiredCamera
                if (durationMs <= 0) {
                    cameraHolder.activeFlight = null
                    flightProgress.snapTo(1f)
                    return@LaunchedEffect
                }

                cameraHolder.activeFlight = flight
                flightProgress.snapTo(0f)
                flightProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = durationMs, easing = MapFlightEasing)
                )
                cameraHolder.startCamera = desiredCamera
                cameraHolder.activeFlight = null
            }

            val scratchPath = remember { Path() }
            val anatoliaPath = remember { Path() }
            val thracePath = remember { Path() }
            val lakeVanPath = remember { Path() }
            val lakeTuzPath = remember { Path() }

            // Reusable native paints for zero-GC Country-view landmark labels
            val landmarkHaloPaint = remember(density, isDarkMap) {
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 9.8f * density
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                    style = Paint.Style.STROKE
                    strokeWidth = 2.6f * density
                    strokeJoin = Paint.Join.ROUND
                    color = if (isDarkMap) Color(0xFF071118).toArgb() else Color(0xFFFAF8F1).toArgb()
                }
            }
            val landmarkFillPaint = remember(density, isDarkMap) {
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 9.8f * density
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                    style = Paint.Style.FILL
                    color = if (isDarkMap) Color(0xFFE5F2ED).toArgb() else Color(0xFF153830).toArgb()
                }
            }

            // Pure-Vector Obsidian-Black Backdrop + Unified Real Administrative Boundaries (zero center pin)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@Canvas

                // Read animation state ONLY inside draw phase -> zero recompositions per frame!
                val progress = flightProgress.value
                val cam = cameraHolder.sampleAt(progress)
                val isFlyingNow = progress < 0.995f && cameraHolder.activeFlight != null
                val highlightAlpha = selectionReveal.value.coerceIn(0f, 1f)
                val vertexMinPx = if (isLowEnd || isFlyingNow) 2.2f else 1.15f

                val worldSizePx = WebMercator.TILE_SIZE_DP * density * 2.0.pow(cam.zoom)
                val halfW = w * 0.5f
                val halfH = h * 0.5f
                val halfWWorld = (w * 0.5) / worldSizePx
                val halfHWorld = (h * 0.5) / worldSizePx
                val viewMinWx = (cam.worldX - halfWWorld).toFloat()
                val viewMaxWx = (cam.worldX + halfWWorld).toFloat()
                val viewMinWy = (cam.worldY - halfHWorld).toFloat()
                val viewMaxWy = (cam.worldY + halfHWorld).toFloat()

                val isCountryView = target.level == MapFocusLevel.COUNTRY
                val seaTop = if (isDarkMap) Color(0xFF08141C) else Color(0xFFD2E4EA)
                val seaBottom = if (isDarkMap) Color(0xFF050C12) else Color(0xFFC1D8E1)
                val lakeFillColor = if (isDarkMap) Color(0xFF071118) else Color(0xFFC6DCE3)
                val lakeRimColor = if (isDarkMap) Color(0xFF79BAA7).copy(alpha = 0.44f) else Color(0xFF2E6659).copy(alpha = 0.36f)

                // 1) Distinct Marine Sea Backdrop
                drawRect(
                    brush = Brush.verticalGradient(colors = listOf(seaTop, seaBottom))
                )
                if (!isLowEnd) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = if (isDarkMap) {
                                listOf(
                                    Color(0xFF12363E).copy(alpha = if (isCountryView) 0.34f else 0.22f),
                                    Color.Transparent
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = if (isCountryView) 0.28f else 0.20f),
                                    Color.Transparent
                                )
                            },
                            center = Offset(halfW, halfH),
                            radius = (maxOf(w, h) * 0.65f).coerceAtLeast(1f)
                        ),
                        radius = (maxOf(w, h) * 0.65f).coerceAtLeast(1f),
                        center = Offset(halfW, halfH)
                    )
                }

                fun buildMercatorPath(points: List<Pair<Double, Double>>, out: Path) {
                    out.reset()
                    points.forEachIndexed { idx, (lon, lat) ->
                        val p = WebMercator.latLonToScreen(lat, lon, cam, size, density)
                        if (idx == 0) out.moveTo(p.x, p.y) else out.lineTo(p.x, p.y)
                    }
                    out.close()
                }

                // 2) Instant high-contrast Turkey silhouette before ADM1 binary cache loads
                if (provinceBoundaries.isEmpty() && isCountryView) {
                    buildMercatorPath(TurkeyMapGeometry.anatolia, anatoliaPath)
                    buildMercatorPath(TurkeyMapGeometry.thrace, thracePath)

                    val landFill = if (isDarkMap) Color(0xFF1F3832) else Color(0xFFFAF8F1)
                    val landStroke = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val strokeColor = if (isDarkMap) Color(0xFF8CD3BE).copy(alpha = 0.85f) else Color(0xFF215A4D).copy(alpha = 0.68f)

                    if (!isLowEnd) {
                        val glowStroke = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val glowColor = if (isDarkMap) Color(0xFF34D399).copy(alpha = 0.14f) else Color(0xFF0F3D34).copy(alpha = 0.08f)
                        drawPath(path = anatoliaPath, color = glowColor, style = glowStroke)
                        drawPath(path = thracePath, color = glowColor, style = glowStroke)
                    }
                    drawPath(path = anatoliaPath, color = landFill)
                    drawPath(path = thracePath, color = landFill)
                    drawPath(path = anatoliaPath, color = strokeColor, style = landStroke)
                    drawPath(path = thracePath, color = strokeColor, style = landStroke)
                }

                // 3) COUNTRY VIEW: All 81 High-Precision Provinces + Coastline Accent + Major Lakes
                if (isCountryView && provinceBoundaries.isNotEmpty()) {
                    if (!isLowEnd && !isFlyingNow) {
                        val haloColor = if (isDarkMap) Color(0xFF2DD4A8).copy(alpha = 0.15f) else Color(0xFF0F3D34).copy(alpha = 0.09f)
                        val haloStroke = Stroke(width = 5.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val coastColor = if (isDarkMap) Color(0xFF9BE4CE).copy(alpha = 0.70f) else Color(0xFF195246).copy(alpha = 0.60f)
                        val coastStroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        for (i in provinceBoundaries.indices) {
                            val prov = provinceBoundaries[i]
                            if (!prov.intersectsWorldBounds(viewMinWx, viewMaxWx, viewMinWy, viewMaxWy)) continue
                            drawAdminFeature(
                                feature = prov,
                                camX = cam.worldX,
                                camY = cam.worldY,
                                worldSizePx = worldSizePx,
                                halfW = halfW,
                                halfH = halfH,
                                scratchPath = scratchPath,
                                fillColor = null,
                                strokeColor = haloColor,
                                strokeStyle = haloStroke,
                                minSegmentPx = 2.2f
                            )
                            drawAdminFeature(
                                feature = prov,
                                camX = cam.worldX,
                                camY = cam.worldY,
                                worldSizePx = worldSizePx,
                                halfW = halfW,
                                halfH = halfH,
                                scratchPath = scratchPath,
                                fillColor = null,
                                strokeColor = coastColor,
                                strokeStyle = coastStroke,
                                minSegmentPx = 1.6f
                            )
                        }
                    }

                    val provFillIdle = if (isDarkMap) Color(0xFF1F3832) else Color(0xFFFAF8F1)
                    val provStrokeIdle = if (isDarkMap) Color(0xFF88CEB9).copy(alpha = 0.56f) else Color(0xFF235C4F).copy(alpha = 0.48f)
                    val idleProvStroke = Stroke(width = 0.92.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

                    for (i in provinceBoundaries.indices) {
                        val prov = provinceBoundaries[i]
                        if (!prov.intersectsWorldBounds(viewMinWx, viewMaxWx, viewMinWy, viewMaxWy)) continue
                        drawAdminFeature(
                            feature = prov,
                            camX = cam.worldX,
                            camY = cam.worldY,
                            worldSizePx = worldSizePx,
                            halfW = halfW,
                            halfH = halfH,
                            scratchPath = scratchPath,
                            fillColor = provFillIdle,
                            strokeColor = provStrokeIdle,
                            strokeStyle = idleProvStroke,
                            minSegmentPx = vertexMinPx
                        )
                    }

                    buildMercatorPath(TurkeyMapGeometry.lakeVan, lakeVanPath)
                    buildMercatorPath(TurkeyMapGeometry.lakeTuz, lakeTuzPath)
                    val lakeStroke = Stroke(width = 0.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    drawPath(path = lakeVanPath, color = lakeFillColor)
                    drawPath(path = lakeVanPath, color = lakeRimColor, style = lakeStroke)
                    drawPath(path = lakeTuzPath, color = lakeFillColor)
                    drawPath(path = lakeTuzPath, color = lakeRimColor, style = lakeStroke)
                }

                // 3b) PROVINCE / DISTRICT / LOCALITY VIEW: Neighboring Real Provinces in Quiet Obsidian
                if (!isCountryView && provinceBoundaries.isNotEmpty()) {
                    val neighborLandFill = if (isDarkMap) Color(0xFF0E1B18) else Color(0xFFE7EDE9)
                    val neighborStroke = Stroke(width = 0.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val neighborStrokeColor = if (isDarkMap) {
                        Color(0xFF355950).copy(alpha = 0.30f)
                    } else {
                        Color(0xFF235C4F).copy(alpha = 0.18f)
                    }
                    for (i in provinceBoundaries.indices) {
                        val prov = provinceBoundaries[i]
                        if (prov.plateCode == target.plateCode) continue
                        if (!prov.intersectsWorldBounds(viewMinWx, viewMaxWx, viewMinWy, viewMaxWy)) continue
                        drawAdminFeature(
                            feature = prov,
                            camX = cam.worldX,
                            camY = cam.worldY,
                            worldSizePx = worldSizePx,
                            halfW = halfW,
                            halfH = halfH,
                            scratchPath = scratchPath,
                            fillColor = neighborLandFill,
                            strokeColor = neighborStrokeColor,
                            strokeStyle = neighborStroke,
                            minSegmentPx = if (isLowEnd || isFlyingNow) 2.6f else 1.8f
                        )
                    }
                }

                // 4) SELECTED PROVINCE HIGHLIGHT (smoothly illuminated emerald border & calm land fill)
                val hasHdMatchedProvince = hdProvinceBoundary != null && hdProvinceBoundary.plateCode == target.plateCode
                val canDrawProvinceBoundary = !isCountryView && (
                    hasHdMatchedProvince || (provinceDistrictBoundaries.isEmpty() && selectedProvinceBoundary != null)
                    )
                if (canDrawProvinceBoundary && selectedProvinceBoundary != null) {
                    val isProvFocus = target.level == MapFocusLevel.PROVINCE
                    val provReveal = if (isProvFocus) (0.55f + 0.45f * highlightAlpha) else 1f
                    val provFill = if (isDarkMap) {
                        if (isProvFocus) Color(0xFF1A463A).copy(alpha = 0.78f + 0.22f * highlightAlpha) else Color(0xFF15362D)
                    } else {
                        if (isProvFocus) Color(0xFFD0ECE2).copy(alpha = 0.78f + 0.22f * highlightAlpha) else Color(0xFFDCEEE7)
                    }
                    val provOutline = Stroke(
                        width = if (isProvFocus) 2.15.dp.toPx() else 1.35.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    val provStrokeColor = if (isProvFocus) {
                        (if (isDarkMap) Color(0xFF52F2C2) else Color(0xFF0A6B4F)).copy(alpha = provReveal)
                    } else {
                        if (isDarkMap) Color(0xFF52F2C2).copy(alpha = 0.62f) else Color(0xFF0A6B4F).copy(alpha = 0.52f)
                    }
                    val drawProvGlow = isProvFocus && !isLowEnd
                    if (drawProvGlow) {
                        drawAdminFeature(
                            feature = selectedProvinceBoundary,
                            camX = cam.worldX,
                            camY = cam.worldY,
                            worldSizePx = worldSizePx,
                            halfW = halfW,
                            halfH = halfH,
                            scratchPath = scratchPath,
                            fillColor = provFill,
                            strokeColor = VakitBrandColors.EmeraldStart.copy(alpha = 0.24f * highlightAlpha),
                            strokeStyle = Stroke(width = 4.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            minSegmentPx = vertexMinPx
                        )
                    }
                    drawAdminFeature(
                        feature = selectedProvinceBoundary,
                        camX = cam.worldX,
                        camY = cam.worldY,
                        worldSizePx = worldSizePx,
                        halfW = halfW,
                        halfH = halfH,
                        scratchPath = scratchPath,
                        fillColor = if (drawProvGlow) null else provFill,
                        strokeColor = provStrokeColor,
                        strokeStyle = provOutline,
                        minSegmentPx = vertexMinPx
                    )
                }

                // 5) INTERNAL DISTRICT BORDERS (exact OSM admin_level=6, sub-pixel aligned with HD province)
                if (!isCountryView && provinceDistrictBoundaries.isNotEmpty() && cam.zoom >= 6.0) {
                    val zoomReveal = ((cam.zoom - 6.0) / 0.85).toFloat().coerceIn(0f, 1f)
                    val isProvFocus = target.level == MapFocusLevel.PROVINCE
                    val siblingStroke = Stroke(
                        width = if (isProvFocus) 0.95.dp.toPx() else 0.85.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    val siblingColor = if (isDarkMap) {
                        Color(0xFF7AF2D8).copy(alpha = (if (isProvFocus) 0.60f else 0.45f) * zoomReveal)
                    } else {
                        Color(0xFF0F766E).copy(alpha = (if (isProvFocus) 0.56f else 0.42f) * zoomReveal)
                    }
                    val fallbackProvFill = if (!canDrawProvinceBoundary) {
                        if (isDarkMap) Color(0xFF16382F) else Color(0xFFD9EFE6)
                    } else {
                        null
                    }

                    for (i in provinceDistrictBoundaries.indices) {
                        val dist = provinceDistrictBoundaries[i]
                        if (selectedDistrictBoundary != null && dist.id == selectedDistrictBoundary.id) continue
                        if (!dist.intersectsWorldBounds(viewMinWx, viewMaxWx, viewMinWy, viewMaxWy)) continue
                        drawAdminFeature(
                            feature = dist,
                            camX = cam.worldX,
                            camY = cam.worldY,
                            worldSizePx = worldSizePx,
                            halfW = halfW,
                            halfH = halfH,
                            scratchPath = scratchPath,
                            fillColor = fallbackProvFill,
                            strokeColor = siblingColor,
                            strokeStyle = siblingStroke,
                            minSegmentPx = vertexMinPx
                        )
                    }
                }

                // 6) SELECTED DISTRICT HIGHLIGHT (luminous warm gold fill + crisp real OSM perimeter, zero center pin)
                if ((target.level == MapFocusLevel.DISTRICT || target.level == MapFocusLevel.LOCALITY) &&
                    selectedDistrictBoundary != null
                ) {
                    val distColor = if (isDarkMap) Color(0xFFF8C553) else Color(0xFFB57400)
                    val distFillAlpha = (if (isDarkMap) 0.28f else 0.22f) * (0.25f + 0.75f * highlightAlpha)
                    val distStrokeAlpha = 0.55f + 0.45f * highlightAlpha
                    val drawDistGlow = !isLowEnd
                    if (drawDistGlow) {
                        drawAdminFeature(
                            feature = selectedDistrictBoundary,
                            camX = cam.worldX,
                            camY = cam.worldY,
                            worldSizePx = worldSizePx,
                            halfW = halfW,
                            halfH = halfH,
                            scratchPath = scratchPath,
                            fillColor = distColor.copy(alpha = distFillAlpha),
                            strokeColor = distColor.copy(alpha = 0.28f * highlightAlpha),
                            strokeStyle = Stroke(width = 5.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            minSegmentPx = vertexMinPx
                        )
                    }
                    drawAdminFeature(
                        feature = selectedDistrictBoundary,
                        camX = cam.worldX,
                        camY = cam.worldY,
                        worldSizePx = worldSizePx,
                        halfW = halfW,
                        halfH = halfH,
                        scratchPath = scratchPath,
                        fillColor = if (drawDistGlow) null else distColor.copy(alpha = distFillAlpha),
                        strokeColor = distColor.copy(alpha = distStrokeAlpha),
                        strokeStyle = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        minSegmentPx = vertexMinPx
                    )
                }

                // 6b) INSTANT-RECOGNITION COUNTRY LANDMARKS (Country overview ONLY — never shown on zoom!)
                if (target.level == MapFocusLevel.COUNTRY && cam.zoom < 6.1) {
                    val landmarkFade = ((6.1 - cam.zoom) / 0.8).toFloat().coerceIn(0f, 1f)
                    val dotOuter = if (isDarkMap) Color(0xFF071118) else Color(0xFFFAF8F1)
                    val capitalGold = if (isDarkMap) Color(0xFFF8C553) else Color(0xFFC27D06)
                    val cityMint = if (isDarkMap) Color(0xFF7AF2CE) else Color(0xFF0E6F54)
                    val labelGapPx = 6.dp.toPx()

                    landmarkHaloPaint.alpha = (230 * landmarkFade).toInt()
                    landmarkFillPaint.alpha = (240 * landmarkFade).toInt()

                    TurkeyMapGeometry.countryLandmarks.forEach { anchor ->
                        val pt = WebMercator.latLonToScreen(anchor.lat, anchor.lon, cam, size, density)
                        if (pt.x < 16f || pt.x > w - 16f || pt.y < 14f || pt.y > h - 10f) return@forEach
                        val dotColor = if (anchor.isCapital) capitalGold else cityMint
                        val r = if (anchor.isCapital) 3.0.dp.toPx() else 2.2.dp.toPx()

                        drawCircle(color = dotOuter.copy(alpha = landmarkFade), radius = r + 1.3.dp.toPx(), center = pt)
                        drawCircle(color = dotColor.copy(alpha = landmarkFade), radius = r, center = pt)

                        val textY = if (anchor.labelBelow) pt.y + labelGapPx + 7.5.dp.toPx() else pt.y - labelGapPx
                        val textX = (pt.x + anchor.offsetXDp.dp.toPx()).coerceIn(26.dp.toPx(), w - 26.dp.toPx())
                        drawContext.canvas.nativeCanvas.drawText(anchor.name, textX, textY, landmarkHaloPaint)
                        drawContext.canvas.nativeCanvas.drawText(anchor.name, textX, textY, landmarkFillPaint)
                    }
                }
            }

            // Minimal Single Top-Left Location Pill (clean label matching active border accent)
            val pillBg = if (isDarkMap) Color(0xFF0A1A16).copy(alpha = 0.84f) else Color.White.copy(alpha = 0.90f)
            val pillBorder = if (isDarkMap) VakitBrandColors.WarmSand.copy(alpha = 0.22f) else Color(0xFF0F3D34).copy(alpha = 0.18f)
            val pillText = if (isDarkMap) VakitBrandColors.TextPrimary else Color(0xFF10201C)

            Surface(
                shape = CircleShape,
                color = pillBg,
                border = BorderStroke(0.8.dp, pillBorder),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("turkey_map_focus_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(
                                color = when (target.level) {
                                    MapFocusLevel.COUNTRY,
                                    MapFocusLevel.PROVINCE -> VakitBrandColors.EmeraldEnd
                                    MapFocusLevel.DISTRICT,
                                    MapFocusLevel.LOCALITY -> Color(0xFFF8C553)
                                },
                                shape = CircleShape
                            )
                    )

                    AnimatedContent(
                        targetState = target.title,
                        transitionSpec = {
                            fadeIn(tween(150)) togetherWith fadeOut(tween(100))
                        },
                        label = "map_focus_label"
                    ) { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.1.sp
                            ),
                            color = pillText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Zero-allocation, zero-trig Mercator polygon renderer reusing a single [Path] buffer
 * with sub-pixel vertex decimation so budget phones stay locked at 60 FPS.
 */
private fun DrawScope.drawAdminFeature(
    feature: AdminBoundaryFeature,
    camX: Double,
    camY: Double,
    worldSizePx: Double,
    halfW: Float,
    halfH: Float,
    scratchPath: Path,
    fillColor: Color?,
    strokeColor: Color,
    strokeStyle: Stroke,
    minSegmentPx: Float = 1.25f
) {
    val scale = worldSizePx.toFloat()
    val offsetX = halfW - (camX * worldSizePx).toFloat()
    val offsetY = halfH - (camY * worldSizePx).toFloat()
    val minDistSq = minSegmentPx * minSegmentPx

    for (rIdx in feature.rings.indices) {
        val ring = feature.rings[rIdx]
        val arr = ring.worldXY
        val n = ring.pointCount
        if (n < 3) continue

        scratchPath.reset()
        var lastX = arr[0] * scale + offsetX
        var lastY = arr[1] * scale + offsetY
        scratchPath.moveTo(lastX, lastY)
        var addedPoints = 1
        var idx = 2
        val endIdx = arr.size - 2
        while (idx < arr.size) {
            val x = arr[idx] * scale + offsetX
            val y = arr[idx + 1] * scale + offsetY
            val dx = x - lastX
            val dy = y - lastY
            if (idx >= endIdx || dx * dx + dy * dy >= minDistSq) {
                scratchPath.lineTo(x, y)
                lastX = x
                lastY = y
                addedPoints++
            }
            idx += 2
        }
        if (addedPoints < 3) continue
        scratchPath.close()

        if (fillColor != null) {
            drawPath(path = scratchPath, color = fillColor)
        }
        drawPath(path = scratchPath, color = strokeColor, style = strokeStyle)
    }
}


/**
 * Simplified geographic (longitude, latitude) border polygons of Turkey (Anatolia + Thrace + major lakes)
 * used as an instant offline fallback before the 81-province ADM1 binary cache is populated.
 */
internal object TurkeyMapGeometry {
    val anatolia: List<Pair<Double, Double>> = listOf(
        29.08 to 41.22,
        29.61 to 41.18,
        30.26 to 41.20,
        30.72 to 41.10,
        31.14 to 41.09,
        31.79 to 41.46,
        32.39 to 41.75,
        33.00 to 41.90,
        33.76 to 41.98,
        35.15 to 42.04,
        35.95 to 41.72,
        36.33 to 41.29,
        37.28 to 41.13,
        37.88 to 40.98,
        38.39 to 40.92,
        39.72 to 41.01,
        40.52 to 41.03,
        41.42 to 41.39,
        41.78 to 41.52,
        42.75 to 41.55,
        43.42 to 41.12,
        43.68 to 40.55,
        44.78 to 39.72,
        44.45 to 39.32,
        44.28 to 38.45,
        44.66 to 37.46,
        44.22 to 37.14,
        43.45 to 37.25,
        42.44 to 37.14,
        42.18 to 37.33,
        41.22 to 37.06,
        40.05 to 36.85,
        38.95 to 36.71,
        38.00 to 36.83,
        37.10 to 36.68,
        36.65 to 36.25,
        36.04 to 35.82,
        35.94 to 36.08,
        36.15 to 36.58,
        35.76 to 36.78,
        35.34 to 36.55,
        34.64 to 36.80,
        33.95 to 36.28,
        32.83 to 36.02,
        32.00 to 36.54,
        30.71 to 36.89,
        30.56 to 36.46,
        29.64 to 36.19,
        29.11 to 36.62,
        28.26 to 36.75,
        27.40 to 36.69,
        27.72 to 36.98,
        27.25 to 37.04,
        27.26 to 37.36,
        27.26 to 37.86,
        26.32 to 38.30,
        27.08 to 38.46,
        26.75 to 38.68,
        26.95 to 39.00,
        26.68 to 39.32,
        26.06 to 39.48,
        26.40 to 40.15,
        26.70 to 40.35,
        27.97 to 40.36,
        28.88 to 40.38,
        29.27 to 40.66,
        29.92 to 40.76,
        29.38 to 40.78,
        29.02 to 40.99
    )

    val thrace: List<Pair<Double, Double>> = listOf(
        26.08 to 40.72,
        26.35 to 40.98,
        26.55 to 41.68,
        26.38 to 41.73,
        26.75 to 41.95,
        27.45 to 42.00,
        28.00 to 41.96,
        28.10 to 41.63,
        29.05 to 41.23,
        28.97 to 41.00,
        28.25 to 41.07,
        27.52 to 40.98,
        27.11 to 40.61,
        26.67 to 40.41,
        26.18 to 40.05,
        26.75 to 40.60
    )

    val lakeVan: List<Pair<Double, Double>> = listOf(
        42.34 to 38.52,
        42.68 to 38.80,
        43.25 to 38.94,
        43.38 to 38.70,
        43.26 to 38.42,
        42.75 to 38.34,
        42.36 to 38.42
    )

    val lakeTuz: List<Pair<Double, Double>> = listOf(
        33.24 to 38.95,
        33.42 to 39.06,
        33.58 to 38.82,
        33.52 to 38.56,
        33.32 to 38.62,
        33.20 to 38.78
    )

    internal data class CountryLandmark(
        val name: String,
        val lat: Double,
        val lon: Double,
        val isCapital: Boolean = false,
        val labelBelow: Boolean = false,
        val offsetXDp: Float = 0f
    )

    /**
     * 6 geographically balanced anchor cities shown ONLY in Country overview so users
     * immediately orient themselves on the Turkey silhouette without clutter.
     */
    val countryLandmarks: List<CountryLandmark> = listOf(
        CountryLandmark("İstanbul", 41.0082, 28.9784, labelBelow = false, offsetXDp = 6f),
        CountryLandmark("İzmir", 38.4237, 27.1428, labelBelow = true, offsetXDp = 2f),
        CountryLandmark("Ankara", 39.9334, 32.8597, isCapital = true, labelBelow = false, offsetXDp = 0f),
        CountryLandmark("Antalya", 36.8969, 30.7133, labelBelow = true, offsetXDp = 4f),
        CountryLandmark("Trabzon", 41.0027, 39.7168, labelBelow = false, offsetXDp = 0f),
        CountryLandmark("Diyarbakır", 37.9144, 40.2306, labelBelow = true, offsetXDp = 0f)
    )
}
