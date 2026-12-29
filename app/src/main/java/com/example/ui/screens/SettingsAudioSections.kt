package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlertMode
import com.example.model.BuiltInSounds
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.SoundCategory
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import kotlin.math.roundToInt

@Composable
internal fun EzanVolumeControlCard(
    volumePercent: Int,
    isPlayingAny: Boolean,
    onChangeVolume: (Int) -> Unit,
    onPreviewVolume: () -> Unit
) {
    SettingsSectionTitle(stringResource(R.string.ezan_volume_title))
    Spacer(modifier = Modifier.height(8.dp))
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ezan_volume_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.ezan_volume_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "%$volumePercent",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Slider(
                value = volumePercent.toFloat(),
                onValueChange = { raw ->
                    val stepped = ((raw / 5f).roundToInt() * 5).coerceIn(
                        UserPreferences.EZAN_VOLUME_MIN,
                        UserPreferences.EZAN_VOLUME_MAX
                    )
                    onChangeVolume(stepped)
                },
                valueRange = UserPreferences.EZAN_VOLUME_MIN.toFloat()..UserPreferences.EZAN_VOLUME_MAX.toFloat(),
                steps = 16,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ezan_volume_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(50, 75, 100).forEach { preset ->
                    FilterChip(
                        selected = volumePercent == preset,
                        onClick = { onChangeVolume(preset) },
                        label = { Text("%$preset") },
                        modifier = Modifier.testTag("ezan_volume_preset_$preset")
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                FilledTonalButton(
                    onClick = onPreviewVolume,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("ezan_volume_test_btn")
                ) {
                    Icon(
                        imageVector = if (isPlayingAny) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isPlayingAny) "Durdur" else "Dene", maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun CustomAudioSourceCard(
    state: VakitUiState,
    onPickAudioFileForAll: () -> Unit,
    onPickSystemRingtoneForAll: () -> Unit,
    onToggleCustomPreview: (String) -> Unit,
    onResetToDefaultMakam: () -> Unit
) {
    val activeCustomConfig = state.preferences.alertConfigs.values.firstOrNull {
        !it.customRingtoneUri.isNullOrBlank()
    }

    SettingsSectionTitle("Gerçek Ezan Kaydı ve MP3 Seçimi")
    Spacer(modifier = Modifier.height(8.dp))
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Telefonunuzda kayıtlı bir ezan MP3 dosyasını (Mekke, Medine, İstanbul makamı vb.) veya sistem zil sesini tek dokunuşla tüm vakitlere atayabilirsiniz.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onPickAudioFileForAll,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("pick_audio_file_all_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AudioFile,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.pick_audio_file_button))
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = onPickSystemRingtoneForAll,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pick_system_ringtone_all_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.LibraryMusic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.pick_system_ringtone))
            }

            if (activeCustomConfig != null && !activeCustomConfig.customRingtoneUri.isNullOrBlank()) {
                val uri = activeCustomConfig.customRingtoneUri
                val isPlaying = state.playingSoundId == uri
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.custom_audio_active_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = activeCustomConfig.customRingtoneName ?: "Özel Ezan Kaydı",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onToggleCustomPreview(uri) },
                                modifier = Modifier.testTag("preview_active_custom_audio")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(
                                        if (isPlaying) R.string.preview_stop_cd else R.string.preview_play_cd
                                    ),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = onResetToDefaultMakam,
                            modifier = Modifier.testTag("reset_default_makam_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Restore,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.reset_to_default_makam))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SoundGalleryCard(
    state: VakitUiState,
    onToggleBuiltInPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit
) {
    SettingsSectionTitle("Dahili Ezan Makamları ve Zil Sesleri")
    Spacer(modifier = Modifier.height(8.dp))
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Makam önizlemeleri seçtiğiniz %${state.preferences.ezanVolumePercent} ezan ses seviyesinde daha uzun ve belirgin çalar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))

            SoundCategory.entries.forEachIndexed { catIdx, category ->
                if (catIdx > 0) Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                val sounds = BuiltInSounds.all.filter { it.category == category }
                sounds.forEachIndexed { idx, sound ->
                    val isPlaying = state.playingSoundId == sound.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onToggleBuiltInPreview(sound.id) },
                            modifier = Modifier.testTag("preview_sound_${sound.id}")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (isPlaying) R.string.preview_stop_cd else R.string.preview_play_cd
                                ),
                                tint = if (isPlaying) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sound.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isPlaying) "Önizleme çalıyor · %${state.preferences.ezanVolumePercent}" else sound.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isPlaying) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        TextButton(
                            onClick = { onApplyBuiltInToAll(sound.id, sound.title) },
                            modifier = Modifier.testTag("apply_sound_all_${sound.id}")
                        ) {
                            Text("Uygula")
                        }
                    }
                    if (idx < sounds.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PreReminderCard(
    state: VakitUiState,
    onTogglePreReminder: (Boolean) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit
) {
    SettingsSectionTitle(stringResource(R.string.section_pre_reminder))
    Spacer(modifier = Modifier.height(8.dp))
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vakit Öncesi Uyarılar",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Ezan okunmadan önce hazırlık bildirimi alın",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.preferences.preReminderEnabled,
                    onCheckedChange = onTogglePreReminder,
                    modifier = Modifier.testTag("pre_reminder_switch")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Tüm vakitler için hızlı süre seçimi",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                UserPreferences.PRE_REMINDER_OPTIONS.forEach { minutes ->
                    val selected = state.preferences.preReminderEnabled &&
                        state.preferences.defaultPreReminderMinutes == minutes
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPreReminderMinutesAll(minutes) },
                        label = { Text("$minutes dk önce") },
                        modifier = Modifier.testTag("pre_reminder_all_$minutes")
                    )
                }
            }
        }
    }
}

