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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.ui.branding.logo_morph.LogoStageTheme
import com.example.ui.branding.logo_morph.OnboardingFinaleOverlay
import com.example.ui.branding.logo_morph.PathMorphEngine
import com.example.ui.components.ActivePlaybackSilenceOverlay
import com.example.ui.components.CityPickerSheet
import com.example.ui.components.FluidNavItem
import com.example.ui.components.PrayerAlertSheet
import com.example.ui.components.PrayerAlertSheetTab
import com.example.ui.components.VakitBrandColors
import com.example.ui.components.VakitFastSplashOverlay
import com.example.ui.components.VakitFluidBottomNavBar
import com.example.ui.components.vakitSuccessGreen
import com.example.ui.screens.ImsakiyeScreen
import com.example.ui.screens.OnboardingWizardScreen
import com.example.ui.screens.QiblaScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VakitlerScreen
import com.example.ui.theme.VakitTheme
import kotlinx.coroutines.delay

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
    var editingPrayerTab by remember { mutableStateOf(PrayerAlertSheetTab.ON_TIME) }
    // Mode C — Cold Launch fast #26 splash (runs once on returning cold launch, never repeats on task-switch)
    var showReturningFastSplash by rememberSaveable { mutableStateOf(true) }
    // Mode B — Grand Finale choreography & Phase 4C Staggered Home Reveal state
    var isShowingOnboardingFinale by remember { mutableStateOf(false) }
    var finaleBackdropOpaque by remember { mutableStateOf(false) }
    var finaleStageTheme by remember { mutableStateOf(LogoStageTheme.BrandEmerald) }
    var homeStaggerRevealNonce by remember { mutableIntStateOf(0) }
    var suppressNextResumeSplash by remember { mutableStateOf(false) }

    val darkTheme = state.preferences.themeMode.resolveDarkTheme(isSystemInDarkTheme())

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.setAppInForeground(true)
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
        if (granted) {
            viewModel.detectLocationAndOpenDistricts()
        } else {
            viewModel.reportLocationPermissionDenied()
        }
    }

    fun requestCurrentLocation() {
        val hasFine = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val hasCoarse = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            viewModel.detectLocationAndOpenDistricts()
        } else {
            suppressNextResumeSplash = true
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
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
            // Exact Brand Emerald (#0F3D34) matching Native Splash — zero flash of white/gray
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(VakitBrandColors.BrandEmerald)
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
                    onToggleUseAlarmClock = { viewModel.setUseAlarmClockForPrayers(it) },
                    onOpenBatteryOptimizationSettings = {
                        suppressNextResumeSplash = true
                        com.example.alarm.BatteryHealthHelper.openBatteryOptimizationSettings(context)
                    },
                    onSelectThemeMode = { viewModel.setThemeMode(it) },
                    onToggleElderlyReadingMode = { viewModel.setElderlyReadingMode(it) },
                    onCompleteSetup = {
                        if (!isShowingOnboardingFinale) {
                            // Section 6.1: Brand Emerald default; Night Black if user explicitly picked Dark mode
                            finaleStageTheme = if (state.preferences.themeMode == ThemeMode.DARK) {
                                LogoStageTheme.NightBlack
                            } else {
                                LogoStageTheme.BrandEmerald
                            }
                            finaleBackdropOpaque = false
                            showReturningFastSplash = false
                            isShowingOnboardingFinale = true
                            // Section 5.2 Step 1 (t = 0ms): Persist setup immediately & launch background sync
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
                    }
                }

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
                        val fluidItems = VakitDestination.entries.map { dest ->
                            FluidNavItem(
                                route = dest.route,
                                label = stringResource(dest.labelRes),
                                iconRes = dest.iconRes
                            )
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

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = VakitDestination.VAKITLER.route,
                            enterTransition = {
                                when {
                                    !navAnimLevel.allowsMotion -> EnterTransition.None
                                    !navAnimLevel.allowsRichMotion -> fadeIn(tween(90))
                                    else -> {
                                        val dir = if (tabIndexOf(targetState.destination.route) >= tabIndexOf(initialState.destination.route)) 1 else -1
                                        slideInHorizontally(
                                            animationSpec = tween(220, easing = FastOutSlowInEasing)
                                        ) { fullWidth -> (fullWidth * 0.08f * dir).toInt() } +
                                            fadeIn(tween(190, easing = FastOutSlowInEasing))
                                    }
                                }
                            },
                            exitTransition = {
                                when {
                                    !navAnimLevel.allowsMotion -> ExitTransition.None
                                    !navAnimLevel.allowsRichMotion -> fadeOut(tween(70))
                                    else -> {
                                        val dir = if (tabIndexOf(targetState.destination.route) >= tabIndexOf(initialState.destination.route)) -1 else 1
                                        slideOutHorizontally(
                                            animationSpec = tween(180, easing = FastOutSlowInEasing)
                                        ) { fullWidth -> (fullWidth * 0.06f * dir).toInt() } +
                                            fadeOut(tween(150, easing = FastOutSlowInEasing))
                                    }
                                }
                            },
                            popEnterTransition = {
                                when {
                                    !navAnimLevel.allowsMotion -> EnterTransition.None
                                    !navAnimLevel.allowsRichMotion -> fadeIn(tween(90))
                                    else -> {
                                        val dir = if (tabIndexOf(targetState.destination.route) >= tabIndexOf(initialState.destination.route)) 1 else -1
                                        slideInHorizontally(
                                            animationSpec = tween(220, easing = FastOutSlowInEasing)
                                        ) { fullWidth -> (fullWidth * 0.08f * dir).toInt() } +
                                            fadeIn(tween(190, easing = FastOutSlowInEasing))
                                    }
                                }
                            },
                            popExitTransition = {
                                when {
                                    !navAnimLevel.allowsMotion -> ExitTransition.None
                                    !navAnimLevel.allowsRichMotion -> fadeOut(tween(70))
                                    else -> {
                                        val dir = if (tabIndexOf(targetState.destination.route) >= tabIndexOf(initialState.destination.route)) -1 else 1
                                        slideOutHorizontally(
                                            animationSpec = tween(180, easing = FastOutSlowInEasing)
                                        ) { fullWidth -> (fullWidth * 0.06f * dir).toInt() } +
                                            fadeOut(tween(150, easing = FastOutSlowInEasing))
                                    }
                                }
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
                                    onConfigurePrayer = {
                                        editingPrayerTab = PrayerAlertSheetTab.ON_TIME
                                        editingPrayerType = it
                                    },
                                    onToggleMuteToday = { viewModel.toggleMuteToday() },
                                    onToggleFastingQuickView = { viewModel.toggleFastingQuickView() },
                                    staggerRevealNonce = homeStaggerRevealNonce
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
                                    onCancelAnnualCache = { viewModel.cancelAnnualDiyanetSync() },
                                    onClearPrayerCache = { viewModel.clearOfflinePrayerCache() },
                                    onToggleBackgroundAutoRefresh = { viewModel.setBackgroundAutoRefreshEnabled(it) },
                                    onPinHomeWidget = { viewModel.requestPinHomeWidget() },
                                    onToggleElderlyReadingMode = { viewModel.setElderlyReadingMode(it) },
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
                    },
                    initialTab = editingPrayerTab,
                    isFridayOgleSuppressed = state.preferences.shouldSuppressFridayOgleAlert
                )
            }
            ActivePlaybackSilenceOverlay(
                activePlayback = activePlayback,
                onSilence = { viewModel.silenceActivePlayback() }
            )
            // Mode C — Daily Fast Cold Launch (~520ms, never shown during or right after Mode B Finale)
            if (showReturningFastSplash &&
                !isShowingOnboardingFinale &&
                state.preferences.animationLevel.allowsMotion
            ) {
                VakitFastSplashOverlay(
                    darkTheme = darkTheme,
                    onFinished = { showReturningFastSplash = false }
                )
            } else if (showReturningFastSplash) {
                LaunchedEffect(Unit) {
                    showReturningFastSplash = false
                }
            }
        }
            } // end else (Home screen)

            // Mode B — Onboarding Grand Finale Overlay mounted above the entire app root
            // so the Emerald Curtain seamlessly lifts over the live pre-composed Home Screen
            if (isShowingOnboardingFinale) {
                OnboardingFinaleOverlay(
                    stageTheme = finaleStageTheme,
                    isBackgroundSyncing = state.isOnboardingBackgroundSyncing || state.isSyncing,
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
        }
    }
}
