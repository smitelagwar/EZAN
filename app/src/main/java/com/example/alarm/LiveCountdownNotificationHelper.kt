package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.DailyPrayerTimes
import com.example.model.FastingCountdown
import com.example.model.LiveNotificationStyle
import com.example.model.NextPrayerCountdown
import com.example.model.PrayerType
import com.example.model.UserPreferences
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Battery-free, Google Play compliant Live Countdown & Android 16 Live Updates engine.
 *
 * Supports three customizable notification styles:
 * - [LiveNotificationStyle.PROGRESS]: Official Android 16 Live Update template using
 *   [NotificationCompat.ProgressStyle], [NotificationCompat.Builder.setRequestPromotedOngoing],
 *   [NotificationCompat.Builder.setShortCriticalText] (<= 7 chars status chip), native system
 *   countdown chronometer, and a silent IMPORTANCE_DEFAULT channel for system promotion.
 * - [LiveNotificationStyle.COMPACT]: Clean large-typography DecoratedCustomViewStyle RemoteViews.
 * - [LiveNotificationStyle.DAILY_SCHEDULE]: Countdown header + all 6 daily prayer times strip.
 *
 * Also supports one-tap background "Bugünlük Sustur" / "Sesleri Aç" quick action, Unpin action,
 * dismissal respect via deleteIntent, and lock-screen privacy visibility control.
 */
object LiveCountdownNotificationHelper {

    const val NOTIFICATION_ID_LIVE_COUNTDOWN = 9701
    const val CHANNEL_LIVE_COUNTDOWN = "vakit_channel_live_countdown_v1"
    const val CHANNEL_LIVE_LOCKSCREEN = "vakit_channel_live_lockscreen_v3"
    const val CHANNEL_LIVE_UPDATE_PROMOTED = "vakit_channel_live_update_v3"
    private const val LEGACY_CHANNEL_LIVE_UPDATE_V2 = "vakit_channel_live_update_v2"

    @Volatile
    private var lastPostedChannelId: String? = null

    @Volatile
    private var lastPostedLockScreenVisible: Boolean? = null

    @Volatile
    private var lastPostedPinToTop: Boolean? = null

    @Volatile
    private var lastPostedPromoted: Boolean? = null

    @Volatile
    private var lastPostedStyle: LiveNotificationStyle? = null

    @Volatile
    private var lastPostedCanPromoted: Boolean? = null

    @Volatile
    private var lastPostedCanHyperFocus: Boolean? = null

    @Volatile
    var lastPostedHasPromotableCharacteristics: Boolean = false
        private set

    private const val REQUEST_CODE_LIVE_REFRESH = 3601
    private const val REQUEST_CODE_OPEN_APP = 3602
    private const val REQUEST_CODE_TOGGLE_MUTE = 3603
    private const val REQUEST_CODE_UNPIN = 3604
    private const val REQUEST_CODE_DISMISSED = 3605

    const val ACTION_REFRESH_LIVE_COUNTDOWN = "com.example.alarm.ACTION_REFRESH_LIVE_COUNTDOWN"
    const val ACTION_TOGGLE_MUTE_FROM_NOTIFICATION = "com.example.alarm.ACTION_TOGGLE_MUTE_FROM_NOTIFICATION"
    const val ACTION_UNPIN_LIVE_NOTIFICATION = "com.example.alarm.ACTION_UNPIN_LIVE_NOTIFICATION"
    const val ACTION_DISMISSED_LIVE_NOTIFICATION = "com.example.alarm.ACTION_DISMISSED_LIVE_NOTIFICATION"

    private const val EMERALD_PROGRESS_COLOR = 0xFF0E7A5D.toInt()
    private const val GOLD_MILESTONE_COLOR = 0xFFD99B26.toInt()

    fun supportsAndroid16LiveUpdates(): Boolean = Build.VERSION.SDK_INT >= 36

    fun canPostPromotedLiveUpdates(context: Context): Boolean {
        if (!supportsAndroid16LiveUpdates()) return false
        return runCatching {
            NotificationManagerCompat.from(context).canPostPromotedNotifications()
        }.getOrDefault(false)
    }

    fun openLiveUpdateSettings(context: Context) {
        val promotedIntent = if (Build.VERSION.SDK_INT >= 36) {
            Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            null
        }
        val fallbackIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        val launched = promotedIntent?.let { intent ->
            BatteryHealthHelper.launchInHostTask(context, intent)
        } ?: false
        if (!launched) {
            BatteryHealthHelper.launchInHostTask(context, fallbackIntent)
        }
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        BatteryHealthHelper.launchInHostTask(context, intent)
    }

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

