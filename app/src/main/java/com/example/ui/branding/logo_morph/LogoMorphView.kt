package com.example.ui.branding.logo_morph

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.theme.LocalAnimationLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/**
 * Checks whether the Android system "Remove animations" / Animator Duration Scale == 0
 * accessibility preference is active.
 */
fun isSystemReduceMotionEnabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}

/**
 * Computes a bold, commanding responsive logo size across phones and tablets:
 * logoSize = clamp(min(W, H) * 0.60, 188.dp, 268.dp)
 * Accounts for the 100x100 SVG viewBox artwork occupying ~65% of the canvas width.
 */
fun computeResponsiveLogoSize(availableWidth: Dp, availableHeight: Dp): Dp {
    val minSide = minOf(availableWidth.value, availableHeight.value)
    return (minSide * 0.60f).coerceIn(188f, 268f).dp
}

/**
 * Immutable snapshot driving a single frame of [LogoMorphCanvas].
 */
data class MorphRenderState(
    val fromIndex: Int,
    val toIndex: Int,
    val rawProgress: Float,
    val easedProgress: Float,
    val enableKineticBreath: Boolean = true,
    val externalScale: Float = 1f,
    val externalAlpha: Float = 1f
) {
    companion object {
        fun restingAt(
            iconIndex: Int,
            scale: Float = 1f,
            alpha: Float = 1f
        ) = MorphRenderState(
            fromIndex = iconIndex,
            toIndex = iconIndex,
            rawProgress = 0f,
            easedProgress = 0f,
            enableKineticBreath = false,
            externalScale = scale,
            externalAlpha = alpha
        )
    }
}

private fun DrawScope.createLustrousGoldBrush(
    ox: Float,
    oy: Float,
    side: Float,
    alpha: Float,
    shimmerPhase: Float,
    morphBoost: Float
): Brush {
    val a = alpha.coerceIn(0f, 1f)
    val sweep = -0.35f + shimmerPhase * 1.70f
    val gleam = (0.14f + morphBoost * 0.22f).coerceIn(0f, 0.40f)
    val ivoryPeak = Color(0xFFFFFDF6).copy(alpha = a)
    val champagneBright = Color(0xFFF6EBD1).copy(alpha = a)
    val warmGoldMid = Color(0xFFE7D4AC).copy(alpha = a)
    val deepGoldBase = Color(0xFFCDB480).copy(alpha = a)
    val specularFlash = Color(0xFFFFFFFF).copy(alpha = (a * (0.85f + gleam)).coerceAtMost(1f))

    val bandCenter = sweep.coerceIn(0.08f, 0.92f)
    val bandStart = (bandCenter - 0.16f).coerceIn(0.0f, 0.96f)
    val bandEnd = (bandCenter + 0.16f).coerceIn(bandStart + 0.02f, 1.0f)

    return Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to champagneBright,
            bandStart to warmGoldMid,
            bandCenter to if (shimmerPhase in 0.05f..0.95f) specularFlash else ivoryPeak,
            bandEnd to warmGoldMid,
            1.0f to deepGoldBase
        ),
        start = Offset(ox + side * 0.12f, oy + side * 0.08f),
        end = Offset(ox + side * 0.90f, oy + side * 0.94f)
    )
}

/**
 * Zero-allocation 3-Slot GPU-accelerated Canvas renderer for the 8-icon Ezan Vakti morph system.
 *
 * Layers (Section 4.1):
 * - Layer 1 (Slot A): Continuous primary morph layer (always active, opacity 1)
 * - Layer 2 (Slot B): Continuous secondary morph layer (always active, opacity 1)
 * - Layer 3 (Slot C): Crescent accessory layer (enters on #03->#13, exits on #13->#26)
 *
 * Defaults to flat solid fill; set [useLustrousGradient] = true for the Welcome hero emblem's
 * sculpted champagne-gold metallic luster and specular morph sheen.
 */
@Composable
fun LogoMorphCanvas(
    sequence: PathMorphEngine.PrecomputedMorphSequence,
    renderState: MorphRenderState,
    iconFillColor: Color,
    logoSize: Dp,
    modifier: Modifier = Modifier,
    useLustrousGradient: Boolean = false,
    shimmerPhase: Float = 0.28f
) {
    LogoMorphCanvasDeferred(
        sequence = sequence,
        renderStateProvider = { renderState },
        iconFillColor = iconFillColor,
        logoSize = logoSize,
        modifier = modifier,
        useLustrousGradient = useLustrousGradient,
        shimmerPhaseProvider = { shimmerPhase }
    )
}

