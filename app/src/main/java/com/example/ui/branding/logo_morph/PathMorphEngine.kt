package com.example.ui.branding.logo_morph

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Path
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure Kotlin 3-Layer Uniform Arc-Length Resampling Morphing Engine.
 *
 * Implements the 4-stage mathematical pre-processing pipeline (Section 4.2):
 * 1. Exact SVG path parsing (M, L, H, V, C, Z) + Uniform Arc-Length Resampling (N = 64 / 96 / 32)
 *    with per-icon optical center offsets (dx, dy) baked into every sample point.
 * 2. Clockwise (CW) Winding Order Normalization via Shoelace Signed Area Formula (A > 0 in screen coords).
 * 3. Cyclic Phase Alignment (arg min squared distance over all cyclic rotations k in 0..N-1).
 * 4. Zero-allocation frame-by-frame interpolation using flat interleaved FloatArrays [x0, y0, x1, y1, ...]
 *    and Path.rewind() reuse, plus exact analytical Path rendering at rest frames (t = 0 or t = 1).
 */
object PathMorphEngine {

    const val DEFAULT_SAMPLE_COUNT = 64
    const val HIGH_RES_SAMPLE_COUNT = 96
    const val LOW_END_SAMPLE_COUNT = 32

    /** Standard smooth architectural morph easing: cubic-bezier(0.65, 0, 0.35, 1). */
    val StandardMorphEasing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

    /** Grand Finale (#13 -> #26) dignified deceleration easing: cubic-bezier(0.22, 1, 0.36, 1). */
    val FinalSealEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    /** Architectural curtain pull-up easing: cubic-bezier(0.76, 0, 0.24, 1). */
    val CurtainRevealEasing = CubicBezierEasing(0.76f, 0f, 0.24f, 1f)

    private const val CUBIC_LUT_SUBDIVISIONS = 48

    private val sequenceCache = ConcurrentHashMap<Int, PrecomputedMorphSequence>()

    /**
     * Exact analytical SVG command parsed from path data (with optical offset baked in).
     */
    sealed interface SvgSegment {
        data class MoveTo(val x: Float, val y: Float) : SvgSegment
        data class LineTo(val x: Float, val y: Float) : SvgSegment
        data class CubicTo(
            val x1: Float,
            val y1: Float,
            val x2: Float,
            val y2: Float,
            val x3: Float,
            val y3: Float
        ) : SvgSegment
        data object Close : SvgSegment
    }

    /**
     * Pre-aligned transition data between icon[fromIndex] and icon[toIndex].
     * Flat FloatArrays have length 2 * sampleCount: [x0, y0, x1, y1, ...].
     */
    class AlignedTransition(
        val fromIndex: Int,
        val toIndex: Int,
        val slotAFrom: FloatArray,
        val slotAToAligned: FloatArray,
        val slotBFrom: FloatArray,
        val slotBToAligned: FloatArray,
        val slotARotationShift: Int,
        val slotBRotationShift: Int
    )

    /**
     * Precomputed, immutable dataset for a given sample resolution [sampleCount].
     * Computed once off the main thread and cached for the lifetime of the process.
     */
    class PrecomputedMorphSequence(
        val sampleCount: Int,
        val slotASegments: List<List<SvgSegment>>,
        val slotBSegments: List<List<SvgSegment>>,
        val slotCSegmentsForCore: List<SvgSegment>,
        val canonicalSlotAPoints: List<FloatArray>,
        val canonicalSlotBPoints: List<FloatArray>,
        val canonicalSlotCPointsForCore: FloatArray,
        /** Indexed by transitionIndex: 0=(#09->#27), ..., 6=(#13->#26), 7=(#26->#09). */
        val transitions: List<AlignedTransition>
    ) {
        fun transitionFrom(fromIndex: Int): AlignedTransition = transitions[fromIndex]
    }

    /**
     * Slot C (Crescent accessory layer) transform parameters for a given frame.
     */
    data class SlotCTransform(
        val alpha: Float,
        val scale: Float,
        val rotationDegrees: Float
    ) {
        val isVisible: Boolean get() = alpha > 0.004f

        companion object {
            val Hidden = SlotCTransform(alpha = 0f, scale = 1f, rotationDegrees = 0f)
            val Resting = SlotCTransform(alpha = 1f, scale = 1f, rotationDegrees = 0f)
        }
    }

