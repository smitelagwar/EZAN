package com.example.ui

import android.app.Application
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

data class VakitUiState(
    val isPreferencesLoaded: Boolean = false,
    val selectedCity: TurkishCity = TurkeyCitiesData.defaultCity,
    val preferences: UserPreferences = UserPreferences(),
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
    val placeSearchQuery: String = "",
    val placeSearchResults: List<PlaceSearchResult> = emptyList(),
    val isSearchingPlaces: Boolean = false,
    val isSavingLocation: Boolean = false,
    val playingSoundId: String? = null,
    val hasNotificationPermission: Boolean = true,
    val canScheduleExactAlarms: Boolean = true,
    val canUseFullScreenIntent: Boolean = true,
    val hasDndPolicyAccess: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = true,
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

    val isFastingViewActive: Boolean
        get() = preferences.isFastingViewActive(isRamadanToday)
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
    private var annualSyncJob: Job? = null
    private var countdownTickerJob: Job? = null

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<VakitUiState> = _uiState.asStateFlow()

    init {
        refreshDeviceCompatibility()
        observePreferencesAndTimetables()
        observeAudioPreview()
    }

    private fun buildInitialState(): VakitUiState {
        val now = DiyanetPrayerCalculator.nowInTurkey()
        val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val city = TurkeyCitiesData.defaultCity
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
        val monthList = DiyanetPrayerCalculator.calculateMonth(
            city,
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH) + 1
        )
        val isRamadan = DiyanetPrayerCalculator.isRamadanDate(now, today.hijriDisplay)
        return VakitUiState(
            selectedCity = city,
            todayTimes = today,
            tomorrowTimes = tmrw,
            countdown = DiyanetPrayerCalculator.computeCountdown(today, tmrw, now),
            volumeMaxSteps = EzanAudioFocusPlayer.getHardwareVolumeStepCount(app, useAlarmStream = false),
            isRamadanToday = isRamadan,
            fastingCountdown = DiyanetPrayerCalculator.computeFastingCountdown(today, tmrw, now),
            imsakiyeYear = now.get(Calendar.YEAR),
            imsakiyeMonth = now.get(Calendar.MONTH) + 1,
            monthlyTimes = monthList,
            todayIso = today.dateIso,
            holidays = DiyanetPrayerCalculator.upcomingReligiousHolidays(now)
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
                            container.prayerRepository.observeMonth(
                                city = city,
                                year = y,
                                month1Based = m,
                                temkinOffsetMinutes = prefs.temkinOffsetMinutes
                            )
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
                            selectedMonth = selectedMonthList,
                            cacheDiagnostics = cacheDiag
                        )
                    }
                }
                .collect { data ->
                    val now = DiyanetPrayerCalculator.nowInTurkey()
                    val tomorrowCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }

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

                    val todayTimes = data.currentMonth.firstOrNull { it.dateIso == todayIso }
                        ?: DiyanetPrayerCalculator.calculateDay(
                            data.city,
                            now.get(Calendar.YEAR),
                            now.get(Calendar.MONTH) + 1,
                            now.get(Calendar.DAY_OF_MONTH),
                            data.prefs.temkinOffsetMinutes
                        )
                    val tomorrowTimes = data.currentMonth.firstOrNull { it.dateIso == tomorrowIso }
                        ?: DiyanetPrayerCalculator.calculateDay(
                            data.city,
                            tomorrowCal.get(Calendar.YEAR),
                            tomorrowCal.get(Calendar.MONTH) + 1,
                            tomorrowCal.get(Calendar.DAY_OF_MONTH),
                            data.prefs.temkinOffsetMinutes
                        )

                    val countdown = DiyanetPrayerCalculator.computeCountdown(todayTimes, tomorrowTimes, now)
                    val isRamadan = DiyanetPrayerCalculator.isRamadanDate(now, todayTimes.hijriDisplay)
                    val fastingCountdown = DiyanetPrayerCalculator.computeFastingCountdown(todayTimes, tomorrowTimes, now)
                    val (selYear, selMonth) = _selectedMonthYear.value

                    _uiState.update { state ->
                        state.copy(
                            isPreferencesLoaded = true,
                            selectedCity = data.city,
                            preferences = data.prefs,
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

                    PrayerAlarmScheduler.scheduleUpcomingAlarms(
                        context = app,
                        prefs = data.prefs,
                        today = todayTimes,
                        tomorrow = tomorrowTimes
                    )
                    LiveCountdownNotificationHelper.syncNotification(
                        context = app,
                        prefs = data.prefs,
                        today = todayTimes,
                        tomorrow = tomorrowTimes,
                        now = now
                    )
                    val widgetSig = "${data.city.cacheKey}|${data.city.displayName}|$todayIso|" +
                        "${todayTimes.imsak}|${todayTimes.ogle}|${todayTimes.aksam}|" +
                        "${data.cacheDiagnostics.totalUpcomingDays}|${data.prefs.preReminderEnabled}|" +
                        "${data.prefs.fridayAutoSilentEnabled}|${data.prefs.fridayAutoSilentDurationMinutes}"
                    if (widgetSig != lastWidgetFingerprint) {
                        lastWidgetFingerprint = widgetSig
                        com.example.widget.VakitWidgetProvider.requestUpdateAll(app)
                    }

                    // Hybrid auto-upgrade: refresh official 30-day Diyanet window whenever
                    // total cached days OR official Diyanet days drop below 7 days.
                    val needsOfficialRefresh = data.cacheDiagnostics.totalUpcomingDays < 7 ||
                        data.cacheDiagnostics.officialDiyanetDays < 7
                    if (data.prefs.hasCompletedSetup &&
                        needsOfficialRefresh &&
                        lastAutoSyncedCacheKey != data.city.cacheKey
                    ) {
                        lastAutoSyncedCacheKey = data.city.cacheKey
                        launch {
                            container.prayerRepository.syncAtLeast30DaysForLocation(data.city)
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
        countdownTickerJob = viewModelScope.launch {
            while (isActive) {
                val now = DiyanetPrayerCalculator.nowInTurkey()
                val currentIso = DiyanetPrayerCalculator.formatIsoDate(
                    now.get(Calendar.YEAR),
                    now.get(Calendar.MONTH) + 1,
                    now.get(Calendar.DAY_OF_MONTH)
                )
                val state = _uiState.value
                if (state.todayIso != currentIso) {
                    val tomorrowCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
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
                    _uiState.update {
                        it.copy(
                            todayTimes = todayTimes,
                            tomorrowTimes = tomorrowTimes,
                            todayIso = currentIso,
                            countdown = DiyanetPrayerCalculator.computeCountdown(todayTimes, tomorrowTimes, now),
                            isRamadanToday = isRamadan,
                            fastingCountdown = DiyanetPrayerCalculator.computeFastingCountdown(todayTimes, tomorrowTimes, now),
                            holidays = DiyanetPrayerCalculator.upcomingReligiousHolidays(now)
                        )
                    }
                    LiveCountdownNotificationHelper.syncNotification(
                        context = app,
                        prefs = state.preferences,
                        today = todayTimes,
                        tomorrow = tomorrowTimes,
                        now = now
                    )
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
                    if (state.autoSilentRuntime.isActive) {
                        PrayerAutoSilentManager.reconcileOnBootOrResume(app)
                        val refreshedSilent = PrayerAutoSilentManager.getRuntimeState(app)
                        _uiState.update {
                            it.copy(
                                countdown = updatedCountdown,
                                fastingCountdown = updatedFasting,
                                autoSilentRuntime = refreshedSilent
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                countdown = updatedCountdown,
                                fastingCountdown = updatedFasting
                            )
                        }
                    }
                }
                delay(1_000L)
            }
        }
    }

    fun observeCompass(): Flow<CompassReading> = container.qiblaCompassManager.observeAzimuth()

    fun refreshDeviceCompatibility() {
        PrayerAutoSilentManager.reconcileOnBootOrResume(app)
        val hasNotif = PrayerNotificationHelper.hasNotificationPermission(app)
        _uiState.update {
            it.copy(
                hasNotificationPermission = hasNotif,
                canScheduleExactAlarms = PrayerAlarmScheduler.canScheduleExactAlarms(app),
                canUseFullScreenIntent = com.example.alarm.AlertPresentationPolicy.canUseFullScreenIntent(app),
                hasDndPolicyAccess = PrayerAutoSilentManager.hasNotificationPolicyAccess(app),
                isIgnoringBatteryOptimizations = BatteryHealthHelper.isIgnoringBatteryOptimizations(app),
                oemBatteryProfile = BatteryHealthHelper.detectCurrentOemProfile(),
                autoSilentRuntime = PrayerAutoSilentManager.getRuntimeState(app),
                volumeMaxSteps = EzanAudioFocusPlayer.getHardwareVolumeStepCount(
                    app,
                    useAlarmStream = it.preferences.useAlarmAudioStream
                )
            )
        }
        val st = _uiState.value
        if (st.isPreferencesLoaded) {
            LiveCountdownNotificationHelper.syncNotification(
                context = app,
                prefs = st.preferences,
                today = st.todayTimes,
                tomorrow = st.tomorrowTimes
            )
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
            // 1) Instant 0ms offline search (81 provinces, 973 districts, Room-cached localities, active district villages)
            val offlineMatches = container.settlementRepository.searchOfflinePlaces(
                query = query,
                provinceFilter = provinceFilter,
                districtFilter = districtFilter,
                activeDistrictLocalities = activeLocalities
            )
            if (_uiState.value.placeSearchQuery != query) return@launch

            val hasCompleteLocalDistrictList = districtFilter != null && activeLocalities.size > 1
            _uiState.update {
                it.copy(
                    placeSearchResults = offlineMatches,
                    isSearchingPlaces = !hasCompleteLocalDistrictList || offlineMatches.isEmpty()
                )
            }

            // If we already have the full loaded villages/beldeler/mahalleler of this district AND found matches, no network needed!
            if (hasCompleteLocalDistrictList && offlineMatches.isNotEmpty()) {
                return@launch
            }

            // 2) Parallel live multi-engine search (Photon ASCII-folding + Nominatim + TurkiyeAPI)
            delay(260L)
            val liveMatches = container.settlementRepository.searchLiveTurkishSettlements(
                query = query,
                provinceFilter = provinceFilter,
                districtFilter = districtFilter
            )
            if (_uiState.value.placeSearchQuery != query) return@launch

            // Merge & rank offline + live matches without duplicates
            val seenKeys = HashSet<String>()
            val merged = mutableListOf<Pair<PlaceSearchResult, Int>>()

            fun addIfUnique(item: PlaceSearchResult, sourceBoost: Int) {
                val key = TurkishSearchMatcher.normalize(
                    "${item.title}|${item.districtName.orEmpty()}|${item.province.plateCode}"
                )
                if (seenKeys.add(key)) {
                    val relevance = TurkishSearchMatcher.matchScore(
                        query = query,
                        primaryName = item.title,
                        secondaryContext = "${item.districtName.orEmpty()} ${item.province.province}"
                    )
                    merged.add(item to (maxOf(relevance, 200) + sourceBoost))
                }
            }

            offlineMatches.forEach { addIfUnique(it, 30) }
            liveMatches.forEach { addIfUnique(it, 0) }

            val ranked = merged
                .sortedByDescending { it.second }
                .map { it.first }

            _uiState.update {
                it.copy(
                    placeSearchResults = ranked,
                    isSearchingPlaces = false
                )
            }
        }
    }

    fun selectProvinceForDistricts(province: TurkishCity) {
        liveSearchJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    pickerProvince = province,
                    pickerDistricts = emptyList(),
                    pickerDistrict = null,
                    pickerLocalities = emptyList(),
                    isLoadingLocalities = false,
                    placeSearchQuery = "",
                    placeSearchResults = emptyList(),
                    isSearchingPlaces = false,
                    isLoadingDistricts = true
                )
            }
            val districts = container.prayerRepository.loadDistrictsForProvince(province)
            _uiState.update {
                it.copy(
                    pickerDistricts = districts,
                    isLoadingDistricts = false
                )
            }
        }
    }

    fun selectDistrictForLocalities(district: DistrictOption) {
        liveSearchJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    pickerProvince = district.province,
                    pickerDistrict = district,
                    pickerLocalities = listOf(
                        LocalityOption(
                            id = "center_loading_${district.province.plateCode}_${district.name}",
                            name = "${district.name} (İlçe Merkezi)",
                            kind = LocalityKind.CENTER,
                            district = district,
                            latitude = district.province.latitude,
                            longitude = district.province.longitude
                        )
                    ),
                    placeSearchQuery = "",
                    placeSearchResults = emptyList(),
                    isSearchingPlaces = false,
                    isLoadingLocalities = true
                )
            }
            val localities = container.settlementRepository.loadLocalitiesForDistrict(district)
            if (_uiState.value.pickerDistrict?.name == district.name) {
                _uiState.update {
                    it.copy(
                        pickerLocalities = localities,
                        isLoadingLocalities = false
                    )
                }
            }
        }
    }

    fun clearSelectedDistrictInPicker() {
        liveSearchJob?.cancel()
        val province = _uiState.value.pickerProvince
        _uiState.update {
            it.copy(
                pickerDistrict = null,
                pickerLocalities = emptyList(),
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
        _uiState.update {
            it.copy(
                pickerProvince = null,
                pickerDistricts = emptyList(),
                pickerDistrict = null,
                pickerLocalities = emptyList(),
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

    fun confirmDistrictSelection(
        district: DistrictOption,
        onComplete: () -> Unit = {}
    ) {
        val candidateCity = district.province.copy(
            district = district.name,
            locality = null,
            diyanetSehirId = district.sehirId ?: district.province.diyanetSehirId,
            diyanetIlceId = district.ilceId ?: district.province.diyanetIlceId
        )
        saveAndSyncLocation(candidateCity, onComplete)
    }

    fun confirmLocalitySelection(
        locality: LocalityOption,
        onComplete: () -> Unit = {}
    ) {
        val district = locality.district
        val candidateCity = district.province.copy(
            district = district.name,
            locality = if (locality.kind == LocalityKind.CENTER) null else locality.name,
            latitude = locality.latitude ?: district.province.latitude,
            longitude = locality.longitude ?: district.province.longitude,
            diyanetSehirId = district.sehirId ?: district.province.diyanetSehirId,
            diyanetIlceId = district.ilceId ?: district.province.diyanetIlceId
        )
        saveAndSyncLocation(candidateCity, onComplete)
    }

    private fun saveAndSyncLocation(
        candidateCity: TurkishCity,
        onComplete: () -> Unit
    ) {
        liveSearchJob?.cancel()
        annualSyncJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSavingLocation = true,
                    isSyncingAnnual = false,
                    annualSyncProgress = AnnualSyncProgress()
                )
            }
            val (enrichedCity, syncResult) = container.prayerRepository.resolveAndSyncAtLeast30Days(
                city = candidateCity,
                pruneOtherCities = true
            )
            // Single-city policy: ensure previous city's rows are immediately deleted
            container.prayerRepository.retainOnlyCity(enrichedCity.cacheKey)
            container.prayerRepository.pruneExpiredDays()
            container.preferencesRepository.saveSelectedLocation(enrichedCity, markSetupComplete = true)
            lastAutoSyncedCacheKey = enrichedCity.cacheKey

            val daysSaved = syncResult.getOrDefault(0)
            val msg = if (daysSaved >= 28) {
                "${enrichedCity.displayName} için $daysSaved günlük Diyanet vakitleri kaydedildi"
            } else {
                "${enrichedCity.displayName} ayarlandı (internet gelince 30 günlük Diyanet vakti yenilenecek)"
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
        val candidateCity = district.province.copy(
            district = district.name,
            locality = if (locality.kind == LocalityKind.CENTER) null else locality.name,
            latitude = locality.latitude ?: district.province.latitude,
            longitude = locality.longitude ?: district.province.longitude,
            diyanetSehirId = district.sehirId ?: district.province.diyanetSehirId,
            diyanetIlceId = district.ilceId ?: district.province.diyanetIlceId
        )
        saveLocationDuringOnboardingAsync(candidateCity)
    }

    private fun saveLocationDuringOnboardingAsync(candidateCity: TurkishCity) {
        liveSearchJob?.cancel()
        viewModelScope.launch {
            // Save immediately so UI updates instantly and wizard stays open
            container.preferencesRepository.saveSelectedLocation(
                city = candidateCity,
                markSetupComplete = false
            )
            _uiState.update {
                it.copy(
                    onboardingLocationConfirmed = true,
                    isOnboardingBackgroundSyncing = true,
                    pickerProvince = null,
                    pickerDistricts = emptyList(),
                    pickerDistrict = null,
                    pickerLocalities = emptyList(),
                    isLoadingLocalities = false,
                    placeSearchQuery = "",
                    placeSearchResults = emptyList(),
                    isSearchingPlaces = false
                )
            }
            // Silently resolve Diyanet ID, prune any previous city, & prefetch 30 days in background
            val (enrichedCity, _) = container.prayerRepository.resolveAndSyncAtLeast30Days(
                city = candidateCity,
                pruneOtherCities = true
            )
            container.prayerRepository.retainOnlyCity(enrichedCity.cacheKey)
            if (enrichedCity.diyanetIlceId != candidateCity.diyanetIlceId ||
                enrichedCity.diyanetSehirId != candidateCity.diyanetSehirId
            ) {
                container.preferencesRepository.saveSelectedLocation(
                    city = enrichedCity,
                    markSetupComplete = _uiState.value.preferences.hasCompletedSetup
                )
            }
            lastAutoSyncedCacheKey = enrichedCity.cacheKey
            _uiState.update { it.copy(isOnboardingBackgroundSyncing = false) }
        }
    }

    fun resetOnboardingLocationConfirmed() {
        clearSelectedProvinceInPicker()
        _uiState.update { it.copy(onboardingLocationConfirmed = false) }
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
        LiveCountdownNotificationHelper.cancel(app)
        PrayerAutoSilentManager.restorePreviousState(app)
        PrayerAlarmScheduler.invalidateScheduleCache()
        lastAutoSyncedCacheKey = null
        lastWidgetFingerprint = null
        viewModelScope.launch {
            container.prayerRepository.clearAllPrayerCache()
            container.preferencesRepository.resetAllToDefaults()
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
                    placeSearchQuery = "",
                    placeSearchResults = emptyList(),
                    isSearchingPlaces = false,
                    autoSilentRuntime = PrayerAutoSilentManager.getRuntimeState(app),
                    statusMessage = null
                )
            }
        }
    }

    fun detectLocationAndOpenDistricts() {
        viewModelScope.launch {
            _uiState.update { it.copy(isDetectingLocation = true) }
            val nearestProvince = container.cityLocationResolver.detectNearestTurkishCity()
            _uiState.update { it.copy(isDetectingLocation = false) }
            if (nearestProvince != null) {
                selectProvinceForDistricts(nearestProvince)
            } else {
                _uiState.update {
                    it.copy(statusMessage = "Konum alınamadı, yaşadığınız yeri yazarak seçebilirsiniz")
                }
            }
        }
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
            container.prayerRepository.clearAllPrayerCache()
            lastAutoSyncedCacheKey = _uiState.value.selectedCity.cacheKey
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    isSyncingAnnual = false,
                    annualSyncProgress = AnnualSyncProgress(),
                    statusMessage = "Önbellek temizlendi · Cihaz içi yedek hesaplama aktif"
                )
            }
        }
    }

    fun syncCurrentImsakiyeMonth() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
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
        val title = runCatching {
            RingtoneManager.getRingtone(app, uri)?.getTitle(app)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Özel Telefon Sesi"

        viewModelScope.launch {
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
        val displayTitle = resolveAudioFileDisplayName(uri)
        viewModelScope.launch {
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
        val next = state.countdown.nextPrayer
        val cfg = state.preferences.alertConfigs[next]
            ?: state.preferences.alertConfigs[PrayerType.OGLE]
            ?: PrayerAlertConfig(PrayerType.OGLE)
        val customUri = cfg.customRingtoneUri?.takeIf { it.isNotBlank() }
        if (customUri != null) {
            toggleCustomAudioPreview(customUri)
        } else {
            toggleBuiltInPreview(cfg.soundId)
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

    fun setEzanVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(
            UserPreferences.EZAN_VOLUME_MIN,
            UserPreferences.EZAN_VOLUME_MAX
        )
        viewModelScope.launch {
            container.preferencesRepository.setEzanVolumePercent(clamped)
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
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Çalar Saat alarm modu açıldı · Derin uykuda bile kesin ezan çalar"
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

    fun requestPinHomeWidget() {
        val requested = com.example.widget.VakitWidgetProvider.requestPinWidget(app)
        _uiState.update {
            it.copy(
                statusMessage = if (requested) {
                    "Widget ekleme penceresi açıldı · Yüksekliğini sürükleyerek değiştirebilirsiniz"
                } else {
                    "Ana ekranda boş bir alana basılı tutup Widget'lar menüsünden 'Vakit' aracını ekleyin"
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
                val restored = PrayerAutoSilentManager.restorePreviousState(app)
                _uiState.update {
                    it.copy(
                        autoSilentRuntime = PrayerAutoSilentManager.getRuntimeState(app),
                        statusMessage = if (restored != null) {
                            "Otomatik sessiz kapatıldı · Telefon ${restored.previousModeTurkishLabel} moduna döndürüldü"
                        } else {
                            "Namazda otomatik sessiz mod kapatıldı"
                        }
                    )
                }
            } else {
                val dur = _uiState.value.preferences.autoSilentDurationMinutes
                val hasPolicy = PrayerAutoSilentManager.hasNotificationPolicyAccess(app)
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
            val hasPolicy = PrayerAutoSilentManager.hasNotificationPolicyAccess(app)
            _uiState.update {
                it.copy(
                    hasDndPolicyAccess = hasPolicy,
                    statusMessage = if (enabled) {
                        if (hasPolicy) {
                            "Cuma ezanında telefon $dur dk sessize alınıp eski haline dönecek"
                        } else {
                            "Cuma sessiz modu için Rahatsız Etme iznini verin"
                        }
                    } else {
                        "Cuma ezanında sessize alma kapatıldı"
                    }
                )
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
        val hasPolicy = PrayerAutoSilentManager.hasNotificationPolicyAccess(app)
        val ok = PrayerAutoSilentManager.activateAutoSilent(
            context = app,
            durationMinutes = dur,
            label = "Manuel deneme"
        )
        val runtime = PrayerAutoSilentManager.getRuntimeState(app)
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

    fun restorePhoneRingerNow() {
        val restored = PrayerAutoSilentManager.restorePreviousState(app)
        _uiState.update {
            it.copy(
                autoSilentRuntime = PrayerAutoSilentManager.getRuntimeState(app),
                statusMessage = if (restored != null) {
                    "Telefon önceki haline (${restored.previousModeTurkishLabel}) döndürüldü"
                } else {
                    "Telefon zaten normal modda"
                }
            )
        }
    }

    fun sendTestNotification(): Boolean {
        val state = _uiState.value
        val next = state.countdown.nextPrayer
        val config = state.preferences.alertConfigs[next] ?: PrayerAlertConfig(next)
        val sent = PrayerNotificationHelper.showPrayerNotification(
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
            ezanVolumePercent = state.preferences.ezanVolumePercent,
            fullScreenSilenceEnabled = state.preferences.fullScreenSilenceEnabled
        )
        _uiState.update {
            it.copy(
                statusMessage = if (sent) {
                    "Test bildirimi gönderildi (${config.effectiveSoundLabel})"
                } else {
                    "Önce bildirim izni vermeniz gerekiyor"
                }
            )
        }
        return sent
    }

    fun previewSilenceScreen() {
        stopAudioPreview()
        val state = _uiState.value
        val next = state.countdown.nextPrayer
        val baseConfig = state.preferences.alertConfigs[next] ?: PrayerAlertConfig(next)
        val effectiveConfig = baseConfig.copy(alertMode = AlertMode.SOUND)
        val soundUri = PrayerNotificationHelper.resolveSoundUri(app, effectiveConfig) ?: return
        val playbackInfo = com.example.audio.ActiveEzanPlayback(
            prayerType = next,
            title = "${next.turkishName} Vakti",
            subtitle = state.selectedCity.displayName,
            timeDisplay = state.todayTimes.timeFor(next),
            soundLabel = effectiveConfig.effectiveSoundLabel,
            notificationId = -1,
            isTest = true,
            silenceOnFlipEnabled = state.preferences.silenceEzanOnFlip,
            silenceOnVolumeKeyEnabled = state.preferences.silenceEzanOnVolumeKey
        )
        EzanAudioFocusPlayer.play(
            context = app,
            soundUri = soundUri,
            useAlarmStream = state.preferences.useAlarmAudioStream,
            pauseDuringCall = state.preferences.pauseEzanDuringCall,
            silenceOnFlip = state.preferences.silenceEzanOnFlip,
            silenceOnVolumeKey = state.preferences.silenceEzanOnVolumeKey,
            volumePercent = state.preferences.ezanVolumePercent,
            playbackInfo = playbackInfo
        )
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
            val st = _uiState.value
            if (!enabled) {
                LiveCountdownNotificationHelper.cancel(app)
                _uiState.update { it.copy(statusMessage = "Bildirim çubuğu geri sayımı kapatıldı") }
            } else {
                val hasNotif = PrayerNotificationHelper.hasNotificationPermission(app)
                _uiState.update {
                    it.copy(
                        hasNotificationPermission = hasNotif,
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

    fun toggleMuteToday() {
        val st = _uiState.value
        val todayIso = st.todayIso.ifBlank {
            val now = DiyanetPrayerCalculator.nowInTurkey()
            DiyanetPrayerCalculator.formatIsoDate(
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH) + 1,
                now.get(Calendar.DAY_OF_MONTH)
            )
        }
        val turningOn = !st.preferences.isMutedToday(todayIso)
        if (turningOn) {
            EzanAudioFocusPlayer.stop()
            stopAudioPreview()
        }
        viewModelScope.launch {
            PrayerAlarmScheduler.invalidateScheduleCache()
            container.preferencesRepository.setMutedUntilDateIso(if (turningOn) todayIso else null)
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

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        countdownTickerJob?.cancel()
        liveSearchJob?.cancel()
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
