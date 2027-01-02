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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.R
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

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
    private var completedSummaryNotification: Notification? = null
    private var canPostNotifications: Boolean = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP_SERVICE) {
            val keepNotification = intent.getBooleanExtra(EXTRA_KEEP_NOTIFICATION, false)
            stopServiceCleanly(keepNotification = keepNotification)
            return START_NOT_STICKY
        }

        val token = intent?.getLongExtra(EXTRA_HANDOFF_TOKEN, -1L) ?: -1L
        val payload = if (token > 0L) pendingPayloads.remove(token) else null

        if (payload == null) {
            // Android 12–16 mandate calling startForeground() after startForegroundService()
            // even if the payload was already consumed or process restarted — otherwise the OS
            // throws ForegroundServiceDidNotStartInTimeException.
            val fallbackId = intent?.getIntExtra(EXTRA_FALLBACK_NOTIF_ID, FALLBACK_NOTIF_ID)
                ?: FALLBACK_NOTIF_ID
            val fallbackTitle = intent?.getStringExtra(EXTRA_FALLBACK_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: getString(R.string.app_name)
            val fallbackBody = intent?.getStringExtra(EXTRA_FALLBACK_BODY)
                ?.takeIf { it.isNotBlank() }
                ?: "Namaz vakti girdi"
            val fallbackChannel = PrayerNotificationHelper.ensureAllChannels(this)
            val fallbackNotif = NotificationCompat.Builder(this, fallbackChannel)
                .setSmallIcon(R.drawable.ic_notification_gun)
                .setContentTitle(fallbackTitle)
                .setContentText(fallbackBody)
                .setSilent(true)
                .build()
            promoteSelfToForeground(fallbackId, fallbackNotif)
            if (EzanAudioFocusPlayer.activePlayback.value == null && !EzanAudioFocusPlayer.isPlaying.value) {
                stopServiceCleanly(keepNotification = false)
            } else {
                activeNotificationId = fallbackId
                isRunning.set(true)
                startPlaybackMonitor()
            }
            return START_NOT_STICKY
        }

        activeNotificationId = payload.notificationId
        completedSummaryNotification = payload.completedSummaryNotification
        canPostNotifications = payload.hasNotificationPermission

        val startedFg = promoteSelfToForeground(payload.notificationId, payload.notification)
        if (!startedFg) {
            payload.foregroundPosted.set(false)
            payload.startedLatch.countDown()
            if (payload.hasNotificationPermission && payload.alreadyNotified.compareAndSet(false, true)) {
                runCatching {
                    NotificationManagerCompat.from(this).notify(payload.notificationId, payload.notification)
                }
            }
            stopSelf()
            return START_NOT_STICKY
        }

        payload.alreadyNotified.set(true)
        payload.foregroundPosted.set(true)
        payload.startedLatch.countDown()
        isRunning.set(true)
        startPlaybackMonitor()

        // Full-screen alarm failsafe:
        // - Screen UNLOCKED: PrayerNotificationHelper already launched PrayerAlertActivity inside
        //   the setAlarmClock() BAL window; if it still hasn't opened after 950ms, retry once via
        //   PendingIntent with MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS.
        // - Screen LOCKED / OFF: Let native fullScreenIntent from startForeground() wake & open
        //   PrayerAlertActivity cleanly first (no premature screen wake). If Xiaomi HyperOS or
        //   another OEM throttles fullScreenIntent after 950ms, wake screen briefly & launch directly.
        fullScreenFailsafeJob?.cancel()
        val alertIntent = payload.alertScreenIntent
        val alertPi = payload.alertScreenPendingIntent
        if (payload.isFullScreenMode && alertIntent != null && alertPi != null) {
            fullScreenFailsafeJob = scope.launch {
                delay(FULL_SCREEN_INTENT_FAILSAFE_MS)
                val stillRinging = EzanAudioFocusPlayer.activePlayback.value != null
                if (stillRinging && !PrayerAlertActivity.isActivityResumed) {
                    if (payload.isDeviceLockedOrScreenOff) {
                        PrayerNotificationHelper.wakeScreenBrieflyIfOff(this@EzanPlaybackService)
                    }
                    PrayerNotificationHelper.launchFullScreenAlarmActivity(
                        context = this@EzanPlaybackService,
                        alertScreenIntent = alertIntent,
                        alertScreenPendingIntent = alertPi,
                        preferPendingIntent = true
                    )
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun promoteSelfToForeground(notifId: Int, notification: Notification): Boolean =
        runCatching {
            val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, notifId, notification, serviceType)
            true
        }.getOrDefault(false)

    private fun startPlaybackMonitor() {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            // Brief startup grace so we don't race with initial StateFlow emission
            delay(150L)
            // Observe activePlayback (updated LAST in EzanAudioFocusPlayer.stopLocked() after
            // _lastStopReason and _isPlaying) so transient audio-focus pauses keep FGS alive
            // while true playback stops are always observed immediately.
            EzanAudioFocusPlayer.activePlayback.collectLatest { active ->
                if (active == null) {
                    val reason = EzanAudioFocusPlayer.lastStopReason.value
                    val keepNotification = reason == null ||
                        reason == EzanStopReason.COMPLETED_NATURALLY ||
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

        val notifId = activeNotificationId
        val summaryNotif = completedSummaryNotification
        val allowPost = canPostNotifications

        runCatching {
            val detachFlag = if (keepNotification && allowPost) {
                ServiceCompat.STOP_FOREGROUND_DETACH
            } else {
                ServiceCompat.STOP_FOREGROUND_REMOVE
            }
            ServiceCompat.stopForeground(this, detachFlag)
        }

        // Replace the detached ongoing alarm notification with a clean, swipeable, auto-cancel
        // summary notification (no stale "Ezanı Sustur" button and no stuck FLAG_ONGOING_EVENT).
        if (keepNotification && allowPost && notifId > 0 && summaryNotif != null) {
            runCatching {
                NotificationManagerCompat.from(this).notify(notifId, summaryNotif)
            }
        }

        completedSummaryNotification = null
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
        val completedSummaryNotification: Notification?,
        val alertScreenIntent: Intent?,
        val alertScreenPendingIntent: PendingIntent?,
        val isFullScreenMode: Boolean,
        val isDeviceLockedOrScreenOff: Boolean,
        val hasNotificationPermission: Boolean
    ) {
        val startedLatch = CountDownLatch(1)
        val foregroundPosted = AtomicBoolean(false)
        val alreadyNotified = AtomicBoolean(false)
    }

    companion object {
        private const val ACTION_START_PLAYBACK = "com.example.alarm.action.START_EZAN_FGS"
        private const val ACTION_STOP_SERVICE = "com.example.alarm.action.STOP_EZAN_FGS"
        private const val EXTRA_KEEP_NOTIFICATION = "extra_keep_notification"
        private const val EXTRA_HANDOFF_TOKEN = "extra_handoff_token"
        private const val EXTRA_FALLBACK_NOTIF_ID = "extra_fallback_notif_id"
        private const val EXTRA_FALLBACK_TITLE = "extra_fallback_title"
        private const val EXTRA_FALLBACK_BODY = "extra_fallback_body"
        private const val FALLBACK_NOTIF_ID = 9899
        private const val MAX_FOREGROUND_DURATION_MS = 360_000L
        private const val FGS_START_AWAIT_MS = 1_000L
        private const val FULL_SCREEN_INTENT_FAILSAFE_MS = 950L

        private val tokenGenerator = AtomicLong(1L)
        private val pendingPayloads = ConcurrentHashMap<Long, ForegroundLaunchPayload>()
        private val isRunning = AtomicBoolean(false)

        fun promoteWithNotification(
            context: Context,
            notificationId: Int,
            notification: Notification,
            completedSummaryNotification: Notification? = null,
            fallbackTitle: String = "",
            fallbackBody: String = "",
            alertScreenIntent: Intent? = null,
            alertScreenPendingIntent: PendingIntent? = null,
            isFullScreenMode: Boolean = false,
            isDeviceLockedOrScreenOff: Boolean = false,
            hasNotificationPermission: Boolean = true
        ): FgsPromotionResult {
            val token = tokenGenerator.incrementAndGet()
            val payload = ForegroundLaunchPayload(
                notificationId = notificationId,
                notification = notification,
                completedSummaryNotification = completedSummaryNotification,
                alertScreenIntent = alertScreenIntent,
                alertScreenPendingIntent = alertScreenPendingIntent,
                isFullScreenMode = isFullScreenMode,
                isDeviceLockedOrScreenOff = isDeviceLockedOrScreenOff,
                hasNotificationPermission = hasNotificationPermission
            )
            pendingPayloads[token] = payload
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, EzanPlaybackService::class.java).apply {
                action = ACTION_START_PLAYBACK
                putExtra(EXTRA_HANDOFF_TOKEN, token)
                putExtra(EXTRA_FALLBACK_NOTIF_ID, notificationId)
                putExtra(EXTRA_FALLBACK_TITLE, fallbackTitle)
                putExtra(EXTRA_FALLBACK_BODY, fallbackBody)
            }
            val launched = runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
                true
            }.getOrDefault(false)
            if (!launched) {
                pendingPayloads.remove(token)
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
