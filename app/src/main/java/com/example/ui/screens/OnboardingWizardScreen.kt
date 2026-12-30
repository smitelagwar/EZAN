package com.example.ui.screens

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.TurkeyCitiesData
import com.example.model.DistrictOption
import com.example.model.LocalityKind
import com.example.model.LocalityOption
import com.example.model.PlaceSearchResult
import com.example.model.ThemeMode
import com.example.model.TurkishCity
import com.example.ui.VakitUiState
import com.example.ui.components.GunWordmarkFontFamily
import com.example.ui.components.VakitAnimatedEmblem
import com.example.ui.components.VakitBrandColors
import com.example.ui.theme.TabularTimeStyle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class OnboardingStep(
    val stepIndex: Int,
    val key: String,
    val accentColor: Color
) {
    WELCOME(0, "welcome", VakitBrandColors.EmeraldStart),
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
    onToggleCustomPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit,
    onPickAudioFileForAll: () -> Unit,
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
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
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
                // Keep Step 1 pure #181A1B per Gün logo spec; subtle step aura on Steps 2-5
                if (currentStep != OnboardingStep.WELCOME) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                auraColor.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.14f),
                            radius = size.maxDimension * 0.60f
                        ),
                        radius = size.maxDimension * 0.60f,
                        center = Offset(size.width * 0.5f, size.height * 0.14f)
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

            // Top OOBE Header: Back + 5-Step Animated Capsule Stepper + Optional Replay Close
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

            // Silky 60 FPS Directional Step Transitions
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    val forward = targetState.stepIndex >= initialState.stepIndex
                    val slideIn = slideInHorizontally(
                        animationSpec = tween(320, easing = FastOutSlowInEasing)
                    ) { width -> if (forward) width / 3 else -width / 3 }
                    val slideOut = slideOutHorizontally(
                        animationSpec = tween(260, easing = FastOutSlowInEasing)
                    ) { width -> if (forward) -width / 4 else width / 4 }
                    (slideIn + fadeIn(tween(300))) togetherWith (slideOut + fadeOut(tween(220)))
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
                            onToggleCustomPreview = onToggleCustomPreview,
                            onApplyBuiltInToAll = onApplyBuiltInToAll,
                            onPickAudioFileForAll = onPickAudioFileForAll,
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (currentStep != OnboardingStep.WELCOME) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("oobe_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.oobe_back_cd),
                    tint = VakitBrandColors.TextPrimary
                )
            }
        } else {
            Spacer(modifier = Modifier.width(48.dp))
        }

        // 5 sleek progress pills
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OnboardingStep.entries.forEach { step ->
                val isPassedOrCurrent = step.stepIndex <= currentStep.stepIndex
                val pillColor by animateColorAsState(
                    targetValue = when {
                        step == currentStep -> currentStep.accentColor
                        isPassedOrCurrent -> VakitBrandColors.TextPrimary.copy(alpha = 0.65f)
                        else -> VakitBrandColors.ObsidianBorder
                    },
                    animationSpec = tween(280),
                    label = "step_pill_${step.key}"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(pillColor)
                )
            }
        }

        if (isReplayMode) {
            IconButton(
                onClick = onDismissReplay,
                modifier = Modifier.testTag("oobe_close_replay_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close_cd),
                    tint = VakitBrandColors.TextSecondary
                )
            }
        } else {
            Spacer(modifier = Modifier.width(48.dp))
        }
    }
}

/**
 * Step 1: Seamless How We Feel-inspired choreographed emblem entrance -> Welcome Hero.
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

    val contentAlpha = remember { Animatable(if (animationsDisabled) 1f else 0f) }
    val contentOffsetY = remember { Animatable(if (animationsDisabled) 0f else 36f) }
    val buttonAlpha = remember { Animatable(if (animationsDisabled) 1f else 0f) }
    val buttonScale = remember { Animatable(if (animationsDisabled) 1f else 0.92f) }

    LaunchedEffect(animationsDisabled) {
        if (animationsDisabled) return@LaunchedEffect
        delay(820L)
        coroutineScope {
            launch {
                contentAlpha.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
            }
            launch {
                contentOffsetY.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 210f))
            }
            launch {
                delay(240L)
                launch { buttonAlpha.animateTo(1f, tween(400, easing = FastOutSlowInEasing)) }
                launch { buttonScale.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 240f)) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(0.65f))

        VakitAnimatedEmblem(
            size = 160.dp,
            logoColor = VakitBrandColors.GunPaper,
            playIntroAnimation = true,
            fastMode = false
        )

        Spacer(modifier = Modifier.height(10.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = contentAlpha.value
                    translationY = contentOffsetY.value
                }
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = GunWordmarkFontFamily,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                ),
                color = VakitBrandColors.GunPaper,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Sade, huzurlu ve her vakitte yanınızda olan ezan uygulamanızı 1 dakikada hazırlayalım.",
                style = MaterialTheme.typography.bodyMedium,
                color = VakitBrandColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(26.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                WelcomeHighlightRow(
                    icon = Icons.Rounded.OfflinePin,
                    tint = VakitBrandColors.EmeraldStart,
                    title = "Resmi Diyanet & Çevrimdışı",
                    subtitle = "81 il, 973 ilçe ve tüm köyler internetsiz hazır"
                )
                WelcomeHighlightRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    tint = VakitBrandColors.GoldStart,
                    title = "Sıfır Pil İsrafı · Kesin Ezan",
                    subtitle = "Arka planda uyumaz, derin uykuda bile saniyesinde okunur"
                )
                WelcomeHighlightRow(
                    icon = Icons.Rounded.VerifiedUser,
                    tint = VakitBrandColors.SapphireStart,
                    title = "Sade, Reklamsız ve Kolay",
                    subtitle = "Büyük yazı, otomatik sessiz mod ve MP3 ezan desteği"
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onStart,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = VakitBrandColors.EmeraldStart,
                contentColor = VakitBrandColors.ObsidianDeep
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .graphicsLayer {
                    alpha = buttonAlpha.value
                    scaleX = buttonScale.value
                    scaleY = buttonScale.value
                }
                .testTag("oobe_start_btn")
        ) {
            Text(
                text = stringResource(R.string.oobe_start_button),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun WelcomeHighlightRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VakitBrandColors.ObsidianCard.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(tint.copy(alpha = 0.16f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = VakitBrandColors.TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = VakitBrandColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Step 2: Modern Obsidian-Glass Location Picker (81 İl -> 973 İlçe -> Köyler & GPS)
 * with instant non-blocking background 30-day Diyanet cache download.
 */
