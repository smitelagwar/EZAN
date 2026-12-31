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
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AnimationLevel
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import kotlin.math.roundToInt
import com.example.ui.components.VakitGreenCheckCircle
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.AlabasterBackground
import com.example.ui.theme.BrassGoldSecondaryDark
import com.example.ui.theme.CardSurfaceDark
import com.example.ui.theme.CardSurfaceLight
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.InkOnBackground
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MidnightBackground
import com.example.ui.theme.StarlightOnBackground
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.SurfaceVariantLight
import com.example.ui.theme.TabularTimeStyle
import com.example.ui.theme.TurquoisePrimaryDark

@Composable
internal fun SettingsLocationAppearancePage(
    state: VakitUiState,
    onOpenCityPicker: () -> Unit,
    onQuickRefreshLocation: () -> Unit = {},
    onToggleTravelAutoLocation: (Boolean) -> Unit = {},
    onSync30Days: () -> Unit,
    onSyncAnnualCache: () -> Unit,
    onCancelAnnualCache: () -> Unit = {},
    onClearPrayerCache: () -> Unit = {},
    onToggleBackgroundAutoRefresh: (Boolean) -> Unit,
    onToggleShowHomeDaySwitcher: (Boolean) -> Unit = {},
    onToggleElderlyReadingMode: (Boolean) -> Unit,
    onToggleAppBrightness: (Boolean) -> Unit = {},
    onChangeAppBrightnessPercent: (Int) -> Unit = {},
    onPreviewAppBrightnessPercent: (Int?) -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAnimationLevel: (AnimationLevel) -> Unit,
    onChangeTemkinOffset: (Int) -> Unit,
    onPinHomeWidget: () -> Unit,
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
            .testTag("settings_location_appearance_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // 1. APPEARANCE AT THE VERY TOP (Otomatik · Açık · Koyu + Büyük Yazı + Animasyonlar)
        item(key = "appearance_section") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsSectionHeader("Görünüm")

                // Animated Miniature Theme Preview Selector Card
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

                        // Subtle live status line confirming automatic system theme tracking
                        ThemeLiveStatusRow(
                            themeMode = selectedTheme,
                            systemDark = systemDark
                        )
                    }
                }

                // Reading Comfort & Motion Card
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

                    val currentAnimLevel = state.preferences.animationLevel
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingsLeadingIcon(iconRes = R.drawable.ic_vakit_sparkle)
                            Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
                            Text(
                                text = "Animasyonlar",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            MotionRhythmIndicator(level = currentAnimLevel)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        SettingsSegmentedControl(
                            labels = listOf("Tam", "Azalt", "Kapalı"),
                            selectedIndex = when (currentAnimLevel) {
                                AnimationLevel.FULL -> 0
                                AnimationLevel.REDUCED -> 1
                                AnimationLevel.OFF -> 2
                            },
                            onSelect = { idx ->
                                val next = when (idx) {
                                    1 -> AnimationLevel.REDUCED
                                    2 -> AnimationLevel.OFF
                                    else -> AnimationLevel.FULL
                                }
                                onSelectAnimationLevel(next)
                            },
                            testTags = listOf("anim_level_full", "anim_level_reduced", "anim_level_off")
                        )
                    }
                }
            }
        }

        // 2. LOCATION & OFFLINE SYNC
        item(key = "loc_section") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsSectionHeader("Konum")
                SettingsGroupCard {
                    SettingsNavRow(
                        iconRes = R.drawable.ic_vakit_pin,
                        title = state.selectedCity.displayName,
                        subtitle = if (state.cachedOfflineDaysCount > 0) {
                            "${state.cachedOfflineDaysCount} gün çevrimdışı hazır"
                        } else {
                            "Çevrimdışı yedek hazır"
                        },
                        trailingValue = "Değiştir",
                        trailingValueColor = green,
                        onClick = onOpenCityPicker,
                        testTag = "change_location_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_sync,
                        title = "Konumu GPS ile Yenile",
                        subtitle = if (state.isDetectingLocation) {
                            "GPS ile güncel konum alınıyor..."
                        } else {
                            "Tek dokunuşla bulunduğun konumu güncelle"
                        },
                        isLoading = state.isDetectingLocation,
                        isIconSpinning = state.isDetectingLocation,
                        enabled = !state.isDetectingLocation,
                        onClick = onQuickRefreshLocation,
                        testTag = "quick_refresh_location_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_nav_qibla,
                        title = "Seyahat Modu",
                        subtitle = if (state.preferences.travelAutoLocationEnabled) {
                            "Uygulama açıldığında şehir değiştiyse vakitleri otomatik günceller"
                        } else {
                            "Şehir değiştiğinde konumu ve vakitleri otomatik yenile"
                        },
                        subtitleAccent = state.preferences.travelAutoLocationEnabled,
                        checked = state.preferences.travelAutoLocationEnabled,
                        onCheckedChange = onToggleTravelAutoLocation,
                        switchTag = "travel_auto_location_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_sync,
                        title = "30 Günlük Güncelle",
                        subtitle = if (state.isSyncing) "Resmi Diyanet vakitleri alınıyor..." else "Resmi T.C. Diyanet verisi",
                        isLoading = state.isSyncing,
                        isIconSpinning = state.isSyncing,
                        enabled = !state.isSyncing && !state.isSyncingAnnual,
                        onClick = onSync30Days,
                        testTag = "sync_30_days_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_download,
                        title = "Yıllık Önbellek İndir",
                        subtitle = if (state.isSyncingAnnual) {
                            state.annualSyncProgress.currentLabel.ifBlank { "12 aylık takvim indiriliyor..." }
                        } else {
                            "İlk 30 gün Diyanet · 12 ay çevrimdışı"
                        },
                        isLoading = state.isSyncingAnnual,
                        enabled = !state.isSyncing && !state.isSyncingAnnual,
                        onClick = onSyncAnnualCache,
                        testTag = "sync_annual_cache_button"
                    )
                    AnnualSyncProgressStrip(
                        progress = state.annualSyncProgress,
                        onCancel = onCancelAnnualCache
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_auto_theme,
                        title = "Otomatik Güncelle",
                        subtitle = "Wi-Fi ve şarjda resmi 30 günü tazele",
                        checked = state.preferences.backgroundAutoRefreshEnabled,
                        onCheckedChange = onToggleBackgroundAutoRefresh,
                        switchTag = "bg_auto_refresh_switch"
                    )
                }

                OfflineCacheManagementCard(
                    cityDisplayName = state.selectedCity.displayName,
                    diagnostics = state.cacheDiagnostics,
                    isSyncingAny = state.isSyncing || state.isSyncingAnnual,
                    onClearCache = onClearPrayerCache
                )
            }
        }

        // 3. TOOLS & CALIBRATION
        item(key = "tools_section") {
            val offset = state.preferences.temkinOffsetMinutes
            val canDecrease = offset > -10
            val canIncrease = offset < 10

            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Araçlar")
                SettingsGroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SettingsGrid.MinRowHeight)
                            .padding(start = SettingsGrid.CardHorizontal, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsLeadingIcon(iconRes = R.drawable.ic_vakit_clock)
                        Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Temkin (dk)",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (offset == 0) "±10 dk ince ayar" else "Diyanet vaktine uygulanır",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (offset != 0) green else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(
                            visible = offset != 0,
                            enter = if (animLevel.allowsMotion) {
                                fadeIn(tween(animLevel.duration(180))) + expandHorizontally()
                            } else {
                                fadeIn(snap())
                            },
                            exit = if (animLevel.allowsMotion) {
                                fadeOut(tween(animLevel.duration(140))) + shrinkHorizontally()
                            } else {
                                fadeOut(snap())
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onChangeTemkinOffset(0) }
                                    .testTag("temkin_reset_button")
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Sıfırla",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = green
                                )
                            }
                        }

                        IconButton(
                            onClick = { onChangeTemkinOffset((offset - 1).coerceAtLeast(-10)) },
                            enabled = canDecrease,
                            modifier = Modifier.testTag("temkin_minus_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .alpha(if (canDecrease) 1f else 0.35f)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_minus),
                                    contentDescription = "1 dakika azalt",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        AnimatedContent(
                            targetState = offset,
                            transitionSpec = {
                                if (!animLevel.allowsMotion) {
                                    fadeIn(snap()) togetherWith fadeOut(snap())
                                } else {
                                    val up = targetState > initialState
                                    val dur = animLevel.duration(180, 90)
                                    (slideInVertically(tween(dur)) { if (up) it / 2 else -it / 2 } + fadeIn(tween(dur)))
                                        .togetherWith(
                                            slideOutVertically(tween(dur)) { if (up) -it / 2 else it / 2 } + fadeOut(tween(dur))
                                        )
                                }
                            },
                            label = "temkin_rolling_value",
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.widthIn(min = 34.dp)
                        ) { value ->
                            Text(
                                text = if (value > 0) "+$value" else "$value",
                                style = TabularTimeStyle.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (value != 0) green else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .widthIn(min = 34.dp)
                                    .testTag("temkin_value_text")
                            )
                        }

                        IconButton(
                            onClick = { onChangeTemkinOffset((offset + 1).coerceAtMost(10)) },
                            enabled = canIncrease,
                            modifier = Modifier.testTag("temkin_plus_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .alpha(if (canIncrease) 1f else 0.35f)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_plus),
                                    contentDescription = "1 dakika artır",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    SettingsDivider(insetToText = true)

                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_widget,
                        title = "Ana Ekran Widget'ı Ekle",
                        subtitle = "Canlı vakit ve geri sayım aracı",
                        onClick = onPinHomeWidget,
                        testTag = "pin_home_widget_button"
                    )
                }
            }
        }

        item(key = "loc_footer") { SettingsFooterSpacer() }
    }
}