    /**
     * Returns cached [PrecomputedMorphSequence] for [sampleCount], building it if needed.
     * Safe to invoke from Dispatchers.Default during initialization.
     */
    fun getOrCreateSequence(sampleCount: Int = DEFAULT_SAMPLE_COUNT): PrecomputedMorphSequence {
        return sequenceCache.getOrPut(sampleCount) { buildSequence(sampleCount) }
    }

    internal fun buildSequence(sampleCount: Int): PrecomputedMorphSequence {
        val specs = LogoPaths.orderedSequence
        val slotASegs = specs.map { parseSvgPath(it.slotAPathData, it.opticalDx, it.opticalDy) }
        val slotBSegs = specs.map { parseSvgPath(it.slotBPathData, it.opticalDx, it.opticalDy) }
        val coreSpec = LogoPaths.STEP_7_HILAL_KUBBE_CORE
        val slotCSegs = parseSvgPath(coreSpec.slotCPathData.orEmpty(), coreSpec.opticalDx, coreSpec.opticalDy)

        val slotAPts = slotASegs.map { normalizeClockwise(resampleUniformArcLength(it, sampleCount)) }
        val slotBPts = slotBSegs.map { normalizeClockwise(resampleUniformArcLength(it, sampleCount)) }
        val slotCPts = normalizeClockwise(resampleUniformArcLength(slotCSegs, sampleCount))

        val transitions = List(specs.size) { fromIdx ->
            val toIdx = (fromIdx + 1) % specs.size
            val shiftA = findOptimalCyclicShift(slotAPts[fromIdx], slotAPts[toIdx])
            val shiftB = findOptimalCyclicShift(slotBPts[fromIdx], slotBPts[toIdx])
            AlignedTransition(
                fromIndex = fromIdx,
                toIndex = toIdx,
                slotAFrom = slotAPts[fromIdx],
                slotAToAligned = rotatePointsLeft(slotAPts[toIdx], shiftA),
                slotBFrom = slotBPts[fromIdx],
                slotBToAligned = rotatePointsLeft(slotBPts[toIdx], shiftB),
                slotARotationShift = shiftA,
                slotBRotationShift = shiftB
            )
        }

        return PrecomputedMorphSequence(
            sampleCount = sampleCount,
            slotASegments = slotASegs,
            slotBSegments = slotBSegs,
            slotCSegmentsForCore = slotCSegs,
            canonicalSlotAPoints = slotAPts,
            canonicalSlotBPoints = slotBPts,
            canonicalSlotCPointsForCore = slotCPts,
            transitions = transitions
        )
    }

    /**
     * Subtle Kinetic Breath scale curve during morphs (Section 4.3):
     * scale(t) = 1 - 0.035 * sin(PI * t)
     */
    fun kineticBreathScale(rawProgress: Float): Float {
        val t = rawProgress.coerceIn(0f, 1f)
        if (t <= 0.0001f || t >= 0.9999f) return 1f
        return 1f - 0.035f * sin(PI * t.toDouble()).toFloat()
    }

    /**
     * Computes Slot C (Outer Crescent) transform for any (fromIndex, toIndex, easedProgress) state.
     * - #03 -> #13 (5 -> 6): Entrance: scale 0.86 -> 1.0, rotate -14° -> 0°, opacity 0 -> 1
     * - Hold on #13 (6 -> 6): scale 1.0, rotate 0°, opacity 1
     * - #13 -> #26 (6 -> 7): Grand Finale Exit: scale 1.0 -> 1.24, rotate 0° -> -18°, opacity 1 -> 0
     * - All other states: Hidden (opacity 0)
     */
    fun computeSlotCTransform(
        fromIndex: Int,
        toIndex: Int,
        easedProgress: Float
    ): SlotCTransform {
        val u = easedProgress.coerceIn(0f, 1f)
        return when {
            fromIndex == LogoPaths.INDEX_HILAL_CORE && toIndex == LogoPaths.INDEX_HILAL_CORE -> {
                SlotCTransform.Resting
            }
            fromIndex == LogoPaths.INDEX_YUKSELEN_MINARE && toIndex == LogoPaths.INDEX_HILAL_CORE -> {
                SlotCTransform(
                    alpha = u,
                    scale = 0.86f + (1.0f - 0.86f) * u,
                    rotationDegrees = -14f * (1f - u)
                )
            }
            fromIndex == LogoPaths.INDEX_HILAL_CORE && toIndex == LogoPaths.INDEX_OFFICIAL_LOGO -> {
                SlotCTransform(
                    alpha = (1f - u * 1.12f).coerceIn(0f, 1f),
                    scale = 1.0f + (1.24f - 1.0f) * u,
                    rotationDegrees = -18f * u
                )
            }
            else -> SlotCTransform.Hidden
        }
    }

