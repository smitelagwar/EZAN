package com.example

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.audio.PrayerAudioPreviewPlayer
import com.example.data.PrayerRepository
import com.example.data.PreferencesRepository
import com.example.data.TurkeySettlementRepository
import com.example.data.local.VakitDatabase
import com.example.data.remote.AlAdhanApiService
import com.example.data.remote.DiyanetEzanVaktiApi
import com.example.data.remote.OverpassSettlementApi
import com.example.data.remote.PhotonSearchApi
import com.example.data.remote.TurkeyPlaceSearchApi
import com.example.data.remote.TurkiyeAdminApi
import com.example.location.CityLocationResolver
import com.example.sensor.QiblaCompassManager
import com.example.work.DiyanetWorkScheduler
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: VakitDatabase by lazy { VakitDatabase.getInstance(appContext) }
    val diyanetApi: DiyanetEzanVaktiApi by lazy { DiyanetEzanVaktiApi.create() }
    val alAdhanApi: AlAdhanApiService by lazy { AlAdhanApiService.create() }
    val placeSearchApi: TurkeyPlaceSearchApi by lazy { TurkeyPlaceSearchApi.create() }
    val turkiyeApiPrimary: TurkiyeAdminApi by lazy { TurkiyeAdminApi.createPrimary() }
    val turkiyeApiFallback: TurkiyeAdminApi by lazy { TurkiyeAdminApi.createFallback() }
    val photonSearchApi: PhotonSearchApi by lazy { PhotonSearchApi.create() }
    val overpassApi: OverpassSettlementApi by lazy { OverpassSettlementApi.create() }

    val settlementRepository: TurkeySettlementRepository by lazy {
        TurkeySettlementRepository(
            dao = database.prayerTimeDao(),
            turkiyeApiPrimary = turkiyeApiPrimary,
            turkiyeApiFallback = turkiyeApiFallback,
            photonApi = photonSearchApi,
            nominatimApi = placeSearchApi,
            overpassApi = overpassApi,
            appContext = appContext
        )
    }

    val prayerRepository: PrayerRepository by lazy {
        PrayerRepository(
            dao = database.prayerTimeDao(),
            diyanetApi = diyanetApi,
            alAdhanApi = alAdhanApi,
            dbSizeProvider = { VakitDatabase.measureDatabaseSizeBytes(appContext) },
            isNetworkAvailable = {
                runCatching {
                    val cm = appContext.getSystemService(ConnectivityManager::class.java)
                    val active = cm?.activeNetwork ?: return@runCatching false
                    val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }.getOrDefault(true)
            }
        )
    }
    val preferencesRepository: PreferencesRepository by lazy {
        PreferencesRepository(appContext)
    }
    val audioPreviewPlayer: PrayerAudioPreviewPlayer by lazy {
        PrayerAudioPreviewPlayer(appContext)
    }
    val qiblaCompassManager: QiblaCompassManager by lazy {
        QiblaCompassManager(appContext)
    }
    val cityLocationResolver: CityLocationResolver by lazy {
        CityLocationResolver(appContext)
    }
}

class VakitApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appExceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + appExceptionHandler)

    override fun onCreate() {
        super.onCreate()
        runCatching { com.example.alarm.PrayerNotificationHelper.ensureAllChannels(this) }
        val userUnlocked = isUserStorageUnlocked()
        if (userUnlocked) {
            runCatching { com.example.data.remote.SharedHttpClient.initialize(this) }
        }
        container = AppContainer(this)
        if (!userUnlocked) return
        appScope.launch {
            runCatching {
                com.example.data.TurkeyBoundaryRepository.ensureProvincesLoaded(this@VakitApplication)
            }
            runCatching {
                com.example.data.OfflineTurkeySettlementCatalog.warmupAsync(this@VakitApplication)
            }
            runCatching {
                com.example.ui.util.AppBrightnessController.warmup(this@VakitApplication)
            }
            runCatching {
                com.example.alarm.PrayerAutoSilentManager.reconcileOnBootOrResume(this@VakitApplication)
            }
            runCatching {
                com.example.audio.SystemAudioVolumeGuard.reconcileIfOrphaned(this@VakitApplication)
            }
            runCatching {
                val prefs = container.preferencesRepository.getSnapshot()
                DiyanetWorkScheduler.syncSchedule(this@VakitApplication, prefs.backgroundAutoRefreshEnabled)
            }
        }
    }

    private fun isUserStorageUnlocked(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            val um = getSystemService(android.os.UserManager::class.java)
            runCatching { um?.isUserUnlocked ?: true }.getOrDefault(true)
        } else {
            true
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            appScope.launch {
                runCatching { com.example.data.remote.SharedHttpClient.evictIdleConnections() }
            }
            runCatching { com.example.data.TurkeyBoundaryRepository.clearMemoryCaches() }
        }
    }
}
