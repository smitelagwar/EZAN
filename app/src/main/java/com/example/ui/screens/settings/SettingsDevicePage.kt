package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.alarm.EzanHealthAction
import com.example.alarm.EzanHealthChecker
import com.example.ui.VakitUiState
import com.example.ui.components.VakitPermissionStatusRow
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.TabularTimeStyle

@Composable
internal fun SettingsDevicePage(
    state: VakitUiState,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestFullScreenIntentPermission: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenAppBatteryDetails: () -> Unit,
    onToggleUseAlarmClock: (Boolean) -> Unit,
    onToggleAlarmAudioStream: (Boolean) -> Unit,
    onToggleFullScreenSilence: (Boolean) -> Unit,
    onTogglePauseEzanDuringCall: (Boolean) -> Unit,
    onToggleSilenceEzanOnFlip: (Boolean) -> Unit,
    onToggleSilenceEzanOnVolumeKey: (Boolean) -> Unit,
    onReopenOnboardingWizard: () -> Unit,
    onResetApp: () -> Unit,
    onToggleMuteToday: () -> Unit = {},
    onSync30Days: () -> Unit = {},
    onOpenSoundSettings: () -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    var showOemGuide by rememberSaveable { mutableStateOf(false) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    val healthReport = EzanHealthChecker.evaluate(state)

    val readyCount = listOf(
        state.hasNotificationPermission,
        state.canScheduleExactAlarms,
        state.canUseFullScreenIntent,
        state.isIgnoringBatteryOptimizations,
        true
    ).count { it }
    val allReady = readyCount == 5

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_device_page"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // 0. Smart "Ezan Hazır mı?" Real-Time Diagnostic Card
        item(key = "device_health_check") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Ezan Hazır mı?")
                EzanHealthCard(
                    report = healthReport,
                    onAction = { action ->
                        when (action) {
                            EzanHealthAction.REQUEST_NOTIFICATIONS -> onRequestNotificationPermission()
                            EzanHealthAction.REQUEST_EXACT_ALARM -> onRequestExactAlarmPermission()
                            EzanHealthAction.OPEN_BATTERY_SETTINGS -> onOpenBatteryOptimizationSettings()
                            EzanHealthAction.REQUEST_FULL_SCREEN_INTENT -> onRequestFullScreenIntentPermission()
                            EzanHealthAction.ENABLE_ALARM_STREAM -> onToggleAlarmAudioStream(true)
                            EzanHealthAction.UNMUTE_TODAY -> onToggleMuteToday()
                            EzanHealthAction.SYNC_30_DAYS -> onSync30Days()
                            EzanHealthAction.OPEN_SOUND_SETTINGS -> onOpenSoundSettings()
                        }
                    },
                    onRunLiveTest = onSendTestNotification
                )
            }
        }

        // 1. System Permissions Checklist (5 items with crisp green checks)
        item(key = "device_permissions") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader(
                    title = "Sistem İzinleri",
                    trailing = {
                        Surface(
                            shape = CircleShape,
                            color = if (allReady) green.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (allReady) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_vakit_check),
                                        contentDescription = null,
                                        tint = green,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = if (allReady) "Tamamlandı" else "$readyCount / 5",
                                    style = TabularTimeStyle.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (allReady) green else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                )

                SettingsGroupCard {
                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_bell,
                        title = "Bildirimler",
                        isReady = state.hasNotificationPermission,
                        actionLabel = "İzin Ver",
                        onAction = onRequestNotificationPermission,
                        testTag = "compat_notif_perm_btn"
                    )
                    SettingsDivider(insetToText = true)
                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_alarm,
                        title = "Tam Zamanlı Alarm",
                        isReady = state.canScheduleExactAlarms,
                        actionLabel = "Aç",
                        onAction = onRequestExactAlarmPermission,
                        testTag = "compat_exact_alarm_btn"
                    )
                    SettingsDivider(insetToText = true)
                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_bell_off,
                        title = "Kilit Ekranı Sustur",
                        isReady = state.canUseFullScreenIntent,
                        actionLabel = "Aç",
                        onAction = onRequestFullScreenIntentPermission,
                        testTag = "compat_fullscreen_intent_btn"
                    )
                    SettingsDivider(insetToText = true)
                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_battery,
                        title = "Pil Optimizasyonu",
                        isReady = state.isIgnoringBatteryOptimizations,
                        actionLabel = "Aç",
                        onAction = onOpenBatteryOptimizationSettings,
                        testTag = "battery_optimization_settings_btn"
                    )
                    SettingsDivider(insetToText = true)
                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_reset,
                        title = "Başlangıç Koruması",
                        isReady = true,
                        readyLabel = "Aktif",
                        actionLabel = "",
                        onAction = {},
                        testTag = "compat_boot_status"
                    )

                    // Collapsible OEM Battery Guide inside the same clean Permissions group
                    val oem = state.oemBatteryProfile
                    SettingsDivider(insetToText = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = SettingsGrid.MinRowHeight)
                            .clickable { showOemGuide = !showOemGuide }
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 10.dp)
                            .testTag("battery_oem_guide_toggle"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsLeadingIcon(iconRes = R.drawable.ic_vakit_info)
                        Spacer(modifier = Modifier.width(SettingsGrid.IconGap))
                        Text(
                            text = "${oem.displayName} Pil Rehberi",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            painter = painterResource(
                                if (showOemGuide) R.drawable.ic_vakit_chevron_down else R.drawable.ic_vakit_chevron_right
                            ),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = showOemGuide,
                        enter = if (animLevel.allowsMotion) {
                            expandVertically(tween(animLevel.duration(210, 110))) + fadeIn(tween(animLevel.duration(170, 90)))
                        } else EnterTransition.None,
                        exit = if (animLevel.allowsMotion) {
                            shrinkVertically(tween(animLevel.duration(170, 90))) + fadeOut(tween(animLevel.duration(130, 80)))
                        } else ExitTransition.None
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = SettingsGrid.CardHorizontal,
                                    end = SettingsGrid.CardHorizontal,
                                    bottom = 14.dp
                                ),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            oem.steps.forEachIndexed { idx, step ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Text(
                                        text = "${idx + 1}.",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = green,
                                        modifier = Modifier.width(20.dp)
                                    )
                                    Text(
                                        text = step,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onOpenAppBatteryDetails)
                                    .testTag("battery_open_app_info_btn")
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.battery_open_app_info),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Alarm & Silence Behavior Controls (distinct icon per row + aligned full/inset dividers)
        item(key = "device_alarm_controls") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Alarm & Susturma")
                SettingsGroupCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 14.dp)
                    ) {
                        Text(
                            text = "Alarm Modu",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        SettingsSegmentedControl(
                            labels = listOf("Çalar Saat", "Standart"),
                            selectedIndex = if (state.preferences.useAlarmClockForPrayers) 0 else 1,
                            onSelect = { idx -> onToggleUseAlarmClock(idx == 0) },
                            testTags = listOf("alarm_mode_clock_btn", "alarm_mode_standard_btn")
                        )
                    }

                    // Full-width divider below iconless segmented section (strict alignment!)
                    SettingsDivider(insetToText = false)

                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_bell_off,
                        title = "Kilit Ekranında Dev Sustur",
                        checked = state.preferences.fullScreenSilenceEnabled,
                        onCheckedChange = onToggleFullScreenSilence,
                        switchTag = "fullscreen_silence_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_alarm,
                        title = "Alarm Ses Kanalı",
                        checked = state.preferences.useAlarmAudioStream,
                        onCheckedChange = onToggleAlarmAudioStream,
                        switchTag = "alarm_stream_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_phone,
                        title = "Aramada Duraklat",
                        checked = state.preferences.pauseEzanDuringCall,
                        onCheckedChange = onTogglePauseEzanDuringCall,
                        switchTag = "pause_during_call_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_flip,
                        title = "Ters Çevirince Sustur",
                        checked = state.preferences.silenceEzanOnFlip,
                        onCheckedChange = onToggleSilenceEzanOnFlip,
                        switchTag = "silence_on_flip_switch"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsSwitchRow(
                        iconRes = R.drawable.ic_vakit_volume,
                        title = "Ses Tuşuyla Sustur",
                        checked = state.preferences.silenceEzanOnVolumeKey,
                        onCheckedChange = onToggleSilenceEzanOnVolumeKey,
                        switchTag = "silence_on_volume_key_switch"
                    )
                }
            }
        }

        // 3. Setup & Factory Reset
        item(key = "device_reset") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Kurulum & Sıfırlama")
                SettingsGroupCard {
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_sparkle,
                        title = "Kurulumu Tekrarla",
                        onClick = onReopenOnboardingWizard,
                        testTag = "replay_onboarding_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_reset,
                        title = stringResource(R.string.reset_app_title),
                        isDestructive = true,
                        onClick = { showResetDialog = true },
                        testTag = "reset_app_button"
                    )
                }
            }
        }

        item(key = "device_footer") { SettingsFooterSpacer() }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_reset),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
            },
            title = { Text(text = stringResource(R.string.reset_app_confirm_title)) },
            text = { Text(text = stringResource(R.string.reset_app_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        onResetApp()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("reset_app_confirm_button")
                ) {
                    Text(stringResource(R.string.reset_app_confirm_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    modifier = Modifier.testTag("reset_app_cancel_button")
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
            },
            modifier = Modifier.testTag("reset_app_confirm_dialog")
        )
    }
}
