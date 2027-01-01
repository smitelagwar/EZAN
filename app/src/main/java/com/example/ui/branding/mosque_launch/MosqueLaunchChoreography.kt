package com.example.ui.branding.mosque_launch

import androidx.compose.ui.graphics.Color
import com.example.model.LaunchSplashPalette
import com.example.ui.branding.logo_morph.LogoMorphPalette
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * Runtime launch choreography mode:
 * - [EPIC_SETUP]: Full 4-act monumental Ottoman külliye -> official #26 logo (~4.6s)
 *   with real setup milestone progress rail and emerald architectural curtain lift.
 * - [DAILY_FAST]: Snappy 2-act stylized minaret/dome -> official #26 logo (~1.1s),
 *   zero progress rail, brisk curtain lift for everyday cold launches.
 * - [INSTANT_SEAL]: Crisp #26 seal reveal (~0.45s) for "Anında" mode or lightweight tier.
 */
enum class LaunchSplashMode(val totalDurationMs: Long) {
    EPIC_SETUP(4600L),
    DAILY_FAST(1120L),
    INSTANT_SEAL(460L)
}

/**
 * Color palette tokens powering every atmospheric and architectural plane of the launch stage.
 * Default is the signature Brand Emerald & Warm Sand (#0F3D34 / #E8DFC8).
 */
data class LaunchStagePaletteSpec(
    val palette: LaunchSplashPalette,
    val skyTop: Color,
    val skyMid: Color,
    val skyBottom: Color,
    val silhouettePrimary: Color,
    val silhouetteHighlight: Color,
    val silhouetteFar: Color,
    val silhouetteDetailCut: Color,
    val dawnCoreGlow: Color,
    val dawnSecondaryGlow: Color,
    val lightBladeColor: Color,
    val starColor: Color,
    val waterTint: Color,
    val sheenPeakColor: Color,
    val shockwaveColor: Color,
    val wordmarkColor: Color,
    val statusTextColor: Color,
    val progressTrackColor: Color,
    val progressFillColor: Color,
    val isLightSurface: Boolean
) {
    companion object {
        fun forPalette(palette: LaunchSplashPalette): LaunchStagePaletteSpec = when (palette) {
            LaunchSplashPalette.EMERALD_SAND -> LaunchStagePaletteSpec(
                palette = palette,
                skyTop = Color(0xFF18604F),
                skyMid = LogoMorphPalette.BrandEmerald, // #0F3D34
                skyBottom = Color(0xFF061B16),
                silhouettePrimary = LogoMorphPalette.WarmSand, // #E8DFC8
                silhouetteHighlight = Color(0xFFFFF7E4),
                silhouetteFar = Color(0xFFE8DFC8),
                silhouetteDetailCut = Color(0xFF0B2E27),
                dawnCoreGlow = Color(0xFFF6E3B4),
                dawnSecondaryGlow = Color(0xFF28CFA0),
                lightBladeColor = Color(0xFFFFF4D2),
                starColor = Color(0xFFFDF5DF),
                waterTint = Color(0xFFE8DFC8),
                sheenPeakColor = Color(0xFFFFFFFF),
                shockwaveColor = Color(0xFFF6E3B4),
                wordmarkColor = LogoMorphPalette.WarmSand,
                statusTextColor = LogoMorphPalette.WarmSand.copy(alpha = 0.78f),
                progressTrackColor = LogoMorphPalette.WarmSand.copy(alpha = 0.18f),
                progressFillColor = Color(0xFFF6E3B4),
                isLightSurface = false
            )

            LaunchSplashPalette.NIGHT_BLACK -> LaunchStagePaletteSpec(
                palette = palette,
                skyTop = Color(0xFF1B2026),
                skyMid = LogoMorphPalette.NightBlack, // #111214
                skyBottom = Color(0xFF060708),
                silhouettePrimary = LogoMorphPalette.OffWhite, // #F4F1EA
                silhouetteHighlight = Color(0xFFFFFFFF),
                silhouetteFar = Color(0xFFE4E0D6),
                silhouetteDetailCut = Color(0xFF0D0E10),
                dawnCoreGlow = Color(0xFFE9DEC2),
                dawnSecondaryGlow = Color(0xFF3FB897),
                lightBladeColor = Color(0xFFFFFAEE),
                starColor = Color(0xFFF4F1EA),
                waterTint = Color(0xFFE6E1D6),
                sheenPeakColor = Color(0xFFFFFFFF),
                shockwaveColor = Color(0xFFF4F1EA),
                wordmarkColor = LogoMorphPalette.OffWhite,
                statusTextColor = LogoMorphPalette.OffWhite.copy(alpha = 0.68f),
                progressTrackColor = LogoMorphPalette.OffWhite.copy(alpha = 0.15f),
                progressFillColor = Color(0xFFF4F1EA),
                isLightSurface = false
            )

            LaunchSplashPalette.PURE_WHITE -> LaunchStagePaletteSpec(
                palette = palette,
                skyTop = Color(0xFFF4F6F3),
                skyMid = LogoMorphPalette.PureWhite, // #FFFFFF
                skyBottom = Color(0xFFEDF2EE),
                silhouettePrimary = LogoMorphPalette.BrandEmerald, // #0F3D34
                silhouetteHighlight = Color(0xFF1B6454),
                silhouetteFar = Color(0xFF19584A),
                silhouetteDetailCut = Color(0xFFFFFFFF),
                dawnCoreGlow = Color(0xFFD5B77B),
                dawnSecondaryGlow = Color(0xFF1B8A6E),
                lightBladeColor = Color(0xFFD8B56A),
                starColor = Color(0xFF1A5E4F),
                waterTint = Color(0xFF0F3D34),
                sheenPeakColor = Color(0xFFFDF7E7),
                shockwaveColor = Color(0xFF196B59),
                wordmarkColor = LogoMorphPalette.BrandEmerald,
                statusTextColor = Color(0xFF141414).copy(alpha = 0.64f),
                progressTrackColor = LogoMorphPalette.BrandEmerald.copy(alpha = 0.14f),
                progressFillColor = LogoMorphPalette.BrandEmerald,
                isLightSurface = true
            )
        }
    }
}