    /**
     * Compact <= 7 character critical text for Android 16 Status Bar Live Update chip.
     * Examples: "İkn 42d", "Akş 1s", "İms 3s", "İft 18d", "Sessiz".
     */
    fun formatShortCriticalChipText(
        countdown: NextPrayerCountdown,
        fastingCountdown: FastingCountdown?,
        isFastingModeActive: Boolean,
        isMutedNow: Boolean
    ): String {
        if (isMutedNow) return "Sessiz"
        val abbr = if (isFastingModeActive && fastingCountdown != null) {
            if (fastingCountdown.isIftarTarget) "İft" else "Sah"
        } else {
            shortPrayerAbbr(countdown.nextPrayer)
        }
        val hours = if (isFastingModeActive && fastingCountdown != null) {
            fastingCountdown.remainingHours
        } else {
            countdown.remainingHours
        }
        val minutes = if (isFastingModeActive && fastingCountdown != null) {
            fastingCountdown.remainingMinutes
        } else {
            countdown.remainingMinutes
        }
        val rem = when {
            hours >= 1 -> "${hours}s"
            minutes >= 1 -> "${minutes}d"
            else -> "<1d"
        }
        return "$abbr $rem".take(7)
    }

    fun formatLiveSubtitle(
        cityDisplayName: String = "",
        isMutedToday: Boolean,
        nextPrayerClockTime: String? = null,
        showNextTime: Boolean = false,
        showCity: Boolean = false,
        muteLabelOverride: String? = null
    ): String {
        val parts = mutableListOf<String>()
        if (showNextTime && !nextPrayerClockTime.isNullOrBlank()) {
            parts.add("Saat $nextPrayerClockTime")
        }
        if (showCity && cityDisplayName.isNotBlank()) {
            parts.add(cityDisplayName)
        }
        if (isMutedToday) {
            parts.add(muteLabelOverride ?: "Bugünlük sessizde")
        }
        return parts.joinToString(" · ")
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
        val isMutedNow = prefs.isGloballyMuted(today.dateIso, now.timeInMillis)
        val muteDisplayLabel = when {
            prefs.isMutedToday(today.dateIso) -> "Bugünlük sessizde"
            prefs.isTimedMuteActive(now.timeInMillis) -> "Geçici sessizde"
            else -> "Bugünlük sessizde"
        }
        val city = prefs.resolveSelectedCity(TurkeyCitiesData.findById(prefs.selectedCityId))

        val targetLabel = formatLiveTargetLabel(countdown, fastingCountdown, isFastingActive)
        val nextClockTime = if (isFastingActive && fastingCountdown != null) {
            fastingCountdown.targetTime
        } else {
            countdown.nextPrayerTime
        }
        val progressFraction = if (isFastingActive && fastingCountdown != null) {
            fastingCountdown.periodProgress
        } else {
            countdown.periodProgress
        }.coerceIn(0f, 1f)

        val title = formatLiveTitle(countdown, fastingCountdown, isFastingActive)
        val metaSubtitle = formatLiveSubtitle(
            cityDisplayName = city.displayName,
            isMutedToday = isMutedNow,
            nextPrayerClockTime = nextClockTime,
            showNextTime = prefs.liveNotificationShowNextTime,
            showCity = prefs.liveNotificationShowCity,
            muteLabelOverride = muteDisplayLabel
        )
        val nowWallMillis = now.timeInMillis
        val targetEpochMillis = if (isFastingActive && fastingCountdown != null) {
            fastingCountdown.targetEpochMillis
        } else {
            countdown.targetEpochMillis
        }.coerceAtLeast(nowWallMillis + 1_000L)
        val remainingMillis = (targetEpochMillis - nowWallMillis).coerceAtLeast(1_000L)
        val chronometerBase = computeChronometerBaseElapsed(targetEpochMillis, nowWallMillis)
        val legacyCountdownText = formatLegacyCountdownText(remainingMillis)

        val showOnLockScreen = prefs.liveNotificationShowOnLockScreen
        val pinToTop = prefs.liveNotificationPinToTop
        val isPromotedChipRequested = showOnLockScreen &&
            prefs.liveNotificationPromotedEnabled &&
            prefs.liveNotificationStyle == LiveNotificationStyle.PROGRESS
        val isAndroid16PromotedActive = isPromotedChipRequested && supportsAndroid16LiveUpdates()
        val isAndroid15NativeCapsuleMode = isPromotedChipRequested &&
            Build.VERSION.SDK_INT == Build.VERSION_CODES.VANILLA_ICE_CREAM
        val attachHyperIsland = isPromotedChipRequested && HyperIslandHelper.supportsHyperIslandExtras(context)
        val canPromotedNow = canPostPromotedLiveUpdates(context)
        val canHyperFocusNow = HyperIslandHelper.canShowFocusNotifications(context)

        val usePromotedChannel = showOnLockScreen && (pinToTop || isPromotedChipRequested)
        val channelId = when {
            !showOnLockScreen -> CHANNEL_LIVE_COUNTDOWN
            usePromotedChannel -> CHANNEL_LIVE_UPDATE_PROMOTED
            else -> CHANNEL_LIVE_LOCKSCREEN
        }
        ensureLiveChannels(context)

        val needsFreshPost = (lastPostedChannelId != null && lastPostedChannelId != channelId) ||
            (lastPostedLockScreenVisible != null && lastPostedLockScreenVisible != showOnLockScreen) ||
            (lastPostedPinToTop != null && lastPostedPinToTop != pinToTop) ||
            (lastPostedPromoted != null && lastPostedPromoted != isPromotedChipRequested) ||
            (lastPostedStyle != null && lastPostedStyle != prefs.liveNotificationStyle) ||
            (lastPostedCanPromoted != null && lastPostedCanPromoted != canPromotedNow) ||
            (lastPostedCanHyperFocus != null && lastPostedCanHyperFocus != canHyperFocusNow)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deletePi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_DISMISSED,
            Intent(context, LiveCountdownReceiver::class.java).apply {
                action = ACTION_DISMISSED_LIVE_NOTIFICATION
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lockScreenVisibility = if (showOnLockScreen) {
            NotificationCompat.VISIBILITY_PUBLIC
        } else {
            NotificationCompat.VISIBILITY_SECRET
        }
        val notificationPriority = when {
            showOnLockScreen && (pinToTop || isPromotedChipRequested) -> NotificationCompat.PRIORITY_HIGH
            showOnLockScreen -> NotificationCompat.PRIORITY_DEFAULT
            else -> NotificationCompat.PRIORITY_LOW
        }
        val notificationCategory = if (isAndroid16PromotedActive || isAndroid15NativeCapsuleMode) {
            NotificationCompat.CATEGORY_PROGRESS
        } else {
            NotificationCompat.CATEGORY_STATUS
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_gun)
            .setColor(EMERALD_PROGRESS_COLOR)
            .setColorized(false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setDefaults(0)
            // Keep silent via channel sound=null & vibration=false when lock-screen display is ON;
            // calling setSilent(true) demotes the notification into Android/HyperOS's minimized
            // silent bucket which SystemUI hides from the lock screen by default.
            .setSilent(!showOnLockScreen)
            .setVisibility(lockScreenVisibility)
            .setPriority(notificationPriority)
            .setCategory(notificationCategory)
            .setContentIntent(openPi)
            .setDeleteIntent(deletePi)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setSound(null)
            builder.setVibrate(longArrayOf(0L))
        }

        if (pinToTop) {
            // Lexicographically first sort key keeps Vakit pinned at the top of the notification
            // shade without leaking promoted-ongoing flags onto non-promotable RemoteViews styles.
            builder.setSortKey("0000")
        }

        when (prefs.liveNotificationStyle) {
            LiveNotificationStyle.PROGRESS -> {
                val progressUnits = (progressFraction * 1000f).roundToInt().coerceIn(0, 1000)
                val headerTitle = if (prefs.liveNotificationShowNextTime) {
                    "$targetLabel · $nextClockTime"
                } else {
                    targetLabel
                }
                val bodyText = when {
                    isMutedNow -> "$muteDisplayLabel · $title"
                    else -> title
                }
                val chipText = formatShortCriticalChipText(
                    countdown = countdown,
                    fastingCountdown = fastingCountdown,
                    isFastingModeActive = isFastingActive,
                    isMutedNow = isMutedNow
                )

                if (supportsAndroid16LiveUpdates()) {
                    val progressStyle = NotificationCompat.ProgressStyle()
                        .setStyledByProgress(true)
                        .setProgress(progressUnits)
                        .setProgressTrackerIcon(
                            IconCompat.createWithResource(context, R.drawable.ic_notification_gun)
                        )
                        .addProgressSegment(
                            NotificationCompat.ProgressStyle.Segment(1000)
                                .setColor(EMERALD_PROGRESS_COLOR)
                        )
                        .addProgressPoint(
                            NotificationCompat.ProgressStyle.Point(0)
                                .setColor(EMERALD_PROGRESS_COLOR)
                        )
                        .addProgressPoint(
                            NotificationCompat.ProgressStyle.Point(1000)
                                .setColor(GOLD_MILESTONE_COLOR)
                        )
                    builder
                        .setContentTitle(headerTitle)
                        .setContentText(bodyText)
                        .setStyle(progressStyle)
                        .setShowWhen(true)
                        .setWhen(targetEpochMillis)
                        .setUsesChronometer(true)
                        .setChronometerCountDown(true)

                    if (prefs.liveNotificationShowCity && city.displayName.isNotBlank()) {
                        builder.setSubText(city.displayName)
                    }
                    if (isAndroid16PromotedActive) {
                        builder
                            .setRequestPromotedOngoing(true)
                            .setShortCriticalText(chipText)
                    }
                    if (attachHyperIsland) {
                        val triggerFloat = lastPostedPromoted == null || needsFreshPost
                        builder.addExtras(
                            HyperIslandHelper.buildFocusExtrasBundle(
                                context = context,
                                targetLabel = targetLabel,
                                nextClockTime = nextClockTime,
                                bodyText = bodyText,
                                chipText = chipText,
                                targetEpochMillis = targetEpochMillis,
                                nowWallMillis = nowWallMillis,
                                progressFraction = progressFraction,
                                triggerFloat = triggerFloat
                            )
                        )
                    }
                    if (showOnLockScreen) {
                        val publicProgress = NotificationCompat.Builder(context, channelId)
                            .setSmallIcon(R.drawable.ic_notification_gun)
                            .setColor(EMERALD_PROGRESS_COLOR)
                            .setColorized(false)
                            .setOngoing(true)
                            .setContentTitle(headerTitle)
                            .setContentText(bodyText)
                            .setStyle(progressStyle)
                            .setShowWhen(true)
                            .setWhen(targetEpochMillis)
                            .setUsesChronometer(true)
                            .setChronometerCountDown(true)
                            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                            .setCategory(notificationCategory)
                            .apply {
                                if (prefs.liveNotificationShowCity && city.displayName.isNotBlank()) {
                                    setSubText(city.displayName)
                                }
                                if (isAndroid16PromotedActive) {
                                    setRequestPromotedOngoing(true)
                                    setShortCriticalText(chipText)
                                }
                            }
                            .build()
                        builder.setPublicVersion(publicProgress)
                    }
                } else if (isAndroid15NativeCapsuleMode) {
                    // Android 15 (HyperOS 2, ColorOS 15, OxygenOS 15, One UI 7, OriginOS 5, MagicOS 9):
                    // When the live capsule option is ON, use a clean native template with live
                    // countdown chronometer + standard progress bar (no opaque RemoteViews) so OEM
                    // live-alert / capsule parsers can read the countdown natively.
                    builder
                        .setContentTitle(headerTitle)
                        .setContentText(bodyText)
                        .setProgress(1000, progressUnits, false)
                        .setShowWhen(true)
                        .setWhen(targetEpochMillis)
                        .setUsesChronometer(true)
                        .setChronometerCountDown(true)

                    if (prefs.liveNotificationShowCity && city.displayName.isNotBlank()) {
                        builder.setSubText(city.displayName)
                    }
                    if (attachHyperIsland) {
                        val triggerFloat = lastPostedPromoted == null || needsFreshPost
                        builder.addExtras(
                            HyperIslandHelper.buildFocusExtrasBundle(
                                context = context,
                                targetLabel = targetLabel,
                                nextClockTime = nextClockTime,
                                bodyText = bodyText,
                                chipText = chipText,
                                targetEpochMillis = targetEpochMillis,
                                nowWallMillis = nowWallMillis,
                                progressFraction = progressFraction,
                                triggerFloat = triggerFloat
                            )
                        )
                    }
                    if (showOnLockScreen) {
                        val publicNative = NotificationCompat.Builder(context, channelId)
                            .setSmallIcon(R.drawable.ic_notification_gun)
                            .setColor(EMERALD_PROGRESS_COLOR)
                            .setColorized(false)
                            .setOngoing(true)
                            .setContentTitle(headerTitle)
                            .setContentText(bodyText)
                            .setProgress(1000, progressUnits, false)
                            .setShowWhen(true)
                            .setWhen(targetEpochMillis)
                            .setUsesChronometer(true)
                            .setChronometerCountDown(true)
                            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                            .setCategory(notificationCategory)
                            .apply {
                                if (prefs.liveNotificationShowCity && city.displayName.isNotBlank()) {
                                    setSubText(city.displayName)
                                }
                            }
                            .build()
                        builder.setPublicVersion(publicNative)
                    }
                } else {
                    // Android 7–14 (or Android 15 with live capsule OFF): render a bold,
                    // large-typography progress card without calling API 36+ Live Update APIs.
                    val progressViews = buildProgressRemoteViews(
                        context = context,
                        targetLabel = targetLabel,
                        chronometerBase = chronometerBase,
                        legacyCountdownText = legacyCountdownText,
                        metaSubtitle = metaSubtitle,
                        progressUnits = progressUnits,
                        isMutedNow = isMutedNow
                    )
                    builder
                        .setContentTitle(headerTitle)
                        .setContentText(bodyText)
                        .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                        .setCustomContentView(progressViews)
                        .setCustomBigContentView(progressViews)
                        .setShowWhen(false)
                        .setUsesChronometer(false)

                    if (attachHyperIsland) {
                        val triggerFloat = lastPostedPromoted == null || needsFreshPost
                        builder.addExtras(
                            HyperIslandHelper.buildFocusExtrasBundle(
                                context = context,
                                targetLabel = targetLabel,
                                nextClockTime = nextClockTime,
                                bodyText = bodyText,
                                chipText = chipText,
                                targetEpochMillis = targetEpochMillis,
                                nowWallMillis = nowWallMillis,
                                progressFraction = progressFraction,
                                triggerFloat = triggerFloat
                            )
                        )
                    }

                    if (showOnLockScreen) {
                        val publicProgress = NotificationCompat.Builder(context, channelId)
                            .setSmallIcon(R.drawable.ic_notification_gun)
                            .setColor(EMERALD_PROGRESS_COLOR)
                            .setContentTitle(headerTitle)
                            .setContentText(bodyText)
                            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                            .setCustomContentView(progressViews)
                            .setCustomBigContentView(progressViews)
                            .setShowWhen(false)
                            .setUsesChronometer(false)
                            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                            .setCategory(NotificationCompat.CATEGORY_STATUS)
                            .build()
                        builder.setPublicVersion(publicProgress)
                    }
                }
            }

            LiveNotificationStyle.COMPACT -> {
                val remoteViews = buildCompactRemoteViews(
                    context = context,
                    targetLabel = targetLabel,
                    chronometerBase = chronometerBase,
                    legacyCountdownText = legacyCountdownText,
                    metaSubtitle = metaSubtitle,
                    isMutedNow = isMutedNow
                )
                builder
                    .setContentTitle(title)
                    .apply {
                        if (metaSubtitle.isNotBlank()) setContentText(metaSubtitle)
                    }
                    .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                    .setCustomContentView(remoteViews)
                    .setCustomBigContentView(remoteViews)
                    .setShowWhen(false)
                    .setUsesChronometer(false)

                if (showOnLockScreen) {
                    val publicCompact = NotificationCompat.Builder(context, channelId)
                        .setSmallIcon(R.drawable.ic_notification_gun)
                        .setColor(EMERALD_PROGRESS_COLOR)
                        .setContentTitle(title)
                        .apply {
                            if (metaSubtitle.isNotBlank()) setContentText(metaSubtitle)
                        }
                        .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                        .setCustomContentView(remoteViews)
                        .setCustomBigContentView(remoteViews)
                        .setShowWhen(false)
                        .setUsesChronometer(false)
                        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                        .setCategory(NotificationCompat.CATEGORY_STATUS)
                        .build()
                    builder.setPublicVersion(publicCompact)
                }
            }

            LiveNotificationStyle.DAILY_SCHEDULE -> {
                val compactViews = buildCompactRemoteViews(
                    context = context,
                    targetLabel = targetLabel,
                    chronometerBase = chronometerBase,
                    legacyCountdownText = legacyCountdownText,
                    metaSubtitle = metaSubtitle,
                    isMutedNow = isMutedNow
                )
                val scheduleViews = buildScheduleRemoteViews(
                    context = context,
                    targetLabel = targetLabel,
                    chronometerBase = chronometerBase,
                    legacyCountdownText = legacyCountdownText,
                    metaSubtitle = metaSubtitle,
                    today = today,
                    nextPrayer = countdown.nextPrayer
                )
                builder
                    .setContentTitle(title)
                    .apply {
                        if (metaSubtitle.isNotBlank()) setContentText(metaSubtitle)
                    }
                    .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                    .setCustomContentView(compactViews)
                    .setCustomBigContentView(scheduleViews)
                    .setShowWhen(false)
                    .setUsesChronometer(false)

                if (showOnLockScreen) {
                    val publicSchedule = NotificationCompat.Builder(context, channelId)
                        .setSmallIcon(R.drawable.ic_notification_gun)
                        .setColor(EMERALD_PROGRESS_COLOR)
                        .setContentTitle(title)
                        .apply {
                            if (metaSubtitle.isNotBlank()) setContentText(metaSubtitle)
                        }
                        .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                        .setCustomContentView(compactViews)
                        .setCustomBigContentView(scheduleViews)
                        .setShowWhen(false)
                        .setUsesChronometer(false)
                        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                        .setCategory(NotificationCompat.CATEGORY_STATUS)
                        .build()
                    builder.setPublicVersion(publicSchedule)
                }
            }
        }

        // Quick background actions (1-tap Bugünlük Sustur / Sesleri Aç + Unpin)
        if (prefs.liveNotificationShowQuickActions) {
            val mutePi = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_TOGGLE_MUTE,
                Intent(context, LiveCountdownReceiver::class.java).apply {
                    action = ACTION_TOGGLE_MUTE_FROM_NOTIFICATION
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val muteActionLabel = if (isMutedNow) "Sesleri Aç" else "Bugünlük Sustur"
            val muteIcon = if (isMutedNow) R.drawable.ic_vakit_bell else R.drawable.ic_vakit_bell_off
            builder.addAction(muteIcon, muteActionLabel, mutePi)

            val unpinPi = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_UNPIN,
                Intent(context, LiveCountdownReceiver::class.java).apply {
                    action = ACTION_UNPIN_LIVE_NOTIFICATION
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_vakit_clear, "Kapat", unpinPi)
        }

        val notification = builder.build()
        lastPostedHasPromotableCharacteristics = if (Build.VERSION.SDK_INT >= 36) {
            runCatching { notification.hasPromotableCharacteristics() }.getOrDefault(false)
        } else {
            false
        }

        val posted = runCatching {
            val nm = NotificationManagerCompat.from(context)
            if (needsFreshPost) {
                nm.cancel(NOTIFICATION_ID_LIVE_COUNTDOWN)
            }
            nm.notify(NOTIFICATION_ID_LIVE_COUNTDOWN, notification)
            lastPostedChannelId = channelId
            lastPostedLockScreenVisible = showOnLockScreen
            lastPostedPinToTop = pinToTop
            lastPostedPromoted = isPromotedChipRequested
            lastPostedStyle = prefs.liveNotificationStyle
            lastPostedCanPromoted = canPromotedNow
            lastPostedCanHyperFocus = canHyperFocusNow
            true
        }.getOrDefault(false)

        if (posted) {
            val nowMs = nowWallMillis
            val nextRefreshAt = computeNextRefreshAtMillis(
                nowMs = nowMs,
                targetEpochMillis = targetEpochMillis,
                mutedUntilEpochMillis = prefs.mutedUntilEpochMillis,
                style = prefs.liveNotificationStyle,
                sdkInt = Build.VERSION.SDK_INT,
                promotedChipActive = isPromotedChipRequested
            )
            scheduleNextRefresh(context, nextRefreshAt)
        }
        return posted
    }

    internal fun computeNextRefreshAtMillis(
        nowMs: Long,
        targetEpochMillis: Long,
        mutedUntilEpochMillis: Long,
        style: LiveNotificationStyle,
        sdkInt: Int = Build.VERSION.SDK_INT,
        promotedChipActive: Boolean = false
    ): Long {
        // Flip cleanly ~1.5s after the prayer boundary even when < 60s remain (never clamp to +60s).
        val boundaryMs = (targetEpochMillis + 1_500L).coerceAtLeast(nowMs + 5_000L)
        val muteExpiryMs = if (mutedUntilEpochMillis > nowMs) {
            (mutedUntilEpochMillis + 1_500L).coerceAtLeast(nowMs + 5_000L)
        } else {
            Long.MAX_VALUE
        }
        val remainingMs = (targetEpochMillis - nowMs).coerceAtLeast(0L)
        val refreshStepMs = when {
            sdkInt < Build.VERSION_CODES.N -> 2 * 60_000L
            // Keep status-bar shortCriticalText chips ("İkn 42d" -> "İkn 41d") minute-accurate
            // during the final hour before the prayer while staying battery-friendly > 60m out.
            promotedChipActive && style == LiveNotificationStyle.PROGRESS && remainingMs < 60 * 60_000L -> {
                val remainderInMinute = remainingMs % 60_000L
                if (remainderInMinute in 5_000L..59_999L) remainderInMinute + 1_000L else 60_000L
            }
            style == LiveNotificationStyle.PROGRESS -> 5 * 60_000L
            else -> 15 * 60_000L
        }
        return minOf(boundaryMs, muteExpiryMs, nowMs + refreshStepMs)
    }

    internal fun formatLegacyCountdownText(remainingMillis: Long): String {
        val totalMinutes = ((remainingMillis.coerceAtLeast(0L) + 59_999L) / 60_000L).toInt()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 -> String.format(java.util.Locale.US, "%d sa %02d dk", hours, minutes)
            minutes > 0 -> String.format(java.util.Locale.US, "%d dk", minutes)
            else -> "< 1 dk"
        }
    }

    private fun RemoteViews.bindCountdownChronometer(
        viewId: Int,
        chronometerBase: Long,
        legacyCountdownText: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            setChronometer(viewId, chronometerBase, null, true)
            setChronometerCountDown(viewId, true)
        } else {
            // Android 6.0 (API 23) lacks setChronometerCountDown; display static formatted countdown
            // so the notification never counts upward in the wrong direction.
            setChronometer(viewId, SystemClock.elapsedRealtime(), legacyCountdownText, false)
            setTextViewText(viewId, legacyCountdownText)
        }
    }

