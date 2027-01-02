package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AlertMode
import com.example.model.BuiltInSounds
import com.example.model.PrayerType
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.PrayerAlertSheetTab
import com.example.ui.components.VakitHardwareVolumeBar
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel

@Composable
internal fun SettingsSoundPage(
    state: VakitUiState,
    onChangeEzanVolumePercent: (Int) -> Unit,
    onPreviewCurrentEzanVolume: () -> Unit,
    onToggleFadeInEzan: (Boolean) -> Unit = {},
    onSelectFadeInDurationSeconds: (Int) -> Unit = {},
    onToggleFadeInImsakOnly: (Boolean) -> Unit = {},
    onPreviewFadeInEzan: () -> Unit = {},
    onToggleBuiltInPreview: (String) -> Unit,
    onToggleFridayReminder: (Boolean) -> Unit,
    onSelectFridayReminderMinutes: (Int) -> Unit,
    onToggleFridayMuteOgleOnTime: (Boolean) -> Unit,
    onSelectFridayReminderMode: (AlertMode) -> Unit,
    onSelectFridayReminderSoundId: (String, String) -> Unit,
    onToggleFridayAutoSilent: (Boolean) -> Unit,
    onSelectFridayAutoSilentDuration: (Int) -> Unit,
    onOpenOnTimeSubPage: () -> Unit,
    onOpenPreReminderSubPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animLevel = LocalAnimationLevel.current
    val green = vakitSuccessGreen()
    val prefs = state.preferences

    val activeOnTimeCount = remember(prefs.alertConfigs) {
        PrayerType.entries.count { type ->
            (prefs.alertConfigs[type]?.alertMode ?: type.defaultAlertMode) != AlertMode.SILENT
        }
    }
    val activeSoundShortTitle = remember(prefs.alertConfigs) {
        val ogleSoundId = prefs.alertConfigs[PrayerType.OGLE]?.soundId
        BuiltInSounds.findById(ogleSoundId).title.substringBefore(" ")
    }
    val onTimeSummary = if (activeOnTimeCount == 0) {
        "Kapalı"
    } else {
        "$activeOnTimeCount/6 açık · $activeSoundShortTitle"
    }

    val activePreCount = remember(prefs.preReminderEnabled, prefs.alertConfigs) {
        if (!prefs.preReminderEnabled) 0
        else PrayerType.entries.count { type ->
            (prefs.alertConfigs[type]?.preReminderMinutes ?: 0) > 0
        }
    }
    val preReminderSummary = if (!prefs.preReminderEnabled || activePreCount == 0) {
        "Kapalı"
    } else {
        "${prefs.defaultPreReminderMinutes} dk · $activePreCount/6 açık"
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_sound_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // 1. Minimalist iOS Volume Control Card
        item(key = "sound_volume") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SES SEVİYESİ",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.7.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onPreviewCurrentEzanVolume)
                            .padding(horizontal = 8.dp)
                            .testTag("ezan_volume_test_btn"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(
                                if (state.playingSoundId != null) R.drawable.ic_vakit_stop else R.drawable.ic_vakit_play
                            ),
                            contentDescription = null,
                            tint = if (state.playingSoundId != null) green else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (state.playingSoundId != null) "Durdur" else "Dene",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (state.playingSoundId != null) green else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                        )
                    }
                }
                VakitHardwareVolumeBar(
                    title = "",
                    volumePercent = prefs.ezanVolumePercent,
                    maxSteps = state.volumeMaxSteps,
                    onChangeVolumePercent = onChangeEzanVolumePercent,
                    isPlayingPreview = state.playingSoundId != null,
                    onPreviewClick = null,
                    trackTestTag = "ezan_volume_slider",
                    stepLabelTestTag = "ezan_volume_step_label",
                    decreaseButtonTestTag = "ezan_volume_minus_btn",
                    increaseButtonTestTag = "ezan_volume_plus_btn",
                    previewButtonTestTag = "ezan_volume_test_btn"
                )
            }
        }

        // 2. Sub-categories for On-Time ("Vakitte") and Pre-Reminder ("Vakitten Önce")
        item(key = "sound_alert_subcategories") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Uyarı Kategorileri")
                SettingsGroupCard {
                    SettingsNavRow(
                        iconRes = R.drawable.ic_vakit_bell,
                        title = "Vakitte",
                        subtitle = "Vakit bazlı uyarılar ve ezan sesleri",
                        trailingValue = onTimeSummary,
                        trailingValueColor = if (activeOnTimeCount > 0) green else null,
                        onClick = onOpenOnTimeSubPage,
                        testTag = "settings_sound_cat_on_time"
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        iconRes = R.drawable.ic_vakit_clock,
                        title = "Vakitten Önce",
                        subtitle = "Vakit öncesi hatırlatma süresi ve sesi",
                        trailingValue = preReminderSummary,
                        trailingValueColor = if (activePreCount > 0) green else null,
                        onClick = onOpenPreReminderSubPage,
                        testTag = "settings_sound_cat_pre_reminder"
                    )
                }
            }
        }

        // 3. Standalone Gradual Crescendo ("Artarak Yükselen Ses") Card
        item(key = "fade_in_sound_section") {
            SettingsGroupCard {
                SettingsSwitchRow(
                    iconRes = R.drawable.ic_vakit_volume,
                    title = "Artarak Yükselen Ses",
                    subtitle = if (prefs.fadeInEzanEnabled) {
                        "${prefs.fadeInDurationSeconds} sn · ${if (prefs.fadeInImsakOnly) "Sadece İmsak" else "Tüm vakitler"}"
                    } else {
                        "Ezan kısık başlayıp yavaşça yükselir"
                    },
                    subtitleAccent = prefs.fadeInEzanEnabled,
                    checked = prefs.fadeInEzanEnabled,
                    onCheckedChange = onToggleFadeInEzan,
                    switchTag = "fade_in_ezan_switch"
                )

                AnimatedVisibility(
                    visible = prefs.fadeInEzanEnabled,
                    enter = if (animLevel.allowsMotion) {
                        expandVertically(tween(animLevel.duration(220, 110))) + fadeIn(tween(animLevel.duration(180, 90)))
                    } else EnterTransition.None,
                    exit = if (animLevel.allowsMotion) {
                        shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
                    } else ExitTransition.None
                ) {
                    val durations = UserPreferences.FADE_IN_DURATION_OPTIONS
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
                        Text(
                            text = "Yükselme Süresi",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SettingsChipRow(
                            labels = durations.map { "$it sn" },
                            selectedIndex = durations.indexOf(prefs.fadeInDurationSeconds),
                            onSelect = { idx -> onSelectFadeInDurationSeconds(durations[idx]) },
                            testTags = durations.map { "fade_in_dur_$it" }
                        )

                        Text(
                            text = "Hangi Vakitlerde Geçerli?",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SettingsSegmentedControl(
                            labels = listOf("Tüm Vakitler", "Sadece İmsak"),
                            selectedIndex = if (prefs.fadeInImsakOnly) 1 else 0,
                            onSelect = { idx -> onToggleFadeInImsakOnly(idx == 1) },
                            testTags = listOf("fade_in_scope_all", "fade_in_scope_imsak")
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = green.copy(alpha = 0.12f),
                            border = BorderStroke(0.9.dp, green.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onPreviewFadeInEzan)
                                .testTag("fade_in_preview_btn")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (state.playingSoundId != null) R.drawable.ic_vakit_stop
                                        else R.drawable.ic_vakit_play
                                    ),
                                    contentDescription = null,
                                    tint = green,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (state.playingSoundId != null) {
                                        "Önizlemeyi Durdur"
                                    } else {
                                        "Artarak Yükselmeyi Dinle (${prefs.fadeInDurationSeconds} sn)"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = green
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Standalone Cuma Mosque Mode Toggle Card at the bottom
        item(key = "friday_mosque_mode") {
            FridayMosqueStandaloneCard(
                state = state,
                onToggleFridayReminder = onToggleFridayReminder,
                onSelectFridayReminderMinutes = onSelectFridayReminderMinutes,
                onToggleFridayMuteOgleOnTime = onToggleFridayMuteOgleOnTime,
                onSelectFridayReminderMode = onSelectFridayReminderMode,
                onSelectFridayReminderSoundId = onSelectFridayReminderSoundId,
                onToggleFridayAutoSilent = onToggleFridayAutoSilent,
                onSelectFridayAutoSilentDuration = onSelectFridayAutoSilentDuration,
                onToggleBuiltInPreview = onToggleBuiltInPreview
            )
        }

        item(key = "sound_footer") { SettingsFooterSpacer() }
    }
}

/**
 * Dedicated sub-page for "Vakitte" (on-time prayer alerts & built-in ezan/chime picker),
 * pushed onto InteractiveSwipeBackStack from Ses & Uyarılar.
 */
@Composable
internal fun SettingsSoundOnTimePage(
    state: VakitUiState,
    onSetPrayerOnTimeMode: (PrayerType, AlertMode) -> Unit,
    onToggleBuiltInPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit,
    onConfigurePrayer: (PrayerType, PrayerAlertSheetTab) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_sound_on_time_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        item(key = "on_time_prayers") {
            OnTimePrayerRulesCard(
                state = state,
                onTogglePrayerOnTime = onSetPrayerOnTimeMode,
                onConfigurePrayerOnTime = { prayer ->
                    onConfigurePrayer(prayer, PrayerAlertSheetTab.ON_TIME)
                }
            )
        }

        item(key = "on_time_sounds") {
            OnTimeQuickSoundPickerCard(
                state = state,
                onToggleBuiltInPreview = onToggleBuiltInPreview,
                onApplyBuiltInToAll = onApplyBuiltInToAll
            )
        }

        item(key = "on_time_footer") { SettingsFooterSpacer() }
    }
}

/**
 * Dedicated sub-page for "Vakitten Önce" (pre-reminder master controls & per-prayer rules),
 * pushed onto InteractiveSwipeBackStack from Ses & Uyarılar.
 */
@Composable
internal fun SettingsSoundPreReminderPage(
    state: VakitUiState,
    onTogglePreReminder: (Boolean) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit,
    onSelectPreReminderModeAll: (AlertMode) -> Unit,
    onSelectPreReminderSoundAll: (String, String) -> Unit,
    onToggleBuiltInPreview: (String) -> Unit,
    onToggleSinglePrayerPreReminder: (PrayerType, Boolean) -> Unit,
    onConfigurePrayer: (PrayerType, PrayerAlertSheetTab) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_sound_pre_reminder_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        item(key = "pre_reminder_master") {
            PreReminderMasterCard(
                state = state,
                onTogglePreReminderMaster = onTogglePreReminder,
                onSelectPreReminderMinutesAll = onSelectPreReminderMinutesAll,
                onSelectPreReminderModeAll = onSelectPreReminderModeAll,
                onSelectPreReminderSoundAll = onSelectPreReminderSoundAll,
                onToggleBuiltInPreview = onToggleBuiltInPreview
            )
        }

        item(key = "pre_reminder_prayers") {
            PreReminderPrayerRulesCard(
                state = state,
                onToggleSinglePrayerPreReminder = onToggleSinglePrayerPreReminder,
                onConfigurePrayerPreReminder = { prayer ->
                    onConfigurePrayer(prayer, PrayerAlertSheetTab.PRE_REMINDER)
                }
            )
        }

        item(key = "pre_reminder_footer") { SettingsFooterSpacer() }
    }
}
