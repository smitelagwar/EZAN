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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.data.TurkeyCitiesData
import com.example.model.LocalityKind
import com.example.model.TurkishCity
import com.example.ui.branding.logo_morph.isSystemReduceMotionEnabled
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.TabularTimeStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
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
 * Flagship Hybrid Interactive Turkey Map with:
 * - Exact van Wijk & Nuij (2003) hyperbolic scale-space flyTo camera animation (Apple Maps / MapLibre feel)
 * - Pixel-aligned Web Mercator (EPSG:3857) projection combining:
 *   1) Instant offline emerald-obsidian architectural vector Turkey map (0 ms load)
 *   2) High-DPI live cartographic map tiles (CartoDB Dark Matter / Voyager + OSM fallback) with
 *      parent-tile pyramid upscaling so zooming down to province, district, and neighborhood shows
 *      real coastlines, roads, streets, and place names with zero blank flashes
 * - Direct province tap-to-fly interaction at country overview & one-tap reset back to Turkey
 */
@Composable
fun InteractiveTurkeyMap(
    target: TurkeyMapCameraTarget,
    modifier: Modifier = Modifier,
    isDarkMap: Boolean = true,
    onTapProvince: ((TurkishCity) -> Unit)? = null,
    onResetToTurkey: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val animLevel = LocalAnimationLevel.current
    val reduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val animateBeacon = !reduceMotion && animLevel.allowsRichMotion
    val allowMotion = !reduceMotion && animLevel.allowsMotion

    // Subscribe to live tile arrivals so newly downloaded high-res tiles fade onto the Canvas immediately
    val tileTick by LiveMapTileCache.tileUpdateTick.collectAsState()

    // Pre-warm Turkey z=5 overview tiles once per theme
    LaunchedEffect(isDarkMap) {
        LiveMapTileCache.prewarmTurkeyOverview(context, isDarkMap)
    }

    val safeLat = if (target.latitude.isFinite()) target.latitude.coerceIn(35.6, 42.3) else WebMercator.TURKEY_CENTER_LAT
    val safeLon = if (target.longitude.isFinite()) target.longitude.coerceIn(25.5, 45.0) else WebMercator.TURKEY_CENTER_LON

    val pulsePhase: Float
    if (animateBeacon) {
        val infinite = rememberInfiniteTransition(label = "turkey_map_beacon")
        val animatedPulse by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "beacon_pulse"
        )
        pulsePhase = animatedPulse
    } else {
        pulsePhase = 0.45f
    }

    val pinReveal = remember { Animatable(if (target.showPin) 1f else 0f) }
    LaunchedEffect(target.showPin, target.level, safeLat, safeLon, allowMotion) {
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
        VakitBrandColors.EmeraldStart.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
    }
    val containerBg = if (isDarkMap) Color(0xFF0A1916) else Color(0xFFE7EFEA)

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
            val viewportSizePx = Size(viewportWdp * density, viewportHdp * density)

            val desiredZoom = WebMercator.resolveTargetZoom(target, viewportWdp, viewportHdp)
            val desiredCamera = remember(safeLat, safeLon, desiredZoom) {
                MapCameraState.fromLatLon(safeLat, safeLon, desiredZoom)
            }

            // Live animated camera state — persists across target changes for seamless mid-flight retargeting!
            var currentCamera by remember { mutableStateOf(desiredCamera) }
            val flightProgress = remember { Animatable(1f) }
            var hasInitializedCamera by remember { mutableStateOf(false) }

            LaunchedEffect(desiredCamera, allowMotion, animLevel) {
                if (!hasInitializedCamera || !allowMotion) {
                    currentCamera = desiredCamera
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
                val durationMs = flight.recommendedDurationMs(richMotion = animLevel.allowsRichMotion)
                if (durationMs <= 0) {
                    currentCamera = desiredCamera
                    return@LaunchedEffect
                }

                // Pre-request destination tiles right as the flight launches so they are ready on arrival!
                prewarmTargetTiles(
                    context = context,
                    camera = desiredCamera,
                    viewportSizePx = viewportSizePx,
                    density = density,
                    darkTheme = isDarkMap
                )

                flightProgress.snapTo(0f)
                flightProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = durationMs, easing = MapFlightEasing)
                ) {
                    currentCamera = flight.evaluate(value.toDouble())
                }
                currentCamera = desiredCamera
            }

            val anatoliaPath = remember { Path() }
            val thracePath = remember { Path() }
            val lakeVanPath = remember { Path() }
            val lakeTuzPath = remember { Path() }

            val latestCamera by rememberUpdatedState(currentCamera)
            val latestLevel by rememberUpdatedState(target.level)
            val latestOnTapProvince by rememberUpdatedState(onTapProvince)

            val tapModifier = if (onTapProvince != null) {
                Modifier.pointerInput(Unit) {
                    detectTapGestures { tapOffset ->
                        val cam = latestCamera
                        val lvl = latestLevel
                        val callback = latestOnTapProvince ?: return@detectTapGestures
                        if (lvl == MapFocusLevel.COUNTRY || cam.zoom < 7.5) {
                            val hit = findNearestProvinceForMapTap(
                                tapOffset = tapOffset,
                                viewportSizePx = Size(size.width.toFloat(), size.height.toFloat()),
                                camera = cam,
                                density = density
                            )
                            if (hit != null) {
                                callback(hit)
                            }
                        }
                    }
                }
            } else {
                Modifier
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(tapModifier)
            ) {
                // Read tileTick inside DrawScope to trigger redraw whenever a freshly decoded tile arrives
                val ignoredTick = tileTick
                if (ignoredTick < 0) return@Canvas

                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@Canvas

                val cam = currentCamera

                // 1) Instant offline architectural ocean backdrop
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = if (isDarkMap) {
                            listOf(Color(0xFF0E2822), Color(0xFF081512))
                        } else {
                            listOf(Color(0xFFDFECE6), Color(0xFFD2E4DC))
                        }
                    )
                )

                // 2) Subtle cartographic coordinate grid (visible beneath vector/tiles)
                val gridColor = if (isDarkMap) {
                    Color(0xFF28D6A5).copy(alpha = 0.06f)
                } else {
                    Color(0xFF0F3D34).copy(alpha = 0.07f)
                }
                val cols = 8
                val rows = 4
                for (c in 1 until cols) {
                    val x = w * c / cols
                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 0.75.dp.toPx())
                }
                for (r in 1 until rows) {
                    val y = h * r / rows
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 0.75.dp.toPx())
                }

                // 3) Instant offline Web Mercator vector Turkey base (aligns 1:1 with real tiles)
                fun buildMercatorPath(points: List<Pair<Double, Double>>, out: Path) {
                    out.reset()
                    points.forEachIndexed { idx, (lon, lat) ->
                        val p = WebMercator.latLonToScreen(lat, lon, cam, size, density)
                        if (idx == 0) out.moveTo(p.x, p.y) else out.lineTo(p.x, p.y)
                    }
                    out.close()
                }

                buildMercatorPath(TurkeyMapGeometry.anatolia, anatoliaPath)
                buildMercatorPath(TurkeyMapGeometry.thrace, thracePath)
                buildMercatorPath(TurkeyMapGeometry.lakeVan, lakeVanPath)
                buildMercatorPath(TurkeyMapGeometry.lakeTuz, lakeTuzPath)

                val landFill = if (isDarkMap) {
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF194B3F), Color(0xFF11352D), Color(0xFF143C33)),
                        start = Offset(0f, 0f),
                        end = Offset(w, h)
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(Color(0xFFF6F4EC), Color(0xFFEBE7DA)),
                        start = Offset(0f, 0f),
                        end = Offset(w, h)
                    )
                }
                drawPath(path = anatoliaPath, brush = landFill)
                drawPath(path = thracePath, brush = landFill)
                val lakeFill = if (isDarkMap) Color(0xFF0A1D19).copy(alpha = 0.88f) else Color(0xFFCDE1D9)
                drawPath(path = lakeVanPath, color = lakeFill)
                drawPath(path = lakeTuzPath, color = lakeFill)

                // 4) Live High-DPI Slippy Map Tiles (CartoDB Dark Matter / Voyager + parent pyramid fallback)
                val tileZoom = floor(cam.zoom + 0.35).toInt().coerceIn(4, 15)
                val tileCount = 1 shl tileZoom
                val worldSizePx = WebMercator.TILE_SIZE_DP * density * 2.0.pow(cam.zoom)
                val tileDrawSizePx = worldSizePx / tileCount.toDouble()

                val halfWWorld = (w * 0.5) / worldSizePx
                val halfHWorld = (h * 0.5) / worldSizePx
                val minTileX = floor((cam.worldX - halfWWorld) * tileCount).toInt().coerceIn(0, tileCount - 1)
                val maxTileX = ceil((cam.worldX + halfWWorld) * tileCount).toInt().coerceIn(0, tileCount - 1)
                val minTileY = floor((cam.worldY - halfHWorld) * tileCount).toInt().coerceIn(0, tileCount - 1)
                val maxTileY = ceil((cam.worldY + halfHWorld) * tileCount).toInt().coerceIn(0, tileCount - 1)

                var renderedAnyTile = false
                for (tx in minTileX..maxTileX) {
                    for (ty in minTileY..maxTileY) {
                        val key = MapTileKey(tileZoom, tx, ty, isDarkMap)
                        val match = LiveMapTileCache.findBestCachedTile(key)
                        if (match == null || !match.isExact) {
                            LiveMapTileCache.requestTile(context, key)
                        }
                        if (match != null) {
                            renderedAnyTile = true
                            val tileWorldX = tx.toDouble() / tileCount.toDouble()
                            val tileWorldY = ty.toDouble() / tileCount.toDouble()
                            val screenTopLeft = WebMercator.worldToScreen(
                                worldX = tileWorldX,
                                worldY = tileWorldY,
                                camera = cam,
                                viewportSizePx = size,
                                density = density
                            )
                            val dstLeft = floor(screenTopLeft.x).toInt()
                            val dstTop = floor(screenTopLeft.y).toInt()
                            // +1px overlap prevents sub-pixel hairline seams between adjacent tiles
                            val dstSize = ceil(tileDrawSizePx).toInt().coerceAtLeast(1) + 1

                            val bmpW = match.bitmap.width.coerceAtLeast(1)
                            val bmpH = match.bitmap.height.coerceAtLeast(1)
                            val srcX = (match.srcFracX * bmpW).roundToInt().coerceIn(0, bmpW - 1)
                            val srcY = (match.srcFracY * bmpH).roundToInt().coerceIn(0, bmpH - 1)
                            val srcW = (match.srcFracSize * bmpW).roundToInt().coerceIn(1, bmpW - srcX)
                            val srcH = (match.srcFracSize * bmpH).roundToInt().coerceIn(1, bmpH - srcY)

                            drawImage(
                                image = match.bitmap,
                                srcOffset = IntOffset(srcX, srcY),
                                srcSize = IntSize(srcW, srcH),
                                dstOffset = IntOffset(dstLeft, dstTop),
                                dstSize = IntSize(dstSize, dstSize),
                                alpha = if (isDarkMap) 0.92f else 0.96f,
                                filterQuality = FilterQuality.Medium
                            )
                        }
                    }
                }

                // Subtle architectural tint & vignette harmonizing live map tiles with app palette
                if (renderedAnyTile && isDarkMap) {
                    drawRect(color = Color(0xFF0E2F27).copy(alpha = 0.22f))
                }

                // 5) Refined Turkey national border outline (prominent at country view, softly dissolves on street zoom)
                val borderFade = ((8.8 - cam.zoom) / 3.4).toFloat().coerceIn(0f, 1f)
                if (borderFade > 0.02f) {
                    val strokeColor = if (isDarkMap) {
                        VakitBrandColors.WarmSand.copy(alpha = (if (renderedAnyTile) 0.36f else 0.50f) * borderFade)
                    } else {
                        Color(0xFF0F3D34).copy(alpha = (if (renderedAnyTile) 0.34f else 0.48f) * borderFade)
                    }
                    val borderStroke = Stroke(
                        width = 1.3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    drawPath(path = anatoliaPath, color = strokeColor, style = borderStroke)
                    drawPath(path = thracePath, color = strokeColor, style = borderStroke)
                }

                // 6) Interactive 81-province constellation dots (fades out cleanly once zoomed into a district)
                val dotFade = ((9.5 - cam.zoom) / 3.2).toFloat().coerceIn(0f, 1f)
                if (dotFade > 0.03f) {
                    val dotRadius = (if (cam.zoom < 6.0) 1.85f else 2.2f).dp.toPx()
                    val dotColor = if (isDarkMap) {
                        VakitBrandColors.WarmSand.copy(alpha = 0.36f * dotFade)
                    } else {
                        Color(0xFF0F3D34).copy(alpha = 0.32f * dotFade)
                    }
                    for (prov in TurkeyCitiesData.provinces81) {
                        if (target.showPin && prov.plateCode == target.plateCode) continue
                        val p = WebMercator.latLonToScreen(prov.latitude, prov.longitude, cam, size, density)
                        if (p.x in -12f..(w + 12f) && p.y in -12f..(h + 12f)) {
                            drawCircle(color = dotColor, radius = dotRadius, center = p)
                        }
                    }
                }

                // 7) Glowing Radar Beacon Pin at Selected Target
                val reveal = pinReveal.value.coerceIn(0f, 1.25f)
                if (target.showPin && reveal > 0.02f) {
                    val targetPos = WebMercator.latLonToScreen(safeLat, safeLon, cam, size, density)

                    // Soft atmospheric focus glow
                    val ambientGlowR = (w * 0.28f * reveal.coerceAtLeast(0.1f)).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                VakitBrandColors.EmeraldStart.copy(alpha = if (isDarkMap) 0.24f else 0.16f),
                                VakitBrandColors.EmeraldStart.copy(alpha = 0.05f),
                                Color.Transparent
                            ),
                            center = targetPos,
                            radius = ambientGlowR
                        ),
                        radius = ambientGlowR,
                        center = targetPos
                    )

                    // Subtle architectural crosshair lines
                    val crossLen = 18.dp.toPx() * reveal
                    val crossInner = 7.dp.toPx() * reveal
                    val crossColor = if (isDarkMap) {
                        VakitBrandColors.WarmSand.copy(alpha = 0.32f)
                    } else {
                        Color(0xFF0F3D34).copy(alpha = 0.28f)
                    }
                    if (crossLen > crossInner) {
                        drawLine(crossColor, Offset(targetPos.x - crossLen, targetPos.y), Offset(targetPos.x - crossInner, targetPos.y), 1.dp.toPx())
                        drawLine(crossColor, Offset(targetPos.x + crossInner, targetPos.y), Offset(targetPos.x + crossLen, targetPos.y), 1.dp.toPx())
                        drawLine(crossColor, Offset(targetPos.x, targetPos.y - crossLen), Offset(targetPos.x, targetPos.y - crossInner), 1.dp.toPx())
                        drawLine(crossColor, Offset(targetPos.x, targetPos.y + crossInner), Offset(targetPos.x, targetPos.y + crossLen), 1.dp.toPx())
                    }

                    // Double animated radar pulse rings
                    val pulse1 = pulsePhase
                    val pulse2 = (pulsePhase + 0.5f) % 1f
                    val maxRingR = 28.dp.toPx()
                    for (p in listOf(pulse1, pulse2)) {
                        val eased = FastOutSlowInEasing.transform(p)
                        val ringR = 5.dp.toPx() + maxRingR * eased
                        val ringAlpha = (1f - eased).coerceIn(0f, 1f) * 0.72f * reveal.coerceAtMost(1f)
                        drawCircle(
                            color = VakitBrandColors.EmeraldEnd.copy(alpha = ringAlpha),
                            radius = ringR,
                            center = targetPos,
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                    }

                    // Glowing core beacon pin
                    val beaconGlowR = (15.dp.toPx() * reveal.coerceAtLeast(0.1f)).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFF6BE4F).copy(alpha = 0.62f),
                                Color.Transparent
                            ),
                            center = targetPos,
                            radius = beaconGlowR
                        ),
                        radius = beaconGlowR,
                        center = targetPos
                    )
                    drawCircle(
                        color = Color(0xFF0A1D19),
                        radius = (6.6.dp.toPx() * reveal).coerceAtLeast(0.5f),
                        center = targetPos
                    )
                    drawCircle(
                        color = Color(0xFFF6BE4F),
                        radius = (4.8.dp.toPx() * reveal).coerceAtLeast(0.5f),
                        center = targetPos
                    )
                    drawCircle(
                        color = Color.White,
                        radius = (1.9.dp.toPx() * reveal).coerceAtLeast(0.25f),
                        center = targetPos
                    )
                }

                // Subtle bottom & top scrim so floating HUD pills stay 100% legible over dense roads
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = if (isDarkMap) 0.34f else 0.12f),
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = if (isDarkMap) 0.38f else 0.14f)
                        )
                    )
                )
            }

            // Top HUD Row: Active Focus Pill + One-Tap "Türkiye" Overview Reset Pill
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val pillBg = if (isDarkMap) Color(0xFF0A1A16).copy(alpha = 0.84f) else Color.White.copy(alpha = 0.90f)
                val pillBorder = if (isDarkMap) VakitBrandColors.WarmSand.copy(alpha = 0.22f) else Color(0xFF0F3D34).copy(alpha = 0.18f)
                val pillText = if (isDarkMap) VakitBrandColors.TextPrimary else Color(0xFF10201C)

                Surface(
                    shape = CircleShape,
                    color = pillBg,
                    border = BorderStroke(0.8.dp, pillBorder),
                    modifier = Modifier.testTag("turkey_map_focus_badge")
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

                AnimatedVisibility(
                    visible = target.level != MapFocusLevel.COUNTRY && onResetToTurkey != null,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.9f, animationSpec = tween(180)),
                    exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.9f, animationSpec = tween(140))
                ) {
                    Surface(
                        shape = CircleShape,
                        color = pillBg,
                        border = BorderStroke(0.8.dp, VakitBrandColors.EmeraldStart.copy(alpha = 0.38f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(onClick = { onResetToTurkey?.invoke() })
                            .testTag("turkey_map_reset_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_arrow_back),
                                contentDescription = "Türkiye geneline dön",
                                tint = VakitBrandColors.EmeraldEnd,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Türkiye",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (isDarkMap) VakitBrandColors.EmeraldEnd else Color(0xFF0E7A5D)
                            )
                        }
                    }
                }
            }

            // Bottom HUD Row: Plate Code / Hint + Live Coordinates
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val pillBg = if (isDarkMap) Color(0xFF0A1A16).copy(alpha = 0.80f) else Color.White.copy(alpha = 0.88f)
                val mutedText = if (isDarkMap) VakitBrandColors.TextSecondary else Color(0xFF3E4E49)

                val leftText = when {
                    target.plateCode != null && target.level != MapFocusLevel.COUNTRY ->
                        "TR · ${String.format(Locale.US, "%02d", target.plateCode.coerceIn(0, 99))}"
                    onTapProvince != null -> "Haritadan il seç"
                    else -> "Türkiye"
                }
                Surface(
                    shape = CircleShape,
                    color = pillBg,
                    border = BorderStroke(
                        0.8.dp,
                        if (isDarkMap) VakitBrandColors.WarmSand.copy(alpha = 0.18f) else Color(0xFF0F3D34).copy(alpha = 0.15f)
                    )
                ) {
                    Text(
                        text = leftText,
                        style = TabularTimeStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp
                        ),
                        color = if (target.level != MapFocusLevel.COUNTRY && isDarkMap) {
                            VakitBrandColors.WarmSand
                        } else {
                            mutedText
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp)
                    )
                }

                if (target.level != MapFocusLevel.COUNTRY) {
                    val coordLabel = String.format(Locale.US, "%.2f°K · %.2f°D", safeLat, safeLon)
                    Surface(
                        shape = CircleShape,
                        color = pillBg,
                        border = BorderStroke(
                            0.8.dp,
                            if (isDarkMap) VakitBrandColors.EmeraldStart.copy(alpha = 0.22f) else Color(0xFF0F3D34).copy(alpha = 0.15f)
                        )
                    ) {
                        Text(
                            text = coordLabel,
                            style = TabularTimeStyle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = mutedText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun prewarmTargetTiles(
    context: android.content.Context,
    camera: MapCameraState,
    viewportSizePx: Size,
    density: Float,
    darkTheme: Boolean
) {
    val tileZoom = floor(camera.zoom + 0.35).toInt().coerceIn(4, 15)
    val tileCount = 1 shl tileZoom
    val worldSizePx = WebMercator.TILE_SIZE_DP * density * 2.0.pow(camera.zoom)
    val halfWWorld = (viewportSizePx.width * 0.5) / worldSizePx
    val halfHWorld = (viewportSizePx.height * 0.5) / worldSizePx
    val minTileX = floor((camera.worldX - halfWWorld) * tileCount).toInt().coerceIn(0, tileCount - 1)
    val maxTileX = ceil((camera.worldX + halfWWorld) * tileCount).toInt().coerceIn(0, tileCount - 1)
    val minTileY = floor((camera.worldY - halfHWorld) * tileCount).toInt().coerceIn(0, tileCount - 1)
    val maxTileY = ceil((camera.worldY + halfHWorld) * tileCount).toInt().coerceIn(0, tileCount - 1)

    for (tx in minTileX..maxTileX) {
        for (ty in minTileY..maxTileY) {
            LiveMapTileCache.requestTile(context, MapTileKey(tileZoom, tx, ty, darkTheme))
        }
    }
}

/**
 * Simplified geographic (longitude, latitude) border polygons of Turkey (Anatolia + Thrace + major lakes)
 * used as the instant offline Web Mercator vector layer and subtle country-level border highlight.
 */
internal object TurkeyMapGeometry {
    val anatolia: List<Pair<Double, Double>> = listOf(
        29.08 to 41.22, // Anadolu Feneri (Bosphorus)
        29.61 to 41.18, // Şile
        30.26 to 41.20, // Kefken
        30.72 to 41.10, // Karasu
        31.14 to 41.09, // Akçakoca
        31.79 to 41.46, // Zonguldak
        32.39 to 41.75, // Amasra
        33.00 to 41.90, // Cide
        33.76 to 41.98, // İnebolu
        35.15 to 42.04, // Sinop (Northernmost cape)
        35.95 to 41.72, // Bafra cape
        36.33 to 41.29, // Samsun
        37.28 to 41.13, // Ünye
        37.88 to 40.98, // Ordu
        38.39 to 40.92, // Giresun
        39.72 to 41.01, // Trabzon
        40.52 to 41.03, // Rize
        41.42 to 41.39, // Hopa
        41.78 to 41.52, // Borçka / Georgia border
        42.75 to 41.55, // Posof
        43.42 to 41.12, // Ardahan / Çıldır
        43.68 to 40.55, // Kars / Armenia border
        44.78 to 39.72, // Iğdır / Dilucu (Easternmost tip)
        44.45 to 39.32, // Doğubayazıt / Ağrı
        44.28 to 38.45, // Van East / Iran border
        44.66 to 37.46, // Yüksekova
        44.22 to 37.14, // Şemdinli / Iraq border
        43.45 to 37.25, // Çukurca
        42.44 to 37.14, // Habur / Silopi
        42.18 to 37.33, // Cizre
        41.22 to 37.06, // Nusaybin / Syria border
        40.05 to 36.85, // Ceylanpınar
        38.95 to 36.71, // Akçakale
        38.00 to 36.83, // Karkamış
        37.10 to 36.68, // Kilis
        36.65 to 36.25, // Reyhanlı
        36.04 to 35.82, // Yayladağı / Hatay (Southernmost tip)
        35.94 to 36.08, // Samandağ
        36.15 to 36.58, // İskenderun Gulf
        35.76 to 36.78, // Yumurtalık
        35.34 to 36.55, // Karataş
        34.64 to 36.80, // Mersin
        33.95 to 36.28, // Silifke
        32.83 to 36.02, // Anamur cape
        32.00 to 36.54, // Alanya
        30.71 to 36.89, // Antalya
        30.56 to 36.46, // Finike / Kemer
        29.64 to 36.19, // Kaş
        29.11 to 36.62, // Fethiye
        28.26 to 36.75, // Marmaris
        27.40 to 36.69, // Datça peninsula
        27.72 to 36.98, // Gökova Gulf
        27.25 to 37.04, // Bodrum
        27.26 to 37.36, // Didim
        27.26 to 37.86, // Kuşadası
        26.32 to 38.30, // Çeşme peninsula
        27.08 to 38.46, // İzmir Gulf
        26.75 to 38.68, // Foça
        26.95 to 39.00, // Dikili
        26.68 to 39.32, // Ayvalık
        26.06 to 39.48, // Babakale (Westernmost Anatolia)
        26.40 to 40.15, // Çanakkale
        26.70 to 40.35, // Lapseki
        27.97 to 40.36, // Bandırma
        28.88 to 40.38, // Mudanya
        29.27 to 40.66, // Yalova
        29.92 to 40.76, // İzmit Gulf
        29.38 to 40.78, // Gebze
        29.02 to 40.99  // Kadıköy
    )

    val thrace: List<Pair<Double, Double>> = listOf(
        26.08 to 40.72, // Enez
        26.35 to 40.98, // İpsala
        26.55 to 41.68, // Edirne
        26.38 to 41.73, // Kapıkule
        26.75 to 41.95, // Lalapaşa / Bulgaria border
        27.45 to 42.00, // Dereköy
        28.00 to 41.96, // İğneada
        28.10 to 41.63, // Kıyıköy
        29.05 to 41.23, // Rumeli Feneri (Bosphorus)
        28.97 to 41.00, // İstanbul European side
        28.25 to 41.07, // Silivri
        27.52 to 40.98, // Tekirdağ
        27.11 to 40.61, // Şarköy
        26.67 to 40.41, // Gelibolu
        26.18 to 40.05, // Seddülbahir (Gallipoli tip)
        26.75 to 40.60  // Saros Gulf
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
}
