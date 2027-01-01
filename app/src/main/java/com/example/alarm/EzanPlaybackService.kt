package com.example.alarm

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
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
import java.util.concurrent.atomic.AtomicBoolean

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
            val p = pendingForegroundNotification
            pendingForegroundNotification = null
            p
        }

        if (payload == null) {
            if (!EzanAudioFocusPlayer.isPlaying.value) {
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val (notifId, notification) = payload
        activeNotificationId = notifId
        val startedFg = runCatching {
            val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, notifId, notification, serviceType)
            true
        }.getOrDefault(false)

        if (!startedFg) {
            // Fallback to normal notification if OS rejected foreground promotion
            runCatching { NotificationManagerCompat.from(this).notify(notifId, notification) }
            stopSelf()
            return START_NOT_STICKY
        }

        isRunning.set(true)
        startPlaybackMonitor()
        return START_NOT_STICKY
    }

    private fun startPlaybackMonitor() {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            // Give start transition a brief grace window so we don't race with state emission
            delay(150L)
            EzanAudioFocusPlayer.isPlaying.collectLatest { playing ->
                if (!playing) {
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

    companion object {
        private const val ACTION_START_PLAYBACK = "com.example.alarm.action.START_EZAN_FGS"
        private const val ACTION_STOP_SERVICE = "com.example.alarm.action.STOP_EZAN_FGS"
        private const val EXTRA_KEEP_NOTIFICATION = "extra_keep_notification"
        private const val MAX_FOREGROUND_DURATION_MS = 210_000L

        private val handoffLock = Any()
        private var pendingForegroundNotification: Pair<Int, Notification>? = null
        private val isRunning = AtomicBoolean(false)

        /**
         * Promotes the active prayer alert notification into a mediaPlayback Foreground Service.
         * Returns true if the foreground service launch was accepted by Android, or false if the
         * OS rejected background FGS launch (caller should then post via NotificationManagerCompat).
         */
        fun promoteWithNotification(
            context: Context,
            notificationId: Int,
            notification: Notification
        ): Boolean {
            synchronized(handoffLock) {
                pendingForegroundNotification = notificationId to notification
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
                    if (pendingForegroundNotification?.first == notificationId) {
                        pendingForegroundNotification = null
                    }
                }
            }
            return launched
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
