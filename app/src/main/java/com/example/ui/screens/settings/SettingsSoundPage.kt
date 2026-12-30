package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AlertMode
import com.example.model.PrayerType
import com.example.ui.VakitUiState
import com.example.ui.components.PrayerAlertSheetTab
import com.example.ui.components.VakitHardwareVolumeBar
import com.example.ui.components.VakitMotionEase
import com.example.ui.theme.LocalAnimationLevel

@Composable
internal fun SettingsSoundPage(
    state: VakitUiState,
    onChangeEzanVolumePercent: (Int) -> Unit,
    onPreviewCurrentEzanVolume: () -> Unit,
    onToggleBuiltInPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit,
    onSetPrayerOnTimeMode: (PrayerType, AlertMode) -> Unit,
    onTogglePreReminder: (Boolean) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit,
    onSelectPreReminderModeAll: (AlertMode) -> Unit,
    onSelectPreReminderSoundAll: (String, String) -> Unit,
    onToggleSinglePrayerPreReminder: (PrayerType, Boolean) -> Unit,
    onToggleFridayReminder: (Boolean) -> Unit,
    onSelectFridayReminderMinutes: (Int) -> Unit,
    onToggleFridayMuteOgleOnTime: (Boolean) -> Unit,
    onSelectFridayReminderMode: (AlertMode) -> Unit,
    onSelectFridayReminderSoundId: (String, String) -> Unit,
    onToggleFridayAutoSilent: (Boolean) -> Unit,
    onSelectFridayAutoSilentDuration: (Int) -> Unit,
    onConfigurePrayer: (PrayerType, PrayerAlertSheetTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val animLevel = LocalAnimationLevel.current
    var selectedTab by rememberSaveable { mutableStateOf(SoundAlertTab.ON_TIME) }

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
        // 1. Hardware-Stepped Volume Control (Always accessible at top)
        item(key = "sound_volume") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Ses Seviyesi")
                SettingsGroupCard {
                    VakitHardwareVolumeBar(
                        title = "Uyarı Sesi",
                        volumePercent = state.preferences.ezanVolumePercent,
                        maxSteps = state.volumeMaxSteps,
                        onChangeVolumePercent = onChangeEzanVolumePercent,
                        isPlayingPreview = state.playingSoundId != null,
                        onPreviewClick = onPreviewCurrentEzanVolume,
                        trackTestTag = "ezan_volume_slider",
                        stepLabelTestTag = "ezan_volume_step_label",
                        decreaseButtonTestTag = "ezan_volume_minus_btn",
                        increaseButtonTestTag = "ezan_volume_plus_btn",
                        previewButtonTestTag = "ezan_volume_test_btn",
                        modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)
                    )
                }
            }
        }

        // 2. Three Clear Category Cards (Vakitte · Öncesinde · Cuma) with Live Status
        item(key = "sound_category_selector") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Uyarı Kategorisi")
                SoundCategorySelectorRow(
                    selectedTab = selectedTab,
                    prefs = state.preferences,
                    onSelectTab = { selectedTab = it }
                )
            }
        }

        // 3. Dedicated Active Category Workspace
        item(key = "sound_category_workspace") {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    if (!animLevel.allowsMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else if (!animLevel.allowsRichMotion) {
                        fadeIn(tween(120)) togetherWith fadeOut(tween(90))
                    } else {
                        val movingRight = targetState.ordinal > initialState.ordinal
                        val enter = slideInHorizontally(tween(240, easing = VakitMotionEase)) { w ->
                            if (movingRight) w / 5 else -w / 5
                        } + fadeIn(tween(190))
                        val exit = slideOutHorizontally(tween(170, easing = FastOutSlowInEasing)) { w ->
                            if (movingRight) -w / 6 else w / 6
                        } + fadeOut(tween(130))
                        enter togetherWith exit
                    }
                },
                label = "sound_alert_category_workspace"
            ) { tab ->
                when (tab) {
                    SoundAlertTab.ON_TIME -> OnTimeAlertsSection(
                        state = state,
                        onTogglePrayerOnTime = onSetPrayerOnTimeMode,
                        onConfigurePrayerOnTime = { prayer ->
                            onConfigurePrayer(prayer, PrayerAlertSheetTab.ON_TIME)
                        },
                        onToggleBuiltInPreview = onToggleBuiltInPreview,
                        onApplyBuiltInToAll = onApplyBuiltInToAll
                    )

                    SoundAlertTab.PRE_REMINDER -> PreReminderAlertsSection(
                        state = state,
                        onTogglePreReminderMaster = onTogglePreReminder,
                        onSelectPreReminderMinutesAll = onSelectPreReminderMinutesAll,
                        onSelectPreReminderModeAll = onSelectPreReminderModeAll,
                        onSelectPreReminderSoundAll = onSelectPreReminderSoundAll,
                        onToggleSinglePrayerPreReminder = onToggleSinglePrayerPreReminder,
                        onConfigurePrayerPreReminder = { prayer ->
                            onConfigurePrayer(prayer, PrayerAlertSheetTab.PRE_REMINDER)
                        },
                        onToggleBuiltInPreview = onToggleBuiltInPreview
                    )

                    SoundAlertTab.FRIDAY -> FridayMosqueModeSection(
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
            }
        }

        item(key = "sound_footer") { SettingsFooterSpacer() }
    }
}