@Composable
private fun LogoMorphCanvasDeferred(
    sequence: PathMorphEngine.PrecomputedMorphSequence,
    renderStateProvider: () -> MorphRenderState,
    iconFillColor: Color,
    logoSize: Dp,
    modifier: Modifier = Modifier,
    useLustrousGradient: Boolean = false,
    shimmerPhaseProvider: () -> Float = { 0.28f }
) {
    // Pre-allocated Path buffers (zero allocations per frame)
    val slotAPath = remember { Path() }
    val slotBPath = remember { Path() }
    val slotCPath = remember { Path() }

    Canvas(
        modifier = modifier
            .size(logoSize)
            .testTag("logo_morph_canvas")
    ) {
        val renderState = renderStateProvider()
        val shimmerPhase = shimmerPhaseProvider()
        val alpha = renderState.externalAlpha.coerceIn(0f, 1f)
        if (alpha <= 0.004f) return@Canvas

        val side = minOf(size.width, size.height)
        val unit = side / LogoPaths.VIEWBOX_SIZE
        val ox = (size.width - side) * 0.5f
        val oy = (size.height - side) * 0.5f
        val pivot = Offset(ox + 50f * unit, oy + 50f * unit)

        val isMorphing = renderState.fromIndex != renderState.toIndex
        val breath = if (renderState.enableKineticBreath && isMorphing) {
            PathMorphEngine.kineticBreathScale(renderState.rawProgress)
        } else {
            1f
        }
        val totalScale = renderState.externalScale * breath
        val fillColor = iconFillColor.copy(alpha = alpha)

        val isAtRestStart = !isMorphing || renderState.easedProgress <= 0.002f
        val isAtRestEnd = isMorphing && renderState.easedProgress >= 0.998f

        when {
            isAtRestStart -> {
                PathMorphEngine.writeAnalyticalPath(
                    segments = sequence.slotASegments[renderState.fromIndex],
                    unit = unit,
                    originX = ox,
                    originY = oy,
                    outPath = slotAPath
                )
                PathMorphEngine.writeAnalyticalPath(
                    segments = sequence.slotBSegments[renderState.fromIndex],
                    unit = unit,
                    originX = ox,
                    originY = oy,
                    outPath = slotBPath
                )
            }
            isAtRestEnd -> {
                PathMorphEngine.writeAnalyticalPath(
                    segments = sequence.slotASegments[renderState.toIndex],
                    unit = unit,
                    originX = ox,
                    originY = oy,
                    outPath = slotAPath
                )
                PathMorphEngine.writeAnalyticalPath(
                    segments = sequence.slotBSegments[renderState.toIndex],
                    unit = unit,
                    originX = ox,
                    originY = oy,
                    outPath = slotBPath
                )
            }
            else -> {
                val transition = sequence.transitionFrom(renderState.fromIndex)
                PathMorphEngine.writeInterpolatedPath(
                    fromPoints = transition.slotAFrom,
                    toPoints = transition.slotAToAligned,
                    easedProgress = renderState.easedProgress,
                    unit = unit,
                    originX = ox,
                    originY = oy,
                    outPath = slotAPath
                )
                PathMorphEngine.writeInterpolatedPath(
                    fromPoints = transition.slotBFrom,
                    toPoints = transition.slotBToAligned,
                    easedProgress = renderState.easedProgress,
                    unit = unit,
                    originX = ox,
                    originY = oy,
                    outPath = slotBPath
                )
            }
        }

        val slotC = PathMorphEngine.computeSlotCTransform(
            fromIndex = renderState.fromIndex,
            toIndex = renderState.toIndex,
            easedProgress = renderState.easedProgress
        )

        val morphPeak = if (isMorphing) sin(PI * renderState.rawProgress).toFloat().coerceIn(0f, 1f) else 0f
        val effectiveShimmer = if (isMorphing) {
            (shimmerPhase * 0.45f + renderState.easedProgress * 0.55f).coerceIn(0f, 1f)
        } else {
            shimmerPhase
        }

        scale(scale = totalScale, pivot = pivot) {
            if (useLustrousGradient) {
                // Soft warm-gold halo bloom directly echoing the morphing glyph silhouette
                val haloAlpha = (alpha * (0.11f + morphPeak * 0.09f)).coerceIn(0f, 0.25f)
                scale(scale = 1.045f + morphPeak * 0.02f, pivot = pivot) {
                    val haloColor = Color(0xFFF6E6BC).copy(alpha = haloAlpha)
                    drawPath(path = slotAPath, color = haloColor)
                    drawPath(path = slotBPath, color = haloColor)
                }

                val goldBrush = createLustrousGoldBrush(
                    ox = ox,
                    oy = oy,
                    side = side,
                    alpha = alpha,
                    shimmerPhase = effectiveShimmer,
                    morphBoost = morphPeak
                )
                drawPath(path = slotAPath, brush = goldBrush)
                drawPath(path = slotBPath, brush = goldBrush)
            } else {
                drawPath(path = slotAPath, color = fillColor)
                drawPath(path = slotBPath, color = fillColor)
            }

            if (slotC.isVisible) {
                PathMorphEngine.writeAnalyticalPath(
                    segments = sequence.slotCSegmentsForCore,
                    unit = unit,
                    originX = ox,
                    originY = oy,
                    outPath = slotCPath
                )
                scale(scale = slotC.scale, pivot = pivot) {
                    rotate(degrees = slotC.rotationDegrees, pivot = pivot) {
                        val cAlpha = (alpha * slotC.alpha).coerceIn(0f, 1f)
                        if (useLustrousGradient) {
                            val cBrush = createLustrousGoldBrush(
                                ox = ox,
                                oy = oy,
                                side = side,
                                alpha = cAlpha,
                                shimmerPhase = effectiveShimmer,
                                morphBoost = morphPeak
                            )
                            drawPath(path = slotCPath, brush = cBrush)
                        } else {
                            drawPath(
                                path = slotCPath,
                                color = iconFillColor.copy(alpha = cAlpha)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Official #26 Minare & Çeyrek Kubbe mark (Section 2.1 Step 8).
 * Used for Mode C (Cold Launch), Reduce Motion fallback, and static brand marks.
 */
@Composable
fun OfficialMinaretDomeMark(
    logoSize: Dp,
    iconFillColor: Color,
    modifier: Modifier = Modifier,
    scaleFactor: Float = 1f,
    alpha: Float = 1f,
    useLustrousGradient: Boolean = false
) {
    val segmentsA = remember {
        PathMorphEngine.parseSvgPath(
            LogoPaths.STEP_8_OFFICIAL_LOGO.slotAPathData,
            LogoPaths.STEP_8_OFFICIAL_LOGO.opticalDx,
            LogoPaths.STEP_8_OFFICIAL_LOGO.opticalDy
        )
    }
    val segmentsB = remember {
        PathMorphEngine.parseSvgPath(
            LogoPaths.STEP_8_OFFICIAL_LOGO.slotBPathData,
            LogoPaths.STEP_8_OFFICIAL_LOGO.opticalDx,
            LogoPaths.STEP_8_OFFICIAL_LOGO.opticalDy
        )
    }
    val pathA = remember { Path() }
    val pathB = remember { Path() }

    Canvas(
        modifier = modifier
            .size(logoSize)
            .testTag("official_logo_26_mark")
    ) {
        val clampedAlpha = alpha.coerceIn(0f, 1f)
        if (clampedAlpha <= 0.004f) return@Canvas
        val side = minOf(size.width, size.height)
        val unit = side / LogoPaths.VIEWBOX_SIZE
        val ox = (size.width - side) * 0.5f
        val oy = (size.height - side) * 0.5f
        val pivot = Offset(ox + 50f * unit, oy + 50f * unit)
        val renderColor = iconFillColor.copy(alpha = clampedAlpha)

        PathMorphEngine.writeAnalyticalPath(segmentsA, unit, ox, oy, pathA)
        PathMorphEngine.writeAnalyticalPath(segmentsB, unit, ox, oy, pathB)

        scale(scale = scaleFactor, pivot = pivot) {
            if (useLustrousGradient) {
                val goldBrush = createLustrousGoldBrush(
                    ox = ox,
                    oy = oy,
                    side = side,
                    alpha = clampedAlpha,
                    shimmerPhase = 0.34f,
                    morphBoost = 0f
                )
                drawPath(path = pathA, brush = goldBrush)
                drawPath(path = pathB, brush = goldBrush)
            } else {
                drawPath(path = pathA, color = renderColor)
                drawPath(path = pathB, color = renderColor)
            }
        }
    }
}

/**
 * Mode A — Ambient Welcome Loop (Section 5.1).
 *
 * Silky, luminous continuous 8-icon morph loop (#09 -> #27 -> #16 -> #01 -> #29 -> #03 -> #13 -> #26 -> #09):
 * - Intermediate hold: 900ms (responsive, fluid rhythm)
 * - Standard morph: 860ms silk glide (cubic-bezier(0.65, 0, 0.35, 1))
 * - #13 -> #26 reveal morph: 900ms (cubic-bezier(0.22, 1, 0.36, 1))
 * - #26 Hero Hold: 2150ms (brand imprint)
 * - #26 -> #09 wrap-around bridge: 920ms (cubic-bezier(0.65, 0, 0.35, 1))
 *
 * Lifecycle & Performance Guarantees:
 * - Pre-computes resampled points on Dispatchers.Default (zero main-thread jank).
 * - Automatically pauses via repeatOnLifecycle(Lifecycle.State.RESUMED) when backgrounded.
 * - Automatically adapts sample count to N=32 if first 3 frames average > 32ms.
 * - Honors Reduce Motion: static #26 mark when motion disabled.
 */
@Composable
fun WelcomeLogoMorphLoop(
    logoSize: Dp,
    iconFillColor: Color,
    isHighResDisplay: Boolean = false,
    modifier: Modifier = Modifier,
    useLustrousGradient: Boolean = false
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val animLevel = LocalAnimationLevel.current

    val systemReduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val disableMorph = systemReduceMotion || !animLevel.allowsMotion
    val reducedCrossfadeOnly = !disableMorph && !animLevel.allowsRichMotion

    if (disableMorph) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            OfficialMinaretDomeMark(
                logoSize = logoSize,
                iconFillColor = iconFillColor,
                useLustrousGradient = useLustrousGradient
            )
        }
        return
    }

    val preferredSamples = if (isHighResDisplay) {
        PathMorphEngine.HIGH_RES_SAMPLE_COUNT
    } else {
        PathMorphEngine.DEFAULT_SAMPLE_COUNT
    }
    var activeSampleCount by remember(preferredSamples) { mutableIntStateOf(preferredSamples) }
    var sequence by remember { mutableStateOf<PathMorphEngine.PrecomputedMorphSequence?>(null) }

    // Offload geometry pre-processing to Dispatchers.Default
    LaunchedEffect(activeSampleCount) {
        sequence = withContext(Dispatchers.Default) {
            PathMorphEngine.getOrCreateSequence(activeSampleCount)
        }
    }

    // Adaptive FPS guard: measure first 3 rendered frames; drop to N=32 if avg > 32ms
    LaunchedEffect(preferredSamples) {
        var prevNanos = 0L
        var totalDeltaMs = 0.0
        var measuredFrames = 0
        while (measuredFrames < 3 && isActive) {
            val frameNanos = withFrameNanos { it }
            if (prevNanos != 0L) {
                totalDeltaMs += (frameNanos - prevNanos) / 1_000_000.0
                measuredFrames++
            }
            prevNanos = frameNanos
        }
        if (measuredFrames == 3 && (totalDeltaMs / 3.0) > 32.0) {
            activeSampleCount = PathMorphEngine.LOW_END_SAMPLE_COUNT
        }
    }

    val isLightweight = com.example.ui.theme.LocalLightweightMode.current
    LaunchedEffect(isLightweight) {
        if (isLightweight) {
            activeSampleCount = PathMorphEngine.LOW_END_SAMPLE_COUNT
        }
    }

    val floatOffsetState: androidx.compose.runtime.State<Float>?
    val shimmerPhaseState: androidx.compose.runtime.State<Float>?
    if (useLustrousGradient && !reducedCrossfadeOnly && !isLightweight) {
        val ambient = rememberInfiniteTransition(label = "welcome_logo_luxury")
        floatOffsetState = ambient.animateFloat(
            initialValue = -3.2f,
            targetValue = 3.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "logo_levitation"
        )
        shimmerPhaseState = ambient.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "logo_sheen"
        )
    } else {
        floatOffsetState = null
        shimmerPhaseState = null
    }

    // State driven exclusively inside coroutine loop
    var fromIndex by remember { mutableIntStateOf(LogoPaths.INDEX_OFFICIAL_LOGO) }
    var toIndex by remember { mutableIntStateOf(LogoPaths.INDEX_OFFICIAL_LOGO) }
    var activeEasing by remember { mutableStateOf<Easing>(PathMorphEngine.StandardMorphEasing) }
    val rawProgress = remember { Animatable(0f) }
    val crossfadeAlpha = remember { Animatable(1f) }

    LaunchedEffect(lifecycleOwner, reducedCrossfadeOnly) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (reducedCrossfadeOnly) {
                var idx = LogoPaths.INDEX_OFFICIAL_LOGO
                fromIndex = idx
                toIndex = idx
                rawProgress.snapTo(0f)
                crossfadeAlpha.snapTo(1f)
                while (isActive) {
                    delay(2600L)
                    crossfadeAlpha.animateTo(0f, tween(180, easing = FastOutSlowInEasing))
                    idx = (idx + 1) % LogoPaths.orderedSequence.size
                    fromIndex = idx
                    toIndex = idx
                    crossfadeAlpha.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
                }
            } else {
                // Start briefly on #26 official mark for instant brand clarity, then flow smoothly
                var currentIdx = fromIndex
                var isFirstCycle = true
                while (isActive) {
                    val holdMs = when {
                        isFirstCycle -> 850L
                        currentIdx == LogoPaths.INDEX_OFFICIAL_LOGO -> 2150L
                        else -> 900L
                    }
                    isFirstCycle = false
                    fromIndex = currentIdx
                    toIndex = currentIdx
                    rawProgress.snapTo(0f)
                    delay(holdMs)

                    val nextIdx = (currentIdx + 1) % LogoPaths.orderedSequence.size
                    val isFinalReveal = currentIdx == LogoPaths.INDEX_HILAL_CORE && nextIdx == LogoPaths.INDEX_OFFICIAL_LOGO
                    val isWrapBridge = currentIdx == LogoPaths.INDEX_OFFICIAL_LOGO && nextIdx == LogoPaths.INDEX_MIHRAP
                    val morphMs = when {
                        isFinalReveal -> 900
                        isWrapBridge -> 920
                        else -> 860
                    }

                    activeEasing = if (isFinalReveal) {
                        PathMorphEngine.FinalSealEasing
                    } else {
                        PathMorphEngine.StandardMorphEasing
                    }
                    fromIndex = currentIdx
                    toIndex = nextIdx
                    rawProgress.snapTo(0f)
                    rawProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = morphMs, easing = LinearEasing)
                    )
                    currentIdx = nextIdx
                }
            }
        }
    }

    val loadedSeq = sequence
    Box(
        modifier = modifier.graphicsLayer {
            translationY = (floatOffsetState?.value ?: 0f).dp.toPx()
        },
        contentAlignment = Alignment.Center
    ) {
        if (loadedSeq != null) {
            LogoMorphCanvasDeferred(
                sequence = loadedSeq,
                renderStateProvider = {
                    val raw = rawProgress.value
                    val eased = if (fromIndex == toIndex) 0f else activeEasing.transform(raw)
                    MorphRenderState(
                        fromIndex = fromIndex,
                        toIndex = toIndex,
                        rawProgress = raw,
                        easedProgress = eased,
                        enableKineticBreath = !reducedCrossfadeOnly,
                        externalAlpha = crossfadeAlpha.value
                    )
                },
                iconFillColor = iconFillColor,
                logoSize = logoSize,
                useLustrousGradient = useLustrousGradient,
                shimmerPhaseProvider = { shimmerPhaseState?.value ?: 0.32f }
            )
        } else {
            // Instant first-frame fallback while Dispatchers.Default prepares 64-pt cache (< 2ms)
            OfficialMinaretDomeMark(
                logoSize = logoSize,
                iconFillColor = iconFillColor,
                useLustrousGradient = useLustrousGradient
            )
        }
    }
}