/**
 * Zero-permission app-scoped screen brightness control for effortless readability.
 * Automatically elevates screen brightness when the app is open and restores the phone's
 * normal brightness the moment the user exits.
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
        title = "Otomatik Ekran Parlaklığı",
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

/**
 * High-craft miniature visual theme preview tile for Otomatik / Açık / Koyu.
 * Shows an authentic mini-card preview of each theme with tactile spring animation on select.
 */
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
            selected && animLevel.allowsRichMotion -> 1.0f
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
        targetValue = if (selected) {
            green
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        },
        animationSpec = if (animLevel.allowsMotion) tween(animLevel.duration(220, 100)) else snap(),
        label = "theme_tile_border_${mode.key}"
    )

    val containerBg by animateColorAsState(
        targetValue = if (selected) {
            green.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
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
            // Miniature live-style theme card artwork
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
            // Left half: Light theme swatch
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
            // Right half: Dark theme swatch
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

        // Centered rotating emblem bridging Light & Dark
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

    val dotAlpha = if (themeMode == ThemeMode.DYNAMIC && animLevel.allowsRichMotion) {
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

/**
 * Minimal 3-bar live motion preview so the user immediately sees Tam / Azalt / Kapalı in action.
 */
@Composable
private fun MotionRhythmIndicator(level: AnimationLevel) {
    val green = vakitSuccessGreen()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)

    val heights: List<Float> = when (level) {
        AnimationLevel.FULL -> {
            val infinite = rememberInfiniteTransition(label = "motion_full_wave")
            val b1 by infinite.animateFloat(
                initialValue = 6f,
                targetValue = 16f,
                animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "bar1"
            )
            val b2 by infinite.animateFloat(
                initialValue = 15f,
                targetValue = 6f,
                animationSpec = infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "bar2"
            )
            val b3 by infinite.animateFloat(
                initialValue = 8f,
                targetValue = 14f,
                animationSpec = infiniteRepeatable(tween(780, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "bar3"
            )
            listOf(b1, b2, b3)
        }
        AnimationLevel.REDUCED -> {
            val infinite = rememberInfiniteTransition(label = "motion_reduced_breath")
            val b by infinite.animateFloat(
                initialValue = 8f,
                targetValue = 12f,
                animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "reduced_bar"
            )
            listOf(8f, b, 8f)
        }
        AnimationLevel.OFF -> listOf(7f, 7f, 7f)
    }

    val barColor by animateColorAsState(
        targetValue = if (level == AnimationLevel.OFF) muted else green,
        animationSpec = if (level.allowsMotion) tween(200) else snap(),
        label = "motion_bar_color"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(18.dp)
    ) {
        heights.forEach { h ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(h.dp)
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}