@Composable
internal fun PrayerRulesCard(
    state: VakitUiState,
    onConfigurePrayer: (PrayerType) -> Unit
) {
    SettingsSectionTitle(stringResource(R.string.section_prayer_rules))
    Spacer(modifier = Modifier.height(8.dp))
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            PrayerType.entries.forEachIndexed { idx, type ->
                val cfg = state.preferences.alertConfigs[type] ?: PrayerAlertConfig(type)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onConfigurePrayer(type) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_prayer_rule_${type.key}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = iconForPrayer(type),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = type.turkishName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val reminderText = if (state.preferences.preReminderEnabled &&
                            cfg.preReminderMinutes > 0 &&
                            cfg.alertMode != AlertMode.SILENT
                        ) {
                            " · ${cfg.preReminderMinutes} dk önce"
                        } else {
                            ""
                        }
                        Text(
                            text = "${cfg.alertMode.label} · ${cfg.effectiveSoundLabel}$reminderText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = stringResource(R.string.configure_prayer_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (idx < PrayerType.entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FridaySpecialCard(
    state: VakitUiState,
    onToggleFridayReminder: (Boolean) -> Unit,
    onSelectFridayReminderMinutes: (Int) -> Unit,
    onToggleFridayAutoSilent: (Boolean) -> Unit,
    onSelectFridayAutoSilentDuration: (Int) -> Unit,
    onRequestDndPolicyAccess: () -> Unit
) {
    SettingsSectionTitle(stringResource(R.string.section_friday_special))
    Spacer(modifier = Modifier.height(8.dp))
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (state.preferences.fridayReminderEnabled || state.preferences.fridayAutoSilentEnabled) 1.5.dp else 1.dp,
            color = if (state.preferences.fridayReminderEnabled || state.preferences.fridayAutoSilentEnabled) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            MaterialTheme.colorScheme.secondaryContainer,
                            RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mosque,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cuma Öncesi Özel Hatırlatma",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Her Cuma günü Öğle ezanından önce hazırlık uyarısı verir",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.preferences.fridayReminderEnabled,
                    onCheckedChange = onToggleFridayReminder,
                    modifier = Modifier.testTag("friday_reminder_switch")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                UserPreferences.FRIDAY_REMINDER_OPTIONS.forEach { minutes ->
                    val selected = state.preferences.fridayReminderEnabled &&
                        state.preferences.fridayReminderMinutes == minutes
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFridayReminderMinutes(minutes) },
                        label = { Text("$minutes dk önce") },
                        modifier = Modifier.testTag("friday_reminder_$minutes")
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cuma Ezanında Telefonu Sessize Al",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Hutbe ve Cuma namazı boyunca telefonu sessize alır, sonra eski ses/titreşim haline döndürür.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = state.preferences.fridayAutoSilentEnabled,
                    onCheckedChange = onToggleFridayAutoSilent,
                    modifier = Modifier.testTag("friday_auto_silent_switch")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                UserPreferences.FRIDAY_SILENT_DURATIONS.forEachIndexed { idx, minutes ->
                    SegmentedButton(
                        selected = state.preferences.fridayAutoSilentDurationMinutes == minutes,
                        onClick = { onSelectFridayAutoSilentDuration(minutes) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = UserPreferences.FRIDAY_SILENT_DURATIONS.size
                        ),
                        modifier = Modifier.testTag("friday_silent_duration_$minutes")
                    ) {
                        Text("$minutes dk")
                    }
                }
            }

            if (state.preferences.fridayAutoSilentEnabled && !state.hasDndPolicyAccess) {
                Spacer(modifier = Modifier.height(10.dp))
                CompatStatusRow(
                    icon = Icons.Rounded.DoNotDisturbOn,
                    title = "Cuma Sessiz Modu İçin Rahatsız Etme İzni",
                    isReady = false,
                    readyText = stringResource(R.string.compat_status_ok),
                    actionText = stringResource(R.string.compat_status_action),
                    onAction = onRequestDndPolicyAccess,
                    actionTag = "friday_dnd_policy_btn"
                )
            }
        }
    }
}

