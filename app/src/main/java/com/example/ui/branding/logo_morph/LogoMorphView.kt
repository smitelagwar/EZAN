package com.example.ui.branding.logo_morph

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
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

/**
 * Zero-allocation 3-Slot GPU-accelerated Canvas renderer for the 8-icon Ezan Vakti morph system.
 *
 * Layers (Section 4.1):
 * - Layer 1 (Slot A): Continuous primary morph layer (always active, opacity 1)
 * - Layer 2 (Slot B): Continuous secondary morph layer (always active, opacity 1)
 * - Layer 3 (Slot C): Crescent accessory layer (enters on #03->#13, exits on #13->#26)
 *
 * Strictly flat solid fill: zero shadows, zero blur, zero strokes, zero gradients.
 */
@Composable
fun LogoMorphCanvas(
    sequence: PathMorphEngine.PrecomputedMorphSequence,
    renderState: MorphRenderState,
    iconFillColor: Color,
    logoSize: Dp,
    modifier: Modifier = Modifier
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
        val alpha = renderState.externalAlpha.coerceIn(0f, 1f)
        if (alpha <= 0.004f) return@Canvas

        val side = minOf(size.width, size.height)
        val unit = side / LogoPaths.VIEWBOX_SIZE
        val ox = (size.width - side) * 0.5f
        val oy = (size.height - side) * 0.5f
        val pivot = Offset(ox + 50f * unit, oy + 50f * unit)

        val breath = if (renderState.enableKineticBreath && renderState.fromIndex != renderState.toIndex) {
            PathMorphEngine.kineticBreathScale(renderState.rawProgress)
        } else {
            1f
        }
        val totalScale = renderState.externalScale * breath
        val fillColor = iconFillColor.copy(alpha = alpha)

        val isAtRestStart = renderState.fromIndex == renderState.toIndex || renderState.easedProgress <= 0.002f
        val isAtRestEnd = renderState.fromIndex != renderState.toIndex && renderState.easedProgress >= 0.998f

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

        scale(scale = totalScale, pivot = pivot) {
            drawPath(path = slotAPath, color = fillColor)
            drawPath(path = slotBPath, color = fillColor)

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
                        drawPath(
                            path = slotCPath,
                            color = iconFillColor.copy(alpha = (alpha * slotC.alpha).coerceIn(0f, 1f))
                        )
                    }
                }
            }
        }
    }
}

/**
 * Pure flat-fill Official #26 Minare & Çeyrek Kubbe mark (Section 2.1 Step 8).
 * Used for Mode C (Cold Launch), Reduce Motion fallback, and static brand marks.
 */
@Composable
fun OfficialMinaretDomeMark(
    logoSize: Dp,
    iconFillColor: Color,
    modifier: Modifier = Modifier,
    scaleFactor: Float = 1f,
    alpha: Float = 1f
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
            drawPath(path = pathA, color = renderColor)
            drawPath(path = pathB, color = renderColor)
        }
    }
}

/**
 * Mode A — Ambient Welcome Loop (Section 5.1).
 *
 * Calm, meditative, continuous 8-icon loop (#09 -> #27 -> #16 -> #01 -> #29 -> #03 -> #13 -> #26 -> #09):
 * - Intermediate hold: 1400ms
 * - Standard morph: 750ms (cubic-bezier(0.65, 0, 0.35, 1))
 * - #13 -> #26 reveal morph: 750ms (cubic-bezier(0.22, 1, 0.36, 1))
 * - #26 Hero Hold: 2600ms (brand imprint)
 * - #26 -> #09 wrap-around bridge: 850ms (cubic-bezier(0.65, 0, 0.35, 1))
 *
 * Lifecycle & Performance Guarantees:
 * - Pre-computes resampled points on Dispatchers.Default (zero main-thread jank).
 * - Automatically pauses via repeatOnLifecycle(Lifecycle.State.RESUMED) when backgrounded (Problem 11).
 * - Automatically adapts sample count to N=32 if first 3 frames average > 32ms (Problem 12).
 * - Honors Reduce Motion (Problem 9): static #26 mark when motion disabled.
 */
