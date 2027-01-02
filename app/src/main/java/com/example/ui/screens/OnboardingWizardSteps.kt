package com.example.ui.screens

import android.os.Build
import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BuiltInSounds
import com.example.model.PrayerType
import com.example.model.SoundCategory
import com.example.model.SoundOption
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.VakitBrandColors
import com.example.ui.theme.TabularTimeStyle
import kotlin.math.roundToInt

private val StepEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Step 3: Categorized iPhone-Settings-style Audio Step.
 * Clean 2-tab category switcher (Bildirim Zili | Gerçek Ezan) + single grouped preferences card.
 */
@Composable
internal fun AudioStepContent(
    state: VakitUiState,
    onToggleBuiltInPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit,
    onChangeEzanVolumePercent: (Int) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit,
    onTogglePreReminder: (Boolean) -> Unit,
    onToggleAutoSilent: (Boolean) -> Unit,
    onContinue: () -> Unit
) {
    val activeSound = BuiltInSounds.findById(state.preferences.alertConfigs[PrayerType.OGLE]?.soundId)
    var selectedCategory by rememberSaveable { mutableStateOf(activeSound.category) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Ses",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                ),
                color = VakitBrandColors.TextPrimary
            )

            // iOS-Style Segmented Category Switcher (reduces clutter by grouping Chimes vs Real Ezan)
            IosSegmentedCategoryBar(
                selectedCategory = selectedCategory,
                onSelectCategory = { selectedCategory = it }
            )

            // Grouped Sound List with Smooth Category Transition
            IosGroupedCard {
                AnimatedContent(
                    targetState = selectedCategory,
                    transitionSpec = {
                        val toEzan = targetState == SoundCategory.EZAN
                        val enterSlide = slideInHorizontally(tween(260, easing = StepEase)) { w ->
                            if (toEzan) w / 4 else -w / 4
                        }
                        val exitSlide = slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { w ->
                            if (toEzan) -w / 5 else w / 5
                        }
                        (enterSlide + fadeIn(tween(220))) togetherWith (exitSlide + fadeOut(tween(150)))
                    },
                    label = "oobe_sound_category_switch"
                ) { category ->
                    val sounds = BuiltInSounds.all.filter { it.category == category }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        sounds.forEachIndexed { idx, sound ->
                            IosSoundRow(
                                sound = sound,
                                isSelected = activeSound.id == sound.id,
                                isPlaying = state.playingSoundId == sound.id,
                                onSelect = { onApplyBuiltInToAll(sound.id, sound.title) },
                                onTogglePreview = { onToggleBuiltInPreview(sound.id) }
                            )
                            if (idx < sounds.lastIndex) {
                                IosInsetDivider(startPadding = 52.dp)
                            }
                        }
                    }
                }
            }

            // Single Grouped Settings Card (Volume · Pre-Reminder · Auto-Silent)
            IosGroupedCard {
                // 1. Hardware-Stepped Tactile Volume Bar
                com.example.ui.components.VakitHardwareVolumeBar(
                    title = "Ses Seviyesi",
                    volumePercent = state.preferences.ezanVolumePercent,
                    maxSteps = state.volumeMaxSteps,
                    onChangeVolumePercent = onChangeEzanVolumePercent,
                    isPlayingPreview = state.playingSoundId != null,
                    forceObsidianDark = true,
                    trackTestTag = "oobe_volume_slider",
                    stepLabelTestTag = "oobe_volume_step_label",
                    decreaseButtonTestTag = "oobe_volume_minus_btn",
                    increaseButtonTestTag = "oobe_volume_plus_btn",
                    modifier = Modifier.padding(vertical = 12.dp)
                )

                IosInsetDivider(startPadding = 16.dp)

                // 2. Pre-Prayer Reminder Pills
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "Vakit Öncesi Uyarı",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = VakitBrandColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0, 5, 10, 15).forEach { mins ->
                            val selected = if (mins == 0) {
                                !state.preferences.preReminderEnabled
                            } else {
                                state.preferences.preReminderEnabled &&
                                    state.preferences.defaultPreReminderMinutes == mins
                            }
                            val bgColor by animateColorAsState(
                                targetValue = if (selected) {
                                    VakitBrandColors.GunPaper
                                } else {
                                    VakitBrandColors.ObsidianSurface
                                },
                                animationSpec = tween(200),
                                label = "reminder_bg_$mins"
                            )
                            val txtColor by animateColorAsState(
                                targetValue = if (selected) {
                                    VakitBrandColors.ObsidianDeep
                                } else {
                                    VakitBrandColors.TextSecondary
                                },
                                animationSpec = tween(200),
                                label = "reminder_txt_$mins"
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = bgColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (mins == 0) onTogglePreReminder(false)
                                        else onSelectPreReminderMinutesAll(mins)
                                    }
                                    .testTag("oobe_reminder_$mins")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (mins == 0) "Kapalı" else "$mins dk",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = txtColor
                                    )
                                }
                            }
                        }
                    }
                }

                IosInsetDivider(startPadding = 16.dp)

                // 3. Auto-Silent Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val active = state.preferences.autoSilentEnabled
                    IosIconBox(
                        iconRes = R.drawable.ic_vakit_moon,
                        tint = if (active) VakitBrandColors.EmeraldEnd else VakitBrandColors.GunPaper,
                        containerColor = if (active) {
                            VakitBrandColors.EmeraldStart.copy(alpha = 0.16f)
                        } else {
                            VakitBrandColors.ObsidianSurface
                        }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Namazda Sessiz",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = VakitBrandColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = active,
                        onCheckedChange = onToggleAutoSilent,
                        colors = iosSwitchColors(),
                        modifier = Modifier.testTag("oobe_auto_silent_switch")
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }

        Spacer(modifier = Modifier.height(10.dp))
        OnboardingPrimaryButton(
            label = stringResource(R.string.oobe_continue_button),
            accentColor = VakitBrandColors.GunPaper,
            onClick = onContinue,
            testTag = "oobe_audio_next_btn"
        )
    }
}