    /**
     * Zero-allocation writing of an exact analytical SVG contour into [outPath].
     * Used at rest frames (t = 0 or t = 1) and for Slot C so corners and curves are razor-sharp.
     */
    fun writeAnalyticalPath(
        segments: List<SvgSegment>,
        unit: Float,
        originX: Float,
        originY: Float,
        outPath: Path
    ) {
        outPath.rewind()
        for (i in segments.indices) {
            when (val seg = segments[i]) {
                is SvgSegment.MoveTo -> outPath.moveTo(originX + seg.x * unit, originY + seg.y * unit)
                is SvgSegment.LineTo -> outPath.lineTo(originX + seg.x * unit, originY + seg.y * unit)
                is SvgSegment.CubicTo -> outPath.cubicTo(
                    originX + seg.x1 * unit, originY + seg.y1 * unit,
                    originX + seg.x2 * unit, originY + seg.y2 * unit,
                    originX + seg.x3 * unit, originY + seg.y3 * unit
                )
                SvgSegment.Close -> outPath.close()
            }
        }
    }

    /**
     * Zero-allocation linear interpolation between two pre-aligned closed polygons into [outPath].
     */
    fun writeInterpolatedPath(
        fromPoints: FloatArray,
        toPoints: FloatArray,
        easedProgress: Float,
        unit: Float,
        originX: Float,
        originY: Float,
        outPath: Path
    ) {
        outPath.rewind()
        val count = fromPoints.size / 2
        if (count == 0) return
        val u = easedProgress.coerceIn(0f, 1f)
        val invU = 1f - u

        val x0 = invU * fromPoints[0] + u * toPoints[0]
        val y0 = invU * fromPoints[1] + u * toPoints[1]
        outPath.moveTo(originX + x0 * unit, originY + y0 * unit)

        var idx = 2
        while (idx < fromPoints.size) {
            val x = invU * fromPoints[idx] + u * toPoints[idx]
            val y = invU * fromPoints[idx + 1] + u * toPoints[idx + 1]
            outPath.lineTo(originX + x * unit, originY + y * unit)
            idx += 2
        }
        outPath.close()
    }

    // -------------------------------------------------------------------------
    // Stage 1: Exact SVG Parser (M, L, H, V, C, Z) + Uniform Arc-Length Sampler
    // -------------------------------------------------------------------------

    fun parseSvgPath(pathData: String, offsetDx: Float = 0f, offsetDy: Float = 0f): List<SvgSegment> {
        val tokens = tokenizeSvgPath(pathData)
        val segments = ArrayList<SvgSegment>(16)
        var i = 0
        var curX = 0f
        var curY = 0f
        var startX = 0f
        var startY = 0f
        var activeCmd = ' '

        fun nextFloatOrNull(): Float? {
            if (i >= tokens.size) return null
            val v = tokens[i].toFloatOrNull() ?: return null
            i++
            return if (v.isFinite()) v else null
        }

        while (i < tokens.size) {
            val tok = tokens[i]
            if (tok.length == 1 && tok[0].isLetter()) {
                activeCmd = tok[0]
                i++
                if (activeCmd == 'Z' || activeCmd == 'z') {
                    segments.add(SvgSegment.Close)
                    curX = startX
                    curY = startY
                }
                continue
            }

            when (activeCmd) {
                'M' -> {
                    val x = nextFloatOrNull() ?: break
                    val y = nextFloatOrNull() ?: break
                    curX = x
                    curY = y
                    startX = x
                    startY = y
                    segments.add(SvgSegment.MoveTo(x + offsetDx, y + offsetDy))
                    activeCmd = 'L'
                }
                'L' -> {
                    val x = nextFloatOrNull() ?: break
                    val y = nextFloatOrNull() ?: break
                    curX = x
                    curY = y
                    segments.add(SvgSegment.LineTo(x + offsetDx, y + offsetDy))
                }
                'H' -> {
                    val x = nextFloatOrNull() ?: break
                    curX = x
                    segments.add(SvgSegment.LineTo(x + offsetDx, curY + offsetDy))
                }
                'V' -> {
                    val y = nextFloatOrNull() ?: break
                    curY = y
                    segments.add(SvgSegment.LineTo(curX + offsetDx, y + offsetDy))
                }
                'C' -> {
                    val x1 = nextFloatOrNull() ?: break
                    val y1 = nextFloatOrNull() ?: break
                    val x2 = nextFloatOrNull() ?: break
                    val y2 = nextFloatOrNull() ?: break
                    val x3 = nextFloatOrNull() ?: break
                    val y3 = nextFloatOrNull() ?: break
                    curX = x3
                    curY = y3
                    segments.add(
                        SvgSegment.CubicTo(
                            x1 + offsetDx, y1 + offsetDy,
                            x2 + offsetDx, y2 + offsetDy,
                            x3 + offsetDx, y3 + offsetDy
                        )
                    )
                }
                else -> i++
            }
        }
        return segments
    }

