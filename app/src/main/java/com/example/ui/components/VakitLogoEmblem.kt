package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalAnimationLevel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Brand colors strictly adhering to the "ezan vakti — Gün" technical specification:
 * - Ink (Mürekkep): #181A1B
 * - Off-white (Kırık beyaz): #E8E5DE
 * - Contrast ratio: ~13.9:1
 */
object VakitBrandColors {
    val GunInk = Color(0xFF181A1B)
    val GunPaper = Color(0xFFE8E5DE)

    val ObsidianDeep = GunInk
    val ObsidianSurface = Color(0xFF202325)
    val ObsidianCard = Color(0xFF222628)
    val ObsidianBorder = Color(0xFF33383B)

    // Subtle step accent colors used only in OOBE wizard step indicators/buttons (never on the logo)
    val SapphireStart = Color(0xFF477BFF)
    val SapphireEnd = Color(0xFF7CA8FF)

    val GoldStart = Color(0xFFF4B33D)
    val GoldEnd = Color(0xFFFFDF86)

    val EmeraldStart = Color(0xFF0FD6A0)
    val EmeraldEnd = Color(0xFF66F6D0)

    val CoralStart = Color(0xFFFF6656)
    val CoralEnd = Color(0xFFFFA07D)

    val CrescentIvory = GunPaper
    val TextPrimary = GunPaper
    val TextSecondary = Color(0xFFA7A59F)
}

/**
 * Bundled Google Font: Poppins SemiBold (600) for the official "ezan vakti" wordmark lockup.
 */
val GunWordmarkFontFamily = FontFamily(
    Font(R.font.poppins, FontWeight.SemiBold)
)

private val SwissQuintOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val SwissEditorialEase = CubicBezierEasing(0.16f, 1f, 0.30f, 1f)

/**
 * Exact 60 FPS GPU-accelerated "Gün" logo emblem for "ezan vakti".
 *
 * Strictly obeys the technical specification (100x100 canvas):
 * - Piece A (top-left semicircle, r=26):  M48 14 C33.6 14 22 25.6 22 40 C22 54.4 33.6 66 48 66 Z
 * - Piece B (bottom-right semicircle, r=26): M52 86 C66.4 86 78 74.4 78 60 C78 45.6 66.4 34 52 34 Z
 * - Small-size variant (<= 32dp): 6-unit gap (x=47 / x=53) so the center seam stays crisp.
 * - Zero shadows, zero gradients, zero strokes/outlines; pure flat solid fill.
 *
 * Choreography:
 * 1. The two semicircles begin unified at (50, 50) as a single whole circle ("whole day"),
 *    emerging smoothly with subtle rotational poise.
 * 2. The meridian cleavage opens cleanly (4-unit horizontal gap) while Piece A glides upward
 *    and Piece B glides downward by 10 units each (20-unit vertical offset), settling with
 *    mathematical precision into the exact spec coordinates.
 */