    private fun buildProgressRemoteViews(
        context: Context,
        targetLabel: String,
        chronometerBase: Long,
        legacyCountdownText: String,
        metaSubtitle: String,
        progressUnits: Int,
        isMutedNow: Boolean
    ): RemoteViews = RemoteViews(context.packageName, R.layout.notification_live_progress).apply {
        setTextViewText(R.id.prog_target_label, targetLabel)
        bindCountdownChronometer(R.id.prog_countdown_chronometer, chronometerBase, legacyCountdownText)
        val cleanMeta = metaSubtitle
            .removeSuffix(" · Bugünlük sessizde")
            .removePrefix("Bugünlük sessizde")
            .removeSuffix(" · Geçici sessizde")
            .removePrefix("Geçici sessizde")
            .trim()
        if (cleanMeta.isNotBlank()) {
            setTextViewText(R.id.prog_meta_subtitle, cleanMeta)
            setViewVisibility(R.id.prog_meta_subtitle, View.VISIBLE)
        } else {
            setViewVisibility(R.id.prog_meta_subtitle, View.GONE)
        }
        setProgressBar(R.id.prog_period_bar, 1000, progressUnits.coerceIn(0, 1000), false)
        setViewVisibility(R.id.prog_muted_badge, if (isMutedNow) View.VISIBLE else View.GONE)
    }

