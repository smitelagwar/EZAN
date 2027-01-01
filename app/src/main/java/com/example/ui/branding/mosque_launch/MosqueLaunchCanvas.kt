package com.example.ui.branding.mosque_launch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.branding.logo_morph.LogoPaths
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class LaunchStarSeed(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val phase: Float,
    val hasFlare: Boolean
)

private val DAWN_RAY_ANGLES_DEG = floatArrayOf(-128f, -106f, -86f, -66f, -44f)
private val DAWN_RAY_COS1 = FloatArray(DAWN_RAY_ANGLES_DEG.size) { i ->
    cos((DAWN_RAY_ANGLES_DEG[i] - 7.5f) * PI / 180.0).toFloat()
}
private val DAWN_RAY_SIN1 = FloatArray(DAWN_RAY_ANGLES_DEG.size) { i ->
    sin((DAWN_RAY_ANGLES_DEG[i] - 7.5f) * PI / 180.0).toFloat()
}
private val DAWN_RAY_COS2 = FloatArray(DAWN_RAY_ANGLES_DEG.size) { i ->
    cos((DAWN_RAY_ANGLES_DEG[i] + 7.5f) * PI / 180.0).toFloat()
}
private val DAWN_RAY_SIN2 = FloatArray(DAWN_RAY_ANGLES_DEG.size) { i ->
    sin((DAWN_RAY_ANGLES_DEG[i] + 7.5f) * PI / 180.0).toFloat()
}
private val DOME_RIB_TARGETS = floatArrayOf(53f, 66f, 76f)
private val DRUM_WINDOW_XS = floatArrayOf(46.5f, 55.5f, 64.5f, 73.0f)

/**
 * Zero-allocation, museum-grade architectural GPU Canvas renderer for the Ezan Vakti
 * Monumental Mosque -> Official #26 Logo transition.
 *
 * Reads [frameProvider] strictly inside the DrawScope phase so 60/120Hz timeline frames
 * never trigger Jetpack Compose recomposition of the overlay hierarchy.
 */
