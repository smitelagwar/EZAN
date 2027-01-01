package com.example.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.VakitApplication
import com.example.alarm.PrayerAlarmScheduler
import com.example.data.TurkeyCitiesData
import com.example.domain.DiyanetPrayerCalculator
import com.example.model.AlertMode
import com.example.model.DailyPrayerTimes
import com.example.model.NextPrayerCountdown
import com.example.model.PrayerAlertConfig
import com.example.model.PrayerType
import com.example.model.TurkishCity
import com.example.model.UserPreferences
import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

enum class WidgetHeightTier {
    RIBBON,   // ~1 row (< 115dp): Sleek full-width twilight strip + live countdown + progress line
    COMPACT,  // ~2 rows (115-209dp): Atmospheric header + 6-column horizontal prayer strip
    MEDIUM,   // ~3 rows (210-339dp): Hero card with Celestial Horizon Arc + 2x3 glass prayer grid
    FULL      // ~4+ rows (>= 340dp): Full-screen app home screen mirror with hero + all 6 detailed rows
}

/**
 * Full-width, 4-tier height-adaptive Home Screen Widget for Vakit.
 *
 * - Always spans full screen width while allowing vertical resizing from 1 row up to full screen.
 * - Uses native Android Chronometer countdown (API 24+) so the remaining time ticks live every
 *   second on the home screen with zero background CPU drain.
 * - Uses Android 12+ responsive RemoteViews(Map<SizeF, RemoteViews>) for instant live transitions
 *   while dragging the resize handle, plus graceful Bundle-based height selection on API 24-30.
 * - Schedules an exact transition alarm at the next prayer boundary so sky atmosphere, active
 *   prayer highlight, and live countdown flip automatically without opening the app.
 */
class VakitWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgetsAsync(context, appWidgetManager, appWidgetIds, triggerNetworkSync = false)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidgetsAsync(context, appWidgetManager, intArrayOf(appWidgetId), triggerNetworkSync = false)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        requestUpdateAll(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelTransitionAlarm(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_REFRESH -> {
                runCatching {
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = manager.getAppWidgetIds(ComponentName(context, VakitWidgetProvider::class.java))
                    if (ids.isNotEmpty()) {
                        updateWidgetsAsync(context, manager, ids, triggerNetworkSync = true)
                    }
                    VakitMiniWidgetProvider.requestUpdateAll(context)
                    VakitGlassWidgetProvider.requestUpdateAll(context)
                }
            }
            ACTION_WIDGET_PRAYER_TRANSITION,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> {
                runCatching {
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = manager.getAppWidgetIds(ComponentName(context, VakitWidgetProvider::class.java))
                    if (ids.isNotEmpty()) {
                        updateWidgetsAsync(context, manager, ids, triggerNetworkSync = false)
                    }
                    VakitMiniWidgetProvider.requestUpdateAll(context)
                    VakitGlassWidgetProvider.requestUpdateAll(context)
                }
            }
        }
    }

    private fun updateWidgetsAsync(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        triggerNetworkSync: Boolean
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val app = context.applicationContext as? VakitApplication

        CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }).launch {
            var sharedSkyline: Bitmap? = null
            try {
                runCatching { com.example.alarm.PrayerAutoSilentManager.reconcileOnBootOrResume(context) }
                val snapshot = loadWidgetSnapshot(context, app, triggerNetworkSync)
                // Decode the skyline silhouette ONCE and reuse across all responsive widget tiers.
                sharedSkyline = WidgetAtmosphereRenderer.decodeCompactSkyline(context, 260)
                for (widgetId in appWidgetIds) {
                    val options = runCatching { appWidgetManager.getAppWidgetOptions(widgetId) }
                        .getOrNull() ?: Bundle.EMPTY
                    val views = buildAdaptiveRemoteViews(context, options, snapshot, sharedSkyline)
                    val updated = runCatching {
                        appWidgetManager.updateAppWidget(widgetId, views)
                        true
                    }.getOrDefault(false)
                    if (!updated) {
                        // Zero-bitmap fallback for launchers with strict Binder TransactionTooLarge limits:
                        // deliver a single pure-XML RemoteViews matching current widget height (no Bitmaps in IPC).
                        runCatching {
                            val fallbackViews = buildSingleTierViews(
                                context = context,
                                options = options,
                                snapshot = snapshot,
                                sharedSkyline = null,
                                forceLightweightBitmap = true,
                                omitBitmaps = true
                            )
                            appWidgetManager.updateAppWidget(widgetId, fallbackViews)
                        }
                    }
                }
                scheduleNextTransitionAlarm(context, snapshot.remainingMillis)
            } catch (_: Throwable) {
                // Defensive guard: never allow OEM launcher/widget IPC or OOM errors to crash process.
            } finally {
                runCatching { sharedSkyline?.recycle() }
                runCatching { pendingResult.finish() }
            }
        }
    }

    private data class WidgetSnapshot(
        val city: TurkishCity,
        val prefs: UserPreferences,
        val today: DailyPrayerTimes,
        val countdown: NextPrayerCountdown,
        val remainingMillis: Long,
        val cachedDaysCount: Int,
        val isFriday: Boolean
    )

    private suspend fun loadWidgetSnapshot(
        context: Context,
        app: VakitApplication?,
        triggerNetworkSync: Boolean
    ): WidgetSnapshot {
        val now = DiyanetPrayerCalculator.nowInTurkey()
        val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }

        val prefs = runCatching { app?.container?.preferencesRepository?.getSnapshot() }
            .getOrNull() ?: UserPreferences()
        var city = prefs.resolveSelectedCity(TurkeyCitiesData.findById(prefs.selectedCityId))

        if (triggerNetworkSync && app != null) {
            runCatching {
                val (enrichedCity, syncResult) = app.container.prayerRepository.resolveAndSyncAtLeast30Days(city)
                if (syncResult.isSuccess &&
                    (enrichedCity.diyanetIlceId != city.diyanetIlceId ||
                        enrichedCity.diyanetSehirId != city.diyanetSehirId)
                ) {
                    app.container.preferencesRepository.saveSelectedLocation(
                        city = enrichedCity,
                        markSetupComplete = prefs.hasCompletedSetup
                    )
                    city = enrichedCity
                }
            }
        }

        val today = runCatching {
            app?.container?.prayerRepository?.getDayImmediate(
                city = city,
                year = now.get(Calendar.YEAR),
                month1Based = now.get(Calendar.MONTH) + 1,
                dayOfMonth = now.get(Calendar.DAY_OF_MONTH),
                temkinOffsetMinutes = prefs.temkinOffsetMinutes
            )
        }.getOrNull() ?: DiyanetPrayerCalculator.calculateDay(
            city,
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH) + 1,
            now.get(Calendar.DAY_OF_MONTH),
            prefs.temkinOffsetMinutes
        )

        val tomorrowTimes = runCatching {
            app?.container?.prayerRepository?.getDayImmediate(
                city = city,
                year = tomorrow.get(Calendar.YEAR),
                month1Based = tomorrow.get(Calendar.MONTH) + 1,
                dayOfMonth = tomorrow.get(Calendar.DAY_OF_MONTH),
                temkinOffsetMinutes = prefs.temkinOffsetMinutes
            )
        }.getOrNull() ?: DiyanetPrayerCalculator.calculateDay(
            city,
            tomorrow.get(Calendar.YEAR),
            tomorrow.get(Calendar.MONTH) + 1,
            tomorrow.get(Calendar.DAY_OF_MONTH),
            prefs.temkinOffsetMinutes
        )

        val countdown = DiyanetPrayerCalculator.computeCountdown(today, tomorrowTimes, now)
        val remainingMillis = (
            countdown.remainingHours * 3600L +
                countdown.remainingMinutes * 60L +
                countdown.remainingSeconds
            ).coerceAtLeast(1L) * 1000L

        val todayIso = DiyanetPrayerCalculator.formatIsoDate(
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH) + 1,
            now.get(Calendar.DAY_OF_MONTH)
        )
        val cachedDaysCount = runCatching {
            app?.container?.prayerRepository
                ?.observeUpcomingCachedDaysCount(city, todayIso)
                ?.first() ?: 0
        }.getOrDefault(0)

        val isFriday = now.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY

        return WidgetSnapshot(
            city = city,
            prefs = prefs,
            today = today,
            countdown = countdown,
            remainingMillis = remainingMillis,
            cachedDaysCount = cachedDaysCount,
            isFriday = isFriday
        )
    }

    private fun buildAdaptiveRemoteViews(
        context: Context,
        options: Bundle,
        snapshot: WidgetSnapshot,
        sharedSkyline: Bitmap?
    ): RemoteViews {
        val isLightweight = com.example.util.DevicePerformanceProfile.resolveLightweightMode(
            context = context,
            mode = snapshot.prefs.performanceMode
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            // On low-RAM/lightweight devices, or when the launcher already reports a known settled size,
            // build only the active tier + immediate neighbor tier (<=2 bitmaps instead of 4) to slash
            // Binder IPC transaction size and memory pressure while preserving live resize smoothness.
            if (isLightweight && (minH > 0 || maxH > 0)) {
                return buildSingleTierViews(context, options, snapshot, sharedSkyline, true)
            }
            if (minH > 0 && maxH > 0 && kotlin.math.abs(maxH - minH) < 120) {
                val primaryTier = tierForHeightDp(minH)
                val neighborTier = when (primaryTier) {
                    WidgetHeightTier.RIBBON -> WidgetHeightTier.COMPACT
                    WidgetHeightTier.COMPACT -> WidgetHeightTier.MEDIUM
                    WidgetHeightTier.MEDIUM -> WidgetHeightTier.FULL
                    WidgetHeightTier.FULL -> WidgetHeightTier.MEDIUM
                }
                val sizeForTier = { t: WidgetHeightTier ->
                    when (t) {
                        WidgetHeightTier.RIBBON -> SizeF(280f, 56f)
                        WidgetHeightTier.COMPACT -> SizeF(280f, 118f)
                        WidgetHeightTier.MEDIUM -> SizeF(280f, 215f)
                        WidgetHeightTier.FULL -> SizeF(280f, 350f)
                    }
                }
                val sizeMap = mapOf(
                    sizeForTier(primaryTier) to buildTierViews(context, primaryTier, snapshot, sharedSkyline, isLightweight),
                    sizeForTier(neighborTier) to buildTierViews(context, neighborTier, snapshot, sharedSkyline, isLightweight)
                )
                return RemoteViews(sizeMap)
            }
            val sizeMap = mapOf(
                SizeF(280f, 56f) to buildTierViews(context, WidgetHeightTier.RIBBON, snapshot, sharedSkyline, isLightweight),
                SizeF(280f, 118f) to buildTierViews(context, WidgetHeightTier.COMPACT, snapshot, sharedSkyline, isLightweight),
                SizeF(280f, 215f) to buildTierViews(context, WidgetHeightTier.MEDIUM, snapshot, sharedSkyline, isLightweight),
                SizeF(280f, 350f) to buildTierViews(context, WidgetHeightTier.FULL, snapshot, sharedSkyline, isLightweight)
            )
            return RemoteViews(sizeMap)
        }
        return buildSingleTierViews(context, options, snapshot, sharedSkyline, isLightweight)
    }

    private fun buildSingleTierViews(
        context: Context,
        options: Bundle,
        snapshot: WidgetSnapshot,
        sharedSkyline: Bitmap?,
        forceLightweightBitmap: Boolean,
        omitBitmaps: Boolean = false
    ): RemoteViews {
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140)
        val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeight)
        val effectiveHeight = if (minHeight > 0) minHeight else maxHeight
        val tier = tierForHeightDp(effectiveHeight)
        return buildTierViews(context, tier, snapshot, sharedSkyline, forceLightweightBitmap, omitBitmaps)
    }

    private fun buildTierViews(
        context: Context,
        tier: WidgetHeightTier,
        snapshot: WidgetSnapshot,
        sharedSkyline: Bitmap?,
        useLightweightBitmap: Boolean,
        omitBitmaps: Boolean = false
    ): RemoteViews {
        val layoutRes = when (tier) {
            WidgetHeightTier.RIBBON -> R.layout.widget_vakit_tier1_ribbon
            WidgetHeightTier.COMPACT -> R.layout.widget_vakit_tier2_compact
            WidgetHeightTier.MEDIUM -> R.layout.widget_vakit_tier3_medium
            WidgetHeightTier.FULL -> R.layout.widget_vakit_tier4_full
        }
        val views = RemoteViews(context.packageName, layoutRes)

        // Tap anywhere on widget -> launch MainActivity
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPi = PendingIntent.getActivity(
            context,
            4510,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openAppPi)

        // Tap refresh button -> immediate refresh & Diyanet sync
        val refreshIntent = Intent(context, VakitWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_REFRESH
        }
        val refreshPi = PendingIntent.getBroadcast(
            context,
            4511,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPi)

        // Shared Header Data
        val cityLabel = snapshot.city.displayName
        val nextName = if (snapshot.isFriday && snapshot.countdown.nextPrayer == PrayerType.OGLE) {
            "Cuma"
        } else {
            snapshot.countdown.nextPrayer.turkishName
        }
        val nextTime = snapshot.countdown.nextPrayerTime
        val currentName = if (snapshot.isFriday && snapshot.countdown.currentPeriod == PrayerType.OGLE) {
            "Cuma"
        } else {
            snapshot.countdown.currentPeriod.turkishName
        }

        views.setTextViewText(R.id.widget_city_text, cityLabel)

        val pillText = when (tier) {
            WidgetHeightTier.RIBBON, WidgetHeightTier.COMPACT -> "$nextName · $nextTime"
            WidgetHeightTier.MEDIUM, WidgetHeightTier.FULL -> "Sıradaki Vakit: $nextName · $nextTime"
        }
        views.setTextViewText(R.id.widget_next_prayer_pill, pillText)

        // Native live second-by-second countdown Chronometer on API 24+ (zero CPU drain!).
        // On Android 6.0 (API 23), RemoteViews.setChronometerCountDown does not exist (NoSuchMethodError);
        // bind a clean static formatted countdown text instead so it never crashes or counts upward.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val chronoBase = SystemClock.elapsedRealtime() + snapshot.remainingMillis
            views.setChronometer(R.id.widget_countdown_chrono, chronoBase, null, true)
            views.setChronometerCountDown(R.id.widget_countdown_chrono, true)
        } else {
            val legacyCountdown = formatLegacyCountdown(snapshot.remainingMillis)
            views.setChronometer(R.id.widget_countdown_chrono, SystemClock.elapsedRealtime(), legacyCountdown, false)
            views.setTextViewText(R.id.widget_countdown_chrono, legacyCountdown)
        }

        // Procedural Anatolian Twilight Atmospheric Canvas tailored to each tier
        // Modern devices keep 100% full crisp resolution; lightweight/low-RAM devices use compact scale
        if (!omitBitmaps) {
            val (heroW, heroH, radius, drawArc, arcY) = when (tier) {
                WidgetHeightTier.RIBBON -> HeroSpec(260, 64, 18f, false, 0.75f)
                WidgetHeightTier.COMPACT -> HeroSpec(260, 76, 15f, false, 0.75f)
                WidgetHeightTier.MEDIUM -> HeroSpec(260, 124, 16f, true, 0.80f)
                WidgetHeightTier.FULL -> HeroSpec(260, 162, 16f, true, 0.65f)
            }
            val heroBitmap = WidgetAtmosphereRenderer.renderHeroBackground(
                context = context,
                period = snapshot.countdown.currentPeriod,
                progress = snapshot.countdown.periodProgress,
                widthPx = heroW,
                heightPx = heroH,
                cornerRadiusPx = radius,
                drawCelestialArc = drawArc,
                arcVerticalFraction = arcY,
                lightweightMode = useLightweightBitmap,
                predecodedSkyline = sharedSkyline
            )
            views.setImageViewBitmap(R.id.widget_hero_bg, heroBitmap)
        } else {
            views.setInt(R.id.widget_hero_bg, "setBackgroundColor", 0xFF0E2924.toInt())
        }

        // Tier-specific bindings
        val accentColor = WidgetAtmosphereRenderer.accentColorFor(snapshot.countdown.currentPeriod)
        val compactDate = formatCompactDate(snapshot.today)

        when (tier) {
            WidgetHeightTier.RIBBON -> {
                views.setTextViewText(R.id.widget_countdown_caption, "$nextName vaktine")
                if (!omitBitmaps) {
                    val barBmp = WidgetAtmosphereRenderer.renderProgressBarBitmap(
                        period = snapshot.countdown.currentPeriod,
                        progress = snapshot.countdown.periodProgress
                    )
                    views.setImageViewBitmap(R.id.widget_progress_bar_img, barBmp)
                }
            }

            WidgetHeightTier.COMPACT -> {
                views.setTextViewText(R.id.widget_date_compact, compactDate)
                if (!omitBitmaps) {
                    val barBmp = WidgetAtmosphereRenderer.renderProgressBarBitmap(
                        period = snapshot.countdown.currentPeriod,
                        progress = snapshot.countdown.periodProgress
                    )
                    views.setImageViewBitmap(R.id.widget_progress_bar_img, barBmp)
                }
                bindCompactCells(views, snapshot, hasIcons = false)
            }

            WidgetHeightTier.MEDIUM -> {
                views.setTextViewText(R.id.widget_date_compact, compactDate)
                views.setTextViewText(R.id.widget_arc_from, currentName)
                views.setTextViewText(R.id.widget_arc_to, nextName)
                views.setTextColor(R.id.widget_arc_to, accentColor)
                bindCompactCells(views, snapshot, hasIcons = true)
            }

            WidgetHeightTier.FULL -> {
                views.setTextViewText(R.id.widget_countdown_caption, "$nextName vaktine kalan süre")
                views.setTextViewText(R.id.widget_arc_from, currentName)
                views.setTextViewText(R.id.widget_arc_to, nextName)
                views.setTextColor(R.id.widget_arc_to, accentColor)
                views.setTextViewText(R.id.widget_date_gregorian, snapshot.today.gregorianDisplay)
                views.setTextViewText(R.id.widget_date_hijri, snapshot.today.hijriDisplay)
                views.setTextColor(R.id.widget_date_hijri, accentColor)

                val cacheLabel = when {
                    snapshot.cachedDaysCount > 0 -> "Diyanet · ${snapshot.cachedDaysCount} gün"
                    snapshot.today.isOnlineSynced -> "Diyanet · Kayıtlı"
                    else -> "Çevrimdışı"
                }
                views.setTextViewText(R.id.widget_diyanet_badge, cacheLabel)
                bindFullScreenRows(views, snapshot)
            }
        }

        return views
    }

    private fun bindCompactCells(
        views: RemoteViews,
        snapshot: WidgetSnapshot,
        hasIcons: Boolean
    ) {
        val next = snapshot.countdown.nextPrayer
        val current = snapshot.countdown.currentPeriod

        val colorTurquoise = 0xFF4FD1BC.toInt()
        val colorGold = 0xFFE8B85A.toInt()
        val colorBright = 0xFFE7EFEA.toInt()
        val colorMuted = 0xFFA7B8B5.toInt()

        val mapping = listOf(
            CellIds(PrayerType.IMSAK, R.id.cell_imsak, R.id.label_imsak, R.id.time_imsak, R.id.icon_imsak),
            CellIds(PrayerType.GUNES, R.id.cell_gunes, R.id.label_gunes, R.id.time_gunes, R.id.icon_gunes),
            CellIds(PrayerType.OGLE, R.id.cell_ogle, R.id.label_ogle, R.id.time_ogle, R.id.icon_ogle),
            CellIds(PrayerType.IKINDI, R.id.cell_ikindi, R.id.label_ikindi, R.id.time_ikindi, R.id.icon_ikindi),
            CellIds(PrayerType.AKSAM, R.id.cell_aksam, R.id.label_aksam, R.id.time_aksam, R.id.icon_aksam),
            CellIds(PrayerType.YATSI, R.id.cell_yatsi, R.id.label_yatsi, R.id.time_yatsi, R.id.icon_yatsi)
        )

        for (ids in mapping) {
            val isNext = ids.type == next
            val isCurrent = ids.type == current
            val label = if (snapshot.isFriday && ids.type == PrayerType.OGLE) "Cuma" else ids.type.turkishName

            views.setTextViewText(ids.labelId, label)
            views.setTextViewText(ids.timeId, snapshot.today.timeFor(ids.type))

            val bgRes = when {
                isNext -> R.drawable.widget_bg_cell_next
                isCurrent -> R.drawable.widget_bg_cell_current
                else -> R.drawable.widget_bg_cell_default
            }
            views.setInt(ids.cellId, "setBackgroundResource", bgRes)

            val labelColor = when {
                isNext -> colorTurquoise
                isCurrent -> colorGold
                else -> colorMuted
            }
            val timeColor = when {
                isNext -> colorTurquoise
                else -> colorBright
            }
            views.setTextColor(ids.labelId, labelColor)
            views.setTextColor(ids.timeId, timeColor)

            if (hasIcons) {
                val iconTint = when {
                    isNext -> colorTurquoise
                    isCurrent -> colorGold
                    else -> colorMuted
                }
                views.setInt(ids.iconId, "setColorFilter", iconTint)
            }
        }
    }

    private fun bindFullScreenRows(
        views: RemoteViews,
        snapshot: WidgetSnapshot
    ) {
        val next = snapshot.countdown.nextPrayer
        val current = snapshot.countdown.currentPeriod

        val colorTurquoise = 0xFF4FD1BC.toInt()
        val colorOnTurquoise = 0xFF003730.toInt()
        val colorBright = 0xFFE7EFEA.toInt()
        val colorSubDefault = 0xFF94A8A4.toInt()
        val colorSubNext = 0xFFB0DDD5.toInt()

        val rows = listOf(
            RowIds(PrayerType.IMSAK, R.id.row_imsak, R.id.icon_box_imsak, R.id.icon_imsak, R.id.label_imsak, R.id.badge_imsak, R.id.sub_imsak, R.id.time_imsak),
            RowIds(PrayerType.GUNES, R.id.row_gunes, R.id.icon_box_gunes, R.id.icon_gunes, R.id.label_gunes, R.id.badge_gunes, R.id.sub_gunes, R.id.time_gunes),
            RowIds(PrayerType.OGLE, R.id.row_ogle, R.id.icon_box_ogle, R.id.icon_ogle, R.id.label_ogle, R.id.badge_ogle, R.id.sub_ogle, R.id.time_ogle),
            RowIds(PrayerType.IKINDI, R.id.row_ikindi, R.id.icon_box_ikindi, R.id.icon_ikindi, R.id.label_ikindi, R.id.badge_ikindi, R.id.sub_ikindi, R.id.time_ikindi),
            RowIds(PrayerType.AKSAM, R.id.row_aksam, R.id.icon_box_aksam, R.id.icon_aksam, R.id.label_aksam, R.id.badge_aksam, R.id.sub_aksam, R.id.time_aksam),
            RowIds(PrayerType.YATSI, R.id.row_yatsi, R.id.icon_box_yatsi, R.id.icon_yatsi, R.id.label_yatsi, R.id.badge_yatsi, R.id.sub_yatsi, R.id.time_yatsi)
        )

        for (r in rows) {
            val isNext = r.type == next
            val isCurrent = r.type == current
            val config = snapshot.prefs.alertConfigs[r.type] ?: PrayerAlertConfig(r.type)

            val title = if (snapshot.isFriday && r.type == PrayerType.OGLE) {
                "${r.type.turkishName} · Cuma"
            } else {
                r.type.turkishName
            }
            views.setTextViewText(r.labelId, title)
            views.setTextViewText(r.timeId, snapshot.today.timeFor(r.type))

            val reminderPart = if (snapshot.prefs.preReminderEnabled &&
                config.preReminderMinutes > 0 &&
                config.alertMode != AlertMode.SILENT
            ) {
                " · ${config.preReminderMinutes} dk önce"
            } else {
                ""
            }
            val fridaySilentPart = if (snapshot.isFriday &&
                r.type == PrayerType.OGLE &&
                snapshot.prefs.fridayAutoSilentEnabled
            ) {
                " · ${snapshot.prefs.fridayAutoSilentDurationMinutes} dk sessiz"
            } else {
                ""
            }
            views.setTextViewText(r.subId, "${config.effectiveSoundLabel}$reminderPart$fridaySilentPart")

            val rowBg = when {
                isNext -> R.drawable.widget_bg_row_next
                isCurrent -> R.drawable.widget_bg_row_current
                else -> R.drawable.widget_bg_row_default
            }
            views.setInt(r.rowId, "setBackgroundResource", rowBg)
            views.setInt(
                r.iconBoxId,
                "setBackgroundResource",
                if (isNext) R.drawable.widget_bg_icon_box_next else R.drawable.widget_bg_icon_box_default
            )
            views.setInt(
                r.iconId,
                "setColorFilter",
                if (isNext) colorOnTurquoise else colorTurquoise
            )
            views.setViewVisibility(r.badgeId, if (isNext) View.VISIBLE else View.GONE)
            views.setTextColor(r.timeId, if (isNext) colorTurquoise else colorBright)
            views.setTextColor(r.subId, if (isNext) colorSubNext else colorSubDefault)
        }
    }

    private fun formatCompactDate(today: DailyPrayerTimes): String {
        val gregShort = today.gregorianDisplay.split(" ").take(2).joinToString(" ")
        val hijriShort = today.hijriDisplay.split(" ").take(2).joinToString(" ")
        return "$gregShort · $hijriShort"
    }

    private data class HeroSpec(
        val widthPx: Int,
        val heightPx: Int,
        val radiusPx: Float,
        val drawArc: Boolean,
        val arcYFraction: Float
    )

    private data class CellIds(
        val type: PrayerType,
        val cellId: Int,
        val labelId: Int,
        val timeId: Int,
        val iconId: Int
    )

    private data class RowIds(
        val type: PrayerType,
        val rowId: Int,
        val iconBoxId: Int,
        val iconId: Int,
        val labelId: Int,
        val badgeId: Int,
        val subId: Int,
        val timeId: Int
    )

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.example.widget.ACTION_WIDGET_REFRESH"
        const val ACTION_WIDGET_PRAYER_TRANSITION = "com.example.widget.ACTION_PRAYER_TRANSITION"
        private const val REQUEST_CODE_TRANSITION_ALARM = 4500

        fun tierForHeightDp(heightDp: Int): WidgetHeightTier = when {
            heightDp < 115 -> WidgetHeightTier.RIBBON
            heightDp < 210 -> WidgetHeightTier.COMPACT
            heightDp < 340 -> WidgetHeightTier.MEDIUM
            else -> WidgetHeightTier.FULL
        }

        fun requestUpdateAll(context: Context) {
            val appContext = context.applicationContext
            runCatching {
                val manager = AppWidgetManager.getInstance(appContext)
                val component = ComponentName(appContext, VakitWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isNotEmpty()) {
                    val intent = Intent(appContext, VakitWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    appContext.sendBroadcast(intent)
                }
            }
            VakitMiniWidgetProvider.requestUpdateAll(appContext)
            VakitGlassWidgetProvider.requestUpdateAll(appContext)
            com.example.shortcuts.VakitQuickSettingsTileService.requestListeningState(appContext)
        }

        fun isPinSupported(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
                }.getOrDefault(false)
            } else {
                false
            }
        }

        fun requestPinWidget(
            context: Context,
            style: VakitWidgetStyle = VakitWidgetStyle.ADAPTIVE
        ): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            return runCatching {
                val manager = AppWidgetManager.getInstance(context)
                if (!manager.isRequestPinAppWidgetSupported) return@runCatching false
                val providerClass = when (style) {
                    VakitWidgetStyle.ADAPTIVE -> VakitWidgetProvider::class.java
                    VakitWidgetStyle.MINI_2X1 -> VakitMiniWidgetProvider::class.java
                    VakitWidgetStyle.GLASS_MINIMAL -> VakitGlassWidgetProvider::class.java
                }
                val provider = ComponentName(context, providerClass)
                manager.requestPinAppWidget(provider, null, null)
            }.getOrDefault(false)
        }

        internal fun formatLegacyCountdown(remainingMillis: Long): String {
            val totalMinutes = ((remainingMillis.coerceAtLeast(0L) + 59_999L) / 60_000L).toInt()
            val hours = totalMinutes / 60
            val minutes = totalMinutes % 60
            return when {
                hours > 0 -> String.format(java.util.Locale.US, "%d sa %02d dk", hours, minutes)
                minutes > 0 -> String.format(java.util.Locale.US, "%d dk", minutes)
                else -> "< 1 dk"
            }
        }

        /**
         * Uses non-wakeup AlarmManager.RTC so the home screen widget NEVER wakes up a sleeping CPU
         * overnight while the screen is off. When the user wakes the screen (or when the main ezan
         * alarm fires), the widget flips atmosphere & next prayer immediately.
         */
        internal fun scheduleNextTransitionAlarm(context: Context, remainingMillis: Long) {
            val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
            val targetDelayMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                remainingMillis.coerceAtLeast(10_000L) + 2_000L
            } else {
                // On Android 6.0 (API 23), static minute-granularity countdown text refreshes
                // lazily on a non-wakeup 1-minute RTC schedule while the screen is active.
                minOf(remainingMillis.coerceAtLeast(10_000L) + 2_000L, 60_000L)
            }
            val triggerAt = System.currentTimeMillis() + targetDelayMs
            val intent = Intent(context, VakitWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_PRAYER_TRANSITION
            }
            val pi = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_TRANSITION_ALARM,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val canExact = PrayerAlarmScheduler.canScheduleExactAlarms(context)
            runCatching {
                if (canExact) {
                    alarmManager.setExact(AlarmManager.RTC, triggerAt, pi)
                } else {
                    alarmManager.set(AlarmManager.RTC, triggerAt, pi)
                }
            }.onFailure {
                runCatching {
                    alarmManager.set(AlarmManager.RTC, triggerAt, pi)
                }
            }
        }

        private fun cancelTransitionAlarm(context: Context) {
            val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
            val intent = Intent(context, VakitWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_PRAYER_TRANSITION
            }
            val pi = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_TRANSITION_ALARM,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                runCatching { alarmManager.cancel(pi) }
                runCatching { pi.cancel() }
            }
        }
    }
}