    private fun buildCompactRemoteViews(
        context: Context,
        targetLabel: String,
        chronometerBase: Long,
        legacyCountdownText: String,
        metaSubtitle: String,
        isMutedNow: Boolean
    ): RemoteViews = RemoteViews(context.packageName, R.layout.notification_live_countdown).apply {
        setTextViewText(R.id.live_target_label, targetLabel)
        bindCountdownChronometer(R.id.live_countdown_chronometer, chronometerBase, legacyCountdownText)
        val cleanMeta = metaSubtitle
            .removeSuffix(" · Bugünlük sessizde")
            .removePrefix("Bugünlük sessizde")
            .removeSuffix(" · Geçici sessizde")
            .removePrefix("Geçici sessizde")
            .trim()
        if (cleanMeta.isNotBlank()) {
            setTextViewText(R.id.live_meta_subtitle, cleanMeta)
            setViewVisibility(R.id.live_meta_subtitle, View.VISIBLE)
        } else {
            setViewVisibility(R.id.live_meta_subtitle, View.GONE)
        }
        setViewVisibility(R.id.live_muted_badge, if (isMutedNow) View.VISIBLE else View.GONE)
    }

    private fun buildScheduleRemoteViews(
        context: Context,
        targetLabel: String,
        chronometerBase: Long,
        legacyCountdownText: String,
        metaSubtitle: String,
        today: DailyPrayerTimes,
        nextPrayer: PrayerType
    ): RemoteViews {
        val accentColor = ContextCompat.getColor(context, R.color.notif_countdown_accent)
        val primaryColor = ContextCompat.getColor(context, R.color.notif_countdown_primary)
        val secondaryColor = ContextCompat.getColor(context, R.color.notif_countdown_secondary)

        return RemoteViews(context.packageName, R.layout.notification_live_schedule).apply {
            setTextViewText(R.id.sched_target_label, targetLabel)
            bindCountdownChronometer(R.id.sched_countdown_chronometer, chronometerBase, legacyCountdownText)
            if (metaSubtitle.isNotBlank()) {
                setTextViewText(R.id.sched_meta_subtitle, metaSubtitle)
                setViewVisibility(R.id.sched_meta_subtitle, View.VISIBLE)
            } else {
                setViewVisibility(R.id.sched_meta_subtitle, View.GONE)
            }

            val slots = listOf(
                Triple(PrayerType.IMSAK, R.id.sched_lbl_imsak, R.id.sched_val_imsak),
                Triple(PrayerType.GUNES, R.id.sched_lbl_gunes, R.id.sched_val_gunes),
                Triple(PrayerType.OGLE, R.id.sched_lbl_ogle, R.id.sched_val_ogle),
                Triple(PrayerType.IKINDI, R.id.sched_lbl_ikindi, R.id.sched_val_ikindi),
                Triple(PrayerType.AKSAM, R.id.sched_lbl_aksam, R.id.sched_val_aksam),
                Triple(PrayerType.YATSI, R.id.sched_lbl_yatsi, R.id.sched_val_yatsi)
            )
            for ((type, lblId, valId) in slots) {
                val isNext = type == nextPrayer
                setTextViewText(valId, today.timeFor(type))
                setTextColor(lblId, if (isNext) accentColor else secondaryColor)
                setTextColor(valId, if (isNext) accentColor else primaryColor)
            }
        }
    }