@Composable
private fun LocationStepContent(
    state: VakitUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectProvince: (TurkishCity) -> Unit,
    onSelectDistrict: (DistrictOption) -> Unit,
    onConfirmLocality: (LocalityOption) -> Unit,
    onConfirmPlaceResult: (PlaceSearchResult) -> Unit,
    onBackToProvinces: () -> Unit,
    onBackToDistricts: () -> Unit,
    onResetSelectedLocation: () -> Unit,
    onRequestGpsHelp: () -> Unit,
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 18.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Yaşadığınız Yeri Seçin",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = VakitBrandColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Resmi Diyanet vakitlerini otomatik indirip çevrimdışı kaydedeceğiz.",
            style = MaterialTheme.typography.bodySmall,
            color = VakitBrandColors.TextSecondary
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (state.onboardingLocationConfirmed) {
            // Sleek Confirmation State
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = VakitBrandColors.ObsidianCard,
                border = BorderStroke(1.5.dp, VakitBrandColors.EmeraldStart.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("oobe_location_confirmed_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(
                                    VakitBrandColors.EmeraldStart.copy(alpha = 0.16f),
                                    RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = VakitBrandColors.EmeraldStart,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.selectedCity.displayName,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = VakitBrandColors.TextPrimary
                            )
                            Text(
                                text = state.selectedCity.fullRegionCaption,
                                style = MaterialTheme.typography.bodySmall,
                                color = VakitBrandColors.TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = VakitBrandColors.ObsidianSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.isOnboardingBackgroundSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = VakitBrandColors.EmeraldStart
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "30 günlük Diyanet vakitleri arka planda indiriliyor...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VakitBrandColors.EmeraldEnd
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = VakitBrandColors.EmeraldStart,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (state.cachedOfflineDaysCount > 0) {
                                        "${state.cachedOfflineDaysCount} günlük çevrimdışı takvim hazır"
                                    } else {
                                        "Konum kaydedildi · Çevrimdışı hesaplama hazır"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VakitBrandColors.EmeraldEnd
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = onResetSelectedLocation,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("oobe_change_location_btn")
                    ) {
                        Text(
                            text = "Farklı Bir Konum Seç",
                            color = VakitBrandColors.TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            OnboardingPrimaryButton(
                label = stringResource(R.string.oobe_continue_button),
                accentColor = VakitBrandColors.EmeraldStart,
                onClick = onContinue,
                testTag = "oobe_location_next_btn"
            )
        } else {
            // Obsidian-Glass Universal Search + GPS + 81 İl -> İlçe -> Köy Drilldown
            val isSearching = state.placeSearchQuery.trim().length >= 2

            OutlinedTextField(
                value = state.placeSearchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                placeholder = {
                    Text(
                        text = "İl, ilçe, belde veya köy ara...",
                        color = VakitBrandColors.TextSecondary
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = VakitBrandColors.EmeraldStart
                    )
                },
                trailingIcon = {
                    if (state.placeSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Temizle",
                                tint = VakitBrandColors.TextSecondary
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = VakitBrandColors.ObsidianCard,
                    unfocusedContainerColor = VakitBrandColors.ObsidianCard,
                    focusedBorderColor = VakitBrandColors.EmeraldStart,
                    unfocusedBorderColor = VakitBrandColors.ObsidianBorder,
                    focusedTextColor = VakitBrandColors.TextPrimary,
                    unfocusedTextColor = VakitBrandColors.TextPrimary,
                    cursorColor = VakitBrandColors.EmeraldStart
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("oobe_location_search")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Breadcrumb & GPS Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val heading = when {
                    isSearching -> "Arama Sonuçları"
                    state.pickerDistrict != null -> "${state.pickerDistrict.name} · Merkez & Köyler"
                    state.pickerProvince != null -> "${state.pickerProvince.province} · İlçeler"
                    else -> "81 İl Listesi"
                }
                Text(
                    text = heading,
                    style = MaterialTheme.typography.labelLarge,
                    color = VakitBrandColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VakitBrandColors.EmeraldStart.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, VakitBrandColors.EmeraldStart.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !state.isDetectingLocation, onClick = onRequestGpsHelp)
                        .testTag("oobe_gps_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isDetectingLocation) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = VakitBrandColors.EmeraldStart
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = null,
                                tint = VakitBrandColors.EmeraldStart,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Konumdan Bul",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = VakitBrandColors.EmeraldEnd
                        )
                    }
                }
            }

            if (!isSearching && (state.pickerProvince != null || state.pickerDistrict != null)) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.pickerProvince != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = VakitBrandColors.ObsidianCard,
                            border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onBackToProvinces)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = null,
                                    tint = VakitBrandColors.TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "81 İl",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VakitBrandColors.TextPrimary
                                )
                            }
                        }
                    }
                    if (state.pickerDistrict != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = VakitBrandColors.ObsidianCard,
                            border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onBackToDistricts)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = null,
                                    tint = VakitBrandColors.TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = state.pickerProvince?.province ?: "İlçeler",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VakitBrandColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Clean Obsidian List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    isSearching -> {
                        if (state.isSearchingPlaces && state.placeSearchResults.isEmpty()) {
                            item(key = "searching_loader") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 28.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = VakitBrandColors.EmeraldStart)
                                }
                            }
                        } else if (state.placeSearchResults.isEmpty()) {
                            item(key = "no_results") {
                                Text(
                                    text = "Eşleşen il, ilçe veya köy bulunamadı.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VakitBrandColors.TextSecondary,
                                    modifier = Modifier.padding(vertical = 24.dp)
                                )
                            }
                        } else {
                            items(state.placeSearchResults, key = { it.id }) { place ->
                                ObsidianLocationRow(
                                    badgeText = place.badgeLabel.take(4),
                                    title = place.title,
                                    subtitle = place.subtitle,
                                    icon = Icons.Rounded.Place,
                                    onClick = { onConfirmPlaceResult(place) },
                                    testTag = "oobe_place_${place.id}"
                                )
                            }
                        }
                    }

                    state.pickerDistrict != null -> {
                        if (state.isLoadingLocalities && state.pickerLocalities.size <= 1) {
                            item(key = "loc_loading") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = VakitBrandColors.EmeraldStart
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Köyler ve beldeler yükleniyor...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = VakitBrandColors.TextSecondary
                                    )
                                }
                            }
                        }
                        items(state.pickerLocalities, key = { it.id }) { loc ->
                            ObsidianLocationRow(
                                badgeText = if (loc.kind == LocalityKind.CENTER) "MRK" else loc.kind.badgeLabel.take(3).uppercase(),
                                title = loc.name,
                                subtitle = "${loc.district.province.province} / ${loc.district.name}",
                                icon = if (loc.kind == LocalityKind.CENTER) Icons.Rounded.LocationCity else Icons.Rounded.HomeWork,
                                onClick = { onConfirmLocality(loc) },
                                testTag = "oobe_locality_${loc.id}"
                            )
                        }
                    }

                    state.pickerProvince != null -> {
                        if (state.isLoadingDistricts) {
                            item(key = "dist_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 28.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = VakitBrandColors.EmeraldStart)
                                }
                            }
                        } else {
                            items(state.pickerDistricts, key = { "${it.name}_${it.ilceId}" }) { district ->
                                ObsidianLocationRow(
                                    badgeText = String.format(java.util.Locale.US, "%02d", district.province.plateCode),
                                    title = district.name,
                                    subtitle = "Merkez veya köy seçmek için dokunun",
                                    icon = Icons.Rounded.LocationCity,
                                    onClick = { onSelectDistrict(district) },
                                    testTag = "oobe_district_${district.name}"
                                )
                            }
                        }
                    }

                    else -> {
                        items(TurkeyCitiesData.provinces81, key = { it.id }) { province ->
                            ObsidianLocationRow(
                                badgeText = String.format(java.util.Locale.US, "%02d", province.plateCode),
                                title = province.province,
                                subtitle = "İlçelerini görmek için dokunun",
                                icon = null,
                                onClick = { onSelectProvince(province) },
                                testTag = "oobe_province_${province.id}"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ObsidianLocationRow(
    badgeText: String,
    title: String,
    subtitle: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VakitBrandColors.ObsidianCard,
        border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 42.dp, height = 34.dp)
                    .background(
                        VakitBrandColors.EmeraldStart.copy(alpha = 0.14f),
                        RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (icon != null && badgeText.isBlank()) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = VakitBrandColors.EmeraldStart,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = badgeText,
                        style = TabularTimeStyle.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = VakitBrandColors.EmeraldEnd,
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = VakitBrandColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = VakitBrandColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = VakitBrandColors.TextSecondary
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
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = accentColor,
            contentColor = VakitBrandColors.ObsidianDeep
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
    }
}