/**
 * Immutable per-frame physical state driving [MosqueLaunchCanvas].
 * Every visual parameter is derived deterministically from normalized timeline [progress] (0..1)
 * so the choreography is zero-allocation, smooth at 60/120Hz, and directly unit-testable.
 */
data class MosqueLaunchFrameState(
    val mode: LaunchSplashMode,
    val progress: Float,
    /** Monumental vertical entrance of the architectural mass (0 = below horizon, 1 = settled). */
    val sceneElevation: Float,
    /** Overall silhouette visibility (0..1). */
    val silhouetteAlpha: Float,
    /** Volumetric dawn halo & sunbeams intensity (0..1). */
    val dawnGlowIntensity: Float,
    /** Crescent moon and twinkling stars alpha (0..1). */
    val celestialAlpha: Float,
    /** Far twin minarets, flanking semi-domes, and courtyard arches (1 = full külliye, 0 = retreated). */
    val farArchitecturePresence: Float,
    /** Outward parallax drift factor (0 = resting, 1 = drifted outward into mist). */
    val farParallaxRetreat: Float,
    /** Carved dome meridian ribs, drum clerestory windows, and finial details (1 = engraved, 0 = clean). */
    val ornamentDetailAlpha: Float,
    /**
     * True vertex morph of main minaret top:
     * 0 = tall Ottoman conical spire (külah) + alem finial + double şerefe balconies
     * 1 = retracted, razor-sharp flat #26 minaret column (M20 16 H34 V84 H20 Z).
     */
    val minaretSpireMorph: Float,
    /**
     * True architectural carve of the dome:
     * 0 = full symmetric Ottoman dome arching left behind minaret
     * 1 = left dome wing cleanly sheared off at X=34..40, leaving exact #26 quarter-dome.
     */
    val domeCarveProgress: Float,
    /** Luminous golden dawn light-blade intensity slicing along X=34..40 (0..1). */
    val lightSlitIntensity: Float,
    /** Vertical sweep progress of the golden light-blade (0 = top sky, 1 = reached baseline Y=84). */
    val lightSlitSweep: Float,
    /** Shimmering mirror water reflection below Y=84 (0..1). */
    val waterReflectionAlpha: Float,
    /** Continuous phase for subtle horizontal water ripple motion (0..1). */
    val waterRipplePhase: Float,
    /** Exact #26 lock-in & seal progress (0 = still morphing, 1 = fully locked analytical #26). */
    val sealLockProgress: Float,
    /** Expanding dual golden shockwave rings at #26 lock-in (0..1). */
    val shockwaveProgress: Float,
    /** Diagonal satin metallic sheen sweep across #26 (0..1, active when in (0, 1)). */
    val satinSheenProgress: Float,
    /** Gentle kinetic punch scale around the #26 lock-in frame (~0.97..1.03). */
    val emblemScale: Float,
    /** Brand wordmark ("Ezan Vakti") visibility (0..1). */
    val wordmarkAlpha: Float,
    /** Wordmark upward rise offset in dp (0 = resting). */
    val wordmarkOffsetDp: Float,
    /** Bottom setup progress rail alpha (strictly 0 outside EPIC_SETUP). */
    val progressRailAlpha: Float,
    /** Normalized setup progress fill (0..1) for the bottom hairline bar. */
    val progressRailFraction: Float,
    /** Current Turkish milestone label for EPIC_SETUP. */
    val statusLabel: String,
    /** Architectural rounded-bottom emerald curtain lift (0 = closed, 1 = lifted above screen). */
    val curtainLiftProgress: Float
)

