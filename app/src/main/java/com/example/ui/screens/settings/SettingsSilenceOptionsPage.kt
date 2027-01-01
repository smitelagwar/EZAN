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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.UserPreferences
import com.example.ui.VakitUiState
import com.example.ui.components.VakitBrandColors
import com.example.ui.components.VakitIosMinuteSlider
import com.example.ui.components.VakitPermissionStatusRow
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel

/**
 * Centralized iOS-style Silence Options screen.
 * All app-level silencing & muting controls live exclusively here (aside from the
 * live notification shade's quick action).
 */
@Composable
internal fun SettingsSilenceOptionsPage(
    state: VakitUiState,
    onToggleMuteToday: () -> Unit,
    onToggleMuteTwoHours: (Boolean) -> Unit,
    onToggleSkipNextPrayer: (Boolean) -> Unit,
    onUnmuteAllTemporary: () -> Unit,
    onToggleFullScreenSilence: (Boolean) -> Unit,
    onRequestFullScreenIntentPermission: () -> Unit,
    onToggleAlarmAudioStream: (Boolean) -> Unit = {},
    onToggleSilenceEzanOnFlip: (Boolean) -> Unit,
    onToggleSilenceEzanOnVolumeKey: (Boolean) -> Unit,
    onToggleSilenceEzanOnPowerKey: (Boolean) -> Unit = {},
    onTogglePauseEzanDuringCall: (Boolean) -> Unit,
    onToggleAutoSilent: (Boolean) -> Unit,
    onSelectAutoSilentDuration: (Int) -> Unit,
    onToggleFridayAutoSilent: (Boolean) -> Unit,
    onSelectFridayAutoSilentDuration: (Int) -> Unit,
    onToggleFridayMuteOgleOnTime: (Boolean) -> Unit,
    onRequestDndPolicyAccess: () -> Unit,
    onTestAutoSilentNow: () -> Unit,
    onRestoreRingerNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = state.preferences
    val green = vakitSuccessGreen()
    val coral = VakitBrandColors.CoralEnd
    val animLevel = LocalAnimationLevel.current

    val isMutedToday = state.isMutedToday
    val isTimedMuteActive = prefs.isTimedMuteActive()
    val nextPrayer = state.countdown.nextPrayer
    val nextPrayerTime = state.countdown.nextPrayerTime
    val isNextPrayerSkipped = prefs.isPrayerSkippedToday(nextPrayer, state.todayIso)

    val expandEnter = if (animLevel.allowsMotion) {
        expandVertically(tween(animLevel.duration(210, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
    } else EnterTransition.None
    val shrinkExit = if (animLevel.allowsMotion) {
        shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
    } else ExitTransition.None

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_silence_options_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // Active temporary mute banner (only shown when a temporary silence is active)
        item(key = "silence_active_banner") {
            AnimatedVisibility(
                visible = state.hasAnyTemporaryMute,
                enter = expandEnter,
                exit = shrinkExit
            ) {
                Surface(
                    shape = RoundedCornerShape(SettingsGrid.CardRadius),
                    color = coral.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, coral.copy(alpha = 0.36f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("silence_active_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsLeadingIcon(
                            iconRes = R.drawable.ic_vakit_bell_off,
                            tintOverride = coral,
                            containerOverride = coral.copy(alpha = 0.16f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.activeMuteBadgeLabel ?: "Susturma aktif",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Geçici susturma etkin",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = coral,
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = coral,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onUnmuteAllTemporary)
                                .testTag("silence_unmute_all_btn")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Sesleri Aç",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Group 1: Temporary Silencing (iOS-style grouped switches)
        item(key = "silence_temporary_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Geçici Susturma")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_bell_off,
                        title = "Bugünlük Sustur",
                        subtitle = if (isMutedToday) "Yarın otomatik açılır" else null,
                        subtitleAccent = isMutedToday,
                        checked = isMutedToday,
                        onCheckedChange = { onToggleMuteToday() },
                        switchTag = "mute_today_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_clock,
                        title = "2 Saat Sustur",
                        subtitle = if (isTimedMuteActive) {
                            state.activeMuteBadgeLabel ?: "2 saatliğine sessiz"
                        } else null,
                        subtitleAccent = isTimedMuteActive,
                        checked = isTimedMuteActive,
                        onCheckedChange = onToggleMuteTwoHours,
                        switchTag = "mute_two_hours_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_silent,
                        title = "Sıradaki Vakti Atla",
                        subtitle = "${nextPrayer.turkishName} · $nextPrayerTime",
                        subtitleAccent = isNextPrayerSkipped,
                        checked = isNextPrayerSkipped,
                        onCheckedChange = onToggleSkipNextPrayer,
                        switchTag = "skip_next_prayer_switch"
                    )
                }
            }
        }

        // Group 2: Active Ezan Silencing Gestures & Controls
        item(key = "silence_during_ezan_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Ezan Çalarken")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_alarm,
                        title = "Telefon Sessizdeyken de Çal",
                        subtitle = if (prefs.useAlarmAudioStream) {
                            "Sessiz ve Rahatsız Etme modunda bile ezan okunur"
                        } else {
                            "Telefon sessizdeyken ezan da sessiz kalır"
                        },
                        subtitleAccent = prefs.useAlarmAudioStream,
                        checked = prefs.useAlarmAudioStream,
                        onCheckedChange = onToggleAlarmAudioStream,
                        switchTag = "alarm_stream_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_bell_off,
                        title = "Ezan Okunurken Tam Ekran Aç",
                        subtitle = if (prefs.fullScreenSilenceEnabled) {
                            "Ezan başladığında büyük susturma ekranı açılır"
                        } else {
                            "Ezan yalnızca üst bildirim olarak görünür"
                        },
                        subtitleAccent = prefs.fullScreenSilenceEnabled,
                        checked = prefs.fullScreenSilenceEnabled,
                        onCheckedChange = onToggleFullScreenSilence,
                        switchTag = "fullscreen_silence_switch"
                    )
                    if (prefs.fullScreenSilenceEnabled && !state.canUseFullScreenIntent) {
                        SettingsDivider(insetToText = true)
                        VakitPermissionStatusRow(
                            iconRes = R.drawable.ic_vakit_phone,
                            title = "Kilit Ekranı İzni",
                            isReady = false,
                            actionLabel = "Aç",
                            onAction = onRequestFullScreenIntentPermission,
                            testTag = "silence_fullscreen_intent_btn"
                        )
                    }
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_flip,
                        title = "Ters Çevirince Sustur",
                        checked = prefs.silenceEzanOnFlip,
                        onCheckedChange = onToggleSilenceEzanOnFlip,
                        switchTag = "silence_on_flip_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_volume,
                        title = "Ses Tuşuyla Sustur",
                        checked = prefs.silenceEzanOnVolumeKey,
                        onCheckedChange = onToggleSilenceEzanOnVolumeKey,
                        switchTag = "silence_on_volume_key_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_phone,
                        title = "Güç Tuşuyla Sustur",
                        subtitle = "Güç tuşuna basınca ezanı anında susturur",
                        checked = prefs.silenceEzanOnPowerKey,
                        onCheckedChange = onToggleSilenceEzanOnPowerKey,
                        switchTag = "silence_on_power_key_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_phone,
                        title = "Aramada Duraklat",
                        checked = prefs.pauseEzanDuringCall,
                        onCheckedChange = onTogglePauseEzanDuringCall,
                        switchTag = "pause_during_call_switch"
                    )
                }
            }
        }

        // Group 3: Automatic Prayer & Friday Silent Mode
        item(key = "silence_auto_dnd_group") {
            val anyAutoSilentOn = prefs.autoSilentEnabled || prefs.fridayAutoSilentEnabled || state.autoSilentRuntime.isActive
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Namazda Sessiz")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_moon,
                        title = "Ezan Vaktinde Sessize Al",
                        subtitle = if (prefs.autoSilentEnabled) "${prefs.autoSilentDurationMinutes} dk" else null,
                        subtitleAccent = prefs.autoSilentEnabled,
                        checked = prefs.autoSilentEnabled,
                        onCheckedChange = onToggleAutoSilent,
                        switchTag = "auto_silent_switch"
                    )
                    AnimatedVisibility(
                        visible = prefs.autoSilentEnabled,
                        enter = expandEnter,
                        exit = shrinkExit
                    ) {
                        val durs = UserPreferences.AUTO_SILENT_DURATIONS
                        VakitIosMinuteSlider(
                            options = durs,
                            selectedMinutes = prefs.autoSilentDurationMinutes,
                            onSelectMinutes = onSelectAutoSilentDuration,
                            title = "Süre",
                            valueFormatter = { "$it dk" },
                            trackTestTag = "auto_silent_duration_slider",
                            optionTestTags = durs.map { "auto_silent_duration_$it" },
                            modifier = Modifier.padding(
                                start = SettingsGrid.CardHorizontal,
                                end = SettingsGrid.CardHorizontal,
                                bottom = 12.dp
                            )
                        )
                    }

                    SettingsDivider(insetToText = true)

                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_silent,
                        title = "Cuma Namazında Sessize Al",
                        subtitle = if (prefs.fridayAutoSilentEnabled) "${prefs.fridayAutoSilentDurationMinutes} dk" else null,
                        subtitleAccent = prefs.fridayAutoSilentEnabled,
                        checked = prefs.fridayAutoSilentEnabled,
                        onCheckedChange = onToggleFridayAutoSilent,
                        switchTag = "friday_auto_silent_switch"
                    )
                    AnimatedVisibility(
                        visible = prefs.fridayAutoSilentEnabled,
                        enter = expandEnter,
                        exit = shrinkExit
                    ) {
                        val durs = UserPreferences.FRIDAY_SILENT_DURATIONS
                        VakitIosMinuteSlider(
                            options = durs,
                            selectedMinutes = prefs.fridayAutoSilentDurationMinutes,
                            onSelectMinutes = onSelectFridayAutoSilentDuration,
                            title = "Süre",
                            valueFormatter = { "$it dk" },
                            trackTestTag = "friday_silent_duration_slider",
                            optionTestTags = durs.map { "friday_silent_duration_$it" },
                            modifier = Modifier.padding(
                                start = SettingsGrid.CardHorizontal,
                                end = SettingsGrid.CardHorizontal,
                                bottom = 12.dp
                            )
                        )
                    }

                    SettingsDivider(insetToText = true)

                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_bell_off,
                        title = "Cuma Öğle Ezanını Sustur",
                        subtitle = if (!prefs.fridayReminderEnabled) {
                            "Cuma öncesi uyarı açıkken çalışır"
                        } else null,
                        checked = prefs.fridayMuteOgleOnTime,
                        onCheckedChange = onToggleFridayMuteOgleOnTime,
                        switchTag = "friday_mute_ogle_switch"
                    )

                    AnimatedVisibility(
                        visible = anyAutoSilentOn,
                        enter = expandEnter,
                        exit = shrinkExit
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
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
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 12.dp),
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
            }
        }

        item(key = "silence_footer") { SettingsFooterSpacer() }
    }
}
