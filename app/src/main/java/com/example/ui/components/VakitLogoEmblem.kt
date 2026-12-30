package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.branding.logo_morph.LogoMorphPalette
import com.example.ui.branding.logo_morph.LogoStageTheme
import com.example.ui.branding.logo_morph.LuminousStageBackdrop
import com.example.ui.branding.logo_morph.OfficialMinaretDomeMark
import com.example.ui.branding.logo_morph.PathMorphEngine
import com.example.ui.branding.logo_morph.computeResponsiveLogoSize
import com.example.ui.branding.logo_morph.isSystemReduceMotionEnabled
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Brand colors combining the official Ezan Vakti #26 architectural palette
 * (Marka Zümrüt #0F3D34, Sıcak Kum #E8DFC8, Gece Siyahı #111214) with existing
 * UI tokens used across Settings and Wizard steps.
 */
object VakitBrandColors {
    // Official Ezan Vakti Logo Morphing Spec Tokens (Section 6.1)
    val BrandEmerald = LogoMorphPalette.BrandEmerald
    val WarmSand = LogoMorphPalette.WarmSand
    val NightBlack = LogoMorphPalette.NightBlack
    val OffWhite = LogoMorphPalette.OffWhite
    val EditorialStone = LogoMorphPalette.EditorialStone
    val CharcoalInk = LogoMorphPalette.CharcoalInk

    // Preserved tokens referenced by existing screens
    val GunInk = Color(0xFF181A1B)
    val GunPaper = Color(0xFFE8E5DE)

    val ObsidianDeep = GunInk
    val ObsidianSurface = Color(0xFF202325)
    val ObsidianCard = Color(0xFF222628)
    val ObsidianBorder = Color(0xFF33383B)

    // Subtle step accent colors used in OOBE wizard steps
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
 * Bundled Google Font: Poppins SemiBold (600) preserved for legacy lockup callers.
 */
val GunWordmarkFontFamily = FontFamily(
    Font(R.font.poppins, FontWeight.SemiBold)
)

/**
 * Official #26 Minare & Çeyrek Kubbe animated emblem wrapper.
 * Renders pure flat solid fill with zero shadows, gradients, or strokes.
 */
@Composable
fun VakitAnimatedEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 216.dp,
    logoColor: Color = VakitBrandColors.WarmSand,
    playIntroAnimation: Boolean = true,
    fastMode: Boolean = false,
    enableBreathing: Boolean = false,
    onIntroFinished: () -> Unit = {}
) {
    val context = LocalContext.current
    val animLevel = LocalAnimationLevel.current
    val animationsDisabled = remember(context) { isSystemReduceMotionEnabled(context) }
    val skipIntro = !playIntroAnimation || animationsDisabled || !animLevel.allowsMotion

    val entranceAlpha = remember { Animatable(if (skipIntro) 1f else 0f) }
    val entranceScale = remember { Animatable(if (skipIntro) 1f else 0.90f) }

    LaunchedEffect(playIntroAnimation, fastMode, animationsDisabled, animLevel) {
        if (skipIntro) {
            entranceAlpha.snapTo(1f)
            entranceScale.snapTo(1f)
            onIntroFinished()
            return@LaunchedEffect
        }
        entranceAlpha.snapTo(0f)
        entranceScale.snapTo(0.90f)
        val dur = if (fastMode) 240 else 360
        coroutineScope {
            launch { entranceAlpha.animateTo(1f, tween(dur, easing = FastOutSlowInEasing)) }
            launch { entranceScale.animateTo(1f, tween(dur, easing = PathMorphEngine.FinalSealEasing)) }
        }
        onIntroFinished()
    }

    OfficialMinaretDomeMark(
        logoSize = size,
        iconFillColor = logoColor,
        scaleFactor = entranceScale.value,
        alpha = entranceAlpha.value,
        modifier = modifier.testTag("vakit_animated_emblem")
    )
}

/**
 * Mode C — Daily Fast Cold Launch Overlay (Section 1: 450ms–600ms total).
 *
 * Shown ONLY on normal returning cold launches after onboarding is completed.
 * Never repeats the 8-icon morph sequence so users reach prayer times immediately:
 * - Seamless Brand Emerald (#0F3D34) + Warm Sand (#E8DFC8) stage matching Native Splash (zero flash)
 * - Official #26 Minare & Çeyrek Kubbe micro-animation (240ms) + poised hold (120ms) + crisp fade (160ms) = 520ms
 */
@Composable
fun VakitFastSplashOverlay(
    darkTheme: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val animLevel = LocalAnimationLevel.current
    val animationsDisabled = remember(context) { isSystemReduceMotionEnabled(context) }

    val skipAll = animationsDisabled || !animLevel.allowsMotion
    val reducedMotion = !animLevel.allowsRichMotion

    // Brand Emerald default seamlessly continues from Android Native Splash (#0F3D34) with zero flash
    val stageTheme = LogoStageTheme.BrandEmerald

    val logoAlpha = remember { Animatable(if (skipAll || reducedMotion) 1f else 0f) }
    val logoScale = remember { Animatable(if (skipAll || reducedMotion) 1f else 0.92f) }
    val wordmarkProgress = remember { Animatable(if (skipAll || reducedMotion) 1f else 0f) }
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(skipAll, reducedMotion) {
        if (skipAll) {
            onFinished()
            return@LaunchedEffect
        }

        if (reducedMotion) {
            // Concise reduced-motion fade (~450ms total)
            delay(270L)
            overlayAlpha.animateTo(0f, tween(180, easing = FastOutSlowInEasing))
            onFinished()
            return@LaunchedEffect
        }

        // Mode C exact 520ms total (within 450ms-600ms spec budget):
        // 0..240ms: #26 logo micro-reveal + wordmark rise
        coroutineScope {
            launch { logoAlpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing)) }
            launch { logoScale.animateTo(1f, tween(240, easing = PathMorphEngine.FinalSealEasing)) }
            launch {
                delay(60L)
                wordmarkProgress.animateTo(1f, tween(180, easing = PathMorphEngine.FinalSealEasing))
            }
        }
        // 240..360ms: Crisp architectural poise (120ms)
        delay(120L)
        // 360..520ms: Clean dissolve onto live Home screen (160ms)
        overlayAlpha.animateTo(0f, tween(160, easing = FastOutSlowInEasing))
        onFinished()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(stageTheme.background)
            .testTag("vakit_fast_splash"),
        contentAlignment = Alignment.Center
    ) {
        val logoSize = computeResponsiveLogoSize(maxWidth, maxHeight)
        LuminousStageBackdrop(
            stageTheme = stageTheme,
            focalCenterYFraction = 0.46f,
            intensity = 0.92f,
            modifier = Modifier.fillMaxSize()
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            OfficialMinaretDomeMark(
                logoSize = logoSize,
                iconFillColor = stageTheme.iconFill,
                scaleFactor = logoScale.value,
                alpha = logoAlpha.value
            )
            Spacer(modifier = Modifier.height(22.dp))
            Box(
                modifier = Modifier
                    .clipToBounds()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                val wp = wordmarkProgress.value.coerceIn(0f, 1f)
                Text(
                    text = "Ezan Vakti",
                    style = TextStyle(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 24.sp,
                        letterSpacing = 0.sp
                    ),
                    color = stageTheme.iconFill.copy(alpha = wp),
                    modifier = Modifier.graphicsLayer {
                        translationY = 14f * (1f - wp)
                    }
                )
            }
        }
    }
}