/**
 * Pure deterministic choreographer for all 3 launch modes.
 *
 * Timeline Architecture:
 * - [LaunchSplashMode.EPIC_SETUP] (4600ms):
 *     0.00..0.33 (0.0–1.5s) : Act 1 — Dawn & Monumental Külliye Rise
 *     0.33..0.57 (1.5–2.6s) : Act 2 — Architectural Purification (parallax mist retreat)
 *     0.57..0.78 (2.6–3.6s) : Act 3 — Golden Dawn Light-Blade & Minaret/Dome Abstraction
 *     0.78..0.90 (3.6–4.15s): Act 4A — #26 Seal Impact, Dual Shockwave, Satin Sheen & Wordmark
 *     0.90..1.00 (4.15–4.6s): Act 4B — Rounded Emerald Curtain Lift (unveils Home)
 *
 * - [LaunchSplashMode.DAILY_FAST] (1120ms):
 *     0.00..0.24 (0.00–0.27s): Stylized Minaret & Dome poise (zero white flash)
 *     0.24..0.64 (0.27–0.72s): Rapid Golden Light-Blade crystallization -> #26
 *     0.64..0.77 (0.72–0.86s): Crisp #26 Seal, Sheen & Wordmark whisper
 *     0.77..1.00 (0.86–1.12s): Brisk Emerald Curtain Lift
 *
 * - [LaunchSplashMode.INSTANT_SEAL] (460ms):
 *     0.00..0.46 (0.00–0.21s): Immediate #26 mark poise + satin glint
 *     0.46..1.00 (0.21–0.46s): Smooth architectural dissolve/lift to Home
 */
object MosqueLaunchChoreography {

    // Normalized milestone timestamps for silent micro-haptic triggers
    const val EPIC_SLIT_HAPTIC_PROGRESS = 0.62f
    const val EPIC_SEAL_HAPTIC_PROGRESS = 0.785f
    const val EPIC_CURTAIN_HAPTIC_PROGRESS = 0.90f
    const val DAILY_SEAL_HAPTIC_PROGRESS = 0.64f

    const val SMART_HOLD_MAX_WAIT_MS = 4500L
    const val BACKGROUND_SKIP_THRESHOLD_MS = 1500L

    fun evaluate(
        mode: LaunchSplashMode,
        rawProgress: Float,
        curtainOverride: Float? = null,
        isLightweight: Boolean = false
    ): MosqueLaunchFrameState {
        val t = rawProgress.coerceIn(0f, 1f)
        return when (mode) {
            LaunchSplashMode.EPIC_SETUP -> evaluateEpic(t, curtainOverride, isLightweight)
            LaunchSplashMode.DAILY_FAST -> evaluateDailyFast(t, curtainOverride, isLightweight)
            LaunchSplashMode.INSTANT_SEAL -> evaluateInstantSeal(t, curtainOverride)
        }
    }

