package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.example.R
import com.example.model.PrayerType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedurally renders the signature Anatolian Twilight atmospheric hero canvas for the
 * Home Screen Widget — matching VakitHeroCard's time-of-day gradient, mosque skyline silhouette,
 * starlight glow, subtle hairline border, and anti-aliased Celestial Horizon Progress Arc.
 *
 * Bitmaps are deliberately sized for silky bilinear scaling while keeping RemoteViews Binder
 * payloads compact (< 450 KB across all 4 responsive tiers combined).
 */
object WidgetAtmosphereRenderer {

    private data class Palette(
        val top: Int,
        val mid: Int,
        val bottom: Int,
        val accent: Int
    )

    private fun paletteFor(period: PrayerType): Palette = when (period) {
        PrayerType.IMSAK -> Palette(0xFF111834.toInt(), 0xFF23305C.toInt(), 0xFF3F4668.toInt(), 0xFFE9B96E.toInt())
        PrayerType.GUNES -> Palette(0xFF1D4350.toInt(), 0xFF3F6A6A.toInt(), 0xFFB57C43.toInt(), 0xFFFFD88A.toInt())
        PrayerType.OGLE -> Palette(0xFF0A433D.toInt(), 0xFF13635A.toInt(), 0xFF1F7D71.toInt(), 0xFFE7C576.toInt())
        PrayerType.IKINDI -> Palette(0xFF1A4346.toInt(), 0xFF425D56.toInt(), 0xFFA66B3B.toInt(), 0xFFF4C57A.toInt())
        PrayerType.AKSAM -> Palette(0xFF1B1B3A.toInt(), 0xFF4A2C4A.toInt(), 0xFF9C4D47.toInt(), 0xFFF5BA73.toInt())
        PrayerType.YATSI -> Palette(0xFF08141E.toInt(), 0xFF0E2936.toInt(), 0xFF163D44.toInt(), 0xFFE5B95C.toInt())
    }

    fun accentColorFor(period: PrayerType): Int = paletteFor(period).accent

    fun renderHeroBackground(
        context: Context,
        period: PrayerType,
        progress: Float,
        widthPx: Int,
        heightPx: Int,
        cornerRadiusPx: Float,
        drawCelestialArc: Boolean,
        arcVerticalFraction: Float = 0.72f,
        lightweightMode: Boolean = false,
        predecodedSkyline: Bitmap? = null
    ): Bitmap {
        val scale = if (lightweightMode) 0.75f else 1f
        val w = (widthPx * scale).toInt().coerceAtLeast(120)
        val h = (heightPx * scale).toInt().coerceAtLeast(48)
        val effectiveRadius = cornerRadiusPx * scale
        val bitmap = try {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            Bitmap.createBitmap((w / 2).coerceAtLeast(64), (h / 2).coerceAtLeast(32), Bitmap.Config.RGB_565)
        }
        val canvas = Canvas(bitmap)
        val drawW = bitmap.width
        val drawH = bitmap.height
        val drawScale = (drawW.toFloat() / w.toFloat()).coerceIn(0.25f, 1f)
        val drawRadius = effectiveRadius * drawScale
        val palette = paletteFor(period)
        val clampedProgress = progress.coerceIn(0.04f, 0.97f)

        // Clip entire atmospheric hero to crisp rounded rectangle
        val clipRect = RectF(0f, 0f, drawW.toFloat(), drawH.toFloat())
        val clipPath = Path().apply {
            addRoundRect(clipRect, drawRadius, drawRadius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Vertical 3-stop celestial sky gradient
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, drawH.toFloat(),
                intArrayOf(palette.top, palette.mid, palette.bottom),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(clipRect, skyPaint)

        // 2. Subtle Anatolian Mosque Skyline along bottom horizon
        val ownsSkyline = predecodedSkyline == null
        val skyline = predecodedSkyline ?: decodeCompactSkyline(context, drawW)
        if (skyline != null && !skyline.isRecycled) {
            val skylineH = (drawH * 0.62f).toInt().coerceAtLeast(32)
            val srcRect = Rect(0, 0, skyline.width, skyline.height)
            val dstRect = Rect(0, drawH - skylineH, drawW, drawH)
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = 74 // ~29% opacity matching VakitHeroCard
            }
            canvas.drawBitmap(skyline, srcRect, dstRect, imgPaint)
            if (ownsSkyline) {
                skyline.recycle()
            }
        }

        // 3. Contrast scrim for crisp readability across every period
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, drawH.toFloat(),
                intArrayOf(
                    Color.argb(28, 0, 0, 0),
                    Color.argb(20, 0, 0, 0),
                    Color.argb(102, 0, 0, 0)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(clipRect, scrimPaint)

        // 4. Warm radial celestial glow
        val glowCenterX = drawW * 0.5f
        val glowCenterY = drawH * 0.42f
        val glowRadius = (drawW * 0.52f).coerceAtLeast(1f)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                glowCenterX, glowCenterY, glowRadius,
                intArrayOf(withAlpha(palette.accent, 60), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(glowCenterX, glowCenterY, glowRadius, glowPaint)

        // 5. Delicate Ottoman starlight points
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.accent, 130)
            style = Paint.Style.FILL
        }
        val stars = listOf(
            Triple(0.11f, 0.25f, 1.5f),
            Triple(0.87f, 0.22f, 1.8f),
            Triple(0.79f, 0.34f, 1.2f),
            Triple(0.21f, 0.37f, 1.2f),
            Triple(0.92f, 0.44f, 1.0f)
        )
        for ((fx, fy, r) in stars) {
            canvas.drawCircle(drawW * fx, drawH * fy, r * drawScale, starPaint)
        }

        // 6. Anti-aliased Celestial Horizon Progress Arc (Medium & Full-Screen widgets)
        if (drawCelestialArc) {
            val arcMarginX = drawW * 0.13f
            val arcW = (drawW - arcMarginX * 2f).coerceAtLeast(8f)
            val arcH = (drawH * 0.22f).coerceIn(14f, 44f)
            val arcTop = drawH * arcVerticalFraction - arcH * 0.55f
            val arcRect = RectF(arcMarginX, arcTop, arcMarginX + arcW, arcTop + arcH * 1.85f)

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(62, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = 2.6f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(arcRect, 180f, 180f, false, trackPaint)

            val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.accent
                style = Paint.Style.STROKE
                strokeWidth = 3.4f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(arcRect, 180f, 180f * clampedProgress, false, activePaint)

            // Luminous orb at current progress along the arc
            val angleRad = PI * (1.0 - clampedProgress)
            val cx = arcRect.centerX() + (arcRect.width() / 2f) * cos(angleRad).toFloat()
            val cy = arcRect.centerY() - (arcRect.height() / 2f) * sin(angleRad).toFloat()

            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(palette.accent, 95)
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, cy, 7.2f, haloPaint)

            val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, cy, 3.6f, orbPaint)
        }

        // 7. Delicate inner hairline frame
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.accent, 58)
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        val insetRect = RectF(0.8f, 0.8f, drawW - 0.8f, drawH - 0.8f)
        canvas.drawRoundRect(insetRect, drawRadius, drawRadius, borderPaint)