@Composable
fun MosqueLaunchBackdropCanvas(
    frameProvider: () -> MosqueLaunchFrameState,
    paletteSpec: LaunchStagePaletteSpec,
    focalCenterYFraction: Float,
    isLightweight: Boolean,
    modifier: Modifier = Modifier
) {
    val rayPath = remember { Path() }
    val skyBrush = remember(paletteSpec) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to paletteSpec.skyTop,
                0.46f to paletteSpec.skyMid,
                1.0f to paletteSpec.skyBottom
            )
        )
    }
    val stars = remember {
        listOf(
            LaunchStarSeed(0.14f, 0.13f, 1.8f, 0.10f, hasFlare = true),
            LaunchStarSeed(0.84f, 0.15f, 2.0f, 0.45f, hasFlare = true),
            LaunchStarSeed(0.24f, 0.22f, 1.3f, 0.72f, hasFlare = false),
            LaunchStarSeed(0.74f, 0.24f, 1.5f, 0.20f, hasFlare = false),
            LaunchStarSeed(0.12f, 0.34f, 1.4f, 0.56f, hasFlare = false),
            LaunchStarSeed(0.88f, 0.36f, 1.7f, 0.85f, hasFlare = true),
            LaunchStarSeed(0.36f, 0.12f, 1.2f, 0.90f, hasFlare = false),
            LaunchStarSeed(0.64f, 0.11f, 1.6f, 0.18f, hasFlare = true),
            LaunchStarSeed(0.49f, 0.08f, 1.3f, 0.48f, hasFlare = false),
            LaunchStarSeed(0.19f, 0.46f, 1.2f, 0.33f, hasFlare = false),
            LaunchStarSeed(0.81f, 0.47f, 1.4f, 0.68f, hasFlare = false),
            LaunchStarSeed(0.30f, 0.31f, 1.1f, 0.61f, hasFlare = false)
        )
    }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .testTag("mosque_launch_backdrop_canvas")
            .drawWithCache {
                val w = size.width
                val h = size.height
                val minDim = minOf(w, h).coerceAtLeast(1f)
                val focal = Offset(w * 0.5f, h * focalCenterYFraction)
                val outerR = (minDim * 0.80f).coerceAtLeast(1f)
                val innerR = (minDim * 0.47f).coerceAtLeast(1f)
                val innerCenter = Offset(focal.x, focal.y + minDim * 0.03f)
                val rayOrigin = Offset(focal.x, focal.y + minDim * 0.06f)
                val rayLen = (minDim * 0.92f).coerceAtLeast(1f)

                val secondaryAlpha = if (paletteSpec.isLightSurface) 0.07f else 0.19f
                val coreAlpha = if (paletteSpec.isLightSurface) 0.14f else 0.27f
                val rayPeakAlpha = if (paletteSpec.isLightSurface) 0.055f else 0.085f

                // Build size-dependent radial Brushes ONCE per layout size (zero per-frame allocations)
                val outerGlowBrush = Brush.radialGradient(
                    colors = listOf(
                        paletteSpec.dawnSecondaryGlow.copy(alpha = secondaryAlpha),
                        Color.Transparent
                    ),
                    center = focal,
                    radius = outerR
                )
                val innerGlowBrush = Brush.radialGradient(
                    colors = listOf(
                        paletteSpec.dawnCoreGlow.copy(alpha = coreAlpha),
                        paletteSpec.dawnCoreGlow.copy(alpha = coreAlpha * 0.32f),
                        Color.Transparent
                    ),
                    center = innerCenter,
                    radius = innerR
                )
                val rayBrush = Brush.radialGradient(
                    colors = listOf(
                        paletteSpec.dawnCoreGlow.copy(alpha = rayPeakAlpha),
                        Color.Transparent
                    ),
                    center = rayOrigin,
                    radius = rayLen
                )
                val strokePx = 0.85.dp.toPx()

                onDrawBehind {
                    if (w <= 1f || h <= 1f) return@onDrawBehind
                    val frame = frameProvider()

                    // 1. Deep architectural sky canopy gradient (cached per palette)
                    drawRect(brush = skyBrush)

                    // 2. Volumetric dawn halo behind the mosque / #26 mark (pure alpha modulation)
                    val glow = frame.dawnGlowIntensity.coerceIn(0f, 1f)
                    if (glow > 0.01f) {
                        drawCircle(
                            brush = outerGlowBrush,
                            radius = outerR,
                            center = focal,
                            alpha = glow
                        )
                        drawCircle(
                            brush = innerGlowBrush,
                            radius = innerR,
                            center = innerCenter,
                            alpha = glow
                        )
                    }

                    if (isLightweight) return@onDrawBehind

                    // 3. Soft radiating dawn light shafts fanning gently from behind the dome
                    val rayAlphaFactor = (glow * (1f - 0.55f * frame.sealLockProgress)).coerceIn(0f, 1f)
                    if (rayAlphaFactor > 0.02f) {
                        for (i in DAWN_RAY_ANGLES_DEG.indices) {
                            rayPath.reset()
                            rayPath.moveTo(rayOrigin.x, rayOrigin.y)
                            rayPath.lineTo(
                                rayOrigin.x + DAWN_RAY_COS1[i] * rayLen,
                                rayOrigin.y + DAWN_RAY_SIN1[i] * rayLen
                            )
                            rayPath.lineTo(
                                rayOrigin.x + DAWN_RAY_COS2[i] * rayLen,
                                rayOrigin.y + DAWN_RAY_SIN2[i] * rayLen
                            )
                            rayPath.close()
                            drawPath(path = rayPath, brush = rayBrush, alpha = rayAlphaFactor)
                        }
                    }

                    // 4. Celestial starfield (twinkling) during dawn acts
                    val celAlpha = frame.celestialAlpha.coerceIn(0f, 1f)
                    if (celAlpha > 0.01f) {
                        val lightScale = if (paletteSpec.isLightSurface) 0.45f else 1f
                        for (s in stars) {
                            val twinkle = ((sin((frame.progress * 9.0 + s.phase) * 2.0 * PI) + 1.0) * 0.5).toFloat()
                            val a = (0.20f + 0.62f * twinkle) * celAlpha * lightScale
                            val cx = w * s.xFrac
                            val cy = h * s.yFrac
                            val r = s.radiusDp.dp.toPx() * (0.85f + 0.25f * twinkle)
                            drawCircle(
                                color = paletteSpec.starColor.copy(alpha = a),
                                radius = r,
                                center = Offset(cx, cy)
                            )
                            if (s.hasFlare) {
                                val fl = r * (2.6f + 1.2f * twinkle)
                                val flareColor = paletteSpec.starColor.copy(alpha = a * 0.62f)
                                drawLine(flareColor, Offset(cx - fl, cy), Offset(cx + fl, cy), strokePx)
                                drawLine(flareColor, Offset(cx, cy - fl), Offset(cx, cy + fl), strokePx)
                            }
                        }
                    }
                }
            }
    )
}