    private fun evaluateEpic(
        t: Float,
        curtainOverride: Float?,
        isLightweight: Boolean
    ): MosqueLaunchFrameState {
        // Act 1: Monumental rise (0.00 -> 0.24)
        val rise = easeOutCubic(segment(t, 0.00f, 0.24f))
        val silhouetteAlpha = easeOutQuad(segment(t, 0.00f, 0.14f))

        // Volumetric dawn aura breathes up in Act 1, peaks at golden slit (Act 3), settles into calm halo
        val dawnRamp = easeOutCubic(segment(t, 0.02f, 0.28f))
        val dawnSettle = 1f - 0.35f * easeInOutCubic(segment(t, 0.76f, 0.92f))
        val dawnGlow = (dawnRamp * dawnSettle).coerceIn(0f, 1f)

        // Crescent & starlight visible through dawn, dissolving gracefully during Act 2
        val celestialIn = easeOutQuad(segment(t, 0.05f, 0.22f))
        val celestialOut = 1f - easeInOutCubic(segment(t, 0.40f, 0.58f))
        val celestialAlpha = if (isLightweight) 0f else (celestialIn * celestialOut).coerceIn(0f, 1f)

        // Act 2: Far külliye twin minarets & courtyard arches peel outward in parallax into dawn mist
        val farRetreat = easeInOutCubic(segment(t, 0.34f, 0.56f))
        val farPresence = (1f - farRetreat).coerceIn(0f, 1f)

        // Dome ribs, drum windows & spire ornamentation soften away late Act 2 -> early Act 3
        val ornamentFade = 1f - easeInOutCubic(segment(t, 0.42f, 0.64f))

        // Act 3: True architectural vertex morph — minaret spire & double şerefe retract to flat #26 bar
        val minaretMorph = easeInOutQuart(segment(t, 0.56f, 0.78f))

        // Act 3: Golden light-blade sweeps along X=34..40 shearing away the left dome wing
        val lightSlitSweep = easeInOutCubic(segment(t, 0.55f, 0.77f))
        val lightSlitEnv = sin(PI * segment(t, 0.55f, 0.80f).toDouble()).toFloat().coerceIn(0f, 1f)
        val domeCarve = easeInOutQuart(segment(t, 0.58f, 0.78f))

        // Mirror water reflection rises with külliye, gently shimmers, then evaporates into light motes
        val waterIn = easeOutQuad(segment(t, 0.06f, 0.26f))
        val waterOut = 1f - easeInOutCubic(segment(t, 0.58f, 0.74f))
        val waterAlpha = if (isLightweight) 0f else (waterIn * waterOut).coerceIn(0f, 1f)

        // Act 4A: #26 Lock-in, micro-impact punch, dual shockwave & satin sheen (0.78 -> 0.90)
        val sealLock = easeOutExpo(segment(t, 0.775f, 0.84f))
        val shockwave = easeOutCubic(segment(t, 0.78f, 0.93f))
        val satinSheen = easeInOutCubic(segment(t, 0.795f, 0.915f))

        // Subtle kinetic breath during abstraction + poised lock-in impact bounce
        val morphBreath = -0.022f * sin(PI * segment(t, 0.56f, 0.78f).toDouble()).toFloat()
        val sealPunch = 0.032f * sin(PI * segment(t, 0.78f, 0.855f).toDouble()).toFloat()
        val introScale = 0.91f + 0.09f * rise
        val curtain = curtainOverride ?: easeInOutQuint(segment(t, 0.90f, 1.00f))
        val exitAnticipation = -0.07f * easeInCubic(segment(curtain, 0.0f, 0.65f))
        val emblemScale = (introScale + morphBreath + sealPunch + exitAnticipation).coerceIn(0.80f, 1.08f)

        // Brand wordmark rises cleanly on #26 lock-in, then softly yields before curtain finishes
        val wordmarkIn = easeOutExpo(segment(t, 0.79f, 0.86f))
        val wordmarkOut = 1f - easeInQuad(segment(curtain, 0.0f, 0.42f))
        val wordmarkAlpha = (wordmarkIn * wordmarkOut).coerceIn(0f, 1f)
        val wordmarkOffsetDp = 14f * (1f - wordmarkIn)

        // Real setup progress rail (only visible before #26 wordmark replaces it)
        val railIn = easeOutQuad(segment(t, 0.04f, 0.16f))
        val railOut = 1f - easeInQuad(segment(t, 0.76f, 0.83f))
        val railAlpha = (railIn * railOut).coerceIn(0f, 1f)
        val railFill = easeOutCubic(segment(t, 0.02f, 0.79f))

        val statusLabel = when {
            t < 0.28f -> "Konum ve şehir mühürleniyor"
            t < 0.56f -> "Diyanet namaz vakitleri işleniyor"
            t < 0.77f -> "Ezan alarmları hazırlanıyor"
            else -> "Ezan Vakti hazır"
        }

        return MosqueLaunchFrameState(
            mode = LaunchSplashMode.EPIC_SETUP,
            progress = t,
            sceneElevation = rise,
            silhouetteAlpha = silhouetteAlpha,
            dawnGlowIntensity = dawnGlow,
            celestialAlpha = celestialAlpha,
            farArchitecturePresence = farPresence,
            farParallaxRetreat = farRetreat,
            ornamentDetailAlpha = ornamentFade.coerceIn(0f, 1f),
            minaretSpireMorph = minaretMorph,
            domeCarveProgress = domeCarve,
            lightSlitIntensity = lightSlitEnv,
            lightSlitSweep = lightSlitSweep,
            waterReflectionAlpha = waterAlpha,
            waterRipplePhase = (t * 4.2f) % 1f,
            sealLockProgress = sealLock,
            shockwaveProgress = shockwave,
            satinSheenProgress = satinSheen,
            emblemScale = emblemScale,
            wordmarkAlpha = wordmarkAlpha,
            wordmarkOffsetDp = wordmarkOffsetDp,
            progressRailAlpha = railAlpha,
            progressRailFraction = railFill,
            statusLabel = statusLabel,
            curtainLiftProgress = curtain.coerceIn(0f, 1f)
        )
    }

