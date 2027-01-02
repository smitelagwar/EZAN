package com.example.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.alarm.EzanHealthChecker
import com.example.alarm.EzanHealthStatus
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.audio.EzanAudioFocusPlayer
import com.example.model.AlertMode
import com.example.model.AnimationLevel
import com.example.model.BuiltInSounds
import com.example.model.FastingViewMode
import com.example.model.LiveNotificationStyle
import com.example.model.PrayerType
import com.example.model.ThemeMode
import com.example.ui.VakitUiState
import com.example.ui.components.InteractiveSwipeBackStack
import com.example.ui.components.PrayerAlertSheetTab
import com.example.ui.components.VakitBrandColors
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.screens.settings.SettingsActionRow
import com.example.ui.screens.settings.SettingsAdvancedPage
import com.example.ui.screens.settings.SettingsAppearancePage
import com.example.ui.screens.settings.SettingsDevicePage
import com.example.ui.screens.settings.SettingsDivider
import com.example.ui.screens.settings.SettingsFooterSpacer
import com.example.ui.screens.settings.SettingsGrid
import com.example.ui.screens.settings.SettingsGroupCard
import com.example.ui.screens.settings.SettingsLiveNotificationPage
import com.example.ui.screens.settings.SettingsLocationDataPage
import com.example.ui.screens.settings.SettingsNavRow
import com.example.ui.screens.settings.SettingsSectionHeader
import com.example.ui.screens.settings.SettingsSilenceOptionsPage
import com.example.ui.screens.settings.SettingsSoundOnTimePage
import com.example.ui.screens.settings.SettingsSoundPage
import com.example.ui.screens.settings.SettingsSoundPreReminderPage
import com.example.ui.screens.settings.SettingsSpecialDaysPage
import com.example.ui.screens.settings.SettingsSubPageTopBar

enum class SettingsCategory(
    val key: String,
    val labelRes: Int,
    @DrawableRes val iconRes: Int
) {
    EZAN_SOUND(
        key = "ezan",
        labelRes = R.string.settings_cat_ezan,
        iconRes = R.drawable.ic_vakit_volume
    ),
    SOUND_ON_TIME(
        key = "sound_on_time",
        labelRes = R.string.settings_cat_sound_on_time,
        iconRes = R.drawable.ic_vakit_bell
    ),
    SOUND_PRE_REMINDER(
        key = "sound_pre_reminder",
        labelRes = R.string.settings_cat_sound_pre_reminder,
        iconRes = R.drawable.ic_vakit_clock
    ),
    CUMA_SILENT(
        key = "cuma_silent",
        labelRes = R.string.settings_cat_cuma_silent,
        iconRes = R.drawable.ic_vakit_moon
    ),
    LOCATION_DATA(
        key = "location_data",
        labelRes = R.string.settings_cat_location_data,
        iconRes = R.drawable.ic_vakit_pin
    ),
    APPEARANCE(
        key = "appearance",
        labelRes = R.string.settings_cat_appearance,
        iconRes = R.drawable.ic_vakit_auto_theme
    ),
    BATTERY_DEVICE(
        key = "battery_device",
        labelRes = R.string.settings_cat_battery_device,
        iconRes = R.drawable.ic_vakit_battery
    ),
    LIVE_NOTIFICATION(
        key = "live_notification",
        labelRes = R.string.settings_cat_live_notif,
        iconRes = R.drawable.ic_vakit_sparkle
    ),
    SILENCE_OPTIONS(
        key = "silence_options",
        labelRes = R.string.settings_cat_silence_options,
        iconRes = R.drawable.ic_vakit_bell_off
    ),
    ADVANCED(
        key = "advanced",
        labelRes = R.string.settings_cat_advanced,
        iconRes = R.drawable.ic_vakit_widget
    )
}

