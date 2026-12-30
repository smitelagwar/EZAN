package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DistrictOption
import com.example.model.LocalityOption
import com.example.model.PlaceSearchResult
import com.example.model.ThemeMode
import com.example.model.TurkishCity
import com.example.ui.VakitUiState
import com.example.ui.branding.logo_morph.LogoStageTheme
import com.example.ui.branding.logo_morph.LuminousStageBackdrop
import com.example.ui.branding.logo_morph.OfficialMinaretDomeMark
import com.example.ui.branding.logo_morph.WelcomeLogoMorphLoop
import com.example.ui.branding.logo_morph.computeResponsiveLogoSize
import com.example.ui.branding.logo_morph.isSystemReduceMotionEnabled
import com.example.ui.components.VakitBrandColors
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.coroutineScope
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
    onRequestGpsHelp: () -> Unit,
    onToggleBuiltInPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit,
    onChangeEzanVolumePercent: (Int) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit,
    onTogglePreReminder: (Boolean) -> Unit,
    onToggleAutoSilent: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onToggleUseAlarmClock: (Boolean) -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleElderlyReadingMode: (Boolean) -> Unit,
    onCompleteSetup: () -> Unit,
    modifier: Modifier = Modifier
) {
    var currentStep by rememberSaveable { mutableStateOf(OnboardingStep.WELCOME) }
    val auraColor by animateColorAsState(
        targetValue = currentStep.accentColor,
        animationSpec = tween(durationMillis = 540, easing = FastOutSlowInEasing),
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
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "oobe_stage_bg"
    )

    BackHandler(enabled = !isExitingToFinale && (currentStep != OnboardingStep.WELCOME || isReplayMode)) {
        when {
            currentStep == OnboardingStep.LOCATION && !state.onboardingLocationConfirmed && state.pickerDistrict != null -> {
                onBackToDistricts()
            }
            currentStep == OnboardingStep.LOCATION && !state.onboardingLocationConfirmed && state.pickerProvince != null -> {
                onBackToProvinces()
            }
            currentStep.previous() != null -> {
                currentStep = currentStep.previous()!!
            }
            isReplayMode -> onDismissReplay()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(stageBackground)
            .drawBehind {
                if (currentStep != OnboardingStep.WELCOME) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                auraColor.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.12f),
                            radius = size.maxDimension * 0.58f
                        ),
                        radius = size.maxDimension * 0.58f,
                        center = Offset(size.width * 0.5f, size.height * 0.12f)
                    )
                }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        if (currentStep == OnboardingStep.WELCOME) {
            LuminousStageBackdrop(
                stageTheme = LogoStageTheme.BrandEmerald,
                focalCenterYFraction = 0.35f,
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

            // Step 1 stays pure & uncluttered; Steps 2-5 reveal back arrow, progress bar, and static #26 mark
            OnboardingTopStepperBar(
                currentStep = currentStep,
                isReplayMode = isReplayMode,
                onBack = {
                    if (isExitingToFinale) return@OnboardingTopStepperBar
                    when {
                        currentStep == OnboardingStep.LOCATION && !state.onboardingLocationConfirmed && state.pickerDistrict != null -> {
                            onBackToDistricts()
                        }
                        currentStep == OnboardingStep.LOCATION && !state.onboardingLocationConfirmed && state.pickerProvince != null -> {
                            onBackToProvinces()
                        }
                        currentStep.previous() != null -> {
                            currentStep = currentStep.previous()!!
                        }
                    }
                },
                onDismissReplay = onDismissReplay
            )

            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    val forward = targetState.stepIndex >= initialState.stepIndex
                    val slideIn = slideInHorizontally(
                        animationSpec = tween(360, easing = WizardQuintOut)
                    ) { width -> if (forward) (width * 0.30f).toInt() else -(width * 0.30f).toInt() }
                    val slideOut = slideOutHorizontally(
                        animationSpec = tween(250, easing = FastOutSlowInEasing)
                    ) { width -> if (forward) -(width * 0.20f).toInt() else (width * 0.20f).toInt() }
                    (slideIn + scaleIn(
                        initialScale = 0.965f,
                        animationSpec = tween(360, easing = WizardQuintOut)
                    ) + fadeIn(tween(300))) togetherWith (slideOut + scaleOut(
                        targetScale = 0.975f,
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(200)))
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
                            onToggleUseAlarmClock = onToggleUseAlarmClock,
                            onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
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
    onBack: () -> Unit,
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
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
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
                        animationSpec = tween(280),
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
        } else if (showStepper) {
            // Section 5.1: Small static #26 official icon anchors brand continuity on Steps 2-5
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
 * Mode A — Ambient Welcome Screen (Section 5.1).
 *
 * - Upper/Center (~55%): Clamped dynamic-size 8-icon morph loop in Warm Sand (#E8DFC8)
 *   over Brand Emerald (#0F3D34). Pure flat fill, zero shadows/blur/glows.
 * - Lower (~45%):
 *   - Title: "Ezan Vakti" (Plus Jakarta Sans SemiBold)
 *   - Subtitle: "Sade, dingin ve tam vaktinde."
 *   - Primary CTA Button: "Kuruluma Başla" (Always immediately clickable, never makes user wait!)
 * - Graceful exit: On CTA tap, logo smoothly shrinks (1.0 -> 0.85) & fades out in 250ms before
 *   entering Step 2 (Location), disposing the background loop immediately (Problem 11).
 */
@Composable
private fun WelcomeStepContent(
    onStart: () -> Unit
) {
    val context = LocalContext.current
    val animLevel = LocalAnimationLevel.current
    val scope = rememberCoroutineScope()
    val stageTheme = LogoStageTheme.BrandEmerald

    val systemReduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val skipExitAnim = systemReduceMotion || !animLevel.allowsMotion

    var isExiting by remember { mutableStateOf(false) }
    val exitLogoScale = remember { Animatable(1f) }
    val exitLogoAlpha = remember { Animatable(1f) }

    fun triggerStart() {
        if (isExiting) return
        isExiting = true
        if (skipExitAnim) {
            onStart()
            return
        }
        scope.launch {
            // Section 5.1: Smooth non-abrupt exit (scale 1.0 -> 0.85, opacity 1 -> 0, 250ms)
            coroutineScope {
                launch {
                    exitLogoScale.animateTo(0.85f, tween(250, easing = FastOutSlowInEasing))
                }
                launch {
                    exitLogoAlpha.animateTo(0f, tween(250, easing = FastOutSlowInEasing))
                }
            }
            onStart()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 24.dp)
            .testTag("welcome_mode_a_screen")
    ) {
        val baseLogoSize = computeResponsiveLogoSize(maxWidth, maxHeight)
        val logoSize = minOf(baseLogoSize, (maxHeight * 0.48f).coerceAtLeast(156.dp))
        val isHighRes = minOf(maxWidth, maxHeight) >= 600.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Upper/Middle 58%: Centered Bold 8-Icon Architectural Morph Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.58f),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        scaleX = exitLogoScale.value
                        scaleY = exitLogoScale.value
                        alpha = exitLogoAlpha.value
                    },
                    contentAlignment = Alignment.Center
                ) {
                    WelcomeLogoMorphLoop(
                        logoSize = logoSize,
                        iconFillColor = stageTheme.iconFill,
                        isHighResDisplay = isHighRes
                    )
                }
            }

            // Lower 42%: Brand Title, Subtitle & Immediately Active Primary CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.42f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = "Ezan Vakti",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.4).sp
                        ),
                        color = stageTheme.iconFill,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("welcome_brand_title")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = stringResource(R.string.welcome_subtitle),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 0.1.sp
                        ),
                        color = stageTheme.statusText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("welcome_subtitle")
                    )
                }

                // Always active from frame 0 — never forces user to wait for loop completion
                OnboardingPrimaryButton(
                    label = stringResource(R.string.oobe_start_button),
                    accentColor = stageTheme.primaryButtonContainer,
                    contentColor = stageTheme.primaryButtonContent,
                    enabled = !isExiting,
                    onClick = { triggerStart() },
                    testTag = "oobe_start_btn"
                )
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
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "primary_btn_scale"
    )

    Button(
        onClick = onClick,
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