    private fun evaluateDailyFast(
        t: Float,
        curtainOverride: Float?,
        isLightweight: Boolean
    ): MosqueLaunchFrameState {
        // Starts directly at stylized mosque (Act 2.5): crisp minaret + dome already visible, zero white flash
        val silhouetteAlpha = easeOutQuad(segment(t, 0.00f, 0.12f))
        val rise = 0.85f + 0.15f * easeOutCubic(segment(t, 0.00f, 0.24f))
        val dawnGlow = (0.72f + 0.24f * sin(PI * segment(t, 0.10f, 0.74f).toDouble()).toFloat()).coerceIn(0f, 1f)

        // Subtle hint of far minarets at frame 0 that immediately glides away for unmistakable mosque silhouette
        val farRetreat = easeOutCubic(segment(t, 0.02f, 0.30f))
        val farPresence = if (isLightweight) 0f else (0.55f * (1f - farRetreat)).coerceIn(0f, 1f)
        val ornamentAlpha = (0.65f * (1f - easeInOutCubic(segment(t, 0.10f, 0.40f)))).coerceIn(0f, 1f)

        // Rapid, silky minaret spire retraction + golden dawn light-blade carve -> #26
        val minaretMorph = easeInOutQuart(segment(t, 0.18f, 0.62f))
        val domeCarve = easeInOutQuart(segment(t, 0.20f, 0.63f))
        val lightSlitSweep = easeInOutCubic(segment(t, 0.16f, 0.62f))
        val lightSlitEnv = sin(PI * segment(t, 0.16f, 0.66f).toDouble()).toFloat().coerceIn(0f, 1f)

        // Subtle water shimmer only at the very start on modern devices
        val waterAlpha = if (isLightweight) 0f else (0.45f * (1f - easeInOutCubic(segment(t, 0.15f, 0.46f)))).coerceIn(0f, 1f)

        // Crisp #26 lock-in, shockwave & diagonal satin sheen
        val sealLock = easeOutExpo(segment(t, 0.61f, 0.72f))
        val shockwave = easeOutCubic(segment(t, 0.62f, 0.88f))
        val satinSheen = easeInOutCubic(segment(t, 0.63f, 0.86f))

        val curtain = curtainOverride ?: easeInOutQuint(segment(t, 0.77f, 1.00f))
        val sealPunch = 0.026f * sin(PI * segment(t, 0.62f, 0.75f).toDouble()).toFloat()
        val exitScale = -0.06f * easeInQuad(segment(curtain, 0.0f, 0.6f))
        val emblemScale = (0.96f + 0.04f * rise + sealPunch + exitScale).coerceIn(0.84f, 1.06f)

        val wordmarkIn = easeOutExpo(segment(t, 0.62f, 0.76f))
        val wordmarkOut = 1f - easeInQuad(segment(curtain, 0.0f, 0.45f))
        val wordmarkAlpha = (wordmarkIn * wordmarkOut).coerceIn(0f, 1f)

        return MosqueLaunchFrameState(
            mode = LaunchSplashMode.DAILY_FAST,
            progress = t,
            sceneElevation = rise,
            silhouetteAlpha = silhouetteAlpha,
            dawnGlowIntensity = dawnGlow,
            celestialAlpha = 0f,
            farArchitecturePresence = farPresence,
            farParallaxRetreat = farRetreat,
            ornamentDetailAlpha = ornamentAlpha,
            minaretSpireMorph = minaretMorph,
            domeCarveProgress = domeCarve,
            lightSlitIntensity = lightSlitEnv,
            lightSlitSweep = lightSlitSweep,
            waterReflectionAlpha = waterAlpha,
            waterRipplePhase = (t * 2.4f) % 1f,
            sealLockProgress = sealLock,
            shockwaveProgress = shockwave,
            satinSheenProgress = satinSheen,
            emblemScale = emblemScale,
            wordmarkAlpha = wordmarkAlpha,
            wordmarkOffsetDp = 10f * (1f - wordmarkIn),
            progressRailAlpha = 0f, // Strictly hidden on daily launches
            progressRailFraction = 0f,
            statusLabel = "",
            curtainLiftProgress = curtain.coerceIn(0f, 1f)
        )
    }

