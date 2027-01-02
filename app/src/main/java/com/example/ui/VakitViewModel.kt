package com.example.ui

import android.app.Application
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.VakitApplication
import com.example.alarm.AutoSilentRuntimeState
import com.example.alarm.BatteryHealthHelper
import com.example.alarm.LiveCountdownNotificationHelper
import com.example.alarm.OemBatteryProfile
import com.example.alarm.PrayerAlarmScheduler
import com.example.alarm.PrayerAutoSilentManager
import com.example.alarm.PrayerNotificationHelper
import com.example.audio.EzanAudioFocusPlayer
import com.example.data.TurkeyCitiesData
import com.example.data.TurkishSearchMatcher
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AlertMode
import com.example.model.AnimationLevel
import com.example.model.AnnualSyncProgress
import com.example.model.CacheDiagnostics
import com.example.model.DailyPrayerTimes
import com.example.model.DistrictOption
import com.example.model.FastingCountdown
import com.example.model.FastingViewMode
import com.example.model.LocalityKind
import com.example.model.LocalityOption
import com.example.model.NextPrayerCountdown
import com.example.model.PlaceSearchResult
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.ReligiousHoliday
import com.example.model.ThemeMode
import com.example.model.TurkishCity
import com.example.model.UserPreferences
import com.example.sensor.CompassReading
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

@Immutable
data class LiveTickerState(
    val countdown: NextPrayerCountdown,
    val fastingCountdown: FastingCountdown?
)