    private fun shortPrayerAbbr(type: PrayerType): String = when (type) {
        PrayerType.IMSAK -> "İms"
        PrayerType.GUNES -> "Gün"
        PrayerType.OGLE -> "Öğl"
        PrayerType.IKINDI -> "İkn"
        PrayerType.AKSAM -> "Akş"
        PrayerType.YATSI -> "Yat"
    }

    fun cancel(context: Context) {
        lastPostedChannelId = null
        lastPostedLockScreenVisible = null
        lastPostedPinToTop = null
        lastPostedPromoted = null
        lastPostedStyle = null
        lastPostedCanPromoted = null
        lastPostedCanHyperFocus = null
        lastPostedHasPromotableCharacteristics = false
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
        val canExact = PrayerAlarmScheduler.canScheduleExactAlarms(context)
        runCatching {
            if (canExact) {
                alarmManager.setExact(AlarmManager.RTC, triggerAtMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pi)
            }
        }.onFailure {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pi)
            }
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
            runCatching { alarmManager.cancel(pi) }
            runCatching { pi.cancel() }
        }
    }

    fun ensureLiveChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        runCatching {
            if (manager.getNotificationChannel(CHANNEL_LIVE_COUNTDOWN) == null) {
                val lowChannel = NotificationChannel(
                    CHANNEL_LIVE_COUNTDOWN,
                    context.getString(R.string.notif_channel_live_countdown_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notif_channel_live_countdown_desc)
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                    setShowBadge(false)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_SECRET
                }
                manager.createNotificationChannel(lowChannel)
            }

            if (manager.getNotificationChannel(CHANNEL_LIVE_LOCKSCREEN) == null) {
                // IMPORTANCE_DEFAULT with null sound, vibration=false, lights=false and VISIBILITY_PUBLIC
                // stays 100% silent while remaining eligible for lock screen display on Android 12–16,
                // Xiaomi HyperOS, Samsung One UI, and Pixel SystemUI.
                val lockscreenChannel = NotificationChannel(
                    CHANNEL_LIVE_LOCKSCREEN,
                    context.getString(R.string.notif_channel_live_lockscreen_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = context.getString(R.string.notif_channel_live_lockscreen_desc)
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                    lightColor = Color.TRANSPARENT
                    setShowBadge(false)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(lockscreenChannel)
            }

            if (manager.getNotificationChannel(LEGACY_CHANNEL_LIVE_UPDATE_V2) != null) {
                runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_LIVE_UPDATE_V2) }
            }

            if (manager.getNotificationChannel(CHANNEL_LIVE_UPDATE_PROMOTED) == null) {
                // Silent IMPORTANCE_HIGH channel qualifies for Android 16 promoted Live Updates
                // AND Xiaomi HyperOS floating/Hyper Island presentation while remaining 100% silent
                // (sound=null, vibration=false, lights=false, onlyAlertOnce=true).
                val promotedChannel = NotificationChannel(
                    CHANNEL_LIVE_UPDATE_PROMOTED,
                    context.getString(R.string.notif_channel_live_update_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notif_channel_live_update_desc)
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                    lightColor = Color.TRANSPARENT
                    setShowBadge(false)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(promotedChannel)
            }
        }
    }
}
