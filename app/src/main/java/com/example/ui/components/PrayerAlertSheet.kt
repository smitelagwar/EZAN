package com.example.ui.components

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.model.SoundCategory
import com.example.model.UserPreferences
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.LocalIsDarkTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrayerAlertSheet(
    initialConfig: PrayerAlertConfig,
    prayerTimeDisplay: String,
    playingSoundId: String?,
    onToggleBuiltInPreview: (String) -> Unit,
    onSave: (PrayerAlertConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val green = vakitSuccessGreen()
    val isDark = LocalIsDarkTheme.current
    val animLevel = LocalAnimationLevel.current

    var onTimeEnabled by remember(initialConfig) {
        mutableStateOf(initialConfig.alertMode != AlertMode.SILENT)
    }
    var onTimeVibrateOnly by remember(initialConfig) {
        mutableStateOf(initialConfig.alertMode == AlertMode.VIBRATE)
    }
    var preReminderOn by remember(initialConfig) {
        mutableStateOf(initialConfig.preReminderMinutes > 0)
    }
    var reminderMinutes by remember(initialConfig) {
        mutableIntStateOf(
            if (initialConfig.preReminderMinutes > 0) initialConfig.preReminderMinutes else 15
        )
    }
    var selectedSoundId by remember(initialConfig) {
        mutableStateOf(BuiltInSounds.findById(initialConfig.soundId).id)
    }
    var soundTab by remember(initialConfig) {
        mutableStateOf(BuiltInSounds.findById(initialConfig.soundId).category)
    }

    val anyOn = onTimeEnabled || preReminderOn
    val needsSoundPicker = (onTimeEnabled && !onTimeVibrateOnly) || preReminderOn

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Minimal Header + 1-Tap Both ON/OFF Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    VakitIconBadge(
                        iconRes = prayerIconRes(initialConfig.prayerType),
                        active = anyOn
                    )
                    Spacer(modifier = Modifier.width(11.dp))
                    Text(
                        text = "${initialConfig.prayerType.turkishName} · $prayerTimeDisplay",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                VakitTactilePill(
                    onClick = {
                        if (anyOn) {
                            onTimeEnabled = false
                            preReminderOn = false
                        } else {
                            onTimeEnabled = true
                            onTimeVibrateOnly = false
                            preReminderOn = true
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    testTag = "toggle_both_alerts_btn"
                ) {
                    Text(
                        text = if (anyOn) "İkisini de Kapat" else "İkisini de Aç",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Grouped iOS Card: On-Time & Pre-Reminder
            VakitGroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VakitIconBadge(
                            iconRes = R.drawable.ic_vakit_bell,
                            active = onTimeEnabled
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Vakit Geldiğinde Uyarı",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        VakitSwitch(
                            checked = onTimeEnabled,
                            onCheckedChange = { onTimeEnabled = it },
                            modifier = Modifier.testTag("sheet_on_time_switch")
                        )
                    }

                    AnimatedVisibility(
                        visible = onTimeEnabled,
                        enter = if (animLevel.allowsMotion) {
                            expandVertically(tween(animLevel.duration(220, 120))) + fadeIn(tween(animLevel.duration(180, 100)))
                        } else EnterTransition.None,
                        exit = if (animLevel.allowsMotion) {
                            shrinkVertically(tween(animLevel.duration(180, 100))) + fadeOut(tween(animLevel.duration(140, 80)))
                        } else ExitTransition.None
                    ) {
                        VakitOptionChipRow(
                            labels = listOf("Sesli", "Titreşim"),
                            selectedIndex = if (onTimeVibrateOnly) 1 else 0,
                            onSelect = { onTimeVibrateOnly = it == 1 },
                            testTags = listOf("alert_mode_sound", "alert_mode_vibrate"),
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                }

                VakitInsetDivider(startPadding = 16.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VakitIconBadge(
                            iconRes = R.drawable.ic_vakit_clock,
                            active = preReminderOn
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Vakit Öncesinde Uyarı",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        VakitSwitch(
                            checked = preReminderOn,
                            onCheckedChange = { preReminderOn = it },
                            modifier = Modifier.testTag("sheet_pre_reminder_switch")
                        )
                    }

                    AnimatedVisibility(
                        visible = preReminderOn,
                        enter = if (animLevel.allowsMotion) {
                            expandVertically(tween(animLevel.duration(220, 120))) + fadeIn(tween(animLevel.duration(180, 100)))
                        } else EnterTransition.None,
                        exit = if (animLevel.allowsMotion) {
                            shrinkVertically(tween(animLevel.duration(180, 100))) + fadeOut(tween(animLevel.duration(140, 80)))
                        } else ExitTransition.None
                    ) {
                        val options = UserPreferences.PRE_REMINDER_OPTIONS.reversed() // 3, 5, 10, 15, 20, 30
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            options.chunked(3).forEach { rowOpts ->
                                VakitOptionChipRow(
                                    labels = rowOpts.map { "$it dk" },
                                    selectedIndex = rowOpts.indexOf(reminderMinutes),
                                    onSelect = { idx -> reminderMinutes = rowOpts[idx] },
                                    testTags = rowOpts.map { "reminder_chip_$it" }
                                )
                            }
                        }
                    }
                }
            }

            // Categorized Sound Picker
            AnimatedVisibility(
                visible = needsSoundPicker,
                enter = if (animLevel.allowsMotion) {
                    expandVertically(tween(animLevel.duration(240, 120))) + fadeIn(tween(animLevel.duration(200, 100)))
                } else EnterTransition.None,
                exit = if (animLevel.allowsMotion) {
                    shrinkVertically(tween(animLevel.duration(180, 100))) + fadeOut(tween(animLevel.duration(140, 80)))
                } else ExitTransition.None
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    VakitSegmentedBar(
                        labels = listOf("Bildirim Zili", "Gerçek Ezan"),
                        selectedIndex = if (soundTab == SoundCategory.CHIME) 0 else 1,
                        onSelect = { idx ->
                            soundTab = if (idx == 0) SoundCategory.CHIME else SoundCategory.EZAN
                        },
                        testTags = listOf("sheet_sound_tab_chime", "sheet_sound_tab_ezan")
                    )

                    VakitGroupedCard {
                        AnimatedContent(
                            targetState = soundTab,
                            transitionSpec = {
                                if (!animLevel.allowsMotion) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    fadeIn(tween(animLevel.duration(180, 100), easing = FastOutSlowInEasing)) togetherWith
                                        fadeOut(tween(animLevel.duration(140, 80)))
                                }
                            },
                            label = "sheet_sound_list"
                        ) { cat ->
                            val sounds = BuiltInSounds.all.filter { it.category == cat }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                sounds.forEachIndexed { idx, sound ->
                                    val isSelected = selectedSoundId == sound.id
                                    val isPlaying = playingSoundId == sound.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 54.dp)
                                            .clickable { selectedSoundId = sound.id }
                                            .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                                            .testTag("sheet_sound_${sound.id}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier.size(24.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color.Transparent,
                                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                                                modifier = Modifier.size(20.dp)
                                            ) {}
                                            VakitGreenCheckCircle(visible = isSelected, size = 22.dp)
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = sound.title,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontSize = 15.sp,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { onToggleBuiltInPreview(sound.id) },
                                            modifier = Modifier.testTag("sheet_preview_${sound.id}")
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
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (idx < sounds.lastIndex) {
                                        VakitInsetDivider(startPadding = 52.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = {
                    val resolvedMode = when {
                        !onTimeEnabled -> AlertMode.SILENT
                        onTimeVibrateOnly -> AlertMode.VIBRATE
                        else -> AlertMode.SOUND
                    }
                    onSave(
                        initialConfig.copy(
                            alertMode = resolvedMode,
                            soundId = selectedSoundId,
                            customRingtoneUri = null,
                            customRingtoneName = null,
                            preReminderMinutes = if (preReminderOn) reminderMinutes else 0
                        )
                    )
                    onDismiss()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDark) VakitBrandColors.GunPaper else MaterialTheme.colorScheme.onSurface,
                    contentColor = if (isDark) VakitBrandColors.GunInk else MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_prayer_alert_button")
            ) {
                Text(
                    text = stringResource(R.string.save_button),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}