/**
 * Hero Architectural Mosque -> Official #26 Logo Canvas.
 * Renders all morphing planes locked directly to the official 100x100 #26 viewBox skeleton,
 * reading [frameProvider] exclusively during the Draw phase for jitter-free 120Hz motion.
 */
@Composable
fun MosqueToLogoHeroCanvas(
    frameProvider: () -> MosqueLaunchFrameState,
    paletteSpec: LaunchStagePaletteSpec,
    stageSize: Dp,
    isLightweight: Boolean,
    modifier: Modifier = Modifier
) {
    // Pre-allocated Path buffers (strictly zero path allocations per frame)
    val farLeftMinaretPath = remember { Path() }
    val farRightMinaretPath = remember { Path() }
    val farSemiDomesPath = remember { Path() }
    val leftDomeWingPath = remember { Path() }
    val officialQuarterDomePath = remember { Path() }
    val morphMinaretPath = remember { Path() }
    val ornamentPath = remember { Path() }
    val crescentPath = remember { Path() }
    val combinedSealPath = remember { Path() }
    val sheenRibbonPath = remember { Path() }

    Canvas(
        modifier = modifier
            .testTag("mosque_to_logo_hero_canvas")
            .fillMaxSize()
    ) {
        val frame = frameProvider()
        val alpha = frame.silhouetteAlpha.coerceIn(0f, 1f)
        if (alpha <= 0.004f) return@Canvas

        val side = minOf(size.width, size.height, stageSize.toPx() * 1.18f)
        val unit = side / LogoPaths.VIEWBOX_SIZE
        val ox = (size.width - side) * 0.5f
        val oy = (size.height - side) * 0.5f
        // Official #26 optical offset (-1, 0) applied uniformly so every layer locks cleanly
        val optDx = -1f
        fun sx(x: Float): Float = ox + (x + optDx) * unit
        fun sy(y: Float): Float = oy + y * unit

        val pivot = Offset(ox + 50f * unit, oy + 54f * unit)
        val elevationDropPx = (1f - frame.sceneElevation) * 16f * unit
        val mainColor = paletteSpec.silhouettePrimary.copy(alpha = alpha)

        // Subtle sculpted architectural fill gradient (transitions into crisp solid matte at lock-in)
        val architecturalBrush = Brush.linearGradient(
            colors = listOf(
                lerpColor(paletteSpec.silhouetteHighlight, paletteSpec.silhouettePrimary, 0.35f + 0.65f * frame.sealLockProgress)
                    .copy(alpha = alpha),
                paletteSpec.silhouettePrimary.copy(alpha = alpha)
            ),
            start = Offset(sx(18f), sy(14f)),
            end = Offset(sx(84f), sy(86f))
        )

        scale(scale = frame.emblemScale, pivot = pivot) {

            // -----------------------------------------------------------------
            // LAYER 1: Delicate Crescent Moon hovering above the dome in dawn
            // -----------------------------------------------------------------
            if (frame.celestialAlpha > 0.01f && !isLightweight) {
                val cAlpha = frame.celestialAlpha * alpha * 0.88f
                val driftY = (1f - frame.celestialAlpha) * -5f * unit
                val cx = sx(74f)
                val cy = sy(15f) + driftY
                crescentPath.reset()
                crescentPath.moveTo(cx + 0.6f * unit, cy - 5.2f * unit)
                crescentPath.cubicTo(
                    cx - 4.2f * unit, cy - 4.4f * unit,
                    cx - 5.6f * unit, cy + 1.0f * unit,
                    cx - 2.2f * unit, cy + 4.4f * unit
                )
                crescentPath.cubicTo(
                    cx + 0.2f * unit, cy + 6.4f * unit,
                    cx + 3.8f * unit, cy + 5.8f * unit,
                    cx + 5.4f * unit, cy + 3.4f * unit
                )
                crescentPath.cubicTo(
                    cx + 2.2f * unit, cy + 4.0f * unit,
                    cx - 0.8f * unit, cy + 2.4f * unit,
                    cx - 1.2f * unit, cy - 0.6f * unit
                )
                crescentPath.cubicTo(
                    cx - 1.5f * unit, cy - 2.8f * unit,
                    cx - 0.5f * unit, cy - 4.3f * unit,
                    cx + 0.6f * unit, cy - 5.2f * unit
                )
                crescentPath.close()
                drawPath(
                    path = crescentPath,
                    color = paletteSpec.dawnCoreGlow.copy(alpha = cAlpha)
                )
            }

            // -----------------------------------------------------------------
            // LAYER 2: Far Külliye Parallax Architecture (twin side minarets + semi-domes)
            // Retreats smoothly outward into atmospheric mist during Act 2
            // -----------------------------------------------------------------
            if (frame.farArchitecturePresence > 0.008f) {
                val farP = frame.farArchitecturePresence
                val farAlpha = (alpha * farP * 0.36f).coerceIn(0f, 1f)
                val farColor = paletteSpec.silhouetteFar.copy(alpha = farAlpha)
                val driftPx = frame.farParallaxRetreat * 10.5f * unit
                val farDropPx = elevationDropPx * 1.22f

                // Far Left Slim Minaret
                farLeftMinaretPath.reset()
                val lmX = sx(6.5f) - driftPx
                farLeftMinaretPath.moveTo(lmX + 2.2f * unit, sy(22f) + farDropPx) // spire tip
                farLeftMinaretPath.lineTo(lmX + 4.4f * unit, sy(35f) + farDropPx)
                farLeftMinaretPath.lineTo(lmX + 5.2f * unit, sy(37f) + farDropPx) // balcony flare
                farLeftMinaretPath.lineTo(lmX + 4.3f * unit, sy(39.5f) + farDropPx)
                farLeftMinaretPath.lineTo(lmX + 4.3f * unit, sy(84f) + farDropPx)
                farLeftMinaretPath.lineTo(lmX, sy(84f) + farDropPx)
                farLeftMinaretPath.lineTo(lmX, sy(39.5f) + farDropPx)
                farLeftMinaretPath.lineTo(lmX - 0.8f * unit, sy(37f) + farDropPx)
                farLeftMinaretPath.lineTo(lmX, sy(35f) + farDropPx)
                farLeftMinaretPath.close()
                drawPath(path = farLeftMinaretPath, color = farColor)

                // Far Right Slim Minaret
                farRightMinaretPath.reset()
                val rmX = sx(88.5f) + driftPx
                farRightMinaretPath.moveTo(rmX + 2.2f * unit, sy(20f) + farDropPx)
                farRightMinaretPath.lineTo(rmX + 4.5f * unit, sy(34f) + farDropPx)
                farRightMinaretPath.lineTo(rmX + 5.3f * unit, sy(36.2f) + farDropPx)
                farRightMinaretPath.lineTo(rmX + 4.4f * unit, sy(38.8f) + farDropPx)
                farRightMinaretPath.lineTo(rmX + 4.4f * unit, sy(84f) + farDropPx)
                farRightMinaretPath.lineTo(rmX, sy(84f) + farDropPx)
                farRightMinaretPath.lineTo(rmX, sy(38.8f) + farDropPx)
                farRightMinaretPath.lineTo(rmX - 0.8f * unit, sy(36.2f) + farDropPx)
                farRightMinaretPath.lineTo(rmX, sy(34f) + farDropPx)
                farRightMinaretPath.close()
                drawPath(path = farRightMinaretPath, color = farColor)

                // Flanking courtyard semi-domes & base silhouette
                farSemiDomesPath.reset()
                val baseY = sy(84f) + farDropPx
                // Left side semi-dome
                farSemiDomesPath.moveTo(sx(10f) - driftPx * 0.55f, baseY)
                farSemiDomesPath.lineTo(sx(10f) - driftPx * 0.55f, sy(66f) + farDropPx)
                farSemiDomesPath.cubicTo(
                    sx(10f) - driftPx * 0.55f, sy(55f) + farDropPx,
                    sx(20f) - driftPx * 0.35f, sy(52f) + farDropPx,
                    sx(30f) - driftPx * 0.25f, sy(56f) + farDropPx
                )
                farSemiDomesPath.lineTo(sx(30f) - driftPx * 0.25f, baseY)
                farSemiDomesPath.close()

                // Right outer courtyard domelet
                farSemiDomesPath.moveTo(sx(76f) + driftPx * 0.35f, baseY)
                farSemiDomesPath.lineTo(sx(76f) + driftPx * 0.35f, sy(62f) + farDropPx)
                farSemiDomesPath.cubicTo(
                    sx(84f) + driftPx * 0.45f, sy(58f) + farDropPx,
                    sx(91f) + driftPx * 0.65f, sy(64f) + farDropPx,
                    sx(91f) + driftPx * 0.65f, sy(74f) + farDropPx
                )
                farSemiDomesPath.lineTo(sx(91f) + driftPx * 0.65f, baseY)
                farSemiDomesPath.close()
                drawPath(path = farSemiDomesPath, color = farColor)
            }

            // -----------------------------------------------------------------
            // LAYER 3: Symmetrical Ottoman Dome Left Wing (sheared cleanly by light-blade!)
            // Locked seamlessly to the #26 quarter-dome summit at (40, 36)
            // -----------------------------------------------------------------
            val leftWingVisibility = (1f - frame.domeCarveProgress).coerceIn(0f, 1f)
            if (leftWingVisibility > 0.005f) {
                val carveShiftX = -frame.domeCarveProgress * 6.5f * unit
                val wingAlpha = (alpha * (0.94f * leftWingVisibility)).coerceIn(0f, 1f)
                val wingColor = paletteSpec.silhouettePrimary.copy(alpha = wingAlpha)

                // Clip left dome wing cleanly at the light-blade cut edge X = 39.6
                clipRect(
                    left = 0f,
                    top = 0f,
                    right = sx(39.8f - frame.domeCarveProgress * 3.8f),
                    bottom = sy(84.5f) + elevationDropPx
                ) {
                    leftDomeWingPath.reset()
                    leftDomeWingPath.moveTo(sx(40f) + carveShiftX * 0.2f, sy(36f) + elevationDropPx)
                    leftDomeWingPath.cubicTo(
                        sx(21f) + carveShiftX, sy(36f) + elevationDropPx,
                        sx(10f) + carveShiftX, sy(53f) + elevationDropPx,
                        sx(10f) + carveShiftX, sy(84f) + elevationDropPx
                    )
                    leftDomeWingPath.lineTo(sx(40f) + carveShiftX * 0.2f, sy(84f) + elevationDropPx)
                    leftDomeWingPath.close()
                    drawPath(path = leftDomeWingPath, color = wingColor)
                }

                // Dome Crown Alem Finial sitting atop the full Ottoman dome summit (40, 36),
                // smoothly retracting into the dome crest before #26 lock-in
                val finialHeight = 8.2f * leftWingVisibility * unit
                val finialX = sx(40f)
                val finialBaseY = sy(36.4f) + elevationDropPx
                drawLine(
                    color = wingColor,
                    start = Offset(finialX, finialBaseY),
                    end = Offset(finialX, finialBaseY - finialHeight),
                    strokeWidth = 1.65f * unit,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = wingColor,
                    radius = 1.55f * leftWingVisibility * unit,
                    center = Offset(finialX, finialBaseY - finialHeight * 0.45f)
                )
            }

            // -----------------------------------------------------------------
            // LAYER 4: Official #26 Right Quarter-Dome (M40 36 C65 36 82 54 82 84 H40 Z)
            // Always locked verbatim to exact official coordinates!
            // -----------------------------------------------------------------
            officialQuarterDomePath.reset()
            officialQuarterDomePath.moveTo(sx(40f), sy(36f) + elevationDropPx)
            officialQuarterDomePath.cubicTo(
                sx(65f), sy(36f) + elevationDropPx,
                sx(82f), sy(54f) + elevationDropPx,
                sx(82f), sy(84f) + elevationDropPx
            )
            officialQuarterDomePath.lineTo(sx(40f), sy(84f) + elevationDropPx)
            officialQuarterDomePath.close()
            drawPath(path = officialQuarterDomePath, brush = architecturalBrush)

            // Fine architectural meridian ribs & arched clerestory drum windows inside the dome
            // that gracefully fade into the pure minimalist #26 surface during Act 2 -> Act 3
            if (frame.ornamentDetailAlpha > 0.01f) {
                val detA = frame.ornamentDetailAlpha * alpha
                val ribColor = paletteSpec.silhouetteDetailCut.copy(alpha = detA * 0.28f)
                val windowColor = paletteSpec.silhouetteDetailCut.copy(alpha = detA * 0.56f)

                clipPath(officialQuarterDomePath) {
                    // 3 subtle Ottoman dome meridian ribs converging toward (40, 36)
                    for (rx in DOME_RIB_TARGETS) {
                        ornamentPath.reset()
                        ornamentPath.moveTo(sx(40f), sy(36f) + elevationDropPx)
                        ornamentPath.cubicTo(
                            sx(40f + (rx - 40f) * 0.65f), sy(42f) + elevationDropPx,
                            sx(rx), sy(58f) + elevationDropPx,
                            sx(rx), sy(84f) + elevationDropPx
                        )
                        drawPath(
                            path = ornamentPath,
                            color = ribColor,
                            style = Stroke(width = 1.05f * unit, cap = StrokeCap.Round)
                        )
                    }

                    // Clerestory arched windows along the lower drum baseline (Y = 71..79)
                    val winW = 4.0f * unit
                    val winH = 7.4f * unit
                    val winTop = sy(71.5f) + elevationDropPx
                    for (wx in DRUM_WINDOW_XS) {
                        drawRoundRect(
                            color = windowColor,
                            topLeft = Offset(sx(wx) - winW * 0.5f, winTop),
                            size = Size(winW, winH),
                            cornerRadius = CornerRadius(winW * 0.5f, winW * 0.5f)
                        )
                    }
                }
            }

            // -----------------------------------------------------------------
            // LAYER 5: Monumental Double-Şerefe Minaret -> Official #26 Vertical Bar
            // True geometric vertex morph anchored strictly on X = 20..34, Y = 16..84!
            // -----------------------------------------------------------------
            val m = frame.minaretSpireMorph.coerceIn(0f, 1f)
            val invM = 1f - m
            val mLeft = sx(20f)
            val mRight = sx(34f)
            val mCenter = sx(27f)
            val mTopFlat = sy(16f) + elevationDropPx
            val mBaseY = sy(84f) + elevationDropPx

            // Spire apex retracts vertically from Y = 1.5 -> Y = 16.0 while broadening from tip to full 14-unit top!
            val spireTipY = sy(1.5f + 14.5f * m) + elevationDropPx
            val spireTipHalfW = (0.4f + 6.6f * m) * unit
            val coneBaseY = sy(16.0f) + elevationDropPx

            // Upper & lower şerefe balcony overhangs fold smoothly flush into X = 20..34
            val s1Flare = 3.2f * invM * unit
            val s2Flare = 2.6f * invM * unit
            val s1TopY = sy(24.5f) + elevationDropPx
            val s1MidY = sy(26.8f) + elevationDropPx
            val s1BotY = sy(29.2f) + elevationDropPx
            val s2TopY = sy(43.5f) + elevationDropPx
            val s2MidY = sy(45.6f) + elevationDropPx
            val s2BotY = sy(48.0f) + elevationDropPx

            morphMinaretPath.reset()
            if (m >= 0.995f) {
                // Exact analytical #26 minaret rectangle: M20 16 H34 V84 H20 Z
                morphMinaretPath.moveTo(mLeft, mTopFlat)
                morphMinaretPath.lineTo(mRight, mTopFlat)
                morphMinaretPath.lineTo(mRight, mBaseY)
                morphMinaretPath.lineTo(mLeft, mBaseY)
                morphMinaretPath.close()
            } else {
                morphMinaretPath.moveTo(mCenter - spireTipHalfW, spireTipY)
                morphMinaretPath.lineTo(mCenter + spireTipHalfW, spireTipY)
                // Right edge of conical lead cap (külah) descending to exact shoulder (34, 16)
                morphMinaretPath.lineTo(mRight, coneBaseY)
                // Upper Şerefe balcony (right)
                morphMinaretPath.lineTo(mRight, s1TopY)
                morphMinaretPath.lineTo(mRight + s1Flare, s1MidY)
                morphMinaretPath.lineTo(mRight, s1BotY)
                // Lower Şerefe balcony (right)
                morphMinaretPath.lineTo(mRight, s2TopY)
                morphMinaretPath.lineTo(mRight + s2Flare, s2MidY)
                morphMinaretPath.lineTo(mRight, s2BotY)
                // Base right -> Base left
                morphMinaretPath.lineTo(mRight, mBaseY)
                morphMinaretPath.lineTo(mLeft, mBaseY)
                // Lower Şerefe balcony (left)
                morphMinaretPath.lineTo(mLeft, s2BotY)
                morphMinaretPath.lineTo(mLeft - s2Flare, s2MidY)
                morphMinaretPath.lineTo(mLeft, s2TopY)
                // Upper Şerefe balcony (left)
                morphMinaretPath.lineTo(mLeft, s1BotY)
                morphMinaretPath.lineTo(mLeft - s1Flare, s1MidY)
                morphMinaretPath.lineTo(mLeft, s1TopY)
                // Left shoulder back to apex
                morphMinaretPath.lineTo(mLeft, coneBaseY)
                morphMinaretPath.close()
            }
            drawPath(path = morphMinaretPath, brush = architecturalBrush)

            // Minaret vertical stone fluting & balcony shadow lines during detailed acts
            if (frame.ornamentDetailAlpha > 0.01f && invM > 0.05f) {
                val detAlpha = frame.ornamentDetailAlpha * invM * alpha
                val grooveColor = paletteSpec.silhouetteDetailCut.copy(alpha = detAlpha * 0.34f)
                // Balcony underside shadow bands
                drawLine(
                    color = grooveColor,
                    start = Offset(mLeft - s1Flare * 0.6f, s1MidY + 0.8f * unit),
                    end = Offset(mRight + s1Flare * 0.6f, s1MidY + 0.8f * unit),
                    strokeWidth = 1.1f * unit
                )
                drawLine(
                    color = grooveColor,
                    start = Offset(mLeft - s2Flare * 0.6f, s2MidY + 0.8f * unit),
                    end = Offset(mRight + s2Flare * 0.6f, s2MidY + 0.8f * unit),
                    strokeWidth = 1.0f * unit
                )
                // Delicate top alem finial needle above spire tip
                val needleLen = 4.5f * invM * unit
                drawLine(
                    color = mainColor.copy(alpha = alpha * invM),
                    start = Offset(mCenter, spireTipY + 0.5f * unit),
                    end = Offset(mCenter, spireTipY - needleLen),
                    strokeWidth = 1.25f * unit,
                    cap = StrokeCap.Round
                )
            }

            // -----------------------------------------------------------------
            // LAYER 6: Golden Dawn Light-Blade ("Işık Yarığı") carving X = 34..40
            // -----------------------------------------------------------------
            if (frame.lightSlitIntensity > 0.01f) {
                val slitA = frame.lightSlitIntensity * alpha
                val slitCenterX = sx(37.0f)
                val slitTopY = sy(10f) + elevationDropPx
                val slitBottomY = sy(14f + 74f * frame.lightSlitSweep) + elevationDropPx
                val bladeHalfW = (2.8f + 1.8f * frame.lightSlitIntensity) * unit

                // Soft outer golden bloom
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            paletteSpec.lightBladeColor.copy(alpha = slitA * 0.42f),
                            paletteSpec.lightBladeColor.copy(alpha = slitA * 0.88f),
                            paletteSpec.lightBladeColor.copy(alpha = slitA * 0.42f),
                            Color.Transparent
                        ),
                        startX = slitCenterX - bladeHalfW * 2.1f,
                        endX = slitCenterX + bladeHalfW * 2.1f
                    ),
                    topLeft = Offset(slitCenterX - bladeHalfW * 2.1f, slitTopY),
                    size = Size(bladeHalfW * 4.2f, (slitBottomY - slitTopY).coerceAtLeast(1f))
                )
                // Crisp radiant inner core line
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            paletteSpec.lightBladeColor.copy(alpha = slitA),
                            paletteSpec.sheenPeakColor.copy(alpha = slitA * 0.95f)
                        ),
                        startY = slitTopY,
                        endY = slitBottomY
                    ),
                    start = Offset(slitCenterX, slitTopY),
                    end = Offset(slitCenterX, slitBottomY),
                    strokeWidth = 1.6f * unit,
                    cap = StrokeCap.Round
                )
                // Luminous tip flare at the leading edge of the carve
                val tipR = (5.2f * frame.lightSlitIntensity) * unit
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            paletteSpec.sheenPeakColor.copy(alpha = slitA * 0.92f),
                            paletteSpec.lightBladeColor.copy(alpha = slitA * 0.35f),
                            Color.Transparent
                        ),
                        center = Offset(slitCenterX, slitBottomY),
                        radius = tipR.coerceAtLeast(1f)
                    ),
                    radius = tipR,
                    center = Offset(slitCenterX, slitBottomY)
                )
            }

            // -----------------------------------------------------------------
            // LAYER 7: Shimmering Mirror Water Reflection below baseline Y = 84
            // (Modern tier only; cleanly evaporates before #26 lock-in)
            // -----------------------------------------------------------------
            if (frame.waterReflectionAlpha > 0.01f && !isLightweight) {
                val wa = frame.waterReflectionAlpha * alpha
                val horizonY = sy(84.8f) + elevationDropPx

                // Crisp golden-sand horizon water line
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            paletteSpec.waterTint.copy(alpha = wa * 0.48f),
                            paletteSpec.dawnCoreGlow.copy(alpha = wa * 0.62f),
                            paletteSpec.waterTint.copy(alpha = wa * 0.48f),
                            Color.Transparent
                        ),
                        startX = sx(4f),
                        endX = sx(96f)
                    ),
                    start = Offset(sx(4f), horizonY),
                    end = Offset(sx(96f), horizonY),
                    strokeWidth = 0.95f * unit
                )

                // Shimmering horizontal reflection bars echoing the minaret & dome in water
                val rippleBands = 6
                for (i in 0 until rippleBands) {
                    val frac = i.toFloat() / rippleBands.toFloat()
                    val ry = horizonY + (2.6f + i * 2.5f) * unit
                    val sway = sin((frame.waterRipplePhase * 2.0 * PI) + i * 1.15).toFloat() * 1.8f * unit
                    val bandAlpha = wa * (0.30f * (1f - frac * 0.78f))
                    val strokeH = (1.35f - frac * 0.45f) * unit
                    // Minaret water shimmer
                    drawLine(
                        color = paletteSpec.waterTint.copy(alpha = bandAlpha),
                        start = Offset(sx(20f - frac * 1.5f) + sway, ry),
                        end = Offset(sx(34f + frac * 1.5f) + sway, ry),
                        strokeWidth = strokeH,
                        cap = StrokeCap.Round
                    )
                    // Dome water shimmer
                    val domeHalfSpan = (22f * (1f - frac * 0.52f))
                    drawLine(
                        color = paletteSpec.waterTint.copy(alpha = bandAlpha * 0.92f),
                        start = Offset(sx(58f - domeHalfSpan) - sway * 0.8f, ry),
                        end = Offset(sx(58f + domeHalfSpan) - sway * 0.8f, ry),
                        strokeWidth = strokeH,
                        cap = StrokeCap.Round
                    )
                }
            }

            // -----------------------------------------------------------------
            // LAYER 8: Official #26 Diagonal Satin Sheen & Dual Resonance Shockwaves
            // -----------------------------------------------------------------
            val sheenP = frame.satinSheenProgress
            if (sheenP in 0.01f..0.99f && frame.sealLockProgress > 0.25f) {
                combinedSealPath.reset()
                combinedSealPath.addPath(morphMinaretPath)
                combinedSealPath.addPath(officialQuarterDomePath)

                val sweepX = sx(0f) + (sheenP * 1.35f - 0.15f) * side
                val ribbonW = 16f * unit
                sheenRibbonPath.reset()
                sheenRibbonPath.moveTo(sweepX - ribbonW * 0.5f, sy(8f))
                sheenRibbonPath.lineTo(sweepX + ribbonW * 0.5f, sy(8f))
                sheenRibbonPath.lineTo(sweepX - ribbonW * 1.1f, sy(92f))
                sheenRibbonPath.lineTo(sweepX - ribbonW * 2.1f, sy(92f))
                sheenRibbonPath.close()

                val sheenAlpha = (sin(PI * sheenP.toDouble()).toFloat() * 0.55f * alpha).coerceIn(0f, 0.65f)
                clipPath(combinedSealPath, clipOp = ClipOp.Intersect) {
                    drawPath(
                        path = sheenRibbonPath,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                paletteSpec.sheenPeakColor.copy(alpha = sheenAlpha),
                                Color.Transparent
                            ),
                            start = Offset(sweepX - ribbonW * 1.4f, sy(24f)),
                            end = Offset(sweepX + ribbonW * 0.4f, sy(76f))
                        )
                    )
                }
            }

            val sw = frame.shockwaveProgress
            if (sw in 0.01f..0.99f) {
                val ringCenter = Offset(ox + 50f * unit, oy + 50f * unit)
                val ringFade = (1f - sw) * (1f - sw)
                val r1 = (32f + 36f * sw) * unit
                drawCircle(
                    color = paletteSpec.shockwaveColor.copy(alpha = (0.42f * ringFade * alpha).coerceIn(0f, 1f)),
                    radius = r1,
                    center = ringCenter,
                    style = Stroke(width = (1.6f * (1f - 0.5f * sw)) * unit)
                )
                if (!isLightweight && sw > 0.14f) {
                    val sw2 = ((sw - 0.14f) / 0.86f).coerceIn(0f, 1f)
                    val fade2 = (1f - sw2) * (1f - sw2)
                    val r2 = (28f + 44f * sw2) * unit
                    drawCircle(
                        color = paletteSpec.dawnSecondaryGlow.copy(alpha = (0.24f * fade2 * alpha).coerceIn(0f, 1f)),
                        radius = r2,
                        center = ringCenter,
                        style = Stroke(width = 1.0f * unit)
                    )
                }
            }
        }
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t
    )
}
