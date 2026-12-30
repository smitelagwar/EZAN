package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.audio.EzanAudioFocusPlayer
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.ThemeMode
import com.example.ui.VakitViewModel
import com.example.ui.components.ActivePlaybackSilenceOverlay
import com.example.ui.components.CityPickerSheet
import com.example.ui.components.PrayerAlertSheet
import com.example.ui.components.VakitBrandColors
import com.example.ui.components.VakitFastSplashOverlay
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.screens.ImsakiyeScreen
import com.example.ui.screens.OnboardingWizardScreen
import com.example.ui.screens.QiblaScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VakitlerScreen
import com.example.ui.theme.VakitTheme

private enum class VakitDestination(
    val route: String,
    val labelRes: Int,
    @DrawableRes val iconRes: Int
) {
    VAKITLER("vakitler", R.string.nav_prayers, R.drawable.ic_vakit_nav_prayers),
    IMSAKIYE("imsakiye", R.string.nav_imsakiye, R.drawable.ic_vakit_nav_calendar),
    QIBLA("qibla", R.string.nav_qibla, R.drawable.ic_vakit_nav_qibla),
    SETTINGS("settings", R.string.nav_settings, R.drawable.ic_vakit_nav_settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: VakitViewModel = viewModel(
                factory = VakitViewModel.Factory(application)
            )
            VakitAppRoot(viewModel = viewModel)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) &&
            com.example.audio.EzanAudioFocusPlayer.handleForegroundVolumeKeyPress()
        ) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
