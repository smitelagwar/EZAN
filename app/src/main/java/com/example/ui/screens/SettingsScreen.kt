package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.PrayerType
import com.example.model.ThemeMode
import com.example.ui.VakitUiState

enum class SettingsCategory(
    val key: String,
    val labelRes: Int,
    val subtitle: String,
    val icon: ImageVector
) {
    EZAN_SOUND(
        key = "ezan",
        labelRes = R.string.settings_cat_ezan,
        subtitle = "Ses, MP3, makamlar",
        icon = Icons.Rounded.MusicNote
    ),
    CUMA_SILENT(
        key = "cuma_silent",
        labelRes = R.string.settings_cat_cuma_silent,
        subtitle = "Cuma ve sessiz mod",
        icon = Icons.Rounded.DoNotDisturbOn
    ),
    LOCATION_DISPLAY(
        key = "location_display",
        labelRes = R.string.settings_cat_location_display,
        subtitle = "Konum, önbellek, yazı",
        icon = Icons.Rounded.LocationOn
    ),
    BATTERY_DEVICE(
        key = "battery_device",
        labelRes = R.string.settings_cat_battery_device,
        subtitle = "Pil, alarm, izinler",
        icon = Icons.Rounded.BatteryChargingFull
    )
}

@Composable
fun SettingsScreen(
    state: VakitUiState,
    onOpenCityPicker: () -> Unit,
    onSync30Days: () -> Unit,
    onSyncAnnualCache: () -> Unit,
    onToggleBackgroundAutoRefresh: (Boolean) -> Unit,
    onPinHomeWidget: () -> Unit,
    onToggleElderlyReadingMode: (Boolean) -> Unit,
    onChangeEzanVolumePercent: (Int) -> Unit,
    onPreviewCurrentEzanVolume: () -> Unit,
    onTogglePreReminder: (Boolean) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit,
    onToggleFridayReminder: (Boolean) -> Unit,
    onSelectFridayReminderMinutes: (Int) -> Unit,
    onToggleFridayAutoSilent: (Boolean) -> Unit,
    onSelectFridayAutoSilentDuration: (Int) -> Unit,
    onToggleAutoSilent: (Boolean) -> Unit,
    onSelectAutoSilentDuration: (Int) -> Unit,
    onRequestDndPolicyAccess: () -> Unit,
    onTestAutoSilentNow: () -> Unit,
    onRestoreRingerNow: () -> Unit,
    onToggleBuiltInPreview: (String) -> Unit,
    onToggleCustomPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit,
    onPickAudioFileForAll: () -> Unit,
    onPickSystemRingtoneForAll: () -> Unit,
    onResetCustomAudioToDefaultMakam: () -> Unit,
    onConfigurePrayer: (PrayerType) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onSendTestNotification: () -> Unit,
    onToggleAlarmAudioStream: (Boolean) -> Unit,
    onToggleUseAlarmClock: (Boolean) -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenAppBatteryDetails: () -> Unit,
    onTogglePauseEzanDuringCall: (Boolean) -> Unit,
    onToggleSilenceEzanOnFlip: (Boolean) -> Unit,
    onToggleSilenceEzanOnVolumeKey: (Boolean) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onChangeTemkinOffset: (Int) -> Unit,
    onReopenOnboardingWizard: () -> Unit,
    onResetApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by rememberSaveable { mutableStateOf(SettingsCategory.EZAN_SOUND) }
    val listState = rememberLazyListState()

    val batteryOrPermNeedsAttention = !state.isIgnoringBatteryOptimizations ||
        !state.hasNotificationPermission ||
        !state.canScheduleExactAlarms

    LaunchedEffect(selectedCategory) {
        if (listState.firstVisibleItemIndex > 1) {
            listState.animateScrollToItem(0)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Elder-friendly top header with 1-tap Kolay Okuma toggle
        item(key = "settings_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "İlgili kategoriye dokunarak kolayca düzenleyin",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                QuickElderlyModeChip(
                    enabled = state.preferences.elderlyReadingMode,
                    onToggle = { onToggleElderlyReadingMode(!state.preferences.elderlyReadingMode) }
                )
            }
        }

        // 2. Clean 2x2 Category Grid (all 4 groups visible at once, zero horizontal scrolling)
        item(key = "settings_category_grid") {
            SettingsCategoryGrid(
                selected = selectedCategory,
                showBatteryAttentionDot = batteryOrPermNeedsAttention,
                onSelect = { selectedCategory = it }
            )
        }

        // 3. Selected Category Content
        when (selectedCategory) {
            SettingsCategory.EZAN_SOUND -> {
                item(key = "cat_ezan_volume") {
                    EzanVolumeControlCard(
                        volumePercent = state.preferences.ezanVolumePercent,
                        isPlayingAny = state.playingSoundId != null,
                        onChangeVolume = onChangeEzanVolumePercent,
                        onPreviewVolume = onPreviewCurrentEzanVolume
                    )
                }
                item(key = "cat_custom_audio") {
                    CustomAudioSourceCard(
                        state = state,
                        onPickAudioFileForAll = onPickAudioFileForAll,
                        onPickSystemRingtoneForAll = onPickSystemRingtoneForAll,
                        onToggleCustomPreview = onToggleCustomPreview,
                        onResetToDefaultMakam = onResetCustomAudioToDefaultMakam
                    )
                }
                item(key = "cat_sound_gallery") {
                    SoundGalleryCard(
                        state = state,
                        onToggleBuiltInPreview = onToggleBuiltInPreview,
                        onApplyBuiltInToAll = onApplyBuiltInToAll
                    )
                }
                item(key = "cat_pre_reminder") {
                    PreReminderCard(
                        state = state,
                        onTogglePreReminder = onTogglePreReminder,
                        onSelectPreReminderMinutesAll = onSelectPreReminderMinutesAll
                    )
                }
                item(key = "cat_prayer_rules") {
                    PrayerRulesCard(
                        state = state,
                        onConfigurePrayer = onConfigurePrayer
                    )
                }
            }

            SettingsCategory.CUMA_SILENT -> {
                item(key = "cat_friday_special") {
                    FridaySpecialCard(
                        state = state,
                        onToggleFridayReminder = onToggleFridayReminder,
                        onSelectFridayReminderMinutes = onSelectFridayReminderMinutes,
                        onToggleFridayAutoSilent = onToggleFridayAutoSilent,
                        onSelectFridayAutoSilentDuration = onSelectFridayAutoSilentDuration,
                        onRequestDndPolicyAccess = onRequestDndPolicyAccess
                    )
                }
                item(key = "cat_auto_silent") {
                    AutoSilentCard(
                        state = state,
                        onToggleAutoSilent = onToggleAutoSilent,
                        onSelectAutoSilentDuration = onSelectAutoSilentDuration,
                        onRequestDndPolicyAccess = onRequestDndPolicyAccess,
                        onTestAutoSilentNow = onTestAutoSilentNow,
                        onRestoreRingerNow = onRestoreRingerNow
                    )
                }
            }

            SettingsCategory.LOCATION_DISPLAY -> {
                item(key = "cat_elderly_mode") {
                    ElderlyReadingModeCard(
                        enabled = state.preferences.elderlyReadingMode,
                        onToggle = onToggleElderlyReadingMode
                    )
                }
                item(key = "cat_saved_location") {
                    SavedLocationCard(
                        state = state,
                        onOpenCityPicker = onOpenCityPicker,
                        onSync30Days = onSync30Days,
                        onSyncAnnualCache = onSyncAnnualCache,
                        onToggleBackgroundAutoRefresh = onToggleBackgroundAutoRefresh
                    )
                }
                item(key = "cat_appearance") {
                    AppearanceCalibrationCard(
                        state = state,
                        onSelectThemeMode = onSelectThemeMode,
                        onChangeTemkinOffset = onChangeTemkinOffset
                    )
                }
                item(key = "cat_widget") {
                    HomeWidgetPromoCard(onPinHomeWidget = onPinHomeWidget)
                }
                item(key = "cat_replay_oobe") {
                    ReplayOnboardingCard(onReopenOnboardingWizard = onReopenOnboardingWizard)
                }
                item(key = "cat_reset_app") {
                    ResetAppCard(onConfirmResetApp = onResetApp)
                }
            }

            SettingsCategory.BATTERY_DEVICE -> {
                item(key = "cat_battery_health") {
                    BatteryOptimizationCard(
                        state = state,
                        onToggleUseAlarmClock = onToggleUseAlarmClock,
                        onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
                        onOpenAppBatteryDetails = onOpenAppBatteryDetails
                    )
                }
                item(key = "cat_device_compat") {
                    DeviceCompatibilityCard(
                        state = state,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onRequestExactAlarmPermission = onRequestExactAlarmPermission,
                        onToggleAlarmAudioStream = onToggleAlarmAudioStream,
                        onTogglePauseEzanDuringCall = onTogglePauseEzanDuringCall,
                        onToggleSilenceEzanOnFlip = onToggleSilenceEzanOnFlip,
                        onToggleSilenceEzanOnVolumeKey = onToggleSilenceEzanOnVolumeKey,
                        onSendTestNotification = onSendTestNotification
                    )
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun QuickElderlyModeChip(
    enabled: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (enabled) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (enabled) 1.5.dp else 1.dp,
            color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle)
            .testTag("quick_elderly_mode_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.TextIncrease,
                contentDescription = stringResource(R.string.elderly_mode_title),
                tint = if (enabled) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (enabled) "Büyük Yazı" else "Büyük Yazı",
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SettingsCategoryGrid(
    selected: SettingsCategory,
    showBatteryAttentionDot: Boolean,
    onSelect: (SettingsCategory) -> Unit
) {
    val rows = SettingsCategory.entries.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { category ->
                    val isSelected = category == selected
                    val hasAlertDot = category == SettingsCategory.BATTERY_DEVICE && showBatteryAttentionDot
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.8.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        tonalElevation = if (isSelected) 2.dp else 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 66.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onSelect(category) }
                            .testTag("settings_tab_${category.key}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            shape = RoundedCornerShape(12.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = category.icon,
                                        contentDescription = stringResource(category.labelRes),
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (hasAlertDot) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .align(Alignment.TopEnd)
                                            .background(MaterialTheme.colorScheme.tertiary, CircleShape)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(category.labelRes),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = category.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
