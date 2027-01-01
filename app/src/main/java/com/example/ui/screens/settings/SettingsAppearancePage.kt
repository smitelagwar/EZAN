package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AnimationLevel
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.VakitGreenCheckCircle
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.AlabasterBackground
import com.example.ui.theme.BrassGoldSecondaryDark
import com.example.ui.theme.CardSurfaceDark
import com.example.ui.theme.CardSurfaceLight
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.InkOnBackground
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.StarlightOnBackground
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.SurfaceVariantLight
import com.example.ui.theme.TabularTimeStyle
import com.example.ui.theme.TurquoisePrimaryDark
import kotlin.math.roundToInt

/**
 * Dedicated Görünüm page: Theme selector, Büyük Yazı with live preview,
 * Sabit Ekran Parlaklığı, Home Day Switcher toggle, and binary Animasyonlar toggle.
 */
@Composable
internal fun SettingsAppearancePage(
    state: VakitUiState,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleElderlyReadingMode: (Boolean) -> Unit,
    onToggleAppBrightness: (Boolean) -> Unit = {},
    onChangeAppBrightnessPercent: (Int) -> Unit = {},
    onPreviewAppBrightnessPercent: (Int?) -> Unit = {},
    onToggleShowHomeDaySwitcher: (Boolean) -> Unit = {},
    onSelectAnimationLevel: (AnimationLevel) -> Unit,
    onSelectPerformanceMode: (com.example.model.PerformanceMode) -> Unit = {},
    onSelectLaunchSplashSpeed: (com.example.model.LaunchSplashSpeed) -> Unit = {},
    onSelectLaunchSplashPalette: (com.example.model.LaunchSplashPalette) -> Unit = {},
    onPreviewLaunchSplash: (com.example.ui.branding.mosque_launch.LaunchSplashMode) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val systemDark = isSystemInDarkTheme()
    val elderlyOn = state.preferences.elderlyReadingMode
    val appBrightnessOn = state.preferences.appBrightnessEnabled
    val appBrightnessPercent = state.preferences.appBrightnessPercent.coerceIn(
        UserPreferences.APP_BRIGHTNESS_MIN,
        UserPreferences.APP_BRIGHTNESS_MAX
    )
    val selectedTheme = state.preferences.themeMode
    val animationsEnabled = state.preferences.animationLevel != AnimationLevel.OFF

    val previewTitleSp by animateFloatAsState(
        targetValue = if (elderlyOn) 20.5f else 15.5f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = 0.76f, stiffness = 280f)
        } else if (animLevel.allowsMotion) {
            tween(120)
        } else {
            snap()
        },
        label = "settings_elderly_title_sp"
    )
    val previewTimeSp by animateFloatAsState(
        targetValue = if (elderlyOn) 26.5f else 19.5f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = 0.76f, stiffness = 280f)
        } else if (animLevel.allowsMotion) {
            tween(120)
        } else {
            snap()
        },
        label = "settings_elderly_time_sp"
    )
    val previewPadV by animateDpAsState(
        targetValue = if (elderlyOn) 15.dp else 11.dp,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = 0.8f, stiffness = 300f)
        } else if (animLevel.allowsMotion) {
            tween(120)
        } else {
            snap()
        },
        label = "settings_elderly_pad"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_appearance_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // 1. Theme Preview Selector Card
        item(key = "appearance_theme_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Tema")
                SettingsGroupCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                ThemePreviewTile(
                                    mode = mode,
                                    selected = selectedTheme == mode,
                                    onClick = { onSelectThemeMode(mode) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        ThemeLiveStatusRow(
                            themeMode = selectedTheme,
                            systemDark = systemDark
                        )
                    }
                }
            }
        }

        // 2. Display & Comfort Controls
        item(key = "appearance_display_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Ekran ve Okuma")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_text_size,
                        title = "Büyük Yazı",
                        subtitle = if (elderlyOn) {
                            "Sadeleştirilmiş ana ekran, büyük harfler ve geniş tuşlar"
                        } else {
                            "Standart görünüm ve yazı boyutu"
                        },
                        subtitleAccent = elderlyOn,
                        checked = elderlyOn,
                        onCheckedChange = onToggleElderlyReadingMode,
                        switchTag = "elderly_reading_mode_switch"
                    )

                    // Animated Live Typography Preview Pill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = SettingsGrid.CardHorizontal,
                                end = SettingsGrid.CardHorizontal,
                                bottom = 14.dp
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.52f))
                            .padding(horizontal = 14.dp, vertical = previewPadV)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Öğle",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = previewTitleSp.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                AnimatedContent(
                                    targetState = elderlyOn,
                                    transitionSpec = {
                                        if (animLevel.allowsMotion) {
                                            fadeIn(tween(animLevel.duration(180))) togetherWith
                                                fadeOut(tween(animLevel.duration(140)))
                                        } else {
                                            fadeIn(snap()) togetherWith fadeOut(snap())
                                        }
                                    },
                                    label = "elderly_badge_text"
                                ) { large ->
                                    Text(
                                        text = if (large) "Kolay okuma açık" else "Önizleme",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (large) green else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = "13:15",
                                style = TabularTimeStyle.copy(
                                    fontSize = previewTimeSp.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = green
                            )
                        }
                    }

                    SettingsDivider(insetToText = false)

                    AppBrightnessControlSection(
                        enabled = appBrightnessOn,
                        persistedPercent = appBrightnessPercent,
                        onToggleEnabled = onToggleAppBrightness,
                        onSelectPercent = onChangeAppBrightnessPercent,
                        onPreviewPercent = onPreviewAppBrightnessPercent
                    )

                    SettingsDivider(insetToText = false)

                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_nav_calendar,
                        title = "Dün / Bugün / Yarın",
                        subtitle = if (state.preferences.showHomeDaySwitcher) {
                            "Ana ekranda günler arası geçiş açık"
                        } else {
                            "Ana ekranda yalnızca bugün gösterilir"
                        },
                        subtitleAccent = state.preferences.showHomeDaySwitcher,
                        checked = state.preferences.showHomeDaySwitcher,
                        onCheckedChange = onToggleShowHomeDaySwitcher,
                        switchTag = "show_home_day_switcher_switch"
                    )

                    SettingsDivider(insetToText = false)

                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_sparkle,
                        title = "Animasyonlar",
                        subtitle = if (animationsEnabled) {
                            "Tüm geçiş ve vurgu animasyonları açık"
                        } else {
                            "Tüm animasyonlar kapalı"
                        },
                        subtitleAccent = animationsEnabled,
                        checked = animationsEnabled,
                        onCheckedChange = { enabled ->
                            onSelectAnimationLevel(if (enabled) AnimationLevel.FULL else AnimationLevel.OFF)
                        },
                        switchTag = "anim_enabled_switch"
                    )

                    SettingsDivider(insetToText = false)

                    PerformanceModeSection(
                        selectedMode = state.preferences.performanceMode,
                        onSelectMode = onSelectPerformanceMode
                    )
                }
            }
        }

        // 3. Launch Scene Studio Card (Speed, Palette, Live Epic & Daily Preview)
        item(key = "appearance_launch_splash_group") {
            LaunchSplashSettingsCard(
                selectedSpeed = state.preferences.launchSplashSpeed,
                selectedPalette = state.preferences.launchSplashPalette,
                animationsEnabled = animationsEnabled,
                onSelectSpeed = onSelectLaunchSplashSpeed,
                onSelectPalette = onSelectLaunchSplashPalette,
                onPreviewLaunchMode = onPreviewLaunchSplash
            )
        }

        item(key = "appearance_footer") { SettingsFooterSpacer() }
    }
}