private fun VakitAppRoot(viewModel: VakitViewModel) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activePlayback by EzanAudioFocusPlayer.activePlayback.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    var showCityPicker by remember { mutableStateOf(false) }
    var editingPrayerType by remember { mutableStateOf<PrayerType?>(null) }
    var showReturningFastSplash by rememberSaveable { mutableStateOf(true) }
    var splashReplayNonce by remember { mutableIntStateOf(0) }
    var wasBackgrounded by remember { mutableStateOf(false) }
    var suppressNextResumeSplash by remember { mutableStateOf(false) }

    val isNightPeriod = state.countdown.currentPeriod == PrayerType.YATSI ||
        state.countdown.currentPeriod == PrayerType.IMSAK
    val darkTheme = when (state.preferences.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.DYNAMIC -> isSystemInDarkTheme() || isNightPeriod
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.setAppInForeground(true)
        if (wasBackgrounded) {
            wasBackgrounded = false
            if (!suppressNextResumeSplash &&
                state.isPreferencesLoaded &&
                state.preferences.hasCompletedSetup &&
                !state.isReplayingOnboarding &&
                state.preferences.animationLevel.allowsMotion
            ) {
                splashReplayNonce += 1
                showReturningFastSplash = true
            }
            suppressNextResumeSplash = false
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.setAppInForeground(false)
        wasBackgrounded = true
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshDeviceCompatibility()
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshDeviceCompatibility()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.detectLocationAndOpenDistricts()
        }
    }

    fun requestNotifications() {
        suppressNextResumeSplash = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun requestExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            suppressNextResumeSplash = true
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun requestDndPolicyAccessSettings() {
        suppressNextResumeSplash = true
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        runCatching { context.startActivity(intent) }
    }

    VakitTheme(
        darkTheme = darkTheme,
        elderlyReadingMode = state.preferences.elderlyReadingMode,
        animationLevel = state.preferences.animationLevel
    ) {
        if (!state.isPreferencesLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (darkTheme) VakitBrandColors.GunInk else VakitBrandColors.GunPaper)
            )
            return@VakitTheme
        }

        // First-launch Android OOBE 5-step wizard (or replayed from Settings)
        if (!state.preferences.hasCompletedSetup || state.isReplayingOnboarding) {
            LaunchedEffect(Unit) {
                showReturningFastSplash = false
            }
            OnboardingWizardScreen(
                state = state,
                isReplayMode = state.isReplayingOnboarding,
                onDismissReplay = { viewModel.dismissReplayOnboarding() },
                onSearchQueryChange = { viewModel.updatePlaceSearchQuery(it) },
                onSelectProvince = { viewModel.selectProvinceForDistricts(it) },
                onSelectDistrict = { viewModel.selectDistrictForLocalities(it) },
                onConfirmLocality = { locality ->
                    viewModel.selectLocalityDuringOnboarding(locality)
                },
                onConfirmPlaceResult = { place ->
                    viewModel.selectPlaceDuringOnboarding(place)
                },
                onBackToProvinces = { viewModel.clearSelectedProvinceInPicker() },
                onBackToDistricts = { viewModel.clearSelectedDistrictInPicker() },
                onResetSelectedLocation = { viewModel.resetOnboardingLocationConfirmed() },
                onRequestGpsHelp = {
                    suppressNextResumeSplash = true
                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                },
                onToggleBuiltInPreview = { viewModel.toggleBuiltInPreview(it) },
                onApplyBuiltInToAll = { id, title -> viewModel.applyBuiltInSoundToAll(id, title) },
                onChangeEzanVolumePercent = { viewModel.setEzanVolumePercent(it) },
                onSelectPreReminderMinutesAll = { viewModel.applyPreReminderMinutesToAll(it) },
                onTogglePreReminder = { viewModel.setPreReminderEnabled(it) },
                onToggleAutoSilent = { enabled ->
                    if (enabled && !state.hasDndPolicyAccess) {
                        viewModel.setAutoSilentEnabled(true)
                        requestDndPolicyAccessSettings()
                    } else {
                        viewModel.setAutoSilentEnabled(enabled)
                    }
                },
                onRequestNotificationPermission = { requestNotifications() },
                onRequestExactAlarmPermission = { requestExactAlarmSettings() },
                onToggleUseAlarmClock = { viewModel.setUseAlarmClockForPrayers(it) },
                onOpenBatteryOptimizationSettings = {
                    suppressNextResumeSplash = true
                    com.example.alarm.BatteryHealthHelper.openBatteryOptimizationSettings(context)
                },
                onSelectThemeMode = { viewModel.setThemeMode(it) },
                onToggleElderlyReadingMode = { viewModel.setElderlyReadingMode(it) },
                onCompleteSetup = { viewModel.completeOnboardingWizard() }
            )
            return@VakitTheme
        }

        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route ?: VakitDestination.VAKITLER.route

        val navigateTo: (VakitDestination) -> Unit = { dest ->
            if (dest.route != VakitDestination.SETTINGS.route) {
                viewModel.stopAudioPreview()
            }
            navController.navigate(dest.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavRail) {
                        val navAccent = vakitSuccessGreen()
                        Column {
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                tonalElevation = 0.dp
                            ) {
                                VakitDestination.entries.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTo(dest) },
                                        icon = {
                                            Icon(
                                                painter = painterResource(dest.iconRes),
                                                contentDescription = stringResource(dest.labelRes),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(dest.labelRes),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                                ),
                                                maxLines = 1
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = navAccent,
                                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                            indicatorColor = navAccent.copy(alpha = 0.14f),
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        val navAccent = vakitSuccessGreen()
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            VakitDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest) },
                                    icon = {
                                        Icon(
                                            painter = painterResource(dest.iconRes),
                                            contentDescription = stringResource(dest.labelRes),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                            )
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = navAccent,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        indicatorColor = navAccent.copy(alpha = 0.14f),
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    val navAnimLevel = state.preferences.animationLevel
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = VakitDestination.VAKITLER.route,
                            enterTransition = {
                                if (navAnimLevel.allowsMotion) fadeIn(tween(navAnimLevel.duration(180, 90)))
                                else EnterTransition.None
                            },
                            exitTransition = {
                                if (navAnimLevel.allowsMotion) fadeOut(tween(navAnimLevel.duration(140, 70)))
                                else ExitTransition.None
                            },
                            popEnterTransition = {
                                if (navAnimLevel.allowsMotion) fadeIn(tween(navAnimLevel.duration(180, 90)))
                                else EnterTransition.None
                            },
                            popExitTransition = {
                                if (navAnimLevel.allowsMotion) fadeOut(tween(navAnimLevel.duration(140, 70)))
                                else ExitTransition.None
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 960.dp)
                        ) {
                            composable(VakitDestination.VAKITLER.route) {
                                VakitlerScreen(
                                    state = state,
                                    onOpenCityPicker = {
                                        viewModel.clearSelectedProvinceInPicker()
                                        showCityPicker = true
                                    },
                                    onSyncNow = { viewModel.syncDiyanet30Days(userInitiated = true) },
                                    onCycleAlertMode = { viewModel.cyclePrayerAlertMode(it) },
                                    onConfigurePrayer = { editingPrayerType = it },
                                    onToggleMuteToday = { viewModel.toggleMuteToday() },
                                    onToggleFastingQuickView = { viewModel.toggleFastingQuickView() }
                                )
                            }
                            composable(VakitDestination.IMSAKIYE.route) {
                                ImsakiyeScreen(
                                    state = state,
                                    onShiftMonth = { viewModel.shiftImsakiyeMonth(it) },
                                    onSyncMonth = { viewModel.syncCurrentImsakiyeMonth() }
                                )
                            }
                            composable(VakitDestination.QIBLA.route) {
                                QiblaScreen(
                                    city = state.selectedCity,
                                    compassFlow = viewModel.observeCompass()
                                )
                            }
                            composable(VakitDestination.SETTINGS.route) {
                                SettingsScreen(
                                    state = state,
                                    onOpenCityPicker = {
                                        viewModel.clearSelectedProvinceInPicker()
                                        showCityPicker = true
                                    },
                                    onSync30Days = { viewModel.syncDiyanet30Days(userInitiated = true) },
                                    onSyncAnnualCache = { viewModel.syncAnnualDiyanetCache() },
                                    onToggleBackgroundAutoRefresh = { viewModel.setBackgroundAutoRefreshEnabled(it) },
                                    onPinHomeWidget = { viewModel.requestPinHomeWidget() },
                                    onToggleElderlyReadingMode = { viewModel.setElderlyReadingMode(it) },
                                    onChangeEzanVolumePercent = { viewModel.setEzanVolumePercent(it) },
                                    onPreviewCurrentEzanVolume = { viewModel.previewCurrentEzanVolume() },
                                    onTogglePreReminder = { viewModel.setPreReminderEnabled(it) },
                                    onSelectPreReminderMinutesAll = { viewModel.applyPreReminderMinutesToAll(it) },
                                    onToggleFridayReminder = { viewModel.setFridayReminderEnabled(it) },
                                    onSelectFridayReminderMinutes = { viewModel.setFridayReminderMinutes(it) },
                                    onToggleFridayAutoSilent = { enabled ->
                                        if (enabled && !state.hasDndPolicyAccess) {
                                            viewModel.setFridayAutoSilentEnabled(true)
                                            requestDndPolicyAccessSettings()
                                        } else {
                                            viewModel.setFridayAutoSilentEnabled(enabled)
                                        }
                                    },
                                    onSelectFridayAutoSilentDuration = { viewModel.setFridayAutoSilentDurationMinutes(it) },
                                    onToggleAutoSilent = { enabled ->
                                        if (enabled && !state.hasDndPolicyAccess) {
                                            viewModel.setAutoSilentEnabled(true)
                                            requestDndPolicyAccessSettings()
                                        } else {
                                            viewModel.setAutoSilentEnabled(enabled)
                                        }
                                    },
                                    onSelectAutoSilentDuration = { viewModel.setAutoSilentDurationMinutes(it) },
                                    onRequestDndPolicyAccess = { requestDndPolicyAccessSettings() },
                                    onTestAutoSilentNow = { viewModel.triggerAutoSilentNowForTest() },
                                    onRestoreRingerNow = { viewModel.restorePhoneRingerNow() },
                                    onToggleBuiltInPreview = { viewModel.toggleBuiltInPreview(it) },
                                    onApplyBuiltInToAll = { id, title -> viewModel.applyBuiltInSoundToAll(id, title) },
                                    onConfigurePrayer = { editingPrayerType = it },
                                    onRequestNotificationPermission = { requestNotifications() },
                                    onRequestExactAlarmPermission = { requestExactAlarmSettings() },
                                    onRequestFullScreenIntentPermission = {
                                        suppressNextResumeSplash = true
                                        com.example.alarm.AlertPresentationPolicy.openFullScreenIntentSettings(context)
                                    },
                                    onSendTestNotification = {
                                        if (!state.hasNotificationPermission) {
                                            requestNotifications()
                                        } else {
                                            viewModel.sendTestNotification()
                                        }
                                    },
                                    onPreviewSilenceScreen = { viewModel.previewSilenceScreen() },
                                    onToggleAlarmAudioStream = { viewModel.setUseAlarmAudioStream(it) },
                                    onToggleUseAlarmClock = { viewModel.setUseAlarmClockForPrayers(it) },
                                    onToggleFullScreenSilence = { enabled ->
                                        viewModel.setFullScreenSilenceEnabled(enabled)
                                        if (enabled && !state.canUseFullScreenIntent) {
                                            suppressNextResumeSplash = true
                                            com.example.alarm.AlertPresentationPolicy.openFullScreenIntentSettings(context)
                                        }
                                    },
                                    onOpenBatteryOptimizationSettings = {
                                        suppressNextResumeSplash = true
                                        com.example.alarm.BatteryHealthHelper.openBatteryOptimizationSettings(context)
                                    },
                                    onOpenAppBatteryDetails = {
                                        suppressNextResumeSplash = true
                                        com.example.alarm.BatteryHealthHelper.openAppDetailsSettings(context)
                                    },
                                    onTogglePauseEzanDuringCall = { viewModel.setPauseEzanDuringCall(it) },
                                    onToggleSilenceEzanOnFlip = { viewModel.setSilenceEzanOnFlip(it) },
                                    onToggleSilenceEzanOnVolumeKey = { viewModel.setSilenceEzanOnVolumeKey(it) },
                                    onSelectThemeMode = { viewModel.setThemeMode(it) },
                                    onSelectAnimationLevel = { viewModel.setAnimationLevel(it) },
                                    onToggleLiveCountdownNotification = { enabled ->
                                        if (enabled && !state.hasNotificationPermission) {
                                            viewModel.setLiveCountdownNotificationEnabled(true)
                                            requestNotifications()
                                        } else {
                                            viewModel.setLiveCountdownNotificationEnabled(enabled)
                                        }
                                    },
                                    onToggleMuteToday = { viewModel.toggleMuteToday() },
                                    onSelectFastingViewMode = { viewModel.setFastingViewMode(it) },
                                    onToggleSahurAlarm = { enabled ->
                                        if (enabled && !state.hasNotificationPermission) {
                                            viewModel.setSahurAlarmEnabled(true)
                                            requestNotifications()
                                        } else {
                                            viewModel.setSahurAlarmEnabled(enabled)
                                        }
                                    },
                                    onSelectSahurAlarmMinutes = { viewModel.setSahurAlarmMinutesBeforeImsak(it) },
                                    onSelectSahurAlarmSoundId = { viewModel.setSahurAlarmSoundId(it) },
                                    onChangeTemkinOffset = { viewModel.setTemkinOffset(it) },
                                    onReopenOnboardingWizard = { viewModel.reopenOnboardingWizard() },
                                    onResetApp = {
                                        navController.navigate(VakitDestination.VAKITLER.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                inclusive = false
                                            }
                                            launchSingleTop = true
                                        }
                                        viewModel.resetAppToFreshInstall()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (showCityPicker) {
                CityPickerSheet(
                    selectedCity = state.selectedCity,
                    pickerProvince = state.pickerProvince,
                    pickerDistrict = state.pickerDistrict,
                    pickerDistricts = state.pickerDistricts,
                    pickerLocalities = state.pickerLocalities,
                    searchQuery = state.placeSearchQuery,
                    searchResults = state.placeSearchResults,
                    isSearchingPlaces = state.isSearchingPlaces,
                    isLoadingDistricts = state.isLoadingDistricts,
                    isLoadingLocalities = state.isLoadingLocalities,
                    isSavingLocation = state.isSavingLocation,
                    isDetectingLocation = state.isDetectingLocation,
                    onSearchQueryChange = { viewModel.updatePlaceSearchQuery(it) },
                    onSelectProvince = { viewModel.selectProvinceForDistricts(it) },
                    onSelectDistrict = { viewModel.selectDistrictForLocalities(it) },
                    onConfirmLocality = { locality ->
                        viewModel.confirmLocalitySelection(locality) {
                            showCityPicker = false
                        }
                    },
                    onBackToProvinces = { viewModel.clearSelectedProvinceInPicker() },
                    onBackToDistricts = { viewModel.clearSelectedDistrictInPicker() },
                    onConfirmPlaceResult = { place ->
                        viewModel.confirmPlaceSearchResult(place) {
                            showCityPicker = false
                        }
                    },
                    onRequestLocation = {
                        suppressNextResumeSplash = true
                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    },
                    onDismiss = {
                        viewModel.clearSelectedProvinceInPicker()
                        showCityPicker = false
                    }
                )
            }

            val prayerToEdit = editingPrayerType
            if (prayerToEdit != null) {
                val cfg = state.preferences.alertConfigs[prayerToEdit] ?: PrayerAlertConfig(prayerToEdit)
                PrayerAlertSheet(
                    initialConfig = cfg,
                    prayerTimeDisplay = state.todayTimes.timeFor(prayerToEdit),
                    playingSoundId = state.playingSoundId,
                    onToggleBuiltInPreview = { viewModel.toggleBuiltInPreview(it) },
                    onSave = { updated ->
                        viewModel.stopAudioPreview()
                        viewModel.updatePrayerAlert(updated)
                    },
                    onDismiss = {
                        viewModel.stopAudioPreview()
                        editingPrayerType = null
                    }
                )
            }
            ActivePlaybackSilenceOverlay(
                activePlayback = activePlayback,
                onSilence = { viewModel.silenceActivePlayback() }
            )
            if (showReturningFastSplash && state.preferences.animationLevel.allowsMotion) {
                key(splashReplayNonce) {
                    VakitFastSplashOverlay(
                        darkTheme = darkTheme,
                        onFinished = { showReturningFastSplash = false }
                    )
                }
            } else if (showReturningFastSplash) {
                LaunchedEffect(Unit) {
                    showReturningFastSplash = false
                }
            }
        }
    }
}
