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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.example.model.AlertMode
import com.example.model.BuiltInSounds
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.SoundCategory
import com.example.model.SoundOption
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.components.VakitGreenCheckCircle
import com.example.ui.components.VakitIconBadge
import com.example.ui.components.VakitIosMinuteSlider
import com.example.ui.components.VakitMotionEase
import com.example.ui.components.VakitSwitch
import com.example.ui.components.prayerIconRes
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel

@Composable
internal fun OnTimePrayerRulesCard(
    state: VakitUiState,
    onTogglePrayerOnTime: (PrayerType, AlertMode) -> Unit,
    onConfigurePrayerOnTime: (PrayerType) -> Unit
) {
    val green = vakitSuccessGreen()
    val prefs = state.preferences
    val activeOnTimeCount = PrayerType.entries.count { type ->
        (prefs.alertConfigs[type]?.alertMode ?: type.defaultAlertMode) != AlertMode.SILENT
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionHeader(
            title = "Vakit Geldiğinde",
            trailing = {
                Text(
                    text = if (activeOnTimeCount == 0) "Kapalı" else "$activeOnTimeCount/6 açık",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (activeOnTimeCount > 0) green else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
        SettingsGroupCard {
            PrayerType.entries.forEachIndexed { idx, type ->
                val cfg = prefs.alertConfigs[type] ?: PrayerAlertConfig(type)
                val isOn = cfg.alertMode != AlertMode.SILENT
                val fridayNote = type == PrayerType.OGLE && prefs.shouldSuppressFridayOgleAlert

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clickable { onConfigurePrayerOnTime(type) }
                        .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 10.dp)
                        .testTag("settings_prayer_rule_${type.key}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VakitIconBadge(
                        iconRes = prayerIconRes(type),
                        active = isOn
                    )
                    Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = type.turkishName,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = state.todayTimes.timeFor(type),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = cfg.onTimeSummaryLabel,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = if (isOn) FontWeight.Medium else FontWeight.Normal
                            ),
                            color = if (isOn) green else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (fridayNote) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Cuma günleri Cami Modu ile susturulur",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                color = MaterialTheme.colorScheme.tertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    VakitSwitch(
                        checked = isOn,
                        onCheckedChange = { checked ->
                            val targetMode = if (checked) {
                                if (type == PrayerType.GUNES) AlertMode.VIBRATE else AlertMode.SOUND
                            } else {
                                AlertMode.SILENT
                            }
                            onTogglePrayerOnTime(type, targetMode)
                        },
                        modifier = Modifier.testTag("on_time_switch_${type.key}")
                    )
                }
                if (idx < PrayerType.entries.lastIndex) {
                    SettingsDivider(insetToText = true)
                }
            }
        }
    }
}