@Composable
private fun PerformanceModeSection(
    selectedMode: com.example.model.PerformanceMode,
    onSelectMode: (com.example.model.PerformanceMode) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val green = vakitSuccessGreen()
    val profile = remember(context) {
        com.example.util.DevicePerformanceProfile.inspect(context)
    }
    val effectiveLightweight = com.example.util.DevicePerformanceProfile.resolveLightweightMode(
        mode = selectedMode,
        profile = profile
    )
    val subtitle = when (selectedMode) {
        com.example.model.PerformanceMode.AUTO -> if (profile.autoRecommendsLightweight) {
            "Eski veya düşük RAM cihaz algılandı · Hafif Mod etkin"
        } else {
            "Modern cihaz algılandı · Tam Kalite etkin"
        }
        com.example.model.PerformanceMode.LIGHTWEIGHT ->
            "Eski cihazlar ve pil tasarrufu için hafif çizim modu etkin"
        com.example.model.PerformanceMode.FULL_QUALITY ->
            "Tüm modern animasyonlar ve görsel efektler tam kapasite açık"
    }
    val badgeText = if (effectiveLightweight) "Hafif Mod" else "Tam Kalite"
    val modes = com.example.model.PerformanceMode.entries

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = SettingsGrid.CardHorizontal,
                vertical = 14.dp
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsLeadingIcon(
                iconRes = R.drawable.ic_vakit_battery,
                tintOverride = if (effectiveLightweight) green else MaterialTheme.colorScheme.primary
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Performans Modu",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = green.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = green,
                            modifier = Modifier
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                .testTag("performance_mode_active_badge")
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SettingsChipRow(
            labels = modes.map { it.label },
            selectedIndex = modes.indexOf(selectedMode).coerceAtLeast(0),
            onSelect = { index -> onSelectMode(modes[index]) },
            testTags = modes.map { "performance_mode_${it.key}" }
        )
    }
}

