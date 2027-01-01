package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.TurkeyBoundaryRepository
import com.example.model.DistrictOption
import com.example.model.LocalityOption
import com.example.model.PlaceSearchResult
import com.example.model.ThemeMode
import com.example.model.TurkishCity
import com.example.ui.VakitUiState
import com.example.ui.branding.logo_morph.LogoStageTheme
import com.example.ui.branding.logo_morph.LuminousStageBackdrop
import com.example.ui.branding.logo_morph.OfficialMinaretDomeMark
import com.example.ui.branding.logo_morph.PathMorphEngine
import com.example.ui.branding.logo_morph.WelcomeLogoMorphLoop
import com.example.ui.branding.logo_morph.computeResponsiveLogoSize
import com.example.ui.branding.logo_morph.isSystemReduceMotionEnabled
import com.example.ui.components.VakitBrandColors
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private val WizardQuintOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

enum class OnboardingStep(
    val stepIndex: Int,
    val key: String,
    val accentColor: Color
) {
    WELCOME(0, "welcome", VakitBrandColors.WarmSand),
    LOCATION(1, "location", VakitBrandColors.EmeraldStart),
    AUDIO(2, "audio", VakitBrandColors.GoldStart),
    PERMISSIONS(3, "permissions", VakitBrandColors.SapphireStart),
    PERSONALIZE(4, "personalize", VakitBrandColors.CoralStart);

    fun next(): OnboardingStep? = entries.getOrNull(stepIndex + 1)
    fun previous(): OnboardingStep? = entries.getOrNull(stepIndex - 1)
}

