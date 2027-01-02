package com.example.alarm

import android.Manifest
import android.app.ActivityOptions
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
import android.os.PowerManager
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

object PrayerNotificationHelper {

    private const val CHANNEL_SILENT = "vakit_channel_silent_v2"
    private const val CHANNEL_VIBRATE = "vakit_channel_vibrate_v1"
    private const val LEGACY_CHANNEL_VISUAL_AUDIOFOCUS = "vakit_channel_alarm_af_v2"
    internal const val CHANNEL_VISUAL_AUDIOFOCUS = "vakit_channel_alarm_af_v3"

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

        // Only genuinely active phone/VoIP calls suppress sound & mark the notification as call-paused.
        // Never treat denied background audio focus as a phone call.
        val suppressedForCall = callActiveNow ||
            playbackResult == EzanPlaybackStartResult.SUPPRESSED_FOR_CALL

        val playbackStarted = playbackResult == EzanPlaybackStartResult.STARTED

        // Even if Android 13+ POST_NOTIFICATIONS is revoked, sound has already started above so the
        // user still hears the ezan; only skip posting the status-bar notification.
        if (!hasNotifPerm) {
            return playbackStarted
        }

        val isDeviceLockedOrScreenOff = AlertPresentationPolicy.isDeviceLockedOrScreenOff(context)
        val presentationMode = AlertPresentationPolicy.resolve(
            playbackStarted = playbackStarted,
            fullScreenSilenceEnabled = fullScreenSilenceEnabled,
            isAppInForeground = AlertPresentationPolicy.isAppInForeground,
            isDeviceLockedOrScreenOff = isDeviceLockedOrScreenOff,
            canUseFullScreenIntent = AlertPresentationPolicy.canUseFullScreenIntent(context)
        )

        val channelId = ensureChannel(
            context = context,
            mode = if (suppressedForCall) AlertMode.SILENT else effectiveMode
        )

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
            isSahurAlarm -> context.getString(
                R.string.notif_sahur_title,
                reminderMinutes
            )
            isFridaySpecial -> context.getString(
                R.string.notif_friday_reminder_title,
                reminderMinutes
            )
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

        // When audio is playing, tapping anywhere on the heads-up banner opens the giant one-tap
        // Sustur screen so elderly users never struggle to hit a tiny notification action label.
        val contentIntent = if (playbackStarted) alertScreenPendingIntent else mainPendingIntent

        val legacyFullScreenAlert = Build.VERSION.SDK_INT < Build.VERSION_CODES.O &&
            presentationMode == AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN &&
            !suppressedForCall

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_gun)
            .setContentTitle(title)
            .setContentText(body)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(
                when {
                    suppressedForCall -> NotificationCompat.PRIORITY_DEFAULT
                    presentationMode == AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN -> NotificationCompat.PRIORITY_MAX
                    legacyFullScreenAlert -> NotificationCompat.PRIORITY_MAX
                    else -> NotificationCompat.PRIORITY_HIGH
                }
            )
            .setCategory(
                if ((useAlarmStream || presentationMode == AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN) && !suppressedForCall) {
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

        // Attach fullScreenIntent AND trigger direct full-screen alarm Activity launch when
        // full-screen alarm mode is active (behaves like a true alarm clock on both locked and
        // unlocked screens, including Xiaomi MIUI/HyperOS where fullScreenIntent alone is often throttled).
        if (presentationMode == AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN) {
            builder.setFullScreenIntent(alertScreenPendingIntent, true)
        }

        // Legacy API 23–25 vibration fallback (sound itself is handled by EzanAudioFocusPlayer)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setSound(null)
            if (!suppressedForCall && (effectiveMode == AlertMode.SOUND || effectiveMode == AlertMode.VIBRATE)) {
                builder.setVibrate(longArrayOf(0, 280, 150, 280))
            } else {
                builder.setVibrate(longArrayOf(0L))
            }
        }

        return runCatching {
            val builtNotification = builder.build()
            val isFullScreenMode = presentationMode == AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN

            // Promote active ezan/chime playback to a mediaPlayback Foreground Service so Android 12–16
            // Cached App Freezer and MIUI/HyperOS never freeze/kill audio mid-playback.
            // IMPORTANT: Do NOT call wakeScreenBrieflyIfOff() BEFORE posting fullScreenIntent;
            // waking the screen first flips PowerManager.isInteractive = true and makes SystemUI
            // downgrade fullScreenIntent instead of launching PrayerAlertActivity automatically.
            val promotion = if (playbackStarted && !suppressedForCall) {
                EzanPlaybackService.promoteWithNotification(
                    context = context,
                    notificationId = notificationId,
                    notification = builtNotification,
                    alertScreenIntent = alertScreenIntent,
                    alertScreenPendingIntent = alertScreenPendingIntent,
                    isFullScreenMode = isFullScreenMode,
                    isDeviceLockedOrScreenOff = isDeviceLockedOrScreenOff
                )
            } else {
                FgsPromotionResult(serviceStarted = false, foregroundPosted = false)
            }

            // Avoid double-posting the same notificationId when startForeground() already posted it
            // atomically; double-posting on HyperOS can cancel or suppress fullScreenIntent dispatch.
            if (!promotion.foregroundPosted) {
                NotificationManagerCompat.from(context).notify(notificationId, builtNotification)
                if (isFullScreenMode && !isDeviceLockedOrScreenOff) {
                    launchFullScreenAlarmActivity(
                        context = context,
                        alertScreenIntent = alertScreenIntent,
                        alertScreenPendingIntent = alertScreenPendingIntent,
                        preferPendingIntent = !promotion.serviceStarted
                    )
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
                val options = ActivityOptions.makeBasic().apply {
                    pendingIntentBackgroundActivityStartMode =
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                }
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
            if (launchedViaPendingIntent) return
        }
        runCatching { context.startActivity(alertScreenIntent) }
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
                // IMPORTANCE_DEFAULT with null sound & vibration=false keeps the visual card visible
                // without ringing or disrupting a phone call (IMPORTANCE_LOW gets hidden on Xiaomi/MIUI).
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
                // High-importance Alarm channel using a bundled 60ms pure-silence WAV with USAGE_ALARM
                // so Xiaomi HyperOS / Android 14–16 classify it as an active Alarm Clock channel
                // (never suppressing lock-screen popups or fullScreenIntent) while EzanAudioFocusPlayer
                // drives the actual audible ezan with zero double audio.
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
                    if (mode == AlertMode.SOUND) {
                        val silentAlarmUri = Uri.parse(
                            "android.resource://${context.packageName}/${R.raw.alarm_channel_silent}"
                        )
                        val alarmAudioAttrs = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                        setSound(silentAlarmUri, alarmAudioAttrs)
                        runCatching { setBypassDnd(true) }
                    } else {
                        setSound(null, null)
                    }
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
        return channelId
    }
}

