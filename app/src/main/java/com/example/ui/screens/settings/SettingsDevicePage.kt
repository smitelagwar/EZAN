package com.example.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.alarm.BatteryHealthHelper
import com.example.alarm.EzanHealthAction
import com.example.alarm.EzanHealthChecker
import com.example.alarm.LiveCapsuleVendor
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.alarm.OemBatteryBrand
import com.example.alarm.OemStepActionType
import com.example.alarm.PrayerNotificationHelper
import com.example.ui.VakitUiState
import com.example.ui.components.VakitPermissionStatusRow
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.theme.TabularTimeStyle

/**
 * Unified, uncluttered Pil, İzinler & Cihaz page:
 * 1. Compact Ezan Hazır mı? status strip (with 1-tap Test Et + runtime warnings only)
 * 2. Tüm İzinler — every app permission consolidated into one clean, scannable card
 * 3. Brand-tailored device background permissions (e.g. Xiaomi Autostart, Battery, Lock Screen)
 * 4. Alarm & System behavior (Çalar Saat / Standart + Başlangıç Koruması)
 */
@Composable
internal fun SettingsDevicePage(
    state: VakitUiState,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestFullScreenIntentPermission: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenAppBatteryDetails: () -> Unit,
    onRequestDndPolicyAccess: () -> Unit = {},
    onRequestLocationPermission: () -> Unit = {},
    onOpenLiveUpdateSettings: () -> Unit = {},
    onToggleUseAlarmClock: (Boolean) -> Unit,
    onToggleAlarmAudioStream: (Boolean) -> Unit,
    onOpenSilenceOptions: () -> Unit = {},
    onSync30Days: () -> Unit = {},
    onOpenSoundSettings: () -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    onOpenOemStepSetting: ((OemBatteryBrand, OemStepActionType, String) -> Unit)? = null,
    onToggleOemStepCompleted: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val green = vakitSuccessGreen()
    val healthReport = EzanHealthChecker.evaluate(state)
    val oemProfile = state.oemBatteryProfile
    val capsuleProfile = state.liveCapsuleProfile

    val supportsAndroid16 = Build.VERSION.SDK_INT >= 36
    val isXiaomiHyperOs = capsuleProfile.vendor == LiveCapsuleVendor.XIAOMI_HYPEROS
    val showDynamicIslandPermission = supportsAndroid16 || isXiaomiHyperOs
    val dynamicIslandReady = if (supportsAndroid16) {
        state.canPostPromotedLiveUpdates
    } else {
        state.canShowHyperOsFocus
    }
    val dynamicIslandTitle = if (capsuleProfile.hasNativeOemCapsuleName &&
        capsuleProfile.featureName != "Canlı Güncellemeler"
    ) {
        "Dinamik Ada (${capsuleProfile.featureName})"
    } else {
        "Dinamik Ada"
    }

    val corePermissionStates = buildList {
        add(state.hasNotificationPermission)
        add(state.canScheduleExactAlarms)
        add(state.canUseFullScreenIntent)
        add(state.isIgnoringBatteryOptimizations)
        add(state.hasDndPolicyAccess)
        add(state.hasLocationPermission)
        if (showDynamicIslandPermission) {
            add(dynamicIslandReady)
        }
    }
    val readyCount = corePermissionStates.count { it }
    val totalCount = corePermissionStates.size
    val allReady = readyCount == totalCount

    val actionableOemSteps = remember(oemProfile) {
        oemProfile.actionSteps.filter { it.actionType != OemStepActionType.MANUAL_TIP }
    }
    val oemDoneCount = actionableOemSteps.count { it.id in state.preferences.completedOemSteps }
    val oemAllDone = actionableOemSteps.isNotEmpty() && oemDoneCount == actionableOemSteps.size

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
        // 1. Sleek Readiness Strip (no duplicate permission rows, instant 1-tap Test Et)
        item(key = "device_health_check") {
            EzanHealthCard(
                report = healthReport,
                compact = true,
                onAction = { action ->
                    when (action) {
                        EzanHealthAction.REQUEST_NOTIFICATIONS -> onRequestNotificationPermission()
                        EzanHealthAction.REQUEST_EXACT_ALARM -> onRequestExactAlarmPermission()
                        EzanHealthAction.OPEN_BATTERY_SETTINGS -> onOpenBatteryOptimizationSettings()
                        EzanHealthAction.REQUEST_FULL_SCREEN_INTENT -> onRequestFullScreenIntentPermission()
                        EzanHealthAction.ENABLE_ALARM_STREAM -> onToggleAlarmAudioStream(true)
                        EzanHealthAction.UNMUTE_TODAY -> onOpenSilenceOptions()
                        EzanHealthAction.SYNC_30_DAYS -> onSync30Days()
                        EzanHealthAction.OPEN_SOUND_SETTINGS -> onOpenSoundSettings()
                        EzanHealthAction.OPEN_ALARM_CHANNEL_SETTINGS ->
                            PrayerNotificationHelper.openAlarmChannelSettings(context)
                    }
                },
                onRunLiveTest = onSendTestNotification
            )
        }

        // 2. ALL App Permissions Consolidated in One Clean Card
        item(key = "device_permissions") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader(
                    title = "Tüm İzinler",
                    trailing = {
                        PermissionCountPill(
                            allReady = allReady,
                            readyCount = readyCount,
                            totalCount = totalCount
                        )
                    }
                )

                SettingsGroupCard {
                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_bell,
                        title = "Bildirimler",
                        subtitle = "Vakit girdiğinde ezan ve uyarı gösterimi",
                        isReady = state.hasNotificationPermission,
                        actionLabel = "İzin Ver",
                        onAction = onRequestNotificationPermission,
                        onReadyClick = onRequestNotificationPermission,
                        testTag = "compat_notif_perm_btn"
                    )
                    SettingsDivider(insetToText = true)
                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_alarm,
                        title = "Tam Zamanlı Alarm",
                        subtitle = "Saniyesi saniyesine vakit zamanlaması",
                        isReady = state.canScheduleExactAlarms,
                        actionLabel = "Aç",
                        onAction = onRequestExactAlarmPermission,
                        onReadyClick = onRequestExactAlarmPermission,
                        testTag = "compat_exact_alarm_btn"
                    )
                    SettingsDivider(insetToText = true)
                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_phone,
                        title = "Tam Ekran Alarm",
                        subtitle = "Ekran açık veya kilitliyken tam ekran alarm",
                        isReady = state.canUseFullScreenIntent,
                        actionLabel = "Aç",
                        onAction = onRequestFullScreenIntentPermission,
                        onReadyClick = onRequestFullScreenIntentPermission,
                        testTag = "compat_fullscreen_intent_btn"
                    )
                    SettingsDivider(insetToText = true)
                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_battery,
                        title = "Pil Optimizasyonu",
                        subtitle = "Uyku modunda alarmın engellenmemesi",
                        isReady = state.isIgnoringBatteryOptimizations,
                        actionLabel = "Aç",
                        onAction = onOpenBatteryOptimizationSettings,
                        onReadyClick = onOpenBatteryOptimizationSettings,
                        testTag = "battery_optimization_settings_btn"
                    )
                    SettingsDivider(insetToText = true)
                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_silent,
                        title = "Rahatsız Etme Erişimi",
                        subtitle = "Namazda telefonu otomatik sessize alma",
                        isReady = state.hasDndPolicyAccess,
                        actionLabel = "Aç",
                        onAction = onRequestDndPolicyAccess,
                        onReadyClick = onRequestDndPolicyAccess,
                        testTag = "compat_dnd_perm_btn"
                    )
                    SettingsDivider(insetToText = true)
                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_gps,
                        title = "Konum İzni (GPS)",
                        subtitle = "İl ve ilçeyi çevrimdışı otomatik algılama",
                        isReady = state.hasLocationPermission,
                        actionLabel = "İzin Ver",
                        onAction = onRequestLocationPermission,
                        onReadyClick = onRequestLocationPermission,
                        testTag = "compat_location_perm_btn"
                    )
                    if (showDynamicIslandPermission) {
                        val openIslandPerm = {
                            if (supportsAndroid16) {
                                onOpenLiveUpdateSettings()
                            } else {
                                LiveCountdownNotificationHelper.openAppNotificationSettings(context)
                            }
                        }
                        SettingsDivider(insetToText = true)
                        VakitPermissionStatusRow(
                            iconRes = R.drawable.ic_vakit_sparkle,
                            title = dynamicIslandTitle,
                            subtitle = "Ön kamera kapsülünde canlı vakit sayacı",
                            isReady = dynamicIslandReady,
                            actionLabel = "Aç",
                            onAction = { openIslandPerm() },
                            onReadyClick = { openIslandPerm() },
                            testTag = "compat_live_update_perm_btn"
                        )
                    }
                }
            }
        }

        // 3. Tailored Device / Brand Background Permissions (clean 1-tap rows matching above)
        item(key = "device_oem_permissions") {
            Column(modifier = Modifier.fillMaxWidth()) {
                val sectionTitle = if (oemProfile.isAggressiveOem) {
                    "${oemProfile.displayName} İzinleri"
                } else {
                    "Cihaz Sistem Ayarları"
                }
                SettingsSectionHeader(
                    title = sectionTitle,
                    trailing = if (oemProfile.isAggressiveOem && actionableOemSteps.isNotEmpty()) {
                        {
                            PermissionCountPill(
                                allReady = oemAllDone,
                                readyCount = oemDoneCount,
                                totalCount = actionableOemSteps.size
                            )
                        }
                    } else null
                )

                SettingsGroupCard {
                    val launchOemStep: (OemStepActionType, String) -> Unit = { actionType, stepId ->
                        if (onOpenOemStepSetting != null) {
                            onOpenOemStepSetting(oemProfile.brand, actionType, stepId)
                        } else {
                            BatteryHealthHelper.openOemStepSetting(
                                context = context,
                                brand = oemProfile.brand,
                                actionType = actionType
                            )
                            onToggleOemStepCompleted(stepId, true)
                        }
                    }

                    actionableOemSteps.forEachIndexed { index, step ->
                        if (index > 0) {
                            SettingsDivider(insetToText = true)
                        }
                        val stepCompleted = step.id in state.preferences.completedOemSteps
                        val (stepIcon, shortTitle, shortSub) = when (step.actionType) {
                            OemStepActionType.AUTOSTART -> Triple(
                                R.drawable.ic_vakit_sync,
                                "Otomatik Başlatma",
                                "Arka planda ezanın kesintisiz başlaması"
                            )
                            OemStepActionType.BATTERY_SAVER -> Triple(
                                R.drawable.ic_vakit_battery,
                                "Pil Tasarrufu: Kısıtlama Yok",
                                "Cihaz pil yöneticisinin alarmı kapatmaması"
                            )
                            OemStepActionType.LOCK_SCREEN_POPUP -> Triple(
                                R.drawable.ic_vakit_phone,
                                "Kilit Ekranı & Açılır Pencere",
                                "Ekran kilitli veya başka uygulamadayken tam ekran açılır"
                            )
                            else -> Triple(
                                R.drawable.ic_vakit_info,
                                step.title,
                                "Uygulama arka plan ve pil ayarları"
                            )
                        }
                        VakitPermissionStatusRow(
                            iconRes = stepIcon,
                            title = shortTitle,
                            subtitle = shortSub,
                            isReady = stepCompleted,
                            readyLabel = "Açıldı",
                            actionLabel = "Aç",
                            onAction = { launchOemStep(step.actionType, step.id) },
                            onReadyClick = { launchOemStep(step.actionType, step.id) },
                            testTag = "oem_step_action_${step.id}"
                        )
                    }

                    if (actionableOemSteps.none { it.actionType == OemStepActionType.APP_INFO }) {
                        if (actionableOemSteps.isNotEmpty()) {
                            SettingsDivider(insetToText = true)
                        }
                        SettingsActionRow(
                            iconRes = R.drawable.ic_vakit_info,
                            title = "Uygulama Sistem Ayarları",
                            subtitle = "Tüm pil ve izinleri cihaz ayarında aç",
                            onClick = onOpenAppBatteryDetails,
                            testTag = "battery_open_app_info_btn"
                        )
                    }
                }
            }
        }

        // 4. Alarm & System Reliability
        item(key = "device_alarm_controls") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Alarm & Sistem")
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
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (state.preferences.useAlarmClockForPrayers) {
                                "Çalar Saat modu telefon derin uykudayken bile tam dakikasında çalar"
                            } else {
                                "Standart zamanlayıcı modu; pil tasarrufunda hafif gecikme olabilir"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        SettingsSegmentedControl(
                            labels = listOf("Çalar Saat", "Standart"),
                            selectedIndex = if (state.preferences.useAlarmClockForPrayers) 0 else 1,
                            onSelect = { idx -> onToggleUseAlarmClock(idx == 0) },
                            testTags = listOf("alarm_mode_clock_btn", "alarm_mode_standard_btn")
                        )
                    }

                    SettingsDivider(insetToText = true)

                    VakitPermissionStatusRow(
                        iconRes = R.drawable.ic_vakit_reset,
                        title = "Başlangıç Koruması",
                        subtitle = "Telefon yeniden başlayınca alarmlar otomatik kurulur",
                        isReady = true,
                        readyLabel = "Aktif",
                        actionLabel = "",
                        onAction = {},
                        testTag = "compat_boot_status"
                    )
                }
            }
        }

        if (state.recentAlarmLogs.isNotEmpty()) {
            item(key = "device_alarm_logs") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsSectionHeader("Son Alarm Kayıtları")
                    SettingsGroupCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SettingsGrid.CardHorizontal, vertical = 12.dp)
                                .testTag("recent_alarm_logs_card"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.recentAlarmLogs.forEach { entry ->
                                Text(
                                    text = entry,
                                    style = TabularTimeStyle.copy(fontSize = 11.5.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "device_footer") { SettingsFooterSpacer() }
    }
}

@Composable
private fun PermissionCountPill(
    allReady: Boolean,
    readyCount: Int,
    totalCount: Int
) {
    val green = vakitSuccessGreen()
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
                text = if (allReady) "Tamamlandı" else "$readyCount / $totalCount",
                style = TabularTimeStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (allReady) green else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
