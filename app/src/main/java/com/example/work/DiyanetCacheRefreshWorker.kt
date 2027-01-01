package com.example.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.VakitApplication
import com.example.alarm.PrayerAlarmScheduler
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.widget.VakitWidgetProvider
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Silent background WorkManager worker that runs ONLY while the device is on Wi-Fi (UNMETERED)
 * and charging, refreshing the official 30-day Diyanet window and topping up the rolling 12-month
 * offline prayer-time cache before existing days expire.
 */
class DiyanetCacheRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val app = applicationContext as? VakitApplication ?: return Result.success()
            val container = app.container
            val prefs = container.preferencesRepository.getSnapshot()

            if (!prefs.hasCompletedSetup || !prefs.backgroundAutoRefreshEnabled) {
                return Result.success()
            }

            val city = prefs.resolveSelectedCity(TurkeyCitiesData.findById(prefs.selectedCityId))
            val (enrichedCity, syncResult) = container.prayerRepository.syncSilentBackgroundCache(city)

            if (syncResult.isSuccess) {
                if (enrichedCity.diyanetIlceId != city.diyanetIlceId ||
                    enrichedCity.diyanetSehirId != city.diyanetSehirId
                ) {
                    container.preferencesRepository.saveSelectedLocation(
                        city = enrichedCity,
                        markSetupComplete = true
                    )
                }
                container.preferencesRepository.recordBackgroundSyncTimestamp(System.currentTimeMillis())

                // Re-arm alarms & home screen widget with fresh official Diyanet times
                val now = DiyanetPrayerCalculator.nowInTurkey()
                val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                val todayTimes = container.prayerRepository.getDayImmediate(
                    city = enrichedCity,
                    year = now.get(Calendar.YEAR),
                    month1Based = now.get(Calendar.MONTH) + 1,
                    dayOfMonth = now.get(Calendar.DAY_OF_MONTH),
                    temkinOffsetMinutes = prefs.temkinOffsetMinutes
                )
                val tomorrowTimes = container.prayerRepository.getDayImmediate(
                    city = enrichedCity,
                    year = tomorrow.get(Calendar.YEAR),
                    month1Based = tomorrow.get(Calendar.MONTH) + 1,
                    dayOfMonth = tomorrow.get(Calendar.DAY_OF_MONTH),
                    temkinOffsetMinutes = prefs.temkinOffsetMinutes
                )
                PrayerAlarmScheduler.scheduleUpcomingAlarms(
                    context = applicationContext,
                    prefs = prefs,
                    today = todayTimes,
                    tomorrow = tomorrowTimes,
                    forceReschedule = true,
                    nowCalOverride = now
                )
                VakitWidgetProvider.requestUpdateAll(applicationContext)
                Result.success()
            } else {
                if (runAttemptCount < 3) Result.retry() else Result.failure()
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

object DiyanetWorkScheduler {

    const val UNIQUE_PERIODIC_WORK_NAME = "vakit_diyanet_silent_refresh_v1"
    const val UNIQUE_TOP_UP_WORK_NAME = "vakit_diyanet_low_cache_topup_v1"
    const val WORK_TAG = "vakit_diyanet_cache"

    fun buildSilentRefreshConstraints(): Constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.UNMETERED)
        .setRequiresCharging(true)
        .setRequiresBatteryNotLow(true)
        .build()

    fun buildLowCacheTopUpConstraints(): Constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()

    fun buildPeriodicRefreshRequest(): PeriodicWorkRequest =
        PeriodicWorkRequestBuilder<DiyanetCacheRefreshWorker>(
            repeatInterval = 1,
            repeatIntervalTimeUnit = TimeUnit.DAYS,
            flexTimeInterval = 6,
            flexTimeIntervalUnit = TimeUnit.HOURS
        )
            .setConstraints(buildSilentRefreshConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .addTag(WORK_TAG)
            .build()

    fun buildLowCacheTopUpRequest(): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<DiyanetCacheRefreshWorker>()
            .setConstraints(buildLowCacheTopUpConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .addTag(WORK_TAG)
            .build()

    fun enqueueLowCacheTopUp(context: Context) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull()
            ?: return
        workManager.enqueueUniqueWork(
            UNIQUE_TOP_UP_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            buildLowCacheTopUpRequest()
        )
    }

    fun syncSchedule(context: Context, enabled: Boolean) {
        val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull()
            ?: return
        if (enabled) {
            workManager.enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                buildPeriodicRefreshRequest()
            )
        } else {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)
            workManager.cancelUniqueWork(UNIQUE_TOP_UP_WORK_NAME)
        }
    }
}
