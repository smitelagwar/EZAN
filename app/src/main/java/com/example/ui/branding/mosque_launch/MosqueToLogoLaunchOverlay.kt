package com.example.ui.branding.mosque_launch

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.model.LaunchSplashPalette
import com.example.ui.branding.logo_morph.PathMorphEngine
import com.example.ui.branding.logo_morph.computeResponsiveLogoSize
import com.example.ui.branding.logo_morph.isSystemReduceMotionEnabled
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalLightweightMode
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Unified flagship launch overlay rendering the Ezan Vakti Monumental Mosque -> Official #26 Logo
 * choreography across all 3 launch speeds:
 *
 * 1. [LaunchSplashMode.EPIC_SETUP] (~4.6s):
 *    - Used as the Grand Finale after first-launch setup (and Settings "Epik İzle" preview).
 *    - Full 4-act transformation: Dawn Külliye -> Parallax Purification -> Golden Light-Blade Cut -> #26 Seal.
 *    - Shows real setup milestone status & subtle bottom hairline progress bar.
 *    - Smart Hold (up to 4.5s) if real Diyanet sync is still running, with gentle breathing halo.
 *
 * 2. [LaunchSplashMode.DAILY_FAST] (~1.1s):
 *    - Used on everyday cold launches (and Settings "Günlük İzle" preview).
 *    - Zero progress bar, zero delay: starts immediately from stylized minaret + dome -> golden slit -> #26 seal
 *      -> brisk rounded-bottom emerald curtain lift onto the live Home screen.
 *
 * 3. [LaunchSplashMode.INSTANT_SEAL] (~0.45s):
 *    - Used when user selects "Anında (0.45 sn)" in Settings or when reduced motion is preferred.
 *
 * Audio Policy: Strictly silent (never interrupts media/calls); uses refined tactile micro-haptics only.
 */
