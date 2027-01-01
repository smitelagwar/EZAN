package com.example.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.alarm.PrayerAutoSilentManager
import java.util.concurrent.TimeUnit

/**
 * Redundant WorkManager safety-net worker that restores the phone's ringer & Do Not Disturb state
 * after prayer auto-silent ends — even if aggressive OEM battery savers (Xiaomi HyperOS / MIUI,
 * Huawei EMUI, Oppo ColorOS) drop or defer AlarmManager broadcasts.
 */
class AutoSilentRestoreWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            PrayerAutoSilentManager.reconcileOnBootOrResume(applicationContext)
            Result.success()
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val UNIQUE_RESTORE_WORK_NAME = "vakit_auto_silent_restore_failsafe_v1"

        fun scheduleBackupRestore(context: Context, delayMillis: Long) {
            val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull()
                ?: return
            val safeDelayMs = delayMillis.coerceAtLeast(1_000L)
            val request = OneTimeWorkRequestBuilder<AutoSilentRestoreWorker>()
                .setInitialDelay(safeDelayMs, TimeUnit.MILLISECONDS)
                .build()
            runCatching {
                wm.enqueueUniqueWork(
                    UNIQUE_RESTORE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
        }

        fun cancelBackupRestore(context: Context) {
            val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull()
                ?: return
            runCatching { wm.cancelUniqueWork(UNIQUE_RESTORE_WORK_NAME) }
        }
    }
}