@Composable
fun VakitAnimatedEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    logoColor: Color = VakitBrandColors.GunPaper,
    playIntroAnimation: Boolean = true,
    fastMode: Boolean = false,
    enableBreathing: Boolean = false,
    onIntroFinished: () -> Unit = {}
) {
    val context = LocalContext.current
    val animLevel = LocalAnimationLevel.current
    val animationsDisabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val skipIntro = !playIntroAnimation || animationsDisabled || !animLevel.allowsMotion
    val reducedMotion = !animLevel.allowsRichMotion

    // Draw-phase Animatables (zero recomposition overhead at 60/120 FPS)
    val entranceAlpha = remember { Animatable(if (skipIntro) 1f else 0f) }
    val entranceScale = remember { Animatable(if (skipIntro || reducedMotion) 1f else 0.80f) }
    val entranceRotation = remember { Animatable(if (skipIntro || reducedMotion) 0f else -24f) }
    // 0f = unified circle at (50, 50); 1f = exact spec positions (4-unit gap, 20-unit vertical shift)
    val gapSplit = remember { Animatable(if (skipIntro || reducedMotion) 1f else 0f) }
    val verticalShear = remember { Animatable(if (skipIntro || reducedMotion) 1f else 0f) }

    // Pre-allocated Path instances (zero per-frame allocations)
    val pieceAPath = remember { Path() }
    val pieceBPath = remember { Path() }
    val useSmallVariant = size <= 32.dp

    LaunchedEffect(playIntroAnimation, fastMode, animationsDisabled, animLevel) {
        if (skipIntro) {
            entranceAlpha.snapTo(1f)
            entranceScale.snapTo(1f)
            entranceRotation.snapTo(0f)
            gapSplit.snapTo(1f)
            verticalShear.snapTo(1f)
            onIntroFinished()
            return@LaunchedEffect
        }

        if (reducedMotion) {
            entranceAlpha.snapTo(0f)
            entranceScale.snapTo(1f)
            entranceRotation.snapTo(0f)
            gapSplit.snapTo(1f)
            verticalShear.snapTo(1f)
            entranceAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
            onIntroFinished()
            return@LaunchedEffect
        }

        // Reset cleanly if re-triggered
        entranceAlpha.snapTo(0f)
        entranceScale.snapTo(0.80f)
        entranceRotation.snapTo(-24f)
        gapSplit.snapTo(0f)
        verticalShear.snapTo(0f)

        val circleInMs = if (fastMode) 360 else 480
        val splitDelayMs = if (fastMode) 220L else 320L
        val gapMs = if (fastMode) 380 else 500
        val shearDelayMs = if (fastMode) 280L else 400L
        val shearMs = if (fastMode) 520 else 680

        coroutineScope {
            // Beat 1: Unified circle ("Gün") emerges with calm celestial poise
            launch {
                entranceAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = if (fastMode) 260 else 360, easing = FastOutSlowInEasing)
                )
            }
            launch {
                entranceScale.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = circleInMs, easing = SwissQuintOut)
                )
            }
            launch {
                entranceRotation.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = if (fastMode) 480 else 640, easing = SwissEditorialEase)
                )
            }

            // Beat 2a: Meridian hairline cleavage opens (0 -> exact 4-unit horizontal gap)
            launch {
                delay(splitDelayMs)
                gapSplit.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = gapMs, easing = SwissQuintOut)
                )
            }

            // Beat 2b: Opposing vertical shear locks Piece A & Piece B into exact 20-unit offset
            launch {
                delay(shearDelayMs)
                verticalShear.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = shearMs, easing = SwissEditorialEase)
                )
            }
        }
        onIntroFinished()
    }

    Canvas(
        modifier = modifier
            .size(size)
            .testTag("vakit_animated_emblem")
    ) {
        val side = minOf(this.size.width, this.size.height)
        val unit = side / 100f
        val ox = (this.size.width - side) * 0.5f
        val oy = (this.size.height - side) * 0.5f
        val cx = ox + 50f * unit
        val cy = oy + 50f * unit

        fun ux(v: Float): Float = ox + v * unit
        fun uy(v: Float): Float = oy + v * unit

        // Exact verbatim cubic Bezier path data from ezan-vakti-logo-spec ("Gün")
        val aEdgeX = if (useSmallVariant) 47f else 48f
        val aOuterX = if (useSmallVariant) 21f else 22f
        val aCtrlX = if (useSmallVariant) 32.6f else 33.6f

        val bEdgeX = if (useSmallVariant) 53f else 52f
        val bOuterX = if (useSmallVariant) 79f else 78f
        val bCtrlX = if (useSmallVariant) 67.4f else 66.4f

        pieceAPath.reset()
        pieceAPath.moveTo(ux(aEdgeX), uy(14f))
        pieceAPath.cubicTo(
            ux(aCtrlX), uy(14f),
            ux(aOuterX), uy(25.6f),
            ux(aOuterX), uy(40f)
        )
        pieceAPath.cubicTo(
            ux(aOuterX), uy(54.4f),
            ux(aCtrlX), uy(66f),
            ux(aEdgeX), uy(66f)
        )
        pieceAPath.close()

        pieceBPath.reset()
        pieceBPath.moveTo(ux(bEdgeX), uy(86f))
        pieceBPath.cubicTo(
            ux(bCtrlX), uy(86f),
            ux(bOuterX), uy(74.4f),
            ux(bOuterX), uy(60f)
        )
        pieceBPath.cubicTo(
            ux(bOuterX), uy(45.6f),
            ux(bCtrlX), uy(34f),
            ux(bEdgeX), uy(34f)
        )
        pieceBPath.close()

        val alpha = entranceAlpha.value.coerceIn(0f, 1f)
        if (alpha <= 0.005f) return@Canvas

        // At gapSplit=0 & verticalShear=0, Piece A shifts (+halfGap, +10) and Piece B shifts (-halfGap, -10)
        // uniting into a single perfect circle at (50, 50). At 1f both offsets are strictly 0f.
        val halfGapUnits = 50f - aEdgeX // 2f standard, 3f small variant
        val dxUnits = halfGapUnits * (1f - gapSplit.value)
        val dyUnits = 10f * (1f - verticalShear.value)

        val renderColor = logoColor.copy(alpha = alpha)

        scale(scale = entranceScale.value, pivot = Offset(cx, cy)) {
            rotate(degrees = entranceRotation.value, pivot = Offset(cx, cy)) {
                translate(left = dxUnits * unit, top = dyUnits * unit) {
                    drawPath(path = pieceAPath, color = renderColor)
                }
                translate(left = -dxUnits * unit, top = -dyUnits * unit) {
                    drawPath(path = pieceBPath, color = renderColor)
                }
            }
        }
    }
}