@Composable
fun OnboardingWizardScreen(
    state: VakitUiState,
    isReplayMode: Boolean,
    isExitingToFinale: Boolean = false,
    onDismissReplay: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectProvince: (TurkishCity) -> Unit,
    onSelectDistrict: (DistrictOption) -> Unit,
    onConfirmLocality: (LocalityOption) -> Unit,
    onConfirmPlaceResult: (PlaceSearchResult) -> Unit,
    onBackToProvinces: () -> Unit,
    onBackToDistricts: () -> Unit,
    onResetSelectedLocation: () -> Unit,
    onStepBackFromConfirmedLocation: () -> Unit = onResetSelectedLocation,
    onRequestGpsHelp: () -> Unit,
    onToggleBuiltInPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit,
    onChangeEzanVolumePercent: (Int) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit,
    onTogglePreReminder: (Boolean) -> Unit,
    onToggleAutoSilent: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onOpenFullScreenAlarmSettings: () -> Unit = {},
    onToggleUseAlarmClock: (Boolean) -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onRequestDndPolicyAccess: () -> Unit = {},
    onRequestLocationPermission: () -> Unit = {},
    onOpenLiveUpdateSettings: () -> Unit = {},
    onOpenOemStepSetting: (com.example.alarm.OemBatteryBrand, com.example.alarm.OemStepActionType, String) -> Unit = { _, _, _ -> },
    onOpenAppDetailsSettings: () -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleElderlyReadingMode: (Boolean) -> Unit,
    onCompleteSetup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var currentStep by rememberSaveable { mutableStateOf(OnboardingStep.WELCOME) }

    // Pre-warm Turkey province boundaries and logo morph geometry during Step 1
    // so entering Step 2 (Location Map) & Finale feels instantaneous with zero stutter.
    LaunchedEffect(Unit) {
        launch(Dispatchers.IO) {
            runCatching { TurkeyBoundaryRepository.ensureProvincesLoaded(context) }
        }
        launch(Dispatchers.Default) {
            runCatching { PathMorphEngine.getOrCreateSequence(PathMorphEngine.DEFAULT_SAMPLE_COUNT) }
        }
    }

    val auraColor by animateColorAsState(
        targetValue = currentStep.accentColor,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "oobe_aura_color"
    )
    // Seamless Brand Emerald (#0F3D34) on Step 1 (matches Native Splash with zero flash),
    // smoothly transitioning into dark obsidian surface on Steps 2-5
    val stageBackground by animateColorAsState(
        targetValue = if (currentStep == OnboardingStep.WELCOME) {
            VakitBrandColors.BrandEmerald
        } else {
            VakitBrandColors.ObsidianDeep
        },
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "oobe_stage_bg"
    )

    fun handleBackAction() {
        if (isExitingToFinale) return
        when {
            currentStep == OnboardingStep.LOCATION && state.placeSearchQuery.isNotBlank() -> {
                onSearchQueryChange("")
            }
            currentStep == OnboardingStep.LOCATION && state.onboardingLocationConfirmed -> {
                onStepBackFromConfirmedLocation()
            }
            currentStep == OnboardingStep.LOCATION && state.pickerDistrict != null -> {
                onBackToDistricts()
            }
            currentStep == OnboardingStep.LOCATION && state.pickerProvince != null -> {
                onBackToProvinces()
            }
            currentStep.previous() != null -> {
                currentStep.previous()?.let { currentStep = it }
            }
            isReplayMode -> onDismissReplay()
        }
    }

    BackHandler(enabled = !isExitingToFinale && (currentStep != OnboardingStep.WELCOME || isReplayMode)) {
        handleBackAction()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(stageBackground)
            .drawBehind {
                if (currentStep != OnboardingStep.WELCOME && size.width > 1f && size.height > 1f) {
                    val auraRadius = (size.maxDimension * 0.58f).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                auraColor.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.12f),
                            radius = auraRadius
                        ),
                        radius = auraRadius,
                        center = Offset(size.width * 0.5f, size.height * 0.12f)
                    )
                }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        if (currentStep == OnboardingStep.WELCOME) {
            LuminousStageBackdrop(
                stageTheme = LogoStageTheme.BrandEmerald,
                focalCenterYFraction = 0.34f,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 620.dp)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Step 1 stays pure & uncluttered; Steps 2-5 reveal back arrow, progress bar, and quick finish
            OnboardingTopStepperBar(
                currentStep = currentStep,
                isReplayMode = isReplayMode,
                canQuickFinish = !isReplayMode &&
                    !isExitingToFinale &&
                    (currentStep == OnboardingStep.AUDIO || currentStep == OnboardingStep.PERMISSIONS),
                onBack = { handleBackAction() },
                onQuickFinish = onCompleteSetup,
                onDismissReplay = onDismissReplay
            )

            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    val forward = targetState.stepIndex >= initialState.stepIndex
                    val slideIn = slideInHorizontally(
                        animationSpec = tween(185, easing = WizardQuintOut)
                    ) { width -> if (forward) (width * 0.16f).toInt() else -(width * 0.16f).toInt() }
                    val slideOut = slideOutHorizontally(
                        animationSpec = tween(120, easing = FastOutSlowInEasing)
                    ) { width -> if (forward) -(width * 0.10f).toInt() else (width * 0.10f).toInt() }
                    (slideIn + scaleIn(
                        initialScale = 0.985f,
                        animationSpec = tween(180, easing = WizardQuintOut)
                    ) + fadeIn(tween(155))) togetherWith (slideOut + scaleOut(
                        targetScale = 0.975f,
                        animationSpec = tween(115, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(105)))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "oobe_step_transition"
            ) { step ->
                when (step) {
                    OnboardingStep.WELCOME -> {
                        WelcomeStepContent(
                            onStart = { currentStep = OnboardingStep.LOCATION }
                        )
                    }

                    OnboardingStep.LOCATION -> {
                        LocationStepContent(
                            state = state,
                            onSearchQueryChange = onSearchQueryChange,
                            onSelectProvince = onSelectProvince,
                            onSelectDistrict = onSelectDistrict,
                            onConfirmLocality = onConfirmLocality,
                            onConfirmPlaceResult = onConfirmPlaceResult,
                            onBackToProvinces = onBackToProvinces,
                            onBackToDistricts = onBackToDistricts,
                            onResetSelectedLocation = onResetSelectedLocation,
                            onRequestGpsHelp = onRequestGpsHelp,
                            onContinue = { currentStep = OnboardingStep.AUDIO }
                        )
                    }

                    OnboardingStep.AUDIO -> {
                        AudioStepContent(
                            state = state,
                            onToggleBuiltInPreview = onToggleBuiltInPreview,
                            onApplyBuiltInToAll = onApplyBuiltInToAll,
                            onChangeEzanVolumePercent = onChangeEzanVolumePercent,
                            onSelectPreReminderMinutesAll = onSelectPreReminderMinutesAll,
                            onTogglePreReminder = onTogglePreReminder,
                            onToggleAutoSilent = onToggleAutoSilent,
                            onContinue = { currentStep = OnboardingStep.PERMISSIONS }
                        )
                    }

                    OnboardingStep.PERMISSIONS -> {
                        PermissionsStepContent(
                            state = state,
                            onRequestNotificationPermission = onRequestNotificationPermission,
                            onRequestExactAlarmPermission = onRequestExactAlarmPermission,
                            onOpenFullScreenAlarmSettings = onOpenFullScreenAlarmSettings,
                            onToggleUseAlarmClock = onToggleUseAlarmClock,
                            onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
                            onRequestDndPolicyAccess = onRequestDndPolicyAccess,
                            onRequestLocationPermission = onRequestLocationPermission,
                            onOpenLiveUpdateSettings = onOpenLiveUpdateSettings,
                            onOpenOemStepSetting = onOpenOemStepSetting,
                            onOpenAppDetailsSettings = onOpenAppDetailsSettings,
                            onContinue = { currentStep = OnboardingStep.PERSONALIZE }
                        )
                    }

                    OnboardingStep.PERSONALIZE -> {
                        PersonalizeStepContent(
                            state = state,
                            onSelectThemeMode = onSelectThemeMode,
                            onToggleElderlyReadingMode = onToggleElderlyReadingMode,
                            onFinish = onCompleteSetup,
                            isExitingToFinale = isExitingToFinale
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingTopStepperBar(
    currentStep: OnboardingStep,
    isReplayMode: Boolean,
    canQuickFinish: Boolean,
    onBack: () -> Unit,
    onQuickFinish: () -> Unit,
    onDismissReplay: () -> Unit
) {
    val showStepper = currentStep != OnboardingStep.WELCOME

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showStepper) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("oobe_back_btn")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_arrow_back),
                    contentDescription = stringResource(R.string.oobe_back_cd),
                    tint = VakitBrandColors.TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.width(48.dp))
        }

        val stepperAlpha by animateFloatAsState(
            targetValue = if (showStepper) 1f else 0f,
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            label = "oobe_stepper_alpha"
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .graphicsLayer { alpha = stepperAlpha },
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OnboardingStep.entries.drop(1).forEach { step ->
                    val isPassedOrCurrent = step.stepIndex <= currentStep.stepIndex
                    val pillColor by animateColorAsState(
                        targetValue = when {
                            step == currentStep -> VakitBrandColors.WarmSand
                            isPassedOrCurrent -> VakitBrandColors.WarmSand.copy(alpha = 0.45f)
                            else -> VakitBrandColors.ObsidianBorder
                        },
                        animationSpec = tween(220),
                        label = "step_pill_${step.key}"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(pillColor)
                    )
                }
            }
        }

        if (isReplayMode) {
            IconButton(
                onClick = onDismissReplay,
                modifier = Modifier.testTag("oobe_close_replay_btn")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_clear),
                    contentDescription = stringResource(R.string.close_cd),
                    tint = if (showStepper) VakitBrandColors.TextSecondary else VakitBrandColors.WarmSand.copy(alpha = 0.8f),
                    modifier = Modifier.size(20.dp)
                )
            }
        } else if (canQuickFinish) {
            Surface(
                shape = CircleShape,
                color = VakitBrandColors.ObsidianCard,
                border = BorderStroke(1.dp, VakitBrandColors.WarmSand.copy(alpha = 0.34f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onQuickFinish)
                    .testTag("oobe_quick_finish_btn")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.oobe_quick_finish),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.1.sp
                        ),
                        color = VakitBrandColors.WarmSand
                    )
                }
            }
        } else if (showStepper) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                OfficialMinaretDomeMark(
                    logoSize = 32.dp,
                    iconFillColor = VakitBrandColors.WarmSand.copy(alpha = 0.92f)
                )
            }
        } else {
            Spacer(modifier = Modifier.width(48.dp))
        }
    }
}