@Composable
internal fun OnTimeQuickSoundPickerCard(
    state: VakitUiState,
    onToggleBuiltInPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit
) {
    val animLevel = LocalAnimationLevel.current
    val prefs = state.preferences

    val activeSoundIds = PrayerType.entries
        .mapNotNull { type ->
            val cfg = prefs.alertConfigs[type] ?: PrayerAlertConfig(type)
            if (cfg.alertMode == AlertMode.SOUND) BuiltInSounds.findById(cfg.soundId).id else null
        }
        .toSet()
    val unifiedActiveId = activeSoundIds.singleOrNull()
    val defaultSound = BuiltInSounds.findById(prefs.alertConfigs[PrayerType.OGLE]?.soundId)
    var selectedCategory by rememberSaveable { mutableStateOf(defaultSound.category) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingsSectionHeader(title = "Ezan & Bildirim Sesleri")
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
                        SoundPickerListRow(
                            sound = sound,
                            isSelected = unifiedActiveId == sound.id,
                            isPlaying = state.playingSoundId == sound.id,
                            onSelect = { onApplyBuiltInToAll(sound.id, sound.title) },
                            onTogglePreview = { onToggleBuiltInPreview(sound.id) },
                            rowTestTag = "apply_sound_all_${sound.id}",
                            previewTestTag = "preview_sound_${sound.id}"
                        )
                        if (idx < sounds.lastIndex) {
                            SettingsDivider(insetToText = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PreReminderMasterCard(
    state: VakitUiState,
    onTogglePreReminderMaster: (Boolean) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit,
    onSelectPreReminderModeAll: (AlertMode) -> Unit,
    onSelectPreReminderSoundAll: (String, String) -> Unit,
    onToggleBuiltInPreview: (String) -> Unit
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val prefs = state.preferences

    val activePreCount = PrayerType.entries.count { type ->
        prefs.alertConfigs[type]?.isPreReminderActive(prefs.preReminderEnabled) == true
    }
    val isMasterOn = prefs.preReminderEnabled && activePreCount > 0

    val activePreModes = PrayerType.entries
        .mapNotNull { type ->
            val cfg = prefs.alertConfigs[type] ?: return@mapNotNull null
            if (cfg.isPreReminderActive(prefs.preReminderEnabled)) cfg.preReminderMode else null
        }
        .toSet()
    val isAllVibrate = activePreModes.singleOrNull() == AlertMode.VIBRATE
    val activePreSounds = PrayerType.entries
        .mapNotNull { type ->
            val cfg = prefs.alertConfigs[type] ?: return@mapNotNull null
            if (cfg.isPreReminderActive(prefs.preReminderEnabled) && cfg.preReminderMode == AlertMode.SOUND) {
                BuiltInSounds.findById(cfg.preReminderSoundId).id
            } else null
        }
        .toSet()
    val unifiedPreSoundId = activePreSounds.singleOrNull()
    val currentSoundLabel = unifiedPreSoundId?.let { BuiltInSounds.findById(it).title } ?: "Özel"
    val chimeSounds = BuiltInSounds.all.filter { it.category == SoundCategory.CHIME }
    var soundListExpanded by rememberSaveable { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionHeader(
            title = "Vakit Öncesi Uyarılar",
            trailing = {
                Text(
                    text = if (activePreCount == 0) "Kapalı" else "$activePreCount/6 açık",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (activePreCount > 0) green else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
        SettingsGroupCard {
            SettingsSwitchRow(
                iconRes = R.drawable.ic_vakit_clock,
                title = "Vakit Öncesi Uyarılar",
                subtitle = null,
                checked = isMasterOn,
                onCheckedChange = onTogglePreReminderMaster,
                switchTag = "pre_reminder_switch"
            )

            AnimatedVisibility(
                visible = isMasterOn,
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

                    VakitIosMinuteSlider(
                        options = options,
                        selectedMinutes = prefs.defaultPreReminderMinutes,
                        onSelectMinutes = onSelectPreReminderMinutesAll,
                        title = "Süre",
                        valueFormatter = { "$it dk önce" },
                        trackTestTag = "pre_reminder_minute_slider",
                        optionTestTags = options.map { "pre_reminder_all_$it" },
                        modifier = Modifier.padding(
                            horizontal = SettingsGrid.CardHorizontal,
                            vertical = 12.dp
                        )
                    )

                    SettingsDivider(insetToText = false)

                    InlineModePickerRow(
                        label = "Uyarı",
                        isVibrate = isAllVibrate,
                        onSelect = { vibrate ->
                            onSelectPreReminderModeAll(if (vibrate) AlertMode.VIBRATE else AlertMode.SOUND)
                        },
                        soundTag = "pre_reminder_mode_sound",
                        vibrateTag = "pre_reminder_mode_vibrate"
                    )

                    if (!isAllVibrate) {
                        SettingsDivider(insetToText = false)
                        CollapsibleSoundRow(
                            label = "Zil Sesi",
                            selectedSoundLabel = currentSoundLabel,
                            expanded = soundListExpanded,
                            onToggleExpand = { soundListExpanded = !soundListExpanded },
                            rowTestTag = "pre_reminder_sound_toggle"
                        )
                        AnimatedVisibility(
                            visible = soundListExpanded,
                            enter = if (animLevel.allowsMotion) {
                                expandVertically(tween(animLevel.duration(200, 100))) + fadeIn(tween(animLevel.duration(150, 80)))
                            } else EnterTransition.None,
                            exit = if (animLevel.allowsMotion) {
                                shrinkVertically(tween(animLevel.duration(160, 80))) + fadeOut(tween(animLevel.duration(120, 60)))
                            } else ExitTransition.None
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SettingsDivider(insetToText = false)
                                chimeSounds.forEachIndexed { idx, sound ->
                                    SoundPickerListRow(
                                        sound = sound,
                                        isSelected = unifiedPreSoundId == sound.id,
                                        isPlaying = state.playingSoundId == sound.id,
                                        onSelect = { onSelectPreReminderSoundAll(sound.id, sound.title) },
                                        onTogglePreview = { onToggleBuiltInPreview(sound.id) },
                                        rowTestTag = "pre_reminder_sound_${sound.id}",
                                        previewTestTag = "pre_reminder_preview_${sound.id}"
                                    )
                                    if (idx < chimeSounds.lastIndex) {
                                        SettingsDivider(insetToText = true)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PreReminderPrayerRulesCard(
    state: VakitUiState,
    onToggleSinglePrayerPreReminder: (PrayerType, Boolean) -> Unit,
    onConfigurePrayerPreReminder: (PrayerType) -> Unit
) {
    val green = vakitSuccessGreen()
    val prefs = state.preferences

    SettingsGroupCard {
        PrayerType.entries.forEachIndexed { idx, type ->
            val cfg = prefs.alertConfigs[type] ?: PrayerAlertConfig(type)
            val preActive = cfg.isPreReminderActive(prefs.preReminderEnabled)
            val fridayPreNote = type == PrayerType.OGLE && prefs.fridayReminderEnabled

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable { onConfigurePrayerPreReminder(type) }
                    .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 10.dp)
                    .testTag("settings_pre_rule_${type.key}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VakitIconBadge(
                    iconRes = prayerIconRes(type),
                    active = preActive
                )
                Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = type.turkishName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = state.todayTimes.timeFor(type),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = cfg.preReminderSummaryLabel(prefs.preReminderEnabled),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            fontWeight = if (preActive) FontWeight.Medium else FontWeight.Normal
                        ),
                        color = if (preActive) green else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (fridayPreNote) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Cuma özel uyarısı geçerli",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                VakitSwitch(
                    checked = preActive,
                    onCheckedChange = { checked ->
                        onToggleSinglePrayerPreReminder(type, checked)
                    },
                    modifier = Modifier.testTag("pre_switch_${type.key}")
                )
            }
            if (idx < PrayerType.entries.lastIndex) {
                SettingsDivider(insetToText = true)
            }
        }
    }
}

@Composable
internal fun FridayMosqueStandaloneCard(
    state: VakitUiState,
    onToggleFridayReminder: (Boolean) -> Unit,
    onSelectFridayReminderMinutes: (Int) -> Unit,
    onToggleFridayMuteOgleOnTime: (Boolean) -> Unit,
    onSelectFridayReminderMode: (AlertMode) -> Unit,
    onSelectFridayReminderSoundId: (String, String) -> Unit,
    onToggleFridayAutoSilent: (Boolean) -> Unit,
    onSelectFridayAutoSilentDuration: (Int) -> Unit,
    onToggleBuiltInPreview: (String) -> Unit
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val prefs = state.preferences
    val chimeSounds = BuiltInSounds.all.filter { it.category == SoundCategory.CHIME }
    var fridaySoundExpanded by rememberSaveable { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionHeader(
            title = "Cuma Namazı",
            trailing = if (prefs.fridayReminderEnabled) {
                {
                    Text(
                        text = "${prefs.fridayReminderMinutes} dk önce",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = green
                    )
                }
            } else null
        )

        SettingsGroupCard {
            SettingsSwitchRow(
                iconRes = R.drawable.ic_vakit_moon,
                title = "Cuma Özel Modu",
                subtitle = null,
                checked = prefs.fridayReminderEnabled,
                onCheckedChange = onToggleFridayReminder,
                switchTag = "friday_reminder_switch"
            )

            AnimatedVisibility(
                visible = prefs.fridayReminderEnabled,
                enter = if (animLevel.allowsMotion) {
                    expandVertically(tween(animLevel.duration(220, 110))) + fadeIn(tween(animLevel.duration(180, 90)))
                } else EnterTransition.None,
                exit = if (animLevel.allowsMotion) {
                    shrinkVertically(tween(animLevel.duration(180, 90))) + fadeOut(tween(animLevel.duration(140, 80)))
                } else ExitTransition.None
            ) {
                val opts = UserPreferences.FRIDAY_REMINDER_OPTIONS.reversed() // 5, 10, 15, 20, 30, 45, 60
                val currentFridaySound = BuiltInSounds.findById(prefs.fridayReminderSoundId)
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsDivider(insetToText = false)

                    VakitIosMinuteSlider(
                        options = opts,
                        selectedMinutes = prefs.fridayReminderMinutes,
                        onSelectMinutes = onSelectFridayReminderMinutes,
                        title = "Süre",
                        valueFormatter = { "$it dk önce" },
                        trackTestTag = "friday_minute_slider",
                        optionTestTags = opts.map { "friday_reminder_$it" },
                        modifier = Modifier.padding(
                            horizontal = SettingsGrid.CardHorizontal,
                            vertical = 12.dp
                        )
                    )

                    SettingsDivider(insetToText = false)

                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_bell_off,
                        title = "Cuma vaktinde ezan çalmasın",
                        subtitle = null,
                        checked = prefs.fridayMuteOgleOnTime,
                        onCheckedChange = onToggleFridayMuteOgleOnTime,
                        switchTag = "friday_mute_ogle_switch"
                    )

                    SettingsDivider(insetToText = false)

                    InlineModePickerRow(
                        label = "Uyarı",
                        isVibrate = prefs.fridayReminderMode == AlertMode.VIBRATE,
                        onSelect = { vibrate ->
                            onSelectFridayReminderMode(if (vibrate) AlertMode.VIBRATE else AlertMode.SOUND)
                        },
                        soundTag = "friday_mode_sound",
                        vibrateTag = "friday_mode_vibrate"
                    )

                    if (prefs.fridayReminderMode == AlertMode.SOUND) {
                        SettingsDivider(insetToText = false)
                        CollapsibleSoundRow(
                            label = "Zil Sesi",
                            selectedSoundLabel = currentFridaySound.title,
                            expanded = fridaySoundExpanded,
                            onToggleExpand = { fridaySoundExpanded = !fridaySoundExpanded },
                            rowTestTag = "friday_sound_toggle"
                        )
                        AnimatedVisibility(
                            visible = fridaySoundExpanded,
                            enter = if (animLevel.allowsMotion) {
                                expandVertically(tween(animLevel.duration(200, 100))) + fadeIn(tween(animLevel.duration(150, 80)))
                            } else EnterTransition.None,
                            exit = if (animLevel.allowsMotion) {
                                shrinkVertically(tween(animLevel.duration(160, 80))) + fadeOut(tween(animLevel.duration(120, 60)))
                            } else ExitTransition.None
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SettingsDivider(insetToText = false)
                                chimeSounds.forEachIndexed { idx, sound ->
                                    SoundPickerListRow(
                                        sound = sound,
                                        isSelected = currentFridaySound.id == sound.id,
                                        isPlaying = state.playingSoundId == sound.id,
                                        onSelect = { onSelectFridayReminderSoundId(sound.id, sound.title) },
                                        onTogglePreview = { onToggleBuiltInPreview(sound.id) },
                                        rowTestTag = "friday_sound_${sound.id}",
                                        previewTestTag = "friday_preview_${sound.id}"
                                    )
                                    if (idx < chimeSounds.lastIndex) {
                                        SettingsDivider(insetToText = true)
                                    }
                                }
                            }
                        }
                    }

                    SettingsDivider(insetToText = false)

                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_silent,
                        title = "Namazda Telefonu Sessize Al",
                        subtitle = if (prefs.fridayAutoSilentEnabled) {
                            "${prefs.fridayAutoSilentDurationMinutes} dk sessiz"
                        } else null,
                        subtitleAccent = prefs.fridayAutoSilentEnabled,
                        checked = prefs.fridayAutoSilentEnabled,
                        onCheckedChange = onToggleFridayAutoSilent,
                        switchTag = "sound_friday_auto_silent_switch"
                    )

                    AnimatedVisibility(
                        visible = prefs.fridayAutoSilentEnabled,
                        enter = if (animLevel.allowsMotion) {
                            expandVertically(tween(animLevel.duration(210, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
                        } else EnterTransition.None,
                        exit = if (animLevel.allowsMotion) {
                            shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
                        } else ExitTransition.None
                    ) {
                        val durs = UserPreferences.FRIDAY_SILENT_DURATIONS
                        VakitIosMinuteSlider(
                            options = durs,
                            selectedMinutes = prefs.fridayAutoSilentDurationMinutes,
                            onSelectMinutes = onSelectFridayAutoSilentDuration,
                            title = null,
                            valueFormatter = { "$it dk" },
                            optionTestTags = durs.map { "sound_friday_silent_duration_$it" },
                            modifier = Modifier.padding(
                                start = SettingsGrid.CardHorizontal,
                                end = SettingsGrid.CardHorizontal,
                                bottom = 12.dp
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineModePickerRow(
    label: String,
    isVibrate: Boolean,
    onSelect: (Boolean) -> Unit,
    soundTag: String,
    vibrateTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        SettingsSegmentedControl(
            labels = listOf("Sesli", "Titreşim"),
            selectedIndex = if (isVibrate) 1 else 0,
            onSelect = { idx -> onSelect(idx == 1) },
            testTags = listOf(soundTag, vibrateTag),
            modifier = Modifier.width(178.dp)
        )
    }
}

@Composable
private fun CollapsibleSoundRow(
    label: String,
    selectedSoundLabel: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    rowTestTag: String
) {
    val animLevel = LocalAnimationLevel.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(animLevel.duration(180, 90)),
        label = "collapsible_sound_chevron"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onToggleExpand)
            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 10.dp)
            .testTag(rowTestTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = selectedSoundLabel,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            painter = painterResource(R.drawable.ic_vakit_chevron_down),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer { rotationZ = chevronRotation }
        )
    }
}

@Composable
internal fun SoundPickerListRow(
    sound: SoundOption,
    isSelected: Boolean,
    isPlaying: Boolean,
    onSelect: () -> Unit,
    onTogglePreview: () -> Unit,
    rowTestTag: String,
    previewTestTag: String,
    showSubtitle: Boolean = false
) {
    val green = vakitSuccessGreen()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onSelect)
            .padding(start = SettingsGrid.CardHorizontal, end = 6.dp, top = 2.dp, bottom = 2.dp)
            .testTag(rowTestTag),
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
            VakitGreenCheckCircle(visible = isSelected, size = 22.dp)
        }
        Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sound.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showSubtitle) {
                Text(
                    text = sound.subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(
            onClick = onTogglePreview,
            modifier = Modifier.testTag(previewTestTag)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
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
}