@Composable
fun SettingsScreen(
    state: VakitUiState,
    onOpenCityPicker: () -> Unit,
    onQuickRefreshLocation: () -> Unit = {},
    onToggleTravelAutoLocation: (Boolean) -> Unit = {},
    onSync30Days: () -> Unit,
    onSyncAnnualCache: () -> Unit,
    onCancelAnnualCache: () -> Unit = {},
    onClearOfficial30DayCache: () -> Unit = {},
    onClearAnnualCache: () -> Unit = {},
    onClearPrayerCache: () -> Unit = {},
    onToggleBackgroundAutoRefresh: (Boolean) -> Unit,
    onToggleShowHomeDaySwitcher: (Boolean) -> Unit = {},
    onPinHomeWidget: () -> Unit,
    onPinHomeWidgetStyle: (com.example.widget.VakitWidgetStyle) -> Unit = { onPinHomeWidget() },
    onToggleElderlyReadingMode: (Boolean) -> Unit,
    onToggleAppBrightness: (Boolean) -> Unit = {},
    onChangeAppBrightnessPercent: (Int) -> Unit = {},
    onPreviewAppBrightnessPercent: (Int?) -> Unit = {},
    onChangeEzanVolumePercent: (Int) -> Unit,
    onPreviewCurrentEzanVolume: () -> Unit,
    onToggleFadeInEzan: (Boolean) -> Unit = {},
    onSelectFadeInDurationSeconds: (Int) -> Unit = {},
    onToggleFadeInImsakOnly: (Boolean) -> Unit = {},
    onPreviewFadeInEzan: () -> Unit = {},
    onTogglePreReminder: (Boolean) -> Unit,
    onSelectPreReminderMinutesAll: (Int) -> Unit,
    onSelectPreReminderModeAll: (AlertMode) -> Unit = {},
    onSelectPreReminderSoundAll: (String, String) -> Unit = { _, _ -> },
    onToggleSinglePrayerPreReminder: (PrayerType, Boolean) -> Unit = { _, _ -> },
    onSetPrayerOnTimeMode: (PrayerType, AlertMode) -> Unit = { _, _ -> },
    onToggleFridayReminder: (Boolean) -> Unit,
    onSelectFridayReminderMinutes: (Int) -> Unit,
    onToggleFridayMuteOgleOnTime: (Boolean) -> Unit = {},
    onSelectFridayReminderMode: (AlertMode) -> Unit = {},
    onSelectFridayReminderSoundId: (String, String) -> Unit = { _, _ -> },
    onToggleFridayAutoSilent: (Boolean) -> Unit,
    onSelectFridayAutoSilentDuration: (Int) -> Unit,
    onToggleAutoSilent: (Boolean) -> Unit,
    onSelectAutoSilentDuration: (Int) -> Unit,
    onRequestDndPolicyAccess: () -> Unit,
    onTestAutoSilentNow: () -> Unit,
    onRestoreRingerNow: () -> Unit,
    onToggleBuiltInPreview: (String) -> Unit,
    onApplyBuiltInToAll: (String, String) -> Unit,
    onConfigurePrayer: (PrayerType) -> Unit,
    onConfigurePrayerWithTab: ((PrayerType, PrayerAlertSheetTab) -> Unit)? = null,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestFullScreenIntentPermission: () -> Unit,
    onRequestLocationPermission: () -> Unit = {},
    onSendTestNotification: () -> Unit,
    onScheduleRealTestAlarm10s: () -> Unit = {},
    onPreviewSilenceScreen: () -> Unit,
    onToggleAlarmAudioStream: (Boolean) -> Unit,
    onToggleUseAlarmClock: (Boolean) -> Unit,
    onToggleFullScreenSilence: (Boolean) -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenAppBatteryDetails: () -> Unit,
    onTogglePauseEzanDuringCall: (Boolean) -> Unit,
    onToggleSilenceEzanOnFlip: (Boolean) -> Unit,
    onToggleSilenceEzanOnVolumeKey: (Boolean) -> Unit,
    onToggleSilenceEzanOnPowerKey: (Boolean) -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAnimationLevel: (AnimationLevel) -> Unit,
    onSelectPerformanceMode: (com.example.model.PerformanceMode) -> Unit = {},
    onSelectLaunchSplashSpeed: (com.example.model.LaunchSplashSpeed) -> Unit = {},
    onSelectLaunchSplashPalette: (com.example.model.LaunchSplashPalette) -> Unit = {},
    onPreviewLaunchSplash: (com.example.ui.branding.mosque_launch.LaunchSplashMode) -> Unit = {},
    onToggleLiveCountdownNotification: (Boolean) -> Unit,
    onSelectLiveNotificationStyle: (LiveNotificationStyle) -> Unit = {},
    onToggleLiveNotificationPromoted: (Boolean) -> Unit = {},
    onToggleLiveNotificationPinToTop: (Boolean) -> Unit = {},
    onToggleLiveNotificationShowCity: (Boolean) -> Unit = {},
    onToggleLiveNotificationShowNextTime: (Boolean) -> Unit = {},
    onToggleLiveNotificationShowQuickActions: (Boolean) -> Unit = {},
    onToggleLiveNotificationShowOnLockScreen: (Boolean) -> Unit = {},
    onOpenLiveUpdateSettings: () -> Unit = {},
    onPinMuteShortcut: () -> Unit = {},
    onToggleMuteToday: () -> Unit,
    onToggleMuteTwoHours: (Boolean) -> Unit = {},
    onToggleSkipNextPrayer: (Boolean) -> Unit = {},
    onUnmuteAllTemporary: () -> Unit = {},
    onSelectFastingViewMode: (FastingViewMode) -> Unit,
    onToggleSahurAlarm: (Boolean) -> Unit,
    onSelectSahurAlarmMinutes: (Int) -> Unit,
    onSelectSahurAlarmSoundId: (String) -> Unit,
    onToggleSpecialDayCards: (Boolean) -> Unit = {},
    onPreviewSpecialDayCard: (com.example.model.ReligiousHoliday) -> Unit = {},
    onResetSeenSpecialDayCards: () -> Unit = {},
    onOpenOemStepSetting: ((com.example.alarm.OemBatteryBrand, com.example.alarm.OemStepActionType, String) -> Unit)? = null,
    onToggleOemStepCompleted: (String, Boolean) -> Unit = { _, _ -> },
    onChangeTemkinOffset: (Int) -> Unit,
    onReopenOnboardingWizard: () -> Unit,
    onResetApp: () -> Unit,
    canSwipeBackFromRoot: Boolean = false,
    rootSwipeBridge: com.example.ui.components.RootSwipeBackBridge? = null,
    onRootSwipeProgressChange: (Float) -> Unit = {},
    onRootSwipeBackCommit: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Saved full backstack of Settings sub-pages (supports nested drilldowns e.g. Device -> Silence)
    var backStackKeys by rememberSaveable { mutableStateOf("") }
    val backStack = remember(backStackKeys) {
        if (backStackKeys.isBlank()) {
            emptyList()
        } else {
            backStackKeys.split(",").mapNotNull { key ->
                SettingsCategory.entries.firstOrNull { it.key == key }
            }
        }
    }
    val hubListState = rememberLazyListState()

    InteractiveSwipeBackStack(
        backStack = backStack,
        onBackStackChange = { updated ->
            backStackKeys = updated.joinToString(",") { it.key }
        },
        canSwipeBackFromRoot = canSwipeBackFromRoot,
        rootSwipeBridge = rootSwipeBridge,
        onRootSwipeProgressChange = onRootSwipeProgressChange,
        onRootSwipeBackCommit = onRootSwipeBackCommit,
        modifier = modifier.fillMaxSize(),
        rootContent = { push ->
            SettingsHubContent(
                state = state,
                listState = hubListState,
                onOpenSubPage = { push(it) },
                onPreviewSilenceScreen = onPreviewSilenceScreen,
                onSendTestNotification = onSendTestNotification,
                onScheduleRealTestAlarm10s = onScheduleRealTestAlarm10s
            )
        },
        pageContent = { page, push, pop ->
            Column(modifier = Modifier.fillMaxSize()) {
                SettingsSubPageTopBar(
                    title = stringResource(page.labelRes),
                    onBack = pop
                )
                when (page) {
                    SettingsCategory.EZAN_SOUND -> SettingsSoundPage(
                        state = state,
                        onChangeEzanVolumePercent = onChangeEzanVolumePercent,
                        onPreviewCurrentEzanVolume = onPreviewCurrentEzanVolume,
                        onToggleFadeInEzan = onToggleFadeInEzan,
                        onSelectFadeInDurationSeconds = onSelectFadeInDurationSeconds,
                        onToggleFadeInImsakOnly = onToggleFadeInImsakOnly,
                        onPreviewFadeInEzan = onPreviewFadeInEzan,
                        onToggleBuiltInPreview = onToggleBuiltInPreview,
                        onToggleFridayReminder = onToggleFridayReminder,
                        onSelectFridayReminderMinutes = onSelectFridayReminderMinutes,
                        onToggleFridayMuteOgleOnTime = onToggleFridayMuteOgleOnTime,
                        onSelectFridayReminderMode = onSelectFridayReminderMode,
                        onSelectFridayReminderSoundId = onSelectFridayReminderSoundId,
                        onToggleFridayAutoSilent = onToggleFridayAutoSilent,
                        onSelectFridayAutoSilentDuration = onSelectFridayAutoSilentDuration,
                        onOpenOnTimeSubPage = { push(SettingsCategory.SOUND_ON_TIME) },
                        onOpenPreReminderSubPage = { push(SettingsCategory.SOUND_PRE_REMINDER) },
                        modifier = Modifier.weight(1f)
                    )

                    SettingsCategory.SOUND_ON_TIME -> SettingsSoundOnTimePage(
                        state = state,
                        onSetPrayerOnTimeMode = onSetPrayerOnTimeMode,
                        onToggleBuiltInPreview = onToggleBuiltInPreview,
                        onApplyBuiltInToAll = onApplyBuiltInToAll,
                        onConfigurePrayer = { prayer, tab ->
                            val handler = onConfigurePrayerWithTab
                            if (handler != null) handler(prayer, tab) else onConfigurePrayer(prayer)
                        },
                        modifier = Modifier.weight(1f)
                    )

                    SettingsCategory.SOUND_PRE_REMINDER -> SettingsSoundPreReminderPage(
                        state = state,
                        onTogglePreReminder = onTogglePreReminder,
                        onSelectPreReminderMinutesAll = onSelectPreReminderMinutesAll,
                        onSelectPreReminderModeAll = onSelectPreReminderModeAll,
                        onSelectPreReminderSoundAll = onSelectPreReminderSoundAll,
                        onToggleBuiltInPreview = onToggleBuiltInPreview,
                        onToggleSinglePrayerPreReminder = onToggleSinglePrayerPreReminder,
                        onConfigurePrayer = { prayer, tab ->
                            val handler = onConfigurePrayerWithTab
                            if (handler != null) handler(prayer, tab) else onConfigurePrayer(prayer)
                        },
                        modifier = Modifier.weight(1f)
                    )

                    SettingsCategory.CUMA_SILENT -> SettingsSpecialDaysPage(
                        state = state,
                        onSelectFastingViewMode = onSelectFastingViewMode,
                        onToggleSahurAlarm = onToggleSahurAlarm,
                        onSelectSahurAlarmMinutes = onSelectSahurAlarmMinutes,
                        onSelectSahurAlarmSoundId = onSelectSahurAlarmSoundId,
                        onToggleBuiltInPreview = onToggleBuiltInPreview,
                        onToggleFridayReminder = onToggleFridayReminder,
                        onSelectFridayReminderMinutes = onSelectFridayReminderMinutes,
                        onToggleSpecialDayCards = onToggleSpecialDayCards,
                        onPreviewSpecialDayCard = onPreviewSpecialDayCard,
                        onResetSeenSpecialDayCards = onResetSeenSpecialDayCards,
                        modifier = Modifier.weight(1f)
                    )

                    SettingsCategory.LOCATION_DATA -> SettingsLocationDataPage(
                        state = state,
                        onOpenCityPicker = onOpenCityPicker,
                        onQuickRefreshLocation = onQuickRefreshLocation,
                        onToggleTravelAutoLocation = onToggleTravelAutoLocation,
                        onSync30Days = onSync30Days,
                        onSyncAnnualCache = onSyncAnnualCache,
                        onCancelAnnualCache = onCancelAnnualCache,
                        onClearOfficial30DayCache = onClearOfficial30DayCache,
                        onClearAnnualCache = onClearAnnualCache,
                        onClearPrayerCache = onClearPrayerCache,
                        onToggleBackgroundAutoRefresh = onToggleBackgroundAutoRefresh,
                        modifier = Modifier.weight(1f)
                    )

                    SettingsCategory.APPEARANCE -> SettingsAppearancePage(
                        state = state,
                        onSelectThemeMode = onSelectThemeMode,
                        onToggleElderlyReadingMode = onToggleElderlyReadingMode,
                        onToggleAppBrightness = onToggleAppBrightness,
                        onChangeAppBrightnessPercent = onChangeAppBrightnessPercent,
                        onPreviewAppBrightnessPercent = onPreviewAppBrightnessPercent,
                        onToggleShowHomeDaySwitcher = onToggleShowHomeDaySwitcher,
                        onSelectAnimationLevel = onSelectAnimationLevel,
                        onSelectPerformanceMode = onSelectPerformanceMode,
                        onSelectLaunchSplashSpeed = onSelectLaunchSplashSpeed,
                        onSelectLaunchSplashPalette = onSelectLaunchSplashPalette,
                        onPreviewLaunchSplash = onPreviewLaunchSplash,
                        modifier = Modifier.weight(1f)
                    )

                    SettingsCategory.BATTERY_DEVICE -> SettingsDevicePage(
                        state = state,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onRequestExactAlarmPermission = onRequestExactAlarmPermission,
                        onRequestFullScreenIntentPermission = onRequestFullScreenIntentPermission,
                        onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
                        onOpenAppBatteryDetails = onOpenAppBatteryDetails,
                        onRequestDndPolicyAccess = onRequestDndPolicyAccess,
                        onRequestLocationPermission = onRequestLocationPermission,
                        onOpenLiveUpdateSettings = onOpenLiveUpdateSettings,
                        onToggleUseAlarmClock = onToggleUseAlarmClock,
                        onToggleAlarmAudioStream = onToggleAlarmAudioStream,
                        onOpenSilenceOptions = { push(SettingsCategory.SILENCE_OPTIONS) },
                        onSync30Days = onSync30Days,
                        onOpenSoundSettings = { push(SettingsCategory.EZAN_SOUND) },
                        onSendTestNotification = onSendTestNotification,
                        onOpenOemStepSetting = onOpenOemStepSetting,
                        onToggleOemStepCompleted = onToggleOemStepCompleted,
                        modifier = Modifier.weight(1f)
                    )

                    SettingsCategory.LIVE_NOTIFICATION -> SettingsLiveNotificationPage(
                        state = state,
                        onToggleLiveCountdownNotification = onToggleLiveCountdownNotification,
                        onSelectLiveNotificationStyle = onSelectLiveNotificationStyle,
                        onToggleLiveNotificationPromoted = onToggleLiveNotificationPromoted,
                        onToggleLiveNotificationPinToTop = onToggleLiveNotificationPinToTop,
                        onToggleLiveNotificationShowCity = onToggleLiveNotificationShowCity,
                        onToggleLiveNotificationShowNextTime = onToggleLiveNotificationShowNextTime,
                        onToggleLiveNotificationShowQuickActions = onToggleLiveNotificationShowQuickActions,
                        onToggleLiveNotificationShowOnLockScreen = onToggleLiveNotificationShowOnLockScreen,
                        onOpenLiveUpdateSettings = onOpenLiveUpdateSettings,
                        onPinMuteShortcut = onPinMuteShortcut,
                        modifier = Modifier.weight(1f)
                    )

                    SettingsCategory.SILENCE_OPTIONS -> SettingsSilenceOptionsPage(
                        state = state,
                        onToggleMuteToday = onToggleMuteToday,
                        onToggleMuteTwoHours = onToggleMuteTwoHours,
                        onToggleSkipNextPrayer = onToggleSkipNextPrayer,
                        onUnmuteAllTemporary = onUnmuteAllTemporary,
                        onToggleFullScreenSilence = onToggleFullScreenSilence,
                        onRequestFullScreenIntentPermission = onRequestFullScreenIntentPermission,
                        onToggleAlarmAudioStream = onToggleAlarmAudioStream,
                        onToggleSilenceEzanOnFlip = onToggleSilenceEzanOnFlip,
                        onToggleSilenceEzanOnVolumeKey = onToggleSilenceEzanOnVolumeKey,
                        onToggleSilenceEzanOnPowerKey = onToggleSilenceEzanOnPowerKey,
                        onTogglePauseEzanDuringCall = onTogglePauseEzanDuringCall,
                        onToggleAutoSilent = onToggleAutoSilent,
                        onSelectAutoSilentDuration = onSelectAutoSilentDuration,
                        onToggleFridayAutoSilent = onToggleFridayAutoSilent,
                        onSelectFridayAutoSilentDuration = onSelectFridayAutoSilentDuration,
                        onToggleFridayMuteOgleOnTime = onToggleFridayMuteOgleOnTime,
                        onRequestDndPolicyAccess = onRequestDndPolicyAccess,
                        onTestAutoSilentNow = onTestAutoSilentNow,
                        onRestoreRingerNow = onRestoreRingerNow,
                        modifier = Modifier.weight(1f)
                    )

                    SettingsCategory.ADVANCED -> SettingsAdvancedPage(
                        state = state,
                        onPinHomeWidget = onPinHomeWidget,
                        onPinHomeWidgetStyle = onPinHomeWidgetStyle,
                        onChangeTemkinOffset = onChangeTemkinOffset,
                        onReopenOnboardingWizard = onReopenOnboardingWizard,
                        onResetApp = onResetApp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    )
}

@Composable
private fun SettingsHubContent(
    state: VakitUiState,
    listState: LazyListState,
    onOpenSubPage: (SettingsCategory) -> Unit,
    onPreviewSilenceScreen: () -> Unit,
    onSendTestNotification: () -> Unit,
    onScheduleRealTestAlarm10s: () -> Unit
) {
    val green = vakitSuccessGreen()
    val prefs = state.preferences

    val ogleSoundId = prefs.alertConfigs[PrayerType.OGLE]?.soundId
    val activeSoundTitle = remember(ogleSoundId) {
        BuiltInSounds.findById(ogleSoundId).title.substringBefore(" ")
    }
    val themeSummary = prefs.themeMode.label
    val specialSummary = remember(
        prefs.sahurAlarmEnabled,
        prefs.fridayReminderEnabled
    ) {
        buildList {
            if (prefs.sahurAlarmEnabled) add("Sahur")
            if (prefs.fridayReminderEnabled) add("Cuma")
        }.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Standart"
    }
    val silenceSummary = remember(
        state.activeMuteBadgeLabel,
        prefs.autoSilentEnabled,
        prefs.fridayAutoSilentEnabled
    ) {
        state.activeMuteBadgeLabel ?: when {
            prefs.autoSilentEnabled && prefs.fridayAutoSilentEnabled -> "Otomatik"
            prefs.autoSilentEnabled -> "Namazda sessiz"
            prefs.fridayAutoSilentEnabled -> "Cuma sessiz"
            else -> "Standart"
        }
    }
    val silenceTrailingColor = if (state.hasAnyTemporaryMute) VakitBrandColors.CoralEnd else null

    val healthReport = remember(
        state.hasNotificationPermission,
        state.canScheduleExactAlarms,
        state.canUseFullScreenIntent,
        state.hasDndPolicyAccess,
        state.isIgnoringBatteryOptimizations,
        state.deviceRingerMode,
        state.isDeviceDndActive,
        state.isAlarmChannelBlocked,
        state.isAlarmVolumeZero,
        state.isPowerSaveModeActive,
        state.oemBatteryProfile,
        state.cachedOfflineDaysCount,
        state.todayIso,
        prefs
    ) {
        EzanHealthChecker.evaluate(state)
    }
    val healthReady = healthReport.status == EzanHealthStatus.READY
    val healthBadgeText = when (healthReport.status) {
        EzanHealthStatus.READY -> "Hazır"
        EzanHealthStatus.ATTENTION -> "${healthReport.issueItems.size} uyarı"
        EzanHealthStatus.CRITICAL -> "${healthReport.criticalCount} kritik"
    }
    val healthBadgeColor = when (healthReport.status) {
        EzanHealthStatus.READY -> green
        EzanHealthStatus.ATTENTION -> MaterialTheme.colorScheme.tertiary
        EzanHealthStatus.CRITICAL -> MaterialTheme.colorScheme.error
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_list"),
        contentPadding = PaddingValues(
            horizontal = SettingsGrid.ScreenHorizontal,
            vertical = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsGrid.GroupSpacing)
    ) {
        // Clean Apple/Pixel Settings Title (zero redundant chips)
        item(key = "hub_title") {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, top = 2.dp)
            )
        }

        // Unified Categorized Settings Drill-Down (all categories together cleanly)
        item(key = "hub_categories") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Ayarlar")
                SettingsGroupCard {
                    SettingsNavRow(
                        iconRes = SettingsCategory.LOCATION_DATA.iconRes,
                        title = stringResource(SettingsCategory.LOCATION_DATA.labelRes),
                        trailingValue = buildString {
                            append(state.selectedCity.province)
                            if (prefs.travelAutoLocationEnabled) {
                                append(" · Seyahat")
                            }
                        },
                        onClick = { onOpenSubPage(SettingsCategory.LOCATION_DATA) },
                        testTag = "settings_tab_${SettingsCategory.LOCATION_DATA.key}"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsNavRow(
                        iconRes = SettingsCategory.APPEARANCE.iconRes,
                        title = stringResource(SettingsCategory.APPEARANCE.labelRes),
                        trailingValue = buildString {
                            append(themeSummary)
                            if (prefs.appBrightnessEnabled) {
                                append(" · ")
                                append(if (prefs.appBrightnessPercent >= 100) "Maks" else "%${prefs.appBrightnessPercent}")
                            }
                        },
                        onClick = { onOpenSubPage(SettingsCategory.APPEARANCE) },
                        testTag = "settings_tab_${SettingsCategory.APPEARANCE.key}"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsNavRow(
                        iconRes = SettingsCategory.EZAN_SOUND.iconRes,
                        title = stringResource(SettingsCategory.EZAN_SOUND.labelRes),
                        trailingValue = activeSoundTitle,
                        onClick = { onOpenSubPage(SettingsCategory.EZAN_SOUND) },
                        testTag = "settings_tab_${SettingsCategory.EZAN_SOUND.key}"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsNavRow(
                        iconRes = SettingsCategory.SILENCE_OPTIONS.iconRes,
                        title = stringResource(SettingsCategory.SILENCE_OPTIONS.labelRes),
                        trailingValue = silenceSummary,
                        trailingValueColor = silenceTrailingColor,
                        onClick = { onOpenSubPage(SettingsCategory.SILENCE_OPTIONS) },
                        testTag = "settings_tab_${SettingsCategory.SILENCE_OPTIONS.key}"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsNavRow(
                        iconRes = SettingsCategory.LIVE_NOTIFICATION.iconRes,
                        title = stringResource(SettingsCategory.LIVE_NOTIFICATION.labelRes),
                        trailingValue = if (prefs.liveCountdownNotificationEnabled) {
                            prefs.liveNotificationStyle.label
                        } else {
                            "Kapalı"
                        },
                        onClick = { onOpenSubPage(SettingsCategory.LIVE_NOTIFICATION) },
                        testTag = "settings_tab_${SettingsCategory.LIVE_NOTIFICATION.key}"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsNavRow(
                        iconRes = SettingsCategory.CUMA_SILENT.iconRes,
                        title = stringResource(SettingsCategory.CUMA_SILENT.labelRes),
                        trailingValue = specialSummary,
                        onClick = { onOpenSubPage(SettingsCategory.CUMA_SILENT) },
                        testTag = "settings_tab_${SettingsCategory.CUMA_SILENT.key}"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsNavRow(
                        iconRes = SettingsCategory.BATTERY_DEVICE.iconRes,
                        title = stringResource(SettingsCategory.BATTERY_DEVICE.labelRes),
                        trailingValue = healthBadgeText,
                        trailingValueColor = healthBadgeColor,
                        showAttentionDot = !healthReady,
                        onClick = { onOpenSubPage(SettingsCategory.BATTERY_DEVICE) },
                        testTag = "settings_tab_${SettingsCategory.BATTERY_DEVICE.key}"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsNavRow(
                        iconRes = SettingsCategory.ADVANCED.iconRes,
                        title = stringResource(SettingsCategory.ADVANCED.labelRes),
                        trailingValue = if (prefs.temkinOffsetMinutes != 0) {
                            val sign = if (prefs.temkinOffsetMinutes > 0) "+" else ""
                            "Temkin ${sign}${prefs.temkinOffsetMinutes} dk"
                        } else {
                            "Widget · Temkin"
                        },
                        onClick = { onOpenSubPage(SettingsCategory.ADVANCED) },
                        testTag = "settings_tab_${SettingsCategory.ADVANCED.key}"
                    )
                }
            }
        }

        // Group 3: Quick Test Actions
        item(key = "hub_quick_tests") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSectionHeader("Hızlı Test")
                SettingsGroupCard {
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_bell_off,
                        title = "Sustur Ekranını Dene",
                        onClick = onPreviewSilenceScreen,
                        testTag = "preview_silence_screen_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_bell,
                        title = "Test Bildirimi Gönder",
                        onClick = onSendTestNotification,
                        testTag = "send_test_notification_button"
                    )
                    SettingsDivider(insetToText = true)
                    SettingsActionRow(
                        iconRes = R.drawable.ic_vakit_alarm,
                        title = "10 sn Sonra Gerçek Alarmı Test Et",
                        subtitle = "Ekranı kilitleyip veya başka uygulamaya geçip test edin",
                        onClick = onScheduleRealTestAlarm10s,
                        testTag = "schedule_real_test_alarm_button"
                    )
                }
            }
        }

        item(key = "hub_bottom_spacer") {
            SettingsFooterSpacer()
        }
    }
}
