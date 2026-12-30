package com.example.ui.screens

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.clipToBounds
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
import com.example.ui.components.GunWordmarkFontFamily
import com.example.ui.components.VakitAnimatedEmblem
import com.example.ui.components.VakitBrandColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val WizardQuintOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val WizardEditorialEase = CubicBezierEasing(0.16f, 1f, 0.30f, 1f)

enum class OnboardingStep(
    val stepIndex: Int,
    val key: String,
    val accentColor: Color
) {
    WELCOME(0, "welcome", VakitBrandColors.GunPaper),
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

    BackHandler(enabled = currentStep != OnboardingStep.WELCOME || isReplayMode) {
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
            .background(VakitBrandColors.ObsidianDeep)
            .drawBehind {
                if (currentStep != OnboardingStep.WELCOME) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                auraColor.copy(alpha = 0.11f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.12f),
                            radius = size.maxDimension * 0.55f
                        ),
                        radius = size.maxDimension * 0.55f,
                        center = Offset(size.width * 0.5f, size.height * 0.12f)
                    )
                }
            }
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Keep Step 1 pure & uncluttered; smoothly reveal sleek progress bar on Steps 2-5
            OnboardingTopStepperBar(
                currentStep = currentStep,
                isReplayMode = isReplayMode,
                onBack = {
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

            // Silky 60 FPS GPU-Accelerated Directional Step Transitions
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
                            onFinish = onCompleteSetup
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
                // 4 setup steps after Welcome
                OnboardingStep.entries.drop(1).forEach { step ->
                    val isPassedOrCurrent = step.stepIndex <= currentStep.stepIndex
                    val pillColor by animateColorAsState(
                        targetValue = when {
                            step == currentStep -> VakitBrandColors.GunPaper
                            isPassedOrCurrent -> VakitBrandColors.GunPaper.copy(alpha = 0.45f)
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
                    tint = VakitBrandColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.width(48.dp))
        }
    }
}

/**
 * Step 1: Ultra-minimal, pure architectural Welcome Hero matching the Gün splash aesthetic.
 * Zero filler paragraphs or verbose cards — only the animated logo, wordmark, 3 clean SVG badges,
 * and a tactile spring-pressable start button.
 */
@Composable
private fun WelcomeStepContent(
    onStart: () -> Unit
) {
    val context = LocalContext.current
    val animationsDisabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val wordmarkProgress = remember { Animatable(if (animationsDisabled) 1f else 0f) }
    val chip0 = remember { Animatable(if (animationsDisabled) 1f else 0f) }
    val chip1 = remember { Animatable(if (animationsDisabled) 1f else 0f) }
    val chip2 = remember { Animatable(if (animationsDisabled) 1f else 0f) }
    val buttonAlpha = remember { Animatable(if (animationsDisabled) 1f else 0f) }
    val buttonOffsetY = remember { Animatable(if (animationsDisabled) 0f else 28f) }

    // Subtle whisper-quiet ambient breathing halo (pure draw-phase, zero recomposition)
    val infiniteTransition = rememberInfiniteTransition(label = "welcome_ambient")
    val haloBreath by infiniteTransition.animateFloat(
        initialValue = 0.035f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "welcome_halo_alpha"
    )

    LaunchedEffect(animationsDisabled) {
        if (animationsDisabled) return@LaunchedEffect
        delay(620L)
        coroutineScope {
            launch {
                wordmarkProgress.animateTo(1f, tween(480, easing = WizardEditorialEase))
            }
            launch {
                delay(180L)
                chip0.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 260f))
            }
            launch {
                delay(250L)
                chip1.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 260f))
            }
            launch {
                delay(320L)
                chip2.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 260f))
            }
            launch {
                delay(360L)
                launch { buttonAlpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
                launch { buttonOffsetY.animateTo(0f, tween(440, easing = WizardQuintOut)) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(1f))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.drawBehind {
                if (!animationsDisabled) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                VakitBrandColors.GunPaper.copy(alpha = haloBreath),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.maxDimension * 0.92f
                        ),
                        radius = size.maxDimension * 0.92f,
                        center = center
                    )
                }
            }
        ) {
            VakitAnimatedEmblem(
                size = 156.dp,
                logoColor = VakitBrandColors.GunPaper,
                playIntroAnimation = true,
                fastMode = false
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Editorial masked wordmark reveal
        Box(
            modifier = Modifier
                .clipToBounds()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            val wp = wordmarkProgress.value.coerceIn(0f, 1f)
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = GunWordmarkFontFamily,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (1.4f * (1f - wp) + 0.15f).sp
                ),
                color = VakitBrandColors.GunPaper.copy(alpha = wp),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    translationY = 28f * (1f - wp)
                }
            )
        }

        Spacer(modifier = Modifier.height(34.dp))

        // 3 Ultra-Clean Minimalist SVG Badges (Zero verbose descriptions)
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MinimalSvgBadge(
                iconRes = R.drawable.ic_vakit_clock,
                label = "Vakitler",
                progress = chip0.value
            )
            MinimalSvgBadge(
                iconRes = R.drawable.ic_vakit_pin,
                label = "Konum",
                progress = chip1.value
            )
            MinimalSvgBadge(
                iconRes = R.drawable.ic_vakit_bell,
                label = "Bildirim",
                progress = chip2.value
            )
        }

        Spacer(modifier = Modifier.weight(1.2f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = buttonAlpha.value
                    translationY = buttonOffsetY.value
                }
        ) {
            OnboardingPrimaryButton(
                label = stringResource(R.string.oobe_start_button),
                accentColor = VakitBrandColors.GunPaper,
                onClick = onStart,
                testTag = "oobe_start_btn"
            )
        }
    }
}

@Composable
private fun MinimalSvgBadge(
    @DrawableRes iconRes: Int,
    label: String,
    progress: Float
) {
    val p = progress.coerceIn(0f, 1f)
    Surface(
        shape = CircleShape,
        color = VakitBrandColors.ObsidianCard.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder.copy(alpha = 0.65f)),
        modifier = Modifier.graphicsLayer {
            alpha = p
            translationY = 18f * (1f - p)
            scaleX = 0.92f + 0.08f * p
            scaleY = 0.92f + 0.08f * p
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = VakitBrandColors.GunPaper.copy(alpha = 0.88f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = VakitBrandColors.GunPaper.copy(alpha = 0.86f)
            )
        }
    }
}

@Composable
internal fun OnboardingPrimaryButton(
    label: String,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "primary_btn_scale"
    )

    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = accentColor,
            contentColor = VakitBrandColors.ObsidianDeep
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