/**
 * Mode A — Elevated Luxury Welcome Screen.
 *
 * - Upper/Center (~58%): Lustrous champagne-gold 8-icon morph loop framed inside a subtle
 *   emerald-gold sanctuary medallion over the luminous sacred-geometry backdrop.
 * - Lower (~42%):
 *   - Editorial Title "Ezan Vakti" + delicate golden diamond ornament + calm subtitle
 *   - Bespoke sculpted champagne-gold CTA ("Kuruluma Başla") with beveled highlight,
 *     gliding specular sheen, and deep-emerald arrow medallion (0ms immediate click).
 */
@Composable
private fun WelcomeStepContent(
    onStart: () -> Unit
) {
    val context = LocalContext.current
    val animLevel = LocalAnimationLevel.current
    val systemReduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val animateEntrance = !systemReduceMotion && animLevel.allowsMotion
    val stageTheme = LogoStageTheme.BrandEmerald
    var hasTriggeredStart by remember { mutableStateOf(false) }

    val emblemReveal = remember { Animatable(if (animateEntrance) 0.92f else 1f) }
    val copyReveal = remember { Animatable(if (animateEntrance) 0f else 1f) }
    val ctaReveal = remember { Animatable(if (animateEntrance) 0f else 1f) }

    LaunchedEffect(animateEntrance) {
        if (!animateEntrance) {
            emblemReveal.snapTo(1f)
            copyReveal.snapTo(1f)
            ctaReveal.snapTo(1f)
            return@LaunchedEffect
        }
        launch {
            emblemReveal.animateTo(1f, tween(420, easing = WizardQuintOut))
        }
        launch {
            copyReveal.animateTo(1f, tween(460, delayMillis = 70, easing = WizardQuintOut))
        }
        launch {
            ctaReveal.animateTo(1f, tween(420, delayMillis = 120, easing = WizardQuintOut))
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 26.dp)
            .testTag("welcome_mode_a_screen")
    ) {
        val baseLogoSize = computeResponsiveLogoSize(maxWidth, maxHeight)
        val logoSize = minOf(baseLogoSize, (maxHeight * 0.46f).coerceAtLeast(156.dp))
        val medallionSize = (logoSize * 1.12f).coerceAtMost(maxWidth * 0.84f)
        val isHighRes = minOf(maxWidth, maxHeight) >= 600.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Upper/Middle 58%: Sculpted Sanctuary Medallion + Lustrous 8-Icon Morph Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.58f),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(medallionSize)
                        .graphicsLayer {
                            val s = emblemReveal.value
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF195E4E).copy(alpha = 0.34f),
                                    Color(0xFF0A2B24).copy(alpha = 0.16f),
                                    Color.Transparent
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFFF9EED3).copy(alpha = 0.34f),
                                    Color(0xFF24D8A7).copy(alpha = 0.12f),
                                    Color(0xFFD5BC87).copy(alpha = 0.24f)
                                )
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    WelcomeLogoMorphLoop(
                        logoSize = logoSize,
                        iconFillColor = stageTheme.iconFill,
                        isHighResDisplay = isHighRes,
                        useLustrousGradient = true
                    )
                }
            }

            // Lower 42%: Refined Brand Lockup + Sculpted Luxury Start CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.42f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .graphicsLayer {
                            alpha = copyReveal.value.coerceIn(0f, 1f)
                            translationY = (1f - copyReveal.value) * 14.dp.toPx()
                        }
                ) {
                    Text(
                        text = "Ezan Vakti",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.5).sp
                        ),
                        color = Color(0xFFF7EED7),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("welcome_brand_title")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Delicate architectural hairline + diamond ornament
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(1.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color(0xFFEBD9B1).copy(alpha = 0.58f)
                                        )
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .graphicsLayer { rotationZ = 45f }
                                .background(Color(0xFFF3E2BA).copy(alpha = 0.85f))
                        )
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(1.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xFFEBD9B1).copy(alpha = 0.58f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = stringResource(R.string.welcome_subtitle),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 0.15.sp
                        ),
                        color = Color(0xFFC5DDD5),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("welcome_subtitle")
                    )
                }

                // Always clickable immediately at 0ms
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = ctaReveal.value.coerceIn(0.88f, 1f)
                            translationY = (1f - ctaReveal.value) * 10.dp.toPx()
                        }
                ) {
                    WelcomeLuxuryStartButton(
                        label = stringResource(R.string.oobe_start_button),
                        enabled = !hasTriggeredStart,
                        onClick = {
                            if (!hasTriggeredStart) {
                                hasTriggeredStart = true
                                onStart()
                            }
                        },
                        testTag = "oobe_start_btn"
                    )
                }
            }
        }
    }
}