/**
 * Zero-permission app-scoped screen brightness control ("Sabit Ekran Parlaklığı").
 */
@Composable
private fun AppBrightnessControlSection(
    enabled: Boolean,
    persistedPercent: Int,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPercent: (Int) -> Unit,
    onPreviewPercent: (Int?) -> Unit
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    var sliderValue by remember { mutableFloatStateOf(persistedPercent.toFloat()) }

    LaunchedEffect(persistedPercent) {
        sliderValue = persistedPercent.toFloat()
    }

    DisposableEffect(Unit) {
        onDispose { onPreviewPercent(null) }
    }

    val shownPercent = sliderValue.roundToInt().coerceIn(
        UserPreferences.APP_BRIGHTNESS_MIN,
        UserPreferences.APP_BRIGHTNESS_MAX
    )

    SettingsSwitchRow(
        iconRes = R.drawable.ic_vakit_sun,
        title = "Sabit Ekran Parlaklığı",
        subtitle = if (enabled) {
            if (shownPercent >= UserPreferences.APP_BRIGHTNESS_MAX) {
                "Uygulama maksimum parlaklıkta açılır · Çıkınca eskiye döner"
            } else {
                "Uygulama %$shownPercent parlaklıkta açılır · Çıkınca eskiye döner"
            }
        } else {
            "Telefon kısık olsa bile uygulama seçilen parlaklıkta açılır"
        },
        subtitleAccent = enabled,
        checked = enabled,
        onCheckedChange = onToggleEnabled,
        switchTag = "app_brightness_switch"
    )

    AnimatedVisibility(
        visible = enabled,
        enter = if (animLevel.allowsMotion) {
            expandVertically(tween(animLevel.duration(220, 110))) +
                fadeIn(tween(animLevel.duration(180, 90)))
        } else {
            EnterTransition.None
        },
        exit = if (animLevel.allowsMotion) {
            shrinkVertically(tween(animLevel.duration(170, 90))) +
                fadeOut(tween(animLevel.duration(130, 80)))
        } else {
            ExitTransition.None
        }
    ) {
        val presets = UserPreferences.APP_BRIGHTNESS_PRESETS
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = SettingsGrid.CardHorizontal,
                    end = SettingsGrid.CardHorizontal,
                    bottom = 14.dp
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Açılış Parlaklığı",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = green.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (shownPercent >= UserPreferences.APP_BRIGHTNESS_MAX) {
                            "%100 · Maks"
                        } else {
                            "%$shownPercent"
                        },
                        style = TabularTimeStyle.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = green,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("app_brightness_value_badge")
                    )
                }
            }

            SettingsChipRow(
                labels = presets.map { pct ->
                    if (pct >= UserPreferences.APP_BRIGHTNESS_MAX) "Maks" else "%$pct"
                },
                selectedIndex = presets.indexOf(shownPercent),
                onSelect = { idx ->
                    val chosen = presets[idx]
                    sliderValue = chosen.toFloat()
                    onPreviewPercent(null)
                    onSelectPercent(chosen)
                },
                testTags = presets.map { "brightness_preset_$it" }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_sun),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp)
                )
                Slider(
                    value = sliderValue,
                    onValueChange = { raw ->
                        sliderValue = raw
                        val rounded = raw.roundToInt().coerceIn(
                            UserPreferences.APP_BRIGHTNESS_MIN,
                            UserPreferences.APP_BRIGHTNESS_MAX
                        )
                        onPreviewPercent(rounded)
                    },
                    onValueChangeFinished = {
                        val finalPercent = sliderValue.roundToInt().coerceIn(
                            UserPreferences.APP_BRIGHTNESS_MIN,
                            UserPreferences.APP_BRIGHTNESS_MAX
                        )
                        onPreviewPercent(null)
                        onSelectPercent(finalPercent)
                    },
                    valueRange = UserPreferences.APP_BRIGHTNESS_MIN.toFloat()..UserPreferences.APP_BRIGHTNESS_MAX.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = green,
                        activeTrackColor = green,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("app_brightness_slider")
                )
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_sun),
                    contentDescription = null,
                    tint = green,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun ThemePreviewTile(
    mode: ThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            pressed && animLevel.allowsRichMotion -> 0.96f
            else -> 1f
        },
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
        } else {
            snap()
        },
        label = "theme_tile_scale_${mode.key}"
    )

    val borderColor by animateColorAsState(
        targetValue = if (selected) green else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        animationSpec = if (animLevel.allowsMotion) tween(animLevel.duration(220, 100)) else snap(),
        label = "theme_tile_border_${mode.key}"
    )

    val containerBg by animateColorAsState(
        targetValue = if (selected) green.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = if (animLevel.allowsMotion) tween(animLevel.duration(220, 100)) else snap(),
        label = "theme_tile_bg_${mode.key}"
    )

    val iconTilt by animateFloatAsState(
        targetValue = when {
            !selected -> 0f
            mode == ThemeMode.DYNAMIC -> 180f
            mode == ThemeMode.LIGHT -> 24f
            else -> -16f
        },
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(dampingRatio = 0.68f, stiffness = 240f)
        } else if (animLevel.allowsMotion) {
            tween(180)
        } else {
            snap()
        },
        label = "theme_icon_tilt_${mode.key}"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerBg,
        border = BorderStroke(if (selected) 1.5.dp else 0.75.dp, borderColor),
        modifier = modifier
            .heightIn(min = 104.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.RadioButton,
                onClick = onClick
            )
            .testTag("theme_mode_${mode.key}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(11.dp))
            ) {
                when (mode) {
                    ThemeMode.LIGHT -> LightMiniPreview(iconTilt = iconTilt)
                    ThemeMode.DARK -> DarkMiniPreview(iconTilt = iconTilt)
                    ThemeMode.DYNAMIC -> AutoSplitMiniPreview(iconTilt = iconTilt)
                }

                VakitGreenCheckCircle(
                    visible = selected,
                    size = 18.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                )
            }

            Text(
                text = mode.label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LightMiniPreview(iconTilt: Float) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AlabasterBackground)
            .padding(7.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_vakit_sun),
                contentDescription = null,
                tint = EmeraldPrimary,
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { rotationZ = iconTilt }
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(InkOnBackground.copy(alpha = 0.72f))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(CardSurfaceLight)
                    )
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(EmeraldPrimary)
                    )
                }
            }
        }
    }
}

