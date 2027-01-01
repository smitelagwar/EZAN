package com.example.ui.branding.logo_morph

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Exact 15-stage crescendo choreography specification for Mode B (Section 5.2).
 */
data class FinaleStage(
    val startMs: Long,
    val endMs: Long,
    val fromIndex: Int,
    val toIndex: Int,
    val isMorph: Boolean,
    val statusText: String,
    val isBrandWordmark: Boolean = false,
    val useFinalEasing: Boolean = false
) {
    val durationMs: Int get() = (endMs - startMs).toInt()
}

object OnboardingFinaleTimeline {
    const val STAGE_ENTRANCE_MS = 300
    const val FINALE_SEAL_HAPTIC_MS = 3220L
    const val FINALE_COMPLETE_MS = 3620L
    const val SMART_HOLD_MAX_WAIT_MS = 4500L
    const val SMART_HOLD_BREATH_HALF_PERIOD_MS = 600 // 1200ms full cycle (1.0 <-> 1.03)
    const val CURTAIN_REVEAL_TOTAL_MS = 600
    const val BACKGROUND_SKIP_THRESHOLD_MS = 1500L

    /**
     * Exact Section 5.2 timeline table:
     * 300ms..3620ms crescendo -> #13->#26 easeOutExpo -> #26 Hero Hold.
     */
    val stages: List<FinaleStage> = listOf(
        FinaleStage(300L, 450L, 0, 0, isMorph = false, statusText = "Ayarlarınız kaydediliyor"),
        FinaleStage(450L, 780L, 0, 1, isMorph = true, statusText = "Ayarlarınız kaydediliyor"),
        FinaleStage(780L, 880L, 1, 1, isMorph = false, statusText = "Vakitler hesaplanıyor"),
        FinaleStage(880L, 1160L, 1, 2, isMorph = true, statusText = "Vakitler hesaplanıyor"),
        FinaleStage(1160L, 1240L, 2, 2, isMorph = false, statusText = "Vakitler hesaplanıyor"),
        FinaleStage(1240L, 1500L, 2, 3, isMorph = true, statusText = "Vakitler hesaplanıyor"),
        FinaleStage(1500L, 1570L, 3, 3, isMorph = false, statusText = "Bildirimler hazırlanıyor"),
        FinaleStage(1570L, 1820L, 3, 4, isMorph = true, statusText = "Bildirimler hazırlanıyor"),
        FinaleStage(1820L, 1890L, 4, 4, isMorph = false, statusText = "Bildirimler hazırlanıyor"),
        FinaleStage(1890L, 2150L, 4, 5, isMorph = true, statusText = "Bildirimler hazırlanıyor"),
        FinaleStage(2150L, 2240L, 5, 5, isMorph = false, statusText = "Ezan Vakti hazır"),
        FinaleStage(2240L, 2540L, 5, 6, isMorph = true, statusText = "Ezan Vakti hazır"),
        FinaleStage(2540L, 2700L, 6, 6, isMorph = false, statusText = "Ezan Vakti hazır"),
        FinaleStage(
            startMs = 2700L,
            endMs = 3220L,
            fromIndex = 6,
            toIndex = 7,
            isMorph = true,
            statusText = "Ezan Vakti",
            isBrandWordmark = true,
            useFinalEasing = true
        ),
        FinaleStage(
            startMs = 3220L,
            endMs = 3620L,
            fromIndex = 7,
            toIndex = 7,
            isMorph = false,
            statusText = "Ezan Vakti",
            isBrandWordmark = true
        )
    )
}

/**
 * Mode B — Grand Finale & Home Screen Transition Overlay (Section 5.2).
 *
 * Orchestrates:
 * - Immediate persistence hook at t = 0ms (already executed by caller before showing overlay)
 * - BackHandler lock during sequence (Problem 8)
 * - Background/Resume guard: skips cleanly to Home if user left for > 1.5s (Problem 7)
 * - Reduce Motion dignified fallback: #26 350ms fade-in + 600ms hold + clean fade reveal (Problem 9)
 * - Exact 300ms..3620ms 8-icon crescendo with soft-fade status messages & 2 exact haptic cues
 * - Smart Hold (scale 1.0 <-> 1.03, 1200ms period) up to 4500ms if background sync still active (Problem 5)
 * - Phase 4 Architectural Curtain Reveal ("Mühürlü Yükseliş ve Kademeli Perde Açılışı") triggering
 *   staggered lift on the live Home screen underneath.
 */
