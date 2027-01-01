package com.example.data

import com.example.ui.components.WebMercator
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.hypot

enum class BoundaryAdminLevel(val code: Int) {
    PROVINCE(1),
    DISTRICT(2),
    LOCALITY(3);

    companion object {
        fun fromCode(code: Int): BoundaryAdminLevel =
            entries.firstOrNull { it.code == code } ?: PROVINCE
    }
}

/**
 * Single closed polygon ring pre-projected into normalized Web Mercator [0f..1f] coordinates
 * stored as an interleaved flat FloatArray [wx0, wy0, wx1, wy1, ...] for zero-GC, zero-trig
 * 60 FPS Canvas drawing even on low-RAM budget devices.
 */
class MercatorRing(
    val worldXY: FloatArray,
    val minWx: Float,
    val maxWx: Float,
    val minWy: Float,
    val maxWy: Float
) {
    val pointCount: Int get() = worldXY.size / 2

    fun containsWorldPoint(wx: Float, wy: Float): Boolean {
        if (wx < minWx || wx > maxWx || wy < minWy || wy > maxWy) return false
        val n = pointCount
        if (n < 3) return false
        var inside = false
        var j = n - 1
        for (i in 0 until n) {
            val xi = worldXY[i * 2]
            val yi = worldXY[i * 2 + 1]
            val xj = worldXY[j * 2]
            val yj = worldXY[j * 2 + 1]
            val intersects = ((yi > wy) != (yj > wy)) &&
                (wx < (xj - xi) * (wy - yi) / ((yj - yi).takeIf { abs(it) > 1e-9f } ?: 1e-9f) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }
}

/**
 * Administrative boundary feature (İl, İlçe, or Köy/Mahalle/Belde) with precomputed Mercator
 * bounding box and centroid for instant frustum culling, hit-testing, and camera bounds fitting.
 */
data class AdminBoundaryFeature(
    val id: String,
    val name: String,
    val normalizedName: String,
    val plateCode: Int?,
    val level: BoundaryAdminLevel,
    val rings: List<MercatorRing>,
    val minWx: Float,
    val maxWx: Float,
    val minWy: Float,
    val maxWy: Float,
    val centerWx: Float,
    val centerWy: Float
) {
    fun intersectsWorldBounds(vMinWx: Float, vMaxWx: Float, vMinWy: Float, vMaxWy: Float): Boolean =
        maxWx >= vMinWx && minWx <= vMaxWx && maxWy >= vMinWy && minWy <= vMaxWy

    fun containsWorldPoint(wx: Float, wy: Float): Boolean {
        if (wx < minWx || wx > maxWx || wy < minWy || wy > maxWy) return false
        for (i in rings.indices) {
            if (rings[i].containsWorldPoint(wx, wy)) return true
        }
        return false
    }

    fun distanceSqToCenter(wx: Float, wy: Float): Float {
        val dx = wx - centerWx
        val dy = wy - centerWy
        return dx * dx + dy * dy
    }
}

/**
 * Fast Douglas-Peucker simplification & Web Mercator ring builder + compact binary disk cache codec.
 */
object BoundaryGeometryCodec {

    private const val MAGIC = 0x564B4231 // "VKB1"
    private const val FORMAT_VERSION = 1

    /**
     * Converts raw (lon, lat) polygon rings into Douglas-Peucker simplified pre-projected
     * [MercatorRing] instances. Filters out degenerate tiny slivers to keep rendering ultra-fast.
     */
    fun buildFeatureFromLonLatRings(
        id: String,
        name: String,
        plateCode: Int?,
        level: BoundaryAdminLevel,
        rawLonLatRings: List<List<Pair<Double, Double>>>,
        simplifyToleranceDeg: Double,
        maxPointsPerRing: Int = 96
    ): AdminBoundaryFeature? {
        if (rawLonLatRings.isEmpty()) return null

        val rings = ArrayList<MercatorRing>(rawLonLatRings.size)
        var fMinWx = Float.POSITIVE_INFINITY
        var fMaxWx = Float.NEGATIVE_INFINITY
        var fMinWy = Float.POSITIVE_INFINITY
        var fMaxWy = Float.NEGATIVE_INFINITY

        var largestAreaSpan = -1f
        var bestCenterWx = 0.5f
        var bestCenterWy = 0.5f

        for (rawRing in rawLonLatRings) {
            if (rawRing.size < 3) continue
            val simplified = simplifyRing(rawRing, simplifyToleranceDeg, maxPointsPerRing)
            if (simplified.size < 3) continue

            val flat = FloatArray(simplified.size * 2)
            var rMinWx = Float.POSITIVE_INFINITY
            var rMaxWx = Float.NEGATIVE_INFINITY
            var rMinWy = Float.POSITIVE_INFINITY
            var rMaxWy = Float.NEGATIVE_INFINITY
            var sumWx = 0.0
            var sumWy = 0.0

            for (i in simplified.indices) {
                val lon = simplified[i].first
                val lat = simplified[i].second
                if (!lon.isFinite() || !lat.isFinite()) continue
                val wx = WebMercator.lonToWorldX(lon).toFloat()
                val wy = WebMercator.latToWorldY(lat).toFloat()
                flat[i * 2] = wx
                flat[i * 2 + 1] = wy
                if (wx < rMinWx) rMinWx = wx
                if (wx > rMaxWx) rMaxWx = wx
                if (wy < rMinWy) rMinWy = wy
                if (wy > rMaxWy) rMaxWy = wy
                sumWx += wx
                sumWy += wy
            }

            if (!rMinWx.isFinite() || !rMaxWx.isFinite() || !rMinWy.isFinite() || !rMaxWy.isFinite()) continue
            val span = (rMaxWx - rMinWx) * (rMaxWy - rMinWy)
            // Keep main polygon + meaningful islands, drop micro-islets (< 1e-11 world area)
            if (span < 1e-11f && rawLonLatRings.size > 1) continue

            val ring = MercatorRing(flat, rMinWx, rMaxWx, rMinWy, rMaxWy)
            rings.add(ring)

            if (rMinWx < fMinWx) fMinWx = rMinWx
            if (rMaxWx > fMaxWx) fMaxWx = rMaxWx
            if (rMinWy < fMinWy) fMinWy = rMinWy
            if (rMaxWy > fMaxWy) fMaxWy = rMaxWy

            if (span > largestAreaSpan) {
                largestAreaSpan = span
                val count = simplified.size.coerceAtLeast(1)
                bestCenterWx = (sumWx / count).toFloat()
                bestCenterWy = (sumWy / count).toFloat()
            }
        }

        if (rings.isEmpty()) return null

        // Guarantee interior centroid: if average falls outside concave ring, fall back to bbox center
        val finalCenterWx = if (rings.any { it.containsWorldPoint(bestCenterWx, bestCenterWy) }) {
            bestCenterWx
        } else {
            (fMinWx + fMaxWx) * 0.5f
        }
        val finalCenterWy = if (rings.any { it.containsWorldPoint(bestCenterWx, bestCenterWy) }) {
            bestCenterWy
        } else {
            (fMinWy + fMaxWy) * 0.5f
        }

        return AdminBoundaryFeature(
            id = id,
            name = name.trim(),
            normalizedName = TurkishSearchMatcher.normalize(name),
            plateCode = plateCode,
            level = level,
            rings = rings,
            minWx = fMinWx,
            maxWx = fMaxWx,
            minWy = fMinWy,
            maxWy = fMaxWy,
            centerWx = finalCenterWx,
            centerWy = finalCenterWy
        )
    }

    /**
     * Iterative Ramer-Douglas-Peucker simplification for geographic (lon, lat) rings.
     */
    fun simplifyRing(
        points: List<Pair<Double, Double>>,
        toleranceDeg: Double,
        maxPoints: Int = 96
    ): List<Pair<Double, Double>> {
        if (points.size <= 4) return points
        // Drop duplicate closing point before simplifying
        val trimmed = if (points.size > 3 &&
            abs(points.first().first - points.last().first) < 1e-7 &&
            abs(points.first().second - points.last().second) < 1e-7
        ) {
            points.subList(0, points.size - 1)
        } else {
            points
        }
        if (trimmed.size <= 4) return trimmed

        var tol = toleranceDeg.coerceAtLeast(1e-5)
        var result = rdpSimplify(trimmed, tol)
        // If ring is still huge (e.g., fractal coastline), gently bump tolerance up to stay low-RAM fast
        var guard = 0
        while (result.size > maxPoints && guard < 6) {
            tol *= 1.65
            result = rdpSimplify(trimmed, tol)
            guard++
        }
        return if (result.size >= 3) result else trimmed.take(3)
    }

    private fun rdpSimplify(
        pts: List<Pair<Double, Double>>,
        epsilon: Double
    ): List<Pair<Double, Double>> {
        val n = pts.size
        if (n <= 3) return pts
        val keep = BooleanArray(n)
        keep[0] = true
        keep[n - 1] = true

        val stackStart = IntArray(n)
        val stackEnd = IntArray(n)
        var top = 0
        stackStart[0] = 0
        stackEnd[0] = n - 1

        while (top >= 0) {
            val start = stackStart[top]
            val end = stackEnd[top]
            top--

            var maxDist = 0.0
            var maxIdx = start
            val ax = pts[start].first
            val ay = pts[start].second
            val bx = pts[end].first
            val by = pts[end].second
            val dx = bx - ax
            val dy = by - ay
            val segLen = hypot(dx, dy)

            for (i in (start + 1) until end) {
                val px = pts[i].first
                val py = pts[i].second
                val dist = if (segLen < 1e-12) {
                    hypot(px - ax, py - ay)
                } else {
                    abs(dy * px - dx * py + bx * ay - by * ax) / segLen
                }
                if (dist > maxDist) {
                    maxDist = dist
                    maxIdx = i
                }
            }

            if (maxDist > epsilon && maxIdx != start && maxIdx != end) {
                keep[maxIdx] = true
                if (top + 2 < n) {
                    top++
                    stackStart[top] = start
                    stackEnd[top] = maxIdx
                    top++
                    stackStart[top] = maxIdx
                    stackEnd[top] = end
                }
            }
        }

        val out = ArrayList<Pair<Double, Double>>(n / 2 + 4)
        for (i in 0 until n) {
            if (keep[i]) out.add(pts[i])
        }
        return out
    }

    fun writeFeaturesToFile(file: File, features: List<AdminBoundaryFeature>) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        DataOutputStream(BufferedOutputStream(FileOutputStream(tmp), 16 * 1024)).use { out ->
            out.writeInt(MAGIC)
            out.writeInt(FORMAT_VERSION)
            out.writeInt(features.size)
            for (f in features) {
                out.writeUTF(f.id)
                out.writeUTF(f.name)
                out.writeInt(f.plateCode ?: -1)
                out.writeInt(f.level.code)
                out.writeFloat(f.minWx)
                out.writeFloat(f.maxWx)
                out.writeFloat(f.minWy)
                out.writeFloat(f.maxWy)
                out.writeFloat(f.centerWx)
                out.writeFloat(f.centerWy)
                out.writeInt(f.rings.size)
                for (ring in f.rings) {
                    out.writeFloat(ring.minWx)
                    out.writeFloat(ring.maxWx)
                    out.writeFloat(ring.minWy)
                    out.writeFloat(ring.maxWy)
                    out.writeInt(ring.worldXY.size)
                    for (v in ring.worldXY) {
                        out.writeFloat(v)
                    }
                }
            }
        }
        if (file.exists()) file.delete()
        tmp.renameTo(file)
    }

    fun readFeaturesFromFile(file: File): List<AdminBoundaryFeature>? {
        if (!file.exists() || file.length() < 12L) return null
        return runCatching {
            FileInputStream(file).use { readFeaturesFromStream(it) }
        }.getOrNull()
    }

    fun readFeaturesFromStream(inputStream: java.io.InputStream): List<AdminBoundaryFeature>? {
        return runCatching {
            DataInputStream(BufferedInputStream(inputStream, 16 * 1024)).use { inp ->
                val magic = inp.readInt()
                val version = inp.readInt()
                if (magic != MAGIC || version != FORMAT_VERSION) return@use null
                val count = inp.readInt()
                if (count < 0 || count > 2000) return@use null
                val list = ArrayList<AdminBoundaryFeature>(count)
                for (i in 0 until count) {
                    val id = inp.readUTF()
                    val name = inp.readUTF()
                    val rawPlate = inp.readInt()
                    val plate = if (rawPlate in 1..81) rawPlate else null
                    val level = BoundaryAdminLevel.fromCode(inp.readInt())
                    val minWx = inp.readFloat()
                    val maxWx = inp.readFloat()
                    val minWy = inp.readFloat()
                    val maxWy = inp.readFloat()
                    val centerWx = inp.readFloat()
                    val centerWy = inp.readFloat()
                    val ringCount = inp.readInt()
                    if (ringCount < 0 || ringCount > 256) return@use null
                    val rings = ArrayList<MercatorRing>(ringCount)
                    for (r in 0 until ringCount) {
                        val rMinWx = inp.readFloat()
                        val rMaxWx = inp.readFloat()
                        val rMinWy = inp.readFloat()
                        val rMaxWy = inp.readFloat()
                        val floatCount = inp.readInt()
                        if (floatCount < 0 || floatCount > 20_000 || floatCount % 2 != 0) return@use null
                        val arr = FloatArray(floatCount)
                        for (k in 0 until floatCount) {
                            arr[k] = inp.readFloat()
                        }
                        rings.add(MercatorRing(arr, rMinWx, rMaxWx, rMinWy, rMaxWy))
                    }
                    list.add(
                        AdminBoundaryFeature(
                            id = id,
                            name = name,
                            normalizedName = TurkishSearchMatcher.normalize(name),
                            plateCode = plate,
                            level = level,
                            rings = rings,
                            minWx = minWx,
                            maxWx = maxWx,
                            minWy = minWy,
                            maxWy = maxWy,
                            centerWx = centerWx,
                            centerWy = centerWy
                        )
                    )
                }
                list
            }
        }.getOrNull()
    }
}