/**
 * Step 4: Crystal-Clear, Well-Ordered iPhone-Settings-style Complete Permissions Hub.
 * Groups all grantable permissions cleanly into:
 * 1. Temel Alarm İzinleri (Bildirimler, Tam Zamanlı Alarm, Tam Ekran Alarm, Pil Optimizasyonu)
 * 2. Ek İzinler (Rahatsız Etme Erişimi, Konum İzni, Android 16+ Canlı Bildirimler)
 * 3. Cihaz / Marka İzinleri (All actionable OEM steps e.g. Xiaomi Autostart, Pil Tasarrufu, Kilit Ekranı Açılır Pencere + Uygulama Bilgileri)
 * 4. Alarm Davranışı (Çalar Saat Modu)
 */
@Composable
internal fun PermissionsStepContent(
    state: VakitUiState,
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
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    val requiresFullScreenPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    val supportsLiveUpdates = com.example.alarm.LiveCountdownNotificationHelper.supportsAndroid16LiveUpdates()
    val oemProfile = state.oemBatteryProfile
    val actionableOemSteps = remember(oemProfile) {
        oemProfile.actionSteps.filter { it.buttonLabel != null }
    }

    val corePermissionFlags = buildList {
        add(state.hasNotificationPermission)
        add(state.canScheduleExactAlarms)
        if (requiresFullScreenPermission) {
            add(state.canUseFullScreenIntent)
        }
        add(state.isIgnoringBatteryOptimizations)
    }
    val totalCoreCount = corePermissionFlags.size
    val readyCoreCount = corePermissionFlags.count { it }
    val allCoreReady = readyCoreCount == totalCoreCount

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // Minimal Header + Animated Completion Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "İzinler",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    ),
                    color = VakitBrandColors.TextPrimary
                )

                val pillBg by animateColorAsState(
                    targetValue = if (allCoreReady) {
                        VakitBrandColors.EmeraldStart.copy(alpha = 0.16f)
                    } else {
                        VakitBrandColors.ObsidianCard
                    },
                    animationSpec = tween(300),
                    label = "perm_counter_bg"
                )
                Surface(
                    shape = CircleShape,
                    color = pillBg,
                    border = BorderStroke(
                        1.dp,
                        if (allCoreReady) {
                            VakitBrandColors.EmeraldStart.copy(alpha = 0.45f)
                        } else {
                            VakitBrandColors.ObsidianBorder.copy(alpha = 0.6f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (allCoreReady) {
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_check),
                                contentDescription = null,
                                tint = VakitBrandColors.EmeraldStart,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = if (allCoreReady) "Temel İzinler Hazır" else "$readyCoreCount / $totalCoreCount Temel",
                            style = TabularTimeStyle.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (allCoreReady) VakitBrandColors.EmeraldEnd else VakitBrandColors.TextSecondary
                        )
                    }
                }
            }

            // 1. TEMEL ALARM İZİNLERİ
            PermissionSectionHeader(title = "TEMEL ALARM İZİNLERİ")
            IosGroupedCard {
                IosPermissionRow(
                    iconRes = R.drawable.ic_vakit_bell,
                    title = "Bildirimler",
                    subtitle = "Vakit girdiğinde ezan ve uyarı gösterimi",
                    isReady = state.hasNotificationPermission,
                    actionLabel = "İzin Ver",
                    onAction = onRequestNotificationPermission,
                    testTag = "oobe_perm_notif_btn"
                )
                IosInsetDivider(startPadding = 64.dp)
                IosPermissionRow(
                    iconRes = R.drawable.ic_vakit_alarm,
                    title = "Tam Zamanlı Alarm",
                    subtitle = "Saniyesi saniyesine vakit zamanlaması",
                    isReady = state.canScheduleExactAlarms,
                    actionLabel = "Aç",
                    onAction = onRequestExactAlarmPermission,
                    testTag = "oobe_perm_alarm_btn"
                )
                if (requiresFullScreenPermission) {
                    IosInsetDivider(startPadding = 64.dp)
                    IosPermissionRow(
                        iconRes = R.drawable.ic_vakit_phone,
                        title = "Tam Ekran Alarm",
                        subtitle = "Kilit ekranında tam ekran çalar saat",
                        isReady = state.canUseFullScreenIntent,
                        actionLabel = "Aç",
                        onAction = onOpenFullScreenAlarmSettings,
                        testTag = "oobe_perm_fullscreen_btn"
                    )
                }
                IosInsetDivider(startPadding = 64.dp)
                IosPermissionRow(
                    iconRes = R.drawable.ic_vakit_battery,
                    title = "Pil Optimizasyonu",
                    subtitle = "Uyku modunda alarmın engellenmemesi",
                    isReady = state.isIgnoringBatteryOptimizations,
                    actionLabel = "Aç",
                    onAction = onOpenBatteryOptimizationSettings,
                    testTag = "oobe_perm_battery_btn"
                )
            }

            // 2. EK İZİNLER
            Spacer(modifier = Modifier.height(2.dp))
            PermissionSectionHeader(title = "EK İZİNLER")
            IosGroupedCard {
                IosPermissionRow(
                    iconRes = R.drawable.ic_vakit_silent,
                    title = "Rahatsız Etme Erişimi",
                    subtitle = "Namazda telefonu otomatik sessize alma",
                    isReady = state.hasDndPolicyAccess,
                    actionLabel = "Aç",
                    onAction = onRequestDndPolicyAccess,
                    testTag = "oobe_perm_dnd_btn"
                )
                IosInsetDivider(startPadding = 64.dp)
                IosPermissionRow(
                    iconRes = R.drawable.ic_vakit_gps,
                    title = "Konum İzni (GPS)",
                    subtitle = "İl ve ilçeyi çevrimdışı otomatik algılar",
                    isReady = state.hasLocationPermission,
                    actionLabel = "İzin Ver",
                    onAction = onRequestLocationPermission,
                    testTag = "oobe_perm_location_btn"
                )
                if (supportsLiveUpdates) {
                    val capsuleProfile = state.liveCapsuleProfile
                    val liveTitle = if (capsuleProfile.hasNativeOemCapsuleName &&
                        capsuleProfile.featureName != "Canlı Güncellemeler"
                    ) {
                        "Dinamik Ada (${capsuleProfile.featureName})"
                    } else {
                        "Dinamik Ada"
                    }
                    IosInsetDivider(startPadding = 64.dp)
                    IosPermissionRow(
                        iconRes = R.drawable.ic_vakit_sparkle,
                        title = liveTitle,
                        subtitle = "Durum çubuğu ve canlı kapsülde vakit sayacı",
                        isReady = state.canPostPromotedLiveUpdates,
                        actionLabel = "Aç",
                        onAction = onOpenLiveUpdateSettings,
                        testTag = "oobe_perm_live_btn"
                    )
                }
            }

            // 3. CİHAZ / MARKA İZİNLERİ (Xiaomi, Samsung, Huawei, Oppo, Vivo, or Generic App Info)
            Spacer(modifier = Modifier.height(2.dp))
            val oemHeaderTitle = if (oemProfile.isAggressiveOem) {
                "${oemProfile.brand.shortLabel.uppercase(java.util.Locale("tr", "TR"))} CİHAZ İZİNLERİ"
            } else {
                "UYGULAMA SİSTEM AYARLARI"
            }
            PermissionSectionHeader(title = oemHeaderTitle)
            IosGroupedCard {
                actionableOemSteps.forEachIndexed { index, step ->
                    if (index > 0) {
                        IosInsetDivider(startPadding = 64.dp)
                    }
                    val stepCompleted = step.id in state.preferences.completedOemSteps
                    val (stepIcon, shortTitle, shortSub) = when (step.actionType) {
                        com.example.alarm.OemStepActionType.AUTOSTART -> Triple(
                            R.drawable.ic_vakit_sync,
                            "Otomatik Başlatma",
                            "Arka planda ezanın kesintisiz başlaması"
                        )
                        com.example.alarm.OemStepActionType.BATTERY_SAVER -> Triple(
                            R.drawable.ic_vakit_battery,
                            "Pil Tasarrufu: Kısıtlama Yok",
                            "Cihaz pil yöneticisinin alarmı kapatmaması"
                        )
                        com.example.alarm.OemStepActionType.LOCK_SCREEN_POPUP -> Triple(
                            R.drawable.ic_vakit_phone,
                            "Kilit Ekranı Açılır Pencere",
                            "Kilitli ekranda tam ekran alarmın açılması"
                        )
                        else -> Triple(
                            R.drawable.ic_vakit_info,
                            step.title,
                            "Uygulama izinleri ve arka plan kontrolü"
                        )
                    }
                    IosPermissionRow(
                        iconRes = stepIcon,
                        title = shortTitle,
                        subtitle = shortSub,
                        isReady = stepCompleted,
                        readyLabel = "Açıldı",
                        actionLabel = "Aç",
                        onAction = {
                            onOpenOemStepSetting(oemProfile.brand, step.actionType, step.id)
                        },
                        testTag = "oobe_oem_${step.id}_btn"
                    )
                }

                // Always offer a direct App Info row if the OEM list didn't already include APP_INFO
                if (actionableOemSteps.none { it.actionType == com.example.alarm.OemStepActionType.APP_INFO }) {
                    if (actionableOemSteps.isNotEmpty()) {
                        IosInsetDivider(startPadding = 64.dp)
                    }
                    IosPermissionRow(
                        iconRes = R.drawable.ic_vakit_info,
                        title = "Uygulama Bilgileri",
                        subtitle = "Tüm sistem izinlerini tek ekranda gör",
                        isReady = false,
                        actionLabel = "Aç",
                        onAction = onOpenAppDetailsSettings,
                        testTag = "oobe_perm_app_info_btn"
                    )
                }
            }

            // 4. ALARM DAVRANIŞI
            Spacer(modifier = Modifier.height(2.dp))
            PermissionSectionHeader(title = "ALARM DAVRANIŞI")
            IosGroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val active = state.preferences.useAlarmClockForPrayers
                    IosIconBox(
                        iconRes = R.drawable.ic_vakit_clock,
                        tint = if (active) VakitBrandColors.EmeraldEnd else VakitBrandColors.GunPaper,
                        containerColor = if (active) {
                            VakitBrandColors.EmeraldStart.copy(alpha = 0.16f)
                        } else {
                            VakitBrandColors.ObsidianSurface
                        }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Çalar Saat Modu",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = VakitBrandColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Derin uykuda bile en yüksek öncelikle çalar",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = VakitBrandColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = active,
                        onCheckedChange = onToggleUseAlarmClock,
                        colors = iosSwitchColors(),
                        modifier = Modifier.testTag("oobe_alarm_clock_switch")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }

        Spacer(modifier = Modifier.height(10.dp))
        OnboardingPrimaryButton(
            label = stringResource(R.string.oobe_continue_button),
            accentColor = VakitBrandColors.GunPaper,
            onClick = onContinue,
            testTag = "oobe_permissions_next_btn"
        )
    }
}

