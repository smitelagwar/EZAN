package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.DailyPrayerTimes
import com.example.model.FastingCountdown
import com.example.model.NextPrayerCountdown
import com.example.model.UserPreferences
import java.util.Calendar

/**
 * Battery-free, Google Play compliant Live Countdown Notification for the status bar & lock screen.
 *
 * Uses a clean DecoratedCustomViewStyle RemoteViews containing a large, tabular Android Chronometer
 * (API 24+: setChronometerCountDown) so SystemUI ticks down every second natively with zero
 * foreground service, zero CPU wakeups, zero location clutter, and large legible typography.
 */
object LiveCountdownNotificationHelper {

    const val NOTIFICATION_ID_LIVE_COUNTDOWN = 9701
    private const val CHANNEL_LIVE_COUNTDOWN = "vakit_channel_live_countdown_v1"
    private const val REQUEST_CODE_LIVE_REFRESH = 3601
    private const val REQUEST_CODE_OPEN_APP = 3602
    const val ACTION_REFRESH_LIVE_COUNTDOWN = "com.example.alarm.ACTION_REFRESH_LIVE_COUNTDOWN"

    fun formatLiveTargetLabel(
        countdown: NextPrayerCountdown,
        fastingCountdown: FastingCountdown?,
        isFastingModeActive: Boolean
    ): String = if (isFastingModeActive && fastingCountdown != null) {
        fastingCountdown.targetDative
    } else {
        countdown.nextPrayer.turkishDative
    }

    fun formatLiveTitle(
        countdown: NextPrayerCountdown,
        fastingCountdown: FastingCountdown?,
        isFastingModeActive: Boolean
    ): String {
        return if (isFastingModeActive && fastingCountdown != null) {
            val shortRem = DiyanetPrayerCalculator.formatTurkishShortRemaining(
                fastingCountdown.remainingHours,
                fastingCountdown.remainingMinutes
            )
            "${fastingCountdown.targetDative} $shortRem"
        } else {
            val shortRem = DiyanetPrayerCalculator.formatTurkishShortRemaining(
                countdown.remainingHours,
                countdown.remainingMinutes
            )
            "${countdown.nextPrayer.turkishDative} $shortRem"
        }
    }

    fun formatLiveSubtitle(
        cityDisplayName: String = "",
        isMutedToday: Boolean
    ): String = if (isMutedToday) {
        "Bugünlük sessizde"
    } else {
        ""
    }

    fun computeChronometerBaseElapsed(
        targetEpochMillis: Long,
        nowWallMillis: Long = System.currentTimeMillis(),
        nowElapsedRealtime: Long = SystemClock.elapsedRealtime()
    ): Long {
        val remainingMs = (targetEpochMillis - nowWallMillis).coerceAtLeast(1_000L)
        return nowElapsedRealtime + remainingMs
    }

    fun syncNotification(
        context: Context,
        prefs: UserPreferences,
        today: DailyPrayerTimes,
        tomorrow: DailyPrayerTimes,
        now: Calendar = DiyanetPrayerCalculator.nowInTurkey()
    ): Boolean {
        if (!prefs.liveCountdownNotificationEnabled || !PrayerNotificationHelper.hasNotificationPermission(context)) {
            cancel(context)
            return false
        }

        val countdown = DiyanetPrayerCalculator.computeCountdown(today, tomorrow, now)
        val isRamadan = DiyanetPrayerCalculator.isRamadanDate(now, today.hijriDisplay)
        val isFastingActive = prefs.isFastingViewActive(isRamadan)
        val fastingCountdown = if (isFastingActive) {
            DiyanetPrayerCalculator.computeFastingCountdown(today, tomorrow, now)
        } else {
            null
        }
        val isMutedToday = prefs.isMutedToday(today.dateIso)

        val targetLabel = formatLiveTargetLabel(countdown, fastingCountdown, isFastingActive)
        val title = formatLiveTitle(countdown, fastingCountdown, isFastingActive)
        val subtitle = formatLiveSubtitle(isMutedToday = isMutedToday)
        val targetEpochMillis = if (isFastingActive && fastingCountdown != null) {
            fastingCountdown.targetEpochMillis
        } else {
            countdown.targetEpochMillis
        }.coerceAtLeast(System.currentTimeMillis() + 5_000L)
        val chronometerBase = computeChronometerBaseElapsed(targetEpochMillis)

        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remoteViews = RemoteViews(context.packageName, R.layout.notification_live_countdown).apply {
            setTextViewText(R.id.live_target_label, targetLabel)
            setChronometer(R.id.live_countdown_chronometer, chronometerBase, null, true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                setChronometerCountDown(R.id.live_countdown_chronometer, true)
            }
            setViewVisibility(
                R.id.live_muted_badge,
                if (isMutedToday) View.VISIBLE else View.GONE
            )
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_LIVE_COUNTDOWN)
            .setSmallIcon(R.drawable.ic_notification_gun)
            .setContentTitle(title)
            .apply {
                if (subtitle.isNotBlank()) {
                    setContentText(subtitle)
                }
            }
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(remoteViews)
            .setCustomBigContentView(remoteViews)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setUsesChronometer(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(openPi)
            .build()

        val posted = runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_LIVE_COUNTDOWN, notification)
            true
        }.getOrDefault(false)

        if (posted) {
            // Refresh right at the prayer boundary (and every 15 min so fallback text stays fresh)
            val nowMs = System.currentTimeMillis()
            val boundaryMs = (targetEpochMillis + 2_000L).coerceAtLeast(nowMs + 60_000L)
            val fifteenMinMs = nowMs + 15 * 60_000L
            val nextRefreshAt = minOf(boundaryMs, fifteenMinMs)
            scheduleNextRefresh(context, nextRefreshAt)
        }
        return posted
    }

    fun cancel(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_LIVE_COUNTDOWN)
        }
        cancelScheduledRefresh(context)
    }

    private fun scheduleNextRefresh(context: Context, triggerAtMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, LiveCountdownReceiver::class.java).apply {
            action = ACTION_REFRESH_LIVE_COUNTDOWN
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_LIVE_REFRESH,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pi)
        }
    }

    private fun cancelScheduledRefresh(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, LiveCountdownReceiver::class.java).apply {
            action = ACTION_REFRESH_LIVE_COUNTDOWN
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_LIVE_REFRESH,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_LIVE_COUNTDOWN) != null) return
        val channel = NotificationChannel(
            CHANNEL_LIVE_COUNTDOWN,
            context.getString(R.string.notif_channel_live_countdown_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notif_channel_live_countdown_desc)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }
}