    private fun evaluateInstantSeal(
        t: Float,
        curtainOverride: Float?
    ): MosqueLaunchFrameState {
        val enter = easeOutExpo(segment(t, 0.00f, 0.34f))
        val curtain = curtainOverride ?: easeInOutCubic(segment(t, 0.56f, 1.00f))
        val sheen = easeInOutCubic(segment(t, 0.14f, 0.58f))
        val wordmarkAlpha = (enter * (1f - easeInQuad(segment(curtain, 0.0f, 0.50f)))).coerceIn(0f, 1f)

        return MosqueLaunchFrameState(
            mode = LaunchSplashMode.INSTANT_SEAL,
            progress = t,
            sceneElevation = 1f,
            silhouetteAlpha = enter,
            dawnGlowIntensity = 0.65f,
            celestialAlpha = 0f,
            farArchitecturePresence = 0f,
            farParallaxRetreat = 1f,
            ornamentDetailAlpha = 0f,
            minaretSpireMorph = 1f,
            domeCarveProgress = 1f,
            lightSlitIntensity = 0f,
            lightSlitSweep = 1f,
            waterReflectionAlpha = 0f,
            waterRipplePhase = 0f,
            sealLockProgress = 1f,
            shockwaveProgress = easeOutCubic(segment(t, 0.12f, 0.65f)),
            satinSheenProgress = sheen,
            emblemScale = (0.94f + 0.06f * enter - 0.04f * curtain).coerceIn(0.86f, 1.02f),
            wordmarkAlpha = wordmarkAlpha,
            wordmarkOffsetDp = 8f * (1f - enter),
            progressRailAlpha = 0f,
            progressRailFraction = 0f,
            statusLabel = "",
            curtainLiftProgress = curtain.coerceIn(0f, 1f)
        )
    }

    internal fun segment(value: Float, start: Float, end: Float): Float {
        if (end <= start) return if (value >= end) 1f else 0f
        return ((value - start) / (end - start)).coerceIn(0f, 1f)
    }

    private fun easeOutQuad(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return 1f - (1f - c) * (1f - c)
    }

    private fun easeInQuad(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return c * c
    }

    private fun easeOutCubic(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        val inv = 1f - c
        return 1f - inv * inv * inv
    }

    private fun easeInCubic(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return c * c * c
    }

    private fun easeInOutCubic(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return if (c < 0.5f) {
            4f * c * c * c
        } else {
            1f - (-2f * c + 2f).pow(3) / 2f
        }
    }

    private fun easeInOutQuart(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return if (c < 0.5f) {
            8f * c * c * c * c
        } else {
            1f - (-2f * c + 2f).pow(4) / 2f
        }
    }

    private fun easeInOutQuint(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return if (c < 0.5f) {
            16f * c * c * c * c * c
        } else {
            1f - (-2f * c + 2f).pow(5) / 2f
        }
    }

    private fun easeOutExpo(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return if (c >= 0.999f) 1f else 1f - 2f.pow(-10f * c)
    }
}