@Composable
private fun PermissionSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.7.sp
        ),
        color = VakitBrandColors.TextSecondary.copy(alpha = 0.85f),
        modifier = Modifier.padding(start = 6.dp, top = 2.dp)
    )
}

/**
 * Step 5: Serene, Minimal Final Step (Theme · Large Text Live Animation · Compact Readiness Check).
 */
@Composable
internal fun PersonalizeStepContent(
    state: VakitUiState,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleElderlyReadingMode: (Boolean) -> Unit,
    onFinish: () -> Unit,
    isExitingToFinale: Boolean = false
) {
    val elderlyOn = state.preferences.elderlyReadingMode
    val previewTitleSp by animateFloatAsState(
        targetValue = if (elderlyOn) 21f else 16f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "elderly_preview_title_sp"
    )
    val previewTimeSp by animateFloatAsState(
        targetValue = if (elderlyOn) 27f else 20f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "elderly_preview_time_sp"
    )
    // Spec Section 5.2 Step 2: Existing setup form glides down +16dp and fades out in 250ms
    val formExitAlpha by animateFloatAsState(
        targetValue = if (isExitingToFinale) 0f else 1f,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "personalize_finale_exit_alpha"
    )
    val formExitTranslateYDp by animateFloatAsState(
        targetValue = if (isExitingToFinale) 16f else 0f,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "personalize_finale_exit_y"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = formExitAlpha
                translationY = formExitTranslateYDp.dp.toPx()
            }
            .padding(bottom = 18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Görünüm",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                ),
                color = VakitBrandColors.TextPrimary
            )

            // 1. Clean 3-Tile Theme Selector with Custom SVG Icons & Green Check Dot
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = state.preferences.themeMode == mode
                    val iconRes = when (mode) {
                        ThemeMode.DYNAMIC -> R.drawable.ic_vakit_auto_theme
                        ThemeMode.LIGHT -> R.drawable.ic_vakit_sun
                        ThemeMode.DARK -> R.drawable.ic_vakit_moon
                    }
                    IosThemeTile(
                        iconRes = iconRes,
                        label = mode.label,
                        selected = selected,
                        onClick = { onSelectThemeMode(mode) },
                        testTag = "oobe_theme_${mode.key}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2. Large Reading Mode + Smoothly Animated Live Preview inside 1 Grouped Card
            IosGroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IosIconBox(
                        iconRes = R.drawable.ic_vakit_text_size,
                        tint = if (elderlyOn) VakitBrandColors.EmeraldEnd else VakitBrandColors.GunPaper,
                        containerColor = if (elderlyOn) {
                            VakitBrandColors.EmeraldStart.copy(alpha = 0.16f)
                        } else {
                            VakitBrandColors.ObsidianSurface
                        }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Büyük Yazı",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = VakitBrandColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = elderlyOn,
                        onCheckedChange = onToggleElderlyReadingMode,
                        colors = iosSwitchColors(),
                        modifier = Modifier.testTag("oobe_elderly_switch")
                    )
                }

                IosInsetDivider(startPadding = 16.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Öğle",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = previewTitleSp.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = VakitBrandColors.TextPrimary
                    )
                    Text(
                        text = "13:15",
                        style = TabularTimeStyle.copy(
                            fontSize = previewTimeSp.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = VakitBrandColors.EmeraldEnd
                    )
                }
            }

            // 3. Minimal Summary Check Card (iPhone Settings Style)
            val activeSoundLabel = state.preferences.alertConfigs[PrayerType.OGLE]?.effectiveSoundLabel
                ?: "Billur Bildirim"
            IosGroupedCard {
                IosSummaryCheckRow(
                    iconRes = R.drawable.ic_vakit_pin,
                    label = "Konum",
                    value = state.selectedCity.displayName
                )
                IosInsetDivider(startPadding = 64.dp)
                IosSummaryCheckRow(
                    iconRes = R.drawable.ic_vakit_bell,
                    label = "Ses",
                    value = activeSoundLabel
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        OnboardingPrimaryButton(
            label = stringResource(R.string.oobe_finish_button),
            accentColor = VakitBrandColors.WarmSand,
            contentColor = VakitBrandColors.BrandEmerald,
            enabled = !isExitingToFinale,
            onClick = onFinish,
            testTag = "oobe_finish_btn"
        )
    }
}

