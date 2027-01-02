package com.example.model

import androidx.annotation.RawRes
import androidx.compose.runtime.Immutable
import com.example.R

enum class PrayerType(
    val key: String,
    val turkishName: String,
    val turkishDative: String,
    val defaultSoundId: String,
    val defaultAlertMode: AlertMode,
    val defaultReminderMinutes: Int
) {
    IMSAK("imsak", "İmsak", "İmsaka", "zil_huzur", AlertMode.SOUND, 0),
    GUNES("gunes", "Güneş", "Güneşe", "zil_billur", AlertMode.VIBRATE, 0),
    OGLE("ogle", "Öğle", "Öğleye", "zil_billur", AlertMode.SOUND, 0),
    IKINDI("ikindi", "İkindi", "İkindiye", "zil_marimba", AlertMode.SOUND, 0),
    AKSAM("aksam", "Akşam", "Akşama", "zil_bronz", AlertMode.SOUND, 0),
    YATSI("yatsi", "Yatsı", "Yatsıya", "zil_huzur", AlertMode.SOUND, 0);

    companion object {
        fun fromKey(key: String?): PrayerType =
            entries.firstOrNull { it.key == key } ?: IMSAK
    }
}

enum class AlertMode(val key: String, val label: String) {
    SOUND("sound", "Sesli"),
    VIBRATE("vibrate", "Titreşim"),
    SILENT("silent", "Sessiz");

    fun next(): AlertMode = when (this) {
        SOUND -> VIBRATE
        VIBRATE -> SILENT
        SILENT -> SOUND
    }

    companion object {
        fun fromKey(key: String?): AlertMode =
            entries.firstOrNull { it.key == key } ?: SOUND
    }
}

enum class ThemeMode(val key: String, val label: String) {
    DYNAMIC("dynamic", "Otomatik"),
    LIGHT("light", "Açık"),
    DARK("dark", "Koyu");

    fun resolveDarkTheme(isSystemDark: Boolean): Boolean = when (this) {
        LIGHT -> false
        DARK -> true
        DYNAMIC -> isSystemDark
    }

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: DYNAMIC
    }
}

enum class FastingViewMode(val key: String, val label: String) {
    AUTO("auto", "Otomatik"),
    FORCE_FASTING("fasting", "İftar · Sahur"),
    FORCE_STANDARD("standard", "Normal");

