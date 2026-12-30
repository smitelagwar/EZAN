package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.ThemeMode
import com.example.ui.VakitViewModel
import com.example.ui.components.CityPickerSheet
import com.example.ui.components.PrayerAlertSheet
import com.example.ui.components.VakitBrandColors
import com.example.ui.components.VakitFastSplashOverlay
import com.example.ui.screens.ImsakiyeScreen
import com.example.ui.screens.OnboardingWizardScreen
import com.example.ui.screens.QiblaScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VakitlerScreen
import com.example.ui.theme.VakitTheme

private enum class VakitDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    VAKITLER("vakitler", R.string.nav_prayers, Icons.Rounded.Mosque, Icons.Outlined.Mosque),
    IMSAKIYE("imsakiye", R.string.nav_imsakiye, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    QIBLA("qibla", R.string.nav_qibla, Icons.Rounded.Explore, Icons.Outlined.Explore),
    SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune)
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
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    var showCityPicker by remember { mutableStateOf(false) }
    var editingPrayerType by remember { mutableStateOf<PrayerType?>(null) }
    var ringtoneTargetPrayer by remember { mutableStateOf<PrayerType?>(null) }
    var audioFileTargetPrayer by remember { mutableStateOf<PrayerType?>(null) }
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
                !state.isReplayingOnboarding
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

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            viewModel.applySystemRingtone(pickedUri, ringtoneTargetPrayer)
        }
        ringtoneTargetPrayer = null
    }

    val audioFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        if (pickedUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.applyCustomAudioFile(pickedUri, audioFileTargetPrayer)
        }
        audioFileTargetPrayer = null
    }

    fun launchSystemRingtonePicker(target: PrayerType?) {
        suppressNextResumeSplash = true
        ringtoneTargetPrayer = target
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, context.getString(R.string.pick_system_ringtone))
        }
        runCatching { ringtonePickerLauncher.launch(intent) }
    }

    fun launchAudioFilePicker(target: PrayerType?) {
        suppressNextResumeSplash = true
        audioFileTargetPrayer = target
        runCatching {
            audioFilePickerLauncher.launch(arrayOf("audio/*"))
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
        elderlyReadingMode = state.preferences.elderlyReadingMode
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
                onToggleCustomPreview = { viewModel.toggleCustomAudioPreview(it) },
                onApplyBuiltInToAll = { id, title -> viewModel.applyBuiltInSoundToAll(id, title) },
                onPickAudioFileForAll = { launchAudioFilePicker(null) },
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
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            tonalElevation = 2.dp
                        ) {
                            VakitDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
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
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = VakitDestination.VAKITLER.route,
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
                                    onConfigurePrayer = { editingPrayerType = it }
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
                                    onToggleCustomPreview = { viewModel.toggleCustomAudioPreview(it) },
                                    onApplyBuiltInToAll = { id, title -> viewModel.applyBuiltInSoundToAll(id, title) },
                                    onPickAudioFileForAll = { launchAudioFilePicker(null) },
                                    onPickSystemRingtoneForAll = { launchSystemRingtonePicker(null) },
                                    onResetCustomAudioToDefaultMakam = { viewModel.resetCustomAudioToDefaultMakam() },
                                    onConfigurePrayer = { editingPrayerType = it },
                                    onRequestNotificationPermission = { requestNotifications() },
                                    onRequestExactAlarmPermission = { requestExactAlarmSettings() },
                                    onSendTestNotification = {
                                        if (!state.hasNotificationPermission) {
                                            requestNotifications()
                                        } else {
                                            viewModel.sendTestNotification()
                                        }
                                    },
                                    onToggleAlarmAudioStream = { viewModel.setUseAlarmAudioStream(it) },
                                    onToggleUseAlarmClock = { viewModel.setUseAlarmClockForPrayers(it) },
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
                    onToggleCustomPreview = { viewModel.toggleCustomAudioPreview(it) },
                    onPickAudioFile = { launchAudioFilePicker(prayerToEdit) },
                    onPickSystemRingtone = { launchSystemRingtonePicker(prayerToEdit) },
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
            if (showReturningFastSplash) {
                key(splashReplayNonce) {
                    VakitFastSplashOverlay(
                        darkTheme = darkTheme,
                        onFinished = { showReturningFastSplash = false }
                    )
                }
            }
        }
    }
}
