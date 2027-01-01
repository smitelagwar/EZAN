package com.example.ui.branding.logo_morph

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAnimationLevel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class LightMote(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val phaseOffset: Float,
    val speedMultiplier: Float,
    val driftAmplitudeDp: Float,
    val isWarmGold: Boolean,
    val hasSoftHalo: Boolean
)

/**
 * Serene, museum-grade luminous backdrop for the Ezan Vakti logo stages
 * (Welcome Mode A, Grand Finale Mode B, and Fast Cold Launch Mode C).
 *
 * Balances refined minimalism with rich atmospheric light:
 * - Deep emerald architectural gradient canopy (never a flat solid slab)
 * - Soft breathing dual-layer golden-sand & emerald radial aura behind the hero logo
 * - Gentle overhead dawn light beam cascading toward the emblem
 * - Two hairline concentric luminous halo rings with a slow rotating highlight glint
 * - Subtle twinkling golden & emerald-white starlight dust motes
 *
 * Zero per-frame allocations; strictly honors [LocalAnimationLevel] and system Reduce Motion.
 */
@Composable
fun LuminousStageBackdrop(
    stageTheme: LogoStageTheme,
    focalCenterYFraction: Float = 0.34f,
    intensity: Float = 1f,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val animLevel = LocalAnimationLevel.current
    val isLightweight = com.example.ui.theme.LocalLightweightMode.current
    val systemReduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val animateLight = !systemReduceMotion && animLevel.allowsRichMotion && !isLightweight

    val breathState: State<Float>?
    val orbitState: State<Float>?
    val moteState: State<Float>?

    if (animateLight) {
        val infinite = rememberInfiniteTransition(label = "luminous_stage_backdrop")
        breathState = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "aura_breath"
        )
        orbitState = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ring_glint_orbit"
        )
        moteState = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "starlight_motes"
        )
    } else {
        breathState = null
        orbitState = null
        moteState = null
    }

    val motes = remember {
        listOf(
            LightMote(0.14f, 0.14f, 1.8f, 0.10f, 1f, 8f, isWarmGold = true, hasSoftHalo = true),
            LightMote(0.84f, 0.16f, 2.0f, 0.42f, 1f, 9f, isWarmGold = true, hasSoftHalo = true),
            LightMote(0.26f, 0.24f, 1.3f, 0.72f, 2f, 6f, isWarmGold = false, hasSoftHalo = false),
            LightMote(0.75f, 0.28f, 1.5f, 0.22f, 1f, 7f, isWarmGold = true, hasSoftHalo = false),
            LightMote(0.11f, 0.36f, 1.4f, 0.55f, 1f, 7f, isWarmGold = false, hasSoftHalo = false),
            LightMote(0.89f, 0.39f, 1.7f, 0.85f, 1f, 8f, isWarmGold = true, hasSoftHalo = true),
            LightMote(0.21f, 0.48f, 1.5f, 0.30f, 2f, 6f, isWarmGold = true, hasSoftHalo = false),
            LightMote(0.79f, 0.49f, 1.3f, 0.64f, 1f, 7f, isWarmGold = false, hasSoftHalo = false),
            LightMote(0.35f, 0.13f, 1.2f, 0.90f, 1f, 5f, isWarmGold = false, hasSoftHalo = false),
            LightMote(0.65f, 0.11f, 1.6f, 0.18f, 1f, 7f, isWarmGold = true, hasSoftHalo = true),
            LightMote(0.49f, 0.08f, 1.4f, 0.48f, 2f, 5f, isWarmGold = true, hasSoftHalo = false),
            LightMote(0.16f, 0.60f, 1.2f, 0.76f, 1f, 6f, isWarmGold = false, hasSoftHalo = false),
            LightMote(0.85f, 0.62f, 1.4f, 0.35f, 1f, 6f, isWarmGold = true, hasSoftHalo = false),
            LightMote(0.30f, 0.40f, 1.1f, 0.60f, 2f, 5f, isWarmGold = true, hasSoftHalo = false),
            LightMote(0.70f, 0.38f, 1.2f, 0.12f, 2f, 5f, isWarmGold = false, hasSoftHalo = false),
            LightMote(0.52f, 0.56f, 1.3f, 0.82f, 1f, 6f, isWarmGold = true, hasSoftHalo = true)
        )
    }

    val beamPath = remember { Path() }
    val isNightBlack = stageTheme.background == LogoMorphPalette.NightBlack

    // Harmonious, refined light tones matched to the official palette
    val topCanopyColor = if (isNightBlack) Color(0xFF172220) else Color(0xFF175E4E)
    val midSanctuaryColor = stageTheme.background
    val bottomDepthColor = if (isNightBlack) Color(0xFF07090A) else Color(0xFF051814)
    val warmGoldLight = Color(0xFFF6E6BE)
    val emeraldGlow = if (isNightBlack) Color(0xFF1CC89A) else Color(0xFF24D8A7)

    val safeIntensity = intensity.coerceIn(0f, 1.2f)
    val canopyBrush = remember(topCanopyColor, midSanctuaryColor, bottomDepthColor) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to topCanopyColor,
                0.44f to midSanctuaryColor,
                1.0f to bottomDepthColor
            )
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("luminous_stage_backdrop")
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val breathPhase = breathState?.value ?: 0.55f
        val orbitAngle = orbitState?.value ?: 35f
        val moteClock = moteState?.value ?: 0.25f
        val minDim = minOf(w, h)
        val focal = Offset(w * 0.5f, h * focalCenterYFraction)

        // 1. Rich vertical architectural depth gradient (cached Brush)
        drawRect(brush = canopyBrush)

        // 2. Subtle overhead dawn light canopy beam descending toward the hero logo
        val beamSwayX = sin(orbitAngle * PI / 180.0).toFloat() * (w * 0.045f)
        beamPath.reset()
        beamPath.moveTo(w * 0.22f + beamSwayX, 0f)
        beamPath.lineTo(w * 0.78f + beamSwayX, 0f)
        beamPath.lineTo(w * 0.94f + beamSwayX * 0.4f, h * 0.68f)
        beamPath.lineTo(w * 0.06f + beamSwayX * 0.4f, h * 0.68f)
        beamPath.close()
        drawPath(
            path = beamPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    warmGoldLight.copy(alpha = (0.11f + 0.035f * breathPhase) * safeIntensity),
                    emeraldGlow.copy(alpha = (0.055f + 0.02f * breathPhase) * safeIntensity),
                    Color.Transparent
                ),
                startY = 0f,
                endY = h * 0.66f
            )
        )

        // 3. Outer breathing emerald sanctuary bloom
        val outerRadius = (minDim * (0.74f + 0.06f * breathPhase)).coerceAtLeast(1f)
        val driftOffset = Offset(
            x = focal.x + cos(orbitAngle * PI / 180.0).toFloat() * 10.dp.toPx(),
            y = focal.y + sin(orbitAngle * PI / 180.0).toFloat() * 8.dp.toPx()
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    emeraldGlow.copy(alpha = (0.22f + 0.06f * breathPhase) * safeIntensity),
                    emeraldGlow.copy(alpha = (0.08f + 0.025f * breathPhase) * safeIntensity),
                    Color.Transparent
                ),
                center = driftOffset,
                radius = outerRadius
            ),
            radius = outerRadius,
            center = driftOffset
        )

        // 4. Inner warm golden-sand backlight halo directly behind the emblem
        val innerRadius = (minDim * (0.43f + 0.045f * breathPhase)).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    warmGoldLight.copy(alpha = (0.26f + 0.08f * breathPhase) * safeIntensity),
                    warmGoldLight.copy(alpha = (0.095f + 0.035f * breathPhase) * safeIntensity),
                    Color.Transparent
                ),
                center = focal,
                radius = innerRadius
            ),
            radius = innerRadius,
            center = focal
        )

        if (isLightweight) {
            // Lightweight tier for legacy/low-RAM GPUs: crisp single medallion ring without
            // 16 per-mote radial shaders or dual rotating sweep gradients.
            drawCircle(
                color = warmGoldLight.copy(alpha = 0.22f * safeIntensity),
                radius = minDim * 0.34f,
                center = focal,
                style = Stroke(width = 1.1.dp.toPx())
            )
            return@Canvas
        }

        // 5. Sacred concentric medallion rings + delicate rotating 8-point Rub el Hizb filigree
        val ring1Radius = minDim * (0.335f + 0.014f * breathPhase)
        val ring2Radius = minDim * (0.455f + 0.018f * (1f - breathPhase))

        // Subtle dual-square 8-point geometric star (zero allocations via drawRect + rotate)
        val filigreeSide = ring1Radius * 1.46f
        val filigreeTopLeft = Offset(focal.x - filigreeSide * 0.5f, focal.y - filigreeSide * 0.5f)
        val filigreeSize = androidx.compose.ui.geometry.Size(filigreeSide, filigreeSide)
        val filigreeStroke = Stroke(width = 0.85.dp.toPx())
        val filigreeColor = warmGoldLight.copy(alpha = (0.11f + 0.04f * breathPhase) * safeIntensity)
        rotate(degrees = orbitAngle * 0.25f, pivot = focal) {
            drawRect(
                color = filigreeColor,
                topLeft = filigreeTopLeft,
                size = filigreeSize,
                style = filigreeStroke
            )
        }
        rotate(degrees = orbitAngle * 0.25f + 45f, pivot = focal) {
            drawRect(
                color = filigreeColor,
                topLeft = filigreeTopLeft,
                size = filigreeSize,
                style = filigreeStroke
            )
        }

        rotate(degrees = orbitAngle, pivot = focal) {
            drawCircle(
                brush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.0f to warmGoldLight.copy(alpha = 0.44f * safeIntensity),
                        0.18f to warmGoldLight.copy(alpha = 0.12f * safeIntensity),
                        0.50f to emeraldGlow.copy(alpha = 0.08f * safeIntensity),
                        0.78f to warmGoldLight.copy(alpha = 0.10f * safeIntensity),
                        1.0f to warmGoldLight.copy(alpha = 0.44f * safeIntensity)
                    ),
                    center = focal
                ),
                radius = ring1Radius,
                center = focal,
                style = Stroke(width = 1.25.dp.toPx())
            )
            // 4 luminous cardinal beads orbiting delicately along the inner medallion ring
            val beadR = 2.1.dp.toPx()
            for (k in 0 until 4) {
                val rad = k * (PI / 2.0)
                val bx = focal.x + cos(rad).toFloat() * ring1Radius
                val by = focal.y + sin(rad).toFloat() * ring1Radius
                drawCircle(
                    color = warmGoldLight.copy(alpha = (if (k == 0) 0.72f else 0.34f) * safeIntensity),
                    radius = if (k == 0) beadR * 1.25f else beadR,
                    center = Offset(bx, by)
                )
            }
        }

        rotate(degrees = -orbitAngle * 0.65f, pivot = focal) {
            drawCircle(
                brush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.0f to emeraldGlow.copy(alpha = 0.28f * safeIntensity),
                        0.25f to Color.Transparent,
                        0.55f to warmGoldLight.copy(alpha = 0.22f * safeIntensity),
                        0.82f to Color.Transparent,
                        1.0f to emeraldGlow.copy(alpha = 0.28f * safeIntensity)
                    ),
                    center = focal
                ),
                radius = ring2Radius,
                center = focal,
                style = Stroke(width = 0.95.dp.toPx())
            )
        }

        // 6. Twinkling starlight & golden dust motes
        val sparkleStrokePx = 0.9.dp.toPx()
        for (mote in motes) {
            val angle = (moteClock * mote.speedMultiplier + mote.phaseOffset) * 2.0 * PI
            val twinkle = ((sin(angle) + 1.0) * 0.5).toFloat()
            val moteAlpha = (0.12f + 0.56f * twinkle) * safeIntensity
            val driftY = cos(angle * 0.5).toFloat() * mote.driftAmplitudeDp.dp.toPx()
            val driftX = sin(angle * 0.5).toFloat() * (mote.driftAmplitudeDp * 0.45f).dp.toPx()
            val center = Offset(
                x = w * mote.xFraction + driftX,
                y = h * mote.yFraction + driftY
            )
            val r = mote.radiusDp.dp.toPx() * (0.85f + 0.30f * twinkle)
            val baseColor = if (mote.isWarmGold) warmGoldLight else Color(0xFFD7FFF3)

            if (mote.hasSoftHalo) {
                val haloR = (r * 4.8f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            baseColor.copy(alpha = moteAlpha * 0.48f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = haloR
                    ),
                    radius = haloR,
                    center = center
                )
                // Delicate 4-point starlight cross shimmer at peak twinkle
                val flareLen = r * (2.6f + 1.4f * twinkle)
                val flareColor = baseColor.copy(alpha = moteAlpha * 0.65f)
                drawLine(
                    color = flareColor,
                    start = Offset(center.x - flareLen, center.y),
                    end = Offset(center.x + flareLen, center.y),
                    strokeWidth = sparkleStrokePx
                )
                drawLine(
                    color = flareColor,
                    start = Offset(center.x, center.y - flareLen),
                    end = Offset(center.x, center.y + flareLen),
                    strokeWidth = sparkleStrokePx
                )
            }
            drawCircle(
                color = baseColor.copy(alpha = moteAlpha),
                radius = r,
                center = center
            )
        }

        // 7. Soft subtle bottom warm rim reflection behind the primary button
        val bottomGlowRadius = (minDim * 0.55f).coerceAtLeast(1f)
        val bottomCenter = Offset(w * 0.5f, h * 0.96f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    emeraldGlow.copy(alpha = (0.09f + 0.03f * breathPhase) * safeIntensity),
                    Color.Transparent
                ),
                center = bottomCenter,
                radius = bottomGlowRadius
            ),
            radius = bottomGlowRadius,
            center = bottomCenter
        )
    }
}
