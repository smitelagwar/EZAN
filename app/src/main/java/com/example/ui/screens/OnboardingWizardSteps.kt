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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material.icons.rounded.Tonality
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BuiltInSounds
import com.example.model.PrayerType
import com.example.model.SoundCategory
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.VakitAnimatedEmblem
import com.example.ui.components.VakitBrandColors
import com.example.ui.theme.TabularTimeStyle
import kotlin.math.roundToInt

/**
 * Step 3: Ezan Sound, Independent Volume, Pre-Prayer Reminders & Optional Auto-Silent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioStepContent(
    state: VakitUiState,
    onToggleBuiltInPreview: (String) -> Unit,
    onToggleCustomPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit,
    onPickAudioFileForAll: () -> Unit,
    onChangeEzanVolumePercent: (Int) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit,
    onTogglePreReminder: (Boolean) -> Unit,
    onToggleAutoSilent: (Boolean) -> Unit,
    onContinue: () -> Unit
) {
    val makamSounds = BuiltInSounds.all.filter { it.category == SoundCategory.MAKAM }
    val activeSampleConfig = state.preferences.alertConfigs[PrayerType.OGLE]
    val activeCustomUri = activeSampleConfig?.customRingtoneUri?.takeIf { it.isNotBlank() }
    val activeSoundId = activeSampleConfig?.soundId

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Ezan Sesi ve Uyarılar",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = VakitBrandColors.TextPrimary
            )
            Text(
                text = "Beğendiğiniz makamı dinleyip seçin veya cihazınızdan kendi MP3 ezanınızı ekleyin.",
                style = MaterialTheme.typography.bodySmall,
                color = VakitBrandColors.TextSecondary
            )

            // 1. Makam Selector Cards
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                makamSounds.forEach { sound ->
                    val isSelected = activeCustomUri == null && activeSoundId == sound.id
                    val isPlaying = state.playingSoundId == sound.id
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) {
                            VakitBrandColors.GoldStart.copy(alpha = 0.14f)
                        } else {
                            VakitBrandColors.ObsidianCard
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) VakitBrandColors.GoldStart else VakitBrandColors.ObsidianBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onApplyBuiltInToAll(sound.id, sound.title) }
                            .testTag("oobe_sound_${sound.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sound.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = VakitBrandColors.TextPrimary
                                )
                                Text(
                                    text = if (isPlaying) "Önizleme çalıyor..." else sound.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isPlaying) VakitBrandColors.GoldEnd else VakitBrandColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onToggleBuiltInPreview(sound.id) },
                                modifier = Modifier.testTag("oobe_preview_${sound.id}")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(
                                        if (isPlaying) R.string.preview_stop_cd else R.string.preview_play_cd
                                    ),
                                    tint = VakitBrandColors.GoldStart
                                )
                            }
                        }
                    }
                }
            }

            // Custom MP3 picker
            OutlinedButton(
                onClick = onPickAudioFileForAll,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, VakitBrandColors.GoldStart.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("oobe_pick_mp3_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AudioFile,
                    contentDescription = null,
                    tint = VakitBrandColors.GoldStart,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (activeCustomUri != null) {
                        "Aktif MP3: ${activeSampleConfig.customRingtoneName ?: "Özel Kayıt"} (Değiştir)"
                    } else {
                        "Cihazdan MP3 / Ezan Dosyası Seç"
                    },
                    color = VakitBrandColors.GoldEnd,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (activeCustomUri != null) {
                val isPlayingCustom = state.playingSoundId == activeCustomUri
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = VakitBrandColors.GoldStart.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, VakitBrandColors.GoldStart),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = VakitBrandColors.GoldStart,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = activeSampleConfig.customRingtoneName ?: "Özel Ezan Kaydı",
                            style = MaterialTheme.typography.titleSmall,
                            color = VakitBrandColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = { onToggleCustomPreview(activeCustomUri) }) {
                            Icon(
                                imageVector = if (isPlayingCustom) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.preview_play_cd),
                                tint = VakitBrandColors.GoldStart
                            )
                        }
                    }
                }
            }

            // 2. Independent Ezan Volume Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = VakitBrandColors.ObsidianCard,
                border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = VakitBrandColors.GoldStart,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Ezan Ses Seviyesi",
                            style = MaterialTheme.typography.titleSmall,
                            color = VakitBrandColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "%${state.preferences.ezanVolumePercent}",
                            style = TabularTimeStyle.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = VakitBrandColors.GoldEnd
                        )
                    }
                    Slider(
                        value = state.preferences.ezanVolumePercent.toFloat(),
                        onValueChange = { raw ->
                            val stepped = ((raw / 5f).roundToInt() * 5).coerceIn(
                                UserPreferences.EZAN_VOLUME_MIN,
                                UserPreferences.EZAN_VOLUME_MAX
                            )
                            onChangeEzanVolumePercent(stepped)
                        },
                        valueRange = UserPreferences.EZAN_VOLUME_MIN.toFloat()..UserPreferences.EZAN_VOLUME_MAX.toFloat(),
                        steps = 16,
                        colors = SliderDefaults.colors(
                            thumbColor = VakitBrandColors.GoldStart,
                            activeTrackColor = VakitBrandColors.GoldStart,
                            inactiveTrackColor = VakitBrandColors.ObsidianBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("oobe_volume_slider")
                    )
                }
            }

            // 3. Pre-Prayer Reminder + Auto-Silent Quick Controls
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = VakitBrandColors.ObsidianCard,
                border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Vakit Öncesi Hazırlık Uyarısı",
                        style = MaterialTheme.typography.titleSmall,
                        color = VakitBrandColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(15, 10, 5, 0).forEach { mins ->
                            val selected = if (mins == 0) {
                                !state.preferences.preReminderEnabled
                            } else {
                                state.preferences.preReminderEnabled &&
                                    state.preferences.defaultPreReminderMinutes == mins
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    VakitBrandColors.GoldStart
                                } else {
                                    VakitBrandColors.ObsidianSurface
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) VakitBrandColors.GoldStart else VakitBrandColors.ObsidianBorder
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (mins == 0) onTogglePreReminder(false)
                                        else onSelectPreReminderMinutesAll(mins)
                                    }
                                    .testTag("oobe_reminder_$mins")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (mins == 0) "Kapalı" else "$mins dk önce",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) VakitBrandColors.ObsidianDeep else VakitBrandColors.TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoNotDisturbOn,
                            contentDescription = null,
                            tint = VakitBrandColors.GoldStart,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Namazda Otomatik Sessiz (15 dk)",
                                style = MaterialTheme.typography.titleSmall,
                                color = VakitBrandColors.TextPrimary
                            )
                            Text(
                                text = "Ezan vaktinde sessize alır, sonra eski haline döndürür",
                                style = MaterialTheme.typography.bodySmall,
                                color = VakitBrandColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = state.preferences.autoSilentEnabled,
                            onCheckedChange = onToggleAutoSilent,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = VakitBrandColors.ObsidianDeep,
                                checkedTrackColor = VakitBrandColors.GoldStart
                            ),
                            modifier = Modifier.testTag("oobe_auto_silent_switch")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }

        Spacer(modifier = Modifier.height(10.dp))
        OnboardingPrimaryButton(
            label = stringResource(R.string.oobe_continue_button),
            accentColor = VakitBrandColors.GoldStart,
            onClick = onContinue,
            testTag = "oobe_audio_next_btn"
        )
    }
}

/**
 * Step 4: Permissions & Guaranteed Ezan Reliability (Google Play compliant, all optional).
 */