@Composable
fun OnboardingFinaleOverlay(
    stageTheme: LogoStageTheme,
    isBackgroundSyncing: Boolean,
    onBackdropOpaque: () -> Unit,
    onStartHomeReveal: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val animLevel = LocalAnimationLevel.current

    val latestSyncing by rememberUpdatedState(isBackgroundSyncing)
    val latestOnBackdropOpaque by rememberUpdatedState(onBackdropOpaque)
    val latestOnStartHomeReveal by rememberUpdatedState(onStartHomeReveal)
    val latestOnFinished by rememberUpdatedState(onFinished)

    val systemReduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val useReduceMotionPath = systemReduceMotion || !animLevel.allowsRichMotion

    // Lock system Back button throughout the entire Grand Finale (Problem 8)
    BackHandler(enabled = true) { /* Intentionally locked during finale transition */ }

    // Background/Resume guard (Problem 7): skip straight to Home if backgrounded > 1.5s
    var backgroundedAtElapsedMs by remember { mutableLongStateOf(0L) }
    var skippedDueToBackground by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        backgroundedAtElapsedMs = SystemClock.elapsedRealtime()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (backgroundedAtElapsedMs > 0L) {
            val awayMs = SystemClock.elapsedRealtime() - backgroundedAtElapsedMs
            backgroundedAtElapsedMs = 0L
            if (awayMs > OnboardingFinaleTimeline.BACKGROUND_SKIP_THRESHOLD_MS) {
                skippedDueToBackground = true
                latestOnBackdropOpaque()
                latestOnStartHomeReveal()
                latestOnFinished()
            }
        }
    }

    var sequence by remember { mutableStateOf<PathMorphEngine.PrecomputedMorphSequence?>(null) }

    // Draw-phase animation drivers
    val backdropAlpha = remember { Animatable(0f) }
    val curtainLiftProgress = remember { Animatable(0f) }
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.88f) }
    val logoTranslateYDp = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val morphRawProgress = remember { Animatable(0f) }

    var fromIndex by remember { mutableIntStateOf(LogoPaths.INDEX_MIHRAP) }
    var toIndex by remember { mutableIntStateOf(LogoPaths.INDEX_MIHRAP) }
    var activeEasing by remember { mutableStateOf<Easing>(PathMorphEngine.StandardMorphEasing) }
    var currentStatusText by remember { mutableStateOf("Ayarlarınız kaydediliyor") }
    var isBrandTitleActive by remember { mutableStateOf(false) }

    LaunchedEffect(useReduceMotionPath) {
        if (skippedDueToBackground) return@LaunchedEffect

        // Precompute geometry off the main thread immediately (takes < 2ms, runs in parallel with entrance)
        val seq = withContext(Dispatchers.Default) {
            PathMorphEngine.getOrCreateSequence(PathMorphEngine.DEFAULT_SAMPLE_COUNT)
        }
        sequence = seq

        if (useReduceMotionPath) {
            // Problem 9: Reduce Motion path — #26 fades in 350ms, holds 600ms, fades cleanly to Home
            fromIndex = LogoPaths.INDEX_OFFICIAL_LOGO
            toIndex = LogoPaths.INDEX_OFFICIAL_LOGO
            currentStatusText = "Ezan Vakti"
            isBrandTitleActive = true
            logoScale.snapTo(1f)
            backdropAlpha.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
            latestOnBackdropOpaque()
            coroutineScope {
                launch { logoAlpha.animateTo(1f, tween(350, easing = FastOutSlowInEasing)) }
                launch { textAlpha.animateTo(1f, tween(350, easing = FastOutSlowInEasing)) }
            }
            delay(600L)
            latestOnStartHomeReveal()
            coroutineScope {
                launch { backdropAlpha.animateTo(0f, tween(280, easing = FastOutSlowInEasing)) }
                launch { logoAlpha.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
                launch { textAlpha.animateTo(0f, tween(180, easing = FastOutSlowInEasing)) }
            }
            if (!skippedDueToBackground) {
                latestOnFinished()
            }
            return@LaunchedEffect
        }

        // ---------------------------------------------------------------------
        // Step 2 (t = 0ms – 300ms): Emerald stage enters & #09 Mihrap emerges
        // ---------------------------------------------------------------------
        fromIndex = LogoPaths.INDEX_MIHRAP
        toIndex = LogoPaths.INDEX_MIHRAP
        currentStatusText = "Ayarlarınız kaydediliyor"
        isBrandTitleActive = false

        coroutineScope {
            launch {
                backdropAlpha.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
                // Once backdrop is 100% opaque, unmount onboarding wizard & pre-mount Home underneath
                latestOnBackdropOpaque()
            }
            launch {
                logoAlpha.animateTo(1f, tween(OnboardingFinaleTimeline.STAGE_ENTRANCE_MS, easing = FastOutSlowInEasing))
            }
            launch {
                logoScale.animateTo(1f, tween(OnboardingFinaleTimeline.STAGE_ENTRANCE_MS, easing = PathMorphEngine.FinalSealEasing))
            }
            launch {
                delay(120L)
                textAlpha.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
            }
        }

        // ---------------------------------------------------------------------
        // Step 3 (t = 300ms – 3620ms): Crescendo 8-Icon Morph Sequence
        // ---------------------------------------------------------------------
        for (stage in OnboardingFinaleTimeline.stages) {
            if (skippedDueToBackground) return@LaunchedEffect

            currentStatusText = stage.statusText
            isBrandTitleActive = stage.isBrandWordmark
            fromIndex = stage.fromIndex
            toIndex = stage.toIndex

            if (stage.isMorph) {
                activeEasing = if (stage.useFinalEasing) {
                    PathMorphEngine.FinalSealEasing
                } else {
                    PathMorphEngine.StandardMorphEasing
                }
                morphRawProgress.snapTo(0f)
                morphRawProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = stage.durationMs, easing = LinearEasing)
                )
                // Trigger Haptic 1 at exact #13 -> #26 lock-in moment (t = 3220ms)
                if (stage.fromIndex == LogoPaths.INDEX_HILAL_CORE &&
                    stage.toIndex == LogoPaths.INDEX_OFFICIAL_LOGO
                ) {
                    performLockInHaptic(view)
                }
            } else {
                morphRawProgress.snapTo(0f)
                delay(stage.durationMs.toLong())
            }
        }

        // ---------------------------------------------------------------------
        // Smart Hold (Problem 5): Calm breathing (1.0 <-> 1.03, 1200ms) if API still busy
        // Capped strictly at 4500ms so offline fallback always opens Home cleanly.
        // ---------------------------------------------------------------------
        if (latestSyncing && !skippedDueToBackground) {
            val waitStart = SystemClock.elapsedRealtime()
            while (latestSyncing &&
                !skippedDueToBackground &&
                (SystemClock.elapsedRealtime() - waitStart) < OnboardingFinaleTimeline.SMART_HOLD_MAX_WAIT_MS
            ) {
                logoScale.animateTo(
                    targetValue = 1.03f,
                    animationSpec = tween(
                        durationMillis = OnboardingFinaleTimeline.SMART_HOLD_BREATH_HALF_PERIOD_MS,
                        easing = FastOutSlowInEasing
                    )
                )
                if (!latestSyncing || skippedDueToBackground) break
                logoScale.animateTo(
                    targetValue = 1.0f,
                    animationSpec = tween(
                        durationMillis = OnboardingFinaleTimeline.SMART_HOLD_BREATH_HALF_PERIOD_MS,
                        easing = FastOutSlowInEasing
                    )
                )
            }
            logoScale.animateTo(1.0f, tween(140, easing = FastOutSlowInEasing))
        }

        if (skippedDueToBackground) return@LaunchedEffect

        // ---------------------------------------------------------------------
        // Step 4 (t = 3620ms – 4220ms, 600ms): Emerald Curtain Reveal + Staggered Home Lift
        // ---------------------------------------------------------------------
        performRevealSuccessHaptic(view)
        latestOnStartHomeReveal()

        coroutineScope {
            // Phase 4A (0..220ms): Wordmark fades in 150ms; logo anticipates (1.0 -> 0.95) then lifts up
            launch {
                textAlpha.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
            }
            launch {
                logoScale.animateTo(0.95f, tween(100, easing = FastOutSlowInEasing))
                coroutineScope {
                    launch {
                        logoScale.animateTo(0.84f, tween(180, easing = PathMorphEngine.CurtainRevealEasing))
                    }
                    launch {
                        logoTranslateYDp.animateTo(-44f, tween(180, easing = PathMorphEngine.CurtainRevealEasing))
                    }
                    launch {
                        logoAlpha.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
                    }
                }
            }

            // Phase 4B (120..520ms): Emerald architectural curtain glides upward revealing live Home
            launch {
                delay(120L)
                curtainLiftProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 400,
                        easing = PathMorphEngine.CurtainRevealEasing
                    )
                )
            }
        }

        if (!skippedDueToBackground) {
            latestOnFinished()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("onboarding_finale_overlay")
    ) {
        val isLightweight = com.example.ui.theme.LocalLightweightMode.current
        val logoSize = computeResponsiveLogoSize(maxWidth, maxHeight)
        val curtainRoundedShape = remember {
            RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
        }

        // Full-screen Brand Emerald (or Night Black) architectural curtain that glides upward in Phase 4B
        // Strictly GPU graphicsLayer-driven -> 0 recompositions during curtain lift!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val lift = curtainLiftProgress.value.coerceIn(0f, 1f)
                    alpha = backdropAlpha.value
                    translationY = -size.height * lift
                    if (!isLightweight && lift > 0.005f) {
                        shape = curtainRoundedShape
                        clip = true
                    } else {
                        clip = false
                    }
                }
                .background(stageTheme.background),
            contentAlignment = Alignment.Center
        ) {
            LuminousStageBackdrop(
                stageTheme = stageTheme,
                focalCenterYFraction = 0.46f,
                modifier = Modifier.fillMaxSize()
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp)
            ) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        translationY = logoTranslateYDp.value.dp.toPx()
                    },
                    contentAlignment = Alignment.Center
                ) {
                    val loadedSeq = sequence
                    if (loadedSeq != null) {
                        val raw = morphRawProgress.value
                        val eased = if (fromIndex == toIndex) 0f else activeEasing.transform(raw)
                        LogoMorphCanvas(
                            sequence = loadedSeq,
                            renderState = MorphRenderState(
                                fromIndex = fromIndex,
                                toIndex = toIndex,
                                rawProgress = raw,
                                easedProgress = eased,
                                enableKineticBreath = !useReduceMotionPath,
                                externalScale = logoScale.value,
                                externalAlpha = logoAlpha.value
                            ),
                            iconFillColor = stageTheme.iconFill,
                            logoSize = logoSize
                        )
                    } else {
                        OfficialMinaretDomeMark(
                            logoSize = logoSize,
                            iconFillColor = stageTheme.iconFill,
                            scaleFactor = logoScale.value,
                            alpha = logoAlpha.value
                        )
                    }
                }

                // Problem 10: Fixed-height slot exactly 32dp below stage so logo never jumps on text changes
                Spacer(modifier = Modifier.height(32.dp))

                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .graphicsLayer { alpha = textAlpha.value },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = currentStatusText to isBrandTitleActive,
                        transitionSpec = {
                            fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(140, easing = FastOutSlowInEasing))
                        },
                        label = "finale_status_text"
                    ) { (label, isBrandTitle) ->
                        Text(
                            text = label,
                            style = if (isBrandTitle) {
                                TextStyle(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 25.sp,
                                    letterSpacing = (-0.1).sp
                                )
                            } else {
                                TextStyle(
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 15.sp,
                                    letterSpacing = 0.1.sp
                                )
                            },
                            color = if (isBrandTitle) stageTheme.iconFill else stageTheme.statusText,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.testTag("finale_status_label")
                        )
                    }
                }
            }
        }
    }
}

private fun performLockInHaptic(view: android.view.View) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    view.performHapticFeedback(constant)
}

private fun performRevealSuccessHaptic(view: android.view.View) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.GESTURE_END
    } else {
        HapticFeedbackConstants.CONTEXT_CLICK
    }
    view.performHapticFeedback(constant)
}