/**
 * Full-screen professional "Gün" launch splash overlay shown on every app entry.
 *
 * Strictly obeys the spec's light/dark theme tokens:
 * - Light theme: background #E8E5DE, logo & wordmark #181A1B
 * - Dark theme:  background #181A1B, logo & wordmark #E8E5DE
 * - Wordmark: lowercase "ezan vakti" in bundled Poppins SemiBold (600)
 */
@Composable
fun VakitFastSplashOverlay(
    darkTheme: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val animLevel = LocalAnimationLevel.current
    val animationsDisabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val skipAll = animationsDisabled || !animLevel.allowsMotion
    val reducedMotion = !animLevel.allowsRichMotion

    val surfaceColor = if (darkTheme) VakitBrandColors.GunInk else VakitBrandColors.GunPaper
    val markColor = if (darkTheme) VakitBrandColors.GunPaper else VakitBrandColors.GunInk

    val wordmarkProgress = remember { Animatable(if (skipAll || reducedMotion) 1f else 0f) }
    val overlayAlpha = remember { Animatable(1f) }
    val overlayScale = remember { Animatable(1f) }

    LaunchedEffect(skipAll, reducedMotion) {
        if (skipAll) {
            onFinished()
            return@LaunchedEffect
        }

        if (reducedMotion) {
            delay(360L)
            overlayAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            )
            onFinished()
            return@LaunchedEffect
        }

        // Let the "Gün" circle-to-split motion land, then reveal "ezan vakti" through a clean baseline mask
        delay(560L)
        wordmarkProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 420, easing = SwissEditorialEase)
        )
        // Brief poised architectural hold so the user appreciates the finished vertical lockup
        delay(360L)
        // Smooth dissolve directly onto the live app screen
        coroutineScope {
            launch {
                overlayAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                )
            }
            launch {
                overlayScale.animateTo(
                    targetValue = 1.028f,
                    animationSpec = tween(durationMillis = 280, easing = SwissQuintOut)
                )
            }
        }
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha.value
                scaleX = overlayScale.value
                scaleY = overlayScale.value
            }
            .background(surfaceColor)
            .testTag("vakit_fast_splash"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Vertical lockup ratio matches spec viewBox="0 0 100 118" (logo 168dp, wordmark ~17.5sp)
            VakitAnimatedEmblem(
                size = 168.dp,
                logoColor = markColor,
                playIntroAnimation = true,
                fastMode = true
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .clipToBounds()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                val wp = wordmarkProgress.value.coerceIn(0f, 1f)
                Text(
                    text = stringResource(R.string.app_name),
                    style = TextStyle(
                        fontFamily = GunWordmarkFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        letterSpacing = (1.1f * (1f - wp)).sp
                    ),
                    color = markColor.copy(alpha = wp),
                    modifier = Modifier.graphicsLayer {
                        translationY = 26f * (1f - wp)
                    }
                )
            }
        }
    }
}
