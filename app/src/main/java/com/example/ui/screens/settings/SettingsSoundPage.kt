package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BuiltInSounds
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.SoundCategory
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.VakitGreenCheckCircle
import com.example.ui.components.VakitHardwareVolumeBar
import com.example.ui.components.VakitMotionEase
import com.example.ui.components.prayerIconRes
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel

@Composable
internal fun SettingsSoundPage(
    state: VakitUiState,
    onChangeEzanVolumePercent: (Int) -> Unit,
    onPreviewCurrentEzanVolume: () -> Unit,
    onToggleBuiltInPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit,
    onTogglePreReminder: (Boolean) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit,
    onConfigurePrayer: (PrayerType) -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current

    val activeSoundIds = state.preferences.alertConfigs.values
        .filter { it.prayerType != PrayerType.GUNES }
        .map { BuiltInSounds.findById(it.soundId).id }
        .toSet()
    val unifiedActiveId = activeSoundIds.singleOrNull()
    val defaultSound = BuiltInSounds.findById(state.preferences.alertConfigs[PrayerType.OGLE]?.soundId)
    var selectedCategory by rememberSaveable { mutableStateOf(defaultSound.category) }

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
        // 1. Hardware-Stepped Volume Control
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

        // 2. Notification Sound Gallery (Chimes / Optional Real Ezan)
        item(key = "sound_gallery") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsSectionHeader("Bildirim Sesi")
                SettingsSegmentedControl(
                    labels = listOf("Bildirim Zili", "Gerçek Ezan"),
                    selectedIndex = if (selectedCategory == SoundCategory.CHIME) 0 else 1,
                    onSelect = { idx ->
                        selectedCategory = if (idx == 0) SoundCategory.CHIME else SoundCategory.EZAN
                    },
                    testTags = listOf("settings_sound_tab_chime", "settings_sound_tab_ezan")
                )

                SettingsGroupCard {
                    AnimatedContent(
                        targetState = selectedCategory,
                        transitionSpec = {
                            if (!animLevel.allowsMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else if (!animLevel.allowsRichMotion) {
                                fadeIn(tween(110)) togetherWith fadeOut(tween(80))
                            } else {
                                val toEzan = targetState == SoundCategory.EZAN
                                val enter = slideInHorizontally(tween(220, easing = VakitMotionEase)) { w ->
                                    if (toEzan) w / 5 else -w / 5
                                } + fadeIn(tween(180))
                                val exit = slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { w ->
                                    if (toEzan) -w / 6 else w / 6
                                } + fadeOut(tween(130))
                                enter togetherWith exit
                            }
                        },
                        label = "settings_sound_category"
                    ) { category ->
                        val sounds = BuiltInSounds.all.filter { it.category == category }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            sounds.forEachIndexed { idx, sound ->
                                val isPlaying = state.playingSoundId == sound.id
                                val isApplied = unifiedActiveId == sound.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = SettingsGrid.MinRowHeight)
                                        .clickable { onApplyBuiltInToAll(sound.id, sound.title) }
                                        .padding(start = SettingsGrid.CardHorizontal, end = 6.dp, top = 4.dp, bottom = 4.dp)
                                        .testTag("apply_sound_all_${sound.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier.size(SettingsGrid.IconBoxSize),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Transparent,
                                            border = BorderStroke(1.4.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                                            modifier = Modifier.size(20.dp)
                                        ) {}
                                        VakitGreenCheckCircle(visible = isApplied, size = 22.dp)
                                    }
                                    Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
                                    Text(
                                        text = sound.title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontSize = 15.sp,
                                            fontWeight = if (isApplied) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onToggleBuiltInPreview(sound.id) },
                                        modifier = Modifier.testTag("preview_sound_${sound.id}")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .background(
                                                    if (isPlaying) green.copy(alpha = 0.16f)
                                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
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
                                                tint = if (isPlaying) green else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                                if (idx < sounds.lastIndex) {
                                    SettingsDivider(insetToText = true)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Pre-Prayer Reminder
        item(key = "sound_pre_reminder") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Ön Hatırlatma")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_clock,
                        title = "Vakit Öncesi Uyarı",
                        checked = state.preferences.preReminderEnabled,
                        onCheckedChange = onTogglePreReminder,
                        switchTag = "pre_reminder_switch"
                    )
                    AnimatedVisibility(
                        visible = state.preferences.preReminderEnabled,
                        enter = if (animLevel.allowsMotion) {
                            expandVertically(tween(animLevel.duration(210, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
                        } else EnterTransition.None,
                        exit = if (animLevel.allowsMotion) {
                            shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
                        } else ExitTransition.None
                    ) {
                        val options = UserPreferences.PRE_REMINDER_OPTIONS.reversed() // 3, 5, 10, 15, 20, 30
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsDivider(insetToText = false)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                options.chunked(3).forEach { rowOpts ->
                                    SettingsChipRow(
                                        labels = rowOpts.map { "$it dk" },
                                        selectedIndex = rowOpts.indexOf(state.preferences.defaultPreReminderMinutes),
                                        onSelect = { idx -> onSelectPreReminderMinutesAll(rowOpts[idx]) },
                                        testTags = rowOpts.map { "pre_reminder_all_$it" }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Per-Prayer Individual Rules
        item(key = "sound_prayer_rules") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Vakit Bazlı Uyarılar")
                SettingsGroupCard {
                    PrayerType.entries.forEachIndexed { idx, type ->
                        val cfg = state.preferences.alertConfigs[type] ?: PrayerAlertConfig(type)
                        SettingsNavRow(
                            iconRes = prayerIconRes(type),
                            title = type.turkishName,
                            trailingValue = cfg.summaryLabel(state.preferences.preReminderEnabled),
                            onClick = { onConfigurePrayer(type) },
                            testTag = "settings_prayer_rule_${type.key}"
                        )
                        if (idx < PrayerType.entries.lastIndex) {
                            SettingsDivider(insetToText = true)
                        }
                    }
                }
            }
        }

        item(key = "sound_footer") { SettingsFooterSpacer() }
    }
}