// -----------------------------------------------------------------------------
// Shared iPhone-Settings-Inspired Minimal UI Primitives (60 FPS GPU-Accelerated)
// -----------------------------------------------------------------------------

@Composable
private fun IosGroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = VakitBrandColors.ObsidianCard,
        border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun IosInsetDivider(startPadding: androidx.compose.ui.unit.Dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startPadding, end = 16.dp),
        thickness = 0.8.dp,
        color = VakitBrandColors.ObsidianBorder.copy(alpha = 0.5f)
    )
}

@Composable
private fun IosIconBox(
    @DrawableRes iconRes: Int,
    tint: Color,
    containerColor: Color
) {
    val animatedContainer by animateColorAsState(
        targetValue = containerColor,
        animationSpec = tween(260),
        label = "ios_icon_bg"
    )
    val animatedTint by animateColorAsState(
        targetValue = tint,
        animationSpec = tween(260),
        label = "ios_icon_tint"
    )
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(animatedContainer, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = animatedTint,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun IosSegmentedCategoryBar(
    selectedCategory: SoundCategory,
    onSelectCategory: (SoundCategory) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VakitBrandColors.ObsidianSurface,
        border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val items = listOf(
                SoundCategory.CHIME to "Bildirim Zili",
                SoundCategory.EZAN to "Gerçek Ezan"
            )
            items.forEach { (category, shortLabel) ->
                val selected = selectedCategory == category
                val bgColor by animateColorAsState(
                    targetValue = if (selected) VakitBrandColors.GunPaper else Color.Transparent,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "seg_bg_${category.name}"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) VakitBrandColors.ObsidianDeep else VakitBrandColors.TextSecondary,
                    animationSpec = tween(220),
                    label = "seg_txt_${category.name}"
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bgColor,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectCategory(category) }
                        .testTag("oobe_sound_tab_${category.name.lowercase(java.util.Locale.US)}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = shortLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = txtColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IosSoundRow(
    sound: SoundOption,
    isSelected: Boolean,
    isPlaying: Boolean,
    onSelect: () -> Unit,
    onTogglePreview: () -> Unit
) {
    val checkScale by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "sound_check_scale_${sound.id}"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(onClick = onSelect)
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
            .testTag("oobe_sound_${sound.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center
        ) {
            if (checkScale > 0.02f) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                        }
                        .background(VakitBrandColors.EmeraldStart, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_vakit_check),
                        contentDescription = null,
                        tint = VakitBrandColors.ObsidianDeep,
                        modifier = Modifier.size(13.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .background(Color.Transparent, CircleShape)
                        .clip(CircleShape)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(1.5.dp, VakitBrandColors.ObsidianBorder),
                        modifier = Modifier.fillMaxSize()
                    ) {}
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = sound.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (isSelected) VakitBrandColors.TextPrimary else VakitBrandColors.TextPrimary.copy(alpha = 0.86f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        IconButton(
            onClick = onTogglePreview,
            modifier = Modifier.testTag("oobe_preview_${sound.id}")
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        if (isPlaying) {
                            VakitBrandColors.EmeraldStart.copy(alpha = 0.18f)
                        } else {
                            VakitBrandColors.ObsidianSurface
                        },
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(
                        if (isPlaying) R.drawable.ic_vakit_stop else R.drawable.ic_vakit_play
                    ),
                    contentDescription = stringResource(
                        if (isPlaying) R.string.preview_stop_cd else R.string.preview_play_cd
                    ),
                    tint = if (isPlaying) VakitBrandColors.EmeraldEnd else VakitBrandColors.GunPaper,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun IosPermissionRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String? = null,
    isReady: Boolean,
    readyLabel: String = "Hazır",
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String
) {
    // Brief celebratory green highlight sweep when a permission becomes granted
    val flashAlpha = remember { Animatable(0f) }
    var previousReady by remember { mutableStateOf(isReady) }
    LaunchedEffect(isReady) {
        if (isReady && !previousReady) {
            flashAlpha.snapTo(0.22f)
            flashAlpha.animateTo(0f, tween(650, easing = FastOutSlowInEasing))
        }
        previousReady = isReady
    }

    val rowInteractionSource = remember { MutableInteractionSource() }
    val pressed by rowInteractionSource.collectIsPressedAsState()
    val btnScale by animateFloatAsState(
        targetValue = if (pressed && !isReady) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "perm_btn_scale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(VakitBrandColors.EmeraldStart.copy(alpha = flashAlpha.value))
            .clickable(
                interactionSource = rowInteractionSource,
                indication = androidx.compose.material3.ripple(color = VakitBrandColors.EmeraldStart),
                onClick = onAction
            )
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IosIconBox(
            iconRes = iconRes,
            tint = if (isReady) VakitBrandColors.EmeraldEnd else VakitBrandColors.GunPaper,
            containerColor = if (isReady) {
                VakitBrandColors.EmeraldStart.copy(alpha = 0.16f)
            } else {
                VakitBrandColors.ObsidianSurface
            }
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = VakitBrandColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = VakitBrandColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        AnimatedContent(
            targetState = isReady,
            transitionSpec = {
                (scaleIn(
                    initialScale = 0.65f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeIn(tween(220))) togetherWith (scaleOut(
                    targetScale = 0.85f,
                    animationSpec = tween(160)
                ) + fadeOut(tween(140)))
            },
            label = "perm_state_$testTag"
        ) { granted ->
            if (granted) {
                Row(
                    modifier = Modifier.heightIn(min = 36.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = readyLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = VakitBrandColors.EmeraldEnd
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(VakitBrandColors.EmeraldStart, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_check),
                            contentDescription = null,
                            tint = VakitBrandColors.ObsidianDeep,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VakitBrandColors.GunPaper,
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .graphicsLayer {
                            scaleX = btnScale
                            scaleY = btnScale
                        }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = VakitBrandColors.ObsidianDeep
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IosThemeTile(
    @DrawableRes iconRes: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "theme_tile_scale"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "theme_check_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) VakitBrandColors.EmeraldStart else VakitBrandColors.ObsidianBorder.copy(alpha = 0.55f),
        animationSpec = tween(220),
        label = "theme_border"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) VakitBrandColors.ObsidianCard else VakitBrandColors.ObsidianCard.copy(alpha = 0.72f),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 86.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = VakitBrandColors.GunPaper),
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (checkScale > 0.02f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(18.dp)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                        }
                        .background(VakitBrandColors.EmeraldStart, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_vakit_check),
                        contentDescription = null,
                        tint = VakitBrandColors.ObsidianDeep,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(vertical = 14.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = label,
                    tint = if (selected) VakitBrandColors.GunPaper else VakitBrandColors.TextSecondary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (selected) VakitBrandColors.TextPrimary else VakitBrandColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun IosSummaryCheckRow(
    @DrawableRes iconRes: Int,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IosIconBox(
            iconRes = iconRes,
            tint = VakitBrandColors.EmeraldEnd,
            containerColor = VakitBrandColors.EmeraldStart.copy(alpha = 0.14f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = VakitBrandColors.TextSecondary
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            color = VakitBrandColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(20.dp)
                .background(VakitBrandColors.EmeraldStart, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_vakit_check),
                contentDescription = null,
                tint = VakitBrandColors.ObsidianDeep,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun iosSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = VakitBrandColors.ObsidianDeep,
    checkedTrackColor = VakitBrandColors.EmeraldStart,
    uncheckedThumbColor = VakitBrandColors.TextSecondary,
    uncheckedTrackColor = VakitBrandColors.ObsidianSurface,
    uncheckedBorderColor = VakitBrandColors.ObsidianBorder
)