@Composable
fun WelcomeLogoMorphLoop(
    logoSize: Dp,
    iconFillColor: Color,
    isHighResDisplay: Boolean = false,
    modifier: Modifier = Modifier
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
                iconFillColor = iconFillColor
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

    // Offload geometry pre-processing to Dispatchers.Default (Problem 4)
    LaunchedEffect(activeSampleCount) {
        sequence = withContext(Dispatchers.Default) {
            PathMorphEngine.getOrCreateSequence(activeSampleCount)
        }
    }

    // Adaptive FPS guard (Problem 12): measure first 3 rendered frames; drop to N=32 if avg > 32ms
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

    // State driven exclusively inside coroutine loop
    var fromIndex by remember { mutableIntStateOf(LogoPaths.INDEX_MIHRAP) }
    var toIndex by remember { mutableIntStateOf(LogoPaths.INDEX_MIHRAP) }
    var activeEasing by remember { mutableStateOf<Easing>(PathMorphEngine.StandardMorphEasing) }
    val rawProgress = remember { Animatable(0f) }
    val crossfadeAlpha = remember { Animatable(1f) }

    LaunchedEffect(lifecycleOwner, reducedCrossfadeOnly) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (reducedCrossfadeOnly) {
                // Problem 9: Reduced motion gentle cross-fade every 3s
                var idx = LogoPaths.INDEX_OFFICIAL_LOGO
                fromIndex = idx
                toIndex = idx
                rawProgress.snapTo(0f)
                crossfadeAlpha.snapTo(1f)
                while (isActive) {
                    delay(3000L)
                    crossfadeAlpha.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                    idx = (idx + 1) % LogoPaths.orderedSequence.size
                    fromIndex = idx
                    toIndex = idx
                    crossfadeAlpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
                }
            } else {
                // Mode A continuous meditative morph loop
                var currentIdx = fromIndex
                while (isActive) {
                    val holdMs = if (currentIdx == LogoPaths.INDEX_OFFICIAL_LOGO) 2600L else 1400L
                    fromIndex = currentIdx
                    toIndex = currentIdx
                    rawProgress.snapTo(0f)
                    delay(holdMs)

                    val nextIdx = (currentIdx + 1) % LogoPaths.orderedSequence.size
                    val isFinalReveal = currentIdx == LogoPaths.INDEX_HILAL_CORE && nextIdx == LogoPaths.INDEX_OFFICIAL_LOGO
                    val isWrapBridge = currentIdx == LogoPaths.INDEX_OFFICIAL_LOGO && nextIdx == LogoPaths.INDEX_MIHRAP
                    val morphMs = if (isWrapBridge) 850 else 750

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
                        animationSpec = tween(durationMillis = morphMs, easing = androidx.compose.animation.core.LinearEasing)
                    )
                    currentIdx = nextIdx
                }
            }
        }
    }

    val loadedSeq = sequence
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (loadedSeq != null) {
            val raw = rawProgress.value
            val eased = if (fromIndex == toIndex) 0f else activeEasing.transform(raw)
            LogoMorphCanvas(
                sequence = loadedSeq,
                renderState = MorphRenderState(
                    fromIndex = fromIndex,
                    toIndex = toIndex,
                    rawProgress = raw,
                    easedProgress = eased,
                    enableKineticBreath = !reducedCrossfadeOnly,
                    externalAlpha = crossfadeAlpha.value
                ),
                iconFillColor = iconFillColor,
                logoSize = logoSize
            )
        } else {
            // Instant first-frame fallback while Dispatchers.Default prepares 64-pt cache (< 2ms)
            OfficialMinaretDomeMark(
                logoSize = logoSize,
                iconFillColor = iconFillColor
            )
        }
    }
}