@Composable
private fun DarkMiniPreview(iconTilt: Float) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightBackground)
            .padding(7.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_vakit_moon),
                contentDescription = null,
                tint = BrassGoldSecondaryDark,
                modifier = Modifier
                    .size(15.dp)
                    .graphicsLayer { rotationZ = iconTilt }
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(StarlightOnBackground.copy(alpha = 0.78f))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(CardSurfaceDark)
                    )
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(TurquoisePrimaryDark)
                    )
                }
            }
        }
    }
}

@Composable
private fun AutoSplitMiniPreview(iconTilt: Float) {
    Box(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(AlabasterBackground)
                    .padding(start = 6.dp, top = 7.dp, bottom = 7.dp, end = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.85f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SurfaceVariantLight)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(MidnightBackground)
                    .padding(start = 2.dp, top = 7.dp, bottom = 7.dp, end = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .fillMaxWidth(0.85f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SurfaceVariantDark)
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_vakit_auto_theme),
                contentDescription = null,
                tint = vakitSuccessGreen(),
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer { rotationZ = iconTilt }
            )
        }
    }
}

@Composable
private fun ThemeLiveStatusRow(
    themeMode: ThemeMode,
    systemDark: Boolean
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val isLightweight = com.example.ui.theme.LocalLightweightMode.current

    val dotAlpha = if (themeMode == ThemeMode.DYNAMIC && animLevel.allowsRichMotion && !isLightweight) {
        val infinite = rememberInfiniteTransition(label = "auto_theme_pulse")
        val a by infinite.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "auto_theme_dot_alpha"
        )
        a
    } else {
        1f
    }

    val statusText = when (themeMode) {
        ThemeMode.DYNAMIC -> if (systemDark) {
            "Sistem temasıyla uyumlu · Şu an Koyu"
        } else {
            "Sistem temasıyla uyumlu · Şu an Açık"
        }
        ThemeMode.LIGHT -> "Her zaman açık tema kullanılıyor"
        ThemeMode.DARK -> "Her zaman koyu tema kullanılıyor"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(green.copy(alpha = dotAlpha))
        )
        AnimatedContent(
            targetState = statusText,
            transitionSpec = {
                if (animLevel.allowsMotion) {
                    (fadeIn(tween(animLevel.duration(200))) + scaleIn(initialScale = 0.98f, animationSpec = tween(animLevel.duration(200))))
                        .togetherWith(fadeOut(tween(animLevel.duration(140))) + scaleOut(targetScale = 0.98f, animationSpec = tween(animLevel.duration(140))))
                } else {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                }
            },
            label = "theme_status_caption"
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("theme_auto_status_label")
            )
        }
    }
}