@Composable
internal fun AutoSilentCard(
    state: VakitUiState,
    onToggleAutoSilent: (Boolean) -> Unit,
    onSelectAutoSilentDuration: (Int) -> Unit,
    onRequestDndPolicyAccess: () -> Unit,
    onTestAutoSilentNow: () -> Unit,
    onRestoreRingerNow: () -> Unit
) {
    SettingsSectionTitle("Namazda Otomatik Sessiz Mod")
    Spacer(modifier = Modifier.height(8.dp))
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (state.autoSilentRuntime.isActive || state.preferences.autoSilentEnabled) 1.5.dp else 1.dp,
            color = if (state.autoSilentRuntime.isActive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            color = if (state.preferences.autoSilentEnabled) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DoNotDisturbOn,
                        contentDescription = null,
                        tint = if (state.preferences.autoSilentEnabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ezan Vaktinde Sessize Al",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Seçilen süre sonunda telefon eski haline (sesli / titreşim) otomatik döner.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.preferences.autoSilentEnabled,
                    onCheckedChange = onToggleAutoSilent,
                    modifier = Modifier.testTag("auto_silent_switch")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Sessiz Kalma Süresi",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                UserPreferences.AUTO_SILENT_DURATIONS.forEachIndexed { idx, minutes ->
                    SegmentedButton(
                        selected = state.preferences.autoSilentDurationMinutes == minutes,
                        onClick = { onSelectAutoSilentDuration(minutes) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = UserPreferences.AUTO_SILENT_DURATIONS.size
                        ),
                        modifier = Modifier.testTag("auto_silent_duration_$minutes")
                    ) {
                        Text("$minutes dk")
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            CompatStatusRow(
                icon = Icons.Rounded.DoNotDisturbOn,
                title = "Rahatsız Etme (Sessiz Mod) İzni",
                isReady = state.hasDndPolicyAccess,
                readyText = stringResource(R.string.compat_status_ok),
                actionText = stringResource(R.string.compat_status_action),
                onAction = onRequestDndPolicyAccess,
                actionTag = "compat_dnd_policy_btn"
            )

            if (state.autoSilentRuntime.isActive) {
                Spacer(modifier = Modifier.height(12.dp))
                val remainingMinutes = ((state.autoSilentRuntime.restoreAtMillis - System.currentTimeMillis())
                    .coerceAtLeast(0L) / 60_000L) + 1L
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Sessiz Mod Aktif · ~$remainingMinutes dk kaldı",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Süre bitince otomatik olarak \"${state.autoSilentRuntime.previousModeTurkishLabel}\" moduna dönülecek.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onRestoreRingerNow,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("auto_silent_restore_now_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Şimdi Eski Haline Döndür (${state.autoSilentRuntime.previousModeTurkishLabel})")
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        if (!state.hasDndPolicyAccess) {
                            onRequestDndPolicyAccess()
                        } else {
                            onTestAutoSilentNow()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("auto_silent_test_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DoNotDisturbOn,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (state.hasDndPolicyAccess) {
                            "Şimdi ${state.preferences.autoSilentDurationMinutes} dk Sessize Al (Dene)"
                        } else {
                            "Sessiz Mod İznini Aç"
                        }
                    )
                }
            }
        }
    }
}