    private fun tokenizeSvgPath(d: String): List<String> {
        val result = ArrayList<String>(32)
        val n = d.length
        var i = 0
        while (i < n) {
            val c = d[i]
            when {
                c.isWhitespace() || c == ',' -> i++
                c.isLetter() -> {
                    result.add(c.toString())
                    i++
                }
                else -> {
                    val start = i
                    if (c == '-' || c == '+') i++
                    var seenDot = false
                    while (i < n) {
                        val ch = d[i]
                        if (ch.isDigit()) {
                            i++
                        } else if (ch == '.' && !seenDot) {
                            seenDot = true
                            i++
                        } else {
                            break
                        }
                    }
                    result.add(d.substring(start, i))
                }
            }
        }
        return result
    }

    /**
     * Flattens analytical segments into a high-resolution polyline LUT, then resamples
     * exactly [sampleCount] vertices at strictly uniform arc-length intervals s_i = (i / N) * L.
     */
    fun resampleUniformArcLength(segments: List<SvgSegment>, sampleCount: Int): FloatArray {
        val polyX = ArrayList<Float>(512)
        val polyY = ArrayList<Float>(512)

        var curX = 0f
        var curY = 0f
        var startX = 0f
        var startY = 0f

        fun appendPoint(x: Float, y: Float) {
            if (polyX.isEmpty() || hypot((x - polyX.last()).toDouble(), (y - polyY.last()).toDouble()) > 1e-5) {
                polyX.add(x)
                polyY.add(y)
            }
        }

        for (seg in segments) {
            when (seg) {
                is SvgSegment.MoveTo -> {
                    curX = seg.x
                    curY = seg.y
                    startX = seg.x
                    startY = seg.y
                    appendPoint(curX, curY)
                }
                is SvgSegment.LineTo -> {
                    curX = seg.x
                    curY = seg.y
                    appendPoint(curX, curY)
                }
                is SvgSegment.CubicTo -> {
                    val x0 = curX
                    val y0 = curY
                    for (step in 1..CUBIC_LUT_SUBDIVISIONS) {
                        val t = step.toFloat() / CUBIC_LUT_SUBDIVISIONS
                        val inv = 1f - t
                        val inv2 = inv * inv
                        val t2 = t * t
                        val px = inv2 * inv * x0 + 3f * inv2 * t * seg.x1 + 3f * inv * t2 * seg.x2 + t2 * t * seg.x3
                        val py = inv2 * inv * y0 + 3f * inv2 * t * seg.y1 + 3f * inv * t2 * seg.y2 + t2 * t * seg.y3
                        appendPoint(px, py)
                    }
                    curX = seg.x3
                    curY = seg.y3
                }
                SvgSegment.Close -> {
                    appendPoint(startX, startY)
                    curX = startX
                    curY = startY
                }
            }
        }

        // Guarantee closed contour for arc-length integration
        if (polyX.size >= 2) {
            val dx = polyX.last() - polyX.first()
            val dy = polyY.last() - polyY.first()
            if (hypot(dx.toDouble(), dy.toDouble()) > 1e-5) {
                polyX.add(polyX.first())
                polyY.add(polyY.first())
            }
        }

        val polyCount = polyX.size
        val cumLen = FloatArray(polyCount)
        var totalLen = 0f
        for (idx in 1 until polyCount) {
            totalLen += hypot(
                (polyX[idx] - polyX[idx - 1]).toDouble(),
                (polyY[idx] - polyY[idx - 1]).toDouble()
            ).toFloat()
            cumLen[idx] = totalLen
        }

        val out = FloatArray(sampleCount * 2)
        if (totalLen <= 1e-5f || polyCount < 2) {
            val fx = polyX.firstOrNull() ?: 50f
            val fy = polyY.firstOrNull() ?: 50f
            for (k in 0 until sampleCount) {
                out[k * 2] = fx
                out[k * 2 + 1] = fy
            }
            return out
        }

        var segIdx = 0
        for (k in 0 until sampleCount) {
            val targetDist = (k.toFloat() / sampleCount.toFloat()) * totalLen
            while (segIdx < polyCount - 2 && cumLen[segIdx + 1] < targetDist) {
                segIdx++
            }
            val d0 = cumLen[segIdx]
            val d1 = cumLen[segIdx + 1]
            val frac = if (d1 > d0) ((targetDist - d0) / (d1 - d0)).coerceIn(0f, 1f) else 0f
            out[k * 2] = polyX[segIdx] + (polyX[segIdx + 1] - polyX[segIdx]) * frac
            out[k * 2 + 1] = polyY[segIdx] + (polyY[segIdx + 1] - polyY[segIdx]) * frac
        }
        return out
    }