        canvas.restore()
        return bitmap
    }

    /**
     * Renders a crisp slim horizontal progress track with luminous gold fill + glowing tip orb
     * for Tier 1 (Ribbon) and Tier 2 (Compact) widgets.
     */
    fun renderProgressBarBitmap(
        period: PrayerType,
        progress: Float,
        widthPx: Int = 240,
        heightPx: Int = 10
    ): Bitmap {
        val w = widthPx.coerceAtLeast(80)
        val h = heightPx.coerceAtLeast(6)
        val bmp = try {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            Bitmap.createBitmap((w / 2).coerceAtLeast(48), h.coerceAtLeast(6), Bitmap.Config.RGB_565)
        }
        val drawW = bmp.width
        val drawH = bmp.height
        val canvas = Canvas(bmp)
        val accent = paletteFor(period).accent
        val clamped = progress.coerceIn(0.03f, 0.98f)
        val cy = drawH / 2f
        val trackHeight = (drawH * 0.44f).coerceAtLeast(3f)
        val r = trackHeight / 2f

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(56, 255, 255, 255)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(r, cy - r, drawW - r, cy + r),
            r, r, trackPaint
        )

        val minFillRight = (r * 2f).coerceAtMost(drawW.toFloat())
        val maxFillRight = (drawW - r).coerceAtLeast(minFillRight)
        val fillRight = (r + (drawW - 2f * r) * clamped).coerceIn(minFillRight, maxFillRight)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, fillRight, 0f,
                intArrayOf(0xFF4FD1BC.toInt(), accent),
                null,
                Shader.TileMode.CLAMP
            )
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(r, cy - r, fillRight, cy + r),
            r, r, fillPaint
        )

        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(fillRight, cy, (h * 0.42f).coerceAtLeast(2.5f), orbPaint)
        return bmp
    }

    internal fun decodeCompactSkyline(context: Context, targetWidth: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(
                context.resources,
                R.drawable.img_anatolian_skyline_1798555003532,
                bounds
            )
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= targetWidth) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample.coerceAtLeast(2)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeResource(
                context.resources,
                R.drawable.img_anatolian_skyline_1798555003532,
                opts
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(
            alpha.coerceIn(0, 255),
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        )
    }
}