@Composable
internal fun PermissionsStepContent(
    state: VakitUiState,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onToggleUseAlarmClock: (Boolean) -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Kesin Ezan Koruması",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = VakitBrandColors.TextPrimary
            )
            Text(
                text = "Telefon derin uykudayken bile ezanın tek saniye gecikmeden duyulması için önerilen izinler.",
                style = MaterialTheme.typography.bodySmall,
                color = VakitBrandColors.TextSecondary
            )

            // 1. Notifications Permission
            OobePermissionCard(
                icon = Icons.Rounded.NotificationsActive,
                title = "Bildirim İzni",
                description = "Ezan ve vakit öncesi uyarılarını ekranda ve sesli olarak göstermek için gereklidir.",
                isReady = state.hasNotificationPermission,
                readyLabel = "Hazır",
                actionLabel = "İzin Ver",
                onAction = onRequestNotificationPermission,
                actionTestTag = "oobe_perm_notif_btn"
            )

            // 2. Exact Alarm + AlarmClock Deep-Sleep Toggle
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = VakitBrandColors.ObsidianCard,
                border = BorderStroke(
                    1.dp,
                    if (state.canScheduleExactAlarms) {
                        VakitBrandColors.SapphireStart.copy(alpha = 0.5f)
                    } else {
                        VakitBrandColors.ObsidianBorder
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    VakitBrandColors.SapphireStart.copy(alpha = 0.16f),
                                    RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = null,
                                tint = VakitBrandColors.SapphireEnd
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Çalar Saat (Doze) Alarmı",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = VakitBrandColors.TextPrimary
                            )
                            Text(
                                text = "Derin uyku modunda dahi ezanı tam saniyesinde tetikler.",
                                style = MaterialTheme.typography.bodySmall,
                                color = VakitBrandColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = state.preferences.useAlarmClockForPrayers,
                            onCheckedChange = onToggleUseAlarmClock,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = VakitBrandColors.ObsidianDeep,
                                checkedTrackColor = VakitBrandColors.SapphireStart
                            ),
                            modifier = Modifier.testTag("oobe_alarm_clock_switch")
                        )
                    }
                    if (!state.canScheduleExactAlarms) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRequestExactAlarmPermission,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, VakitBrandColors.SapphireStart),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("oobe_perm_alarm_btn")
                        ) {
                            Text(
                                text = "Tam Zamanlı Alarm İznini Aç",
                                color = VakitBrandColors.SapphireEnd
                            )
                        }
                    }
                }
            }

            // 3. Brand-Detected Battery Protection
            val oem = state.oemBatteryProfile
            OobePermissionCard(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Pil Koruması · ${oem.displayName}",
                description = if (state.isIgnoringBatteryOptimizations) {
                    "Ezan Vakti pil kısıtlamasından muaf · Arka planda %0 CPU, ezan anında tam güç."
                } else {
                    "${oem.headline}. İsterseniz tek dokunuşla pil ayarını \"Kısıtlanmamış\" yapabilirsiniz."
                },
                isReady = state.isIgnoringBatteryOptimizations,
                readyLabel = "Kısıtlanmamış",
                actionLabel = "Pil Ayarını Aç",
                onAction = onOpenBatteryOptimizationSettings,
                actionTestTag = "oobe_perm_battery_btn"
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        OnboardingPrimaryButton(
            label = stringResource(R.string.oobe_continue_button),
            accentColor = VakitBrandColors.SapphireStart,
            onClick = onContinue,
            testTag = "oobe_permissions_next_btn"
        )
    }
}

