package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.model.FastingViewMode
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.VakitPermissionStatusRow
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel

@Composable
internal fun SettingsSpecialDaysPage(
    state: VakitUiState,
    onSelectFastingViewMode: (FastingViewMode) -> Unit,
    onToggleSahurAlarm: (Boolean) -> Unit,
    onSelectSahurAlarmMinutes: (Int) -> Unit,
    onSelectSahurAlarmSoundId: (String) -> Unit,
    onToggleBuiltInPreview: (String) -> Unit,
    onToggleFridayReminder: (Boolean) -> Unit,
    onSelectFridayReminderMinutes: (Int) -> Unit,
    onToggleFridayMuteOgleOnTime: (Boolean) -> Unit = {},
    onToggleFridayAutoSilent: (Boolean) -> Unit,
    onSelectFridayAutoSilentDuration: (Int) -> Unit,
    onToggleAutoSilent: (Boolean) -> Unit,
    onSelectAutoSilentDuration: (Int) -> Unit,
    onRequestDndPolicyAccess: () -> Unit,
    onTestAutoSilentNow: () -> Unit,
    onRestoreRingerNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val prefs = state.preferences

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_special_days_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // 1. Ramadan & Sahur
        item(key = "special_ramadan") {
            val selectedModeIndex = when (prefs.fastingViewMode) {
                FastingViewMode.AUTO -> 0
                FastingViewMode.FORCE_FASTING -> 1
                FastingViewMode.FORCE_STANDARD -> 2
            }
            val sahurSounds = BuiltInSounds.all
            val currentSahurSound = BuiltInSounds.findById(prefs.sahurAlarmSoundId)
            val isPreviewingSahur = state.playingSoundId == currentSahurSound.id

            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader(
                    title = "Ramazan & Oruç",
                    trailing = if (state.isRamadanToday) {
                        {
                            Surface(
                                shape = CircleShape,
                                color = green.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "Ramazan",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = green,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    } else null
                )

                SettingsGroupCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 14.dp)
                    ) {
                        Text(
                            text = "Geri Sayım Görünümü",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        SettingsSegmentedControl(
                            labels = listOf("Otomatik", "İftar · Sahur", "Normal"),
                            selectedIndex = selectedModeIndex,
                            onSelect = { idx ->
                                val nextMode = when (idx) {
                                    1 -> FastingViewMode.FORCE_FASTING
                                    2 -> FastingViewMode.FORCE_STANDARD
                                    else -> FastingViewMode.AUTO
                                }
                                onSelectFastingViewMode(nextMode)
                            },
                            testTags = listOf("fasting_mode_auto", "fasting_mode_fasting", "fasting_mode_standard")
                        )
                    }

                    SettingsDivider(insetToText = false)

                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_alarm,
                        title = "Sahur Uyandırma Zili",
                        subtitle = if (prefs.sahurAlarmEnabled) {
                            "İmsak'tan ${prefs.sahurAlarmMinutesBeforeImsak} dk önce"
                        } else null,
                        subtitleAccent = true,
                        checked = prefs.sahurAlarmEnabled,
                        onCheckedChange = onToggleSahurAlarm,
                        switchTag = "sahur_alarm_switch"
                    )

                    AnimatedVisibility(
                        visible = prefs.sahurAlarmEnabled,
                        enter = if (animLevel.allowsMotion) {
                            expandVertically(tween(animLevel.duration(210, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
                        } else EnterTransition.None,
                        exit = if (animLevel.allowsMotion) {
                            shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
                        } else ExitTransition.None
                    ) {
                        val opts = UserPreferences.SAHUR_ALARM_OPTIONS
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsDivider(insetToText = false)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SettingsChipRow(
                                    labels = opts.map { "$it dk" },
                                    selectedIndex = opts.indexOf(prefs.sahurAlarmMinutesBeforeImsak),
                                    onSelect = { idx -> onSelectSahurAlarmMinutes(opts[idx]) },
                                    testTags = opts.map { "sahur_alarm_min_$it" }
                                )

                                // Clean tonal Sahur Sound cycler + play preview
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            val curIdx = sahurSounds.indexOfFirst { it.id == currentSahurSound.id }.coerceAtLeast(0)
                                            val nextSound = sahurSounds[(curIdx + 1) % sahurSounds.size]
                                            onSelectSahurAlarmSoundId(nextSound.id)
                                        }
                                        .testTag("sahur_sound_cycle_btn")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 50.dp)
                                            .padding(start = 12.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_vakit_volume),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Sahur Sesi · ${currentSahurSound.title}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { onToggleBuiltInPreview(currentSahurSound.id) },
                                            modifier = Modifier.testTag("sahur_sound_preview_btn")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .background(
                                                        if (isPreviewingSahur) green.copy(alpha = 0.16f)
                                                        else MaterialTheme.colorScheme.surfaceContainer,
                                                        CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    painter = painterResource(
                                                        if (isPreviewingSahur) R.drawable.ic_vakit_stop else R.drawable.ic_vakit_play
                                                    ),
                                                    contentDescription = stringResource(
                                                        if (isPreviewingSahur) R.string.preview_stop_cd else R.string.preview_play_cd
                                                    ),
                                                    tint = if (isPreviewingSahur) green else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(15.dp)
                                                )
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

        // 2. Friday Special Alerts & Silent Mode
        item(key = "special_friday") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Cuma")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_bell,
                        title = "Cuma Öncesi Uyarı",
                        subtitle = if (prefs.fridayReminderEnabled) {
                            if (prefs.fridayMuteOgleOnTime) {
                                "${prefs.fridayReminderMinutes} dk önce uyarır · Cuma ezanı susturulur"
                            } else {
                                "Cuma'dan ${prefs.fridayReminderMinutes} dk önce uyarır"
                            }
                        } else null,
                        subtitleAccent = prefs.fridayReminderEnabled,
                        checked = prefs.fridayReminderEnabled,
                        onCheckedChange = onToggleFridayReminder,
                        switchTag = "friday_reminder_switch"
                    )
                    AnimatedVisibility(
                        visible = prefs.fridayReminderEnabled,
                        enter = if (animLevel.allowsMotion) {
                            expandVertically(tween(animLevel.duration(210, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
                        } else EnterTransition.None,
                        exit = if (animLevel.allowsMotion) {
                            shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
                        } else ExitTransition.None
                    ) {
                        val opts = UserPreferences.FRIDAY_REMINDER_OPTIONS.reversed()
                        val firstRow = opts.take(4)
                        val secondRow = opts.drop(4)
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = SettingsGrid.CardHorizontal,
                                        end = SettingsGrid.CardHorizontal,
                                        bottom = 12.dp
                                    ),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SettingsChipRow(
                                    labels = firstRow.map { "$it dk" },
                                    selectedIndex = firstRow.indexOf(prefs.fridayReminderMinutes),
                                    onSelect = { idx -> onSelectFridayReminderMinutes(firstRow[idx]) },
                                    testTags = firstRow.map { "friday_reminder_$it" }
                                )
                                if (secondRow.isNotEmpty()) {
                                    SettingsChipRow(
                                        labels = secondRow.map { "$it dk" },
                                        selectedIndex = secondRow.indexOf(prefs.fridayReminderMinutes),
                                        onSelect = { idx -> onSelectFridayReminderMinutes(secondRow[idx]) },
                                        testTags = secondRow.map { "friday_reminder_$it" }
                                    )
                                }
                            }
                            SettingsDivider(insetToText = true)
                            SettingsSwitchRow(
                                iconRes = R.drawable.ic_vakit_bell_off,
                                title = "Cuma vaktinde ezan çalmasın",
                                subtitle = if (prefs.fridayMuteOgleOnTime) {
                                    "Cuma Öğle ezanı ve bildirimi susturulur"
                                } else {
                                    "Cuma günü normal Öğle ezanı da çalar"
                                },
                                subtitleAccent = prefs.fridayMuteOgleOnTime,
                                checked = prefs.fridayMuteOgleOnTime,
                                onCheckedChange = onToggleFridayMuteOgleOnTime,
                                switchTag = "special_friday_mute_ogle_switch"
                            )
                        }
                    }

                    SettingsDivider(insetToText = true)

                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_silent,
                        title = "Cuma Sessiz Mod",
                        checked = prefs.fridayAutoSilentEnabled,
                        onCheckedChange = onToggleFridayAutoSilent,
                        switchTag = "friday_auto_silent_switch"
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
                        SettingsChipRow(
                            labels = durs.map { "$it dk" },
                            selectedIndex = durs.indexOf(prefs.fridayAutoSilentDurationMinutes),
                            onSelect = { idx -> onSelectFridayAutoSilentDuration(durs[idx]) },
                            testTags = durs.map { "friday_silent_duration_$it" },
                            modifier = Modifier.padding(
                                start = SettingsGrid.CardHorizontal,
                                end = SettingsGrid.CardHorizontal,
                                bottom = 12.dp
                            )
                        )
                    }

                    if (prefs.fridayAutoSilentEnabled && !state.hasDndPolicyAccess) {
                        SettingsDivider(insetToText = true)
                        VakitPermissionStatusRow(
                            iconRes = R.drawable.ic_vakit_silent,
                            title = "Sessiz Mod İzni",
                            isReady = false,
                            actionLabel = "Aç",
                            onAction = onRequestDndPolicyAccess,
                            testTag = "friday_dnd_policy_btn"
                        )
                    }
                }
            }
        }

        // 3. Automatic Prayer Auto-Silent
        item(key = "special_auto_silent") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Namazda Sessiz")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_moon,
                        title = "Ezan Vaktinde Sessiz",
                        checked = prefs.autoSilentEnabled,
                        onCheckedChange = onToggleAutoSilent,
                        switchTag = "auto_silent_switch"
                    )
                    AnimatedVisibility(
                        visible = prefs.autoSilentEnabled,
                        enter = if (animLevel.allowsMotion) {
                            expandVertically(tween(animLevel.duration(210, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
                        } else EnterTransition.None,
                        exit = if (animLevel.allowsMotion) {
                            shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
                        } else ExitTransition.None
                    ) {
                        val durs = UserPreferences.AUTO_SILENT_DURATIONS
                        SettingsChipRow(
                            labels = durs.map { "$it dk" },
                            selectedIndex = durs.indexOf(prefs.autoSilentDurationMinutes),
                            onSelect = { idx -> onSelectAutoSilentDuration(durs[idx]) },
                            testTags = durs.map { "auto_silent_duration_$it" },
                            modifier = Modifier.padding(
                                start = SettingsGrid.CardHorizontal,
                                end = SettingsGrid.CardHorizontal,
                                bottom = 12.dp
                            )
                        )
                    }

                    SettingsDivider(insetToText = true)

                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_silent,
                        title = "Rahatsız Etme İzni",
                        isReady = state.hasDndPolicyAccess,
                        readyLabel = "Hazır",
                        actionLabel = "Aç",
                        onAction = onRequestDndPolicyAccess,
                        testTag = "compat_dnd_policy_btn"
                    )

                    SettingsDivider(insetToText = false)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp)
                    ) {
                        if (state.autoSilentRuntime.isActive) {
                            val remainingMinutes = ((state.autoSilentRuntime.restoreAtMillis - System.currentTimeMillis())
                                .coerceAtLeast(0L) / 60_000L) + 1L
                            Button(
                                onClick = onRestoreRingerNow,
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = green,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("auto_silent_restore_now_btn")
                            ) {
                                Text(
                                    text = "Sesi Aç (~$remainingMinutes dk kaldı)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(13.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .clickable {
                                        if (!state.hasDndPolicyAccess) onRequestDndPolicyAccess()
                                        else onTestAutoSilentNow()
                                    }
                                    .testTag("auto_silent_test_btn")
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (state.hasDndPolicyAccess) {
                                            "Şimdi ${prefs.autoSilentDurationMinutes} dk Sessize Al"
                                        } else {
                                            "Sessiz Mod İznini Aç"
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "special_footer") { SettingsFooterSpacer() }
    }
}
