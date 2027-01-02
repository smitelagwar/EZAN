package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.example.ui.branding.logo_morph.PathMorphEngine
import com.example.ui.branding.mosque_launch.LaunchSplashMode
import com.example.ui.branding.mosque_launch.MosqueToLogoLaunchOverlay
import com.example.ui.components.ActivePlaybackSilenceOverlay
import com.example.ui.components.CityPickerSheet
import com.example.ui.components.FluidNavItem
import com.example.ui.components.PrayerAlertSheet
import com.example.ui.components.PrayerAlertSheetTab
import com.example.ui.components.VakitBrandColors
import com.example.ui.components.VakitFluidBottomNavBar
import com.example.ui.components.VakitMotionEase
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.screens.ImsakiyeScreen
import com.example.ui.screens.OnboardingWizardScreen
import com.example.ui.screens.QiblaScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VakitlerScreen
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.shortcuts.AppShortcutManager
import com.example.ui.theme.VakitTheme
import com.example.ui.util.AppBrightnessController
import com.example.ui.util.LocalAppBrightnessOverride
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    private val _shortcutActionFlow = MutableStateFlow<String?>(null)
    private val shortcutActionFlow: StateFlow<String?> = _shortcutActionFlow.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppBrightnessController.applyCachedToWindow(this, window, force = true)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            dispatchShortcutIntent(intent)
        }
        setContent {
            val viewModel: VakitViewModel = viewModel(
                factory = VakitViewModel.Factory(application)
            )
            VakitAppRoot(
                viewModel = viewModel,
                shortcutActionFlow = shortcutActionFlow,
                onConsumeShortcutAction = { _shortcutActionFlow.value = null }
            )
        }
    }

    override fun onStart() {
        super.onStart()
        com.example.alarm.AlertPresentationPolicy.isAppInForeground = true
    }

    override fun onStop() {
        com.example.alarm.AlertPresentationPolicy.isAppInForeground = false
        (application as? VakitApplication)?.container?.audioPreviewPlayer?.stop()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        AppBrightnessController.applyCachedToWindow(this, window, force = true)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            AppBrightnessController.applyCachedToWindow(this, window, force = true)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchShortcutIntent(intent)
    }

    private fun dispatchShortcutIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (AppShortcutManager.isSupportedShortcutAction(action)) {
            _shortcutActionFlow.value = action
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
private fun VakitAppRoot(
    viewModel: VakitViewModel,
    shortcutActionFlow: StateFlow<String?>,
    onConsumeShortcutAction: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingShortcutAction by shortcutActionFlow.collectAsStateWithLifecycle()
    val activePlayback by EzanAudioFocusPlayer.activePlayback.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    var showCityPicker by remember { mutableStateOf(false) }
    var showQuickControlsSheet by remember { mutableStateOf(false) }
    var previewSpecialDayCard by remember { mutableStateOf<com.example.ui.components.SpecialDayCardContent?>(null) }
    var previewLaunchMode by remember { mutableStateOf<LaunchSplashMode?>(null) }
    var editingPrayerType by remember { mutableStateOf<PrayerType?>(null) }
    var editingPrayerTab by remember { mutableStateOf(PrayerAlertSheetTab.ON_TIME) }
    // Daily cold launch splash (runs once on returning cold launch, never repeats on task-switch)
    var showReturningFastSplash by rememberSaveable { mutableStateOf(true) }
    // Onboarding Epic Grand Finale & Staggered Home Reveal state
    var isShowingOnboardingFinale by remember { mutableStateOf(false) }
    var finaleBackdropOpaque by remember { mutableStateOf(false) }
    var homeStaggerRevealNonce by remember { mutableIntStateOf(0) }
    var suppressNextResumeSplash by remember { mutableStateOf(false) }

    val darkTheme = state.preferences.themeMode.resolveDarkTheme(isSystemInDarkTheme())
    var livePreviewBrightnessPercent by remember { mutableStateOf<Int?>(null) }

    val effectiveWindowBrightness = remember(
        state.isPreferencesLoaded,
        state.preferences.appBrightnessEnabled,
        state.preferences.appBrightnessPercent,
        livePreviewBrightnessPercent
    ) {
        if (!state.isPreferencesLoaded) {
            val mirror = AppBrightnessController.readMirror(context)
            AppBrightnessController.resolveWindowBrightness(mirror.enabled, mirror.percent)
        } else {
            val preview = livePreviewBrightnessPercent
            if (preview != null && state.preferences.appBrightnessEnabled) {
                AppBrightnessController.resolveWindowBrightness(enabled = true, percent = preview)
            } else {
                AppBrightnessController.resolveWindowBrightness(
                    enabled = state.preferences.appBrightnessEnabled,
                    percent = state.preferences.appBrightnessPercent
                )
            }
        }
    }

    LaunchedEffect(
        state.isPreferencesLoaded,
        state.preferences.appBrightnessEnabled,
        state.preferences.appBrightnessPercent
    ) {
        if (state.isPreferencesLoaded) {
            if (!state.preferences.appBrightnessEnabled) {
                livePreviewBrightnessPercent = null
            }
            AppBrightnessController.writeMirror(
                context = context,
                enabled = state.preferences.appBrightnessEnabled,
                percent = state.preferences.appBrightnessPercent
            )
        }
    }

    LaunchedEffect(effectiveWindowBrightness) {
        AppBrightnessController.applyRawToWindow(
            window = context.findHostActivity()?.window,
            targetBrightness = effectiveWindowBrightness,
            force = true
        )
    }

    var pendingLocationAction by remember { mutableStateOf<String?>(null) }
    var pendingShortcutDestination by remember { mutableStateOf<VakitDestination?>(null) }

    LaunchedEffect(pendingShortcutAction, state.isPreferencesLoaded) {
        val action = pendingShortcutAction ?: return@LaunchedEffect
        if (!state.isPreferencesLoaded) return@LaunchedEffect
        showReturningFastSplash = false
        onConsumeShortcutAction()
        when (action) {
            AppShortcutManager.ACTION_SHORTCUT_TOGGLE_MUTE_TODAY -> {
                viewModel.toggleMuteToday()
                AppShortcutManager.reportShortcutUsed(context, AppShortcutManager.SHORTCUT_ID_MUTE_TODAY)
                if (state.preferences.hasCompletedSetup) {
                    pendingShortcutDestination = VakitDestination.VAKITLER
                }
            }
            AppShortcutManager.ACTION_SHORTCUT_UNMUTE_TODAY -> {
                viewModel.unmuteAllTemporary()
                AppShortcutManager.reportShortcutUsed(context, AppShortcutManager.SHORTCUT_ID_UNMUTE_TODAY)
                if (state.preferences.hasCompletedSetup) {
                    pendingShortcutDestination = VakitDestination.VAKITLER
                }
            }
            AppShortcutManager.ACTION_SHORTCUT_OPEN_QIBLA -> {
                AppShortcutManager.reportShortcutUsed(context, AppShortcutManager.SHORTCUT_ID_QIBLA)
                if (state.preferences.hasCompletedSetup) {
                    pendingShortcutDestination = VakitDestination.QIBLA
                }
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.setAppInForeground(true)
        viewModel.checkTravelLocationOnForeground()
        suppressNextResumeSplash = false
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.setAppInForeground(false)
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
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val action = pendingLocationAction
        pendingLocationAction = null
        viewModel.refreshDeviceCompatibility()
        if (action == "permissions_only") {
            return@rememberLauncherForActivityResult
        }
        if (granted) {
            when (action) {
                "quick_refresh" -> viewModel.quickRefreshLocationFromGps(isAutomaticTravelCheck = false)
                "enable_travel" -> viewModel.setTravelAutoLocationEnabled(true)
                else -> viewModel.detectLocationAndOpenDistricts()
            }
        } else {
            viewModel.reportLocationPermissionDenied()
        }
    }

    fun hasLocationPermission(): Boolean {
        val hasFine = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val hasCoarse = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return hasFine || hasCoarse
    }

    fun launchLocationPermission(action: String) {
        pendingLocationAction = action
        suppressNextResumeSplash = true
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    fun requestLocationPermissionOnly() {
        if (hasLocationPermission()) {
            suppressNextResumeSplash = true
            com.example.alarm.BatteryHealthHelper.openAppDetailsSettings(context)
        } else {
            launchLocationPermission("permissions_only")
        }
    }

    fun requestCurrentLocation() {
        if (hasLocationPermission()) {
            viewModel.detectLocationAndOpenDistricts()
        } else {
            launchLocationPermission("picker")
        }
    }

    fun requestQuickLocationRefresh() {
        if (hasLocationPermission()) {
            viewModel.quickRefreshLocationFromGps(isAutomaticTravelCheck = false)
        } else {
            launchLocationPermission("quick_refresh")
        }
    }

    fun requestToggleTravelAutoLocation(enabled: Boolean) {
        if (enabled && !hasLocationPermission()) {
            launchLocationPermission("enable_travel")
        } else {
            viewModel.setTravelAutoLocationEnabled(enabled)
        }
    }

    fun requestNotifications() {
        suppressNextResumeSplash = true
        val alreadyGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !alreadyGranted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            com.example.alarm.BatteryHealthHelper.launchInHostTask(context, intent)
        }
    }

    fun requestExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            suppressNextResumeSplash = true
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            com.example.alarm.BatteryHealthHelper.launchInHostTask(context, intent)
        }
    }

    fun requestDndPolicyAccessSettings() {
        suppressNextResumeSplash = true
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        com.example.alarm.BatteryHealthHelper.launchInHostTask(context, intent)
    }

    val deviceProfile = remember(context) {
        com.example.util.DevicePerformanceProfile.inspect(context)
    }
    val lightweightMode = remember(state.preferences.performanceMode, deviceProfile) {
        com.example.util.DevicePerformanceProfile.resolveLightweightMode(
            mode = state.preferences.performanceMode,
            profile = deviceProfile
        )
    }

    CompositionLocalProvider(LocalAppBrightnessOverride provides effectiveWindowBrightness) {
    VakitTheme(
        darkTheme = darkTheme,
        elderlyReadingMode = state.preferences.elderlyReadingMode,
        animationLevel = state.preferences.animationLevel,
        lightweightMode = lightweightMode
    ) {
        if (!state.isPreferencesLoaded) {
            // Exact Brand Emerald (#0F3D34) matching Native Splash — zero flash of white/gray
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(VakitBrandColors.BrandEmerald)
            )
            ActivePlaybackSilenceOverlay(
                activePlayback = activePlayback,
                onSilence = { viewModel.silenceActivePlayback() }
            )
            return@VakitTheme
        }

        // First-launch OOBE 5-step wizard (or replayed from Settings),
        // kept briefly visible for the first 240ms of Grand Finale while Step 5 fades down
        val showOnboardingUnderlay = !state.preferences.hasCompletedSetup ||
            state.isReplayingOnboarding ||
            (isShowingOnboardingFinale && !finaleBackdropOpaque)

        Box(modifier = Modifier.fillMaxSize()) {
            if (showOnboardingUnderlay) {
                LaunchedEffect(Unit) {
                    showReturningFastSplash = false
                }
                OnboardingWizardScreen(
                    state = state,
                    isReplayMode = state.isReplayingOnboarding,
                    isExitingToFinale = isShowingOnboardingFinale,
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
                    onStepBackFromConfirmedLocation = { viewModel.stepBackFromOnboardingLocationConfirmed() },
                    onRequestGpsHelp = { requestCurrentLocation() },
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
                    onOpenFullScreenAlarmSettings = {
                        suppressNextResumeSplash = true
                        com.example.alarm.AlertPresentationPolicy.openFullScreenIntentSettings(context)
                    },
                    onToggleUseAlarmClock = { viewModel.setUseAlarmClockForPrayers(it) },
                    onOpenBatteryOptimizationSettings = {
                        suppressNextResumeSplash = true
                        com.example.alarm.BatteryHealthHelper.openBatteryOptimizationSettings(context)
                    },
                    onRequestDndPolicyAccess = { requestDndPolicyAccessSettings() },
                    onRequestLocationPermission = { requestLocationPermissionOnly() },
                    onOpenLiveUpdateSettings = {
                        suppressNextResumeSplash = true
                        LiveCountdownNotificationHelper.openLiveUpdateSettings(context)
                    },
                    onOpenOemStepSetting = { brand, actionType, stepId ->
                        suppressNextResumeSplash = true
                        viewModel.toggleOemStepCompleted(stepId, true)
                        com.example.alarm.BatteryHealthHelper.openOemStepSetting(
                            context = context,
                            brand = brand,
                            actionType = actionType
                        )
                    },
                    onOpenAppDetailsSettings = {
                        suppressNextResumeSplash = true
                        com.example.alarm.BatteryHealthHelper.openAppDetailsSettings(context)
                    },
                    onSelectThemeMode = { viewModel.setThemeMode(it) },
                    onToggleElderlyReadingMode = { viewModel.setElderlyReadingMode(it) },
                    onCompleteSetup = {
                        if (!isShowingOnboardingFinale) {
                            finaleBackdropOpaque = false
                            showReturningFastSplash = false
                            isShowingOnboardingFinale = true
                            // Persist setup immediately & launch background Diyanet sync in parallel with Epic launch
                            viewModel.completeOnboardingWizard()
                        }
                    }
                )
                androidx.compose.material3.SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 16.dp, vertical = 84.dp)
                )
            } else {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route ?: VakitDestination.VAKITLER.route

                // Phase 4C Staggered Lift for Bottom Navigation Bar (440ms after curtain lift starts)
                val navBarReveal = remember {
                    Animatable(if (homeStaggerRevealNonce > 0 && state.preferences.animationLevel.allowsRichMotion) 0f else 1f)
                }
                LaunchedEffect(homeStaggerRevealNonce, state.preferences.animationLevel) {
                    if (homeStaggerRevealNonce <= 0 || !state.preferences.animationLevel.allowsRichMotion) {
                        navBarReveal.snapTo(1f)
                    } else {
                        navBarReveal.snapTo(0f)
                        delay(440L)
                        navBarReveal.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 220, easing = PathMorphEngine.FinalSealEasing)
                        )
                        // One-shot launch reveal finished — clear nonce so returning from Settings
                        // never hides VakitlerScreen to alpha=0 and replays the entrance stagger!
                        homeStaggerRevealNonce = 0
                    }
                }

                val navigateTo: (VakitDestination) -> Unit = remember(navController, viewModel) {
            { dest ->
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
        }

        LaunchedEffect(pendingShortcutDestination) {
            val target = pendingShortcutDestination ?: return@LaunchedEffect
            pendingShortcutDestination = null
            navigateTo(target)
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavRail) {
                        val navLabels = VakitDestination.entries.map { stringResource(it.labelRes) }
                        val fluidItems = remember(navLabels) {
                            VakitDestination.entries.mapIndexed { idx, dest ->
                                FluidNavItem(
                                    route = dest.route,
                                    label = navLabels[idx],
                                    iconRes = dest.iconRes
                                )
                            }
                        }
                        val selectedTabIndex = VakitDestination.entries
                            .indexOfFirst { it.route == currentRoute }
                            .coerceAtLeast(0)

                        VakitFluidBottomNavBar(
                            items = fluidItems,
                            selectedIndex = selectedTabIndex,
                            onSelect = { index ->
                                VakitDestination.entries.getOrNull(index)?.let { dest ->
                                    navigateTo(dest)
                                }
                            },
                            modifier = Modifier.graphicsLayer {
                                val p = navBarReveal.value.coerceIn(0f, 1f)
                                alpha = p
                                translationY = 20.dp.toPx() * (1f - p)
                            }
                        )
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
                    fun tabIndexOf(route: String?): Int =
                        VakitDestination.entries.indexOfFirst { it.route == route }.coerceAtLeast(0)

                    val rootSwipeBridge = remember { com.example.ui.components.RootSwipeBackBridge() }
                    val isHomeActive = currentRoute == VakitDestination.VAKITLER.route
                    val surfaceBackground = MaterialTheme.colorScheme.background

                    LaunchedEffect(currentRoute) {
                        if (!isHomeActive && homeStaggerRevealNonce > 0) {
                            homeStaggerRevealNonce = 0
                        }
                        if (currentRoute != VakitDestination.SETTINGS.route) {
                            // Wait 1 frame so NavHost always finishes popExitTransition with
                            // ExitTransition.None before clearing the root swipe bridge.
                            withFrameNanos {}
                            rootSwipeBridge.reset()
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        // SINGLE PERSISTENT LAYER 0 — THE ACTUAL VakitlerScreen:
                        // Never destroyed or re-created across Settings swipe-to-go-back!
                        // - Active on Home tab: alpha = 1f, x = 0f, live ticker, full interactivity.
                        // - Swiping right / Predictive Back on Settings: THE SAME composable slides smoothly
                        //   from -28% -> 0% with fading scrim, then stays seamlessly at (x = 0, alpha = 1)
                        //   when Settings pops off-screen (ZERO swap, ZERO flash, ZERO teleport!).
                        // - Resting on İmsakiye / Kıble / Settings: alpha = 0f (0 GPU overdraw),
                        //   liveTickerFlow = null (0 CPU ticker work), semantics & touches occluded.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 960.dp)
                                .then(
                                    if (!isHomeActive) {
                                        Modifier
                                            .clearAndSetSemantics {}
                                            .pointerInput(Unit) {
                                                awaitPointerEventScope {
                                                    while (true) {
                                                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                                                        ev.changes.forEach { it.consume() }
                                                    }
                                                }
                                            }
                                    } else {
                                        Modifier
                                    }
                                )
                                .graphicsLayer {
                                    if (isHomeActive) {
                                        alpha = 1f
                                        translationX = 0f
                                    } else {
                                        val active = rootSwipeBridge.isActive
                                        val p = rootSwipeBridge.progress.coerceIn(0f, 1f)
                                        val visible = active && p > 0.001f
                                        alpha = if (visible) 1f else 0f
                                        translationX = if (visible) {
                                            -size.width *
                                                com.example.ui.components.InteractiveSwipeBackDefaults.UNDERLAY_PARALLAX_FRACTION *
                                                (1f - p)
                                        } else {
                                            0f
                                        }
                                    }
                                }
                                .drawWithContent {
                                    drawContent()
                                    if (!isHomeActive && rootSwipeBridge.isActive) {
                                        val p = rootSwipeBridge.progress.coerceIn(0f, 1f)
                                        val scrimAlpha = com.example.ui.components.InteractiveSwipeBackDefaults.UNDERLAY_SCRIM_MAX_ALPHA *
                                            (1f - p)
                                        if (scrimAlpha > 0.002f) {
                                            drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = scrimAlpha))
                                        }
                                    }
                                }
                        ) {
                            VakitlerScreen(
                                state = state,
                                liveTickerFlow = if (isHomeActive || rootSwipeBridge.isActive) viewModel.liveTicker else null,
                                onOpenCityPicker = {
                                    viewModel.clearSelectedProvinceInPicker()
                                    showCityPicker = true
                                },
                                onSyncNow = { viewModel.syncDiyanet30Days(userInitiated = true) },
                                onCycleAlertMode = { viewModel.cyclePrayerAlertMode(it) },
                                onConfigurePrayer = {
                                    editingPrayerTab = PrayerAlertSheetTab.ON_TIME
                                    editingPrayerType = it
                                },
                                onToggleMuteToday = { viewModel.toggleMuteToday() },
                                onSelectHomeDayOffset = { viewModel.setHomeDayOffset(it) },
                                onToggleFastingQuickView = { viewModel.toggleFastingQuickView() },
                                onOpenQuickControls = { showQuickControlsSheet = true },
                                staggerRevealNonce = homeStaggerRevealNonce
                            )
                        }

                        NavHost(
                            navController = navController,
                            startDestination = VakitDestination.VAKITLER.route,
                            enterTransition = {
                                when {
                                    rootSwipeBridge.skipNextNavTransition -> EnterTransition.None
                                    !navAnimLevel.allowsMotion -> EnterTransition.None
                                    !navAnimLevel.allowsRichMotion -> fadeIn(tween(80))
                                    else -> {
                                        val dir = if (tabIndexOf(targetState.destination.route) >= tabIndexOf(initialState.destination.route)) 1 else -1
                                        slideInHorizontally(
                                            animationSpec = tween(190, easing = VakitMotionEase)
                                        ) { fullWidth -> (fullWidth * 0.06f * dir).toInt() } +
                                            fadeIn(tween(165, easing = VakitMotionEase))
                                    }
                                }
                            },
                            exitTransition = {
                                when {
                                    rootSwipeBridge.skipNextNavTransition -> ExitTransition.None
                                    !navAnimLevel.allowsMotion -> ExitTransition.None
                                    !navAnimLevel.allowsRichMotion -> fadeOut(tween(65))
                                    else -> {
                                        val dir = if (tabIndexOf(targetState.destination.route) >= tabIndexOf(initialState.destination.route)) -1 else 1
                                        slideOutHorizontally(
                                            animationSpec = tween(140, easing = FastOutSlowInEasing)
                                        ) { fullWidth -> (fullWidth * 0.045f * dir).toInt() } +
                                            fadeOut(tween(120, easing = FastOutSlowInEasing))
                                    }
                                }
                            },
                            popEnterTransition = {
                                when {
                                    rootSwipeBridge.skipNextNavTransition -> EnterTransition.None
                                    !navAnimLevel.allowsMotion -> EnterTransition.None
                                    !navAnimLevel.allowsRichMotion -> fadeIn(tween(80))
                                    else -> {
                                        val dir = if (tabIndexOf(targetState.destination.route) >= tabIndexOf(initialState.destination.route)) 1 else -1
                                        slideInHorizontally(
                                            animationSpec = tween(190, easing = VakitMotionEase)
                                        ) { fullWidth -> (fullWidth * 0.06f * dir).toInt() } +
                                            fadeIn(tween(165, easing = VakitMotionEase))
                                    }
                                }
                            },
                            popExitTransition = {
                                when {
                                    rootSwipeBridge.skipNextNavTransition -> ExitTransition.None
                                    !navAnimLevel.allowsMotion -> ExitTransition.None
                                    !navAnimLevel.allowsRichMotion -> fadeOut(tween(65))
                                    else -> {
                                        val dir = if (tabIndexOf(targetState.destination.route) >= tabIndexOf(initialState.destination.route)) -1 else 1
                                        slideOutHorizontally(
                                            animationSpec = tween(140, easing = FastOutSlowInEasing)
                                        ) { fullWidth -> (fullWidth * 0.045f * dir).toInt() } +
                                            fadeOut(tween(120, easing = FastOutSlowInEasing))
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 960.dp)
                        ) {
                            composable(VakitDestination.VAKITLER.route) {
                                // Rendered by persistent Layer 0 above for 100% zero-flash swipe-back handoff
                            }
                            composable(VakitDestination.IMSAKIYE.route) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(surfaceBackground)
                                ) {
                                    ImsakiyeScreen(
                                        state = state,
                                        onShiftMonth = { viewModel.shiftImsakiyeMonth(it) },
                                        onSyncMonth = { viewModel.syncCurrentImsakiyeMonth() }
                                    )
                                }
                            }
                            composable(VakitDestination.QIBLA.route) {
                                val compassFlow = remember(viewModel) { viewModel.observeCompass() }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(surfaceBackground)
                                ) {
                                    QiblaScreen(
                                        city = state.selectedCity,
                                        compassFlow = compassFlow,
                                        isDetectingLocation = state.isDetectingLocation,
                                        onOpenCityPicker = {
                                            viewModel.clearSelectedProvinceInPicker()
                                            showCityPicker = true
                                        },
                                        onQuickRefreshLocation = { requestQuickLocationRefresh() }
                                    )
                                }
                            }
                            composable(VakitDestination.SETTINGS.route) {
                                SettingsScreen(
                                    state = state,
                                    onOpenCityPicker = {
                                        viewModel.clearSelectedProvinceInPicker()
                                        showCityPicker = true
                                    },
                                    onQuickRefreshLocation = { requestQuickLocationRefresh() },
                                    onToggleTravelAutoLocation = { requestToggleTravelAutoLocation(it) },
                                    onSync30Days = { viewModel.syncDiyanet30Days(userInitiated = true) },
                                    onSyncAnnualCache = { viewModel.syncAnnualDiyanetCache() },
                                    onCancelAnnualCache = { viewModel.cancelAnnualDiyanetSync() },
                                    onClearOfficial30DayCache = { viewModel.clearOfficial30DayCache() },
                                    onClearAnnualCache = { viewModel.clearAnnualCache() },
                                    onClearPrayerCache = { viewModel.clearOfflinePrayerCache() },
                                    onToggleBackgroundAutoRefresh = { viewModel.setBackgroundAutoRefreshEnabled(it) },
                                    onToggleShowHomeDaySwitcher = { viewModel.setShowHomeDaySwitcher(it) },
                                    onPinHomeWidget = { viewModel.requestPinHomeWidget() },
                                    onPinHomeWidgetStyle = { viewModel.requestPinHomeWidget(it) },
                                    onToggleElderlyReadingMode = { viewModel.setElderlyReadingMode(it) },
                                    onToggleAppBrightness = {
                                        livePreviewBrightnessPercent = null
                                        viewModel.setAppBrightnessEnabled(it)
                                    },
                                    onChangeAppBrightnessPercent = {
                                        livePreviewBrightnessPercent = null
                                        viewModel.setAppBrightnessPercent(it)
                                    },
                                    onPreviewAppBrightnessPercent = { livePreviewBrightnessPercent = it },
                                    onChangeEzanVolumePercent = { viewModel.setEzanVolumePercent(it) },
                                    onPreviewCurrentEzanVolume = { viewModel.previewCurrentEzanVolume() },
                                    onToggleFadeInEzan = { viewModel.setFadeInEzanEnabled(it) },
                                    onSelectFadeInDurationSeconds = { viewModel.setFadeInDurationSeconds(it) },
                                    onToggleFadeInImsakOnly = { viewModel.setFadeInImsakOnly(it) },
                                    onPreviewFadeInEzan = { viewModel.previewFadeInEzan() },
                                    onTogglePreReminder = { viewModel.setPreReminderEnabled(it) },
                                    onSelectPreReminderMinutesAll = { viewModel.applyPreReminderMinutesToAll(it) },
                                    onSelectPreReminderModeAll = { viewModel.applyPreReminderModeToAll(it) },
                                    onSelectPreReminderSoundAll = { id, title -> viewModel.applyPreReminderSoundToAll(id, title) },
                                    onToggleSinglePrayerPreReminder = { type, enabled -> viewModel.toggleSinglePrayerPreReminder(type, enabled) },
                                    onSetPrayerOnTimeMode = { type, mode -> viewModel.setPrayerOnTimeMode(type, mode) },
                                    onToggleFridayReminder = { viewModel.setFridayReminderEnabled(it) },
                                    onSelectFridayReminderMinutes = { viewModel.setFridayReminderMinutes(it) },
                                    onToggleFridayMuteOgleOnTime = { viewModel.setFridayMuteOgleOnTime(it) },
                                    onSelectFridayReminderMode = { viewModel.setFridayReminderMode(it) },
                                    onSelectFridayReminderSoundId = { id, title -> viewModel.setFridayReminderSoundId(id, title) },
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
                                    onConfigurePrayer = {
                                        editingPrayerTab = PrayerAlertSheetTab.ON_TIME
                                        editingPrayerType = it
                                    },
                                    onConfigurePrayerWithTab = { prayer, tab ->
                                        editingPrayerTab = tab
                                        editingPrayerType = prayer
                                    },
                                    onRequestNotificationPermission = { requestNotifications() },
                                    onRequestExactAlarmPermission = { requestExactAlarmSettings() },
                                    onRequestFullScreenIntentPermission = {
                                        suppressNextResumeSplash = true
                                        com.example.alarm.AlertPresentationPolicy.openFullScreenIntentSettings(context)
                                    },
                                    onRequestLocationPermission = { requestLocationPermissionOnly() },
                                    onSendTestNotification = {
                                        if (!state.hasNotificationPermission) {
                                            requestNotifications()
                                        } else {
                                            viewModel.sendTestNotification()
                                        }
                                    },
                                    onScheduleRealTestAlarm10s = {
                                        viewModel.scheduleRealTestAlarm10s()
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
                                    onToggleSilenceEzanOnPowerKey = { viewModel.setSilenceEzanOnPowerKey(it) },
                                    onSelectThemeMode = { viewModel.setThemeMode(it) },
                                    onSelectAnimationLevel = { viewModel.setAnimationLevel(it) },
                                    onSelectPerformanceMode = { viewModel.setPerformanceMode(it) },
                                    onSelectLaunchSplashSpeed = { viewModel.setLaunchSplashSpeed(it) },
                                    onSelectLaunchSplashPalette = { viewModel.setLaunchSplashPalette(it) },
                                    onPreviewLaunchSplash = { mode -> previewLaunchMode = mode },
                                    onToggleLiveCountdownNotification = { enabled ->
                                        if (enabled && !state.hasNotificationPermission) {
                                            viewModel.setLiveCountdownNotificationEnabled(true)
                                            requestNotifications()
                                        } else {
                                            viewModel.setLiveCountdownNotificationEnabled(enabled)
                                        }
                                    },
                                    onSelectLiveNotificationStyle = { viewModel.setLiveNotificationStyle(it) },
                                    onToggleLiveNotificationPromoted = { viewModel.setLiveNotificationPromotedEnabled(it) },
                                    onToggleLiveNotificationPinToTop = { viewModel.setLiveNotificationPinToTop(it) },
                                    onToggleLiveNotificationShowCity = { viewModel.setLiveNotificationShowCity(it) },
                                    onToggleLiveNotificationShowNextTime = { viewModel.setLiveNotificationShowNextTime(it) },
                                    onToggleLiveNotificationShowQuickActions = { viewModel.setLiveNotificationShowQuickActions(it) },
                                    onToggleLiveNotificationShowOnLockScreen = { viewModel.setLiveNotificationShowOnLockScreen(it) },
                                    onOpenLiveUpdateSettings = {
                                        suppressNextResumeSplash = true
                                        LiveCountdownNotificationHelper.openLiveUpdateSettings(context)
                                    },
                                    onPinMuteShortcut = { viewModel.requestPinMuteShortcut() },
                                    onToggleMuteToday = { viewModel.toggleMuteToday() },
                                    onToggleMuteTwoHours = { viewModel.setMuteTwoHoursEnabled(it) },
                                    onToggleSkipNextPrayer = { viewModel.setSkipNextPrayerEnabled(it) },
                                    onUnmuteAllTemporary = { viewModel.unmuteAllTemporary() },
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
                                    onToggleSpecialDayCards = { viewModel.setSpecialDayCardsEnabled(it) },
                                    onPreviewSpecialDayCard = { holiday ->
                                        previewSpecialDayCard = com.example.ui.components.SpecialDayCardCatalog.toCardContent(
                                            holiday = holiday,
                                            isPreview = true
                                        )
                                    },
                                    onResetSeenSpecialDayCards = { viewModel.clearSeenSpecialDayCards() },
                                    onOpenOemStepSetting = { brand, actionType, stepId ->
                                        suppressNextResumeSplash = true
                                        com.example.alarm.BatteryHealthHelper.openOemStepSetting(
                                            context = context,
                                            brand = brand,
                                            actionType = actionType
                                        )
                                        viewModel.toggleOemStepCompleted(stepId, true)
                                    },
                                    onToggleOemStepCompleted = { stepId, done ->
                                        viewModel.toggleOemStepCompleted(stepId, done)
                                    },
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
                                    },
                                    canSwipeBackFromRoot = navController.previousBackStackEntry != null,
                                    rootSwipeBridge = rootSwipeBridge,
                                    onRootSwipeBackCommit = {
                                        rootSwipeBridge.skipNextNavTransition = true
                                        rootSwipeBridge.isActive = true
                                        rootSwipeBridge.progress = 1f
                                        homeStaggerRevealNonce = 0
                                        viewModel.stopAudioPreview()
                                        navController.popBackStack()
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
                    onRequestLocation = { requestCurrentLocation() },
                    onDismiss = {
                        viewModel.clearSelectedProvinceInPicker()
                        showCityPicker = false
                    },
                    pickerMapLat = state.pickerMapLat,
                    pickerMapLon = state.pickerMapLon,
                    isResolvingMapCoords = state.isResolvingMapCoords
                )
            }

            val prayerToEdit = editingPrayerType
            if (prayerToEdit != null) {
                val cfg = state.preferences.alertConfigs[prayerToEdit] ?: PrayerAlertConfig(prayerToEdit)
                PrayerAlertSheet(
                    initialConfig = cfg,
                    prayerTimeDisplay = state.displayedHomeTimes.timeFor(prayerToEdit),
                    playingSoundId = state.playingSoundId,
                    onToggleBuiltInPreview = { viewModel.toggleBuiltInPreview(it) },
                    onSave = { updated ->
                        viewModel.stopAudioPreview()
                        viewModel.updatePrayerAlert(updated)
                    },
                    onDismiss = {
                        viewModel.stopAudioPreview()
                        editingPrayerType = null
                    },
                    initialTab = editingPrayerTab,
                    isFridayOgleSuppressed = state.preferences.shouldSuppressFridayOgleAlert,
                    onStopPreview = { viewModel.stopAudioPreview() }
                )
            }
            if (showQuickControlsSheet) {
                com.example.ui.components.HomeQuickControlsSheet(
                    state = state,
                    onDismiss = { showQuickControlsSheet = false },
                    onToggleMuteToday = { viewModel.toggleMuteToday() },
                    onToggleMuteTwoHours = { viewModel.setMuteTwoHoursEnabled(it) },
                    onToggleSkipNextPrayer = { viewModel.setSkipNextPrayerEnabled(it) },
                    onUnmuteAllTemporary = { viewModel.unmuteAllTemporary() },
                    onToggleLiveCountdownNotification = { enabled ->
                        if (enabled && !state.hasNotificationPermission) {
                            viewModel.setLiveCountdownNotificationEnabled(true)
                            requestNotifications()
                        } else {
                            viewModel.setLiveCountdownNotificationEnabled(enabled)
                        }
                    },
                    onToggleElderlyReadingMode = { viewModel.setElderlyReadingMode(it) },
                    onCycleThemeMode = { viewModel.cycleThemeMode() },
                    onSyncNow = { viewModel.syncDiyanet30Days(userInitiated = true) }
                )
            }

            // Daily Cold Launch — Seri (1.1s mosque -> #26) or Anında (0.45s #26 seal)
            // Automatically skipped during active ezan playback, shortcut launches, or when animations are off.
            if (showReturningFastSplash &&
                !isShowingOnboardingFinale &&
                activePlayback == null &&
                state.preferences.animationLevel.allowsMotion
            ) {
                val dailyMode = when (state.preferences.launchSplashSpeed) {
                    com.example.model.LaunchSplashSpeed.INSTANT -> LaunchSplashMode.INSTANT_SEAL
                    com.example.model.LaunchSplashSpeed.FAST_DAILY -> LaunchSplashMode.DAILY_FAST
                }
                MosqueToLogoLaunchOverlay(
                    mode = dailyMode,
                    palette = state.preferences.launchSplashPalette,
                    isPreview = false,
                    onStartHomeReveal = { homeStaggerRevealNonce += 1 },
                    onFinished = { showReturningFastSplash = false }
                )
            } else if (showReturningFastSplash) {
                LaunchedEffect(Unit) {
                    showReturningFastSplash = false
                }
            }
        }
            } // end else (Home screen)

            // Epic Setup Finale Overlay mounted above the entire app root
            // so the rounded Emerald Curtain glides upward over the live pre-composed Home Screen
            if (isShowingOnboardingFinale) {
                MosqueToLogoLaunchOverlay(
                    mode = LaunchSplashMode.EPIC_SETUP,
                    palette = state.preferences.launchSplashPalette,
                    isBackgroundSyncing = state.isOnboardingBackgroundSyncing || state.isSyncing,
                    isPreview = false,
                    onBackdropOpaque = {
                        finaleBackdropOpaque = true
                    },
                    onStartHomeReveal = {
                        homeStaggerRevealNonce += 1
                    },
                    onFinished = {
                        isShowingOnboardingFinale = false
                        finaleBackdropOpaque = false
                    }
                )
            }

            // Live Settings Preview Overlay (Epik 4.6s / Günlük 1.1s / Anında 0.45s)
            val activePreviewLaunch = previewLaunchMode
            if (activePreviewLaunch != null) {
                MosqueToLogoLaunchOverlay(
                    mode = activePreviewLaunch,
                    palette = state.preferences.launchSplashPalette,
                    isPreview = true,
                    onFinished = { previewLaunchMode = null }
                )
            }

            // Collectible 3D Kandil / Special Day Card Overlay (test preview or automatic one-time occasion)
            val canShowAutoSpecialDay = state.isPreferencesLoaded &&
                state.preferences.hasCompletedSetup &&
                !state.isReplayingOnboarding &&
                !isShowingOnboardingFinale &&
                !showReturningFastSplash &&
                previewLaunchMode == null &&
                activePlayback == null
            val autoCollectorCard = remember(canShowAutoSpecialDay, state.pendingSpecialDayHoliday) {
                if (canShowAutoSpecialDay) {
                    state.pendingSpecialDayHoliday?.let { holiday ->
                        com.example.ui.components.SpecialDayCardCatalog.toCardContent(
                            holiday = holiday,
                            isPreview = false
                        )
                    }
                } else {
                    null
                }
            }
            val activeCollectorCard = previewSpecialDayCard ?: autoCollectorCard
            if (activeCollectorCard != null) {
                com.example.ui.components.SpecialDayCollectorCardOverlay(
                    card = activeCollectorCard,
                    onDismiss = {
                        if (activeCollectorCard.isPreview) {
                            previewSpecialDayCard = null
                        } else {
                            viewModel.markSpecialDayCardSeen(activeCollectorCard.holiday.cardId)
                        }
                    }
                )
            }

            // Full-screen Dialog window mounted at absolute root so ezan Sustur screen always
            // rises above every open ModalBottomSheet, AlertDialog, Splash, and Onboarding step.
            ActivePlaybackSilenceOverlay(
                activePlayback = activePlayback,
                onSilence = { viewModel.silenceActivePlayback() }
            )
        }
    }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
