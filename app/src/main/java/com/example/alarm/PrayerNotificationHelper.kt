package com.example.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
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

    private const val CHANNEL_SILENT = "vakit_channel_silent_v1"
    private const val CHANNEL_VIBRATE = "vakit_channel_vibrate_v1"
    private const val CHANNEL_VISUAL_AUDIOFOCUS = "vakit_channel_visual_af_v1"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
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
        ezanVolumePercent: Int = 85,
        fullScreenSilenceEnabled: Boolean = true
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        if (config.alertMode == AlertMode.SILENT && !isTest && !isFridaySpecial && !isPreReminder && !isSahurAlarm) return false

        val effectiveMode = if ((isTest || isFridaySpecial || isPreReminder || isSahurAlarm) && config.alertMode == AlertMode.SILENT) {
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
            else -> prayerType.ordinal * 10 + if (isPreReminder) 1 else 0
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
            silenceOnVolumeKeyEnabled = silenceOnVolumeKey
        )

        val callActiveNow = pauseDuringCall && EzanAudioFocusPlayer.isCallInProgress(context)

        // When SOUND mode is active, drive audio through EzanAudioFocusPlayer so AudioFocus,
        // independent ezan volume, flip-face-down, volume keys, and the giant Sustur UI stay in sync.
        var playbackResult: EzanPlaybackStartResult? = null
        if (effectiveMode == AlertMode.SOUND && soundUri != null) {
            playbackResult = if (callActiveNow) {
                EzanAudioFocusPlayer.stop(EzanStopReason.PHONE_CALL_OR_FOCUS_LOSS)
                EzanPlaybackStartResult.SUPPRESSED_FOR_CALL
            } else {
                EzanAudioFocusPlayer.play(
                    context = context,
                    soundUri = soundUri,
                    useAlarmStream = useAlarmStream,
                    pauseDuringCall = pauseDuringCall,
                    silenceOnFlip = silenceOnFlip,
                    silenceOnVolumeKey = silenceOnVolumeKey,
                    volumePercent = ezanVolumePercent,
                    playbackInfo = playbackInfo
                )
            }
        }

        val suppressedForCall = callActiveNow ||
            playbackResult == EzanPlaybackStartResult.SUPPRESSED_FOR_CALL ||
            playbackResult == EzanPlaybackStartResult.SUPPRESSED_NO_FOCUS

        val playbackStarted = playbackResult == EzanPlaybackStartResult.STARTED

        val presentationMode = AlertPresentationPolicy.resolve(
            playbackStarted = playbackStarted,
            fullScreenSilenceEnabled = fullScreenSilenceEnabled,
            isAppInForeground = AlertPresentationPolicy.isAppInForeground,
            isDeviceLockedOrScreenOff = AlertPresentationPolicy.isDeviceLockedOrScreenOff(context),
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
            isTest -> "Vakit Test Bildirimi · ${prayerType.turkishName}"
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
                prayerType.turkishName,
                reminderMinutes
            )
            else -> context.getString(R.string.notif_prayer_arrived_title, prayerType.turkishName)
        }

        val baseBody = when {
            isTest -> "$cityName · Seçili ses: ${effectiveConfig.effectiveSoundLabel}"
            isSahurAlarm -> context.getString(
                R.string.notif_sahur_body,
                cityName,
                prayerTime
            )
            isFridaySpecial -> context.getString(
                R.string.notif_friday_reminder_body,
                cityName,
                prayerTime
            )
            isPreReminder -> context.getString(
                R.string.notif_reminder_body,
                cityName,
                prayerType.turkishName,
                prayerTime
            )
            else -> context.getString(
                R.string.notif_prayer_arrived_body,
                cityName,
                prayerType.turkishName,
                prayerTime
            )
        }

        val body = if (suppressedForCall) {
            "$baseBody\n${context.getString(R.string.notif_call_paused_suffix)}"
        } else {
            baseBody
        }

        // When audio is playing, tapping anywhere on the heads-up banner opens the giant one-tap
        // Sustur screen so elderly users never struggle to hit a tiny notification action label.
        val contentIntent = if (playbackStarted) alertScreenPendingIntent else mainPendingIntent

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_gun)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(
                if (suppressedForCall) NotificationCompat.PRIORITY_LOW
                else NotificationCompat.PRIORITY_HIGH
            )
            .setCategory(
                if ((useAlarmStream || presentationMode == AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN) && !suppressedForCall) {
                    NotificationCompat.CATEGORY_ALARM
                } else {
                    NotificationCompat.CATEGORY_REMINDER
                }
            )
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .setDeleteIntent(stopPendingIntent)

        if (playbackStarted) {
            builder.addAction(
                R.drawable.ic_vakit_bell_off,
                context.getString(R.string.notif_stop_ezan_action),
                stopPendingIntent
            )
        }

        // Only attach fullScreenIntent when the screen is off/locked AND user + system permit it.
        // While the user is actively using another app (HEADS_UP_BANNER) or already inside ezan vakti
        // (IN_APP_OVERLAY), never force-launch a second full-screen Activity over their current work.
        if (presentationMode == AlertPresentationMode.LOCK_SCREEN_FULL_SCREEN) {
            builder.setFullScreenIntent(alertScreenPendingIntent, true)
        }

        // Legacy API 24–25 vibration fallback (sound itself is handled by EzanAudioFocusPlayer)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setSound(null)
            if (!suppressedForCall && (effectiveMode == AlertMode.SOUND || effectiveMode == AlertMode.VIBRATE)) {
                builder.setVibrate(longArrayOf(0, 280, 150, 280))
            }
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        }.getOrDefault(false)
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
                importance = NotificationManager.IMPORTANCE_LOW
                vibrate = false
            }
            AlertMode.VIBRATE -> {
                channelId = CHANNEL_VIBRATE
                channelName = "Titreşimli Vakit Bildirimleri"
                importance = NotificationManager.IMPORTANCE_HIGH
                vibrate = true
            }
            AlertMode.SOUND -> {
                // Visual high-importance channel; sound is played via EzanAudioFocusPlayer
                // for immediate AudioFocus & phone-call interruption control.
                channelId = CHANNEL_VISUAL_AUDIOFOCUS
                channelName = context.getString(R.string.notif_channel_default_name)
                importance = NotificationManager.IMPORTANCE_HIGH
                vibrate = true
            }
        }

        if (manager.getNotificationChannel(channelId) == null) {
            val channel = NotificationChannel(channelId, channelName, importance).apply {
                description = context.getString(R.string.notif_channel_default_desc)
                enableVibration(vibrate)
                setSound(null, null)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
        return channelId
    }
}