@Immutable
data class VakitUiState(
    val isPreferencesLoaded: Boolean = false,
    val selectedCity: TurkishCity = TurkeyCitiesData.defaultCity,
    val preferences: UserPreferences = UserPreferences(),
    val yesterdayTimes: DailyPrayerTimes = DiyanetPrayerCalculator.calculateDay(
        TurkeyCitiesData.defaultCity,
        (DiyanetPrayerCalculator.nowInTurkey().clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }.get(Calendar.YEAR),
        (DiyanetPrayerCalculator.nowInTurkey().clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }.get(Calendar.MONTH) + 1,
        (DiyanetPrayerCalculator.nowInTurkey().clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }.get(Calendar.DAY_OF_MONTH)
    ),
    val todayTimes: DailyPrayerTimes = DiyanetPrayerCalculator.calculateDay(
        TurkeyCitiesData.defaultCity,
        DiyanetPrayerCalculator.nowInTurkey().get(Calendar.YEAR),
        DiyanetPrayerCalculator.nowInTurkey().get(Calendar.MONTH) + 1,
        DiyanetPrayerCalculator.nowInTurkey().get(Calendar.DAY_OF_MONTH)
    ),
    val tomorrowTimes: DailyPrayerTimes = DiyanetPrayerCalculator.calculateDay(
        TurkeyCitiesData.defaultCity,
        DiyanetPrayerCalculator.nowInTurkey().get(Calendar.YEAR),
        DiyanetPrayerCalculator.nowInTurkey().get(Calendar.MONTH) + 1,
        DiyanetPrayerCalculator.nowInTurkey().get(Calendar.DAY_OF_MONTH)
    ),
    val selectedHomeDayOffset: Int = 0,
    val countdown: NextPrayerCountdown = NextPrayerCountdown(
        currentPeriod = PrayerType.OGLE,
        nextPrayer = PrayerType.IKINDI,
        nextPrayerTime = "15:30",
        remainingHours = 1,
        remainingMinutes = 20,
        remainingSeconds = 0,
        periodProgress = 0.5f
    ),
    val imsakiyeYear: Int = DiyanetPrayerCalculator.nowInTurkey().get(Calendar.YEAR),
    val imsakiyeMonth: Int = DiyanetPrayerCalculator.nowInTurkey().get(Calendar.MONTH) + 1,
    val monthlyTimes: List<DailyPrayerTimes> = emptyList(),
    val todayIso: String = "",
    val cachedOfflineDaysCount: Int = 0,
    val cacheDiagnostics: CacheDiagnostics = CacheDiagnostics(),
    val holidays: List<ReligiousHoliday> = emptyList(),
    val isSyncing: Boolean = false,
    val isSyncingAnnual: Boolean = false,
    val annualSyncProgress: AnnualSyncProgress = AnnualSyncProgress(),
    val isDetectingLocation: Boolean = false,
    val pickerProvince: TurkishCity? = null,
    val pickerDistricts: List<DistrictOption> = emptyList(),
    val isLoadingDistricts: Boolean = false,
    val pickerDistrict: DistrictOption? = null,
    val pickerLocalities: List<LocalityOption> = emptyList(),
    val isLoadingLocalities: Boolean = false,
    val pickerMapLat: Double? = null,
    val pickerMapLon: Double? = null,
    val isResolvingMapCoords: Boolean = false,
    val placeSearchQuery: String = "",
    val placeSearchResults: List<PlaceSearchResult> = emptyList(),
    val isSearchingPlaces: Boolean = false,
    val isSavingLocation: Boolean = false,
    val playingSoundId: String? = null,
    val hasNotificationPermission: Boolean = true,
    val canPostPromotedLiveUpdates: Boolean = false,
    val canShowHyperOsFocus: Boolean = false,
    val isXiaomiHyperOsDevice: Boolean = com.example.alarm.HyperIslandHelper.isXiaomiHyperOsDevice(),
    val liveCapsuleProfile: com.example.alarm.LiveCapsuleProfile = com.example.alarm.LiveCapsulePlatformHelper.detectCurrentProfile(),
    val canScheduleExactAlarms: Boolean = true,
    val canUseFullScreenIntent: Boolean = true,
    val hasDndPolicyAccess: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = true,
    val deviceRingerMode: Int = android.media.AudioManager.RINGER_MODE_NORMAL,
    val isDeviceDndActive: Boolean = false,
    val isAlarmChannelBlocked: Boolean = false,
    val isAlarmVolumeZero: Boolean = false,
    val isPowerSaveModeActive: Boolean = false,
    val recentAlarmLogs: List<String> = emptyList(),
    val oemBatteryProfile: OemBatteryProfile = BatteryHealthHelper.detectCurrentOemProfile(),
    val autoSilentRuntime: AutoSilentRuntimeState = AutoSilentRuntimeState(),
    val isReplayingOnboarding: Boolean = false,
    val onboardingLocationConfirmed: Boolean = false,
    val isOnboardingBackgroundSyncing: Boolean = false,
    val volumeMaxSteps: Int = 7,
    val isRamadanToday: Boolean = false,
    val fastingCountdown: FastingCountdown? = null,
    val statusMessage: String? = null
) {
    val isMutedToday: Boolean
        get() = preferences.isMutedToday(todayIso)

    val isGloballyMuted: Boolean
        get() = preferences.isGloballyMuted(todayIso)

    val hasAnyTemporaryMute: Boolean
        get() = preferences.hasAnyTemporaryMute(todayIso)

    val activeMuteBadgeLabel: String?
        get() = preferences.activeMuteShortBadge(todayIso)

    val displayedHomeTimes: DailyPrayerTimes
        get() = if (!preferences.showHomeDaySwitcher) {
            todayTimes
        } else {
            when (selectedHomeDayOffset) {
                -1 -> yesterdayTimes
                1 -> tomorrowTimes
                else -> todayTimes
            }
        }

    val isFastingViewActive: Boolean
        get() = preferences.isFastingViewActive(isRamadanToday)

    val pendingSpecialDayHoliday: ReligiousHoliday?
        get() = if (!preferences.specialDayCardsEnabled) {
            null
        } else {
            holidays.firstOrNull { holiday ->
                holiday.daysRemaining == 0 && holiday.cardId !in preferences.seenSpecialDayCardIds
            }
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class VakitViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as VakitApplication
    private val container = app.container

    private val _selectedMonthYear = MutableStateFlow(
        DiyanetPrayerCalculator.nowInTurkey().let {
            it.get(Calendar.YEAR) to (it.get(Calendar.MONTH) + 1)
        }
    )

    private var lastAutoSyncedCacheKey: String? = null
    private var lastWidgetFingerprint: String? = null
    private var liveSearchJob: Job? = null
    private var loadDistrictsJob: Job? = null
    private var loadLocalitiesJob: Job? = null
    private var saveLocationJob: Job? = null
    private var annualSyncJob: Job? = null
    private var countdownTickerJob: Job? = null
    private var sideEffectsJob: Job? = null
    private var deviceCompatJob: Job? = null
    private var cachedArrivalKey: String? = null
    private var cachedArrivalEpochs: Map<PrayerType, Long> = emptyMap()

    private val sharedCompassFlow: Flow<CompassReading> by lazy {
        container.qiblaCompassManager.observeAzimuth()
    }

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<VakitUiState> = _uiState.asStateFlow()

    private val _liveTicker = MutableStateFlow(
        LiveTickerState(
            countdown = _uiState.value.countdown,
            fastingCountdown = _uiState.value.fastingCountdown
        )
    )
    val liveTicker: StateFlow<LiveTickerState> = _liveTicker.asStateFlow()

    init {
        loadInitialHolidaysAsync()
        refreshDeviceCompatibility()
        observePreferencesAndTimetables()
        observeAudioPreview()
        viewModelScope.launch(Dispatchers.IO) {
            delay(3_500L)
            com.example.data.TurkeyBoundaryRepository.prefetchProvinces(app)
        }
    }

    private fun loadInitialHolidaysAsync() {
        viewModelScope.launch(Dispatchers.Default) {
            val holidays = DiyanetPrayerCalculator.upcomingReligiousHolidays(
                DiyanetPrayerCalculator.nowInTurkey()
            )
            _uiState.update { state ->
                if (state.holidays.isEmpty()) state.copy(holidays = holidays) else state
            }
        }
    }

    private fun buildInitialState(): VakitUiState {
        val now = DiyanetPrayerCalculator.nowInTurkey()
        val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val city = TurkeyCitiesData.defaultCity
        val yest = DiyanetPrayerCalculator.calculateDay(
            city,
            yesterday.get(Calendar.YEAR),
            yesterday.get(Calendar.MONTH) + 1,
            yesterday.get(Calendar.DAY_OF_MONTH)
        )
        val today = DiyanetPrayerCalculator.calculateDay(
            city,
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH) + 1,
            now.get(Calendar.DAY_OF_MONTH)
        )
        val tmrw = DiyanetPrayerCalculator.calculateDay(
            city,
            tomorrow.get(Calendar.YEAR),
            tomorrow.get(Calendar.MONTH) + 1,
            tomorrow.get(Calendar.DAY_OF_MONTH)
        )
        val isRamadan = DiyanetPrayerCalculator.isRamadanDate(now, today.hijriDisplay)
        return VakitUiState(
            selectedCity = city,
            yesterdayTimes = yest,
            todayTimes = today,
            tomorrowTimes = tmrw,
            countdown = DiyanetPrayerCalculator.computeCountdown(today, tmrw, now),
            volumeMaxSteps = 7,
            isRamadanToday = isRamadan,
            fastingCountdown = DiyanetPrayerCalculator.computeFastingCountdown(today, tmrw, now),
            imsakiyeYear = now.get(Calendar.YEAR),
            imsakiyeMonth = now.get(Calendar.MONTH) + 1,
            monthlyTimes = emptyList(),
            todayIso = today.dateIso,
            holidays = emptyList()
        )
    }

    private data class CombinedTimetable(
        val prefs: UserPreferences,
        val city: TurkishCity,
        val currentMonth: List<DailyPrayerTimes>,
        val selectedMonth: List<DailyPrayerTimes>,
        val cacheDiagnostics: CacheDiagnostics
    )

    private fun observePreferencesAndTimetables() {
        viewModelScope.launch {
            container.preferencesRepository.preferencesFlow
                .distinctUntilChanged()
                .flatMapLatest { prefs ->
                    val baseCity = TurkeyCitiesData.findById(prefs.selectedCityId)
                    val city = prefs.resolveSelectedCity(baseCity)
                    val now = DiyanetPrayerCalculator.nowInTurkey()
                    val currentYear = now.get(Calendar.YEAR)
                    val currentMonth = now.get(Calendar.MONTH) + 1
                    val todayIso = DiyanetPrayerCalculator.formatIsoDate(
                        currentYear,
                        currentMonth,
                        now.get(Calendar.DAY_OF_MONTH)
                    )

                    combine(
                        container.prayerRepository.observeMonth(
                            city = city,
                            year = currentYear,
                            month1Based = currentMonth,
                            temkinOffsetMinutes = prefs.temkinOffsetMinutes
                        ),
                        _selectedMonthYear.flatMapLatest { (y, m) ->
                            if (y == currentYear && m == currentMonth) {
                                flowOf<List<DailyPrayerTimes>?>(null)
                            } else {
                                container.prayerRepository.observeMonth(
                                    city = city,
                                    year = y,
                                    month1Based = m,
                                    temkinOffsetMinutes = prefs.temkinOffsetMinutes
                                )
                            }
                        },
                        container.prayerRepository.observeCacheDiagnostics(
                            city = city,
                            fromDateIso = todayIso,
                            lastBackgroundSyncMillis = prefs.lastBackgroundSyncMillis
                        )
                    ) { currentMonthList, selectedMonthList, cacheDiag ->
                        CombinedTimetable(
                            prefs = prefs,
                            city = city,
                            currentMonth = currentMonthList,
                            selectedMonth = selectedMonthList ?: currentMonthList,
                            cacheDiagnostics = cacheDiag
                        )
                    }
                }
                .catch { t ->
                    if (t is CancellationException) throw t
                    Log.e("VakitViewModel", "Timetable observation failed", t)
                    _uiState.update { it.copy(isPreferencesLoaded = true) }
                }
                .collect { data ->
                    val now = DiyanetPrayerCalculator.nowInTurkey()
                    val yesterdayCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
                    val tomorrowCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }

                    val yesterdayIso = DiyanetPrayerCalculator.formatIsoDate(
                        yesterdayCal.get(Calendar.YEAR),
                        yesterdayCal.get(Calendar.MONTH) + 1,
                        yesterdayCal.get(Calendar.DAY_OF_MONTH)
                    )
                    val todayIso = DiyanetPrayerCalculator.formatIsoDate(
                        now.get(Calendar.YEAR),
                        now.get(Calendar.MONTH) + 1,
                        now.get(Calendar.DAY_OF_MONTH)
                    )
                    val tomorrowIso = DiyanetPrayerCalculator.formatIsoDate(
                        tomorrowCal.get(Calendar.YEAR),
                        tomorrowCal.get(Calendar.MONTH) + 1,
                        tomorrowCal.get(Calendar.DAY_OF_MONTH)
                    )

                    val yesterdayTimes = data.currentMonth.firstOrNull { it.dateIso == yesterdayIso }
                        ?: container.prayerRepository.getDayImmediate(
                            city = data.city,
                            year = yesterdayCal.get(Calendar.YEAR),
                            month1Based = yesterdayCal.get(Calendar.MONTH) + 1,
                            dayOfMonth = yesterdayCal.get(Calendar.DAY_OF_MONTH),
                            temkinOffsetMinutes = data.prefs.temkinOffsetMinutes
                        )
                    val todayTimes = data.currentMonth.firstOrNull { it.dateIso == todayIso }
                        ?: DiyanetPrayerCalculator.calculateDay(
                            data.city,
                            now.get(Calendar.YEAR),
                            now.get(Calendar.MONTH) + 1,
                            now.get(Calendar.DAY_OF_MONTH),
                            data.prefs.temkinOffsetMinutes
                        )
                    val tomorrowTimes = data.currentMonth.firstOrNull { it.dateIso == tomorrowIso }
                        ?: container.prayerRepository.getDayImmediate(
                            city = data.city,
                            year = tomorrowCal.get(Calendar.YEAR),
                            month1Based = tomorrowCal.get(Calendar.MONTH) + 1,
                            dayOfMonth = tomorrowCal.get(Calendar.DAY_OF_MONTH),
                            temkinOffsetMinutes = data.prefs.temkinOffsetMinutes
                        )

                    val countdown = DiyanetPrayerCalculator.computeCountdown(todayTimes, tomorrowTimes, now)
                    val isRamadan = DiyanetPrayerCalculator.isRamadanDate(now, todayTimes.hijriDisplay)
                    val fastingCountdown = DiyanetPrayerCalculator.computeFastingCountdown(todayTimes, tomorrowTimes, now)
                    val (selYear, selMonth) = _selectedMonthYear.value

                    _liveTicker.value = LiveTickerState(
                        countdown = countdown,
                        fastingCountdown = fastingCountdown
                    )

                    _uiState.update { state ->
                        state.copy(
                            isPreferencesLoaded = true,
                            selectedCity = data.city,
                            preferences = data.prefs,
                            yesterdayTimes = yesterdayTimes,
                            todayTimes = todayTimes,
                            tomorrowTimes = tomorrowTimes,
                            countdown = countdown,
                            isRamadanToday = isRamadan,
                            fastingCountdown = fastingCountdown,
                            imsakiyeYear = selYear,
                            imsakiyeMonth = selMonth,
                            monthlyTimes = data.selectedMonth,
                            todayIso = todayIso,
                            cachedOfflineDaysCount = data.cacheDiagnostics.totalUpcomingDays,
                            cacheDiagnostics = data.cacheDiagnostics
                        )
                    }

                    val widgetSig = "${data.city.cacheKey}|${data.city.displayName}|$todayIso|" +
                        "${todayTimes.imsak}|${todayTimes.ogle}|${todayTimes.aksam}|" +
                        "${data.cacheDiagnostics.totalUpcomingDays}|${data.prefs.preReminderEnabled}|" +
                        "${data.prefs.fridayAutoSilentEnabled}|${data.prefs.fridayAutoSilentDurationMinutes}"
                    val shouldUpdateWidgets = widgetSig != lastWidgetFingerprint
                    if (shouldUpdateWidgets) {
                        lastWidgetFingerprint = widgetSig
                    }

                    sideEffectsJob?.cancel()
                    sideEffectsJob = viewModelScope.launch(Dispatchers.IO) {
                        runCatching {
                            PrayerAlarmScheduler.scheduleUpcomingAlarms(
                                context = app,
                                prefs = data.prefs,
                                today = todayTimes,
                                tomorrow = tomorrowTimes
                            )
                        }.onFailure { Log.w("VakitViewModel", "Alarm scheduling skipped", it) }

                        runCatching {
                            LiveCountdownNotificationHelper.syncNotification(
                                context = app,
                                prefs = data.prefs,
                                today = todayTimes,
                                tomorrow = tomorrowTimes,
                                now = now
                            )
                        }.onFailure { Log.w("VakitViewModel", "Live notification sync skipped", it) }

                        runCatching {
                            com.example.shortcuts.AppShortcutManager.syncDynamicShortcuts(
                                context = app,
                                isMutedToday = data.prefs.isGloballyMuted(todayIso, now.timeInMillis)
                            )
                        }.onFailure { Log.w("VakitViewModel", "Shortcut sync skipped", it) }

                        if (shouldUpdateWidgets) {
                            runCatching {
                                com.example.widget.VakitWidgetProvider.requestUpdateAll(app)
                            }.onFailure { Log.w("VakitViewModel", "Widget update skipped", it) }
                        }
                    }

                    // Hybrid auto-upgrade: refresh official 30-day Diyanet window whenever
                    // total cached days OR official Diyanet days drop below 7 days.
                    val needsOfficialRefresh = data.cacheDiagnostics.totalUpcomingDays < 7 ||
                        data.cacheDiagnostics.officialDiyanetDays < 7
                    if (data.prefs.hasCompletedSetup &&
                        needsOfficialRefresh &&
                        lastAutoSyncedCacheKey != data.city.cacheKey
                    ) {
                        val attemptedCacheKey = data.city.cacheKey
                        lastAutoSyncedCacheKey = attemptedCacheKey
                        launch {
                            runCatching {
                                val (enrichedCity, syncResult) =
                                    container.prayerRepository.resolveAndSyncAtLeast30Days(data.city)
                                if (syncResult.isSuccess && syncResult.getOrDefault(0) > 0) {
                                    if (enrichedCity.diyanetIlceId != data.city.diyanetIlceId ||
                                        enrichedCity.diyanetSehirId != data.city.diyanetSehirId
                                    ) {
                                        container.preferencesRepository.saveSelectedLocation(
                                            city = enrichedCity,
                                            markSetupComplete = true
                                        )
                                    }
                                    lastAutoSyncedCacheKey = enrichedCity.cacheKey
                                } else if (lastAutoSyncedCacheKey == attemptedCacheKey) {
                                    // Transient failure (offline / timeout): do not permanently lock out retry
                                    lastAutoSyncedCacheKey = null
                                }
                            }.onFailure { t ->
                                if (t is CancellationException) throw t
                                if (lastAutoSyncedCacheKey == attemptedCacheKey) {
                                    lastAutoSyncedCacheKey = null
                                }
                                Log.w("VakitViewModel", "Auto 30-day refresh failed", t)
                            }
                        }
                    }
                }
        }
    }

    private fun observeAudioPreview() {
        viewModelScope.launch {
            container.audioPreviewPlayer.playingSoundId.collect { playing ->
                _uiState.update { it.copy(playingSoundId = playing) }
            }
        }
    }

    /**
     * Battery-critical lifecycle hook: runs the 1-second live countdown ticker ONLY while
     * the app is visibly in the foreground (STARTED). In the background, CPU usage drops to 0%.
     */
    fun setAppInForeground(inForeground: Boolean) {
        com.example.alarm.AlertPresentationPolicy.isAppInForeground = inForeground
        if (!inForeground) {
            countdownTickerJob?.cancel()
            countdownTickerJob = null
            return
        }
        if (countdownTickerJob?.isActive == true) return
        val foregroundSessionStartedMillis = System.currentTimeMillis()
        countdownTickerJob = viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                val now = DiyanetPrayerCalculator.nowInTurkey()
                val currentIso = DiyanetPrayerCalculator.formatIsoDate(
                    now.get(Calendar.YEAR),
                    now.get(Calendar.MONTH) + 1,
                    now.get(Calendar.DAY_OF_MONTH)
                )
                val state = _uiState.value
                if (state.todayIso != currentIso) {
                    val yesterdayCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
                    val tomorrowCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                    val yesterdayTimes = container.prayerRepository.getDayImmediate(
                        state.selectedCity,
                        yesterdayCal.get(Calendar.YEAR),
                        yesterdayCal.get(Calendar.MONTH) + 1,
                        yesterdayCal.get(Calendar.DAY_OF_MONTH),
                        state.preferences.temkinOffsetMinutes
                    )
                    val todayTimes = container.prayerRepository.getDayImmediate(
                        state.selectedCity,
                        now.get(Calendar.YEAR),
                        now.get(Calendar.MONTH) + 1,
                        now.get(Calendar.DAY_OF_MONTH),
                        state.preferences.temkinOffsetMinutes
                    )
                    val tomorrowTimes = container.prayerRepository.getDayImmediate(
                        state.selectedCity,
                        tomorrowCal.get(Calendar.YEAR),
                        tomorrowCal.get(Calendar.MONTH) + 1,
                        tomorrowCal.get(Calendar.DAY_OF_MONTH),
                        state.preferences.temkinOffsetMinutes
                    )
                    val isRamadan = DiyanetPrayerCalculator.isRamadanDate(now, todayTimes.hijriDisplay)
                    val newCountdown = DiyanetPrayerCalculator.computeCountdown(todayTimes, tomorrowTimes, now)
                    val newFasting = DiyanetPrayerCalculator.computeFastingCountdown(todayTimes, tomorrowTimes, now)
                    val newHolidays = DiyanetPrayerCalculator.upcomingReligiousHolidays(now)
                    _liveTicker.value = LiveTickerState(
                        countdown = newCountdown,
                        fastingCountdown = newFasting
                    )
                    _uiState.update {
                        it.copy(
                            yesterdayTimes = yesterdayTimes,
                            todayTimes = todayTimes,
                            tomorrowTimes = tomorrowTimes,
                            todayIso = currentIso,
                            countdown = newCountdown,
                            isRamadanToday = isRamadan,
                            fastingCountdown = newFasting,
                            holidays = newHolidays
                        )
                    }
                    withContext(Dispatchers.IO) {
                        runCatching {
                            PrayerAlarmScheduler.scheduleUpcomingAlarms(
                                context = app,
                                prefs = state.preferences,
                                today = todayTimes,
                                tomorrow = tomorrowTimes,
                                forceReschedule = true,
                                nowCalOverride = now
                            )
                        }.onFailure { Log.w("VakitViewModel", "Day rollover alarm reschedule skipped", it) }
                        runCatching {
                            LiveCountdownNotificationHelper.syncNotification(
                                context = app,
                                prefs = state.preferences,
                                today = todayTimes,
                                tomorrow = tomorrowTimes,
                                now = now
                            )
                        }.onFailure { Log.w("VakitViewModel", "Day rollover notification sync skipped", it) }
                        runCatching {
                            com.example.shortcuts.AppShortcutManager.syncDynamicShortcuts(
                                context = app,
                                isMutedToday = state.preferences.isGloballyMuted(currentIso, now.timeInMillis)
                            )
                            com.example.widget.VakitWidgetProvider.requestUpdateAll(app)
                        }.onFailure { Log.w("VakitViewModel", "Day rollover widget sync skipped", it) }
                    }
                } else {
                    val updatedCountdown = DiyanetPrayerCalculator.computeCountdown(
                        state.todayTimes,
                        state.tomorrowTimes,
                        now
                    )
                    val updatedFasting = DiyanetPrayerCalculator.computeFastingCountdown(
                        state.todayTimes,
                        state.tomorrowTimes,
                        now
                    )
                    _liveTicker.value = LiveTickerState(
                        countdown = updatedCountdown,
                        fastingCountdown = updatedFasting
                    )

                    val prevCountdown = state.countdown
                    val prevFasting = state.fastingCountdown
                    val minuteOrPeriodChanged =
                        prevCountdown.currentPeriod != updatedCountdown.currentPeriod ||
                        prevCountdown.nextPrayer != updatedCountdown.nextPrayer ||
                        prevCountdown.nextPrayerTime != updatedCountdown.nextPrayerTime ||
                        prevCountdown.recentlyCalledPrayer != updatedCountdown.recentlyCalledPrayer ||
                        prevCountdown.remainingHours != updatedCountdown.remainingHours ||
                        prevCountdown.remainingMinutes != updatedCountdown.remainingMinutes ||
                        prevFasting?.isIftarTarget != updatedFasting.isIftarTarget ||
                        prevFasting?.remainingHours != updatedFasting.remainingHours ||
                        prevFasting?.remainingMinutes != updatedFasting.remainingMinutes

                    val timedMuteJustExpired = state.preferences.mutedUntilEpochMillis > 0L &&
                        now.timeInMillis >= state.preferences.mutedUntilEpochMillis
                    if (timedMuteJustExpired) {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                container.preferencesRepository.setMutedUntilEpochMillis(0L)
                                com.example.shortcuts.AppShortcutManager.syncDynamicShortcuts(
                                    context = app,
                                    isMutedToday = state.preferences.isMutedToday(currentIso)
                                )
                                com.example.widget.VakitWidgetProvider.requestUpdateAll(app)
                            }
                            Unit
                        }
                    }

                    val autoSilentActiveNow = state.autoSilentRuntime.isActive ||
                        PrayerAutoSilentManager.isSessionActiveFast(app)
                    if (autoSilentActiveNow) {
                        val refreshedSilent = withContext(Dispatchers.IO) {
                            PrayerAutoSilentManager.reconcileOnBootOrResume(app)
                            PrayerAutoSilentManager.getRuntimeState(app)
                        }
                        if (minuteOrPeriodChanged || refreshedSilent != state.autoSilentRuntime) {
                            _uiState.update {
                                it.copy(
                                    countdown = updatedCountdown,
                                    fastingCountdown = updatedFasting,
                                    autoSilentRuntime = refreshedSilent
                                )
                            }
                        }
                    } else if (minuteOrPeriodChanged) {
                        _uiState.update {
                            it.copy(
                                countdown = updatedCountdown,
                                fastingCountdown = updatedFasting
                            )
                        }
                    }

                    // Foreground catch-up guard: if a prayer or pre-reminder crossed while the user
                    // was actively inside the app and OEM AlarmManager delayed or skipped the broadcast,
                    // dispatch the alert cleanly once (deduplicated with PrayerAlarmReceiver).
                    if (state.isPreferencesLoaded && state.preferences.hasCompletedSetup) {
                        maybeDispatchForegroundArrivalAlert(
                            state = state,
                            now = now,
                            todayIso = currentIso,
                            foregroundSessionStartedMillis = foregroundSessionStartedMillis
                        )
                    }
                }
                delay(1_000L)
            }
        }
    }

    private suspend fun maybeDispatchForegroundArrivalAlert(
        state: VakitUiState,
        now: Calendar,
        todayIso: String,
        foregroundSessionStartedMillis: Long
    ) {
        val prefs = state.preferences
        val todayTimes = state.todayTimes
        if (todayTimes.dateIso != todayIso) return
        val nowMillis = now.timeInMillis

        // Cache parsed trigger epochs once per (dateIso + 6 prayer strings) so the 1-second ticker
        // allocates ZERO Calendar clones and performs ZERO string splits on normal ticks.
        val arrivalKey = "$todayIso|${todayTimes.imsak}|${todayTimes.gunes}|${todayTimes.ogle}|" +
            "${todayTimes.ikindi}|${todayTimes.aksam}|${todayTimes.yatsi}"
        val epochByPrayer = if (cachedArrivalKey == arrivalKey && cachedArrivalEpochs.isNotEmpty()) {
            cachedArrivalEpochs
        } else {
            val cal = now.clone() as Calendar
            val parsed = java.util.EnumMap<PrayerType, Long>(PrayerType::class.java)
            for (type in PrayerType.entries) {
                val hhmm = todayTimes.timeFor(type)
                val colonIdx = hhmm.indexOf(':')
                if (colonIdx > 0 && hhmm.length >= colonIdx + 3) {
                    val h = hhmm.substring(0, colonIdx).toIntOrNull()
                    val m = hhmm.substring(colonIdx + 1, colonIdx + 3).toIntOrNull()
                    if (h != null && m != null) {
                        cal.set(Calendar.HOUR_OF_DAY, h)
                        cal.set(Calendar.MINUTE, m)
                        cal.set(Calendar.SECOND, 0)
                        cal.set(Calendar.MILLISECOND, 0)
                        parsed[type] = cal.timeInMillis
                    }
                }
            }
            cachedArrivalKey = arrivalKey
            cachedArrivalEpochs = parsed
            parsed
        }

        val cityKey = state.selectedCity.cacheKey

        suspend fun dispatchForegroundAlert(
            type: PrayerType,
            prayerTimeStr: String,
            isReminder: Boolean,
            reminderMinutes: Int,
            isFridayReminder: Boolean,
            isSahurAlarm: Boolean,
            firedKey: String
        ) {
            withContext(Dispatchers.IO) {
                val dispatchConfig = com.example.alarm.PrayerAlarmReceiver.resolveDispatchConfig(
                    prefs = prefs,
                    prayerType = type,
                    isReminder = isReminder,
                    isFridayReminder = isFridayReminder,
                    isSahurAlarm = isSahurAlarm
                )
                val fadeInSec = prefs.effectiveFadeInSecondsFor(
                    prayerType = type,
                    isPreReminder = isReminder && !isSahurAlarm,
                    isSahurAlarm = isSahurAlarm
                )
                PrayerNotificationHelper.showPrayerNotification(
                    context = app,
                    prayerType = type,
                    cityName = state.selectedCity.displayName,
                    prayerTime = prayerTimeStr,
                    config = dispatchConfig,
                    useAlarmStream = prefs.useAlarmAudioStream || isSahurAlarm,
                    isPreReminder = isReminder,
                    reminderMinutes = reminderMinutes,
                    isFridaySpecial = isFridayReminder,
                    isSahurAlarm = isSahurAlarm,
                    pauseDuringCall = prefs.pauseEzanDuringCall,
                    silenceOnFlip = prefs.silenceEzanOnFlip,
                    silenceOnVolumeKey = prefs.silenceEzanOnVolumeKey,
                    silenceOnPowerKey = prefs.silenceEzanOnPowerKey,
                    ezanVolumePercent = prefs.ezanVolumePercent,
                    fullScreenSilenceEnabled = prefs.fullScreenSilenceEnabled,
                    fadeInDurationSeconds = fadeInSec
                )
                PrayerAlarmScheduler.scheduleUpcomingAlarms(
                    context = app,
                    prefs = prefs,
                    today = todayTimes,
                    tomorrow = state.tomorrowTimes,
                    forceReschedule = true,
                    nowCalOverride = now,
                    justFiredKey = firedKey
                )
                LiveCountdownNotificationHelper.syncNotification(
                    context = app,
                    prefs = prefs,
                    today = todayTimes,
                    tomorrow = state.tomorrowTimes,
                    now = now
                )
                com.example.widget.VakitWidgetProvider.requestUpdateAll(app)
            }
        }

        for (type in PrayerType.entries) {
            val config = prefs.alertConfigs[type] ?: continue
            val prayerTimeStr = todayTimes.timeFor(type)
            val mainTriggerMillis = epochByPrayer[type] ?: continue
            if (mainTriggerMillis <= 0L) continue
            val scopeTag = "$cityKey|$prayerTimeStr"

            // 1) Main on-time prayer catch-up (2s..45s after prayer entered during active session)
            val mainElapsedMs = nowMillis - mainTriggerMillis
            if (config.alertMode != AlertMode.SILENT &&
                mainElapsedMs in 2_000L..45_000L &&
                foregroundSessionStartedMillis <= mainTriggerMillis + 1_500L
            ) {
                val suppressed = prefs.isPrayerSuppressedAt(type, todayIso, mainTriggerMillis, todayIso) ||
                    com.example.alarm.PrayerAlarmReceiver.shouldSuppressForFriday(
                        prefs = prefs,
                        prayerType = type,
                        isReminder = false,
                        isFridayReminder = false,
                        isSahurAlarm = false,
                        now = now
                    )
                val firedKey = PrayerAlarmScheduler.buildFiredKey(type, false, false, false)
                if (!suppressed && com.example.alarm.PrayerAlarmReceiver.tryClaimDispatch(
                        todayIso, firedKey, nowMillis, app, scopeTag
                    )
                ) {
                    dispatchForegroundAlert(
                        type = type,
                        prayerTimeStr = prayerTimeStr,
                        isReminder = false,
                        reminderMinutes = 0,
                        isFridayReminder = false,
                        isSahurAlarm = false,
                        firedKey = firedKey
                    )
                    return
                }
            }

            // 2) Pre-reminder catch-up (2s..45s after pre-reminder entered during active session)
            if (config.isPreReminderActive(prefs.preReminderEnabled)) {
                val remTriggerMillis = mainTriggerMillis - config.preReminderMinutes * 60_000L
                val remElapsedMs = nowMillis - remTriggerMillis
                if (remElapsedMs in 2_000L..45_000L &&
                    foregroundSessionStartedMillis <= remTriggerMillis + 1_500L
                ) {
                    val suppressed = prefs.isPrayerSuppressedAt(type, todayIso, remTriggerMillis, todayIso) ||
                        com.example.alarm.PrayerAlarmReceiver.shouldSuppressForFriday(
                            prefs = prefs,
                            prayerType = type,
                            isReminder = true,
                            isFridayReminder = false,
                            isSahurAlarm = false,
                            now = now
                        )
                    val firedKey = PrayerAlarmScheduler.buildFiredKey(type, true, false, false)
                    if (!suppressed && com.example.alarm.PrayerAlarmReceiver.tryClaimDispatch(
                            todayIso, firedKey, nowMillis, app, scopeTag
                        )
                    ) {
                        dispatchForegroundAlert(
                            type = type,
                            prayerTimeStr = prayerTimeStr,
                            isReminder = true,
                            reminderMinutes = config.preReminderMinutes,
                            isFridayReminder = false,
                            isSahurAlarm = false,
                            firedKey = firedKey
                        )
                        return
                    }
                }
            }
        }

        // 3) Friday special reminder foreground catch-up
        if (prefs.fridayReminderEnabled &&
            prefs.fridayReminderMode != AlertMode.SILENT &&
            now.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
        ) {
            val ogleTriggerMillis = epochByPrayer[PrayerType.OGLE] ?: 0L
            if (ogleTriggerMillis > 0L) {
                val friMins = prefs.fridayReminderMinutes.coerceIn(5, 90)
                val friTriggerMillis = ogleTriggerMillis - friMins * 60_000L
                val friElapsedMs = nowMillis - friTriggerMillis
                if (friElapsedMs in 2_000L..45_000L &&
                    foregroundSessionStartedMillis <= friTriggerMillis + 1_500L
                ) {
                    val suppressed = prefs.isPrayerSuppressedAt(
                        PrayerType.OGLE, todayIso, friTriggerMillis, todayIso
                    )
                    val firedKey = PrayerAlarmScheduler.buildFiredKey(
                        PrayerType.OGLE, isReminder = true, isFridayReminder = true, isSahurAlarm = false
                    )
                    val ogleTime = todayTimes.ogle
                    if (!suppressed && com.example.alarm.PrayerAlarmReceiver.tryClaimDispatch(
                            todayIso, firedKey, nowMillis, app, "$cityKey|$ogleTime"
                        )
                    ) {
                        dispatchForegroundAlert(
                            type = PrayerType.OGLE,
                            prayerTimeStr = ogleTime,
                            isReminder = true,
                            reminderMinutes = friMins,
                            isFridayReminder = true,
                            isSahurAlarm = false,
                            firedKey = firedKey
                        )
                        return
                    }
                }
            }
        }

        // 4) Sahur alarm foreground catch-up
        if (prefs.sahurAlarmEnabled && prefs.isFastingViewActive(state.isRamadanToday)) {
            val imsakTriggerMillis = epochByPrayer[PrayerType.IMSAK] ?: 0L
            if (imsakTriggerMillis > 0L) {
                val sahurMins = prefs.sahurAlarmMinutesBeforeImsak.coerceIn(15, 120)
                val sahurTriggerMillis = imsakTriggerMillis - sahurMins * 60_000L
                val sahurElapsedMs = nowMillis - sahurTriggerMillis
                if (sahurElapsedMs in 2_000L..45_000L &&
                    foregroundSessionStartedMillis <= sahurTriggerMillis + 1_500L
                ) {
                    val suppressed = prefs.isPrayerSuppressedAt(
                        PrayerType.IMSAK, todayIso, sahurTriggerMillis, todayIso
                    )
                    val firedKey = PrayerAlarmScheduler.buildFiredKey(
                        PrayerType.IMSAK, isReminder = true, isFridayReminder = false, isSahurAlarm = true
                    )
                    val imsakTime = todayTimes.imsak
                    if (!suppressed && com.example.alarm.PrayerAlarmReceiver.tryClaimDispatch(
                            todayIso, firedKey, nowMillis, app, "$cityKey|$imsakTime"
                        )
                    ) {
                        dispatchForegroundAlert(
                            type = PrayerType.IMSAK,
                            prayerTimeStr = imsakTime,
                            isReminder = true,
                            reminderMinutes = sahurMins,
                            isFridayReminder = false,
                            isSahurAlarm = true,
                            firedKey = firedKey
                        )
                        return
                    }
                }
            }
        }
    }

    fun observeCompass(): Flow<CompassReading> = sharedCompassFlow

    fun refreshDeviceCompatibility() {
        deviceCompatJob?.cancel()
        deviceCompatJob = viewModelScope.launch(Dispatchers.IO) {
            PrayerAutoSilentManager.reconcileOnBootOrResume(app)
            val hasNotif = PrayerNotificationHelper.hasNotificationPermission(app)
            val audioManager = app.getSystemService(android.media.AudioManager::class.java)
            val ringerMode = runCatching {
                audioManager?.ringerMode ?: android.media.AudioManager.RINGER_MODE_NORMAL
            }.getOrDefault(android.media.AudioManager.RINGER_MODE_NORMAL)
            val notifManager = app.getSystemService(android.app.NotificationManager::class.java)
            val dndActive = runCatching {
                val filter = notifManager?.currentInterruptionFilter
                    ?: android.app.NotificationManager.INTERRUPTION_FILTER_ALL
                filter != android.app.NotificationManager.INTERRUPTION_FILTER_ALL &&
                    filter != android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN
            }.getOrDefault(false)
            val canPromoted = LiveCountdownNotificationHelper.canPostPromotedLiveUpdates(app)
            val canHyperFocus = com.example.alarm.HyperIslandHelper.canShowFocusNotifications(app)
            val canExact = PrayerAlarmScheduler.canScheduleExactAlarms(app)
            val canFullScreen = com.example.alarm.AlertPresentationPolicy.canUseFullScreenIntent(app)
            val hasDndPolicy = PrayerAutoSilentManager.hasNotificationPolicyAccess(app)
            val hasLoc = container.cityLocationResolver.hasLocationPermission()
            val ignoringBattery = BatteryHealthHelper.isIgnoringBatteryOptimizations(app)
            val alarmChannelBlocked = PrayerNotificationHelper.isAlarmChannelBlockedOrMuted(app)
            val alarmVolumeZero = runCatching {
                (audioManager?.getStreamVolume(android.media.AudioManager.STREAM_ALARM) ?: 1) == 0
            }.getOrDefault(false)
            val powerSaveActive = runCatching {
                app.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true
            }.getOrDefault(false)
            val recentLogs = com.example.alarm.AlarmDiagnosticLog.readRecent(app, 8)
            val oemProfile = BatteryHealthHelper.detectCurrentOemProfile()
            val silentRuntime = PrayerAutoSilentManager.getRuntimeState(app)
            val useAlarmStream = _uiState.value.preferences.useAlarmAudioStream
            val maxVolumeSteps = EzanAudioFocusPlayer.getHardwareVolumeStepCount(
                app,
                useAlarmStream = useAlarmStream
            )

            _uiState.update {
                it.copy(
                    hasNotificationPermission = hasNotif,
                    canPostPromotedLiveUpdates = canPromoted,
                    canShowHyperOsFocus = canHyperFocus,
                    isXiaomiHyperOsDevice = com.example.alarm.HyperIslandHelper.isXiaomiHyperOsDevice(),
                    liveCapsuleProfile = com.example.alarm.LiveCapsulePlatformHelper.detectCurrentProfile(),
                    canScheduleExactAlarms = canExact,
                    canUseFullScreenIntent = canFullScreen,
                    hasDndPolicyAccess = hasDndPolicy,
                    hasLocationPermission = hasLoc,
                    isIgnoringBatteryOptimizations = ignoringBattery,
                    deviceRingerMode = ringerMode,
                    isDeviceDndActive = dndActive,
                    isAlarmChannelBlocked = alarmChannelBlocked,
                    isAlarmVolumeZero = alarmVolumeZero,
                    isPowerSaveModeActive = powerSaveActive,
                    recentAlarmLogs = recentLogs,
                    oemBatteryProfile = oemProfile,
                    autoSilentRuntime = silentRuntime,
                    volumeMaxSteps = maxVolumeSteps
                )
            }
            val st = _uiState.value
            if (st.isPreferencesLoaded) {
                // Re-verify alarm schedule whenever resuming from Settings (fingerprint deduplicates
                // unchanged state, so this has zero cost normally and immediately upgrades inexact
                // alarms to exact setAlarmClock alarms the instant Exact Alarm permission is granted).
                runCatching {
                    PrayerAlarmScheduler.scheduleUpcomingAlarms(
                        context = app,
                        prefs = st.preferences,
                        today = st.todayTimes,
                        tomorrow = st.tomorrowTimes
                    )
                }.onFailure { Log.w("VakitViewModel", "Compat alarm upgrade skipped", it) }

                runCatching {
                    LiveCountdownNotificationHelper.syncNotification(
                        context = app,
                        prefs = st.preferences,
                        today = st.todayTimes,
                        tomorrow = st.tomorrowTimes
                    )
                }.onFailure { Log.w("VakitViewModel", "Compat notification sync skipped", it) }
            }
        }
    }

    // --- Unified Search across 81 İller, 973 İlçeler, and ALL Köyler/Beldeler/Mahalleler ---

    fun updatePlaceSearchQuery(query: String) {
        val currentState = _uiState.value
        val provinceFilter = currentState.pickerProvince
        val districtFilter = currentState.pickerDistrict
        val activeLocalities = currentState.pickerLocalities

        _uiState.update {
            it.copy(
                placeSearchQuery = query,
                isSearchingPlaces = query.trim().length >= 2
            )
        }

        liveSearchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update {
                it.copy(
                    placeSearchResults = emptyList(),
                    isSearchingPlaces = false
                )
            }
            return
        }

        liveSearchJob = viewModelScope.launch {
            try {
                // 100% OFFLINE search across 81 provinces, 973 districts, and all 50,534 bundled TÜİK settlements
                val offlineMatches = container.settlementRepository.searchOfflinePlaces(
                    query = query,
                    provinceFilter = provinceFilter,
                    districtFilter = districtFilter,
                    activeDistrictLocalities = activeLocalities
                )
                if (_uiState.value.placeSearchQuery != query) return@launch

                _uiState.update {
                    it.copy(
                        placeSearchResults = offlineMatches,
                        isSearchingPlaces = false
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w("VakitViewModel", "Place search failed gracefully", t)
                _uiState.update { it.copy(isSearchingPlaces = false) }
            }
        }
    }

    private var mapCoordResolveJob: Job? = null

    fun selectProvinceForDistricts(province: TurkishCity) {
        liveSearchJob?.cancel()
        loadDistrictsJob?.cancel()
        loadLocalitiesJob?.cancel()
        mapCoordResolveJob?.cancel()
        // Load bundled offline ADM2 district borders (~1 ms, zero network)
        com.example.data.TurkeyBoundaryRepository.prefetchDistrictBoundaries(app, province)
        // Instant 0 ms canonical district seeding from bundled 973-district catalog (100% offline)
        val instantDistricts = com.example.data.TurkeyDistrictsCatalog.normalizeDistrictsForProvince(
            province = province,
            diyanetEntries = emptyList(),
            sehirId = province.diyanetSehirId
        )
        _uiState.update {
            it.copy(
                pickerProvince = province,
                pickerDistricts = instantDistricts,
                pickerDistrict = null,
                pickerLocalities = emptyList(),
                pickerMapLat = province.latitude,
                pickerMapLon = province.longitude,
                isResolvingMapCoords = false,
                isLoadingLocalities = false,
                placeSearchQuery = "",
                placeSearchResults = emptyList(),
                isSearchingPlaces = false,
                isLoadingDistricts = false
            )
        }
    }

    fun selectDistrictForLocalities(district: DistrictOption) {
        liveSearchJob?.cancel()
        loadLocalitiesJob?.cancel()
        mapCoordResolveJob?.cancel()
        val centerItem = com.example.data.TurkeySettlementRepository.createCenterLocality(district)
        // 0 ms lookup: check already-loaded district polygon centroid FIRST, then local settlement cache
        val boundaryCoord = com.example.data.TurkeyBoundaryRepository.peekDistrictBoundary(
            plateCode = district.province.plateCode,
            districtName = district.name,
            provinceName = district.province.province
        )?.let { feat ->
            com.example.ui.components.WebMercator.worldYToLat(feat.centerWy.toDouble()) to
                com.example.ui.components.WebMercator.worldXToLon(feat.centerWx.toDouble())
        }
        val cachedCoord = boundaryCoord ?: container.settlementRepository.peekCachedCoordinates(
            province = district.province,
            districtName = district.name,
            localityName = null
        )
        _uiState.update {
            it.copy(
                pickerProvince = district.province,
                pickerDistrict = district,
                pickerLocalities = listOf(centerItem),
                pickerMapLat = cachedCoord?.first ?: district.province.latitude,
                pickerMapLon = cachedCoord?.second ?: district.province.longitude,
                isResolvingMapCoords = false,
                placeSearchQuery = "",
                placeSearchResults = emptyList(),
                isSearchingPlaces = false,
                isLoadingLocalities = true
            )
        }
        if (cachedCoord == null) {
            mapCoordResolveJob = viewModelScope.launch {
                val resolved = runCatching {
                    container.settlementRepository.resolveCoordinatesForPlace(
                        province = district.province,
                        districtName = district.name,
                        localityName = null
                    )
                }.getOrNull()
                if (resolved != null &&
                    _uiState.value.pickerDistrict?.name == district.name &&
                    _uiState.value.pickerProvince?.plateCode == district.province.plateCode
                ) {
                    _uiState.update {
                        it.copy(
                            pickerMapLat = resolved.first,
                            pickerMapLon = resolved.second,
                            isResolvingMapCoords = false
                        )
                    }
                }
            }
        }
        loadLocalitiesJob = viewModelScope.launch {
            try {
                val localities = container.settlementRepository.loadLocalitiesForDistrict(district)
                if (_uiState.value.pickerDistrict?.name == district.name &&
                    _uiState.value.pickerProvince?.plateCode == district.province.plateCode
                ) {
                    _uiState.update {
                        it.copy(
                            pickerLocalities = localities.ifEmpty { listOf(centerItem) },
                            isLoadingLocalities = false
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w("VakitViewModel", "Locality load failed, keeping district center", t)
                if (_uiState.value.pickerDistrict?.name == district.name) {
                    _uiState.update { it.copy(isLoadingLocalities = false) }
                }
            }
        }
    }

    fun clearSelectedDistrictInPicker() {
        liveSearchJob?.cancel()
        loadLocalitiesJob?.cancel()
        mapCoordResolveJob?.cancel()
        val province = _uiState.value.pickerProvince
        _uiState.update {
            it.copy(
                pickerDistrict = null,
                pickerLocalities = emptyList(),
                pickerMapLat = province?.latitude,
                pickerMapLon = province?.longitude,
                isResolvingMapCoords = false,
                isLoadingLocalities = false,
                placeSearchQuery = "",
                placeSearchResults = emptyList(),
                isSearchingPlaces = false
            )
        }
        // If user jumped directly to Step 3 from global search, ensure Step 2 districts are populated
        if (province != null && _uiState.value.pickerDistricts.isEmpty()) {
            selectProvinceForDistricts(province)
        }
    }

    fun clearSelectedProvinceInPicker() {
        liveSearchJob?.cancel()
        loadDistrictsJob?.cancel()
        loadLocalitiesJob?.cancel()
        mapCoordResolveJob?.cancel()
        _uiState.update {
            it.copy(
                pickerProvince = null,
                pickerDistricts = emptyList(),
                pickerDistrict = null,
                pickerLocalities = emptyList(),
                pickerMapLat = null,
                pickerMapLon = null,
                isResolvingMapCoords = false,
                placeSearchQuery = "",
                placeSearchResults = emptyList(),
                isSearchingPlaces = false,
                isLoadingDistricts = false,
                isLoadingLocalities = false
            )
        }
    }

    fun confirmPlaceSearchResult(
        result: PlaceSearchResult,
        onComplete: () -> Unit = {}
    ) {
        if (result.isProvinceDrilldown) {
            selectProvinceForDistricts(result.province)
            return
        }
        if (result.isDistrictDrilldown && !result.districtName.isNullOrBlank()) {
            val districtOpt = DistrictOption(
                ilceId = null,
                sehirId = result.province.diyanetSehirId,
                name = result.districtName,
                province = result.province
            )
            selectDistrictForLocalities(districtOpt)
            return
        }
        val candidateCity = result.province.copy(
            district = result.districtName,
            locality = result.localityName,
            latitude = result.latitude,
            longitude = result.longitude,
            diyanetIlceId = null
        )
        saveAndSyncLocation(candidateCity, onComplete)
    }

    private fun resolveInitialDistrictIlceId(district: DistrictOption): String? {
        if (!district.ilceId.isNullOrBlank()) return district.ilceId
        val isProvinceCenter = district.name.equals("Merkez", ignoreCase = true) ||
            district.name.equals(district.province.province, ignoreCase = true)
        return if (isProvinceCenter) district.province.diyanetIlceId else null
    }

    fun confirmDistrictSelection(
        district: DistrictOption,
        onComplete: () -> Unit = {}
    ) {
        val candidateCity = district.province.copy(
            district = district.name,
            locality = null,
            diyanetSehirId = district.sehirId ?: district.province.diyanetSehirId,
            diyanetIlceId = resolveInitialDistrictIlceId(district)
        )
        saveAndSyncLocation(candidateCity, onComplete)
    }

    fun confirmLocalitySelection(
        locality: LocalityOption,
        onComplete: () -> Unit = {}
    ) {
        val district = locality.district
        val currentMapLat = _uiState.value.pickerMapLat
        val currentMapLon = _uiState.value.pickerMapLon
        val candidateCity = district.province.copy(
            district = district.name,
            locality = if (locality.kind == LocalityKind.CENTER) null else locality.name,
            latitude = locality.latitude ?: currentMapLat ?: district.province.latitude,
            longitude = locality.longitude ?: currentMapLon ?: district.province.longitude,
            diyanetSehirId = district.sehirId ?: district.province.diyanetSehirId,
            diyanetIlceId = resolveInitialDistrictIlceId(district)
        )
        saveAndSyncLocation(candidateCity, onComplete)
    }

    private fun saveAndSyncLocation(
        candidateCity: TurkishCity,
        onComplete: () -> Unit
    ) {
        if (_uiState.value.isSavingLocation) return
        liveSearchJob?.cancel()
        loadDistrictsJob?.cancel()
        loadLocalitiesJob?.cancel()
        annualSyncJob?.cancel()
        saveLocationJob?.cancel()
        saveLocationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSavingLocation = true,
                    isSyncingAnnual = false,
                    annualSyncProgress = AnnualSyncProgress()
                )
            }
            var finalCity = candidateCity
            var daysSaved = 0
            try {
                val (enrichedCity, syncResult) = container.prayerRepository.resolveAndSyncAtLeast30Days(
                    city = candidateCity,
                    pruneOtherCities = true
                )
                finalCity = enrichedCity
                daysSaved = syncResult.getOrDefault(0)
                // Single-city policy: ensure previous city's rows are immediately deleted
                runCatching { container.prayerRepository.retainOnlyCity(enrichedCity.cacheKey) }
                runCatching { container.prayerRepository.pruneExpiredDays() }
                container.preferencesRepository.saveSelectedLocation(enrichedCity, markSetupComplete = true)
                lastAutoSyncedCacheKey = enrichedCity.cacheKey
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isSavingLocation = false) }
                throw ce
            } catch (t: Throwable) {
                Log.e("VakitViewModel", "Location sync failed; falling back to local save", t)
                runCatching {
                    container.preferencesRepository.saveSelectedLocation(candidateCity, markSetupComplete = true)
                }
            }

            val msg = if (daysSaved >= 28) {
                "${finalCity.displayName} için $daysSaved günlük Diyanet vakitleri kaydedildi"
            } else {
                "${finalCity.displayName} ayarlandı (internet gelince 30 günlük Diyanet vakti yenilenecek)"
            }

            _uiState.update {
                it.copy(
                    isSavingLocation = false,
                    pickerProvince = null,
                    pickerDistricts = emptyList(),
                    pickerDistrict = null,
                    pickerLocalities = emptyList(),
                    isLoadingLocalities = false,
                    placeSearchQuery = "",
                    placeSearchResults = emptyList(),
                    isSearchingPlaces = false,
                    statusMessage = msg
                )
            }
            onComplete()
        }
    }

    // --- 5-Step Android OOBE Setup Wizard Flows (non-blocking background Diyanet sync) ---

    fun selectPlaceDuringOnboarding(result: PlaceSearchResult) {
        if (result.isProvinceDrilldown) {
            selectProvinceForDistricts(result.province)
            return
        }
        if (result.isDistrictDrilldown && !result.districtName.isNullOrBlank()) {
            val districtOpt = DistrictOption(
                ilceId = null,
                sehirId = result.province.diyanetSehirId,
                name = result.districtName,
                province = result.province
            )
            selectDistrictForLocalities(districtOpt)
            return
        }
        val candidateCity = result.province.copy(
            district = result.districtName,
            locality = result.localityName,
            latitude = result.latitude,
            longitude = result.longitude,
            diyanetIlceId = null
        )
        saveLocationDuringOnboardingAsync(candidateCity)
    }

    fun selectLocalityDuringOnboarding(locality: LocalityOption) {
        val district = locality.district
        val currentMapLat = _uiState.value.pickerMapLat
        val currentMapLon = _uiState.value.pickerMapLon
        val localityName = if (locality.kind == LocalityKind.CENTER) null else locality.name
        val cachedCoord = container.settlementRepository.peekCachedCoordinates(
            province = district.province,
            districtName = district.name,
            localityName = localityName
        )
        val initialLat = locality.latitude ?: cachedCoord?.first ?: currentMapLat ?: district.province.latitude
        val initialLon = locality.longitude ?: cachedCoord?.second ?: currentMapLon ?: district.province.longitude
        val candidateCity = district.province.copy(
            district = district.name,
            locality = localityName,
            latitude = initialLat,
            longitude = initialLon,
            diyanetSehirId = district.sehirId ?: district.province.diyanetSehirId,
            diyanetIlceId = resolveInitialDistrictIlceId(district)
        )
        saveLocationDuringOnboardingAsync(
            candidateCity = candidateCity,
            needsPreciseCoordLookup = locality.latitude == null && cachedCoord == null
        )
    }

    private fun saveLocationDuringOnboardingAsync(
        candidateCity: TurkishCity,
        needsPreciseCoordLookup: Boolean = false
    ) {
        liveSearchJob?.cancel()
        loadDistrictsJob?.cancel()
        loadLocalitiesJob?.cancel()
        mapCoordResolveJob?.cancel()
        saveLocationJob?.cancel()
        saveLocationJob = viewModelScope.launch {
            try {
                // Save immediately so UI updates instantly and wizard stays open
                container.preferencesRepository.saveSelectedLocation(
                    city = candidateCity,
                    markSetupComplete = false
                )
                _uiState.update {
                    it.copy(
                        selectedCity = candidateCity,
                        onboardingLocationConfirmed = true,
                        isOnboardingBackgroundSyncing = true,
                        pickerMapLat = candidateCity.latitude,
                        pickerMapLon = candidateCity.longitude,
                        isResolvingMapCoords = needsPreciseCoordLookup,
                        isLoadingLocalities = false,
                        placeSearchQuery = "",
                        placeSearchResults = emptyList(),
                        isSearchingPlaces = false
                    )
                }
                var workingCity = candidateCity
                if (needsPreciseCoordLookup) {
                    val precise = runCatching {
                        container.settlementRepository.resolveCoordinatesForPlace(
                            province = candidateCity,
                            districtName = candidateCity.district,
                            localityName = candidateCity.locality
                        )
                    }.getOrNull()
                    if (precise != null) {
                        workingCity = candidateCity.copy(
                            latitude = precise.first,
                            longitude = precise.second
                        )
                        _uiState.update {
                            it.copy(
                                selectedCity = workingCity,
                                pickerMapLat = precise.first,
                                pickerMapLon = precise.second,
                                isResolvingMapCoords = false
                            )
                        }
                        runCatching {
                            container.preferencesRepository.saveSelectedLocation(
                                city = workingCity,
                                markSetupComplete = _uiState.value.preferences.hasCompletedSetup
                            )
                        }
                    } else {
                        _uiState.update { it.copy(isResolvingMapCoords = false) }
                    }
                }
                // Silently resolve Diyanet ID, prune any previous city, & prefetch 30 days in background
                val (enrichedCity, _) = container.prayerRepository.resolveAndSyncAtLeast30Days(
                    city = workingCity,
                    pruneOtherCities = true
                )
                runCatching { container.prayerRepository.retainOnlyCity(enrichedCity.cacheKey) }
                if (enrichedCity.diyanetIlceId != workingCity.diyanetIlceId ||
                    enrichedCity.diyanetSehirId != workingCity.diyanetSehirId
                ) {
                    container.preferencesRepository.saveSelectedLocation(
                        city = enrichedCity,
                        markSetupComplete = _uiState.value.preferences.hasCompletedSetup
                    )
                }
                lastAutoSyncedCacheKey = enrichedCity.cacheKey
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w("VakitViewModel", "Onboarding background location sync failed", t)
            } finally {
                _uiState.update {
                    it.copy(
                        isOnboardingBackgroundSyncing = false,
                        isResolvingMapCoords = false
                    )
                }
            }
        }
    }

    fun resetOnboardingLocationConfirmed() {
        clearSelectedProvinceInPicker()
        _uiState.update { it.copy(onboardingLocationConfirmed = false) }
    }

    /**
     * Steps back one level from the confirmed location card during onboarding
     * while preserving the user's province/district drilldown stack.
     */
    fun stepBackFromOnboardingLocationConfirmed() {
        val current = _uiState.value
        val activeProvince = current.pickerProvince ?: TurkeyCitiesData.findByPlateCode(current.selectedCity.plateCode)
        val activeDistrict = current.pickerDistrict
        _uiState.update {
            it.copy(
                onboardingLocationConfirmed = false,
                pickerProvince = activeProvince,
                pickerDistrict = activeDistrict,
                pickerMapLat = if (activeDistrict != null) current.selectedCity.latitude else activeProvince.latitude,
                pickerMapLon = if (activeDistrict != null) current.selectedCity.longitude else activeProvince.longitude,
                isResolvingMapCoords = false
            )
        }
        if (current.pickerDistricts.isEmpty() && activeDistrict == null) {
            selectProvinceForDistricts(activeProvince)
        }
    }

    fun completeOnboardingWizard() {
        stopAudioPreview()
        viewModelScope.launch {
            container.preferencesRepository.markSetupCompleted()
            refreshDeviceCompatibility()
            _uiState.update {
                it.copy(
                    isReplayingOnboarding = false,
                    onboardingLocationConfirmed = true
                )
            }
        }
    }

    fun reopenOnboardingWizard() {
        stopAudioPreview()
        clearSelectedProvinceInPicker()
        _uiState.update {
            it.copy(
                isReplayingOnboarding = true,
                onboardingLocationConfirmed = true
            )
        }
    }

    fun dismissReplayOnboarding() {
        stopAudioPreview()
        _uiState.update { it.copy(isReplayingOnboarding = false) }
    }

    /**
     * Full factory reset: wipes all saved preferences (location, ezan sounds, volume, reminders,
     * auto-silent, theme, elderly reading mode, setup flag) and launches the 5-step OOBE setup
     * wizard from Step 1 as if the app were freshly installed.
     */
    fun resetAppToFreshInstall() {
        stopAudioPreview()
        liveSearchJob?.cancel()
        annualSyncJob?.cancel()
        EzanAudioFocusPlayer.stop()
        PrayerAlarmScheduler.invalidateScheduleCache()
        lastAutoSyncedCacheKey = null
        lastWidgetFingerprint = null
        viewModelScope.launch {
            val freshRuntime = withContext(Dispatchers.IO) {
                LiveCountdownNotificationHelper.cancel(app)
                PrayerAutoSilentManager.restorePreviousState(app)
                container.prayerRepository.clearAllPrayerCache()
                container.preferencesRepository.resetAllToDefaults()
                PrayerAutoSilentManager.getRuntimeState(app)
            }
            _uiState.update {
                it.copy(
                    isSyncingAnnual = false,
                    annualSyncProgress = AnnualSyncProgress(),
                    isReplayingOnboarding = false,
                    onboardingLocationConfirmed = false,
                    isOnboardingBackgroundSyncing = false,
                    pickerProvince = null,
                    pickerDistrict = null,
                    pickerDistricts = emptyList(),
                    pickerLocalities = emptyList(),
                    pickerMapLat = null,
                    pickerMapLon = null,
                    isResolvingMapCoords = false,
                    placeSearchQuery = "",
                    placeSearchResults = emptyList(),
                    isSearchingPlaces = false,
                    autoSilentRuntime = freshRuntime,
                    statusMessage = null
                )
            }
        }
    }

    fun detectLocationAndOpenDistricts() {
        if (_uiState.value.isDetectingLocation) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDetectingLocation = true) }
            try {
                val result = container.cityLocationResolver.detectCurrentTurkishLocation()
                _uiState.update { it.copy(isDetectingLocation = false) }
                when (result) {
                    is com.example.location.LocationDetectionResult.Success -> {
                        val districts = com.example.data.TurkeyDistrictsCatalog.normalizeDistrictsForProvince(
                            province = result.province,
                            diyanetEntries = emptyList(),
                            sehirId = result.province.diyanetSehirId
                        )
                        val matchedDistrict = result.districtName?.let { detectedDist ->
                            districts.firstOrNull { d ->
                                com.example.data.TurkishSearchMatcher.normalize(d.name) ==
                                    com.example.data.TurkishSearchMatcher.normalize(detectedDist)
                            }
                        }
                        if (matchedDistrict != null) {
                            _uiState.update {
                                it.copy(
                                    pickerProvince = result.province,
                                    pickerDistricts = districts,
                                    statusMessage = "Konum bulundu: ${result.province.province} · ${matchedDistrict.name}"
                                )
                            }
                            selectDistrictForLocalities(matchedDistrict)
                        } else {
                            selectProvinceForDistricts(result.province)
                            _uiState.update {
                                it.copy(
                                    statusMessage = "Konum bulundu: ${result.province.province}"
                                )
                            }
                        }
                    }

                    com.example.location.LocationDetectionResult.LocationServicesDisabled -> {
                        _uiState.update {
                            it.copy(
                                statusMessage = "Konum servisi (GPS) kapalı. Lütfen cihaz ayarlarından konumu açın."
                            )
                        }
                    }

                    com.example.location.LocationDetectionResult.PermissionRequired -> {
                        _uiState.update {
                            it.copy(
                                statusMessage = "Konum izni gerekli. Aşağıdan il veya ilçe arayabilirsiniz."
                            )
                        }
                    }

                    com.example.location.LocationDetectionResult.Unavailable -> {
                        _uiState.update {
                            it.copy(
                                statusMessage = "Konum sinyali alınamadı. Aşağıdan il veya ilçe arayabilirsiniz."
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isDetectingLocation = false) }
                throw ce
            } catch (t: Throwable) {
                Log.w("VakitViewModel", "GPS location detection error", t)
                _uiState.update {
                    it.copy(
                        isDetectingLocation = false,
                        statusMessage = "Konum alınamadı. Aşağıdan il veya ilçe seçebilirsiniz."
                    )
                }
            }
        }
    }

    fun reportLocationPermissionDenied() {
        _uiState.update {
            it.copy(
                isDetectingLocation = false,
                statusMessage = "Konum izni verilmedi. Aşağıdan il, ilçe veya köy arayabilirsiniz."
            )
        }
    }

    fun setTravelAutoLocationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setTravelAutoLocationEnabled(enabled)
            if (enabled) {
                _uiState.update {
                    it.copy(
                        statusMessage = "Seyahat Modu açıldı. Şehir değiştiğinde vakitler otomatik güncellenecek."
                    )
                }
                if (container.cityLocationResolver.hasLocationPermission()) {
                    quickRefreshLocationFromGps(isAutomaticTravelCheck = true)
                }
            } else {
                _uiState.update {
                    it.copy(statusMessage = "Seyahat Modu kapatıldı.")
                }
            }
        }
    }

    /**
     * Play-policy-compliant foreground Travel Mode check: runs quietly on ON_START when enabled,
     * with a 5-minute cooldown so switching apps does not drain battery or spam GPS.
     */
    fun checkTravelLocationOnForeground() {
        val state = _uiState.value
        if (!state.isPreferencesLoaded || !state.preferences.hasCompletedSetup) return
        if (!state.preferences.travelAutoLocationEnabled) return
        if (state.isDetectingLocation) return
        if (!container.cityLocationResolver.hasLocationPermission()) return
        val now = System.currentTimeMillis()
        if (now - state.preferences.lastTravelLocationCheckMillis < TRAVEL_CHECK_COOLDOWN_MS) return
        quickRefreshLocationFromGps(isAutomaticTravelCheck = true)
    }

    /**
     * One-tap GPS location refresh (from Qibla or Settings) OR automatic Travel Mode update.
     * Resolves exact Turkish province/district/locality + Diyanet IDs, saves location, syncs
     * official 30-day Diyanet prayer times, and refreshes alarms/widgets automatically.
     */
    fun quickRefreshLocationFromGps(isAutomaticTravelCheck: Boolean = false) {
        if (_uiState.value.isDetectingLocation) return
        viewModelScope.launch {
            if (!isAutomaticTravelCheck) {
                _uiState.update { it.copy(isDetectingLocation = true) }
            }
            try {
                if (isAutomaticTravelCheck) {
                    container.preferencesRepository.recordTravelLocationCheck(System.currentTimeMillis())
                }
                val result = container.cityLocationResolver.detectCurrentTurkishLocation()
                when (result) {
                    is com.example.location.LocationDetectionResult.Success -> {
                        val current = _uiState.value.selectedCity
                        val movedKm = DiyanetPrayerCalculator.distanceKm(
                            current.latitude,
                            current.longitude,
                            result.latitude,
                            result.longitude
                        )
                        val provinceChanged = !current.province.equals(result.province.province, ignoreCase = true)
                        val resolvedDistrict = result.districtName?.takeIf { it.isNotBlank() }
                        val currentDistrict = current.district?.takeIf { it.isNotBlank() } ?: current.province
                        val districtChanged = resolvedDistrict != null &&
                            !currentDistrict.equals(resolvedDistrict, ignoreCase = true)

                        if (isAutomaticTravelCheck &&
                            !provinceChanged &&
                            !districtChanged &&
                            movedKm < TRAVEL_DISTANCE_THRESHOLD_KM
                        ) {
                            return@launch
                        }

                        val districts = runCatching {
                            container.prayerRepository.loadDistrictsForProvince(result.province)
                        }.getOrDefault(emptyList())
                        val matchedDistrict = resolvedDistrict?.let { det ->
                            districts.firstOrNull { d ->
                                com.example.data.TurkishSearchMatcher.normalize(d.name) ==
                                    com.example.data.TurkishSearchMatcher.normalize(det)
                            }
                        }

                        val resolvedDistrictName = matchedDistrict?.name ?: resolvedDistrict ?: result.province.province
                        val normalizedDistrict = com.example.data.TurkishSearchMatcher.normalize(resolvedDistrictName)
                        val normalizedProvince = com.example.data.TurkishSearchMatcher.normalize(result.province.province)
                        val isProvinceCenter = normalizedDistrict == "merkez" || normalizedDistrict == normalizedProvince
                        val updatedCity = result.province.copy(
                            district = resolvedDistrictName,
                            locality = result.localityName,
                            latitude = result.latitude,
                            longitude = result.longitude,
                            diyanetSehirId = matchedDistrict?.sehirId ?: result.province.diyanetSehirId,
                            diyanetIlceId = matchedDistrict?.ilceId
                                ?: if (isProvinceCenter) result.province.diyanetIlceId else null
                        )

                        container.preferencesRepository.saveSelectedLocation(
                            city = updatedCity,
                            markSetupComplete = true
                        )
                        _uiState.update {
                            it.copy(
                                selectedCity = updatedCity,
                                isDetectingLocation = false,
                                statusMessage = if (isAutomaticTravelCheck) {
                                    "Seyahat Modu: Konum ${updatedCity.displayName} olarak güncellendi"
                                } else {
                                    "Konum yenilendi: ${updatedCity.displayName}"
                                }
                            )
                        }

                        val (enrichedCity, _) = container.prayerRepository.resolveAndSyncAtLeast30Days(
                            city = updatedCity,
                            pruneOtherCities = true
                        )
                        runCatching { container.prayerRepository.retainOnlyCity(enrichedCity.cacheKey) }
                        if (enrichedCity.diyanetIlceId != updatedCity.diyanetIlceId ||
                            enrichedCity.diyanetSehirId != updatedCity.diyanetSehirId
                        ) {
                            container.preferencesRepository.saveSelectedLocation(
                                city = enrichedCity,
                                markSetupComplete = true
                            )
                        }
                        lastAutoSyncedCacheKey = enrichedCity.cacheKey
                    }

                    com.example.location.LocationDetectionResult.LocationServicesDisabled -> {
                        if (!isAutomaticTravelCheck) {
                            _uiState.update {
                                it.copy(
                                    isDetectingLocation = false,
                                    statusMessage = "Konum servisi (GPS) kapalı. Lütfen cihaz ayarlarından konumu açın."
                                )
                            }
                        }
                    }

                    com.example.location.LocationDetectionResult.PermissionRequired -> {
                        if (!isAutomaticTravelCheck) {
                            _uiState.update {
                                it.copy(
                                    isDetectingLocation = false,
                                    statusMessage = "Konum yenilemek için konum izni gerekli."
                                )
                            }
                        }
                    }

                    com.example.location.LocationDetectionResult.Unavailable -> {
                        if (!isAutomaticTravelCheck) {
                            _uiState.update {
                                it.copy(
                                    isDetectingLocation = false,
                                    statusMessage = "GPS sinyali alınamadı. Açık alanda tekrar deneyin."
                                )
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                if (!isAutomaticTravelCheck) {
                    _uiState.update { it.copy(isDetectingLocation = false) }
                }
                throw ce
            } catch (t: Throwable) {
                Log.w("VakitViewModel", "Quick GPS refresh failed", t)
                if (!isAutomaticTravelCheck) {
                    _uiState.update {
                        it.copy(
                            isDetectingLocation = false,
                            statusMessage = "Konum güncellenemedi. Lütfen tekrar deneyin."
                        )
                    }
                }
            } finally {
                if (!isAutomaticTravelCheck) {
                    _uiState.update { it.copy(isDetectingLocation = false) }
                }
            }
        }
    }

    companion object {
        internal const val TRAVEL_DISTANCE_THRESHOLD_KM = 15.0
        private const val TRAVEL_CHECK_COOLDOWN_MS = 5 * 60_000L
    }

    fun shiftImsakiyeMonth(deltaMonths: Int) {
        val (curY, curM) = _selectedMonthYear.value
        val cal = Calendar.getInstance(DiyanetPrayerCalculator.turkeyTimeZone).apply {
            set(Calendar.YEAR, curY)
            set(Calendar.MONTH, curM - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        val newY = cal.get(Calendar.YEAR)
        val newM = cal.get(Calendar.MONTH) + 1
        _selectedMonthYear.value = newY to newM
        _uiState.update { it.copy(imsakiyeYear = newY, imsakiyeMonth = newM) }
    }

    fun syncDiyanet30Days(userInitiated: Boolean = true) {
        val state = _uiState.value
        if (state.isSyncing || state.isSyncingAnnual) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            try {
                val (enrichedCity, result) = container.prayerRepository.resolveAndSyncAtLeast30Days(
                    city = state.selectedCity,
                    pruneOtherCities = true
                )
                if (enrichedCity.diyanetIlceId != state.selectedCity.diyanetIlceId) {
                    container.preferencesRepository.saveSelectedLocation(enrichedCity, markSetupComplete = true)
                }
                val days = result.getOrDefault(0)
                if (result.isSuccess && days > 0) {
                    container.preferencesRepository.recordBackgroundSyncTimestamp(System.currentTimeMillis())
                }
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        statusMessage = if (userInitiated) {
                            if (result.isSuccess && days > 0) {
                                "${enrichedCity.displayName} · $days günlük resmi Diyanet vakti kaydedildi"
                            } else {
                                "İnternet bağlantısı yok · Cihazdaki önbellek kullanılıyor"
                            }
                        } else {
                            it.statusMessage
                        }
                    )
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isSyncing = false) }
                throw ce
            } catch (t: Throwable) {
                Log.w("VakitViewModel", "30-day sync failed", t)
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        statusMessage = if (userInitiated) {
                            "Vakit güncellemesi tamamlanamadı · Kayıtlı önbellek kullanılıyor"
                        } else {
                            it.statusMessage
                        }
                    )
                }
            }
        }
    }

    fun syncAnnualDiyanetCache() {
        val state = _uiState.value
        if (state.isSyncingAnnual || state.isSyncing) return
        annualSyncJob?.cancel()
        annualSyncJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSyncingAnnual = true,
                    annualSyncProgress = AnnualSyncProgress(
                        isRunning = true,
                        completedSteps = 0,
                        totalSteps = 13,
                        currentLabel = "Resmi 30 günlük Diyanet alınıyor..."
                    )
                )
            }
            try {
                val (enrichedCity, result) = container.prayerRepository.syncAnnualDiyanetCache(
                    city = state.selectedCity,
                    monthsAhead = 12,
                    onProgress = { progress ->
                        _uiState.update { cur -> cur.copy(annualSyncProgress = progress) }
                    }
                )
                if (enrichedCity.diyanetIlceId != state.selectedCity.diyanetIlceId) {
                    container.preferencesRepository.saveSelectedLocation(enrichedCity, markSetupComplete = true)
                }
                val totalDays = result.getOrDefault(0)
                if (result.isSuccess && totalDays > 0) {
                    container.preferencesRepository.recordBackgroundSyncTimestamp(System.currentTimeMillis())
                }
                _uiState.update {
                    it.copy(
                        isSyncingAnnual = false,
                        annualSyncProgress = AnnualSyncProgress(),
                        statusMessage = if (result.isSuccess && totalDays > 0) {
                            "${enrichedCity.displayName} · $totalDays günlük yıllık önbellek hazır"
                        } else {
                            "İnternet bağlantısı yok · Mevcut önbellek korunuyor"
                        }
                    )
                }
            } catch (_: CancellationException) {
                val savedDays = _uiState.value.cacheDiagnostics.totalUpcomingDays
                _uiState.update {
                    it.copy(
                        isSyncingAnnual = false,
                        annualSyncProgress = AnnualSyncProgress(),
                        statusMessage = if (savedDays > 0) {
                            "İndirme durduruldu · $savedDays gün çevrimdışı korundu"
                        } else {
                            "Yıllık indirme iptal edildi"
                        }
                    )
                }
            } catch (t: Throwable) {
                Log.w("VakitViewModel", "Annual cache sync failed", t)
                _uiState.update {
                    it.copy(
                        isSyncingAnnual = false,
                        annualSyncProgress = AnnualSyncProgress(),
                        statusMessage = "Yıllık indirme tamamlanamadı · Mevcut önbellek korunuyor"
                    )
                }
            } finally {
                annualSyncJob = null
            }
        }
    }

    fun cancelAnnualDiyanetSync() {
        val job = annualSyncJob ?: return
        _uiState.update {
            it.copy(
                annualSyncProgress = it.annualSyncProgress.copy(
                    isCancelling = true,
                    currentLabel = "Durduruluyor..."
                )
            )
        }
        job.cancel()
    }

    fun clearOfflinePrayerCache() {
        annualSyncJob?.cancel()
        viewModelScope.launch {
            runCatching { container.prayerRepository.clearAllPrayerCache() }
            lastAutoSyncedCacheKey = _uiState.value.selectedCity.cacheKey
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    isSyncingAnnual = false,
                    annualSyncProgress = AnnualSyncProgress(),
                    statusMessage = "Tüm çevrimdışı önbellek temizlendi · Cihaz içi yedek hesaplama aktif"
                )
            }
        }
    }

    fun clearOfficial30DayCache() {
        viewModelScope.launch {
            val deleted = runCatching { container.prayerRepository.clearOfficial30DayCache() }.getOrDefault(0)
            lastAutoSyncedCacheKey = _uiState.value.selectedCity.cacheKey
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    statusMessage = if (deleted > 0) {
                        "30 günlük Diyanet verisi silindi ($deleted gün)"
                    } else {
                        "Silinecek 30 günlük Diyanet verisi bulunamadı"
                    }
                )
            }
        }
    }

    fun clearAnnualCache() {
        annualSyncJob?.cancel()
        viewModelScope.launch {
            val deleted = runCatching { container.prayerRepository.clearAnnualCache() }.getOrDefault(0)
            lastAutoSyncedCacheKey = _uiState.value.selectedCity.cacheKey
            _uiState.update {
                it.copy(
                    isSyncingAnnual = false,
                    annualSyncProgress = AnnualSyncProgress(),
                    statusMessage = if (deleted > 0) {
                        "Yıllık çevrimdışı veri silindi ($deleted gün)"
                    } else {
                        "Silinecek yıllık çevrimdışı veri bulunamadı"
                    }
                )
            }
        }
    }

    fun syncCurrentImsakiyeMonth() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            try {
                val result = container.prayerRepository.syncSpecificMonth(
                    city = state.selectedCity,
                    year = state.imsakiyeYear,
                    month1Based = state.imsakiyeMonth
                )
                val days = result.getOrDefault(0)
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        statusMessage = if (result.isSuccess && days > 0) {
                            "${state.selectedCity.displayName} Diyanet takvimi güncellendi ($days gün)"
                        } else {
                            "İnternet bağlantısı yok · Kayıtlı vakitler gösteriliyor"
                        }
                    )
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isSyncing = false) }
                throw ce
            } catch (t: Throwable) {
                Log.w("VakitViewModel", "Imsakiye month sync failed", t)
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        statusMessage = "İmsakiye güncellenemedi · Kayıtlı vakitler gösteriliyor"
                    )
                }
            }
        }
    }

    fun cyclePrayerAlertMode(prayerType: PrayerType) {
        val prefs = _uiState.value.preferences
        val current = prefs.alertConfigs[prayerType] ?: PrayerAlertConfig(prayerType)
        val nextMode = current.alertMode.next()
        viewModelScope.launch {
            container.preferencesRepository.setPrayerOnTimeMode(prayerType, nextMode)
        }
    }

    fun setPrayerOnTimeMode(prayerType: PrayerType, mode: AlertMode) {
        viewModelScope.launch {
            container.preferencesRepository.setPrayerOnTimeMode(prayerType, mode)
        }
    }

    fun updatePrayerAlert(config: PrayerAlertConfig) {
        viewModelScope.launch {
            container.preferencesRepository.updatePrayerAlert(config)
            _uiState.update {
                it.copy(statusMessage = "${config.prayerType.turkishName} bildirimi kaydedildi")
            }
        }
    }

    fun applyBuiltInSoundToAll(soundId: String, title: String) {
        viewModelScope.launch {
            container.preferencesRepository.applySoundToAllPrayers(soundId = soundId)
            _uiState.update {
                it.copy(statusMessage = "Tüm vakitlere uygulandı: $title")
            }
        }
    }

    fun applySystemRingtone(uri: Uri?, targetPrayer: PrayerType?) {
        if (uri == null) return
        viewModelScope.launch {
            val title = withContext(Dispatchers.IO) {
                runCatching {
                    RingtoneManager.getRingtone(app, uri)?.getTitle(app)
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Özel Telefon Sesi"
            }
            if (targetPrayer == null) {
                container.preferencesRepository.applySoundToAllPrayers(
                    soundId = "custom",
                    customUri = uri.toString(),
                    customName = title
                )
                _uiState.update { it.copy(statusMessage = "Telefon sesi tüm vakitlere atandı: $title") }
            } else {
                val existing = _uiState.value.preferences.alertConfigs[targetPrayer]
                    ?: PrayerAlertConfig(targetPrayer)
                container.preferencesRepository.updatePrayerAlert(
                    existing.copy(
                        alertMode = AlertMode.SOUND,
                        customRingtoneUri = uri.toString(),
                        customRingtoneName = title
                    )
                )
                _uiState.update {
                    it.copy(statusMessage = "${targetPrayer.turkishName} için seçildi: $title")
                }
            }
        }
    }

    fun applyCustomAudioFile(uri: Uri?, targetPrayer: PrayerType?) {
        if (uri == null) return
        viewModelScope.launch {
            val displayTitle = withContext(Dispatchers.IO) {
                resolveAudioFileDisplayName(uri)
            }
            if (targetPrayer == null) {
                container.preferencesRepository.applySoundToAllPrayers(
                    soundId = "custom_audio",
                    customUri = uri.toString(),
                    customName = displayTitle
                )
                _uiState.update {
                    it.copy(statusMessage = "Özel ezan kaydı tüm vakitlere atandı: $displayTitle")
                }
            } else {
                val existing = _uiState.value.preferences.alertConfigs[targetPrayer]
                    ?: PrayerAlertConfig(targetPrayer)
                container.preferencesRepository.updatePrayerAlert(
                    existing.copy(
                        alertMode = AlertMode.SOUND,
                        customRingtoneUri = uri.toString(),
                        customRingtoneName = displayTitle
                    )
                )
                _uiState.update {
                    it.copy(statusMessage = "${targetPrayer.turkishName} için seçildi: $displayTitle")
                }
            }
        }
    }

    fun resetCustomAudioToDefaultMakam() {
        stopAudioPreview()
        viewModelScope.launch {
            container.preferencesRepository.resetAllCustomAudioToDefaultMakam()
            _uiState.update {
                it.copy(statusMessage = "Tüm vakitler dahili makam seslerine döndürüldü")
            }
        }
    }

    private fun resolveAudioFileDisplayName(uri: Uri): String {
        val queriedName = runCatching {
            app.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
        val raw = queriedName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "Özel Ezan Dosyası"
        return raw.replace(Regex("\\.(mp3|wav|m4a|ogg|aac|flac)$", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { "Özel Ezan Dosyası" }
    }

    fun toggleBuiltInPreview(soundId: String) {
        val prefs = _uiState.value.preferences
        container.audioPreviewPlayer.toggleBuiltInPreview(
            soundId = soundId,
            useAlarmStream = prefs.useAlarmAudioStream,
            volumePercent = prefs.ezanVolumePercent
        )
    }

    fun toggleCustomAudioPreview(uriString: String) {
        val prefs = _uiState.value.preferences
        container.audioPreviewPlayer.toggleCustomUriPreview(
            uriString = uriString,
            useAlarmStream = prefs.useAlarmAudioStream,
            volumePercent = prefs.ezanVolumePercent
        )
    }

    fun previewCurrentEzanVolume() {
        val state = _uiState.value
        val prefs = state.preferences
        val next = state.countdown.nextPrayer
        val cfg = prefs.alertConfigs[next]
            ?: prefs.alertConfigs[PrayerType.OGLE]
            ?: PrayerAlertConfig(PrayerType.OGLE)
        val fadeSecs = if (prefs.fadeInEzanEnabled) prefs.fadeInDurationSeconds else 0
        val customUri = cfg.customRingtoneUri?.takeIf { it.isNotBlank() }
        if (customUri != null) {
            container.audioPreviewPlayer.toggleCustomUriPreview(
                uriString = customUri,
                useAlarmStream = prefs.useAlarmAudioStream,
                volumePercent = prefs.ezanVolumePercent,
                fadeInDurationSeconds = fadeSecs
            )
        } else {
            container.audioPreviewPlayer.toggleBuiltInPreview(
                soundId = cfg.soundId,
                useAlarmStream = prefs.useAlarmAudioStream,
                volumePercent = prefs.ezanVolumePercent,
                fadeInDurationSeconds = fadeSecs
            )
        }
    }

    fun previewFadeInEzan() {
        val state = _uiState.value
        val prefs = state.preferences
        val cfg = prefs.alertConfigs[PrayerType.IMSAK]
            ?: prefs.alertConfigs[PrayerType.OGLE]
            ?: PrayerAlertConfig(PrayerType.IMSAK)
        val fadeSecs = prefs.fadeInDurationSeconds.coerceIn(5, 15)
        val customUri = cfg.customRingtoneUri?.takeIf { it.isNotBlank() }
        if (customUri != null) {
            container.audioPreviewPlayer.toggleCustomUriPreview(
                uriString = customUri,
                useAlarmStream = prefs.useAlarmAudioStream,
                volumePercent = prefs.ezanVolumePercent,
                fadeInDurationSeconds = fadeSecs
            )
        } else {
            container.audioPreviewPlayer.toggleBuiltInPreview(
                soundId = cfg.soundId,
                useAlarmStream = prefs.useAlarmAudioStream,
                volumePercent = prefs.ezanVolumePercent,
                fadeInDurationSeconds = fadeSecs
            )
        }
    }

    fun stopAudioPreview() {
        container.audioPreviewPlayer.stop()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            container.preferencesRepository.setThemeMode(mode)
        }
    }

    fun setElderlyReadingMode(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setElderlyReadingMode(enabled)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Büyük Yazı / Kolay Okuma modu açıldı"
                    } else {
                        "Standart yazı boyutuna dönüldü"
                    }
                )
            }
        }
    }

    fun setAppBrightnessEnabled(enabled: Boolean) {
        val percent = _uiState.value.preferences.appBrightnessPercent.coerceIn(
            UserPreferences.APP_BRIGHTNESS_MIN,
            UserPreferences.APP_BRIGHTNESS_MAX
        )
        viewModelScope.launch {
            container.preferencesRepository.setAppBrightnessEnabled(enabled)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Sabit ekran parlaklığı açıldı (%$percent)"
                    } else {
                        "Sistem parlaklığına dönüldü"
                    }
                )
            }
        }
    }

    fun setAppBrightnessPercent(percent: Int) {
        val clamped = percent.coerceIn(
            UserPreferences.APP_BRIGHTNESS_MIN,
            UserPreferences.APP_BRIGHTNESS_MAX
        )
        viewModelScope.launch {
            container.preferencesRepository.setAppBrightnessPercent(clamped)
        }
    }

    fun setEzanVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(
            UserPreferences.EZAN_VOLUME_MIN,
            UserPreferences.EZAN_VOLUME_MAX
        )
        viewModelScope.launch {
            container.preferencesRepository.setEzanVolumePercent(clamped)
        }
    }

    fun setFadeInEzanEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setFadeInEzanEnabled(enabled)
            val secs = _uiState.value.preferences.fadeInDurationSeconds
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Artarak yükselen ses açıldı ($secs sn içinde kademeli yükselir)"
                    } else {
                        "Artarak yükselen ses kapatıldı"
                    }
                )
            }
        }
    }

    fun setFadeInDurationSeconds(seconds: Int) {
        viewModelScope.launch {
            container.preferencesRepository.setFadeInDurationSeconds(seconds)
            _uiState.update {
                it.copy(statusMessage = "Ses yükselme süresi $seconds saniye olarak ayarlandı")
            }
        }
    }

    fun setFadeInImsakOnly(imsakOnly: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setFadeInImsakOnly(imsakOnly)
            _uiState.update {
                it.copy(
                    statusMessage = if (imsakOnly) {
                        "Artarak yükselen ses yalnızca İmsak ve Sahur için geçerli"
                    } else {
                        "Artarak yükselen ses tüm vakitlerde uygulanacak"
                    }
                )
            }
        }
    }

    fun setUseAlarmAudioStream(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setUseAlarmAudioStream(enabled)
            _uiState.update {
                it.copy(
                    volumeMaxSteps = EzanAudioFocusPlayer.getHardwareVolumeStepCount(
                        app,
                        useAlarmStream = enabled
                    )
                )
            }
        }
    }

    fun setUseAlarmClockForPrayers(enabled: Boolean) {
        viewModelScope.launch {
            PrayerAlarmScheduler.invalidateScheduleCache()
            container.preferencesRepository.setUseAlarmClockForPrayers(enabled)
            if (enabled) {
                container.preferencesRepository.setUseAlarmAudioStream(true)
                container.preferencesRepository.setFullScreenSilenceEnabled(true)
            }
            _uiState.update {
                it.copy(
                    volumeMaxSteps = if (enabled) {
                        EzanAudioFocusPlayer.getHardwareVolumeStepCount(app, useAlarmStream = true)
                    } else {
                        it.volumeMaxSteps
                    },
                    statusMessage = if (enabled) {
                        "Çalar Saat alarm modu açıldı · Titreşim/sessizde ve derin uykuda bile tam ekran çalar"
                    } else {
                        "Standart Tam Zamanlı Alarm moduna geçildi"
                    }
                )
            }
        }
    }

    fun setPauseEzanDuringCall(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setPauseEzanDuringCall(enabled)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Görüşme sırasında ezan otomatik durdurulacak (AudioFocus)"
                    } else {
                        "Görüşmede ezanı otomatik durdurma kapatıldı"
                    }
                )
            }
        }
    }

    fun setSilenceEzanOnFlip(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setSilenceEzanOnFlip(enabled)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Telefonu yüzüstü çevirince ezan anında susturulacak"
                    } else {
                        "Ters çevirerek ezanı susturma kapatıldı"
                    }
                )
            }
        }
    }

    fun setSilenceEzanOnVolumeKey(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setSilenceEzanOnVolumeKey(enabled)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Ses tuşuna basınca ezan anında susturulacak"
                    } else {
                        "Ses tuşuyla ezanı susturma kapatıldı"
                    }
                )
            }
        }
    }

    fun setSilenceEzanOnPowerKey(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setSilenceEzanOnPowerKey(enabled)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Güç tuşuna basınca ezan anında susturulacak"
                    } else {
                        "Güç tuşuyla ezanı susturma kapatıldı"
                    }
                )
            }
        }
    }

    fun setBackgroundAutoRefreshEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setBackgroundAutoRefreshEnabled(enabled)
            com.example.work.DiyanetWorkScheduler.syncSchedule(app, enabled)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Wi-Fi ve şarjda sessiz otomatik Diyanet güncellemesi açıldı"
                    } else {
                        "Arka planda otomatik önbellek güncellemesi kapatıldı"
                    }
                )
            }
        }
    }

    fun requestPinHomeWidget(
        style: com.example.widget.VakitWidgetStyle = com.example.widget.VakitWidgetStyle.ADAPTIVE
    ) {
        val requested = com.example.widget.VakitWidgetProvider.requestPinWidget(app, style)
        _uiState.update {
            it.copy(
                statusMessage = if (requested) {
                    "${style.title} ekleme penceresi açıldı"
                } else {
                    "Ana ekranda boş bir alana basılı tutup Widget'lar menüsünden '${style.title}' aracını ekleyin"
                }
            )
        }
    }

    fun setTemkinOffset(minutes: Int) {
        viewModelScope.launch {
            container.preferencesRepository.setTemkinOffsetMinutes(minutes)
        }
    }

    fun setAutoSilentEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setAutoSilentEnabled(enabled)
            if (!enabled) {
                val fridayEnabled = _uiState.value.preferences.fridayAutoSilentEnabled
                val (restored, runtimeAfter) = withContext(Dispatchers.IO) {
                    PrayerAutoSilentManager.cancelDeferredSilentAlarm(app)
                    val activeBefore = PrayerAutoSilentManager.getRuntimeState(app)
                    val shouldRestore = activeBefore.isActive &&
                        (!activeBefore.isFridaySilent || !fridayEnabled)
                    val restoredState = if (shouldRestore) {
                        PrayerAutoSilentManager.restorePreviousState(app)
                    } else {
                        null
                    }
                    restoredState to PrayerAutoSilentManager.getRuntimeState(app)
                }
                _uiState.update {
                    it.copy(
                        autoSilentRuntime = runtimeAfter,
                        statusMessage = if (restored != null) {
                            "Otomatik sessiz kapatıldı · Telefon ${restored.previousModeTurkishLabel} moduna döndürüldü"
                        } else {
                            "Namazda otomatik sessiz mod kapatıldı"
                        }
                    )
                }
            } else {
                val dur = _uiState.value.preferences.autoSilentDurationMinutes
                val hasPolicy = withContext(Dispatchers.IO) {
                    PrayerAutoSilentManager.hasNotificationPolicyAccess(app)
                }
                _uiState.update {
                    it.copy(
                        hasDndPolicyAccess = hasPolicy,
                        statusMessage = if (hasPolicy) {
                            "Ezan vakitlerinde telefon $dur dk sessize alınıp eski haline dönecek"
                        } else {
                            "Tam sessiz mod için Rahatsız Etme iznini verin"
                        }
                    )
                }
            }
        }
    }

    fun setAutoSilentDurationMinutes(minutes: Int) {
        viewModelScope.launch {
            container.preferencesRepository.setAutoSilentDurationMinutes(minutes)
            _uiState.update {
                it.copy(statusMessage = "Otomatik sessiz süresi $minutes dakika olarak ayarlandı")
            }
        }
    }

    fun setPreReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setPreReminderEnabled(enabled)
            val mins = _uiState.value.preferences.defaultPreReminderMinutes
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Vakit öncesi uyarılar açıldı ($mins dk önce)"
                    } else {
                        "Tüm vakit öncesi uyarılar kapatıldı"
                    }
                )
            }
        }
    }

    fun applyPreReminderMinutesToAll(minutes: Int) {
        viewModelScope.launch {
            container.preferencesRepository.applyPreReminderToAllPrayers(minutes)
            _uiState.update {
                it.copy(statusMessage = "Tüm vakitlere ön hatırlatma uygulandı ($minutes dk önce)")
            }
        }
    }

    fun toggleSinglePrayerPreReminder(prayerType: PrayerType, enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.toggleSinglePrayerPreReminder(prayerType, enabled)
            val mins = _uiState.value.preferences.alertConfigs[prayerType]?.preReminderMinutes
                ?.takeIf { it > 0 } ?: _uiState.value.preferences.defaultPreReminderMinutes
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "${prayerType.turkishName} için $mins dk önce hatırlatma açıldı"
                    } else {
                        "${prayerType.turkishName} ön hatırlatması kapatıldı"
                    }
                )
            }
        }
    }

    fun applyPreReminderModeToAll(mode: AlertMode) {
        viewModelScope.launch {
            container.preferencesRepository.applyPreReminderModeToAllPrayers(mode)
            _uiState.update {
                it.copy(
                    statusMessage = if (mode == AlertMode.VIBRATE) {
                        "Vakit öncesi uyarılar titreşim olarak ayarlandı"
                    } else {
                        "Vakit öncesi uyarılar sesli olarak ayarlandı"
                    }
                )
            }
        }
    }

    fun applyPreReminderSoundToAll(soundId: String, title: String) {
        viewModelScope.launch {
            container.preferencesRepository.applyPreReminderSoundToAllPrayers(soundId)
            _uiState.update {
                it.copy(statusMessage = "Vakit öncesi uyarı sesi seçildi: $title")
            }
        }
    }

    fun setFridayReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setFridayReminderEnabled(enabled)
            val prefs = _uiState.value.preferences
            val mins = prefs.fridayReminderMinutes
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        if (prefs.fridayMuteOgleOnTime) {
                            "Cuma modu açıldı · $mins dk önce uyarır, Cuma vaktinde ezan çalmaz"
                        } else {
                            "Cuma öncesi özel hatırlatma açıldı ($mins dk önce)"
                        }
                    } else {
                        "Cuma özel modu kapatıldı · Cuma günleri normal Öğle ayarı geçerli"
                    }
                )
            }
        }
    }

    fun setFridayReminderMinutes(minutes: Int) {
        viewModelScope.launch {
            container.preferencesRepository.setFridayReminderMinutes(minutes)
            _uiState.update {
                it.copy(statusMessage = "Cuma hatırlatması $minutes dakika önce olarak ayarlandı")
            }
        }
    }

    fun setFridayMuteOgleOnTime(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setFridayMuteOgleOnTime(enabled)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Cuma günü Öğle vaktinde ezan ve bildirim susturulacak"
                    } else {
                        "Cuma günü Öğle vaktinde normal ezan da çalacak"
                    }
                )
            }
        }
    }

    fun setFridayReminderMode(mode: AlertMode) {
        viewModelScope.launch {
            container.preferencesRepository.setFridayReminderMode(mode)
            _uiState.update {
                it.copy(
                    statusMessage = if (mode == AlertMode.VIBRATE) {
                        "Cuma hatırlatması titreşim olarak ayarlandı"
                    } else {
                        "Cuma hatırlatması sesli olarak ayarlandı"
                    }
                )
            }
        }
    }

    fun setFridayReminderSoundId(soundId: String, title: String) {
        viewModelScope.launch {
            container.preferencesRepository.setFridayReminderSoundId(soundId)
            _uiState.update {
                it.copy(statusMessage = "Cuma hatırlatma sesi seçildi: $title")
            }
        }
    }

    fun setFridayAutoSilentEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setFridayAutoSilentEnabled(enabled)
            val dur = _uiState.value.preferences.fridayAutoSilentDurationMinutes
            val autoSilentOn = _uiState.value.preferences.autoSilentEnabled
            val hasPolicy = withContext(Dispatchers.IO) {
                PrayerAutoSilentManager.hasNotificationPolicyAccess(app)
            }
            if (!enabled) {
                val (restored, runtimeAfter) = withContext(Dispatchers.IO) {
                    PrayerAutoSilentManager.cancelDeferredSilentAlarm(app)
                    val activeBefore = PrayerAutoSilentManager.getRuntimeState(app)
                    val shouldRestore = activeBefore.isActive &&
                        (activeBefore.isFridaySilent || !autoSilentOn)
                    val restoredState = if (shouldRestore) {
                        PrayerAutoSilentManager.restorePreviousState(app)
                    } else {
                        null
                    }
                    restoredState to PrayerAutoSilentManager.getRuntimeState(app)
                }
                _uiState.update {
                    it.copy(
                        hasDndPolicyAccess = hasPolicy,
                        autoSilentRuntime = runtimeAfter,
                        statusMessage = if (restored != null) {
                            "Cuma sessiz modu kapatıldı · Telefon ${restored.previousModeTurkishLabel} moduna döndürüldü"
                        } else {
                            "Cuma ezanında sessize alma kapatıldı"
                        }
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        hasDndPolicyAccess = hasPolicy,
                        statusMessage = if (hasPolicy) {
                            "Cuma ezanında telefon $dur dk sessize alınıp eski haline dönecek"
                        } else {
                            "Cuma sessiz modu için Rahatsız Etme iznini verin"
                        }
                    )
                }
            }
        }
    }

    fun setFridayAutoSilentDurationMinutes(minutes: Int) {
        viewModelScope.launch {
            container.preferencesRepository.setFridayAutoSilentDurationMinutes(minutes)
            _uiState.update {
                it.copy(statusMessage = "Cuma namazı sessiz süresi $minutes dakika olarak ayarlandı")
            }
        }
    }

    fun triggerAutoSilentNowForTest() {
        val dur = _uiState.value.preferences.autoSilentDurationMinutes
        viewModelScope.launch {
            val (hasPolicy, ok, runtime) = withContext(Dispatchers.IO) {
                val policy = PrayerAutoSilentManager.hasNotificationPolicyAccess(app)
                val activated = PrayerAutoSilentManager.activateAutoSilent(
                    context = app,
                    durationMinutes = dur,
                    label = "Manuel deneme"
                )
                Triple(policy, activated, PrayerAutoSilentManager.getRuntimeState(app))
            }
            _uiState.update {
                it.copy(
                    hasDndPolicyAccess = hasPolicy,
                    autoSilentRuntime = runtime,
                    statusMessage = if (ok) {
                        "Telefon $dur dk sessize alındı · Önceki mod (${runtime.previousModeTurkishLabel}) kaydedildi"
                    } else {
                        "Sessize alınamadı · Lütfen Rahatsız Etme izni verin"
                    }
                )
            }
        }
    }

    fun restorePhoneRingerNow() {
        viewModelScope.launch {
            val (restored, runtime) = withContext(Dispatchers.IO) {
                val restoredState = PrayerAutoSilentManager.restorePreviousState(app)
                restoredState to PrayerAutoSilentManager.getRuntimeState(app)
            }
            _uiState.update {
                it.copy(
                    autoSilentRuntime = runtime,
                    statusMessage = if (restored != null) {
                        "Telefon önceki haline (${restored.previousModeTurkishLabel}) döndürüldü"
                    } else {
                        "Telefon zaten normal modda"
                    }
                )
            }
        }
    }

    fun sendTestNotification(): Boolean {
        stopAudioPreview()
        val hasPerm = PrayerNotificationHelper.hasNotificationPermission(app)
        if (!hasPerm) {
            _uiState.update {
                it.copy(statusMessage = "Önce bildirim izni vermeniz gerekiyor")
            }
            return false
        }
        val state = _uiState.value
        val next = state.countdown.nextPrayer
        val config = state.preferences.alertConfigs[next] ?: PrayerAlertConfig(next)
        viewModelScope.launch {
            val (sent, callActive, ringerMutedWithoutAlarmStream) = withContext(Dispatchers.IO) {
                val posted = PrayerNotificationHelper.showPrayerNotification(
                    context = app,
                    prayerType = next,
                    cityName = state.selectedCity.displayName,
                    prayerTime = state.todayTimes.timeFor(next),
                    config = config,
                    useAlarmStream = state.preferences.useAlarmAudioStream,
                    isPreReminder = false,
                    isTest = true,
                    pauseDuringCall = state.preferences.pauseEzanDuringCall,
                    silenceOnFlip = state.preferences.silenceEzanOnFlip,
                    silenceOnVolumeKey = state.preferences.silenceEzanOnVolumeKey,
                    silenceOnPowerKey = state.preferences.silenceEzanOnPowerKey,
                    ezanVolumePercent = state.preferences.ezanVolumePercent,
                    fullScreenSilenceEnabled = state.preferences.fullScreenSilenceEnabled,
                    fadeInDurationSeconds = if (state.preferences.fadeInEzanEnabled) {
                        state.preferences.fadeInDurationSeconds
                    } else {
                        0
                    }
                )
                val am = app.getSystemService(android.media.AudioManager::class.java)
                val inCall = state.preferences.pauseEzanDuringCall && EzanAudioFocusPlayer.isCallInProgress(app)
                val muted = !state.preferences.useAlarmAudioStream &&
                    am != null &&
                    am.ringerMode != android.media.AudioManager.RINGER_MODE_NORMAL
                Triple(posted, inCall, muted)
            }
            _uiState.update {
                it.copy(
                    statusMessage = when {
                        !sent -> "Önce bildirim izni vermeniz gerekiyor"
                        callActive -> "Test bildirimi sessiz gönderildi (Aktif arama algılandı)"
                        ringerMutedWithoutAlarmStream ->
                            "Test bildirimi gönderildi (Telefon sessiz/titreşimde · Susturma Seçenekleri'nden \"Telefon Sessizdeyken de Çal\"ı açın)"
                        else -> "Test bildirimi gönderildi (${config.effectiveSoundLabel})"
                    }
                )
            }
        }
        return true
    }

    /**
     * Schedules a real OS [android.app.AlarmManager.setAlarmClock] test alarm 10 seconds in the
     * future so the user can lock the screen or switch to another app and verify end-to-end
     * background + full-screen alarm delivery through [com.example.alarm.PrayerAlarmReceiver].
     */
    fun scheduleRealTestAlarm10s() {
        stopAudioPreview()
        val state = _uiState.value
        val next = state.countdown.nextPrayer
        val cityName = state.selectedCity.displayName
        val prayerTime = state.todayTimes.timeFor(next)
        viewModelScope.launch {
            val scheduled = withContext(Dispatchers.IO) {
                PrayerAlarmScheduler.scheduleRealTestAlarmInSeconds(
                    context = app,
                    prayerType = next,
                    cityName = cityName,
                    prayerTime = prayerTime,
                    delaySeconds = 10
                )
            }
            _uiState.update {
                it.copy(
                    statusMessage = if (scheduled) {
                        "10 sn sonra gerçek tam ekran alarm çalacak · Şimdi ekranı kilitleyip veya başka uygulamaya geçip test edebilirsiniz"
                    } else {
                        "Test alarmı kurulamadı · Lütfen Tam Zamanlı Alarm iznini kontrol edin"
                    }
                )
            }
        }
    }

    fun previewSilenceScreen() {
        stopAudioPreview()
        val state = _uiState.value
        val next = state.countdown.nextPrayer
        val baseConfig = state.preferences.alertConfigs[next] ?: PrayerAlertConfig(next)
        val effectiveConfig = baseConfig.copy(alertMode = AlertMode.SOUND)
        val soundUri = PrayerNotificationHelper.resolveSoundUri(app, effectiveConfig) ?: return
        val fadeSecs = if (state.preferences.fadeInEzanEnabled) state.preferences.fadeInDurationSeconds else 0
        val playbackInfo = com.example.audio.ActiveEzanPlayback(
            prayerType = next,
            title = "${next.turkishName} Vakti",
            subtitle = state.selectedCity.displayName,
            timeDisplay = state.todayTimes.timeFor(next),
            soundLabel = effectiveConfig.effectiveSoundLabel,
            notificationId = -1,
            isTest = true,
            silenceOnFlipEnabled = state.preferences.silenceEzanOnFlip,
            silenceOnVolumeKeyEnabled = state.preferences.silenceEzanOnVolumeKey,
            silenceOnPowerKeyEnabled = state.preferences.silenceEzanOnPowerKey,
            fadeInDurationSeconds = fadeSecs
        )
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                EzanAudioFocusPlayer.play(
                    context = app,
                    soundUri = soundUri,
                    useAlarmStream = state.preferences.useAlarmAudioStream,
                    pauseDuringCall = state.preferences.pauseEzanDuringCall,
                    silenceOnFlip = state.preferences.silenceEzanOnFlip,
                    silenceOnVolumeKey = state.preferences.silenceEzanOnVolumeKey,
                    silenceOnPowerKey = state.preferences.silenceEzanOnPowerKey,
                    volumePercent = state.preferences.ezanVolumePercent,
                    playbackInfo = playbackInfo,
                    bypassRingerSilent = true,
                    fadeInDurationSeconds = fadeSecs,
                    minimumDurationMs = EzanAudioFocusPlayer.resolveMinimumAlarmDurationMs(isTest = true)
                )
            }
            if (result == com.example.audio.EzanPlaybackStartResult.SUPPRESSED_FOR_CALL) {
                _uiState.update {
                    it.copy(statusMessage = "Aktif telefon görüşmesi nedeniyle Sustur önizlemesi duraklatıldı")
                }
            }
        }
    }

    fun silenceActivePlayback() {
        EzanAudioFocusPlayer.stop(com.example.audio.EzanStopReason.USER_BUTTON)
    }

    fun setFullScreenSilenceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setFullScreenSilenceEnabled(enabled)
        }
    }

    fun setLiveCountdownNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setLiveCountdownNotificationEnabled(enabled)
            if (!enabled) {
                LiveCountdownNotificationHelper.cancel(app)
                _uiState.update { it.copy(statusMessage = "Bildirim çubuğu geri sayımı kapatıldı") }
            } else {
                val hasNotif = PrayerNotificationHelper.hasNotificationPermission(app)
                _uiState.update {
                    it.copy(
                        hasNotificationPermission = hasNotif,
                        canPostPromotedLiveUpdates = LiveCountdownNotificationHelper.canPostPromotedLiveUpdates(app),
                        statusMessage = if (hasNotif) {
                            "Canlı geri sayım bildirim çubuğuna eklendi"
                        } else {
                            "Geri sayım için bildirim izni gerekiyor"
                        }
                    )
                }
            }
        }
    }

    fun setLiveNotificationStyle(style: com.example.model.LiveNotificationStyle) {
        viewModelScope.launch {
            container.preferencesRepository.setLiveNotificationStyle(style)
        }
    }

    fun setLiveNotificationPromotedEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val currentPrefs = _uiState.value.preferences
            container.preferencesRepository.setLiveNotificationPromotedEnabled(enabled)
            if (enabled) {
                if (!currentPrefs.liveCountdownNotificationEnabled) {
                    container.preferencesRepository.setLiveCountdownNotificationEnabled(true)
                }
                if (currentPrefs.liveNotificationStyle != com.example.model.LiveNotificationStyle.PROGRESS) {
                    container.preferencesRepository.setLiveNotificationStyle(
                        com.example.model.LiveNotificationStyle.PROGRESS
                    )
                }
                if (!currentPrefs.liveNotificationShowOnLockScreen) {
                    container.preferencesRepository.setLiveNotificationShowOnLockScreen(true)
                }
            }
            val canPromoted = LiveCountdownNotificationHelper.canPostPromotedLiveUpdates(app)
            val canHyperFocus = com.example.alarm.HyperIslandHelper.canShowFocusNotifications(app)
            val isXiaomi = com.example.alarm.HyperIslandHelper.isXiaomiHyperOsDevice()
            val capsuleProfile = com.example.alarm.LiveCapsulePlatformHelper.detectCurrentProfile()
            val supportsA16 = LiveCountdownNotificationHelper.supportsAndroid16LiveUpdates()
            _uiState.update {
                it.copy(
                    canPostPromotedLiveUpdates = canPromoted,
                    canShowHyperOsFocus = canHyperFocus,
                    isXiaomiHyperOsDevice = isXiaomi,
                    liveCapsuleProfile = capsuleProfile,
                    statusMessage = when {
                        !enabled -> "Dinamik Ada kapatıldı"
                        supportsA16 && !canPromoted ->
                            "Dinamik Ada açıldı · Sistem ayarından Canlı Güncellemeler iznini onaylayın"
                        isXiaomi && !canHyperFocus && !canPromoted ->
                            "Dinamik Ada açıldı · Bildirim ayarından Odak Bildirimleri ve Kayan Bildirimler'i kontrol edin"
                        else -> "Dinamik Ada etkinleştirildi"
                    }
                )
            }
        }
    }

    fun setLiveNotificationPinToTop(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setLiveNotificationPinToTop(enabled)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Canlı bildirim listenin en üstünde tutulacak"
                    } else {
                        "Canlı bildirim standart sırada gösterilecek"
                    }
                )
            }
        }
    }

    fun setLiveNotificationShowCity(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setLiveNotificationShowCity(enabled)
        }
    }

    fun setLiveNotificationShowNextTime(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setLiveNotificationShowNextTime(enabled)
        }
    }

    fun setLiveNotificationShowQuickActions(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setLiveNotificationShowQuickActions(enabled)
        }
    }

    fun setLiveNotificationShowOnLockScreen(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setLiveNotificationShowOnLockScreen(enabled)
        }
    }

    fun requestPinMuteShortcut() {
        val requested = com.example.shortcuts.AppShortcutManager.requestPinMuteTodayShortcut(app)
        _uiState.update {
            it.copy(
                statusMessage = if (requested) {
                    "\"Bugünlük Sustur\" kısayolu ana ekrana ekleniyor"
                } else {
                    "Başlatıcınız otomatik sabitlemeyi desteklemiyor. Uygulama simgesine uzun basarak kısayola ulaşabilirsiniz."
                }
            )
        }
    }

    fun setHomeDayOffset(offset: Int) {
        val clamped = if (_uiState.value.preferences.showHomeDaySwitcher) {
            offset.coerceIn(-1, 1)
        } else {
            0
        }
        _uiState.update { it.copy(selectedHomeDayOffset = clamped) }
    }

    fun setShowHomeDaySwitcher(enabled: Boolean) {
        if (!enabled) {
            _uiState.update { it.copy(selectedHomeDayOffset = 0) }
        }
        viewModelScope.launch {
            container.preferencesRepository.setShowHomeDaySwitcher(enabled)
        }
    }

    private fun resolveTodayIso(): String {
        val st = _uiState.value
        return st.todayIso.ifBlank {
            val now = DiyanetPrayerCalculator.nowInTurkey()
            DiyanetPrayerCalculator.formatIsoDate(
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH) + 1,
                now.get(Calendar.DAY_OF_MONTH)
            )
        }
    }

    fun toggleMuteToday() {
        val st = _uiState.value
        val todayIso = resolveTodayIso()
        val turningOn = !st.preferences.isGloballyMuted(todayIso)
        if (turningOn) {
            EzanAudioFocusPlayer.stop()
            stopAudioPreview()
        }
        viewModelScope.launch {
            PrayerAlarmScheduler.invalidateScheduleCache()
            if (turningOn) {
                container.preferencesRepository.setMutedUntilDateIso(todayIso)
            } else {
                container.preferencesRepository.clearAllTemporaryMutes()
            }
            _uiState.update {
                it.copy(
                    statusMessage = if (turningOn) {
                        "Bugünlük tüm sesler kapatıldı · Yarın otomatik açılır"
                    } else {
                        "Sesli uyarılar tekrar açıldı"
                    }
                )
            }
        }
    }

    fun muteForHours(hours: Int) {
        val safeHours = hours.coerceIn(1, 12)
        val untilMillis = System.currentTimeMillis() + safeHours * 60L * 60_000L
        EzanAudioFocusPlayer.stop()
        stopAudioPreview()
        viewModelScope.launch {
            PrayerAlarmScheduler.invalidateScheduleCache()
            container.preferencesRepository.setMutedUntilEpochMillis(untilMillis)
            _uiState.update {
                it.copy(statusMessage = "$safeHours saatliğine sessize alındı")
            }
        }
    }

    fun setMuteTwoHoursEnabled(enabled: Boolean) {
        if (enabled) {
            muteForHours(2)
        } else {
            viewModelScope.launch {
                PrayerAlarmScheduler.invalidateScheduleCache()
                container.preferencesRepository.setMutedUntilEpochMillis(0L)
                _uiState.update {
                    it.copy(statusMessage = "2 saatlik susturma kapatıldı")
                }
            }
        }
    }

    fun muteNextPrayerOnly() {
        val st = _uiState.value
        val todayIso = resolveTodayIso()
        val target = st.countdown.nextPrayer
        EzanAudioFocusPlayer.stop()
        stopAudioPreview()
        viewModelScope.launch {
            PrayerAlarmScheduler.invalidateScheduleCache()
            container.preferencesRepository.setPrayerSkippedToday(target, todayIso, skipped = true)
            _uiState.update {
                it.copy(statusMessage = "${target.turkishName} vakti bugünlük atlandı")
            }
        }
    }

    fun setSkipNextPrayerEnabled(enabled: Boolean) {
        val st = _uiState.value
        val todayIso = resolveTodayIso()
        val target = st.countdown.nextPrayer
        if (enabled) {
            EzanAudioFocusPlayer.stop()
            stopAudioPreview()
        }
        viewModelScope.launch {
            PrayerAlarmScheduler.invalidateScheduleCache()
            container.preferencesRepository.setPrayerSkippedToday(target, todayIso, skipped = enabled)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "${target.turkishName} vakti bugünlük atlandı"
                    } else {
                        "${target.turkishName} vakti tekrar açıldı"
                    }
                )
            }
        }
    }

    fun toggleSkipPrayerToday(type: PrayerType) {
        val st = _uiState.value
        val todayIso = resolveTodayIso()
        val currentlySkipped = st.preferences.isPrayerSkippedToday(type, todayIso)
        val nextSkipped = !currentlySkipped
        if (nextSkipped) {
            EzanAudioFocusPlayer.stop()
            stopAudioPreview()
        }
        viewModelScope.launch {
            PrayerAlarmScheduler.invalidateScheduleCache()
            container.preferencesRepository.setPrayerSkippedToday(type, todayIso, skipped = nextSkipped)
            _uiState.update {
                it.copy(
                    statusMessage = if (nextSkipped) {
                        "${type.turkishName} bugünlük atlandı · Yarın normal çalar"
                    } else {
                        "${type.turkishName} bugün için tekrar açıldı"
                    }
                )
            }
        }
    }

    fun unmuteAllTemporary() {
        viewModelScope.launch {
            PrayerAlarmScheduler.invalidateScheduleCache()
            container.preferencesRepository.clearAllTemporaryMutes()
            _uiState.update {
                it.copy(statusMessage = "Tüm geçici susturmalar kaldırıldı")
            }
        }
    }

    fun setPrayerAlertMode(type: PrayerType, mode: AlertMode) {
        viewModelScope.launch {
            PrayerAlarmScheduler.invalidateScheduleCache()
            container.preferencesRepository.setPrayerOnTimeMode(type, mode)
        }
    }

    fun setFastingViewMode(mode: FastingViewMode) {
        viewModelScope.launch {
            container.preferencesRepository.setFastingViewMode(mode)
        }
    }

    fun toggleFastingQuickView() {
        val st = _uiState.value
        val nextMode = if (st.isFastingViewActive) {
            if (st.isRamadanToday) FastingViewMode.FORCE_STANDARD else FastingViewMode.AUTO
        } else {
            if (st.isRamadanToday) FastingViewMode.AUTO else FastingViewMode.FORCE_FASTING
        }
        setFastingViewMode(nextMode)
    }

    fun setSahurAlarmEnabled(enabled: Boolean) {
        viewModelScope.launch {
            PrayerAlarmScheduler.invalidateScheduleCache()
            container.preferencesRepository.setSahurAlarmEnabled(enabled)
            val mins = _uiState.value.preferences.sahurAlarmMinutesBeforeImsak
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Sahur zili açıldı · İmsaktan $mins dk önce"
                    } else {
                        "Sahur zili kapatıldı"
                    }
                )
            }
        }
    }

    fun setSahurAlarmMinutesBeforeImsak(minutes: Int) {
        viewModelScope.launch {
            PrayerAlarmScheduler.invalidateScheduleCache()
            container.preferencesRepository.setSahurAlarmMinutesBeforeImsak(minutes)
            _uiState.update {
                it.copy(statusMessage = "Sahur zili İmsaktan $minutes dk önce olarak ayarlandı")
            }
        }
    }

    fun setSahurAlarmSoundId(soundId: String) {
        viewModelScope.launch {
            container.preferencesRepository.setSahurAlarmSoundId(soundId)
        }
    }

    fun setAnimationLevel(level: AnimationLevel) {
        viewModelScope.launch {
            container.preferencesRepository.setAnimationLevel(level)
        }
    }

    fun setPerformanceMode(mode: com.example.model.PerformanceMode) {
        viewModelScope.launch {
            container.preferencesRepository.setPerformanceMode(mode)
            com.example.widget.VakitWidgetProvider.requestUpdateAll(getApplication<Application>())
        }
    }

    fun setLaunchSplashSpeed(speed: com.example.model.LaunchSplashSpeed) {
        viewModelScope.launch {
            container.preferencesRepository.setLaunchSplashSpeed(speed)
        }
    }

    fun setLaunchSplashPalette(palette: com.example.model.LaunchSplashPalette) {
        viewModelScope.launch {
            container.preferencesRepository.setLaunchSplashPalette(palette)
        }
    }

    fun cycleThemeMode() {
        val current = _uiState.value.preferences.themeMode
        val next = when (current) {
            ThemeMode.DYNAMIC -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.DYNAMIC
        }
        setThemeMode(next)
    }

    fun toggleOemStepCompleted(stepId: String, completed: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.toggleCompletedOemStep(stepId, completed)
        }
    }

    fun setSpecialDayCardsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setSpecialDayCardsEnabled(enabled)
        }
    }

    fun markSpecialDayCardSeen(cardId: String) {
        viewModelScope.launch {
            container.preferencesRepository.markSpecialDayCardSeen(cardId)
        }
    }

    fun clearSeenSpecialDayCards() {
        viewModelScope.launch {
            container.preferencesRepository.clearSeenSpecialDayCards()
            _uiState.update {
                it.copy(statusMessage = "Görülen özel gün kartları sıfırlandı")
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        countdownTickerJob?.cancel()
        sideEffectsJob?.cancel()
        deviceCompatJob?.cancel()
        liveSearchJob?.cancel()
        loadDistrictsJob?.cancel()
        loadLocalitiesJob?.cancel()
        saveLocationJob?.cancel()
        annualSyncJob?.cancel()
        container.audioPreviewPlayer.stop()
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VakitViewModel(application) as T
        }
    }
}