    // -------------------------------------------------------------------------
    // Stage 2: Shoelace Signed Area & Clockwise (CW) Winding Normalization
    // -------------------------------------------------------------------------

    /**
     * Computes signed polygon area via Shoelace formula.
     * In screen coordinates (y increases downward), positive area => Clockwise (CW).
     */
    fun computeSignedArea(points: FloatArray): Float {
        val n = points.size / 2
        if (n < 3) return 0f
        var sum = 0.0
        for (i in 0 until n) {
            val next = (i + 1) % n
            val xi = points[i * 2].toDouble()
            val yi = points[i * 2 + 1].toDouble()
            val xNext = points[next * 2].toDouble()
            val yNext = points[next * 2 + 1].toDouble()
            sum += xi * yNext - xNext * yi
        }
        return (sum * 0.5).toFloat()
    }

    /**
     * Enforces Clockwise (CW) orientation (signed area > 0 in screen coords).
     */
    fun normalizeClockwise(points: FloatArray): FloatArray {
        if (computeSignedArea(points) >= 0f) return points
        val n = points.size / 2
        val reversed = FloatArray(points.size)
        for (i in 0 until n) {
            val src = n - 1 - i
            reversed[i * 2] = points[src * 2]
            reversed[i * 2 + 1] = points[src * 2 + 1]
        }
        return reversed
    }

    // -------------------------------------------------------------------------
    // Stage 3: Cyclic Phase Alignment (Minimum Total Squared Vertex Distance)
    // -------------------------------------------------------------------------

    /**
     * Finds cyclic shift k* in [0, N-1] minimizing sum_i || P_i - Q_{(i+k) mod N} ||^2.
     */
    fun findOptimalCyclicShift(source: FloatArray, target: FloatArray): Int {
        val n = source.size / 2
        if (n == 0 || target.size != source.size) return 0
        var bestShift = 0
        var bestCost = Double.POSITIVE_INFINITY

        for (k in 0 until n) {
            var cost = 0.0
            for (i in 0 until n) {
                val j = (i + k) % n
                val dx = (source[i * 2] - target[j * 2]).toDouble()
                val dy = (source[i * 2 + 1] - target[j * 2 + 1]).toDouble()
                cost += dx * dx + dy * dy
                if (cost >= bestCost) break
            }
            if (cost < bestCost) {
                bestCost = cost
                bestShift = k
            }
        }
        return bestShift
    }

    /**
     * Returns a new FloatArray rotated left by [shift] vertices: out[i] = points[(i + shift) mod N].
     */
    fun rotatePointsLeft(points: FloatArray, shift: Int): FloatArray {
        val n = points.size / 2
        if (n == 0) return points
        val normalizedShift = ((shift % n) + n) % n
        if (normalizedShift == 0) return points.copyOf()
        val out = FloatArray(points.size)
        for (i in 0 until n) {
            val src = (i + normalizedShift) % n
            out[i * 2] = points[src * 2]
            out[i * 2 + 1] = points[src * 2 + 1]
        }
        return out
    }
}
