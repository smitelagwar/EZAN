package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AdminBoundaryFeature
import com.example.data.TurkeyBoundaryRepository
import com.example.data.TurkeyCitiesData
import com.example.data.TurkishSearchMatcher
import com.example.model.LocalityKind
import com.example.model.TurkishCity
import com.example.ui.branding.logo_morph.isSystemReduceMotionEnabled
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.TabularTimeStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

private val MapFlightEasing = CubicBezierEasing(0.32f, 0f, 0.18f, 1f)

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
            showPin = true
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
    val isLowEnd = remember(context) { LiveMapTileCache.isLowEndDevice(context) }
    val animateBeacon = !reduceMotion && !isLowEnd && animLevel.allowsRichMotion
    val allowMotion = !reduceMotion && animLevel.allowsMotion

    // Subscribe to cached vector boundary flows + live keyless OSM tile updates
    val provinceBoundaries by TurkeyBoundaryRepository.provinces.collectAsState()
    val districtCacheVersion by TurkeyBoundaryRepository.districtCacheVersion.collectAsState()
    val tileTick by LiveMapTileCache.tileUpdateTick.collectAsState()

    var provinceDistrictBoundaries by remember { mutableStateOf<List<AdminBoundaryFeature>>(emptyList()) }
    var hdProvinceBoundary by remember { mutableStateOf<AdminBoundaryFeature?>(null) }
    var fallbackSingleDistrict by remember { mutableStateOf<AdminBoundaryFeature?>(null) }

    // 1) Load all 81 Turkish province boundaries once (instant < 3ms from binary disk cache)
    LaunchedEffect(Unit) {
        TurkeyBoundaryRepository.ensureProvincesLoaded(context)
    }

    // 2) Whenever a province is active, load its unified HD OSM province (admin_level=4) + districts (admin_level=6)
    LaunchedEffect(target.plateCode, districtCacheVersion) {
        val plate = target.plateCode
        if (plate == null) {
            provinceDistrictBoundaries = emptyList()
            hdProvinceBoundary = null
            fallbackSingleDistrict = null
            return@LaunchedEffect
        }
        val province = TurkeyCitiesData.findByPlateCode(plate)
        provinceDistrictBoundaries = TurkeyBoundaryRepository.peekDistrictBoundaries(plate)
        hdProvinceBoundary = TurkeyBoundaryRepository.peekHdProvinceBoundary(plate)
        fallbackSingleDistrict = null
        val loaded = TurkeyBoundaryRepository.loadDistrictBoundariesForProvince(context, province)
        if (loaded.isNotEmpty()) {
            provinceDistrictBoundaries = loaded
        }
        TurkeyBoundaryRepository.peekHdProvinceBoundary(plate)?.let { hd ->
            hdProvinceBoundary = hd
        }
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
        }
    }

    // 3) If a district wasn't in ADM2, fetch only that district polygon (never fetch neighborhoods!)
    LaunchedEffect(target.plateCode, target.districtName, selectedDistrictBoundary?.id) {
        val plate = target.plateCode
        val dName = target.districtName?.takeIf { it.isNotBlank() }
        if (plate == null || dName == null) {
            fallbackSingleDistrict = null
            return@LaunchedEffect
        }
        if (selectedDistrictBoundary == null) {
            val province = TurkeyCitiesData.findByPlateCode(plate)
            fallbackSingleDistrict = TurkeyBoundaryRepository.loadSingleDistrictBoundary(context, province, dName)
        }
    }

    val rawSafeLat = if (target.latitude.isFinite()) target.latitude.coerceIn(35.6, 42.3) else WebMercator.TURKEY_CENTER_LAT
    val rawSafeLon = if (target.longitude.isFinite()) target.longitude.coerceIn(25.5, 45.0) else WebMercator.TURKEY_CENTER_LON

    // Keep the preview pin calmly anchored inside the active district when browsing neighborhoods/villages
    val (pinLat, pinLon) = remember(
        target.level,
        rawSafeLat,
        rawSafeLon,
        selectedDistrictBoundary?.id
    ) {
        val dist = selectedDistrictBoundary
        if ((target.level == MapFocusLevel.DISTRICT || target.level == MapFocusLevel.LOCALITY) && dist != null) {
            val wx = WebMercator.lonToWorldX(rawSafeLon).toFloat()
            val wy = WebMercator.latToWorldY(rawSafeLat).toFloat()
            if (wx in dist.minWx..dist.maxWx && wy in dist.minWy..dist.maxWy) {
                rawSafeLat to rawSafeLon
            } else {
                WebMercator.worldYToLat(dist.centerWy.toDouble()) to WebMercator.worldXToLon(dist.centerWx.toDouble())
            }
        } else {
            rawSafeLat to rawSafeLon
        }
    }

    val pinReveal = remember { Animatable(if (target.showPin) 1f else 0f) }
    LaunchedEffect(target.showPin, target.level, pinLat, pinLon, allowMotion) {
        if (!target.showPin) {
            pinReveal.snapTo(0f)
        } else if (!allowMotion) {
            pinReveal.snapTo(1f)
        } else {
            pinReveal.snapTo(0.28f)
            pinReveal.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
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

            // Frame Türkiye -> İl -> İlçe cleanly. Never over-zoom into neighborhoods without borders!
            val desiredCamera = remember(
                target.level,
                pinLat,
                pinLon,
                target.zoom,
                target.plateCode,
                viewportWdp,
                viewportHdp,
                selectedProvinceBoundary?.id,
                selectedDistrictBoundary?.id
            ) {
                when (target.level) {
                    MapFocusLevel.DISTRICT,
                    MapFocusLevel.LOCALITY -> selectedDistrictBoundary?.let {
                        WebMercator.fitBoundsCamera(it, viewportWdp, viewportHdp, minZoom = 8.4, maxZoom = 12.2)
                    } ?: selectedProvinceBoundary?.let {
                        WebMercator.fitBoundsCamera(it, viewportWdp, viewportHdp, minZoom = 6.4, maxZoom = 10.6)
                    }
                    MapFocusLevel.PROVINCE -> selectedProvinceBoundary?.let {
                        WebMercator.fitBoundsCamera(it, viewportWdp, viewportHdp, minZoom = 6.2, maxZoom = 10.6)
                    }
                    MapFocusLevel.COUNTRY -> null
                } ?: MapCameraState.fromLatLon(
                    lat = pinLat,
                    lon = pinLon,
                    zoom = WebMercator.resolveTargetZoom(target, viewportWdp, viewportHdp)
                )
            }

            var currentCamera by remember { mutableStateOf(desiredCamera) }
            var isFlying by remember { mutableStateOf(false) }
            val flightProgress = remember { Animatable(1f) }
            var hasInitializedCamera by remember { mutableStateOf(false) }

            LaunchedEffect(desiredCamera, allowMotion, animLevel) {
                if (!hasInitializedCamera || !allowMotion) {
                    currentCamera = desiredCamera
                    isFlying = false
                    flightProgress.snapTo(1f)
                    hasInitializedCamera = true
                    return@LaunchedEffect
                }
                val startCam = currentCamera
                val flight = VanWijkNuijFlight(
                    start = startCam,
                    target = desiredCamera,
                    rho = 1.38
                )
                val durationMs = flight.recommendedDurationMs(richMotion = animLevel.allowsRichMotion && !isLowEnd)
                if (durationMs <= 0) {
                    currentCamera = desiredCamera
                    isFlying = false
                    return@LaunchedEffect
                }

                isFlying = true
                try {
                    flightProgress.snapTo(0f)
                    flightProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = durationMs, easing = MapFlightEasing)
                    ) {
                        currentCamera = flight.evaluate(value.toDouble())
                    }
                    currentCamera = desiredCamera
                } finally {
                    isFlying = false
                }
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

            // LAYER 1: Real Keyless Dark OSM Basemap (Province/District) + Unified Vector Boundaries
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Observe tileTick so newly downloaded tiles immediately repaint
                @Suppress("UNUSED_VARIABLE")
                val observedTileTick = tileTick

                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@Canvas

                val cam = currentCamera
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
                if (isCountryView) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = if (isDarkMap) {
                                listOf(Color(0xFF12363E).copy(alpha = 0.34f), Color.Transparent)
                            } else {
                                listOf(Color.White.copy(alpha = 0.28f), Color.Transparent)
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
                    val glowStroke = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val landStroke = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val glowColor = if (isDarkMap) Color(0xFF34D399).copy(alpha = 0.14f) else Color(0xFF0F3D34).copy(alpha = 0.08f)
                    val strokeColor = if (isDarkMap) Color(0xFF8CD3BE).copy(alpha = 0.85f) else Color(0xFF215A4D).copy(alpha = 0.68f)

                    drawPath(path = anatoliaPath, color = glowColor, style = glowStroke)
                    drawPath(path = thracePath, color = glowColor, style = glowStroke)
                    drawPath(path = anatoliaPath, color = landFill)
                    drawPath(path = thracePath, color = landFill)
                    drawPath(path = anatoliaPath, color = strokeColor, style = landStroke)
                    drawPath(path = thracePath, color = strokeColor, style = landStroke)

                    val dotColor = if (isDarkMap) Color(0xFF9EE0CC).copy(alpha = 0.30f) else Color(0xFF1F5448).copy(alpha = 0.24f)
                    val dotR = 1.35.dp.toPx()
                    TurkeyCitiesData.provinces81.forEach { city ->
                        val pt = WebMercator.latLonToScreen(city.latitude, city.longitude, cam, size, density)
                        drawCircle(color = dotColor, radius = dotR, center = pt)
                    }
                }

                // 3) COUNTRY VIEW: All 81 High-Precision Provinces + Coastline Halo + Major Lakes
                if (isCountryView && provinceBoundaries.isNotEmpty()) {
                    val haloColor = if (isDarkMap) Color(0xFF2DD4A8).copy(alpha = 0.16f) else Color(0xFF0F3D34).copy(alpha = 0.09f)
                    val haloStroke = Stroke(width = 6.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val coastColor = if (isDarkMap) Color(0xFF9BE4CE).copy(alpha = 0.72f) else Color(0xFF195246).copy(alpha = 0.62f)
                    val coastStroke = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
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
                            strokeStyle = haloStroke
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
                            strokeStyle = coastStroke
                        )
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
                            strokeStyle = idleProvStroke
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

                // 3b) PROVINCE / DISTRICT / LOCALITY VIEW: Real Keyless Dark OSM Basemap (zero API key, zero coarse neighbor clutter)
                var drewBasemapTiles = false
                if (!isCountryView) {
                    // Subtle vector land backdrop so screen is never empty while tiles load or offline
                    if (provinceBoundaries.isNotEmpty()) {
                        val offlineLandFill = if (isDarkMap) Color(0xFF101D1A) else Color(0xFFE7EDE9)
                        val offlineStroke = Stroke(width = 0.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val offlineStrokeColor = if (isDarkMap) Color(0xFF28453E).copy(alpha = 0.28f) else Color(0xFF235C4F).copy(alpha = 0.16f)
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
                                fillColor = offlineLandFill,
                                strokeColor = offlineStrokeColor,
                                strokeStyle = offlineStroke
                            )
                        }
                    }

                    if (cam.zoom >= 5.8) {
                        val tileZ = floor(cam.zoom).toInt().coerceIn(5, 12)
                        val numTiles = 1 shl tileZ
                        val tilePx = worldSizePx / numTiles.toDouble()
                        val tileColorFilter = if (isDarkMap) LiveMapTileCache.darkMapColorFilter else null
                        val tileAlpha = if (isDarkMap) 0.78f else 0.90f

                        val startTileX = floor(viewMinWx.toDouble() * numTiles).toInt().coerceIn(0, numTiles - 1)
                        val endTileX = ceil(viewMaxWx.toDouble() * numTiles).toInt().coerceIn(0, numTiles - 1)
                        val startTileY = floor(viewMinWy.toDouble() * numTiles).toInt().coerceIn(0, numTiles - 1)
                        val endTileY = ceil(viewMaxWy.toDouble() * numTiles).toInt().coerceIn(0, numTiles - 1)

                        for (tx in startTileX..endTileX) {
                            for (ty in startTileY..endTileY) {
                                val key = MapTileKey(tileZ, tx, ty)
                                val cached = LiveMapTileCache.findBestCachedTile(key)
                                if (cached != null) {
                                    drewBasemapTiles = true
                                    val tileLeft = ((tx.toDouble() / numTiles - cam.worldX) * worldSizePx + halfW).toFloat()
                                    val tileTop = ((ty.toDouble() / numTiles - cam.worldY) * worldSizePx + halfH).toFloat()
                                    val dstSize = ceil(tilePx).toInt() + 1
                                    val srcW = (cached.bitmap.width * cached.srcFracSize).roundToInt().coerceAtLeast(1)
                                    val srcH = (cached.bitmap.height * cached.srcFracSize).roundToInt().coerceAtLeast(1)
                                    val srcX = (cached.bitmap.width * cached.srcFracX).roundToInt()
                                    val srcY = (cached.bitmap.height * cached.srcFracY).roundToInt()
                                    drawImage(
                                        image = cached.bitmap,
                                        srcOffset = IntOffset(srcX, srcY),
                                        srcSize = IntSize(srcW, srcH),
                                        dstOffset = IntOffset(floor(tileLeft).toInt(), floor(tileTop).toInt()),
                                        dstSize = IntSize(dstSize, dstSize),
                                        alpha = tileAlpha,
                                        colorFilter = tileColorFilter
                                    )
                                    if (!cached.isExact && !isFlying) {
                                        LiveMapTileCache.requestTile(context, key)
                                    }
                                } else if (!isFlying) {
                                    LiveMapTileCache.requestTile(context, key)
                                }
                            }
                        }

                        // Subtle vignette over tiles so vector highlights pop with crisp contrast
                        if (drewBasemapTiles && isDarkMap) {
                            drawRect(color = Color(0xFF040B0F).copy(alpha = 0.22f))
                        }
                    }
                }

                // 4) SELECTED PROVINCE HIGHLIGHT (strictly unified with OSM districts — NEVER draw coarse ADM1 over OSM ADM2!)
                val hasHdMatchedProvince = hdProvinceBoundary != null && hdProvinceBoundary?.plateCode == target.plateCode
                val canDrawProvinceBoundary = !isCountryView && (
                    hasHdMatchedProvince || (provinceDistrictBoundaries.isEmpty() && selectedProvinceBoundary != null)
                )
                if (canDrawProvinceBoundary && selectedProvinceBoundary != null) {
                    val isProvFocus = target.level == MapFocusLevel.PROVINCE
                    val provFill = if (isDarkMap) {
                        val baseAlpha = if (drewBasemapTiles) {
                            if (isProvFocus) 0.16f else 0.08f
                        } else {
                            if (isProvFocus) 0.65f else 0.42f
                        }
                        Color(0xFF1C6B54).copy(alpha = baseAlpha)
                    } else {
                        val baseAlpha = if (drewBasemapTiles) {
                            if (isProvFocus) 0.14f else 0.07f
                        } else {
                            if (isProvFocus) 0.72f else 0.48f
                        }
                        Color(0xFF158062).copy(alpha = baseAlpha)
                    }
                    val provOutline = Stroke(
                        width = if (isProvFocus) 2.1.dp.toPx() else 1.35.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    val provStrokeColor = if (isProvFocus) {
                        if (isDarkMap) Color(0xFF52F2C2) else Color(0xFF0A6B4F)
                    } else {
                        if (isDarkMap) Color(0xFF52F2C2).copy(alpha = 0.62f) else Color(0xFF0A6B4F).copy(alpha = 0.52f)
                    }
                    if (isProvFocus) {
                        drawAdminFeature(
                            feature = selectedProvinceBoundary,
                            camX = cam.worldX,
                            camY = cam.worldY,
                            worldSizePx = worldSizePx,
                            halfW = halfW,
                            halfH = halfH,
                            scratchPath = scratchPath,
                            fillColor = provFill,
                            strokeColor = VakitBrandColors.EmeraldStart.copy(alpha = 0.24f),
                            strokeStyle = Stroke(width = 5.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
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
                        fillColor = if (isProvFocus) null else provFill,
                        strokeColor = provStrokeColor,
                        strokeStyle = provOutline
                    )
                }

                // 5) INTERNAL DISTRICT BORDERS (exact OSM admin_level=6, sub-pixel aligned with HD province & OSM tiles)
                if (!isCountryView && provinceDistrictBoundaries.isNotEmpty() && cam.zoom >= 6.0) {
                    val zoomReveal = ((cam.zoom - 6.0) / 0.9).toFloat().coerceIn(0f, 1f)
                    val isProvFocus = target.level == MapFocusLevel.PROVINCE
                    val siblingStroke = Stroke(
                        width = if (isProvFocus) 0.95.dp.toPx() else 0.85.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    val siblingColor = if (isDarkMap) {
                        Color(0xFF7AF2D8).copy(alpha = (if (isProvFocus) 0.56f else 0.42f) * zoomReveal)
                    } else {
                        Color(0xFF0F766E).copy(alpha = (if (isProvFocus) 0.54f else 0.40f) * zoomReveal)
                    }
                    val fallbackProvFill = if (!canDrawProvinceBoundary && !drewBasemapTiles) {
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
                            strokeStyle = siblingStroke
                        )
                    }
                }

                // 6) SELECTED DISTRICT HIGHLIGHT (translucent gold wash so real OSM roads & towns stay crisp underneath)
                if ((target.level == MapFocusLevel.DISTRICT || target.level == MapFocusLevel.LOCALITY) &&
                    selectedDistrictBoundary != null
                ) {
                    val distColor = if (isDarkMap) Color(0xFFF8C553) else Color(0xFFB57400)
                    val distFillAlpha = if (drewBasemapTiles) {
                        if (isDarkMap) 0.17f else 0.14f
                    } else {
                        if (isDarkMap) 0.24f else 0.18f
                    }
                    drawAdminFeature(
                        feature = selectedDistrictBoundary,
                        camX = cam.worldX,
                        camY = cam.worldY,
                        worldSizePx = worldSizePx,
                        halfW = halfW,
                        halfH = halfH,
                        scratchPath = scratchPath,
                        fillColor = distColor.copy(alpha = distFillAlpha),
                        strokeColor = distColor.copy(alpha = 0.26f),
                        strokeStyle = Stroke(width = 5.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawAdminFeature(
                        feature = selectedDistrictBoundary,
                        camX = cam.worldX,
                        camY = cam.worldY,
                        worldSizePx = worldSizePx,
                        halfW = halfW,
                        halfH = halfH,
                        scratchPath = scratchPath,
                        fillColor = null,
                        strokeColor = distColor,
                        strokeStyle = Stroke(width = 2.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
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

                // 7) Minimalist Pin Dot at Selected Region
                val reveal = pinReveal.value.coerceIn(0f, 1.25f)
                if (target.showPin && reveal > 0.02f) {
                    val targetPos = WebMercator.latLonToScreen(pinLat, pinLon, cam, size, density)
                    val beaconGlowR = (13.dp.toPx() * reveal.coerceAtLeast(0.1f)).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFF6BE4F).copy(alpha = 0.52f), Color.Transparent),
                            center = targetPos,
                            radius = beaconGlowR
                        ),
                        radius = beaconGlowR,
                        center = targetPos
                    )
                    drawCircle(
                        color = Color(0xFF060A09),
                        radius = (5.8.dp.toPx() * reveal).coerceAtLeast(0.5f),
                        center = targetPos
                    )
                    drawCircle(
                        color = Color(0xFFF6BE4F),
                        radius = (4.1.dp.toPx() * reveal).coerceAtLeast(0.5f),
                        center = targetPos
                    )
                    drawCircle(
                        color = Color.White,
                        radius = (1.6.dp.toPx() * reveal).coerceAtLeast(0.25f),
                        center = targetPos
                    )
                }
            }

            // LAYER 2: Subtle isolated pulse on pin (zero repaint overhead on primary map Canvas)
            if (target.showPin && animateBeacon && !isFlying) {
                MapBeaconPulseOverlay(
                    lat = pinLat,
                    lon = pinLon,
                    camera = currentCamera,
                    density = density
                )
            }

            // Minimal Single Top-Left Location Pill (no buttons, no coordinates, no extra badges)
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
                    if (target.isResolvingCoords) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(10.dp),
                            strokeWidth = 1.6.dp,
                            color = VakitBrandColors.EmeraldEnd
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(
                                    color = if (target.level == MapFocusLevel.COUNTRY) {
                                        VakitBrandColors.EmeraldEnd
                                    } else {
                                        Color(0xFFF6BE4F)
                                    },
                                    shape = CircleShape
                                )
                        )
                    }

                    AnimatedContent(
                        targetState = target.title,
                        transitionSpec = {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(120))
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
 * Isolated 2-circle radar beacon pulse overlay so the primary tiles+boundaries Canvas
 * never repaints while idle.
 */
@Composable
private fun MapBeaconPulseOverlay(
    lat: Double,
    lon: Double,
    camera: MapCameraState,
    density: Float
) {
    val infinite = rememberInfiniteTransition(label = "turkey_map_beacon")
    val pulsePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "beacon_pulse"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val targetPos = WebMercator.latLonToScreen(lat, lon, camera, size, density)
        val maxRingR = 24.dp.toPx()
        val p1 = FastOutSlowInEasing.transform(pulsePhase)
        val p2 = FastOutSlowInEasing.transform((pulsePhase + 0.5f) % 1f)
        drawCircle(
            color = VakitBrandColors.EmeraldEnd.copy(alpha = (1f - p1).coerceIn(0f, 1f) * 0.65f),
            radius = 5.dp.toPx() + maxRingR * p1,
            center = targetPos,
            style = Stroke(width = 1.5.dp.toPx())
        )
        drawCircle(
            color = VakitBrandColors.EmeraldEnd.copy(alpha = (1f - p2).coerceIn(0f, 1f) * 0.65f),
            radius = 5.dp.toPx() + maxRingR * p2,
            center = targetPos,
            style = Stroke(width = 1.5.dp.toPx())
        )
    }
}

/**
 * Zero-allocation, zero-trig Mercator polygon renderer reusing a single [Path] buffer.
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
    strokeStyle: Stroke
) {
    val scale = worldSizePx.toFloat()
    val offsetX = halfW - (camX * worldSizePx).toFloat()
    val offsetY = halfH - (camY * worldSizePx).toFloat()

    for (rIdx in feature.rings.indices) {
        val ring = feature.rings[rIdx]
        val arr = ring.worldXY
        val n = ring.pointCount
        if (n < 3) continue

        scratchPath.reset()
        scratchPath.moveTo(arr[0] * scale + offsetX, arr[1] * scale + offsetY)
        var idx = 2
        while (idx < arr.size) {
            scratchPath.lineTo(arr[idx] * scale + offsetX, arr[idx + 1] * scale + offsetY)
            idx += 2
        }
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
