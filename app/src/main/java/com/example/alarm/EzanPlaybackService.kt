package com.example.alarm

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.audio.EzanAudioFocusPlayer
import com.example.audio.EzanStopReason
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class FgsPromotionResult(
    val serviceStarted: Boolean,
    val foregroundPosted: Boolean
)

/**
 * Dedicated mediaPlayback Foreground Service that keeps the process out of Android 12–16
 * Cached App Freezer and OEM killers (MIUI / HyperOS / One UI) for the entire duration of
 * an active ezan or repeating chime alert.
 *
 * Play-Policy compliant: declares FOREGROUND_SERVICE_MEDIA_PLAYBACK with
 * android:foregroundServiceType="mediaPlayback", starts strictly during active user-facing
 * audio playback, and immediately terminates when playback finishes or is silenced.
 */
class EzanPlaybackService : Service() {

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, _ -> }
    )
    private var monitorJob: Job? = null
    private var safetyTimeoutJob: Job? = null
    private var fullScreenFailsafeJob: Job? = null
    private var activeNotificationId: Int = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP_SERVICE) {
            val keepNotification = intent.getBooleanExtra(EXTRA_KEEP_NOTIFICATION, false)
            stopServiceCleanly(keepNotification = keepNotification)
            return START_NOT_STICKY
        }

        val payload = synchronized(handoffLock) {
            val p = pendingForegroundPayload
            pendingForegroundPayload = null
            p
        }

        if (payload == null) {
            if (EzanAudioFocusPlayer.activePlayback.value == null && !EzanAudioFocusPlayer.isPlaying.value) {
                stopSelf()
            }
            return START_NOT_STICKY
        }

        activeNotificationId = payload.notificationId
        val startedFg = runCatching {
            val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, payload.notificationId, payload.notification, serviceType)
            true
        }.getOrDefault(false)

        if (!startedFg) {
            payload.foregroundPosted.set(false)
            payload.startedLatch.countDown()
            runCatching {
                NotificationManagerCompat.from(this).notify(payload.notificationId, payload.notification)
            }
            stopSelf()
            return START_NOT_STICKY
        }

        payload.foregroundPosted.set(true)
        payload.startedLatch.countDown()
        isRunning.set(true)
        startPlaybackMonitor()

        // Launch full-screen alarm Activity from the active Foreground Service (which carries full
        // Android 14–16 BAL exemption):
        // - Screen UNLOCKED: launch immediately via BAL-allowed PendingIntent + startActivity fallback.
        // - Screen LOCKED / OFF: let Android's native fullScreenIntent from startForeground() wake
        //   and open PrayerAlertActivity cleanly FIRST (no premature screen wake). If Xiaomi HyperOS
        //   or another OEM throttles fullScreenIntent after 450ms, wake the screen and launch directly.
        fullScreenFailsafeJob?.cancel()
        val alertIntent = payload.alertScreenIntent
        val alertPi = payload.alertScreenPendingIntent
        if (payload.isFullScreenMode && alertIntent != null && alertPi != null) {
            if (!payload.isDeviceLockedOrScreenOff) {
                PrayerNotificationHelper.launchFullScreenAlarmActivity(
                    context = this,
                    alertScreenIntent = alertIntent,
                    alertScreenPendingIntent = alertPi,
                    preferPendingIntent = true
                )
            } else {
                fullScreenFailsafeJob = scope.launch {
                    delay(FULL_SCREEN_INTENT_FAILSAFE_MS)
                    val stillRinging = EzanAudioFocusPlayer.activePlayback.value != null
                    if (stillRinging && !PrayerAlertActivity.isActivityResumed) {
                        PrayerNotificationHelper.wakeScreenBrieflyIfOff(this@EzanPlaybackService)
                        PrayerNotificationHelper.launchFullScreenAlarmActivity(
                            context = this@EzanPlaybackService,
                            alertScreenIntent = alertIntent,
                            alertScreenPendingIntent = alertPi,
                            preferPendingIntent = true
                        )
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun startPlaybackMonitor() {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            // Give start transition a brief grace window so we don't race with state emission
            delay(150L)
            // Observe activePlayback (not just isPlaying) so a brief AUDIOFOCUS_LOSS_TRANSIENT
            // pause never kills the Foreground Service while the ezan session is still active.
            EzanAudioFocusPlayer.activePlayback.collectLatest { active ->
                if (active == null && !EzanAudioFocusPlayer.isPlaying.value) {
                    val reason = EzanAudioFocusPlayer.lastStopReason.value
                    val keepNotification = reason == EzanStopReason.COMPLETED_NATURALLY ||
                        reason == EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS
                    stopServiceCleanly(keepNotification = keepNotification)
                }
            }
        }

        safetyTimeoutJob?.cancel()
        safetyTimeoutJob = scope.launch {
            delay(MAX_FOREGROUND_DURATION_MS)
            stopServiceCleanly(keepNotification = true)
        }
    }

    private fun stopServiceCleanly(keepNotification: Boolean) {
        monitorJob?.cancel()
        monitorJob = null
        safetyTimeoutJob?.cancel()
        safetyTimeoutJob = null
        fullScreenFailsafeJob?.cancel()
        fullScreenFailsafeJob = null
        isRunning.set(false)
        runCatching {
            val detachFlag = if (keepNotification) {
                ServiceCompat.STOP_FOREGROUND_DETACH
            } else {
                ServiceCompat.STOP_FOREGROUND_REMOVE
            }
            ServiceCompat.stopForeground(this, detachFlag)
        }
        stopSelf()
    }

    override fun onDestroy() {
        isRunning.set(false)
        scope.cancel()
        super.onDestroy()
    }

    private class ForegroundLaunchPayload(
        val notificationId: Int,
        val notification: Notification,
        val alertScreenIntent: Intent?,
        val alertScreenPendingIntent: PendingIntent?,
        val isFullScreenMode: Boolean,
        val isDeviceLockedOrScreenOff: Boolean
    ) {
        val startedLatch = CountDownLatch(1)
        val foregroundPosted = AtomicBoolean(false)
    }

    companion object {
        private const val ACTION_START_PLAYBACK = "com.example.alarm.action.START_EZAN_FGS"
        private const val ACTION_STOP_SERVICE = "com.example.alarm.action.STOP_EZAN_FGS"
        private const val EXTRA_KEEP_NOTIFICATION = "extra_keep_notification"
        private const val MAX_FOREGROUND_DURATION_MS = 210_000L
        private const val FGS_START_AWAIT_MS = 450L
        private const val FULL_SCREEN_INTENT_FAILSAFE_MS = 450L

        private val handoffLock = Any()
        private var pendingForegroundPayload: ForegroundLaunchPayload? = null
        private val isRunning = AtomicBoolean(false)

        /**
         * Promotes the active prayer alert notification into a mediaPlayback Foreground Service.
         * When called from a background thread (e.g. PrayerAlarmReceiver Dispatchers.IO), waits
         * briefly for ServiceCompat.startForeground() to execute so the receiver does not finish
         * goAsync() or double-post the notification while FGS startup is in flight.
         */
        fun promoteWithNotification(
            context: Context,
            notificationId: Int,
            notification: Notification,
            alertScreenIntent: Intent? = null,
            alertScreenPendingIntent: PendingIntent? = null,
            isFullScreenMode: Boolean = false,
            isDeviceLockedOrScreenOff: Boolean = false
        ): FgsPromotionResult {
            val payload = ForegroundLaunchPayload(
                notificationId = notificationId,
                notification = notification,
                alertScreenIntent = alertScreenIntent,
                alertScreenPendingIntent = alertScreenPendingIntent,
                isFullScreenMode = isFullScreenMode,
                isDeviceLockedOrScreenOff = isDeviceLockedOrScreenOff
            )
            synchronized(handoffLock) {
                pendingForegroundPayload = payload
            }
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, EzanPlaybackService::class.java).apply {
                action = ACTION_START_PLAYBACK
            }
            val launched = runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
                true
            }.getOrDefault(false)
            if (!launched) {
                synchronized(handoffLock) {
                    if (pendingForegroundPayload === payload) {
                        pendingForegroundPayload = null
                    }
                }
                return FgsPromotionResult(serviceStarted = false, foregroundPosted = false)
            }

            // Never block the Main Thread (avoids deadlock with onStartCommand and keeps Robolectric instant).
            if (Looper.myLooper() != Looper.getMainLooper()) {
                runCatching { payload.startedLatch.await(FGS_START_AWAIT_MS, TimeUnit.MILLISECONDS) }
            }
            return FgsPromotionResult(
                serviceStarted = true,
                foregroundPosted = payload.foregroundPosted.get()
            )
        }

        fun onPlaybackStopped(context: Context, reason: EzanStopReason) {
            if (!isRunning.get()) return
            val keepNotification = reason == EzanStopReason.COMPLETED_NATURALLY ||
                reason == EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, EzanPlaybackService::class.java).apply {
                action = ACTION_STOP_SERVICE
                putExtra(EXTRA_KEEP_NOTIFICATION, keepNotification)
            }
            runCatching { appCtx.startService(intent) }
        }
    }
}