/**
 * Bespoke sculpted champagne-gold primary CTA for the Welcome stage:
 * - Multi-stop metallic champagne-gold surface with beveled top-edge highlight
 * - Warm ambient underglow + periodic gliding specular sheen (respecting Reduce Motion)
 * - Sculpted deep-emerald arrow medallion on the right with subtle forward breathing nudge
 */
@Composable
private fun WelcomeLuxuryStartButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val context = LocalContext.current
    val view = LocalView.current
    val animLevel = LocalAnimationLevel.current
    val systemReduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val richMotion = !systemReduceMotion && animLevel.allowsRichMotion

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.968f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "welcome_cta_scale"
    )

    val sheenProgress: Float
    val arrowNudgeDp: Float
    if (richMotion) {
        val infinite = rememberInfiniteTransition(label = "welcome_cta_luxury")
        val sweep by infinite.animateFloat(
            initialValue = -0.45f,
            targetValue = 1.55f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "welcome_cta_sheen"
        )
        val nudge by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 2.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "welcome_cta_arrow"
        )
        sheenProgress = sweep
        arrowNudgeDp = nudge
    } else {
        sheenProgress = -1f
        arrowNudgeDp = 0f
    }

    val shape = RoundedCornerShape(22.dp)
    val buttonGradient = remember {
        Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFFFDF5E2),
                0.50f to Color(0xFFEBD9B1),
                1.0f to Color(0xFFD5BC87)
            )
        )
    }
    val bevelBorder = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFFDF8).copy(alpha = 0.85f),
                Color(0xFFE8D3A4).copy(alpha = 0.30f),
                Color(0xFFA78E59).copy(alpha = 0.45f)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .drawBehind {
                // Soft warm champagne ambient halo floating behind the sculpted pill
                val glowRadius = (size.width * 0.52f).coerceAtLeast(1f)
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFF2DFB4).copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.72f),
                        radius = glowRadius
                    ),
                    topLeft = Offset(-6.dp.toPx(), 4.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(size.width + 12.dp.toPx(), size.height + 10.dp.toPx()),
                    cornerRadius = CornerRadius(28.dp.toPx(), 28.dp.toPx())
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .clip(shape)
                .background(buttonGradient)
                .drawWithContent {
                    drawContent()
                    if (sheenProgress in -0.25f..1.25f) {
                        val bandW = size.width * 0.34f
                        val cx = sheenProgress * size.width
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.34f),
                                    Color.Transparent
                                ),
                                start = Offset(cx - bandW * 0.5f, 0f),
                                end = Offset(cx + bandW * 0.5f, size.height)
                            )
                        )
                    }
                }
                .border(width = 1.25.dp, brush = bevelBorder, shape = shape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(color = VakitBrandColors.BrandEmerald),
                    role = Role.Button,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        onClick()
                    }
                )
                .padding(start = 24.dp, end = 12.dp)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Visual optical balance spacer matching right medallion
                Spacer(modifier = Modifier.width(38.dp))

                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.15.sp
                    ),
                    color = Color(0xFF0A2B24)
                )

                // Sculpted deep-emerald circular arrow medallion
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF155346),
                                    Color(0xFF0A2C24)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = Color(0xFFF6E7C4).copy(alpha = 0.38f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_vakit_arrow_right),
                        contentDescription = null,
                        tint = Color(0xFFF8ECD1),
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer {
                                translationX = arrowNudgeDp.dp.toPx()
                            }
                    )
                }
            }
        }
    }
}

@Composable
internal fun OnboardingPrimaryButton(
    label: String,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    contentColor: Color = VakitBrandColors.ObsidianDeep,
    enabled: Boolean = true
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "primary_btn_scale"
    )

    Button(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = accentColor,
            contentColor = contentColor,
            disabledContainerColor = accentColor.copy(alpha = 0.6f),
            disabledContentColor = contentColor.copy(alpha = 0.6f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            painter = painterResource(R.drawable.ic_vakit_arrow_right),
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
    }
}