@Composable
private fun OobePermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    isReady: Boolean,
    readyLabel: String,
    actionLabel: String,
    onAction: () -> Unit,
    actionTestTag: String
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = VakitBrandColors.ObsidianCard,
        border = BorderStroke(
            width = 1.dp,
            color = if (isReady) {
                VakitBrandColors.EmeraldStart.copy(alpha = 0.55f)
            } else {
                VakitBrandColors.ObsidianBorder
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            color = (if (isReady) VakitBrandColors.EmeraldStart else VakitBrandColors.SapphireStart)
                                .copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isReady) VakitBrandColors.EmeraldStart else VakitBrandColors.SapphireEnd
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = VakitBrandColors.TextPrimary
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = VakitBrandColors.TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isReady) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VakitBrandColors.EmeraldStart.copy(alpha = 0.16f),
                    modifier = Modifier.testTag(actionTestTag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = VakitBrandColors.EmeraldStart,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = readyLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = VakitBrandColors.EmeraldEnd
                        )
                    }
                }
            } else {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VakitBrandColors.SapphireStart.copy(alpha = 0.22f),
                        contentColor = VakitBrandColors.SapphireEnd
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag(actionTestTag)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

/**
 * Step 5: Theme, Elderly Easy Reading Mode live preview, and Celebratory Launch.
 */
@Composable
internal fun PersonalizeStepContent(
    state: VakitUiState,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleElderlyReadingMode: (Boolean) -> Unit,
    onFinish: () -> Unit
) {
    val elderlyOn = state.preferences.elderlyReadingMode

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VakitAnimatedEmblem(
                    size = 64.dp,
                    playIntroAnimation = false,
                    enableBreathing = true
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Neredeyse Hazır",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = VakitBrandColors.TextPrimary
                    )
                    Text(
                        text = "Görünümünüzü seçip Vakit'i kullanmaya başlayın.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VakitBrandColors.TextSecondary
                    )
                }
            }

            // 1. Theme Selector
            Text(
                text = "Tema Modu",
                style = MaterialTheme.typography.labelLarge,
                color = VakitBrandColors.TextPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = state.preferences.themeMode == mode
                    val icon = when (mode) {
                        ThemeMode.DYNAMIC -> Icons.Rounded.Tonality
                        ThemeMode.LIGHT -> Icons.Rounded.LightMode
                        ThemeMode.DARK -> Icons.Rounded.DarkMode
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            VakitBrandColors.CoralStart.copy(alpha = 0.16f)
                        } else {
                            VakitBrandColors.ObsidianCard
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) VakitBrandColors.CoralStart else VakitBrandColors.ObsidianBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 74.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectThemeMode(mode) }
                            .testTag("oobe_theme_${mode.key}")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = mode.label,
                                tint = if (selected) VakitBrandColors.CoralEnd else VakitBrandColors.TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) VakitBrandColors.TextPrimary else VakitBrandColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // 2. Elderly Large Text / High Contrast Toggle + Live Preview
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = VakitBrandColors.ObsidianCard,
                border = BorderStroke(
                    width = if (elderlyOn) 1.5.dp else 1.dp,
                    color = if (elderlyOn) VakitBrandColors.EmeraldStart else VakitBrandColors.ObsidianBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    VakitBrandColors.EmeraldStart.copy(alpha = 0.16f),
                                    RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TextIncrease,
                                contentDescription = null,
                                tint = VakitBrandColors.EmeraldStart
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.elderly_mode_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = VakitBrandColors.TextPrimary
                            )
                            Text(
                                text = "Vakit saatlerini ekstra büyük ve yüksek kontrastlı gösterir",
                                style = MaterialTheme.typography.bodySmall,
                                color = VakitBrandColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = elderlyOn,
                            onCheckedChange = onToggleElderlyReadingMode,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = VakitBrandColors.ObsidianDeep,
                                checkedTrackColor = VakitBrandColors.EmeraldStart
                            ),
                            modifier = Modifier.testTag("oobe_elderly_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = VakitBrandColors.ObsidianSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Öğle Vakti",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = if (elderlyOn) 20.sp else 16.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = VakitBrandColors.TextPrimary
                            )
                            Text(
                                text = "13:15",
                                style = TabularTimeStyle.copy(
                                    fontSize = if (elderlyOn) 25.sp else 19.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = VakitBrandColors.EmeraldEnd
                            )
                        }
                    }
                }
            }

            // 3. Clean Setup Summary Strip
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = VakitBrandColors.ObsidianCard.copy(alpha = 0.75f),
                border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val sampleSound = state.preferences.alertConfigs[PrayerType.OGLE]?.effectiveSoundLabel
                        ?: "Uşşak Makamı"
                    OobeSummaryRow(
                        icon = Icons.Rounded.LocationOn,
                        tint = VakitBrandColors.EmeraldStart,
                        label = "Konum",
                        value = state.selectedCity.displayName
                    )
                    OobeSummaryRow(
                        icon = Icons.Rounded.MusicNote,
                        tint = VakitBrandColors.GoldStart,
                        label = "Ezan & Ses",
                        value = "$sampleSound · %${state.preferences.ezanVolumePercent}"
                    )
                    OobeSummaryRow(
                        icon = Icons.Rounded.Alarm,
                        tint = VakitBrandColors.SapphireEnd,
                        label = "Alarm Koruması",
                        value = if (state.preferences.useAlarmClockForPrayers) "Çalar Saat (Doze)" else "Standart"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        OnboardingPrimaryButton(
            label = stringResource(R.string.oobe_finish_button),
            accentColor = VakitBrandColors.EmeraldStart,
            onClick = onFinish,
            testTag = "oobe_finish_btn"
        )
    }
}

@Composable
private fun OobeSummaryRow(
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = VakitBrandColors.TextSecondary,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = VakitBrandColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