@Composable
fun MosqueToLogoLaunchOverlay(
    mode: LaunchSplashMode,
    palette: LaunchSplashPalette = LaunchSplashPalette.EMERALD_SAND,
    isBackgroundSyncing: Boolean = false,
    isPreview: Boolean = false,
    onBackdropOpaque: () -> Unit = {},
    onStartHomeReveal: () -> Unit = {},
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val animLevel = LocalAnimationLevel.current
    val isLightweight = LocalLightweightMode.current

    val latestSyncing by rememberUpdatedState(isBackgroundSyncing)
    val latestOnBackdropOpaque by rememberUpdatedState(onBackdropOpaque)
    val latestOnStartHomeReveal by rememberUpdatedState(onStartHomeReveal)
    val latestOnFinished by rememberUpdatedState(onFinished)

    val systemReduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val useReduceMotionFallback = !isPreview && (systemReduceMotion || !animLevel.allowsMotion)

    // Lock system Back during actual onboarding finale; allow dismissal during Settings preview
    BackHandler(enabled = true) {
        if (isPreview) {
            latestOnFinished()
        }
    }

    // Background/Resume guard: skip cleanly if user backgrounded the app > 1.5s mid-launch
    var backgroundedAtElapsedMs by remember { mutableLongStateOf(0L) }
    var dismissedEarly by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        backgroundedAtElapsedMs = SystemClock.elapsedRealtime()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (backgroundedAtElapsedMs > 0L) {
            val awayMs = SystemClock.elapsedRealtime() - backgroundedAtElapsedMs
            backgroundedAtElapsedMs = 0L
            if (awayMs > MosqueLaunchChoreography.BACKGROUND_SKIP_THRESHOLD_MS) {
                dismissedEarly = true
                latestOnBackdropOpaque()
                latestOnStartHomeReveal()
                latestOnFinished()
            }
        }
    }

    val paletteSpec = remember(palette) { LaunchStagePaletteSpec.forPalette(palette) }

    // Continuous normalized timeline driver (0f..1f) + explicit Smart Hold curtain/breath drivers
    val backdropAlpha = remember(mode) {
        Animatable(if (mode == LaunchSplashMode.EPIC_SETUP && !isPreview) 0f else 1f)
    }
    val timelineProgress = remember(mode) { Animatable(0f) }
    val smartHoldBreathScale = remember { Animatable(1f) }
    val explicitCurtainLift = remember { Animatable(0f) }
    var useExplicitCurtain by remember { mutableStateOf(false) }

    LaunchedEffect(mode, palette, useReduceMotionFallback) {
        if (dismissedEarly) return@LaunchedEffect

        if (useReduceMotionFallback) {
            // Dignified zero-motion fallback when animations are disabled
            if (mode == LaunchSplashMode.EPIC_SETUP) {
                backdropAlpha.snapTo(1f)
                latestOnBackdropOpaque()
                timelineProgress.snapTo(0.84f)
                delay(520L)
                latestOnStartHomeReveal()
                backdropAlpha.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
            } else {
                latestOnBackdropOpaque()
                latestOnStartHomeReveal()
            }
            if (!dismissedEarly) latestOnFinished()
            return@LaunchedEffect
        }

        // Smooth entrance opacity for Epic finale over Onboarding Step 5
        if (mode == LaunchSplashMode.EPIC_SETUP && !isPreview) {
            backdropAlpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
            latestOnBackdropOpaque()
        } else {
            backdropAlpha.snapTo(1f)
            latestOnBackdropOpaque()
        }

        when (mode) {
            LaunchSplashMode.EPIC_SETUP -> {
                val mainPhaseEnd = 0.90f
                val mainPhaseMs = (mode.totalDurationMs * mainPhaseEnd).toInt()
                val curtainPhaseMs = (mode.totalDurationMs * (1f - mainPhaseEnd)).toInt().coerceAtLeast(380)

                var slitHapticFired = false
                var sealHapticFired = false

                // Drive Acts 1 -> 4A (0.00 -> 0.90) continuously at native refresh rate
                timelineProgress.animateTo(
                    targetValue = mainPhaseEnd,
                    animationSpec = tween(durationMillis = mainPhaseMs, easing = LinearEasing)
                ) {
                    if (!slitHapticFired && value >= MosqueLaunchChoreography.EPIC_SLIT_HAPTIC_PROGRESS) {
                        slitHapticFired = true
                        performSlitCutHaptic(view)
                    }
                    if (!sealHapticFired && value >= MosqueLaunchChoreography.EPIC_SEAL_HAPTIC_PROGRESS) {
                        sealHapticFired = true
                        performSealLockHaptic(view)
                    }
                }

                // Real-data Smart Hold: if Diyanet sync is still active on first setup, hold calmly on #26
                if (!isPreview && latestSyncing && !dismissedEarly) {
                    val waitStart = SystemClock.elapsedRealtime()
                    while (latestSyncing &&
                        !dismissedEarly &&
                        (SystemClock.elapsedRealtime() - waitStart) < MosqueLaunchChoreography.SMART_HOLD_MAX_WAIT_MS
                    ) {
                        smartHoldBreathScale.animateTo(1.028f, tween(560, easing = FastOutSlowInEasing))
                        if (!latestSyncing || dismissedEarly) break
                        smartHoldBreathScale.animateTo(1.0f, tween(560, easing = FastOutSlowInEasing))
                    }
                    smartHoldBreathScale.animateTo(1.0f, tween(140, easing = FastOutSlowInEasing))
                }

                if (dismissedEarly) return@LaunchedEffect

                // Act 4B: Rounded-bottom emerald curtain glides upward unveiling the live Home screen
                performCurtainReleaseHaptic(view)
                latestOnStartHomeReveal()
                useExplicitCurtain = true
                explicitCurtainLift.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = curtainPhaseMs,
                        easing = PathMorphEngine.CurtainRevealEasing
                    )
                )
            }

            LaunchSplashMode.DAILY_FAST -> {
                var sealHapticFired = false
                var revealTriggered = false
                timelineProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = mode.totalDurationMs.toInt(),
                        easing = LinearEasing
                    )
                ) {
                    if (!sealHapticFired && value >= MosqueLaunchChoreography.DAILY_SEAL_HAPTIC_PROGRESS) {
                        sealHapticFired = true
                        performSealLockHaptic(view)
                    }
                    if (!revealTriggered && value >= 0.76f) {
                        revealTriggered = true
                        latestOnStartHomeReveal()
                    }
                }
            }

            LaunchSplashMode.INSTANT_SEAL -> {
                var revealTriggered = false
                timelineProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = mode.totalDurationMs.toInt(),
                        easing = LinearEasing
                    )
                ) {
                    if (!revealTriggered && value >= 0.52f) {
                        revealTriggered = true
                        latestOnStartHomeReveal()
                    }
                }
            }
        }

        if (!dismissedEarly) {
            latestOnFinished()
        }
    }

    val frameProvider: () -> MosqueLaunchFrameState = remember(mode, isLightweight) {
        {
            MosqueLaunchChoreography.evaluate(
                mode = mode,
                rawProgress = timelineProgress.value,
                curtainOverride = if (useExplicitCurtain) explicitCurtainLift.value else null,
                isLightweight = isLightweight
            )
        }
    }

    // Discrete derived states so Composition ONLY runs when a milestone text changes or rail toggles,
    // NOT 60-120 times per second!
    val milestoneStatusLabel by remember(mode, isLightweight) {
        androidx.compose.runtime.derivedStateOf {
            frameProvider().statusLabel
        }
    }
    val showProgressRail = mode == LaunchSplashMode.EPIC_SETUP

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag(if (isPreview) "mosque_launch_preview_overlay" else "mosque_launch_overlay")
    ) {
        val stageSize = computeResponsiveLogoSize(maxWidth, maxHeight)

        // Full-screen architectural curtain gliding upward cleanly to unveil the live screen underneath
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val lift = frameProvider().curtainLiftProgress.coerceIn(0f, 1f)
                    alpha = backdropAlpha.value
                    translationY = -size.height * lift
                    if (lift > 0.005f) {
                        val bottomCornerPx = (38f * lift).dp.toPx()
                        shape = RoundedCornerShape(
                            topStart = 0f,
                            topEnd = 0f,
                            bottomStart = bottomCornerPx,
                            bottomEnd = bottomCornerPx
                        )
                        clip = true
                    } else {
                        clip = false
                    }
                }
                .background(paletteSpec.skyMid)
        ) {
            // 1. Atmospheric Sky Canopy + Volumetric Dawn Beams + Starfield (Draw-phase only)
            MosqueLaunchBackdropCanvas(
                frameProvider = frameProvider,
                paletteSpec = paletteSpec,
                focalCenterYFraction = 0.45f,
                isLightweight = isLightweight,
                modifier = Modifier.fillMaxSize()
            )

            // 2. Centered Monumental Mosque -> Official #26 Logo Hero Stage + Wordmark
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(stageSize)
                        .graphicsLayer {
                            val breath = smartHoldBreathScale.value
                            scaleX = breath
                            scaleY = breath
                        },
                    contentAlignment = Alignment.Center
                ) {
                    MosqueToLogoHeroCanvas(
                        frameProvider = frameProvider,
                        paletteSpec = paletteSpec,
                        stageSize = stageSize,
                        isLightweight = isLightweight,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Fixed-height brand wordmark slot animated strictly on GPU graphicsLayer
                Box(
                    modifier = Modifier.height(42.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.graphicsLayer {
                            val f = frameProvider()
                            alpha = f.wordmarkAlpha
                            translationY = f.wordmarkOffsetDp.dp.toPx()
                        }
                    ) {
                        Text(
                            text = "Ezan Vakti",
                            style = TextStyle(
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 25.sp,
                                letterSpacing = (-0.2).sp
                            ),
                            color = paletteSpec.wordmarkColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.testTag("mosque_launch_wordmark")
                        )
                    }
                }
            }

            // 3. Real-data bottom hairline progress rail (STRICTLY EPIC_SETUP only; GPU scaleX fill)
            if (showProgressRail) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 32.dp, vertical = 28.dp)
                        .widthIn(max = 320.dp)
                        .fillMaxWidth()
                        .graphicsLayer { alpha = frameProvider().progressRailAlpha }
                        .testTag("mosque_launch_progress_rail")
                ) {
                    AnimatedContent(
                        targetState = milestoneStatusLabel,
                        transitionSpec = {
                            fadeIn(tween(170, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(120, easing = FastOutSlowInEasing))
                        },
                        label = "mosque_launch_milestone_label"
                    ) { label ->
                        Text(
                            text = label,
                            style = TextStyle(
                                fontFamily = PlusJakartaSansFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.5.sp,
                                letterSpacing = 0.1.sp
                            ),
                            color = paletteSpec.statusTextColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(paletteSpec.progressTrackColor)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                                    scaleX = frameProvider().progressRailFraction.coerceIn(0.02f, 1f)
                                }
                                .background(paletteSpec.progressFillColor)
                        )
                    }
                }
            }

            // 4. Optional top-end "Kapat" pill ONLY when triggered from Settings Preview
            if (isPreview) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = {
                            dismissedEarly = true
                            latestOnFinished()
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = if (paletteSpec.isLightSurface) {
                            paletteSpec.silhouettePrimary.copy(alpha = 0.10f)
                        } else {
                            paletteSpec.silhouettePrimary.copy(alpha = 0.16f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = paletteSpec.silhouettePrimary.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier.testTag("mosque_launch_preview_close_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Kapat",
                                style = TextStyle(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                ),
                                color = paletteSpec.wordmarkColor
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun performSlitCutHaptic(view: android.view.View) {
    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

private fun performSealLockHaptic(view: android.view.View) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    view.performHapticFeedback(constant)
}

private fun performCurtainReleaseHaptic(view: android.view.View) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.GESTURE_END
    } else {
        HapticFeedbackConstants.CONTEXT_CLICK
    }
    view.performHapticFeedback(constant)
}
