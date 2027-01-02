package com.example.alarm

import android.Manifest
import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.ActiveEzanPlayback
import com.example.audio.EzanAudioFocusPlayer
import com.example.audio.EzanPlaybackStartResult
import com.example.audio.EzanStopReason
import com.example.model.AlertMode
import com.example.model.BuiltInSounds
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object PrayerNotificationHelper {

    internal const val CHANNEL_SILENT = "vakit_channel_silent_v2"
    internal const val CHANNEL_VIBRATE = "vakit_channel_vibrate_v1"
    private const val LEGACY_CHANNEL_VISUAL_AUDIOFOCUS = "vakit_channel_alarm_af_v2"
    internal const val CHANNEL_VISUAL_AUDIOFOCUS = "vakit_channel_alarm_af_v3"

    private val failsafeScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, _ -> }
    )

    fun hasNotificationPermission(context: Context): Boolean {
        val enabledInSystem = runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(true)
        if (!enabledInSystem) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Eagerly creates all prayer notification channels at app startup so they appear immediately
     * in Android / Xiaomi HyperOS system settings before the first prayer arrives.
     * Returns the silent channel ID for fallback Foreground Service notifications.
     */
    fun ensureAllChannels(context: Context): String {
        ensureChannel(context, AlertMode.SOUND)
        ensureChannel(context, AlertMode.VIBRATE)
        return ensureChannel(context, AlertMode.SILENT)
    }

    fun isAlarmChannelBlockedOrMuted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        val ch = nm.getNotificationChannel(CHANNEL_VISUAL_AUDIOFOCUS) ?: return false
        return ch.importance == NotificationManager.IMPORTANCE_NONE ||
            ch.importance < NotificationManager.IMPORTANCE_HIGH
    }

    fun openAlarmChannelSettings(context: Context) {
        ensureAllChannels(context)
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CHANNEL_VISUAL_AUDIOFOCUS)
            }
        } else {
            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        }
        BatteryHealthHelper.launchInHostTask(context, intent)
    }

    fun resolveSoundUri(context: Context, config: PrayerAlertConfig): Uri? {
        if (config.alertMode != AlertMode.SOUND) return null
        val custom = config.customRingtoneUri?.takeIf { it.isNotBlank() }
        if (custom != null) {
            return runCatching { Uri.parse(custom) }.getOrNull()
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
        val builtIn = BuiltInSounds.findById(config.soundId)
        return Uri.parse("android.resource://${context.packageName}/${builtIn.rawResId}")
    }

    internal fun buildSilenceScreenTitle(
        prayerType: PrayerType,
        isPreReminder: Boolean,
        reminderMinutes: Int,
        isFridaySpecial: Boolean,
        isSahurAlarm: Boolean,
        isTest: Boolean
    ): String = when {
        isSahurAlarm -> "Sahur Vakti"
        isFridaySpecial -> "Cuma Vakti"
        isPreReminder && reminderMinutes > 0 -> "${prayerType.turkishDative} $reminderMinutes dk"
        isTest -> "${prayerType.turkishName} Vakti"
        else -> "${prayerType.turkishName} Vakti"
    }

    fun showPrayerNotification(
        context: Context,
        prayerType: PrayerType,
        cityName: String,
        prayerTime: String,
        config: PrayerAlertConfig,
        useAlarmStream: Boolean,
        isPreReminder: Boolean,
        reminderMinutes: Int = 0,
        isTest: Boolean = false,
        isFridaySpecial: Boolean = false,
        isSahurAlarm: Boolean = false,
        pauseDuringCall: Boolean = true,
        silenceOnFlip: Boolean = true,
        silenceOnVolumeKey: Boolean = true,
        silenceOnPowerKey: Boolean = true,
        ezanVolumePercent: Int = 85,
        fullScreenSilenceEnabled: Boolean = true,
        fadeInDurationSeconds: Int = 0
    ): Boolean {
        val hasNotifPerm = hasNotificationPermission(context)
        if (config.alertMode == AlertMode.SILENT && !isTest && !isSahurAlarm) return false

        val effectiveMode = if ((isTest || isSahurAlarm) && config.alertMode == AlertMode.SILENT) {
            AlertMode.SOUND
        } else {
            config.alertMode
        }
        val effectiveConfig = config.copy(alertMode = effectiveMode)
        val soundUri = resolveSoundUri(context, effectiveConfig)

        val notificationId = when {
            isTest -> 9901
            isFridaySpecial -> 9801
            isSahurAlarm -> 9802
            else -> 1000 + prayerType.ordinal * 10 + if (isPreReminder) 1 else 0
        }

        val playbackInfo = ActiveEzanPlayback(
            prayerType = prayerType,
            title = buildSilenceScreenTitle(
                prayerType = prayerType,
                isPreReminder = isPreReminder,
                reminderMinutes = reminderMinutes,
                isFridaySpecial = isFridaySpecial,
                isSahurAlarm = isSahurAlarm,
                isTest = isTest
            ),
            subtitle = cityName,
            timeDisplay = prayerTime,
            soundLabel = effectiveConfig.effectiveSoundLabel,
            notificationId = notificationId,
            isSahurAlarm = isSahurAlarm,
            isPreReminder = isPreReminder,
            isFridaySpecial = isFridaySpecial,
            isTest = isTest,
            silenceOnFlipEnabled = silenceOnFlip,
            silenceOnVolumeKeyEnabled = silenceOnVolumeKey,
            silenceOnPowerKeyEnabled = silenceOnPowerKey,
            fadeInDurationSeconds = fadeInDurationSeconds
        )

        val callActiveNow = pauseDuringCall && EzanAudioFocusPlayer.isCallInProgress(context)

        val minimumDurationMs = EzanAudioFocusPlayer.resolveMinimumAlarmDurationMs(
            isPreReminder = isPreReminder,
            isFridaySpecial = isFridaySpecial,
            isSahurAlarm = isSahurAlarm,
            isTest = isTest
        )

        // When SOUND mode is active, drive audio through EzanAudioFocusPlayer so AudioFocus,
        // independent ezan volume, repeating minimum duration, flip-face-down, volume keys,
        // and the giant Sustur UI stay in sync.
        var playbackResult: EzanPlaybackStartResult? = null
        if (effectiveMode == AlertMode.SOUND && soundUri != null) {
            playbackResult = if (callActiveNow) {
                EzanAudioFocusPlayer.stop(EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS)
                EzanPlaybackStartResult.SUPPRESSED_FOR_CALL
            } else {
                val primaryResult = EzanAudioFocusPlayer.play(
                    context = context,
                    soundUri = soundUri,
                    useAlarmStream = useAlarmStream,
                    pauseDuringCall = pauseDuringCall,
                    silenceOnFlip = silenceOnFlip,
                    silenceOnVolumeKey = silenceOnVolumeKey,
                    silenceOnPowerKey = silenceOnPowerKey,
                    volumePercent = ezanVolumePercent,
                    playbackInfo = playbackInfo,
                    fadeInDurationSeconds = fadeInDurationSeconds,
                    minimumDurationMs = minimumDurationMs
                )
                // If a custom external ringtone URI was deleted or revoked, seamlessly fall back
                // to the prayer's built-in sound so the user never misses a prayer alert.
                if (primaryResult == EzanPlaybackStartResult.FAILED && !effectiveConfig.customRingtoneUri.isNullOrBlank()) {
                    val builtInFallback = BuiltInSounds.findById(effectiveConfig.soundId)
                    val fallbackUri = Uri.parse("android.resource://${context.packageName}/${builtInFallback.rawResId}")
                    EzanAudioFocusPlayer.play(
                        context = context,
                        soundUri = fallbackUri,
                        useAlarmStream = useAlarmStream,
                        pauseDuringCall = pauseDuringCall,
                        silenceOnFlip = silenceOnFlip,
                        silenceOnVolumeKey = silenceOnVolumeKey,
                        silenceOnPowerKey = silenceOnPowerKey,
                        volumePercent = ezanVolumePercent,
                        playbackInfo = playbackInfo.copy(soundLabel = builtInFallback.title),
                        fadeInDurationSeconds = fadeInDurationSeconds,
                        minimumDurationMs = minimumDurationMs
                    )
                } else {
                    primaryResult
                }
            }
        }

        val suppressedForCall = callActiveNow ||
            playbackResult == EzanPlaybackStartResult.SUPPRESSED_FOR_CALL
        val playbackStarted = playbackResult == EzanPlaybackStartResult.STARTED

        // Emergency tactile fallback if MediaPlayer unexpectedly failed during a sound alert
        if (effectiveMode == AlertMode.SOUND && !suppressedForCall && playbackResult == EzanPlaybackStartResult.FAILED) {
            triggerEmergencyAlarmVibration(context)
        }

        val isDeviceLockedOrScreenOff = AlertPresentationPolicy.isDeviceLockedOrScreenOff(context)
        val presentationMode = AlertPresentationPolicy.resolve(
            playbackStarted = playbackStarted,
            fullScreenSilenceEnabled = fullScreenSilenceEnabled,
            isAppInForeground = AlertPresentationPolicy.isAppInForeground,
            isDeviceLockedOrScreenOff = isDeviceLockedOrScreenOff,
            canUseFullScreenIntent = AlertPresentationPolicy.canUseFullScreenIntent(context)
        )
        val isFullScreenMode = presentationMode == AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN

        val channelId = ensureChannel(
            context = context,
            mode = if (suppressedForCall) AlertMode.SILENT else effectiveMode
        )
        val silentChannelId = ensureChannel(context, AlertMode.SILENT)

        val mainOpenIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            when {
                isFridaySpecial -> 98
                isSahurAlarm -> 99
                else -> prayerType.ordinal
            },
            mainOpenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alertScreenIntent = PrayerAlertActivity.buildLaunchIntent(context, playbackInfo)
        val alertScreenPendingIntent = PendingIntent.getActivity(
            context,
            5000 + notificationId,
            alertScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, EzanStopReceiver::class.java).apply {
            action = EzanStopReceiver.ACTION_STOP_EZAN
            putExtra(EzanStopReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            4000 + notificationId,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            isSahurAlarm -> context.getString(R.string.notif_sahur_title, reminderMinutes)
            isFridaySpecial -> context.getString(R.string.notif_friday_reminder_title, reminderMinutes)
            isPreReminder -> context.getString(
                R.string.notif_reminder_title,
                prayerType.turkishDative,
                reminderMinutes
            )
            else -> context.getString(R.string.notif_prayer_arrived_title, prayerType.turkishName)
        }

        val baseBody = when {
            isTest -> if (prayerTime.isNotBlank()) "Saat $prayerTime · Test" else "Test bildirimi"
            isSahurAlarm -> context.getString(R.string.notif_sahur_body, prayerTime)
            isFridaySpecial -> context.getString(R.string.notif_friday_reminder_body, prayerTime)
            isPreReminder -> context.getString(R.string.notif_reminder_body, prayerTime)
            else -> if (prayerTime.isNotBlank()) {
                context.getString(R.string.notif_prayer_arrived_body, prayerTime)
            } else {
                "Namaz vakti girdi"
            }
        }

        val body = if (suppressedForCall) {
            "$baseBody · ${context.getString(R.string.notif_call_paused_suffix)}"
        } else {
            baseBody
        }

        val contentIntent = if (playbackStarted) alertScreenPendingIntent else mainPendingIntent

        val legacyFullScreenAlert = Build.VERSION.SDK_INT < Build.VERSION_CODES.O &&
            isFullScreenMode &&
            !suppressedForCall

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_gun)
            .setContentTitle(title)
            .setContentText(body)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(
                when {
                    suppressedForCall -> NotificationCompat.PRIORITY_DEFAULT
                    isFullScreenMode -> NotificationCompat.PRIORITY_MAX
                    legacyFullScreenAlert -> NotificationCompat.PRIORITY_MAX
                    else -> NotificationCompat.PRIORITY_HIGH
                }
            )
            .setCategory(
                if ((useAlarmStream || isFullScreenMode) && !suppressedForCall) {
                    NotificationCompat.CATEGORY_ALARM
                } else {
                    NotificationCompat.CATEGORY_REMINDER
                }
            )
            .setOngoing(playbackStarted && !suppressedForCall)
            .setAutoCancel(!playbackStarted || suppressedForCall)
            .setOnlyAlertOnce(false)
            .setContentIntent(contentIntent)
            .apply {
                if (playbackStarted) {
                    setDeleteIntent(stopPendingIntent)
                }
            }

        if (playbackStarted) {
            builder.addAction(
                R.drawable.ic_vakit_bell_off,
                context.getString(R.string.notif_stop_ezan_action),
                stopPendingIntent
            )
        }

        if (isFullScreenMode) {
            builder.setFullScreenIntent(alertScreenPendingIntent, true)
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setSound(null)
            if (!suppressedForCall && (effectiveMode == AlertMode.SOUND || effectiveMode == AlertMode.VIBRATE)) {
                builder.setVibrate(longArrayOf(0, 280, 150, 280))
            } else {
                builder.setVibrate(longArrayOf(0L))
            }
        }

        // Clean swipeable summary notification installed by EzanPlaybackService once playback
        // completes naturally (prevents stuck ongoing notification with stale "Ezanı Sustur" button).
        val completedSummaryNotification: Notification = NotificationCompat.Builder(context, silentChannelId)
            .setSmallIcon(R.drawable.ic_notification_gun)
            .setContentTitle(title)
            .setContentText(baseBody)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(mainPendingIntent)
            .build()

        // Even when POST_NOTIFICATIONS is revoked, still promote EzanPlaybackService (keeps
        // playback alive out of Cached App Freezer) and launch full-screen alarm screen if unlocked!
        return runCatching {
            val builtNotification = builder.build()

            // When the user is actively using their phone (screen unlocked, outside our app) and
            // full-screen alarm mode is active, launch PrayerAlertActivity IMMEDIATELY right here
            // inside the AlarmManager.setAlarmClock() BAL exemption window so the full-screen alarm
            // covers the screen immediately instead of showing a top banner!
            if (isFullScreenMode && !isDeviceLockedOrScreenOff) {
                launchFullScreenAlarmActivity(
                    context = context,
                    alertScreenIntent = alertScreenIntent,
                    alertScreenPendingIntent = alertScreenPendingIntent,
                    preferPendingIntent = false
                )
            }

            val promotion = if (playbackStarted && !suppressedForCall) {
                EzanPlaybackService.promoteWithNotification(
                    context = context,
                    notificationId = notificationId,
                    notification = builtNotification,
                    completedSummaryNotification = completedSummaryNotification,
                    fallbackTitle = title,
                    fallbackBody = body,
                    alertScreenIntent = alertScreenIntent,
                    alertScreenPendingIntent = alertScreenPendingIntent,
                    isFullScreenMode = isFullScreenMode,
                    isDeviceLockedOrScreenOff = isDeviceLockedOrScreenOff,
                    hasNotificationPermission = hasNotifPerm
                )
            } else {
                FgsPromotionResult(serviceStarted = false, foregroundPosted = false)
            }

            if (!hasNotifPerm) {
                return playbackStarted
            }

            // Single-authority rule:
            // - On real devices (background Dispatchers.IO), when FGS started cleanly,
            //   EzanPlaybackService is the sole poster via startForeground() (zero double notify()).
            // - Only fall back to NotificationManagerCompat.notify() if FGS did NOT start, or
            //   on synchronous main-thread calls (e.g. Robolectric unit tests).
            val shouldFallbackNotify = !promotion.foregroundPosted &&
                (!promotion.serviceStarted || Looper.myLooper() == Looper.getMainLooper())
            if (shouldFallbackNotify) {
                NotificationManagerCompat.from(context).notify(notificationId, builtNotification)
                // If FGS couldn't start while screen is locked/off, still run a 950ms failsafe
                // in case HyperOS throttled fullScreenIntent.
                if (!promotion.serviceStarted && isFullScreenMode && isDeviceLockedOrScreenOff) {
                    val appCtx = context.applicationContext
                    failsafeScope.launch {
                        delay(950L)
                        if (EzanAudioFocusPlayer.activePlayback.value != null && !PrayerAlertActivity.isActivityResumed) {
                            wakeScreenBrieflyIfOff(appCtx)
                            launchFullScreenAlarmActivity(
                                context = appCtx,
                                alertScreenIntent = alertScreenIntent,
                                alertScreenPendingIntent = alertScreenPendingIntent,
                                preferPendingIntent = true
                            )
                        }
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    internal fun launchFullScreenAlarmActivity(
        context: Context,
        alertScreenIntent: Intent,
        alertScreenPendingIntent: PendingIntent,
        preferPendingIntent: Boolean
    ) {
        if (preferPendingIntent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val launchedViaPendingIntent = runCatching {
                val options = buildBalAllowedOptions()
                alertScreenPendingIntent.send(
                    context,
                    0,
                    null,
                    null,
                    null,
                    null,
                    options.toBundle()
                )
                true
            }.getOrDefault(false)
            if (launchedViaPendingIntent && PrayerAlertActivity.isActivityResumed) return
        }
        val directLaunched = runCatching {
            context.startActivity(alertScreenIntent)
            true
        }.getOrDefault(false)
        if (!directLaunched && !preferPendingIntent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                val options = buildBalAllowedOptions()
                alertScreenPendingIntent.send(
                    context,
                    0,
                    null,
                    null,
                    null,
                    null,
                    options.toBundle()
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun buildBalAllowedOptions(): ActivityOptions {
        val options = ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= 36) {
            options.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            options.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            )
        }
        return options
    }

    private fun triggerEmergencyAlarmVibration(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            } ?: return
            val pattern = longArrayOf(0, 450, 200, 450, 200, 600)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createWaveform(pattern, -1)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val attrs = android.os.VibrationAttributes.Builder()
                        .setUsage(android.os.VibrationAttributes.USAGE_ALARM)
                        .build()
                    vibrator.vibrate(effect, attrs)
                } else {
                    @Suppress("DEPRECATION")
                    val audioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .build()
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(effect, audioAttrs)
                }
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }
    }

    @Suppress("DEPRECATION")
    internal fun wakeScreenBrieflyIfOff(context: Context) {
        runCatching {
            val pm = context.getSystemService(PowerManager::class.java) ?: return
            if (!pm.isInteractive) {
                EzanAudioFocusPlayer.notifyBriefScreenWake(4_000L)
                val wakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "vakit:alarm_screen_wake"
                )
                wakeLock.setReferenceCounted(false)
                wakeLock.acquire(4_000L)
            }
        }
    }

    private fun ensureChannel(
        context: Context,
        mode: AlertMode
    ): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return "vakit_legacy"
        }
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return CHANNEL_SILENT

        val channelId: String
        val channelName: String
        val importance: Int
        val vibrate: Boolean

        when (mode) {
            AlertMode.SILENT -> {
                channelId = CHANNEL_SILENT
                channelName = "Sessiz Vakit Bildirimleri"
                importance = NotificationManager.IMPORTANCE_DEFAULT
                vibrate = false
            }
            AlertMode.VIBRATE -> {
                channelId = CHANNEL_VIBRATE
                channelName = "Titreşimli Vakit Bildirimleri"
                importance = NotificationManager.IMPORTANCE_HIGH
                vibrate = true
            }
            AlertMode.SOUND -> {
                channelId = CHANNEL_VISUAL_AUDIOFOCUS
                channelName = context.getString(R.string.notif_channel_default_name)
                importance = NotificationManager.IMPORTANCE_HIGH
                vibrate = true
            }
        }

        runCatching {
            if (mode == AlertMode.SOUND) {
                runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_VISUAL_AUDIOFOCUS) }
            }
            if (manager.getNotificationChannel(channelId) == null) {
                val channel = NotificationChannel(channelId, channelName, importance).apply {
                    description = context.getString(R.string.notif_channel_default_desc)
                    enableVibration(vibrate)
                    when (mode) {
                        AlertMode.SOUND -> {
                            val silentAlarmUri = Uri.parse(
                                "android.resource://${context.packageName}/${R.raw.alarm_channel_silent}"
                            )
                            val alarmAudioAttrs = AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                            setSound(silentAlarmUri, alarmAudioAttrs)
                            runCatching { setBypassDnd(true) }
                        }
                        AlertMode.VIBRATE -> {
                            setSound(null, null)
                            runCatching { setBypassDnd(true) }
                        }
                        AlertMode.SILENT -> {
                            setSound(null, null)
                        }
                    }
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
        return channelId
    }
}