    companion object {
        fun fromKey(key: String?): FastingViewMode =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class AnimationLevel(val key: String, val label: String) {
    FULL("full", "Tam"),
    REDUCED("reduced", "Azalt"),
    OFF("off", "Kapalı");

    val allowsMotion: Boolean get() = this != OFF
    val allowsRichMotion: Boolean get() = this == FULL

    fun duration(fullMs: Int, reducedMs: Int = (fullMs * 0.45f).toInt().coerceAtLeast(1)): Int = when (this) {
        FULL -> fullMs
        REDUCED -> reducedMs
        OFF -> 0
    }

    companion object {
        fun fromKey(key: String?): AnimationLevel =
            entries.firstOrNull { it.key == key } ?: FULL
    }
}

enum class PerformanceMode(val key: String, val label: String) {
    AUTO("auto", "Otomatik"),
    LIGHTWEIGHT("lightweight", "Hafif Mod"),
    FULL_QUALITY("full_quality", "Tam Kalite");

    companion object {
        fun fromKey(key: String?): PerformanceMode =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class LaunchSplashSpeed(
    val key: String,
    val label: String,
    val durationHint: String
) {
    FAST_DAILY(
        key = "fast_daily",
        label = "Seri (1.1 sn)",
        durationHint = "Günlük açılışta stilize minareden #26 logoya akıcı geçiş"
    ),
    INSTANT(
        key = "instant",
        label = "Anında (1 sn)",
        durationHint = "Yalnızca resmi #26 mührüyle 1 saniyelik temiz giriş"
    );

    companion object {
        fun fromKey(key: String?): LaunchSplashSpeed =
            entries.firstOrNull { it.key == key } ?: FAST_DAILY
    }
}

enum class LaunchSplashPalette(
    val key: String,
    val label: String
) {
    EMERALD_SAND("emerald_sand", "Zümrüt & Kum"),
    NIGHT_BLACK("night_black", "Gece Siyahı"),
    PURE_WHITE("pure_white", "Saf Beyaz");

    companion object {
        fun fromKey(key: String?): LaunchSplashPalette =
            entries.firstOrNull { it.key == key } ?: EMERALD_SAND
    }
}

enum class LiveNotificationStyle(
    val key: String,
    val label: String,
    val description: String
) {
    PROGRESS(
        key = "progress",
        label = "İlerleme",
        description = "Kalan süre, ilerleme çubuğu ve durum çubuğu çipi"
    ),
    COMPACT(
        key = "compact",
        label = "Sade",
        description = "Sadece vakit adı ve kalan süre"
    ),
    DAILY_SCHEDULE(
        key = "daily_schedule",
        label = "6 Vakit",
        description = "Kalan süre ve günün tüm namaz vakitleri"
    );

    companion object {
        fun fromKey(key: String?): LiveNotificationStyle =
            entries.firstOrNull { it.key == key } ?: PROGRESS
    }
}

enum class PrayerDataSource(val key: String, val shortLabel: String) {
    DIYANET_OFFICIAL("diyanet_official", "Diyanet Resmi"),
    ALADHAN_DIYANET("aladhan_diyanet", "Diyanet Önbellek"),
    OFFLINE_BACKUP("offline_backup", "Çevrimdışı Yedek");

    companion object {
        fun fromKey(key: String?): PrayerDataSource =
            entries.firstOrNull { it.key == key } ?: OFFLINE_BACKUP
    }
}

@Immutable
data class CacheDiagnostics(
    val totalUpcomingDays: Int = 0,
    val officialDiyanetDays: Int = 0,
    val annualEstimateDays: Int = 0,
    val distinctCachedCitiesCount: Int = 0,
    val estimatedStorageBytes: Long = 0L,
    val lastSyncedAtMillis: Long = 0L
)

@Immutable
data class AnnualSyncProgress(
    val isRunning: Boolean = false,
    val completedSteps: Int = 0,
    val totalSteps: Int = 13,
    val currentLabel: String = "",
    val isCancelling: Boolean = false
) {
    val fraction: Float
        get() = if (totalSteps <= 0) 0f else (completedSteps.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
}

enum class SoundCategory(val label: String) {
    CHIME("Bildirim ve Zil Sesleri"),
    EZAN("Gerçek Ezan Kayıtları (İsteğe Bağlı)")
}

@Immutable
data class SoundOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: SoundCategory,
    @RawRes val rawResId: Int
)

object BuiltInSounds {
    val all: List<SoundOption> = listOf(
        SoundOption(
            id = "zil_billur",
            title = "Billur Bildirim",
            subtitle = "Berrak, kısa ve modern kristal bildirim sesi",
            category = SoundCategory.CHIME,
            rawResId = R.raw.zil_billur
        ),
        SoundOption(
            id = "zil_bronz",
            title = "Sıcak Bronz Çan",
            subtitle = "Derin, dingin ve tok bronz çan tınısı",
            category = SoundCategory.CHIME,
            rawResId = R.raw.zil_bronz
        ),
        SoundOption(
            id = "zil_huzur",
            title = "Huzurlu Arp Akoru",
            subtitle = "Yumuşak telli arp ve dingin melodi",
            category = SoundCategory.CHIME,
            rawResId = R.raw.zil_huzur
        ),
        SoundOption(
            id = "zil_marimba",
            title = "Yumuşak Marimba",
            subtitle = "Sıcak ahşap marimba bildirim melodisi",
            category = SoundCategory.CHIME,
            rawResId = R.raw.zil_marimba
        ),
        SoundOption(
            id = "zil_uyari",
            title = "Net Alarm Zili",
            subtitle = "Yüksek ve kolay duyulan çift tonlu uyarı",
            category = SoundCategory.CHIME,
            rawResId = R.raw.zil_uyari
        ),
        SoundOption(
            id = "ezan_klasik",
            title = "Klasik Cami Ezanı",
            subtitle = "Gerçek okuyuş · Ferah cami akustiği",
            category = SoundCategory.EZAN,
            rawResId = R.raw.ezan_klasik
        ),
        SoundOption(
            id = "ezan_sade",
            title = "Sade ve Net Ezan",
            subtitle = "Gerçek okuyuş · Yalın ve anlaşılır ses",
            category = SoundCategory.EZAN,
            rawResId = R.raw.ezan_sade
        ),
        SoundOption(
            id = "ezan_makam",
            title = "Geleneksel Makam Ezanı",
            subtitle = "Gerçek okuyuş · Klasik doğu makamı",
            category = SoundCategory.EZAN,
            rawResId = R.raw.ezan_makam
        )
    )

    private val legacyIdMap: Map<String, String> = mapOf(
        "ezan_saba" to "zil_huzur",
        "ezan_hicaz" to "ezan_klasik",
        "ezan_ussak" to "zil_billur",
        "ezan_segah" to "zil_bronz",
        "zil_klasik" to "zil_bronz",
        "zil_doga" to "zil_huzur"
    )

    fun findById(id: String?): SoundOption {
        val resolvedId = legacyIdMap[id] ?: id
        return all.firstOrNull { it.id == resolvedId } ?: all.first()
    }
}

@Immutable
data class TurkishCity(
    val id: String,
    val plateCode: Int,
    val province: String,
    val district: String? = null,
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double = 50.0,
    val diyanetSehirId: String? = null,
    val diyanetIlceId: String? = null,
    val locality: String? = null // Köy, Belde, Mahalle, Belediye adı
) {
    val displayName: String
        get() {
            val loc = locality?.takeIf { it.isNotBlank() }
            val dist = district?.takeIf {
                it.isNotBlank() &&
                    !it.equals("Merkez", ignoreCase = true) &&
                    !it.equals(province, ignoreCase = true)
            }
            return when {
                loc != null && dist != null -> "$loc · $dist"
                loc != null -> "$loc · $province"
                dist != null -> "$province · $dist"
                else -> province
            }
        }

    val fullRegionCaption: String
        get() {
            val loc = locality?.takeIf { it.isNotBlank() }
            val dist = district?.takeIf {
                it.isNotBlank() && !it.equals(province, ignoreCase = true)
            }
            return when {
                loc != null && dist != null -> "$province / $dist / $loc"
                loc != null -> "$province / $loc"
                dist != null -> "$province / $dist"
                else -> province
            }
        }

    val cacheKey: String
        get() = if (!diyanetIlceId.isNullOrBlank()) {
            "diyanet_$diyanetIlceId"
        } else {
            val distKey = district?.lowercase(java.util.Locale.US)?.replace(" ", "_") ?: "merkez"
            "${id}_$distKey"
        }
}

@Immutable
data class DistrictOption(
    val ilceId: String?,
    val sehirId: String?,
    val name: String,
    val province: TurkishCity
)

enum class LocalityKind(val key: String, val badgeLabel: String) {
    CENTER("center", "İlçe Merkezi"),
    VILLAGE("village", "Köy"),
    TOWN("town", "Belde"),
    NEIGHBORHOOD("neighborhood", "Mahalle");

    companion object {
        fun fromKey(key: String?): LocalityKind =
            entries.firstOrNull { it.key == key } ?: VILLAGE
    }
}

@Immutable
data class LocalityOption(
    val id: String,
    val name: String,
    val kind: LocalityKind,
    val district: DistrictOption,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Immutable
data class PlaceSearchResult(
    val id: String,
    val title: String,
    val subtitle: String,
    val badgeLabel: String,
    val province: TurkishCity,
    val districtName: String?,
    val localityName: String?,
    val latitude: Double,
    val longitude: Double,
    val isProvinceDrilldown: Boolean = false,
    val isDistrictDrilldown: Boolean = false
)

@Immutable
data class DailyPrayerTimes(
    val dateIso: String,
    val cityId: String,
    val gregorianDisplay: String,
    val hijriDisplay: String,
    val imsak: String,
    val gunes: String,
    val ogle: String,
    val ikindi: String,
    val aksam: String,
    val yatsi: String,
    val isOnlineSynced: Boolean = false,
    val dataSource: PrayerDataSource = if (isOnlineSynced) PrayerDataSource.DIYANET_OFFICIAL else PrayerDataSource.OFFLINE_BACKUP
) {
    fun timeFor(type: PrayerType): String = when (type) {
        PrayerType.IMSAK -> imsak
        PrayerType.GUNES -> gunes
        PrayerType.OGLE -> ogle
        PrayerType.IKINDI -> ikindi
        PrayerType.AKSAM -> aksam
        PrayerType.YATSI -> yatsi
    }

    fun orderedEntries(): List<Pair<PrayerType, String>> = listOf(
        PrayerType.IMSAK to imsak,
        PrayerType.GUNES to gunes,
        PrayerType.OGLE to ogle,
        PrayerType.IKINDI to ikindi,
        PrayerType.AKSAM to aksam,
        PrayerType.YATSI to yatsi
    )
}

@Immutable
data class PrayerAlertConfig(
    val prayerType: PrayerType,
    val alertMode: AlertMode = prayerType.defaultAlertMode,
    val soundId: String = prayerType.defaultSoundId,
    val customRingtoneUri: String? = null,
    val customRingtoneName: String? = null,
    val preReminderMinutes: Int = prayerType.defaultReminderMinutes,
    val preReminderMode: AlertMode = AlertMode.SOUND,
    val preReminderSoundId: String = "zil_huzur"
) {
    val effectiveSoundLabel: String
        get() = when (alertMode) {
            AlertMode.SILENT -> "Sessiz"
            AlertMode.VIBRATE -> "Titreşim"
            AlertMode.SOUND -> customRingtoneName?.takeIf { it.isNotBlank() }
                ?: BuiltInSounds.findById(soundId).title
        }

    val onTimeSummaryLabel: String
        get() = when (alertMode) {
            AlertMode.SILENT -> "Kapalı"
            AlertMode.VIBRATE -> "Titreşim"
            AlertMode.SOUND -> "Sesli · ${customRingtoneName?.takeIf { it.isNotBlank() } ?: BuiltInSounds.findById(soundId).title}"
        }

    val effectivePreReminderSoundLabel: String
        get() = when (preReminderMode) {
            AlertMode.SILENT -> "Kapalı"
            AlertMode.VIBRATE -> "Titreşim"
            AlertMode.SOUND -> BuiltInSounds.findById(preReminderSoundId).title
        }

    fun isPreReminderActive(preReminderGloballyEnabled: Boolean): Boolean =
        preReminderGloballyEnabled && preReminderMinutes > 0 && preReminderMode != AlertMode.SILENT

    fun preReminderSummaryLabel(preReminderGloballyEnabled: Boolean): String {
        if (!isPreReminderActive(preReminderGloballyEnabled)) return "Kapalı"
        return "$preReminderMinutes dk önce · $effectivePreReminderSoundLabel"
    }

    fun hasAnyAlert(preReminderGloballyEnabled: Boolean): Boolean {
        val onTimeOn = alertMode != AlertMode.SILENT
        val preOn = isPreReminderActive(preReminderGloballyEnabled)
        return onTimeOn || preOn
    }

    fun summaryLabel(preReminderGloballyEnabled: Boolean): String {
        val onTimeOn = alertMode != AlertMode.SILENT
        val preOn = isPreReminderActive(preReminderGloballyEnabled)
        return when {
            onTimeOn && preOn -> "$effectiveSoundLabel · $preReminderMinutes dk önce"
            onTimeOn -> effectiveSoundLabel
            preOn -> "Yalnızca $preReminderMinutes dk önce"
            else -> "Kapalı"
        }
    }
}

@Immutable
data class UserPreferences(
    val hasCompletedSetup: Boolean = false,
    val selectedCityId: String = "34-istanbul",
    val selectedProvinceName: String = "İstanbul",
    val selectedDistrictName: String = "İstanbul",
    val selectedLocalityName: String? = null,
    val selectedLatitude: Double? = null,
    val selectedLongitude: Double? = null,
    val selectedSehirId: String? = "539",
    val selectedIlceId: String? = "9541",
    val themeMode: ThemeMode = ThemeMode.DYNAMIC,
    val elderlyReadingMode: Boolean = false,
    val appBrightnessEnabled: Boolean = false,
    val appBrightnessPercent: Int = APP_BRIGHTNESS_DEFAULT,
    val ezanVolumePercent: Int = 85,
    val fadeInEzanEnabled: Boolean = false,
    val fadeInDurationSeconds: Int = 8,
    val fadeInImsakOnly: Boolean = false,
    val useAlarmAudioStream: Boolean = true,
    val useAlarmClockForPrayers: Boolean = true,
    val pauseEzanDuringCall: Boolean = true,
    val silenceEzanOnFlip: Boolean = true,
    val silenceEzanOnVolumeKey: Boolean = true,
    val silenceEzanOnPowerKey: Boolean = true,
    val backgroundAutoRefreshEnabled: Boolean = true,
    val lastBackgroundSyncMillis: Long = 0L,
    val travelAutoLocationEnabled: Boolean = false,
    val lastTravelLocationCheckMillis: Long = 0L,
    val temkinOffsetMinutes: Int = 0,
    val autoSilentEnabled: Boolean = false,
    val autoSilentDurationMinutes: Int = 15,
    val preReminderEnabled: Boolean = false,
    val defaultPreReminderMinutes: Int = 15,
    val fridayReminderEnabled: Boolean = false,
    val fridayReminderMinutes: Int = 15,
    val fridayMuteOgleOnTime: Boolean = true,
    val fridayReminderMode: AlertMode = AlertMode.SOUND,
    val fridayReminderSoundId: String = "zil_huzur",
    val fridayAutoSilentEnabled: Boolean = false,
    val fridayAutoSilentDurationMinutes: Int = 45,
    val liveCountdownNotificationEnabled: Boolean = false,
    val liveNotificationStyle: LiveNotificationStyle = LiveNotificationStyle.PROGRESS,
    val liveNotificationPromotedEnabled: Boolean = true,
    val liveNotificationPinToTop: Boolean = true,
    val liveNotificationShowCity: Boolean = false,
    val liveNotificationShowNextTime: Boolean = true,
    val liveNotificationShowQuickActions: Boolean = true,
    val liveNotificationShowOnLockScreen: Boolean = true,
    val mutedUntilDateIso: String? = null,
    val mutedUntilEpochMillis: Long = 0L,
    val skippedPrayersDateIso: String? = null,
    val skippedPrayersToday: Set<PrayerType> = emptySet(),
    val fastingViewMode: FastingViewMode = FastingViewMode.AUTO,
    val sahurAlarmEnabled: Boolean = false,
    val sahurAlarmMinutesBeforeImsak: Int = 45,
    val sahurAlarmSoundId: String = "zil_uyari",
    val animationLevel: AnimationLevel = AnimationLevel.FULL,
    val performanceMode: PerformanceMode = PerformanceMode.AUTO,
    val launchSplashSpeed: LaunchSplashSpeed = LaunchSplashSpeed.FAST_DAILY,
    val launchSplashPalette: LaunchSplashPalette = LaunchSplashPalette.EMERALD_SAND,
    val fullScreenSilenceEnabled: Boolean = true,
    val showHomeDaySwitcher: Boolean = false,
    val specialDayCardsEnabled: Boolean = true,
    val seenSpecialDayCardIds: Set<String> = emptySet(),
    val completedOemSteps: Set<String> = emptySet(),
    val alertConfigs: Map<PrayerType, PrayerAlertConfig> = PrayerType.entries.associateWith {
        PrayerAlertConfig(prayerType = it)
    }
) {
    companion object {
        val AUTO_SILENT_DURATIONS: List<Int> = listOf(10, 15, 20, 30)
        val PRE_REMINDER_OPTIONS: List<Int> = listOf(30, 20, 15, 10, 5, 3)
        val FRIDAY_REMINDER_OPTIONS: List<Int> = listOf(60, 45, 30, 20, 15, 10, 5)
        val FRIDAY_SILENT_DURATIONS: List<Int> = listOf(30, 45, 60, 75)
        val SAHUR_ALARM_OPTIONS: List<Int> = listOf(30, 45, 60, 75, 90)
        val FADE_IN_DURATION_OPTIONS: List<Int> = listOf(5, 8, 12, 15)
        const val EZAN_VOLUME_MIN: Int = 1
        const val EZAN_VOLUME_MAX: Int = 100
        const val APP_BRIGHTNESS_MIN: Int = 25
        const val APP_BRIGHTNESS_MAX: Int = 100
        const val APP_BRIGHTNESS_DEFAULT: Int = 85
        val APP_BRIGHTNESS_PRESETS: List<Int> = listOf(60, 80, 90, 100)
    }

    val shouldSuppressFridayOgleAlert: Boolean
        get() = fridayReminderEnabled && fridayMuteOgleOnTime

    /**
     * Resolves the gradual fade-in duration (in seconds) for a specific prayer alert.
     * Pre-reminders use short chimes and never fade in; on-time alerts & sahur alarms
     * respect both [fadeInEzanEnabled] and [fadeInImsakOnly].
     */
    fun effectiveFadeInSecondsFor(
        prayerType: PrayerType,
        isPreReminder: Boolean = false,
        isSahurAlarm: Boolean = false
    ): Int {
        if (!fadeInEzanEnabled || isPreReminder) return 0
        val clampedDuration = fadeInDurationSeconds.coerceIn(3, 20)
        return if (fadeInImsakOnly) {
            if (prayerType == PrayerType.IMSAK || isSahurAlarm) clampedDuration else 0
        } else {
            clampedDuration
        }
    }

    fun isMutedToday(todayIso: String): Boolean =
        !mutedUntilDateIso.isNullOrBlank() && mutedUntilDateIso == todayIso

    fun isTimedMuteActive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        mutedUntilEpochMillis > nowMillis

    fun isGloballyMuted(todayIso: String, nowMillis: Long = System.currentTimeMillis()): Boolean =
        isMutedToday(todayIso) || isTimedMuteActive(nowMillis)

    fun effectiveSkippedPrayers(todayIso: String): Set<PrayerType> =
        if (!skippedPrayersDateIso.isNullOrBlank() && skippedPrayersDateIso == todayIso) {
            skippedPrayersToday
        } else {
            emptySet()
        }

    fun isPrayerSkippedToday(type: PrayerType, todayIso: String): Boolean =
        type in effectiveSkippedPrayers(todayIso)

    fun hasAnyTemporaryMute(todayIso: String, nowMillis: Long = System.currentTimeMillis()): Boolean =
        isGloballyMuted(todayIso, nowMillis) || effectiveSkippedPrayers(todayIso).isNotEmpty()

    /**
     * True when a prayer alarm firing at [triggerMillis] on [triggerDateIso] should be suppressed
     * because of "Bugünlük Sustur", timed mute (e.g. 2 hours), or per-prayer skip-today.
     */
    fun isPrayerSuppressedAt(
        type: PrayerType,
        triggerDateIso: String,
        triggerMillis: Long,
        todayIso: String
    ): Boolean {
        if (triggerDateIso == todayIso && isMutedToday(todayIso)) return true
        if (mutedUntilEpochMillis > 0L && triggerMillis <= mutedUntilEpochMillis) return true
        if (triggerDateIso == todayIso && isPrayerSkippedToday(type, todayIso)) return true
        return false
    }

    fun activeMuteShortBadge(todayIso: String, nowMillis: Long = System.currentTimeMillis()): String? {
        if (isMutedToday(todayIso)) return "Bugün sessiz"
        if (mutedUntilEpochMillis > nowMillis) {
            val remMinutes = ((mutedUntilEpochMillis - nowMillis + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            val hours = remMinutes / 60
            val mins = remMinutes % 60
            return when {
                hours > 0 && mins > 0 -> "$hours sa $mins dk sessiz"
                hours > 0 -> "$hours sa sessiz"
                else -> "$mins dk sessiz"
            }
        }
        val skipped = effectiveSkippedPrayers(todayIso)
        return when {
            skipped.size == 1 -> "${skipped.first().turkishName} atlandı"
            skipped.size > 1 -> "${skipped.size} vakit atlandı"
            else -> null
        }
    }

    fun isFastingViewActive(isRamadanToday: Boolean): Boolean = when (fastingViewMode) {
        FastingViewMode.AUTO -> isRamadanToday
        FastingViewMode.FORCE_FASTING -> true
        FastingViewMode.FORCE_STANDARD -> false
    }
    fun resolveSelectedCity(baseCity: TurkishCity): TurkishCity {
        val cleanDistrict = selectedDistrictName.takeIf {
            it.isNotBlank() && !it.equals(selectedProvinceName, ignoreCase = true)
        }
        val cleanLocality = selectedLocalityName?.takeIf { it.isNotBlank() }
        return baseCity.copy(
            province = selectedProvinceName.ifBlank { baseCity.province },
            district = cleanDistrict,
            locality = cleanLocality,
            latitude = selectedLatitude ?: baseCity.latitude,
            longitude = selectedLongitude ?: baseCity.longitude,
            diyanetSehirId = selectedSehirId ?: baseCity.diyanetSehirId,
            diyanetIlceId = selectedIlceId ?: baseCity.diyanetIlceId
        )
    }
}

@Immutable
data class ReligiousHoliday(
    val name: String,
    val hijriDisplay: String,
    val gregorianIso: String,
    val gregorianDisplay: String,
    val daysRemaining: Int,
    val description: String
) {
    val cardId: String
        get() = "${name.trim()}_${gregorianIso.trim()}"
}

@Immutable
data class NextPrayerCountdown(
    val currentPeriod: PrayerType,
    val nextPrayer: PrayerType,
    val nextPrayerTime: String,
    val remainingHours: Int,
    val remainingMinutes: Int,
    val remainingSeconds: Int,
    val periodProgress: Float,
    val targetEpochMillis: Long = 0L,
    val recentlyCalledPrayer: PrayerType? = null,
    val recentlyCalledElapsedSeconds: Int = 0
) {
    val formattedCountdown: String
        get() = String.format(
            java.util.Locale.US,
            "%02d:%02d:%02d",
            remainingHours.coerceAtLeast(0),
            remainingMinutes.coerceAtLeast(0),
            remainingSeconds.coerceAtLeast(0)
        )
}

@Immutable
data class FastingCountdown(
    val isIftarTarget: Boolean,
    val targetTitle: String,
    val targetDative: String,
    val targetTime: String,
    val fromLabel: String,
    val toLabel: String,
    val remainingHours: Int,
    val remainingMinutes: Int,
    val remainingSeconds: Int,
    val periodProgress: Float,
    val targetEpochMillis: Long
) {
    val formattedCountdown: String
        get() = String.format(
            java.util.Locale.US,
            "%02d:%02d:%02d",
            remainingHours.coerceAtLeast(0),
            remainingMinutes.coerceAtLeast(0),
            remainingSeconds.coerceAtLeast(0)
        )
}
